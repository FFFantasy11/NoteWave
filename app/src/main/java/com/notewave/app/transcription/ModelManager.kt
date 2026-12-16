package com.notewave.app.transcription

import android.content.Context
import android.util.Log
import com.notewave.app.core.formatFileSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * whisper.cpp 模型管理：multilingual tiny / base 的本地状态、下载与删除。
 *
 * 模型只下载到应用私有目录 `Android/data/com.notewave.app/files/models/`，
 * 不涉及任何音频上传；模型文件均来自 HuggingFace `ggerganov/whisper.cpp`（含 hf-mirror 镜像）。
 */
object ModelManager {
    private const val TAG = "NoteWaveModel"

    data class ModelSpec(
        val id: String,
        val displayName: String,
        val description: String,
        val fileName: String,
        val approxSizeBytes: Long,
        val minValidBytes: Long,
        val urls: List<String>
    )

    enum class ModelStatus {
        NOT_INSTALLED,
        DOWNLOADING,
        INSTALLED,
        CORRUPT,
        FAILED
    }

    data class ModelState(
        val spec: ModelSpec,
        val status: ModelStatus,
        val fileSizeBytes: Long = 0L,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val progressPermille: Int = 0,
        val error: String? = null
    )

    private const val HF_MIRROR = "https://hf-mirror.com/ggerganov/whisper.cpp/resolve/main/"
    private const val HF_OFFICIAL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/"

    val models: List<ModelSpec> = listOf(
        ModelSpec(
            id = "tiny",
            displayName = "Tiny（多语言）",
            description = "体积最小、速度最快，适合快速草稿；支持中文，准确率一般。",
            fileName = "ggml-tiny.bin",
            approxSizeBytes = 75_000_000L,
            minValidBytes = 50_000_000L,
            urls = listOf(
                HF_MIRROR + "ggml-tiny.bin",
                HF_OFFICIAL + "ggml-tiny.bin"
            )
        ),
        ModelSpec(
            id = "base",
            displayName = "Base（多语言）",
            description = "准确率更高，推荐作为正式转写模型；支持中文，速度依然很快。",
            fileName = "ggml-base.bin",
            approxSizeBytes = 142_000_000L,
            minValidBytes = 100_000_000L,
            urls = listOf(
                HF_MIRROR + "ggml-base.bin",
                HF_OFFICIAL + "ggml-base.bin"
            )
        )
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _states = MutableStateFlow(
        models.map { ModelState(spec = it, status = ModelStatus.NOT_INSTALLED) }
    )
    val states: StateFlow<List<ModelState>> = _states.asStateFlow()

    @Volatile
    private var appContext: Context? = null
    private val downloadJobs = ConcurrentHashMap<String, Job>()

    fun init(context: Context) {
        appContext = context.applicationContext
        modelDir(requireContext())
        refresh()
    }

    fun spec(modelId: String): ModelSpec =
        models.firstOrNull { it.id == modelId }
            ?: throw IllegalArgumentException("未知模型：$modelId")

    fun modelDir(context: Context): File {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "models")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun modelFile(context: Context, modelId: String): File =
        File(modelDir(context), spec(modelId).fileName)

    fun refresh() {
        val ctx = appContext ?: return
        scope.launch { recomputeStates(ctx) }
    }

    private fun recomputeStates(ctx: Context) {
        val current = _states.value.associateBy { it.spec.id }
        val dir = modelDir(ctx)
        _states.value = models.map { spec ->
            val existing = current[spec.id]
            if (existing?.status == ModelStatus.DOWNLOADING) {
                existing
            } else {
                val file = File(dir, spec.fileName)
                if (file.exists()) {
                    val size = file.length()
                    if (size >= spec.minValidBytes) {
                        ModelState(spec = spec, status = ModelStatus.INSTALLED, fileSizeBytes = size)
                    } else {
                        ModelState(
                            spec = spec,
                            status = ModelStatus.CORRUPT,
                            fileSizeBytes = size,
                            error = "模型文件不完整或已损坏（${formatFileSize(size)}），请重新下载"
                        )
                    }
                } else {
                    ModelState(spec = spec, status = ModelStatus.NOT_INSTALLED)
                }
            }
        }
    }

    fun download(modelId: String) {
        val ctx = appContext ?: return
        val spec = spec(modelId)
        if (downloadJobs[modelId]?.isActive == true) return
        downloadJobs[modelId] = scope.launch {
            try {
                downloadInternal(ctx, spec)
            } finally {
                downloadJobs.remove(modelId)
            }
        }
    }

    fun cancelDownload(modelId: String) {
        downloadJobs[modelId]?.cancel()
        downloadJobs.remove(modelId)
        updateState(modelId) { state ->
            if (state.status == ModelStatus.DOWNLOADING) {
                ModelState(spec = state.spec, status = ModelStatus.NOT_INSTALLED)
            } else {
                state
            }
        }
    }

    fun delete(modelId: String) {
        val ctx = appContext ?: return
        val spec = spec(modelId)
        downloadJobs.remove(modelId)?.cancel()
        scope.launch {
            val dir = modelDir(ctx)
            runCatching { File(dir, spec.fileName).delete() }
            runCatching { File(dir, spec.fileName + ".part").delete() }
            recomputeStates(ctx)
            Log.i(TAG, "model deleted: ${spec.id}")
        }
    }

    private suspend fun downloadInternal(ctx: Context, spec: ModelSpec) {
        val dir = modelDir(ctx)
        val finalFile = File(dir, spec.fileName)
        val partFile = File(dir, spec.fileName + ".part")
        updateState(spec.id) {
            ModelState(spec = spec, status = ModelStatus.DOWNLOADING, progressPermille = 0, totalBytes = spec.approxSizeBytes)
        }
        var lastError = "下载失败"
        for (url in spec.urls) {
            currentCoroutineContext().ensureActive()
            try {
                runCatching { if (partFile.exists()) partFile.delete() }
                Log.i(TAG, "download start model=${spec.id} url=$url")
                val conn = openFollowingRedirects(url)
                try {
                    val total = conn.contentLengthLong.takeIf { it > 0L } ?: spec.approxSizeBytes
                    conn.inputStream.use { input ->
                        partFile.outputStream().use { out ->
                            val buffer = ByteArray(64 * 1024)
                            var copied = 0L
                            var lastReported = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read)
                                copied += read
                                if (copied - lastReported >= 256 * 1024L || copied >= total) {
                                    lastReported = copied
                                    val permille = ((copied * 1000L) / total).toInt().coerceIn(0, 1000)
                                    updateState(spec.id) {
                                        ModelState(
                                            spec = spec,
                                            status = ModelStatus.DOWNLOADING,
                                            downloadedBytes = copied,
                                            totalBytes = total,
                                            progressPermille = permille
                                        )
                                    }
                                }
                            }
                            out.flush()
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                val size = partFile.length()
                if (size < spec.minValidBytes) {
                    lastError = "下载文件不完整（${formatFileSize(size)}）"
                    runCatching { partFile.delete() }
                    Log.w(TAG, "download rejected model=${spec.id} size=$size")
                    continue
                }
                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    lastError = "无法保存模型文件"
                    runCatching { partFile.delete() }
                    continue
                }
                updateState(spec.id) {
                    ModelState(spec = spec, status = ModelStatus.INSTALLED, fileSizeBytes = size)
                }
                Log.i(TAG, "download ok model=${spec.id} size=$size url=$url")
                return
            } catch (ce: CancellationException) {
                runCatching { partFile.delete() }
                updateState(spec.id) { ModelState(spec = spec, status = ModelStatus.NOT_INSTALLED) }
                throw ce
            } catch (t: Throwable) {
                lastError = t.message ?: t.javaClass.simpleName
                runCatching { partFile.delete() }
                Log.w(TAG, "download attempt failed model=${spec.id} url=$url: $lastError")
            }
        }
        if (currentCoroutineContext().isActive) {
            updateState(spec.id) {
                ModelState(spec = spec, status = ModelStatus.FAILED, error = lastError)
            }
        }
    }

    private fun openFollowingRedirects(url: String, redirects: Int = 0): HttpURLConnection {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "NoteWave/0.1 (Android)")
        }
        conn.connect()
        val code = conn.responseCode
        if (code in 300..399 && redirects < 5) {
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            if (location != null) {
                val next = if (location.startsWith("http://") || location.startsWith("https://")) {
                    location
                } else {
                    URL(URL(url), location).toString()
                }
                return openFollowingRedirects(next, redirects + 1)
            }
        }
        if (code !in 200..299) {
            conn.disconnect()
            throw IOException("HTTP $code")
        }
        return conn
    }

    private fun updateState(modelId: String, transform: (ModelState) -> ModelState) {
        _states.update { list ->
            list.map { state -> if (state.spec.id == modelId) transform(state) else state }
        }
    }

    private fun requireContext(): Context =
        appContext ?: throw IllegalStateException("ModelManager 未初始化")
}

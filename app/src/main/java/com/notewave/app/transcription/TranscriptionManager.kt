package com.notewave.app.transcription

import android.content.Context
import android.util.Log
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.NoteWaveRepository
import com.notewave.app.data.entity.TranscriptionStatus
import com.notewave.app.data.entity.TranscriptionTaskEntity
import com.notewave.app.data.model.TranscriptDraft
import com.notewave.app.settings.AudioSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * 本地转写任务调度器（应用级单例，不绑定页面生命周期）。
 *
 * - 单 worker 串行执行任务：后来的任务在数据库中的状态为 WAITING，轮到它时变为 TRANSCRIBING；
 * - 长音频按 ≤30 秒流式分块读取、逐块转写，绝不把整段音频加载进内存；
 * - 每完成一块就在同一事务中保存该块分段与真实进度（processedMs/totalMs），并立即写入 Room；
 * - 取消（CANCELLED）或失败（FAILED）时保留已完成分段与 processedMs，重试从断点继续；
 * - 原始音频全程只读，任何情况下都不会删除或修改音频文件；
 * - 转写全部在 IO 线程执行，不阻塞主线程；每块结束后释放 native 上下文。
 */
object TranscriptionManager {
    private const val TAG = "NoteWaveTranscribe"
    private const val CHUNK_MAX_SECONDS = 30
    private const val CHUNK_MIN_SECONDS = 24
    private const val CHUNK_TIMEOUT_MS = 60_000L
    private const val LANGUAGE = "zh"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueMutex = Mutex()
    private val queue = ArrayDeque<String>()
    private var workerJob: Job? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var currentLectureId: String? = null

    @Volatile
    private var currentModelId: String? = null

    @Volatile
    private var cancelCurrent = false

    fun init(context: Context) {
        appContext = context.applicationContext
        scope.launch {
            runCatching {
                val recovered = repository.recoverInterruptedTranscriptions()
                if (recovered > 0) {
                    Log.i(TAG, "recovered interrupted tasks: $recovered")
                }
            }.onFailure { Log.e(TAG, "recover tasks failed", it) }
        }
    }

    fun isModelInUse(modelId: String): Boolean = currentModelId == modelId

    /**
     * 开始一次全新转写：校验模型与音频后清空旧文字稿，创建 WAITING 任务并入队。
     */
    fun startNewTask(lectureId: String, modelId: String) {
        scope.launch {
            val repo = repository
            val ctx = requireContext()
            if (isLectureActive(lectureId)) {
                Log.i(TAG, "start ignored, already active lecture=$lectureId")
                return@launch
            }
            val spec = ModelManager.spec(modelId)
            val modelFile = ModelManager.modelFile(ctx, spec.id)

            // 先校验模型，缺失/损坏时直接给出明确失败状态
            if (!modelFile.exists() || modelFile.length() < spec.minValidBytes) {
                val message = if (!modelFile.exists()) {
                    "模型未下载：${spec.displayName}，请先在模型管理中下载"
                } else {
                    "模型文件不完整或已损坏（${modelFile.length() / 1024 / 1024} MB），请重新下载"
                }
                runCatching {
                    repo.startFreshTranscriptionTask(lectureId, spec.id, 0L)
                    repo.updateTranscriptionState(lectureId, TranscriptionStatus.FAILED, 0L, 0, 0, message)
                }
                Log.w(TAG, "start failed lecture=$lectureId: $message")
                return@launch
            }

            // 校验音频（只读文件头 + 总时长，不加载整段音频）
            val audio = repo.getAudioFilesForLecture(lectureId).firstOrNull()
            if (audio == null) {
                failFresh(repo, lectureId, spec.id, "未找到音频文件，无法转写")
                return@launch
            }
            val audioFile = File(audio.filePath)
            if (!audioFile.exists()) {
                failFresh(repo, lectureId, spec.id, "音频文件不存在：${audio.filePath}")
                return@launch
            }
            var totalMs = 0L
            var audioError: String? = null
            try {
                WavChunkReader(audioFile).use { totalMs = it.totalMs }
            } catch (t: Throwable) {
                audioError = t.message ?: "音频格式不兼容"
            }
            if (audioError != null) {
                failFresh(repo, lectureId, spec.id, "音频格式不兼容：$audioError")
                return@launch
            }

            repo.startFreshTranscriptionTask(lectureId, spec.id, totalMs)
            enqueue(lectureId)
            Log.i(TAG, "task enqueued lecture=$lectureId model=${spec.id} totalMs=$totalMs")
        }
    }

    private suspend fun failFresh(
        repo: NoteWaveRepository,
        lectureId: String,
        modelId: String,
        message: String
    ) {
        runCatching {
            repo.startFreshTranscriptionTask(lectureId, modelId, 0L)
            repo.updateTranscriptionState(lectureId, TranscriptionStatus.FAILED, 0L, 0, 0, message)
        }
        Log.w(TAG, "start failed lecture=$lectureId: $message")
    }

    /**
     * 重试 / 继续：WAITING 入队；从 task.processedMs 继续，已完成分段保留。
     */
    fun retryTask(lectureId: String) {
        scope.launch {
            val repo = repository
            if (isLectureActive(lectureId)) return@launch
            val task = repo.getTranscriptionTask(lectureId) ?: return@launch
            if (task.status == TranscriptionStatus.COMPLETED) return@launch
            repo.updateTranscriptionState(
                lectureId = lectureId,
                status = TranscriptionStatus.WAITING,
                processedMs = task.processedMs,
                progressPermille = task.progressPermille,
                segmentCount = task.segmentCount,
                errorMessage = null
            )
            enqueue(lectureId)
            Log.i(TAG, "retry enqueued lecture=$lectureId from=${task.processedMs}ms segments=${task.segmentCount}")
        }
    }

    fun cancelTask(lectureId: String) {
        scope.launch {
            val repo = repository
            if (currentLectureId == lectureId) {
                cancelCurrent = true
                runCatching { WhisperBridge.requestCancel() }
                Log.i(TAG, "cancel requested (running) lecture=$lectureId")
                return@launch
            }
            val removed = queueMutex.withLock { queue.remove(lectureId) }
            if (removed) {
                val task = repo.getTranscriptionTask(lectureId)
                repo.updateTranscriptionState(
                    lectureId = lectureId,
                    status = TranscriptionStatus.CANCELLED,
                    processedMs = task?.processedMs ?: 0L,
                    progressPermille = task?.progressPermille ?: 0,
                    segmentCount = task?.segmentCount ?: 0,
                    errorMessage = null
                )
                Log.i(TAG, "cancelled queued lecture=$lectureId")
            }
        }
    }

    private suspend fun enqueue(lectureId: String) {
        queueMutex.withLock {
            if (!queue.contains(lectureId)) queue.add(lectureId)
        }
        ensureWorker()
    }

    private fun ensureWorker() {
        if (workerJob?.isActive == true) return
        workerJob = scope.launch { workerLoop() }
    }

    private suspend fun workerLoop() {
        while (true) {
            val next = queueMutex.withLock {
                if (queue.isEmpty()) null else queue.removeFirst()
            }
            if (next == null) {
                val done = queueMutex.withLock {
                    if (queue.isEmpty()) {
                        workerJob = null
                        true
                    } else {
                        false
                    }
                }
                if (done) break else continue
            }
            try {
                processTask(next)
            } catch (t: Throwable) {
                Log.e(TAG, "processTask crashed lecture=$next", t)
                runCatching { markFailed(next, "转写异常：${t.message ?: t.javaClass.simpleName}") }
                currentLectureId = null
                currentModelId = null
                cancelCurrent = false
            }
        }
    }

    private suspend fun isLectureActive(lectureId: String): Boolean {
        if (currentLectureId == lectureId) return true
        return queueMutex.withLock { queue.contains(lectureId) }
    }

    private suspend fun processTask(lectureId: String) {
        val repo = repository
        val ctx = requireContext()

        // 先清取消标志，再标记当前任务，避免与 cancelTask 竞争
        WhisperBridge.clearCancel()
        cancelCurrent = false
        currentLectureId = lectureId

        val task: TranscriptionTaskEntity = repo.getTranscriptionTask(lectureId) ?: run {
            currentLectureId = null
            return
        }
        currentModelId = task.modelId
        var processedMs = task.processedMs.coerceAtLeast(0L)
        var segmentCount = task.segmentCount.coerceAtLeast(0)
        var progressPermille = task.progressPermille.coerceIn(0, 1000)
        var contextPtr = 0L
        var reader: WavChunkReader? = null

        try {
            val audio = repo.getAudioFilesForLecture(lectureId).firstOrNull()
            if (audio == null) {
                markFailed(lectureId, "未找到音频文件，无法转写", processedMs, progressPermille, segmentCount)
                return
            }
            val audioFile = File(audio.filePath)
            if (!audioFile.exists()) {
                markFailed(lectureId, "音频文件不存在，无法转写", processedMs, progressPermille, segmentCount)
                return
            }
            val spec = ModelManager.spec(task.modelId)
            val modelFile = ModelManager.modelFile(ctx, spec.id)
            if (!modelFile.exists()) {
                markFailed(lectureId, "模型未下载：${spec.displayName}，请先在模型管理中下载", processedMs, progressPermille, segmentCount)
                return
            }
            if (modelFile.length() < spec.minValidBytes) {
                markFailed(lectureId, "模型文件不完整或已损坏：${spec.displayName}，请重新下载", processedMs, progressPermille, segmentCount)
                return
            }

            val wav = try {
                WavChunkReader(audioFile)
            } catch (t: Throwable) {
                markFailed(lectureId, "音频格式不兼容：${t.message ?: "无法读取 WAV"}", processedMs, progressPermille, segmentCount)
                return
            }
            reader = wav
            val totalMs = wav.totalMs
            if (task.totalMs != totalMs) {
                repo.updateTranscriptionTotalMs(lectureId, totalMs)
            }
            if (processedMs > totalMs) processedMs = 0L
            wav.seekToMs(processedMs)

            repo.updateTranscriptionState(
                lectureId = lectureId,
                status = TranscriptionStatus.TRANSCRIBING,
                processedMs = processedMs,
                progressPermille = progressPermille,
                segmentCount = segmentCount,
                errorMessage = null
            )
            Log.i(TAG, "task start lecture=$lectureId model=${spec.id} totalMs=$totalMs resumeFrom=${processedMs}ms existingSegments=$segmentCount")

            if (processedMs >= totalMs) {
                repo.completeTranscription(lectureId, totalMs, segmentCount)
                runCatching { repo.extractKeyPoints(lectureId) }
                    .onSuccess { count -> Log.i(TAG, "auto key points extracted lecture=$lectureId newCandidates=$count") }
                    .onFailure { Log.w(TAG, "auto key point extraction failed lecture=$lectureId", it) }
                maybeAutoDeleteAudio(repo, lectureId)
                Log.i(TAG, "task complete (already at end) lecture=$lectureId segments=$segmentCount")
                return
            }

            // 加载模型（native 内存），失败时给出“模型损坏”提示
            contextPtr = WhisperBridge.initContext(modelFile.absolutePath)
            if (contextPtr == 0L) {
                markFailed(lectureId, "模型加载失败，文件可能已损坏：${spec.displayName}，请重新下载", processedMs, progressPermille, segmentCount)
                return
            }
            val threads = minOf(6, Runtime.getRuntime().availableProcessors()).coerceAtLeast(1)

            var chunkIndex = 0
            while (true) {
                if (cancelCurrent) {
                    markCancelled(lectureId, processedMs, progressPermille, segmentCount)
                    return
                }
                val chunk = try {
                    wav.readNextChunk(maxSeconds = CHUNK_MAX_SECONDS, minSeconds = CHUNK_MIN_SECONDS)
                } catch (t: Throwable) {
                    markFailed(lectureId, "读取音频失败：${t.message ?: "文件损坏"}", processedMs, progressPermille, segmentCount)
                    return
                } ?: break
                chunkIndex++
                val chunkStartMs = chunk.startFrame * 1000L / wav.sampleRate
                val chunkEndMs = chunk.endFrame * 1000L / wav.sampleRate

                var rc = WhisperBridge.RC_ERROR
                var attempt = 0
                while (attempt < 2) {
                    attempt++
                    rc = WhisperBridge.transcribeChunk(
                        contextPtr = contextPtr,
                        numThreads = threads,
                        audioData = chunk.samples,
                        language = LANGUAGE,
                        timeoutMs = CHUNK_TIMEOUT_MS
                    )
                    if (rc == WhisperBridge.RC_TIMEOUT && attempt == 1 && !cancelCurrent) {
                        Log.w(TAG, "chunk timeout, retry once lecture=$lectureId chunk=$chunkIndex")
                        continue
                    }
                    break
                }

                if (cancelCurrent || rc == WhisperBridge.RC_CANCELLED) {
                    markCancelled(lectureId, processedMs, progressPermille, segmentCount)
                    Log.i(TAG, "task cancelled lecture=$lectureId chunk=$chunkIndex processedMs=$processedMs segments=$segmentCount")
                    return
                }
                if (rc == WhisperBridge.RC_TIMEOUT) {
                    markFailed(lectureId, "转写超时（第 $chunkIndex 段重试后仍未完成）", processedMs, progressPermille, segmentCount)
                    return
                }
                if (rc != WhisperBridge.RC_OK) {
                    markFailed(lectureId, "转写引擎返回错误（错误码 $rc，第 $chunkIndex 段）", processedMs, progressPermille, segmentCount)
                    return
                }

                // 读取本块的 whisper 分段（时间戳为相对本块的 10ms 单位，转换为绝对毫秒）
                val segCount = WhisperBridge.getSegmentCount(contextPtr)
                val drafts = ArrayList<TranscriptDraft>(segCount)
                for (i in 0 until segCount) {
                    val text = String(WhisperBridge.getTextSegment(contextPtr, i), Charsets.UTF_8).trim()
                    if (text.isEmpty()) continue
                    val t0 = WhisperBridge.getSegmentT0(contextPtr, i)
                    val t1 = WhisperBridge.getSegmentT1(contextPtr, i)
                    val startAbs = (chunkStartMs + t0 * 10L).coerceIn(chunkStartMs, chunkEndMs)
                    val endAbs = (chunkStartMs + t1 * 10L).coerceIn(startAbs, chunkEndMs)
                    drafts.add(TranscriptDraft(startAbs, endAbs, text))
                }

                val newSegmentCount = segmentCount + drafts.size
                val newProcessedMs = chunkEndMs
                val newProgress = ((chunk.endFrame * 1000L) / wav.totalFrames).toInt().coerceIn(0, 1000)

                repo.saveTranscriptionChunk(
                    lectureId = lectureId,
                    segments = drafts,
                    processedMs = newProcessedMs,
                    progressPermille = newProgress,
                    segmentCount = newSegmentCount
                )
                segmentCount = newSegmentCount
                processedMs = newProcessedMs
                progressPermille = newProgress
                Log.i(
                    TAG,
                    "chunk done lecture=$lectureId chunk=$chunkIndex range=${chunkStartMs}-${chunkEndMs}ms " +
                        "newSegments=${drafts.size} totalSegments=$segmentCount progress=$progressPermille/1000"
                )
                if (wav.currentFrame >= wav.totalFrames) break
            }

            if (cancelCurrent) {
                markCancelled(lectureId, processedMs, progressPermille, segmentCount)
                return
            }
            repo.completeTranscription(lectureId, wav.totalMs, segmentCount)
            Log.i(TAG, "task complete lecture=$lectureId totalMs=${wav.totalMs} segments=$segmentCount model=${spec.id}")
            // 阶段 7：转写完成后自动生成本地重点候选；提取失败不影响录音与转写结果
            runCatching { repo.extractKeyPoints(lectureId) }
                .onSuccess { count -> Log.i(TAG, "auto key points extracted lecture=$lectureId newCandidates=$count") }
                .onFailure { Log.w(TAG, "auto key point extraction failed lecture=$lectureId", it) }
            maybeAutoDeleteAudio(repo, lectureId)
        } catch (t: Throwable) {
            if (cancelCurrent) {
                runCatching { markCancelled(lectureId, processedMs, progressPermille, segmentCount) }
                Log.i(TAG, "task cancelled via exception lecture=$lectureId")
            } else {
                Log.e(TAG, "task error lecture=$lectureId", t)
                markFailed(
                    lectureId,
                    "转写异常：${t.message ?: t.javaClass.simpleName}",
                    processedMs,
                    progressPermille,
                    segmentCount
                )
            }
        } finally {
            runCatching { reader?.close() }
            if (contextPtr != 0L) {
                runCatching { WhisperBridge.freeContext(contextPtr) }
            }
            WhisperBridge.clearCancel()
            currentLectureId = null
            currentModelId = null
            cancelCurrent = false
        }
    }

    /**
     * 仅当用户在设置中主动开启「转写完成后自动删除原始录音」时，才会在转写成功后删除音频；
     * 文字稿、重点、个人笔记始终保留。默认关闭（保留原始录音）。
     */
    private suspend fun maybeAutoDeleteAudio(repo: NoteWaveRepository, lectureId: String) {
        if (!AudioSettings.autoDeleteAfterTranscription.value) return
        runCatching {
            val removed = repo.deleteAudioFilesForLecture(lectureId)
            Log.i(TAG, "auto-deleted audio per user setting lecture=$lectureId removed=$removed")
        }.onFailure { Log.w(TAG, "auto delete audio after transcription failed lecture=$lectureId", it) }
    }

    private suspend fun markCancelled(
        lectureId: String,
        processedMs: Long,
        progressPermille: Int,
        segmentCount: Int
    ) {
        runCatching {
            repository.updateTranscriptionState(
                lectureId = lectureId,
                status = TranscriptionStatus.CANCELLED,
                processedMs = processedMs,
                progressPermille = progressPermille,
                segmentCount = segmentCount,
                errorMessage = null
            )
        }
    }

    private suspend fun markFailed(
        lectureId: String,
        message: String,
        processedMs: Long,
        progressPermille: Int,
        segmentCount: Int
    ) {
        runCatching {
            repository.updateTranscriptionState(
                lectureId = lectureId,
                status = TranscriptionStatus.FAILED,
                processedMs = processedMs,
                progressPermille = progressPermille,
                segmentCount = segmentCount,
                errorMessage = message
            )
        }
        Log.w(TAG, "task failed lecture=$lectureId: $message")
    }

    private suspend fun markFailed(lectureId: String, message: String) {
        val task = runCatching { repository.getTranscriptionTask(lectureId) }.getOrNull()
        markFailed(
            lectureId = lectureId,
            message = message,
            processedMs = task?.processedMs ?: 0L,
            progressPermille = task?.progressPermille ?: 0,
            segmentCount = task?.segmentCount ?: 0
        )
    }

    private val repository: NoteWaveRepository
        get() = (requireContext() as NoteWaveApplication).repository

    private fun requireContext(): Context =
        appContext ?: throw IllegalStateException("TranscriptionManager 未初始化")
}

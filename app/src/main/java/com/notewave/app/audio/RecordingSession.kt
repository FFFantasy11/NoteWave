package com.notewave.app.audio

import android.content.Context
import android.util.Log
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.NoteWaveRepository
import com.notewave.app.data.model.RecordingMarkerDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class RecordingMarkInfo(
    val id: Int,
    val timeMs: Long,
    val label: String
)

sealed interface RecordingState {
    data object Idle : RecordingState

    data class Starting(
        val courseId: String,
        val lectureTitle: String
    ) : RecordingState

    data class Recording(
        val lectureId: String,
        val audioFileId: Long,
        val courseId: String,
        val courseName: String,
        val lectureTitle: String,
        val startTime: Long,
        val elapsedMs: Long = 0L,
        val isPaused: Boolean = false,
        val marks: List<RecordingMarkInfo> = emptyList(),
        val sampleRate: Int,
        val outputPath: String,
        val fileSizeBytes: Long = 0L
    ) : RecordingState

    data class Saved(
        val lectureId: String,
        val lectureTitle: String,
        val durationMs: Long,
        val filePath: String,
        val fileSizeBytes: Long,
        val sampleRate: Int,
        val warning: String? = null
    ) : RecordingState

    data class Failed(
        val message: String,
        val partialFilePath: String? = null
    ) : RecordingState
}

/**
 * 全局唯一的录音会话管理器（与前台服务同进程）。
 *
 * - 真正持有 [AudioRecorder]，按块写入 WAV 文件；
 * - 录音开始时就在 Room 创建课堂 + 音频元数据记录，并每 5 秒更新一次时长和文件大小；
 * - 结束/异常时封好 WAV 头、写入最终时长、文件大小和全部录音标记；
 * - 全程不会删除音频文件。
 */
object RecordingSession {
    private const val TAG = "NoteWaveRec"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stopMutex = Mutex()

    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private var recorder: AudioRecorder? = null
    private var repository: NoteWaveRepository? = null
    private var tickerJob: Job? = null
    private var resetJob: Job? = null

    val isActive: Boolean
        get() = _state.value is RecordingState.Recording || _state.value is RecordingState.Starting

    suspend fun start(
        context: Context,
        courseId: String,
        courseName: String,
        lectureTitle: String
    ) = withContext(Dispatchers.IO) {
        stopMutex.withLock {
            val current = _state.value
            if (current is RecordingState.Recording || current is RecordingState.Starting) {
                Log.i(TAG, "start ignored | already active")
                return@withLock
            }
            resetJob?.cancel()
            resetJob = null

            val appContext = context.applicationContext
            val repo = (appContext as NoteWaveApplication).repository
            repository = repo
            val title = lectureTitle.trim().ifEmpty { "未命名课堂" }
            _state.value = RecordingState.Starting(courseId = courseId, lectureTitle = title)

            val recordingsDir = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "recordings")
            if (!recordingsDir.exists()) recordingsDir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val unique = UUID.randomUUID().toString().take(8)
            val outputFile = File(recordingsDir, "rec_${stamp}_$unique.wav")

            val newRecorder = AudioRecorder(outputFile)
            val started = try {
                newRecorder.start()
            } catch (t: Throwable) {
                Log.e(TAG, "recorder start threw", t)
                false
            }
            if (!started) {
                val message = newRecorder.error ?: "无法启动录音"
                runCatching {
                    if (outputFile.exists() && outputFile.length() <= WavFileWriter.HEADER_SIZE.toLong()) {
                        outputFile.delete()
                    }
                }
                _state.value = RecordingState.Failed(message = message)
                Log.e(TAG, "start failed | $message")
                return@withLock
            }

            recorder = newRecorder
            val startTime = System.currentTimeMillis()
            val ids = try {
                repo.createRecordingLecture(
                    courseId = courseId,
                    title = title,
                    startTime = startTime,
                    audioFilePath = outputFile.absolutePath,
                    format = "wav"
                )
            } catch (t: Throwable) {
                // 数据库写入失败：封好已写入的音频并保留文件，不删除
                val result = newRecorder.stop()
                recorder = null
                _state.value = RecordingState.Failed(
                    message = "保存课堂记录失败：${t.message ?: t.javaClass.simpleName}",
                    partialFilePath = result.file.absolutePath
                )
                Log.e(TAG, "createRecordingLecture failed", t)
                return@withLock
            }
            val lectureId = ids.first
            val audioId = ids.second

            _state.value = RecordingState.Recording(
                lectureId = lectureId,
                audioFileId = audioId,
                courseId = courseId,
                courseName = courseName,
                lectureTitle = title,
                startTime = startTime,
                elapsedMs = 0L,
                isPaused = false,
                marks = emptyList(),
                sampleRate = newRecorder.sampleRate,
                outputPath = outputFile.absolutePath,
                fileSizeBytes = outputFile.length()
            )
            Log.i(
                TAG,
                "start ok | lectureId=$lectureId | audioId=$audioId | course=$courseName | title=$title" +
                    " | sampleRate=${newRecorder.sampleRate}"
            )
            startTicker(repo, lectureId, audioId)
        }
    }

    private fun startTicker(
        repo: NoteWaveRepository,
        lectureId: String,
        audioId: Long
    ) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var lastDbUpdate = System.currentTimeMillis()
            while (isActive) {
                delay(250L)
                val activeRecorder = recorder ?: break
                val current = _state.value as? RecordingState.Recording ?: continue
                val elapsed = activeRecorder.recordedMs
                val fileSize = runCatching { File(current.outputPath).length() }.getOrDefault(0L)
                _state.update { state ->
                    if (state is RecordingState.Recording) {
                        state.copy(elapsedMs = elapsed, fileSizeBytes = fileSize)
                    } else {
                        state
                    }
                }
                if (activeRecorder.hasError) {
                    val error = activeRecorder.error ?: "未知错误"
                    Log.w(TAG, "recorder error detected: $error")
                    scope.launch {
                        stopMutex.withLock {
                            stopAndSaveInternalLocked("录音异常中断，已保留已写入的音频：$error")
                        }
                    }
                    break
                }
                val now = System.currentTimeMillis()
                if (now - lastDbUpdate >= 5000L) {
                    lastDbUpdate = now
                    runCatching {
                        repo.updateRecordingProgress(lectureId, audioId, elapsed, fileSize)
                    }
                }
            }
        }
    }

    fun pause() {
        val activeRecorder = recorder ?: return
        activeRecorder.pause()
        _state.update { state ->
            if (state is RecordingState.Recording) state.copy(isPaused = true) else state
        }
        Log.i(TAG, "pause ok")
    }

    fun resume() {
        val activeRecorder = recorder ?: return
        activeRecorder.resume()
        _state.update { state ->
            if (state is RecordingState.Recording) state.copy(isPaused = false) else state
        }
        Log.i(TAG, "resume ok")
    }

    fun addMark() {
        _state.update { state ->
            if (state is RecordingState.Recording) {
                val id = state.marks.size + 1
                val timeMs = recorder?.recordedMs ?: state.elapsedMs
                state.copy(
                    marks = state.marks + RecordingMarkInfo(
                        id = id,
                        timeMs = timeMs,
                        label = "重点标记 $id"
                    )
                )
            } else {
                state
            }
        }
        val marks = (_state.value as? RecordingState.Recording)?.marks
        Log.i(TAG, "mark ok | count=${marks?.size ?: 0} | lastMs=${marks?.lastOrNull()?.timeMs ?: 0L}")
    }

    suspend fun stopAndSave() = withContext(Dispatchers.IO) {
        stopMutex.withLock {
            stopAndSaveInternalLocked(null)
        }
    }

    private suspend fun stopAndSaveInternalLocked(warning: String?): RecordingState {
        val current = _state.value as? RecordingState.Recording ?: return _state.value
        tickerJob?.cancel()
        tickerJob = null
        val activeRecorder = recorder ?: return _state.value
        recorder = null

        val result = activeRecorder.stop()
        val repo = repository
        val finalWarning = warning ?: result.errorMessage
        val savedState: RecordingState = if (repo != null && (result.durationMs > 0L || result.sizeBytes > WavFileWriter.HEADER_SIZE.toLong())) {
            try {
                repo.finalizeRecording(
                    lectureId = current.lectureId,
                    audioId = current.audioFileId,
                    durationMs = result.durationMs,
                    sizeBytes = result.sizeBytes,
                    markers = current.marks.map { RecordingMarkerDraft(timeMs = it.timeMs, label = it.label) }
                )
                Log.i(
                    TAG,
                    "stop ok | lectureId=${current.lectureId} | durationMs=${result.durationMs}" +
                        " | sizeBytes=${result.sizeBytes} | sampleRate=${result.sampleRate}" +
                        " | marks=${current.marks.size}" +
                        " | warning=$finalWarning"
                )
                RecordingState.Saved(
                    lectureId = current.lectureId,
                    lectureTitle = current.lectureTitle,
                    durationMs = result.durationMs,
                    filePath = result.file.absolutePath,
                    fileSizeBytes = result.sizeBytes,
                    sampleRate = result.sampleRate,
                    warning = finalWarning
                )
            } catch (t: Throwable) {
                Log.e(TAG, "finalizeRecording failed", t)
                RecordingState.Failed(
                    message = "保存录音记录失败：${t.message ?: t.javaClass.simpleName}；音频文件已保留",
                    partialFilePath = result.file.absolutePath
                )
            }
        } else {
            Log.w(TAG, "stop with no usable audio | ${finalWarning ?: "empty"}")
            RecordingState.Failed(
                message = finalWarning ?: "没有录到有效音频",
                partialFilePath = result.file.absolutePath
            )
        }
        _state.value = savedState
        if (savedState is RecordingState.Saved) {
            scheduleAutoReset()
        }
        return savedState
    }

    private fun scheduleAutoReset() {
        resetJob?.cancel()
        resetJob = scope.launch {
            delay(6000L)
            if (_state.value is RecordingState.Saved) {
                _state.value = RecordingState.Idle
            }
        }
    }

    fun clearSaved() {
        if (_state.value is RecordingState.Saved) {
            resetJob?.cancel()
            resetJob = null
            _state.value = RecordingState.Idle
        }
    }

    fun clearFailed() {
        if (_state.value is RecordingState.Failed) {
            resetJob?.cancel()
            resetJob = null
            _state.value = RecordingState.Idle
        }
    }

    /** 供调试/测试使用：强制把当前状态清空（不影响正在进行的录音时不做处理）。 */
    fun clearIfIdle() {
        if (_state.value is RecordingState.Saved || _state.value is RecordingState.Failed) {
            resetJob?.cancel()
            resetJob = null
            _state.value = RecordingState.Idle
        }
    }
}

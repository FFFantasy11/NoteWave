package com.notewave.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class AudioRecorderResult(
    val file: File,
    val durationMs: Long,
    val sizeBytes: Long,
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val errorMessage: String?
)

/**
 * 基于 AudioRecord 的 PCM 16-bit 单声道录音器。
 *
 * - 优先 16kHz，设备不支持时按 [PREFERRED_SAMPLE_RATES] 顺序尝试兼容采样率；
 * - 读取缓冲区固定大小，边读边写入 [WavFileWriter]，不会把整段录音放在内存里；
 * - 暂停时停止 AudioRecord 采集，继续时重新开始采集并追加写入同一个 WAV 文件；
 * - 任何异常都会记录错误信息，[stop] 时仍会把已写入数据封成可播放的 WAV。
 */
class AudioRecorder(private val outputFile: File) {

    private var audioRecord: AudioRecord? = null
    private var writer: WavFileWriter? = null
    private var thread: Thread? = null

    @Volatile
    private var running = false

    @Volatile
    private var paused = false

    @Volatile
    private var captureActive = false

    @Volatile
    private var errorMessage: String? = null

    private val pcmBytes = AtomicLong(0L)
    private var bufferSizeBytes = 0

    var sampleRate: Int = 0
        private set

    val channels: Int get() = CHANNELS
    val bitsPerSample: Int get() = BITS_PER_SAMPLE

    val recordedMs: Long
        get() {
            if (sampleRate <= 0) return 0L
            val bytesPerSecond = sampleRate.toLong() * CHANNELS * BITS_PER_SAMPLE / 8
            return pcmBytes.get() * 1000L / bytesPerSecond
        }

    val hasError: Boolean get() = errorMessage != null
    val error: String? get() = errorMessage

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val record = try {
            createAudioRecord()
        } catch (t: Throwable) {
            errorMessage = "无法创建录音器：${t.message ?: t.javaClass.simpleName}"
            null
        } ?: return false

        val wavWriter = try {
            WavFileWriter(outputFile, sampleRate, CHANNELS, BITS_PER_SAMPLE)
        } catch (t: Throwable) {
            runCatching { record.release() }
            errorMessage = "无法创建录音文件：${t.message ?: t.javaClass.simpleName}"
            return false
        }

        try {
            record.startRecording()
        } catch (t: Throwable) {
            runCatching { record.release() }
            runCatching { wavWriter.finish() }
            errorMessage = "麦克风启动失败：${t.message ?: t.javaClass.simpleName}"
            return false
        }
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            runCatching { record.release() }
            runCatching { wavWriter.finish() }
            errorMessage = "麦克风启动失败：录音设备未就绪"
            return false
        }

        audioRecord = record
        writer = wavWriter
        captureActive = true
        running = true
        thread = Thread({ readLoop(record, wavWriter) }, "NoteWave-AudioRecord").apply {
            isDaemon = true
            start()
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(): AudioRecord? {
        for (rate in PREFERRED_SAMPLE_RATES) {
            val minBuffer = try {
                AudioRecord.getMinBufferSize(rate, CHANNEL_CONFIG, ENCODING)
            } catch (t: Throwable) {
                continue
            }
            if (minBuffer <= 0) continue
            // 至少约 200ms 的缓冲，避免欠载
            val minByDuration = rate * CHANNELS * BITS_PER_SAMPLE / 8 / 5
            val bufferSize = maxOf(minBuffer * 2, minByDuration)
            val record = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    rate,
                    CHANNEL_CONFIG,
                    ENCODING,
                    bufferSize
                )
            } catch (t: Throwable) {
                continue
            }
            if (record.state == AudioRecord.STATE_INITIALIZED) {
                sampleRate = rate
                bufferSizeBytes = bufferSize
                return record
            }
            runCatching { record.release() }
        }
        errorMessage = "当前设备没有可用的录音采样率"
        return null
    }

    private fun readLoop(record: AudioRecord, wavWriter: WavFileWriter) {
        val buffer = ByteArray(4096)
        try {
            while (running) {
                if (paused) {
                    if (captureActive) {
                        runCatching { record.stop() }
                        captureActive = false
                    }
                    Thread.sleep(30L)
                    continue
                }
                if (!captureActive) {
                    try {
                        record.startRecording()
                        captureActive = true
                    } catch (t: Throwable) {
                        errorMessage = "继续录音失败：${t.message ?: t.javaClass.simpleName}"
                        break
                    }
                }
                val read = try {
                    record.read(buffer, 0, buffer.size)
                } catch (t: Throwable) {
                    if (running) errorMessage = "录音读取异常：${t.message ?: t.javaClass.simpleName}"
                    break
                }
                if (read > 0) {
                    wavWriter.write(buffer, 0, read)
                    pcmBytes.addAndGet(read.toLong())
                } else if (read < 0) {
                    if (running) errorMessage = "录音读取失败（错误码 $read）"
                    break
                }
            }
        } catch (t: Throwable) {
            if (running) errorMessage = "录音过程出现异常：${t.message ?: t.javaClass.simpleName}"
        }
    }

    fun pause() {
        paused = true
    }

    fun resume() {
        paused = false
    }

    fun stop(): AudioRecorderResult {
        running = false
        val record = audioRecord
        if (captureActive) {
            runCatching { record?.stop() }
            captureActive = false
        }
        thread?.let { worker ->
            runCatching { worker.join(1500L) }
        }
        thread = null

        val wavWriter = writer
        try {
            wavWriter?.finish()
        } catch (t: Throwable) {
            if (errorMessage == null) {
                errorMessage = "保存音频时出错：${t.message ?: t.javaClass.simpleName}"
            }
        }
        val fileSize = runCatching { outputFile.length() }.getOrDefault(0L)
        runCatching { record?.release() }
        audioRecord = null
        writer = null

        return AudioRecorderResult(
            file = outputFile,
            durationMs = recordedMs,
            sizeBytes = fileSize,
            sampleRate = sampleRate,
            channels = CHANNELS,
            bitsPerSample = BITS_PER_SAMPLE,
            errorMessage = errorMessage
        )
    }

    companion object {
        /** 优先 16kHz，其次按常见设备支持的采样率依次回退 */
        val PREFERRED_SAMPLE_RATES = intArrayOf(16000, 44100, 48000, 22050, 8000)
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16
    }
}

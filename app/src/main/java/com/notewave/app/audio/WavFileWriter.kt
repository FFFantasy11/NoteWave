package com.notewave.app.audio

import java.io.File
import java.io.RandomAccessFile

/**
 * 流式 WAV 写入器：16-bit PCM 小端，边录边写，不在内存中缓存整段音频。
 *
 * 每秒（数据量每增加 1 秒）重写一次 WAV 头中的 RIFF/data 长度字段并 seek 回文件末尾，
 * 这样即使录音过程中发生异常或被系统终止，已经写入的音频文件仍然可以被播放器识别和播放。
 */
class WavFileWriter(
    private val file: File,
    val sampleRate: Int,
    val channels: Int = 1,
    val bitsPerSample: Int = 16
) {
    private val randomAccessFile = RandomAccessFile(file, "rw")
    private val bytesPerFrame = channels * bitsPerSample / 8
    private val headerUpdateIntervalBytes = sampleRate.toLong() * bytesPerFrame
    private var dataBytes = 0L
    private var lastHeaderUpdateBytes = 0L

    init {
        require(sampleRate > 0) { "sampleRate must be > 0" }
        randomAccessFile.setLength(0L)
        writeHeader(0L)
        randomAccessFile.seek(HEADER_SIZE.toLong())
    }

    val dataSizeBytes: Long get() = dataBytes

    @Synchronized
    fun write(buffer: ByteArray, offset: Int, length: Int) {
        if (length <= 0) return
        val alignedLength = length - (length % bytesPerFrame)
        if (alignedLength <= 0) return
        randomAccessFile.seek(HEADER_SIZE + dataBytes)
        randomAccessFile.write(buffer, offset, alignedLength)
        dataBytes += alignedLength
        if (dataBytes - lastHeaderUpdateBytes >= headerUpdateIntervalBytes) {
            updateHeaderLocked()
        }
    }

    @Synchronized
    fun updateHeader() {
        updateHeaderLocked()
    }

    private fun updateHeaderLocked() {
        val endPosition = HEADER_SIZE + dataBytes
        randomAccessFile.seek(0L)
        writeHeader(dataBytes)
        randomAccessFile.seek(endPosition)
        lastHeaderUpdateBytes = dataBytes
    }

    @Synchronized
    fun finish() {
        runCatching { updateHeaderLocked() }
        runCatching { randomAccessFile.fd.sync() }
        runCatching { randomAccessFile.close() }
    }

    private fun writeHeader(dataSize: Long) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val header = ByteArray(HEADER_SIZE)
        putAscii(header, 0, "RIFF")
        putIntLE(header, 4, (36L + dataSize).toInt())
        putAscii(header, 8, "WAVE")
        putAscii(header, 12, "fmt ")
        putIntLE(header, 16, 16)
        putShortLE(header, 20, 1) // PCM
        putShortLE(header, 22, channels)
        putIntLE(header, 24, sampleRate)
        putIntLE(header, 28, byteRate)
        putShortLE(header, 32, blockAlign)
        putShortLE(header, 34, bitsPerSample)
        putAscii(header, 36, "data")
        putIntLE(header, 40, dataSize.toInt())
        randomAccessFile.write(header, 0, HEADER_SIZE)
    }

    private fun putAscii(target: ByteArray, offset: Int, text: String) {
        text.forEachIndexed { index, ch -> target[offset + index] = ch.code.toByte() }
    }

    private fun putIntLE(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value and 0xFF).toByte()
        target[offset + 1] = ((value shr 8) and 0xFF).toByte()
        target[offset + 2] = ((value shr 16) and 0xFF).toByte()
        target[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private fun putShortLE(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value and 0xFF).toByte()
        target[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }

    companion object {
        const val HEADER_SIZE = 44
    }
}

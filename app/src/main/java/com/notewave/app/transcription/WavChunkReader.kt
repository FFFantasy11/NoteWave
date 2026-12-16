package com.notewave.app.transcription

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.max
import kotlin.math.min

class WavFormatException(message: String) : Exception(message)

data class WavChunk(
    val samples: FloatArray,
    val startFrame: Long,
    val endFrame: Long
)

/**
 * 流式 WAV 分块读取器：
 * - 只解析文件头，不一次性加载整段音频；
 * - 仅支持 whisper.cpp 需要的 16 kHz / 16-bit PCM（单声道或双声道）；
 * - 每块最多 30 秒，在块尾 6 秒内寻找能量最低的 20ms 位置切分，尽量避免把句子切断；
 * - 每块只占用约 2MB 内存，适合 1 小时以上的长录音。
 */
class WavChunkReader(file: File) : Closeable {

    private data class Header(
        val dataOffset: Long,
        val dataSize: Long,
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int
    )

    private val raf: RandomAccessFile
    private val header: Header

    init {
        val r = RandomAccessFile(file, "r")
        raf = r
        header = try {
            parseHeader(r)
        } catch (t: Throwable) {
            runCatching { r.close() }
            throw t
        }
    }

    val sampleRate: Int get() = header.sampleRate
    val channels: Int get() = header.channels
    val bitsPerSample: Int get() = header.bitsPerSample
    val totalFrames: Long = header.dataSize / (header.channels * 2)
    val totalMs: Long = totalFrames * 1000L / header.sampleRate

    var currentFrame: Long = 0L
        private set

    val currentMs: Long get() = currentFrame * 1000L / header.sampleRate

    fun seekToMs(ms: Long) {
        val frame = ms.coerceAtLeast(0L) * header.sampleRate / 1000L
        currentFrame = frame.coerceIn(0L, totalFrames)
    }

    /**
     * 读取下一块（<= maxSeconds 秒）。返回 null 表示已到结尾。
     */
    fun readNextChunk(maxSeconds: Int = 30, minSeconds: Int = 24): WavChunk? {
        if (currentFrame >= totalFrames) return null
        val chunkStart = currentFrame
        val remaining = totalFrames - chunkStart
        val maxFrames = header.sampleRate.toLong() * maxSeconds
        val readFrames = min(remaining, maxFrames).toInt()
        if (readFrames <= 0) return null

        val bytesPerFrame = header.channels * 2
        val byteCount = readFrames * bytesPerFrame
        val bytes = ByteArray(byteCount)
        val fileOffset = header.dataOffset + chunkStart * bytesPerFrame
        try {
            raf.seek(fileOffset)
            raf.readFully(bytes, 0, byteCount)
        } catch (t: Throwable) {
            throw WavFormatException("读取音频数据失败（文件可能不完整）：${t.message ?: t.javaClass.simpleName}")
        }

        val samples = decodePcm16(bytes, readFrames, header.channels)
        var chosenFrames = readFrames
        val isNotLastFullChunk = chunkStart + readFrames < totalFrames && readFrames == maxFrames.toInt()
        if (isNotLastFullChunk) {
            val minFrames = header.sampleRate * minSeconds
            chosenFrames = findQuietCutFrame(samples, minFrames, readFrames, header.sampleRate)
        }

        currentFrame = chunkStart + chosenFrames
        val outSamples = if (chosenFrames == samples.size) samples else samples.copyOf(chosenFrames)
        return WavChunk(samples = outSamples, startFrame = chunkStart, endFrame = currentFrame)
    }

    private fun decodePcm16(bytes: ByteArray, frames: Int, channels: Int): FloatArray {
        val out = FloatArray(frames)
        if (channels == 1) {
            var i = 0
            var j = 0
            while (i < frames) {
                val lo = bytes[j].toInt() and 0xFF
                val hi = bytes[j + 1].toInt()
                val s = (hi shl 8) or lo
                out[i] = (s / 32768.0f).coerceIn(-1f, 1f)
                i++
                j += 2
            }
        } else {
            var i = 0
            var j = 0
            while (i < frames) {
                val lLo = bytes[j].toInt() and 0xFF
                val lHi = bytes[j + 1].toInt()
                val rLo = bytes[j + 2].toInt() and 0xFF
                val rHi = bytes[j + 3].toInt()
                val l = (lHi shl 8) or lLo
                val r = (rHi shl 8) or rLo
                out[i] = (((l + r) / 2.0f) / 32768.0f).coerceIn(-1f, 1f)
                i++
                j += 4
            }
        }
        return out
    }

    /**
     * 在块尾 6 秒内找能量最低的 20ms 帧作为切分点，且切分点不早于 minFrames，也不超过 maxFrames。
     */
    private fun findQuietCutFrame(samples: FloatArray, minFrames: Int, maxFrames: Int, sampleRate: Int): Int {
        val frameSize = max(1, sampleRate / 50) // 20ms
        val scanStart = max(minFrames, maxFrames - sampleRate * 6)
        var bestCut = maxFrames
        var bestEnergy = Double.MAX_VALUE
        var pos = scanStart
        while (pos + frameSize <= maxFrames) {
            var energy = 0.0
            var i = 0
            while (i < frameSize) {
                val v = samples[pos + i].toDouble()
                energy += v * v
                i++
            }
            if (energy < bestEnergy) {
                bestEnergy = energy
                bestCut = pos + frameSize
            }
            pos += frameSize
        }
        return bestCut.coerceIn(minFrames, maxFrames)
    }

    override fun close() {
        runCatching { raf.close() }
    }

    companion object {
        private fun parseHeader(raf: RandomAccessFile): Header {
            val fileLen = raf.length()
            if (fileLen < 44L) throw WavFormatException("音频文件过小或已损坏")
            raf.seek(0L)
            val riff = ByteArray(12)
            raf.readFully(riff)
            if (String(riff, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(riff, 8, 4, Charsets.US_ASCII) != "WAVE"
            ) {
                throw WavFormatException("不是有效的 WAV 文件（缺少 RIFF/WAVE 头）")
            }

            var audioFormat = -1
            var channels = -1
            var sampleRate = -1
            var bitsPerSample = -1
            var dataOffset = -1L
            var dataSize = -1L

            var pos = 12L
            while (pos + 8L <= fileLen) {
                raf.seek(pos)
                val chunkHeader = ByteArray(8)
                raf.readFully(chunkHeader)
                val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                val size = leInt(chunkHeader, 4).toLong() and 0xFFFFFFFFL
                val body = pos + 8L
                if (id == "fmt ") {
                    if (size < 16L || body + 16L > fileLen) throw WavFormatException("WAV 格式块损坏")
                    val fmt = ByteArray(16)
                    raf.readFully(fmt)
                    audioFormat = leShort(fmt, 0)
                    channels = leShort(fmt, 2)
                    sampleRate = leInt(fmt, 4)
                    bitsPerSample = leShort(fmt, 14)
                } else if (id == "data") {
                    dataOffset = body
                    dataSize = min(size, fileLen - body)
                    break
                }
                pos = body + size + (size and 1L)
            }

            if (dataOffset < 0 || dataSize <= 0) throw WavFormatException("WAV 文件缺少音频数据块")
            if (audioFormat != 1) throw WavFormatException("不支持的音频编码（仅支持 PCM）")
            if (bitsPerSample != 16) throw WavFormatException("不支持的位深：${bitsPerSample}-bit（仅支持 16-bit PCM）")
            if (sampleRate != 16000) throw WavFormatException("不支持的采样率：${sampleRate} Hz（whisper.cpp 需要 16000 Hz）")
            if (channels != 1 && channels != 2) throw WavFormatException("不支持的声道数：$channels（仅支持单声道/双声道）")

            return Header(dataOffset, dataSize, sampleRate, channels, bitsPerSample)
        }

        private fun leShort(b: ByteArray, offset: Int): Int {
            return (b[offset].toInt() and 0xFF) or (b[offset + 1].toInt() shl 8)
        }

        private fun leInt(b: ByteArray, offset: Int): Int {
            return (b[offset].toInt() and 0xFF) or
                ((b[offset + 1].toInt() and 0xFF) shl 8) or
                ((b[offset + 2].toInt() and 0xFF) shl 16) or
                ((b[offset + 3].toInt() and 0xFF) shl 24)
        }
    }
}

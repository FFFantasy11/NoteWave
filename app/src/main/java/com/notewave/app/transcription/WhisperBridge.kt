package com.notewave.app.transcription

/**
 * whisper.cpp 的 JNI 桥接（libnotewave_whisper.so）。
 * 复用阶段 1 验证过的参数：中文、GREEDY、best_of=1、temperature=0、no_context=true、
 * 简体中文 initial_prompt、单块 180 秒硬超时。
 */
internal object WhisperBridge {

    const val RC_OK = 0
    const val RC_ERROR = -1
    const val RC_BAD_ARGS = -2
    const val RC_CANCELLED = -3
    const val RC_TIMEOUT = -4

    init {
        System.loadLibrary("notewave_whisper")
    }

    external fun initContext(modelPath: String): Long

    external fun freeContext(contextPtr: Long)

    /**
     * 转写一段 16 kHz 单声道 PCM float 音频（≤30 秒）。
     * 返回 0 成功 / -1 失败 / -2 参数错误 / -3 已取消 / -4 超时。
     */
    external fun transcribeChunk(
        contextPtr: Long,
        numThreads: Int,
        audioData: FloatArray,
        language: String,
        timeoutMs: Long
    ): Int

    external fun requestCancel()

    external fun clearCancel()

    external fun getSegmentCount(contextPtr: Long): Int

    /** 原始 UTF-8 字节，使用 UTF-8 解码并替换非法字节。 */
    external fun getTextSegment(contextPtr: Long, index: Int): ByteArray

    /** whisper 的 10ms 单位（百分之一秒） */
    external fun getSegmentT0(contextPtr: Long, index: Int): Long

    external fun getSegmentT1(contextPtr: Long, index: Int): Long

    external fun getSystemInfo(): String
}

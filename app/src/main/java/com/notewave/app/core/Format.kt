package com.notewave.app.core

import java.util.Locale

/**
 * 文件大小展示：B / KB / MB。
 */
fun formatFileSize(bytes: Long): String {
    if (bytes < 0) return "0 B"
    if (bytes < 1024L) return "$bytes B"
    if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

/**
 * 采样率展示：16000 -> "16 kHz"，44100 -> "44.1 kHz"。
 */
fun formatSampleRate(sampleRate: Int): String {
    if (sampleRate <= 0) return "未知采样率"
    return if (sampleRate % 1000 == 0) {
        "${sampleRate / 1000} kHz"
    } else {
        String.format(Locale.US, "%.1f kHz", sampleRate / 1000f)
    }
}

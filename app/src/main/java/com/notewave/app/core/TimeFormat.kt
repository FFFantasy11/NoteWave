package com.notewave.app.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 把秒数格式化成 MM:SS 或 HH:MM:SS。
 */
fun formatDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val seconds = safe % 60
    return if (hours > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/**
 * 课堂时长展示，例如 "46 分钟"（输入秒数）。
 */
fun formatMinutesLabel(totalSeconds: Int): String {
    val minutes = (totalSeconds + 30) / 60
    return "$minutes 分钟"
}

/**
 * 课堂时长展示（输入毫秒），不足 1 分钟按 1 分钟显示。
 */
fun formatMinutesLabelFromMs(durationMs: Long): String {
    if (durationMs <= 0L) return "0 分钟"
    val minutes = ((durationMs + 59_999L) / 60_000L).toInt()
    return "$minutes 分钟"
}

/**
 * 把时间戳格式化成 "12月15日 08:00"。
 */
fun formatDateTimeLabel(epochMs: Long): String {
    return SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(epochMs))
}

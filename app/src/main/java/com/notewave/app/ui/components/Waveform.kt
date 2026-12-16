package com.notewave.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.sin

/**
 * 录音页声波动画：active = true 时持续起伏，暂停时收成低矮的静态波形。
 */
@Composable
fun LiveWaveform(
    active: Boolean,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary
) {
    val transition = rememberInfiniteTransition(label = "live_waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Canvas(modifier = modifier) {
        val barCount = 32
        val width = size.width
        val height = size.height
        val step = width / barCount
        val barWidth = step * 0.42f
        val midY = height / 2f
        val maxBarHeight = height * 0.82f

        for (index in 0 until barCount) {
            val x = index * step + (step - barWidth) / 2f
            val amplitude = if (active) {
                val wave = sin((index * 0.55f) + phase * 6.2831853f)
                val envelope = 0.45f + 0.55f * abs(sin(index * 0.21f + 0.6f))
                (0.18f + 0.55f * ((wave + 1f) / 2f)) * envelope
            } else {
                0.12f + 0.10f * abs(sin(index * 0.7f))
            }
            val barHeight = (maxBarHeight * amplitude).coerceAtLeast(4f)
            drawRoundRect(
                color = barColor.copy(alpha = if (active) 0.9f else 0.45f),
                topLeft = Offset(x, midY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * 播放器进度波形：已播放部分用主色，未播放部分用浅色。
 */
@Composable
fun ProgressWaveform(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.outlineVariant
) {
    Canvas(modifier = modifier) {
        val barCount = 48
        val width = size.width
        val height = size.height
        val step = width / barCount
        val barWidth = step * 0.46f
        val midY = height / 2f
        val clamped = progress.coerceIn(0f, 1f)

        for (index in 0 until barCount) {
            val x = index * step + (step - barWidth) / 2f
            val pattern = 0.22f + 0.78f * abs(sin(index * 0.37f + 0.4f) * sin(index * 0.13f + 0.8f))
            val barHeight = (height * 0.82f * pattern.coerceIn(0.18f, 1f)).coerceAtLeast(5f)
            val played = (index + 0.5f) / barCount <= clamped
            drawRoundRect(
                color = if (played) activeColor else inactiveColor,
                topLeft = Offset(x, midY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

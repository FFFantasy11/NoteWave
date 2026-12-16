package com.notewave.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notewave.app.ui.theme.BrandPrimary
import com.notewave.app.ui.theme.BrandSecondary

/**
 * NoteWave 品牌标识：蓝色渐变圆角方块 + 白色声波条。
 * 纯 Compose 绘制，任何尺寸下都清晰，不依赖位图。
 */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(
                Brush.linearGradient(
                    colors = listOf(BrandPrimary, BrandSecondary)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val bars = listOf(0.28f, 0.52f, 0.86f, 0.60f, 0.34f)
            val width = this.size.width
            val height = this.size.height
            val totalWidth = width * 0.56f
            val step = totalWidth / bars.size
            val barWidth = step * 0.48f
            val startX = (width - totalWidth) / 2f + (step - barWidth) / 2f
            val maxBarHeight = height * 0.52f
            bars.forEachIndexed { index, fraction ->
                val barHeight = maxBarHeight * fraction
                val x = startX + index * step
                val y = (height - barHeight) / 2f
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}

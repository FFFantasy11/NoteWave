package com.notewave.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notewave.app.core.formatDateTimeLabel
import com.notewave.app.core.formatMinutesLabelFromMs
import com.notewave.app.data.entity.LectureStatus
import com.notewave.app.data.model.CourseWithStats
import com.notewave.app.data.model.LectureWithCourse

/**
 * 课程列表行：左侧课程色块首字 + 课程名/节数 + 右侧箭头。
 */
@Composable
fun CourseListItem(
    course: CourseWithStats,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(course.course.color)
    Row(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = course.course.name.take(1),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = course.course.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            MetaText(
                text = "${course.lectureCount} 节课堂 · 已转写 ${course.transcribedCount} 节" +
                    if (course.course.description.isNotBlank()) " · ${course.course.description}" else ""
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 课堂列表行：标题 + 课程/日期/时长信息 + 转写状态 + 箭头。
 */
@Composable
fun LectureListItem(
    item: LectureWithCourse,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCourseName: Boolean = true
) {
    Row(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = item.lecture.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildString {
                if (showCourseName) {
                    append(item.courseName)
                    append(" · ")
                }
                append(formatDateTimeLabel(item.lecture.startTime))
                append(" · ")
                append(formatMinutesLabelFromMs(item.lecture.duration))
            }
            MetaText(text = meta)
        }
        if (item.lecture.status == LectureStatus.TRANSCRIBED) {
            SuccessTag(text = "已转写")
        } else {
            DemoTag(text = "待转写")
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

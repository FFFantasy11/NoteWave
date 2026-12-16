package com.notewave.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notewave.app.audio.RecordingSession
import com.notewave.app.audio.RecordingState
import com.notewave.app.core.formatDuration
import com.notewave.app.ui.components.CourseListItem
import com.notewave.app.ui.components.HairlineDivider
import com.notewave.app.ui.components.LectureListItem
import com.notewave.app.ui.components.SectionHeader
import com.notewave.app.ui.courses.CourseEditorDialog

@Composable
fun HomeScreen(
    onStartRecording: (String) -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenCourses: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recordingState by RecordingSession.state.collectAsStateWithLifecycle()
    val activeRecording = recordingState as? RecordingState.Recording
    var showCoursePicker by rememberSaveable { mutableStateOf(false) }
    var showNewCourseDialog by rememberSaveable { mutableStateOf(false) }

    if (showCoursePicker) {
        CoursePickerSheet(
            courses = state.courses,
            onDismiss = { showCoursePicker = false },
            onSelectCourse = { courseId ->
                showCoursePicker = false
                onStartRecording(courseId)
            },
            onCreateCourse = {
                showCoursePicker = false
                showNewCourseDialog = true
            }
        )
    }

    if (showNewCourseDialog) {
        CourseEditorDialog(
            title = "新建课程并开始录音",
            onDismiss = { showNewCourseDialog = false },
            onConfirm = { name, description, color ->
                showNewCourseDialog = false
                viewModel.createCourse(name, description, color) { newCourseId ->
                    onStartRecording(newCourseId)
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // ===== 今日学习数据（来自 Room 数据库） =====
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "今日学习数据")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatItem(
                            value = state.todayMinutes.toString(),
                            unit = "分钟",
                            label = "录音时长",
                            modifier = Modifier.weight(1f)
                        )
                        StatDivider()
                        StatItem(
                            value = state.todayLectureCount.toString(),
                            unit = "节",
                            label = "今日课堂",
                            modifier = Modifier.weight(1f)
                        )
                        StatDivider()
                        StatItem(
                            value = state.todayKeyPointCount.toString(),
                            unit = "条",
                            label = "重点标记",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // ===== 开始录音 / 正在录音提示 =====
            if (activeRecording != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = "正在录音中，无法新建录音",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "${activeRecording.courseName.ifBlank { "课堂" }} · ${activeRecording.lectureTitle} · ${
                                            formatDuration((activeRecording.elapsedMs / 1000L).toInt())
                                        }",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Button(
                                onClick = { onStartRecording(activeRecording.courseId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = if (activeRecording.isPaused) "返回正在录音（已暂停）" else "返回正在录音",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }
                    }
                    Text(
                        text = "当前录音结束前无法开始新的录音",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Button(
                        onClick = { showCoursePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "开始录音",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = "选择已有课程或新建课程后开始录音",
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ===== 最近课堂 =====
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(
                    title = "最近课堂",
                    trailing = {
                        TextButton(onClick = onOpenCourses) {
                            Text(text = "全部课程")
                        }
                    }
                )
                if (state.recentLectures.isEmpty()) {
                    Text(
                        text = "还没有课堂记录。完成一次录音后会出现在这里。",
                        modifier = Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.recentLectures.forEachIndexed { index, item ->
                        if (index > 0) {
                            HairlineDivider()
                        }
                        LectureListItem(
                            item = item,
                            onClick = { onOpenSession(item.lecture.id) }
                        )
                    }
                }
            }

            // ===== 课程入口 =====
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(
                    title = "我的课程",
                    trailing = {
                        TextButton(onClick = onOpenCourses) {
                            Text(text = "课程列表")
                        }
                    }
                )
                if (state.courses.isEmpty()) {
                    Text(
                        text = "还没有课程，点击右上角「课程列表」创建第一门课程。",
                        modifier = Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.courses.forEachIndexed { index, item ->
                        if (index > 0) {
                            HairlineDivider()
                        }
                        CourseListItem(
                            course = item,
                            onClick = { onOpenCourse(item.course.id) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun StatItem(
    value: String,
    unit: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = unit,
                modifier = Modifier.padding(bottom = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(30.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

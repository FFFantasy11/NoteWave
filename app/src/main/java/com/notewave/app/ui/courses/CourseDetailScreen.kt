package com.notewave.app.ui.courses

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notewave.app.NoteWaveApplication
import com.notewave.app.audio.RecordingSession
import com.notewave.app.audio.RecordingState
import com.notewave.app.core.formatMinutesLabelFromMs
import com.notewave.app.data.entity.LectureStatus
import com.notewave.app.data.model.LectureWithCourse
import com.notewave.app.ui.components.HairlineDivider
import com.notewave.app.ui.components.LectureListItem
import com.notewave.app.ui.components.SectionHeader

@Composable
fun CourseDetailScreen(
    courseId: String,
    onStartRecording: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val application = context.applicationContext as NoteWaveApplication
    val viewModel: CourseDetailViewModel = viewModel(
        key = "course_detail_$courseId",
        factory = CourseDetailViewModel.factory(application, courseId)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.courseDeleted.collectAsStateWithLifecycle()
    val recordingState by RecordingSession.state.collectAsStateWithLifecycle()
    val activeRecording = recordingState as? RecordingState.Recording

    var showEditDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var deleteAudioFiles by rememberSaveable { mutableStateOf(false) }
    var lectureToDeleteId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(deleted) {
        if (deleted) onDeleted()
    }

    val course = state.course

    if (state.loaded && course == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "课程不存在或已被删除",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    if (course == null) return

    if (showEditDialog) {
        CourseEditorDialog(
            title = "编辑课程",
            initialName = course.name,
            initialDescription = course.description,
            initialColor = course.color,
            onDismiss = { showEditDialog = false },
            onConfirm = { name, description, color ->
                showEditDialog = false
                viewModel.updateCourse(name, description, color)
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(text = "删除课程？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "将删除课程「${course.name}」以及它下面的 ${state.lectures.size} 节课堂、" +
                            "对应的文字稿、重点笔记、录音标记和音频文件记录。此操作无法撤销。"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deleteAudioFiles = !deleteAudioFiles },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Checkbox(
                            checked = deleteAudioFiles,
                            onCheckedChange = { deleteAudioFiles = it }
                        )
                        Text(
                            text = "同时删除音频文件（不可恢复）",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Text(
                        text = if (deleteAudioFiles) {
                            "已勾选：手机里对应的音频文件也会被删除，无法恢复。"
                        } else {
                            "默认不勾选：音频文件会保留在手机存储中。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteCourse(deleteAudioFiles)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(text = "删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(text = "取消")
                }
            }
        )
    }

    val lectureToDelete = state.lectures.firstOrNull { it.id == lectureToDeleteId }
    if (lectureToDelete != null) {
        AlertDialog(
            onDismissRequest = { lectureToDeleteId = null },
            title = { Text(text = "删除这条课堂记录？") },
            text = {
                Text(
                    text = "将删除课堂「${lectureToDelete.title}」以及它关联的文字稿、重点笔记和音频文件记录。\n\n" +
                        "音频文件本身会保留在手机存储中，不会被删除。此操作无法撤销。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = lectureToDelete.id
                        lectureToDeleteId = null
                        viewModel.deleteLecture(id)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(text = "删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { lectureToDeleteId = null }) {
                    Text(text = "取消")
                }
            }
        )
    }

    val lectureItems: List<LectureWithCourse> = state.lectures.map {
        LectureWithCourse(lecture = it, courseName = course.name)
    }
    val transcribedCount = state.lectures.count { it.status == LectureStatus.TRANSCRIBED }
    val totalDurationMs = state.lectures.sumOf { it.duration }
    val accent = Color(course.color)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = course.name.take(1),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = course.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = course.description.ifBlank { "暂无课程简介" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "${state.lectures.size} 节课堂 · 已转写 $transcribedCount 节 · 共 ${formatMinutesLabelFromMs(totalDurationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showEditDialog = true },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.padding(start = 4.dp))
                            Text(text = "编辑课程")
                        }
                        OutlinedButton(
                            onClick = {
                                deleteAudioFiles = false
                                showDeleteDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.padding(start = 4.dp))
                            Text(text = "删除课程")
                        }
                    }

                    if (activeRecording != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "正在录音中，无法新建录音",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "当前录音：${activeRecording.courseName.ifBlank { "课堂" }} · ${activeRecording.lectureTitle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Button(
                                    onClick = { onStartRecording(activeRecording.courseId) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = if (activeRecording.isPaused) "返回正在录音（已暂停）" else "返回正在录音"
                                    )
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = { onStartRecording(course.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(imageVector = Icons.Rounded.Mic, contentDescription = null)
                            Spacer(modifier = Modifier.padding(start = 8.dp))
                            Text(text = "开始录音", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "录音将保存为应用私有目录中的 WAV 文件，并写入课堂记录",
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "全部课堂")
            }

            if (lectureItems.isEmpty()) {
                item {
                    Text(
                        text = "还没有课堂记录。点击上方「开始录音」创建第一节课堂。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                itemsIndexed(lectureItems, key = { _, item -> item.lecture.id }) { index, item ->
                    Column {
                        if (index > 0) {
                            HairlineDivider()
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LectureListItem(
                                item = item,
                                showCourseName = false,
                                onClick = { onOpenSession(item.lecture.id) },
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { lectureToDeleteId = item.lecture.id }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "删除课堂",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

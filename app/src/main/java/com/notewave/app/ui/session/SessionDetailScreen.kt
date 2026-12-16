package com.notewave.app.ui.session

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notewave.app.NoteWaveApplication
import com.notewave.app.core.formatDateTimeLabel
import com.notewave.app.core.formatDuration
import com.notewave.app.core.formatFileSize
import com.notewave.app.core.formatMinutesLabelFromMs
import com.notewave.app.data.entity.LectureStatus
import com.notewave.app.data.entity.PersonalNoteEntity
import com.notewave.app.data.entity.TranscriptionStatus
import com.notewave.app.ui.components.DemoTag
import com.notewave.app.ui.components.HairlineDivider
import com.notewave.app.ui.components.KeyPointsPanel
import com.notewave.app.ui.components.SectionHeader
import com.notewave.app.ui.components.SuccessTag
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SESSION_TABS = listOf("自动重点", "我的笔记", "完整文字稿", "原始录音")

private fun exportFileName(courseName: String, lectureTitle: String, startTime: Long): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(startTime))
    val raw = "${courseName}_${lectureTitle}_$stamp"
    val safe = raw.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_').take(80)
    return (safe.ifBlank { "NoteWave_课堂导出_$stamp" }) + ".txt"
}

@Composable
fun SessionDetailScreen(
    sessionId: String,
    onOpenPlayer: (String, Long) -> Unit,
    onOpenTranscript: (String) -> Unit,
    onDeleted: () -> Unit,
    initialTab: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val application = context.applicationContext as NoteWaveApplication
    val viewModel: SessionDetailViewModel = viewModel(
        key = "session_detail_$sessionId",
        factory = SessionDetailViewModel.factory(application, sessionId)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.lectureDeleted.collectAsStateWithLifecycle()
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var deleteAudioFiles by rememberSaveable { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(initialTab.coerceIn(0, SESSION_TABS.lastIndex)) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var pendingExportText by remember { mutableStateOf<String?>(null) }
    val item = state.lectureWithCourse

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val text = pendingExportText
        pendingExportText = null
        if (uri == null || text == null) {
            exportMessage = null
        } else {
            val written = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                } ?: error("无法打开输出文件")
            }.isSuccess
            exportMessage = if (written) "已导出 TXT 文件" else "导出失败：无法写入所选位置"
        }
    }

    LaunchedEffect(deleted) {
        if (deleted) onDeleted()
    }

    if (state.loaded && item == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "课堂记录不存在或已被删除",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    if (item == null) return
    val lecture = item.lecture
    val transcriptTask = state.transcriptionTask
    val transcriptEnabled = state.transcriptCount > 0 || state.audioFiles.isNotEmpty()
    val transcriptSubtitle = when (transcriptTask?.status) {
        TranscriptionStatus.WAITING -> "等待转写"
        TranscriptionStatus.TRANSCRIBING -> "转写中 ${transcriptTask.progressPermille / 10}%"
        TranscriptionStatus.COMPLETED -> "共 ${state.transcriptCount} 段文字稿"
        TranscriptionStatus.CANCELLED -> "转写已取消 · 已保留 ${transcriptTask.segmentCount} 段"
        TranscriptionStatus.FAILED -> "转写失败 · 点击查看并重试"
        null -> when {
            state.transcriptCount > 0 -> "共 ${state.transcriptCount} 段文字稿"
            state.audioFiles.isNotEmpty() -> "点击选择模型开始本地转写"
            else -> "暂无音频文件"
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(text = "删除本课堂记录？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "将删除课堂「${lecture.title}」以及它关联的文字稿、重点笔记、录音标记和音频文件记录。此操作无法撤销。"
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
                        viewModel.deleteLecture(deleteAudioFiles)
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

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 课堂标题区（真实数据库记录）
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = item.courseName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = lecture.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${formatDateTimeLabel(lecture.startTime)} · ${formatMinutesLabelFromMs(lecture.duration)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (lecture.status == LectureStatus.TRANSCRIBED) {
                        SuccessTag(text = "已转写")
                    } else {
                        DemoTag(text = "待转写")
                    }
                }
            }

            // 四个分区：自动重点 / 我的笔记 / 完整文字稿 / 原始录音
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SESSION_TABS.forEachIndexed { index, label ->
                    val selected = selectedTab == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                            )
                            .clickable { selectedTab = index }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            when (selectedTab) {
                0 -> AutoKeyPointsTab(
                    hasTranscript = state.transcriptCount > 0,
                    keyPoints = state.keyPoints,
                    onUpdate = viewModel::updateKeyPoint,
                    onDelete = viewModel::deleteKeyPoint,
                    onAdd = viewModel::addKeyPoint,
                    onJumpToTime = { timeMs -> onOpenPlayer(lecture.id, timeMs) },
                    onExtractMore = { viewModel.extractKeyPoints(force = true) }
                )

                1 -> MyNotesTab(
                    notes = state.personalNotes,
                    onAdd = viewModel::addPersonalNote,
                    onUpdate = { note, content -> viewModel.updatePersonalNote(note.id, content) },
                    onDelete = { note -> viewModel.deletePersonalNote(note.id) }
                )

                2 -> TranscriptTab(
                    subtitle = transcriptSubtitle,
                    preview = state.transcriptPreview,
                    transcriptCount = state.transcriptCount,
                    enabled = transcriptEnabled,
                    onOpenTranscript = { onOpenTranscript(lecture.id) }
                )

                3 -> OriginalAudioTab(
                    audioFile = state.audioFiles.firstOrNull(),
                    audioCount = state.audioFiles.size,
                    durationMs = lecture.duration,
                    markers = state.recordingMarkers,
                    onPlay = { startMs -> onOpenPlayer(lecture.id, startMs) },
                    onDeleteAudio = viewModel::deleteAudioForLecture
                )
            }

            // 导出 TXT（系统文件保存机制，包含课程/标题/时间/文字稿/自动重点/个人笔记）
            OutlinedButton(
                onClick = {
                    viewModel.buildExportText { text ->
                        if (text == null) {
                            exportMessage = "导出失败：无法读取课堂数据"
                        } else {
                            pendingExportText = text
                            exportLauncher.launch(exportFileName(item.courseName, lecture.title, lecture.startTime))
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "导出 TXT（文字稿 / 自动重点 / 个人笔记）")
            }
            exportMessage?.let { message ->
                Text(
                    text = message,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (message.startsWith("已导出")) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }

            // 删除本课堂
            OutlinedButton(
                onClick = {
                    deleteAudioFiles = false
                    showDeleteDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "删除本课堂记录")
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AutoKeyPointsTab(
    hasTranscript: Boolean,
    keyPoints: List<com.notewave.app.data.entity.KeyPointEntity>,
    onUpdate: (com.notewave.app.data.entity.KeyPointEntity, String, String) -> Unit,
    onDelete: (com.notewave.app.data.entity.KeyPointEntity) -> Unit,
    onAdd: (String, String) -> Unit,
    onJumpToTime: (Long) -> Unit,
    onExtractMore: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "由本地规则从文字稿提取，候选内容均摘自原文并保留原始时间戳，覆盖强调、定义、考试提示、公式、重复术语、总结与录音手动标记。你的修改、删除和新增不会被自动提取覆盖。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!hasTranscript && keyPoints.isEmpty()) {
            Text(
                text = "这节课堂还没有文字稿；完成转写后会自动生成重点候选，也可以先手动新增重点。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (hasTranscript) {
            TextButton(
                onClick = onExtractMore,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 0.dp)
            ) {
                Text(text = "补充自动重点（仅新增未出现的候选，不覆盖已有内容）")
            }
        }
        KeyPointsPanel(
            keyPoints = keyPoints,
            onUpdate = onUpdate,
            onDelete = onDelete,
            onAdd = onAdd,
            onJumpToTime = onJumpToTime
        )
    }
}

@Composable
private fun MyNotesTab(
    notes: List<PersonalNoteEntity>,
    onAdd: (String) -> Unit,
    onUpdate: (PersonalNoteEntity, String) -> Unit,
    onDelete: (PersonalNoteEntity) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<PersonalNoteEntity?>(null) }
    var deletingNote by remember { mutableStateOf<PersonalNoteEntity?>(null) }

    if (showAddDialog) {
        PersonalNoteEditorDialog(
            title = "新增个人笔记",
            initialContent = "",
            onDismiss = { showAddDialog = false },
            onConfirm = { content ->
                onAdd(content)
                showAddDialog = false
            }
        )
    }
    editingNote?.let { note ->
        PersonalNoteEditorDialog(
            title = "修改个人笔记",
            initialContent = note.content,
            onDismiss = { editingNote = null },
            onConfirm = { content ->
                onUpdate(note, content)
                editingNote = null
            }
        )
    }
    deletingNote?.let { note ->
        AlertDialog(
            onDismissRequest = { deletingNote = null },
            title = { Text(text = "删除这条个人笔记？") },
            text = { Text(text = "删除后无法恢复。课堂文字稿、自动重点和原始录音不受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(note)
                        deletingNote = null
                    }
                ) {
                    Text(text = "删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingNote = null }) {
                    Text(text = "取消")
                }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "我的笔记（个人笔记）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "共 ${notes.size} 条 · 按课堂归档，保存在本地数据库，长期保存且不会被自动提取的重点覆盖。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = { showAddDialog = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "新增笔记")
            }
        }
        if (notes.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "还没有个人笔记。点击「新增笔记」记录自己的理解、疑问或补充。",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            notes.forEach { note ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "更新于 ${formatDateTimeLabel(note.updatedAt)}",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(onClick = { editingNote = note }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "修改个人笔记",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { deletingNote = note }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "删除个人笔记",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Text(
                            text = note.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalNoteEditorDialog(
    title: String,
    initialContent: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialContent) { mutableStateOf(initialContent) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(text = "个人笔记") },
                    placeholder = { Text(text = "例如：这里没听懂，课后复习积分上下限的确定方法…") },
                    minLines = 5,
                    maxLines = 12
                )
                Text(
                    text = "个人笔记仅保存在本机数据库，可长期保存。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank()
            ) {
                Text(text = if (title.startsWith("新增")) "保存" else "保存修改")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        }
    )
}

@Composable
private fun TranscriptTab(
    subtitle: String,
    preview: List<com.notewave.app.data.entity.TranscriptSegmentEntity>,
    transcriptCount: Int,
    enabled: Boolean,
    onOpenTranscript: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "完整文字稿",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (preview.isEmpty()) {
                    Text(
                        text = if (enabled) "还没有文字稿。打开后可以选择本地模型开始离线转写。" else "暂无音频文件，无法转写。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    preview.forEachIndexed { index, segment ->
                        if (index > 0) HairlineDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = formatDuration((segment.startMs / 1000L).toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = segment.text,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (transcriptCount > preview.size) {
                        Text(
                            text = "… 还有 ${transcriptCount - preview.size} 段，打开完整文字稿查看全部（含起止时间戳）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = onOpenTranscript,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = if (transcriptCount > 0) "打开完整文字稿" else "去转写 / 查看文字稿")
                }
            }
        }
    }
}

@Composable
private fun OriginalAudioTab(
    audioFile: com.notewave.app.data.entity.AudioFileEntity?,
    audioCount: Int,
    durationMs: Long,
    markers: List<com.notewave.app.data.entity.RecordingMarkerEntity>,
    onPlay: (Long) -> Unit,
    onDeleteAudio: () -> Unit
) {
    var showFirstConfirm by remember { mutableStateOf(false) }
    var showSecondConfirm by remember { mutableStateOf(false) }
    val audioName = audioFile?.let { File(it.filePath).name } ?: ""

    if (showFirstConfirm) {
        AlertDialog(
            onDismissRequest = { showFirstConfirm = false },
            title = { Text(text = "删除原始录音？") },
            text = { Text(text = "只会删除这节课的原始录音文件（$audioName），文字稿、自动重点和个人笔记都会保留。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFirstConfirm = false
                        showSecondConfirm = true
                    }
                ) {
                    Text(text = "继续")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFirstConfirm = false }) {
                    Text(text = "取消")
                }
            }
        )
    }
    if (showSecondConfirm) {
        AlertDialog(
            onDismissRequest = { showSecondConfirm = false },
            title = { Text(text = "再次确认删除录音") },
            text = { Text(text = "删除后无法恢复。文字稿、自动重点、个人笔记仍然保留。\n文件：$audioName") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSecondConfirm = false
                        onDeleteAudio()
                    }
                ) {
                    Text(text = "确认删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSecondConfirm = false }) {
                    Text(text = "取消")
                }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "原始录音",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (audioFile == null) {
                    Text(
                        text = "原始录音已删除或暂无原始录音；文字稿、自动重点与个人笔记仍然保留。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = File(audioFile.filePath).name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "格式 ${audioFile.format.uppercase()} · ${formatFileSize(audioFile.sizeBytes)} · 时长 ${
                            formatMinutesLabelFromMs(durationMs)
                        } · " + if (audioFile.retained) "保留原始录音" else "音频已标记不保留",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (audioCount > 1) {
                        Text(
                            text = "共 $audioCount 个音频文件（默认打开第 1 个）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { onPlay(0L) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "播放原始录音")
                    }
                    OutlinedButton(
                        onClick = { showFirstConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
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
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "单独删除录音（保留文字稿）")
                    }
                    Text(
                        text = "原始录音保存在应用私有目录，转写、重点提取或失败都不会删除音频；只有你二次确认后才会删除。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (markers.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(title = "录音时的手动标记", tag = "${markers.size} 个")
                markers.forEachIndexed { index, marker ->
                    if (index > 0) HairlineDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlay(marker.timeMs) }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = formatDuration((marker.timeMs / 1000L).toInt()),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = marker.label,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

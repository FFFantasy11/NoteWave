package com.notewave.app.ui.transcript

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notewave.app.NoteWaveApplication
import com.notewave.app.core.formatDuration
import com.notewave.app.core.formatFileSize
import com.notewave.app.core.formatMinutesLabelFromMs
import com.notewave.app.data.entity.TranscriptSegmentEntity
import com.notewave.app.data.entity.TranscriptionStatus
import com.notewave.app.data.entity.TranscriptionTaskEntity
import com.notewave.app.transcription.ModelManager
import com.notewave.app.transcription.ModelManager.ModelState
import com.notewave.app.transcription.ModelManager.ModelStatus
import com.notewave.app.ui.components.SectionHeader

@Composable
fun TranscriptScreen(
    sessionId: String,
    onOpenModels: () -> Unit,
    onOpenPlayer: (String, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val application = context.applicationContext as NoteWaveApplication
    val viewModel: TranscriptViewModel = viewModel(
        key = "transcript_$sessionId",
        factory = TranscriptViewModel.factory(application, sessionId)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val modelStates by ModelManager.states.collectAsStateWithLifecycle()

    var selectedModelId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var editingSegment by remember { mutableStateOf<TranscriptSegmentEntity?>(null) }
    var editingText by remember { mutableStateOf("") }

    editingSegment?.let { segment ->
        AlertDialog(
            onDismissRequest = { editingSegment = null },
            title = { Text(text = "编辑文字稿") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "时间戳：${formatDuration((segment.startMs / 1000L).toInt())} - ${formatDuration((segment.endMs / 1000L).toInt())}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = editingText,
                        onValueChange = { editingText = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 8,
                        label = { Text(text = "段落文字") }
                    )
                    Text(
                        text = "保存只修改文字稿内容，不会改动原始录音与时间戳。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = segment.id
                        val text = editingText.trim()
                        editingSegment = null
                        if (text.isNotEmpty()) viewModel.updateSegmentText(id, text)
                    },
                    enabled = editingText.isNotBlank()
                ) {
                    Text(text = "保存修改")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSegment = null }) {
                    Text(text = "取消")
                }
            }
        )
    }

    LaunchedEffect(Unit) {
        ModelManager.refresh()
    }

    val item = state.lectureWithCourse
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
    val task = state.task
    val segments = state.segments
    val audioFile = state.audioFiles.firstOrNull()

    val installedIds = modelStates.filter { it.status == ModelStatus.INSTALLED }.map { it.spec.id }
    val preferredId = selectedModelId ?: when {
        "base" in installedIds -> "base"
        "tiny" in installedIds -> "tiny"
        else -> null
    }
    val selectedModel = preferredId?.let { id -> modelStates.firstOrNull { it.spec.id == id } }
    val taskModelName = task?.let { ModelManager.spec(it.modelId).displayName }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 标题区
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.courseName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = lecture.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${formatMinutesLabelFromMs(lecture.duration)} · ${segments.size} 段文字稿",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 没有任务且没有文字稿：选择模型开始，或给出空状态
            if (task == null && segments.isEmpty()) {
                if (audioFile == null) {
                    item {
                        EmptyTranscriptState(
                            title = "暂无可转写的音频文件",
                            description = "请先录制一节课，再回到这里开始本地离线转写。"
                        )
                    }
                } else {
                    item {
                        ModelSetupCard(
                            modelStates = modelStates,
                            selectedId = preferredId,
                            selectedModel = selectedModel,
                            onSelect = { selectedModelId = it },
                            onOpenModels = onOpenModels,
                            onStart = { preferredId?.let(viewModel::startTranscription) }
                        )
                    }
                }
            }

            // 任务状态卡片
            if (task != null) {
                item {
                    TaskStatusCard(
                        task = task,
                        taskModelName = taskModelName,
                        onCancel = viewModel::cancel,
                        onRetry = viewModel::retry,
                        onOpenModels = onOpenModels
                    )
                }
            }

            // 文字稿分段（含时间戳）；支持搜索、点击段落定位音频、编辑保存
            val visibleSegments = if (searchQuery.isBlank()) {
                segments
            } else {
                segments.filter { it.text.contains(searchQuery.trim(), ignoreCase = true) }
            }
            if (segments.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(text = "搜索文字稿内容…") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "清空搜索",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    )
                }
                item {
                    Text(
                        text = "点击任意段落可跳转到对应录音位置；右侧编辑按钮可修改文字并保存。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                item {
                    val tag = buildString {
                        append("${visibleSegments.size} 段")
                        if (searchQuery.isNotBlank()) append("（搜索“${searchQuery.trim()}”）")
                        if (task?.status == TranscriptionStatus.TRANSCRIBING) append(" · 转写中")
                    }
                    SectionHeader(title = "文字稿", tag = tag)
                }
                if (visibleSegments.isEmpty()) {
                    item {
                        Text(
                            text = "没有找到包含“${searchQuery.trim()}”的文字稿段落。",
                            modifier = Modifier.padding(vertical = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    itemsIndexed(visibleSegments, key = { _, segment -> segment.id }) { _, segment ->
                        TranscriptParagraph(
                            segment = segment,
                            onClick = { onOpenPlayer(lecture.id, segment.startMs) },
                            onEdit = {
                                editingSegment = segment
                                editingText = segment.text
                            }
                        )
                    }
                }
                item {
                    Text(
                        text = "— 文字稿结束 —",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (task != null) {
                item {
                    val hint = when (task.status) {
                        TranscriptionStatus.WAITING -> "任务已在队列中，等待开始转写…"
                        TranscriptionStatus.TRANSCRIBING -> "正在转写第一段音频，完成后会立即显示文字稿…"
                        TranscriptionStatus.CANCELLED, TranscriptionStatus.FAILED -> "尚无已完成的文字稿分段。"
                        TranscriptionStatus.COMPLETED -> "未识别到有效文字（音频可能是静音或过短）。"
                    }
                    Text(
                        text = hint,
                        modifier = Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelSetupCard(
    modelStates: List<ModelState>,
    selectedId: String?,
    selectedModel: ModelState?,
    onSelect: (String) -> Unit,
    onOpenModels: () -> Unit,
    onStart: () -> Unit
) {
    val canStart = selectedModel?.status == ModelStatus.INSTALLED
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "选择本地识别模型",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "转写全程在本机离线完成，不上传音频或文字；原始录音默认保留。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            modelStates.forEach { model ->
                val selected = model.spec.id == selectedId
                Surface(
                    onClick = { onSelect(model.spec.id) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelect(model.spec.id) }
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = model.spec.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = modelStatusLabel(model),
                                style = MaterialTheme.typography.bodySmall,
                                color = when (model.status) {
                                    ModelStatus.INSTALLED -> MaterialTheme.colorScheme.primary
                                    ModelStatus.CORRUPT, ModelStatus.FAILED -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            if (!canStart) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "请先下载并选择已安装的模型",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onOpenModels) {
                        Text(text = "去模型管理")
                    }
                }
            }

            Button(
                onClick = onStart,
                enabled = canStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(text = "开始本地转写", style = MaterialTheme.typography.titleSmall)
            }
            Text(
                text = "可随时退出页面，任务会在后台队列中继续；取消或失败时会保留已完成的分段，重试从断点继续。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TaskStatusCard(
    task: TranscriptionTaskEntity,
    taskModelName: String?,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpenModels: () -> Unit
) {
    val modelLabel = taskModelName ?: task.modelId
    val processedText = formatDuration((task.processedMs / 1000L).toInt())
    val totalText = formatDuration((task.totalMs / 1000L).toInt())
    val progressFraction = (task.progressPermille / 1000f).coerceIn(0f, 1f)

    when (task.status) {
        TranscriptionStatus.WAITING -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "等待中",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "已加入转写队列，等待前一个任务完成。模型：$modelLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(text = "取消等待")
                    }
                }
            }
        }

        TranscriptionStatus.TRANSCRIBING -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "转写中 ${task.progressPermille / 10}%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = modelLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "已处理 $processedText / $totalText · 已保存 ${task.segmentCount} 段文字稿",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "进度按实际处理完的音频时长计算，每完成约 30 秒音频更新一次；离开页面不会中断任务。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(text = "取消转写")
                    }
                }
            }
        }

        TranscriptionStatus.COMPLETED -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "转写完成",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "模型 $modelLabel · ${task.segmentCount} 段 · 音频时长 $totalText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        TranscriptionStatus.CANCELLED -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "转写已取消",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "已保留 ${task.segmentCount} 段已完成文字稿（已处理 $processedText / $totalText）。继续转写会从断点接着转，不会重复已完成部分。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                    )
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(text = "继续转写")
                    }
                }
            }
        }

        TranscriptionStatus.FAILED -> {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "转写失败",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = task.errorMessage ?: "未知错误，请重试",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    if (task.segmentCount > 0) {
                        Text(
                            text = "已保留 ${task.segmentCount} 段已完成文字稿，重试会从断点继续。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onOpenModels) {
                            Text(text = "去模型管理")
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Button(onClick = onRetry) {
                            Text(text = "重试")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptParagraph(
    segment: TranscriptSegmentEntity,
    onClick: () -> Unit,
    onEdit: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier
                .width(62.dp)
                .padding(top = 2.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Text(
                text = formatDuration((segment.startMs / 1000L).toInt()),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = formatDuration((segment.endMs / 1000L).toInt()),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = segment.text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "编辑文字稿段落",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyTranscriptState(title: String, description: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 64.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Description,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun modelStatusLabel(state: ModelState): String = when (state.status) {
    ModelStatus.INSTALLED -> "已下载 · ${formatFileSize(state.fileSizeBytes)}"
    ModelStatus.NOT_INSTALLED -> "未下载 · 约 ${formatFileSize(state.spec.approxSizeBytes)}"
    ModelStatus.DOWNLOADING -> "下载中 ${state.progressPermille / 10}%"
    ModelStatus.CORRUPT -> "文件不完整或已损坏，请前往模型管理重新下载"
    ModelStatus.FAILED -> "下载失败，请前往模型管理重试"
}

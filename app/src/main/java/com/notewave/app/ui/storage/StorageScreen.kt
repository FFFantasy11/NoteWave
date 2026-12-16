package com.notewave.app.ui.storage

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notewave.app.core.formatDateTimeLabel
import com.notewave.app.core.formatFileSize
import com.notewave.app.core.formatMinutesLabelFromMs
import com.notewave.app.data.model.AudioFileWithInfo
import com.notewave.app.transcription.ModelManager
import com.notewave.app.transcription.ModelManager.ModelState
import com.notewave.app.transcription.ModelManager.ModelStatus
import com.notewave.app.ui.components.SectionHeader
import java.io.File

@Composable
fun StorageScreen(
    onOpenModels: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: StorageViewModel = viewModel(factory = StorageViewModel.Factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var deleteTarget by remember { mutableStateOf<AudioFileWithInfo?>(null) }
    var confirmStep by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshModels()
    }

    deleteTarget?.let { audio ->
        if (confirmStep == 1) {
            AlertDialog(
                onDismissRequest = {
                    deleteTarget = null
                    confirmStep = 0
                },
                title = { Text(text = "删除这条录音？") },
                text = {
                    Text(
                        text = "将删除音频文件「${File(audio.filePath).name}」（${formatFileSize(audio.sizeBytes)}）。" +
                            "这节课堂的文字稿、自动重点与个人笔记会保留。"
                    )
                },
                confirmButton = {
                    TextButton(onClick = { confirmStep = 2 }) {
                        Text(text = "继续")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            deleteTarget = null
                            confirmStep = 0
                        }
                    ) {
                        Text(text = "取消")
                    }
                }
            )
        } else if (confirmStep == 2) {
            AlertDialog(
                onDismissRequest = {
                    deleteTarget = null
                    confirmStep = 0
                },
                title = { Text(text = "再次确认删除录音") },
                text = {
                    Text(text = "删除后无法恢复。课堂文字稿、自动重点和个人笔记仍然保留。\n文件：${File(audio.filePath).name}")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteAudio(audio)
                            message = "已删除录音：${File(audio.filePath).name}（文字稿、重点与个人笔记已保留）"
                            deleteTarget = null
                            confirmStep = 0
                        }
                    ) {
                        Text(text = "确认删除", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            deleteTarget = null
                            confirmStep = 0
                        }
                    ) {
                        Text(text = "取消")
                    }
                }
            )
        }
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
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "存储空间管理",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "查看模型与录音占用空间；默认保留录音和文字稿，单独删除录音前会二次确认，文字稿、重点与个人笔记始终保留。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 汇总
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "录音占用",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatFileSize(state.totalAudioBytes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${state.audioFiles.size} 个音频文件（默认保留）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "模型占用",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatFileSize(state.totalModelBytes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${state.installedModelCount} 个已下载模型",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!message.isNullOrBlank()) {
                Text(
                    text = message!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // 模型占用空间
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "模型占用空间", tag = "tiny / base")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.modelStates.forEach { model ->
                            ModelUsageRow(model)
                        }
                        OutlinedButton(
                            onClick = onOpenModels,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(text = "管理模型（下载 / 删除）")
                        }
                    }
                }
            }

            // 录音文件列表
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(
                    title = "录音文件",
                    tag = "${state.audioFiles.size} 个 · ${formatFileSize(state.totalAudioBytes)}"
                )
                if (state.audioFiles.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "暂无音频文件（原始录音已删除或尚未录音）。已有文字稿、重点与个人笔记不受影响。",
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    state.audioFiles.forEach { audio ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = File(audio.filePath).name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${audio.courseName} · ${audio.lectureTitle} · ${formatDateTimeLabel(audio.lectureStartTime)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "大小 ${formatFileSize(audio.sizeBytes)} · 时长 ${
                                        formatMinutesLabelFromMs(audio.durationMs)
                                    } · 格式 ${audio.format.uppercase()} · " + if (audio.retained) "保留原始录音" else "音频已标记不保留",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = {
                                        deleteTarget = audio
                                        confirmStep = 1
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp),
                                    shape = RoundedCornerShape(10.dp),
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
                                    Text(text = "单独删除这条录音（保留文字稿）")
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "删除录音只会删除音频文件本身；课堂记录、文字稿、自动重点与个人笔记会继续保留在本地数据库。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ModelUsageRow(model: ModelState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = model.spec.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = model.spec.fileName,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = when (model.status) {
                ModelStatus.INSTALLED -> formatFileSize(model.fileSizeBytes)
                ModelStatus.DOWNLOADING -> "下载中 ${model.progressPermille / 10}%"
                ModelStatus.CORRUPT -> "文件损坏"
                ModelStatus.FAILED -> "下载失败"
                ModelStatus.NOT_INSTALLED -> "未下载"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (model.status == ModelStatus.INSTALLED) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

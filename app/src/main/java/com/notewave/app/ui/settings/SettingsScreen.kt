package com.notewave.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notewave.app.core.AppInfo
import com.notewave.app.settings.AudioSettings
import com.notewave.app.ui.components.BrandMark
import com.notewave.app.ui.components.HairlineDivider
import com.notewave.app.ui.components.SectionHeader

@Composable
fun SettingsScreen(
    onOpenModels: () -> Unit,
    onOpenStorage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val autoDeleteAudio by AudioSettings.autoDeleteAfterTranscription.collectAsStateWithLifecycle()
    var showAutoDeleteConfirm by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    if (showAutoDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showAutoDeleteConfirm = false },
            title = { Text(text = "开启自动删除原始录音？") },
            text = {
                Text(
                    text = "开启后，每次转写成功会自动删除对应的原始录音文件；文字稿、自动重点和个人笔记仍会保留。\n" +
                        "默认关闭，建议保留原始录音，以便随时回听。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        AudioSettings.setAutoDeleteAfterTranscription(true)
                        showAutoDeleteConfirm = false
                    }
                ) {
                    Text(text = "开启")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAutoDeleteConfirm = false }) {
                    Text(text = "取消")
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(text = "隐私说明") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "NoteWave 是本地优先的课堂录音与笔记应用：",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(text = "• 录音、文字稿、自动重点、个人笔记仅保存在本机应用私有目录与本地数据库，不会上传到任何服务器。")
                    Text(text = "• 语音识别使用本机 whisper.cpp 与本地模型，完全离线运行，不需要网络。")
                    Text(text = "• 仅下载模型时会连接模型托管站点（hf-mirror / HuggingFace）获取模型文件，不涉及任何音频、文字稿或笔记。")
                    Text(text = "• 导出 TXT 通过系统文件选择器由你决定保存位置，应用不会擅自外传。")
                    Text(text = "• 删除录音前会二次确认；删除录音后文字稿、自动重点与个人笔记继续保留。")
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text(text = "知道了")
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(text = "关于 ${AppInfo.NAME_ZH} ${AppInfo.NAME_EN}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "版本：${AppInfo.VERSION}", style = MaterialTheme.typography.bodyMedium)
                    Text(text = "${AppInfo.SLOGAN_ZH}（${AppInfo.SLOGAN_EN}）")
                    Text(text = "本地离线课堂录音、文字稿、自动重点与个人笔记工具：录音 → whisper.cpp 离线转写 → 本地规则提取重点 → 个人笔记与 TXT 导出。")
                    Text(text = "核心组件：whisper.cpp 1.9.6（NDK/JNI）、AndroidX Media3 1.8.0、Room 本地数据库、Jetpack Compose。")
                    Text(text = "所有学习数据保存在本机，不依赖云端 API。")
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(text = "知道了")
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "本地优先：录音、文字稿、自动重点与个人笔记仅保存在本机；音频与笔记不会上传到云端。",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 语音识别与模型管理
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "语音识别与模型", tag = "本地")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column {
                        SettingsValueRow(
                            title = "模型管理",
                            value = "下载 / 删除 tiny、base 本地模型，查看占用空间",
                            onClick = onOpenModels
                        )
                        HairlineDivider()
                        SettingsValueRow(
                            title = "识别语言",
                            value = "中文（简体）"
                        )
                        HairlineDivider()
                        SettingsValueRow(
                            title = "识别引擎",
                            value = "本地 whisper.cpp 1.9.6（离线）"
                        )
                    }
                }
            }

            // 音频保存设置
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "音频保存设置", tag = "默认保留")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "转写完成后自动删除原始录音",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "默认关闭：始终保留原始录音和文字稿。开启后仅在转写成功时删除音频文件，文字稿、重点、个人笔记仍保留。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoDeleteAudio,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        showAutoDeleteConfirm = true
                                    } else {
                                        AudioSettings.setAutoDeleteAfterTranscription(false)
                                    }
                                }
                            )
                        }
                        HairlineDivider()
                        SettingsValueRow(
                            title = "默认保存策略",
                            value = "保留原始录音和文字稿（推荐）"
                        )
                    }
                }
            }

            // 存储空间管理
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "存储空间管理", tag = "本地")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column {
                        SettingsValueRow(
                            title = "存储空间管理",
                            value = "查看录音大小/时长、模型占用，单独删除录音（保留文字稿）",
                            onClick = onOpenStorage
                        )
                        HairlineDivider()
                        SettingsValueRow(
                            title = "音频管理",
                            value = "默认保留录音和文字稿；删除前二次确认"
                        )
                    }
                }
            }

            // 隐私说明与关于
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "隐私与关于")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column {
                        SettingsValueRow(
                            title = "隐私说明",
                            value = "本地离线处理，不上传音频、文字稿与个人笔记",
                            onClick = { showPrivacyDialog = true }
                        )
                        HairlineDivider()
                        SettingsValueRow(
                            title = "关于 NoteWave",
                            value = "${AppInfo.NAME_ZH} ${AppInfo.NAME_EN} · 版本 ${AppInfo.VERSION}",
                            onClick = { showAboutDialog = true }
                        )
                    }
                }
            }

            // 关于卡片
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BrandMark(size = 40.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${AppInfo.NAME_ZH} ${AppInfo.NAME_EN}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "版本 ${AppInfo.VERSION} · 本地离线课堂笔记",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HairlineDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = AppInfo.SLOGAN_ZH,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = AppInfo.SLOGAN_EN,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingsValueRow(
    title: String,
    value: String,
    onClick: (() -> Unit)? = null
) {
    val rowModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    }
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

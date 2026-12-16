package com.notewave.app.ui.recording

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notewave.app.NoteWaveApplication
import com.notewave.app.audio.RecordingMarkInfo
import com.notewave.app.audio.RecordingService
import com.notewave.app.audio.RecordingSession
import com.notewave.app.audio.RecordingState
import com.notewave.app.core.formatDuration
import com.notewave.app.core.formatFileSize
import com.notewave.app.core.formatSampleRate
import com.notewave.app.ui.components.DemoBanner
import com.notewave.app.ui.components.HairlineDivider
import com.notewave.app.ui.components.LiveWaveform
import com.notewave.app.ui.components.SectionHeader
import com.notewave.app.ui.theme.BrandSuccess
import java.io.File

@Composable
fun RecordingScreen(
    courseId: String,
    onFinished: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val application = context.applicationContext as NoteWaveApplication
    val viewModel: RecordingViewModel = viewModel(
        key = "recording_$courseId",
        factory = RecordingViewModel.factory(application, courseId)
    )
    val course by viewModel.course.collectAsStateWithLifecycle()
    val recordingState by RecordingSession.state.collectAsStateWithLifecycle()

    var lectureTitle by rememberSaveable { mutableStateOf("课堂录音") }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var notificationsDenied by rememberSaveable { mutableStateOf(false) }
    var isStartingLocal by rememberSaveable { mutableStateOf(false) }
    var stopRequested by rememberSaveable { mutableStateOf(false) }
    var showStopDialog by rememberSaveable { mutableStateOf(false) }

    fun launchStartService(title: String) {
        val intent = Intent(context, RecordingService::class.java).apply {
            action = RecordingService.ACTION_START
            putExtra(RecordingService.EXTRA_COURSE_ID, courseId)
            putExtra(RecordingService.EXTRA_COURSE_NAME, course?.name ?: "")
            putExtra(RecordingService.EXTRA_TITLE, title)
        }
        isStartingLocal = true
        ContextCompat.startForegroundService(context, intent)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val micGranted = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val notificationGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            result[Manifest.permission.POST_NOTIFICATIONS] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            permissionDenied = false
            notificationsDenied = !notificationGranted
            launchStartService(lectureTitle.trim().ifEmpty { "课堂录音" })
        } else {
            permissionDenied = true
            isStartingLocal = false
        }
    }

    fun onStartClicked() {
        if (course == null) return
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val notificationGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            notificationsDenied = !notificationGranted
            launchStartService(lectureTitle.trim().ifEmpty { "课堂录音" })
        } else {
            val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
            } else {
                arrayOf(Manifest.permission.RECORD_AUDIO)
            }
            permissionLauncher.launch(permissions)
        }
    }

    // 保存成功后进入课堂详情，并清掉已保存状态，避免下次进入录音页误跳
    LaunchedEffect(recordingState) {
        when (val state = recordingState) {
            is RecordingState.Saved -> {
                RecordingSession.clearSaved()
                onFinished(state.lectureId)
            }
            is RecordingState.Failed -> {
                isStartingLocal = false
                stopRequested = false
            }
            is RecordingState.Recording -> {
                isStartingLocal = false
            }
            is RecordingState.Starting -> {
                isStartingLocal = true
            }
            RecordingState.Idle -> {
                isStartingLocal = false
                stopRequested = false
            }
        }
    }

    val activeRecording = recordingState as? RecordingState.Recording
    val starting = recordingState is RecordingState.Starting || (isStartingLocal && recordingState is RecordingState.Idle)
    val failed = recordingState as? RecordingState.Failed

    if (showStopDialog && activeRecording != null) {
        AlertDialog(
            onDismissRequest = { showStopDialog = false },
            title = { Text(text = "结束本次录音？") },
            text = {
                Text(
                    text = "将停止录音并保存 WAV 音频文件与课堂记录（已录制 ${
                        formatDuration((activeRecording.elapsedMs / 1000L).toInt())
                    }）。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showStopDialog = false
                        stopRequested = true
                        context.startService(
                            Intent(context, RecordingService::class.java)
                                .setAction(RecordingService.ACTION_STOP)
                        )
                    }
                ) {
                    Text(text = "结束并保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopDialog = false }) {
                    Text(text = "继续录音")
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
            if (activeRecording != null) {
                ActiveRecordingContent(
                    state = activeRecording,
                    stopRequested = stopRequested,
                    onAddMark = { RecordingSession.addMark() },
                    onPause = { RecordingSession.pause() },
                    onResume = { RecordingSession.resume() },
                    onStopClick = { showStopDialog = true }
                )
            } else {
                // ===== 录音准备界面 =====
                DemoBanner(
                    text = "真实录音：优先 16 kHz 单声道 16-bit WAV，设备不支持时自动切换兼容采样率；" +
                        "文件保存在应用私有目录并默认保留原始录音。"
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "课程",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = course?.name ?: "课程不存在或已删除",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (course == null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }

                OutlinedTextField(
                    value = lectureTitle,
                    onValueChange = { lectureTitle = it },
                    label = { Text(text = "课堂标题") },
                    placeholder = { Text(text = "例如：第 12 讲 · 卷积积分") },
                    singleLine = true,
                    enabled = !starting,
                    modifier = Modifier.fillMaxWidth()
                )

                if (notificationsDenied && !starting) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Text(
                            text = "未授予通知权限，通知栏可能不显示录音状态；后台录音仍可进行，可在系统设置中开启通知。",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (starting) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "正在启动录音服务…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    if (permissionDenied) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "需要麦克风权限才能录音。请重新授权；如果系统不再弹出授权框，请到系统设置中手动开启。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { onStartClicked() }) {
                                        Text(text = "重新授权")
                                    }
                                    TextButton(
                                        onClick = {
                                            val intent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                            context.startActivity(intent)
                                        }
                                    ) {
                                        Text(text = "打开系统设置")
                                    }
                                }
                            }
                        }
                    }

                    if (failed != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "录音未完成：${failed.message}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                if (!failed.partialFilePath.isNullOrBlank()) {
                                    Text(
                                        text = "已保留已写入的音频文件：${failed.partialFilePath}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                TextButton(onClick = { RecordingSession.clearFailed() }) {
                                    Text(text = "重新开始")
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { onStartClicked() },
                        enabled = course != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.padding(start = 8.dp))
                        Text(
                            text = "开始录音",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = "点击后开始真实录音，支持暂停、继续、标记重点，锁屏或切到其他应用也会继续录制。",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveRecordingContent(
    state: RecordingState.Recording,
    stopRequested: Boolean,
    onAddMark: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStopClick: () -> Unit
) {
    DemoBanner(text = "正在后台录音：切换其他应用或锁屏后会继续录制，可从通知栏查看状态并停止录音。")

    // 课程 + 课堂标题
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = state.courseName.ifBlank { "课堂" },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = state.lectureTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
    }

    // 录音时间
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "录音时间",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = formatDuration((state.elapsedMs / 1000L).toInt()),
            style = MaterialTheme.typography.displaySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 52.sp,
                lineHeight = 60.sp,
                letterSpacing = 1.sp
            ),
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        color = if (state.isPaused) {
                            MaterialTheme.colorScheme.outline
                        } else {
                            BrandSuccess
                        },
                        shape = CircleShape
                    )
            )
            Text(
                text = if (state.isPaused) "已暂停" else "正在录音",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // 声波动画区域
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            LiveWaveform(
                active = !state.isPaused,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
            )
        }
    }

    Text(
        text = "${formatSampleRate(state.sampleRate)} · 单声道 · 16-bit WAV · 已写入 ${formatFileSize(state.fileSizeBytes)}",
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    // 控制按钮：标记重点 / 暂停 / 继续
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(
            onClick = onAddMark,
            enabled = !stopRequested,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bookmark,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.padding(start = 4.dp))
            Text(
                text = "标记重点",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
        Button(
            onClick = onPause,
            enabled = !state.isPaused && !stopRequested,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.padding(start = 4.dp))
            Text(
                text = "暂停",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
        OutlinedButton(
            onClick = onResume,
            enabled = state.isPaused && !stopRequested,
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.padding(start = 4.dp))
            Text(
                text = "继续",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
    }

    // 结束按钮
    Button(
        onClick = onStopClick,
        enabled = !stopRequested,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        )
    ) {
        Icon(
            imageVector = Icons.Rounded.Stop,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.padding(start = 8.dp))
        Text(
            text = if (stopRequested) "正在保存…" else "结束录音",
            style = MaterialTheme.typography.titleMedium
        )
    }

    // 重点标记列表
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionHeader(
            title = "重点标记",
            tag = "${state.marks.size} 条"
        )
        if (state.marks.isEmpty()) {
            Text(
                text = "点击「标记重点」记录当前时间点，结束后会随课堂一起保存。",
                modifier = Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            state.marks.asReversed().forEachIndexed { index, mark ->
                if (index > 0) {
                    HairlineDivider()
                }
                MarkRow(mark = mark)
            }
        }
    }

    Text(
        text = "文件：${File(state.outputPath).name}",
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun MarkRow(mark: RecordingMarkInfo) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = formatDuration((mark.timeMs / 1000L).toInt()),
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = mark.label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

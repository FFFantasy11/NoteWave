package com.notewave.app.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notewave.app.NoteWaveApplication
import com.notewave.app.ui.components.KeyPointsPanel

@Composable
fun NotesScreen(
    sessionId: String,
    onOpenPlayer: (String, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val application = context.applicationContext as NoteWaveApplication
    val viewModel: NotesViewModel = viewModel(
        key = "notes_$sessionId",
        factory = NotesViewModel.factory(application, sessionId)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    text = "自动重点与手动重点（本地规则提取，候选内容摘自原文；修改、删除、新增均不会被自动提取覆盖）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = { viewModel.extractKeyPoints(force = true) },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 0.dp)
            ) {
                Text(text = "补充自动重点（仅新增未出现的候选，不覆盖已有内容）")
            }
            KeyPointsPanel(
                keyPoints = state.keyPoints,
                onUpdate = viewModel::updateKeyPoint,
                onDelete = viewModel::deleteKeyPoint,
                onAdd = viewModel::addKeyPoint,
                onJumpToTime = { timeMs -> onOpenPlayer(lecture.id, timeMs) },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "点击重点的时间戳可跳转到对应录音位置。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(bottom = 12.dp))
        }
    }
}

package com.notewave.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notewave.app.core.formatDuration
import com.notewave.app.data.entity.KeyPointEntity
import com.notewave.app.data.entity.KeyPointOrigins
import com.notewave.app.data.entity.KeyPointTypes

/** 用户可选的重点分类及中文标签 */
val keyPointCategoryOptions: List<Pair<String, String>> = listOf(
    KeyPointTypes.EMPHASIS to "强调",
    KeyPointTypes.DEFINITION to "定义/概念",
    KeyPointTypes.EXAM to "考试提示",
    KeyPointTypes.FORMULA to "公式/知识点",
    KeyPointTypes.TERM to "高频术语",
    KeyPointTypes.SUMMARY to "总结/结论",
    KeyPointTypes.MANUAL to "手动标记",
    KeyPointTypes.KEY_POINT to "重点"
)

fun keyPointTypeLabel(type: String): String = when (type) {
    KeyPointTypes.EMPHASIS -> "强调"
    KeyPointTypes.DEFINITION -> "定义/概念"
    KeyPointTypes.EXAM -> "考试提示"
    KeyPointTypes.FORMULA -> "公式/知识点"
    KeyPointTypes.TERM -> "高频术语"
    KeyPointTypes.SUMMARY -> "总结/结论"
    KeyPointTypes.MANUAL -> "手动标记"
    KeyPointTypes.HOMEWORK -> "作业"
    else -> "重点"
}

@Composable
fun KeyPointsPanel(
    keyPoints: List<KeyPointEntity>,
    onUpdate: (KeyPointEntity, String, String) -> Unit,
    onDelete: (KeyPointEntity) -> Unit,
    onAdd: (String, String) -> Unit,
    onJumpToTime: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingPoint by remember { mutableStateOf<KeyPointEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<KeyPointEntity?>(null) }

    editingPoint?.let { point ->
        KeyPointEditorDialog(
            title = "修改重点",
            initialContent = point.content,
            initialType = point.type,
            onDismiss = { editingPoint = null },
            onConfirm = { content, type ->
                onUpdate(point, content, type)
                editingPoint = null
            }
        )
    }
    if (showAddDialog) {
        KeyPointEditorDialog(
            title = "新增重点",
            initialContent = "",
            initialType = KeyPointTypes.KEY_POINT,
            onDismiss = { showAddDialog = false },
            onConfirm = { content, type ->
                onAdd(content, type)
                showAddDialog = false
            }
        )
    }
    deleteTarget?.let { point ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(text = "删除这条重点？") },
            text = {
                Text(
                    text = if (point.origin == KeyPointOrigins.AUTO) {
                        "这是自动提取的重点候选，删除后不会被自动提取重新生成。"
                    } else {
                        "这是你手动新增的重点，删除后无法恢复。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(point)
                        deleteTarget = null
                    }
                ) {
                    Text(text = "删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(text = "取消")
                }
            }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "共 ${keyPoints.size} 条重点",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                Text(text = "新增重点")
            }
        }

        if (keyPoints.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = "还没有重点。完成转写后会自动生成本地重点候选，也可以点击「新增重点」手动记录。",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            keyPoints.forEach { point ->
                KeyPointCard(
                    point = point,
                    onClickTime = { onJumpToTime(point.sourceStartMs) },
                    onEdit = { editingPoint = point },
                    onDelete = { deleteTarget = point }
                )
            }
        }
    }
}

@Composable
private fun KeyPointCard(
    point: KeyPointEntity,
    onClickTime: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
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
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                KeyPointCategoryChip(point.type)
                if (point.origin == KeyPointOrigins.USER) {
                    MiniTag(text = "手动新增")
                } else if (point.userEdited) {
                    MiniTag(text = "已编辑")
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "修改重点",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "删除重点",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            Text(
                text = point.content,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                onClick = onClickTime,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${formatDuration((point.sourceStartMs / 1000L).toInt())} · 点击跳转到录音",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun KeyPointCategoryChip(type: String) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (type) {
        KeyPointTypes.EMPHASIS -> scheme.secondaryContainer to scheme.onSecondaryContainer
        KeyPointTypes.DEFINITION -> scheme.primaryContainer to scheme.onPrimaryContainer
        KeyPointTypes.EXAM -> scheme.errorContainer to scheme.onErrorContainer
        KeyPointTypes.FORMULA -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        KeyPointTypes.SUMMARY -> scheme.primaryContainer to scheme.onPrimaryContainer
        KeyPointTypes.MANUAL -> scheme.secondaryContainer to scheme.onSecondaryContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
    }
    Surface(shape = RoundedCornerShape(6.dp), color = container) {
        Text(
            text = keyPointTypeLabel(type),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = content
        )
    }
}

@Composable
private fun MiniTag(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun KeyPointEditorDialog(
    title: String,
    initialContent: String,
    initialType: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var content by remember(initialContent) { mutableStateOf(initialContent) }
    var selectedType by remember(initialContent, initialType) { mutableStateOf(initialType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text(text = "重点内容") },
                    placeholder = { Text(text = "记录老师讲到的重点…") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "分类（可修改）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    keyPointCategoryOptions.forEach { (type, label) ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(text = label) }
                        )
                    }
                }
                Text(
                    text = "自动提取内容均摘自原文；修改后的内容不会被自动提取覆盖。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(content.trim(), selectedType) },
                enabled = content.isNotBlank()
            ) {
                Text(text = if (title == "新增重点") "添加" else "保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "取消")
            }
        }
    )
}

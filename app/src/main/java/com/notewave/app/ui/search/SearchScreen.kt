package com.notewave.app.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notewave.app.core.formatDateTimeLabel
import com.notewave.app.core.formatDuration
import com.notewave.app.core.formatMinutesLabelFromMs
import com.notewave.app.data.model.KeyPointSearchHit
import com.notewave.app.data.model.PersonalNoteSearchHit
import com.notewave.app.data.model.SearchResults
import com.notewave.app.data.model.TranscriptSearchHit
import com.notewave.app.ui.components.SectionHeader
import com.notewave.app.ui.components.keyPointTypeLabel

@Composable
fun SearchScreen(
    onOpenCourse: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenSessionNotes: (String) -> Unit,
    onOpenPlayer: (String, Long) -> Unit,
    initialQuery: String = "",
    modifier: Modifier = Modifier
) {
    val viewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory)
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank() && query != initialQuery) {
            viewModel.onQueryChange(initialQuery)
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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(text = "搜索课程、课堂、文字稿、重点、个人笔记…") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = viewModel::clear) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "清空搜索",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            )

            when {
                query.isBlank() -> {
                    Text(
                        text = "全部在本机数据库检索：课程名称、课堂标题、文字稿内容、重点内容、个人笔记。\n输入关键词开始搜索，结果点击即可跳转到对应页面或录音位置。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                searching -> {
                    Text(
                        text = "正在搜索…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                results.totalCount == 0 -> {
                    Text(
                        text = "没有找到与“${query.trim()}”相关的内容。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        searchResultItems(
                            results = results,
                            onOpenCourse = onOpenCourse,
                            onOpenSession = onOpenSession,
                            onOpenSessionNotes = onOpenSessionNotes,
                            onOpenPlayer = onOpenPlayer
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.searchResultItems(
    results: SearchResults,
    onOpenCourse: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenSessionNotes: (String) -> Unit,
    onOpenPlayer: (String, Long) -> Unit
) {
    if (results.courses.isNotEmpty()) {
        item { SectionHeader(title = "课程", tag = "${results.courses.size} 个") }
        items(results.courses.size) { index ->
            val course = results.courses[index]
            SearchRow(
                title = course.name,
                subtitle = "课程 · 点击查看课程详情",
                onClick = { onOpenCourse(course.id) }
            )
        }
    }
    if (results.lectures.isNotEmpty()) {
        item {
            Spacer(modifier = Modifier.padding(top = 4.dp))
            SectionHeader(title = "课堂", tag = "${results.lectures.size} 节")
        }
        items(results.lectures.size) { index ->
            val item = results.lectures[index]
            SearchRow(
                title = item.lecture.title,
                subtitle = "${item.courseName} · ${formatDateTimeLabel(item.lecture.startTime)} · ${
                    formatMinutesLabelFromMs(item.lecture.duration)
                }",
                onClick = { onOpenSession(item.lecture.id) }
            )
        }
    }
    if (results.transcriptHits.isNotEmpty()) {
        item {
            Spacer(modifier = Modifier.padding(top = 4.dp))
            SectionHeader(title = "文字稿", tag = "${results.transcriptHits.size} 条")
        }
        items(results.transcriptHits.size) { index ->
            val hit: TranscriptSearchHit = results.transcriptHits[index]
            SearchRow(
                title = hit.text,
                subtitle = "${hit.courseName} · ${hit.lectureTitle} · ${formatDuration((hit.startMs / 1000L).toInt())}",
                monoSubtitle = true,
                maxLines = 3,
                onClick = { onOpenPlayer(hit.lectureId, hit.startMs) }
            )
        }
    }
    if (results.keyPointHits.isNotEmpty()) {
        item {
            Spacer(modifier = Modifier.padding(top = 4.dp))
            SectionHeader(title = "重点", tag = "${results.keyPointHits.size} 条")
        }
        items(results.keyPointHits.size) { index ->
            val hit: KeyPointSearchHit = results.keyPointHits[index]
            SearchRow(
                title = hit.content,
                subtitle = "${hit.courseName} · ${hit.lectureTitle} · ${keyPointTypeLabel(hit.type)} · ${
                    formatDuration((hit.sourceStartMs / 1000L).toInt())
                }",
                maxLines = 3,
                onClick = { onOpenPlayer(hit.lectureId, hit.sourceStartMs) }
            )
        }
    }
    if (results.noteHits.isNotEmpty()) {
        item {
            Spacer(modifier = Modifier.padding(top = 4.dp))
            SectionHeader(title = "个人笔记", tag = "${results.noteHits.size} 条")
        }
        items(results.noteHits.size) { index ->
            val hit: PersonalNoteSearchHit = results.noteHits[index]
            SearchRow(
                title = hit.content,
                subtitle = "${hit.courseName} · ${hit.lectureTitle} · ${formatDateTimeLabel(hit.updatedAt)}",
                maxLines = 3,
                onClick = { onOpenSessionNotes(hit.lectureId) }
            )
        }
    }
}

@Composable
private fun SearchRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    monoSubtitle: Boolean = false,
    maxLines: Int = 2
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = subtitle,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = if (monoSubtitle) FontFamily.Monospace else FontFamily.Default,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
    }
}

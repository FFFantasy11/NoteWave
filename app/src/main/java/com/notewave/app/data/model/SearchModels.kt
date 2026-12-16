package com.notewave.app.data.model

import com.notewave.app.data.entity.CourseEntity

/** 阶段 8：全局搜索结果（全部来自本地 Room 真实数据） */
data class TranscriptSearchHit(
    val id: Long,
    val lectureId: String,
    val lectureTitle: String,
    val courseName: String,
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class KeyPointSearchHit(
    val id: Long,
    val lectureId: String,
    val lectureTitle: String,
    val courseName: String,
    val sourceStartMs: Long,
    val content: String,
    val type: String
)

data class PersonalNoteSearchHit(
    val id: Long,
    val lectureId: String,
    val lectureTitle: String,
    val courseName: String,
    val updatedAt: Long,
    val content: String
)

data class SearchResults(
    val courses: List<CourseEntity> = emptyList(),
    val lectures: List<LectureWithCourse> = emptyList(),
    val transcriptHits: List<TranscriptSearchHit> = emptyList(),
    val keyPointHits: List<KeyPointSearchHit> = emptyList(),
    val noteHits: List<PersonalNoteSearchHit> = emptyList()
) {
    val totalCount: Int
        get() = courses.size + lectures.size + transcriptHits.size + keyPointHits.size + noteHits.size
}

/** 存储空间管理 / 音频管理：音频文件 + 所属课堂与课程信息 */
data class AudioFileWithInfo(
    val id: Long,
    val lectureId: String,
    val lectureTitle: String,
    val courseName: String,
    val filePath: String,
    val format: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val lectureStartTime: Long,
    val retained: Boolean
)

package com.notewave.app.data.model

import androidx.room.Embedded
import com.notewave.app.data.entity.CourseEntity
import com.notewave.app.data.entity.LectureEntity

/**
 * 课程 + 统计信息（列表页展示用）。
 */
data class CourseWithStats(
    @Embedded val course: CourseEntity,
    val lectureCount: Int,
    val transcribedCount: Int
)

/**
 * 课堂 + 所属课程名（最近课堂、课堂详情页展示用）。
 */
data class LectureWithCourse(
    @Embedded val lecture: LectureEntity,
    val courseName: String
)

/**
 * 今日学习数据（首页统计用）。
 */
data class TodayStats(
    val todayDurationMs: Long = 0L,
    val todayLectureCount: Int = 0,
    val todayKeyPointCount: Int = 0
)

/**
 * 保存文字稿时的输入项。
 */
data class TranscriptDraft(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/**
 * 保存重点笔记时的输入项。
 */
data class KeyPointDraft(
    val content: String,
    val sourceStartMs: Long,
    val sourceEndMs: Long,
    val type: String = "key_point"
)

/**
 * 保存录音标记时的输入项。
 */
data class RecordingMarkerDraft(
    val timeMs: Long,
    val label: String = "重点标记"
)

/**
 * 删除单条课堂记录后的结果说明：数据库记录删了多少，音频文件一个都没动。
 */
data class LectureDeletionSummary(
    val lectureId: String,
    val lectureTitle: String,
    val transcriptSegmentCount: Int,
    val keyPointCount: Int,
    val audioRecordCount: Int,
    val audioFilePaths: List<String>,
    val physicalFilesDeleted: Boolean = false,
    val deletedAudioFileCount: Int = 0
)

/**
 * 删除课程后的结果说明：数据库记录删了多少，音频文件一个都没动。
 */
data class CourseDeletionSummary(
    val courseId: String,
    val courseName: String,
    val lectureCount: Int,
    val transcriptSegmentCount: Int,
    val keyPointCount: Int,
    val audioRecordCount: Int,
    val audioFilePaths: List<String>,
    val physicalFilesDeleted: Boolean = false,
    val deletedAudioFileCount: Int = 0
)

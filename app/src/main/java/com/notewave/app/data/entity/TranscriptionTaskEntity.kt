package com.notewave.app.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

enum class TranscriptionStatus {
    WAITING,
    TRANSCRIBING,
    COMPLETED,
    CANCELLED,
    FAILED
}

/**
 * 每节课堂的本地转写任务状态（数据库 v2 → v3 新增）。
 * 与 Lecture 一对一（lectureId 为主键）；取消/失败/异常中断时保留已完成的分段与 processedMs，
 * 重试时从 processedMs 继续，不重复转写已完成的音频。
 */
@Entity(
    tableName = "transcription_tasks",
    foreignKeys = [
        ForeignKey(
            entity = LectureEntity::class,
            parentColumns = ["id"],
            childColumns = ["lectureId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class TranscriptionTaskEntity(
    @PrimaryKey
    val lectureId: String,
    val modelId: String,
    val status: TranscriptionStatus,
    val totalMs: Long,
    val processedMs: Long,
    val progressPermille: Int,
    val segmentCount: Int,
    val errorMessage: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

package com.notewave.app.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 录音过程中用户主动标记的重点时间点（阶段 5 新增，数据库 v1 → v2）。
 * 所属课堂删除时级联删除；时间单位毫秒。
 */
@Entity(
    tableName = "recording_markers",
    foreignKeys = [
        ForeignKey(
            entity = LectureEntity::class,
            parentColumns = ["id"],
            childColumns = ["lectureId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["lectureId"])]
)
data class RecordingMarkerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val lectureId: String,
    val timeMs: Long,
    val label: String = "重点标记"
)

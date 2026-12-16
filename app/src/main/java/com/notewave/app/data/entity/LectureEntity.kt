package com.notewave.app.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * 课堂状态。
 */
enum class LectureStatus {
    /** 已保存课堂记录，等待转写 */
    PENDING,

    /** 已完成文字稿转写 */
    TRANSCRIBED
}

/**
 * 课堂表。
 * courseId 外键指向 courses.id；删除课程时数据库层会级联删除课堂记录。
 * 注意：这里只负责数据库记录，不涉及任何音频文件的删除。
 */
@Entity(
    tableName = "lectures",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["courseId"])]
)
data class LectureEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val courseId: String,
    val title: String,
    val startTime: Long = System.currentTimeMillis(),
    /** 课堂时长，单位毫秒 */
    val duration: Long = 0L,
    val status: LectureStatus = LectureStatus.PENDING,
    /** 个人笔记（我的笔记） */
    val notes: String = "",
    /** 是否已执行过自动重点提取（阶段 7，v4 新增） */
    @ColumnInfo(defaultValue = "0")
    val keyPointsExtracted: Boolean = false
)

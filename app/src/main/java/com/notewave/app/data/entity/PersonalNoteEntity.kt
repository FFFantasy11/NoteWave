package com.notewave.app.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 个人笔记表（阶段 8）：一节课堂可以创建多条个人笔记，按课堂归档、长期保存在本地 Room。
 */
@Entity(
    tableName = "personal_notes",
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
data class PersonalNoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val lectureId: String,
    val content: String,
    val createdAt: Long,
    val updatedAt: Long
)

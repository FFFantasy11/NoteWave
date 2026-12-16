package com.notewave.app.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 音频文件表（只保存元数据与路径引用）。
 *
 * 重要约定：删除本表中的记录、删除课堂或删除课程时，都只操作数据库，
 * 绝不删除 filePath 指向的音频文件本身，避免用户录音被误删。
 */
@Entity(
    tableName = "audio_files",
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
data class AudioFileEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val lectureId: String,
    val filePath: String,
    val format: String,
    val sizeBytes: Long,
    val retained: Boolean = true
)

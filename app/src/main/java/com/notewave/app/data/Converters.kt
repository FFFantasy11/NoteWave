package com.notewave.app.data

import androidx.room.TypeConverter
import com.notewave.app.data.entity.LectureStatus
import com.notewave.app.data.entity.TranscriptionStatus

/**
 * Room 类型转换器：枚举以名称字符串存入数据库，便于后续迁移与查询。
 */
class Converters {

    @TypeConverter
    fun fromLectureStatus(status: LectureStatus): String = status.name

    @TypeConverter
    fun toLectureStatus(value: String): LectureStatus =
        runCatching { LectureStatus.valueOf(value) }.getOrDefault(LectureStatus.PENDING)

    @TypeConverter
    fun fromTranscriptionStatus(status: TranscriptionStatus): String = status.name

    @TypeConverter
    fun toTranscriptionStatus(value: String): TranscriptionStatus =
        runCatching { TranscriptionStatus.valueOf(value) }.getOrDefault(TranscriptionStatus.FAILED)
}

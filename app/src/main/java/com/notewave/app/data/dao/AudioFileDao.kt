package com.notewave.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.notewave.app.data.entity.AudioFileEntity
import com.notewave.app.data.model.AudioFileWithInfo
import kotlinx.coroutines.flow.Flow

@Dao
interface AudioFileDao {

    @Query("SELECT * FROM audio_files WHERE lectureId = :lectureId ORDER BY id ASC")
    fun observeByLecture(lectureId: String): Flow<List<AudioFileEntity>>

    @Query("SELECT * FROM audio_files WHERE lectureId = :lectureId LIMIT 1")
    suspend fun getByLecture(lectureId: String): AudioFileEntity?

    @Query("SELECT * FROM audio_files WHERE lectureId IN (:lectureIds)")
    suspend fun getByLectureIds(lectureIds: List<String>): List<AudioFileEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(audio: AudioFileEntity): Long

    @Query("UPDATE audio_files SET retained = :retained WHERE id = :id")
    suspend fun updateRetained(id: Long, retained: Boolean)

    @Query("UPDATE audio_files SET sizeBytes = :sizeBytes WHERE id = :id")
    suspend fun updateSize(id: Long, sizeBytes: Long)

    @Query("SELECT * FROM audio_files ORDER BY id DESC LIMIT 1")
    suspend fun getLatest(): AudioFileEntity?

    @Query("DELETE FROM audio_files WHERE lectureId = :lectureId")
    suspend fun deleteByLecture(lectureId: String)

    @Query("DELETE FROM audio_files WHERE lectureId IN (:lectureIds)")
    suspend fun deleteByLectureIds(lectureIds: List<String>)

    @Query("DELETE FROM audio_files WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        """
        SELECT a.id AS id, a.lectureId AS lectureId, l.title AS lectureTitle, c.name AS courseName,
               a.filePath AS filePath, a.format AS format, a.sizeBytes AS sizeBytes,
               l.duration AS durationMs, l.startTime AS lectureStartTime, a.retained AS retained
        FROM audio_files a
        INNER JOIN lectures l ON l.id = a.lectureId
        INNER JOIN courses c ON c.id = l.courseId
        ORDER BY l.startTime DESC, a.id DESC
        """
    )
    fun observeAllWithInfo(): Flow<List<AudioFileWithInfo>>
}

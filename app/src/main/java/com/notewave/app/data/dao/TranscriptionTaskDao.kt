package com.notewave.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.notewave.app.data.entity.TranscriptionStatus
import com.notewave.app.data.entity.TranscriptionTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TranscriptionTaskDao {

    @Query("SELECT * FROM transcription_tasks WHERE lectureId = :lectureId LIMIT 1")
    fun observeByLecture(lectureId: String): Flow<TranscriptionTaskEntity?>

    @Query("SELECT * FROM transcription_tasks WHERE lectureId = :lectureId LIMIT 1")
    suspend fun getByLecture(lectureId: String): TranscriptionTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TranscriptionTaskEntity)

    @Query(
        "UPDATE transcription_tasks SET status = :status, processedMs = :processedMs, " +
            "progressPermille = :progressPermille, segmentCount = :segmentCount, " +
            "errorMessage = :errorMessage, updatedAt = :updatedAt WHERE lectureId = :lectureId"
    )
    suspend fun updateState(
        lectureId: String,
        status: TranscriptionStatus,
        processedMs: Long,
        progressPermille: Int,
        segmentCount: Int,
        errorMessage: String?,
        updatedAt: Long
    ): Int

    @Query("UPDATE transcription_tasks SET totalMs = :totalMs WHERE lectureId = :lectureId")
    suspend fun updateTotalMs(lectureId: String, totalMs: Long)

    @Query("SELECT * FROM transcription_tasks WHERE status IN ('WAITING', 'TRANSCRIBING')")
    suspend fun getUnfinished(): List<TranscriptionTaskEntity>

    @Query("DELETE FROM transcription_tasks WHERE lectureId = :lectureId")
    suspend fun deleteByLecture(lectureId: String)

    @Query("DELETE FROM transcription_tasks WHERE lectureId IN (:lectureIds)")
    suspend fun deleteByLectureIds(lectureIds: List<String>)
}

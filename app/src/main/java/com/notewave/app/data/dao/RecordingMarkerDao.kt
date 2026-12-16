package com.notewave.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.notewave.app.data.entity.RecordingMarkerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingMarkerDao {

    @Query("SELECT * FROM recording_markers WHERE lectureId = :lectureId ORDER BY timeMs ASC, id ASC")
    fun observeByLecture(lectureId: String): Flow<List<RecordingMarkerEntity>>

    @Query("SELECT * FROM recording_markers WHERE lectureId = :lectureId ORDER BY timeMs ASC, id ASC")
    suspend fun getByLecture(lectureId: String): List<RecordingMarkerEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(markers: List<RecordingMarkerEntity>)

    @Query("DELETE FROM recording_markers WHERE lectureId = :lectureId")
    suspend fun deleteByLecture(lectureId: String)

    @Query("DELETE FROM recording_markers WHERE lectureId IN (:lectureIds)")
    suspend fun deleteByLectureIds(lectureIds: List<String>)

    @Query("SELECT COUNT(*) FROM recording_markers WHERE lectureId = :lectureId")
    suspend fun countByLecture(lectureId: String): Int
}

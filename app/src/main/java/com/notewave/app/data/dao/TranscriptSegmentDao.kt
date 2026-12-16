package com.notewave.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.notewave.app.data.entity.TranscriptSegmentEntity
import com.notewave.app.data.model.TranscriptSearchHit
import kotlinx.coroutines.flow.Flow

@Dao
interface TranscriptSegmentDao {

    @Query("SELECT * FROM transcript_segments WHERE lectureId = :lectureId ORDER BY startMs ASC, id ASC")
    fun observeByLecture(lectureId: String): Flow<List<TranscriptSegmentEntity>>

    @Query("SELECT * FROM transcript_segments WHERE lectureId = :lectureId ORDER BY startMs ASC, id ASC")
    suspend fun getByLecture(lectureId: String): List<TranscriptSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(segments: List<TranscriptSegmentEntity>)

    @Query("DELETE FROM transcript_segments WHERE lectureId = :lectureId")
    suspend fun deleteByLecture(lectureId: String)

    @Query("DELETE FROM transcript_segments WHERE lectureId IN (:lectureIds)")
    suspend fun deleteByLectureIds(lectureIds: List<String>)

    @Query("SELECT COUNT(*) FROM transcript_segments WHERE lectureId = :lectureId")
    suspend fun countByLecture(lectureId: String): Int

    @Query("UPDATE transcript_segments SET text = :text WHERE id = :id")
    suspend fun updateText(id: Long, text: String)

    @Query(
        """
        SELECT ts.id AS id, ts.lectureId AS lectureId, l.title AS lectureTitle,
               c.name AS courseName, ts.startMs AS startMs, ts.endMs AS endMs, ts.text AS text
        FROM transcript_segments ts
        INNER JOIN lectures l ON l.id = ts.lectureId
        INNER JOIN courses c ON c.id = l.courseId
        WHERE ts.text LIKE '%' || :query || '%'
        ORDER BY l.startTime DESC, ts.startMs ASC
        LIMIT 60
        """
    )
    suspend fun searchText(query: String): List<TranscriptSearchHit>
}

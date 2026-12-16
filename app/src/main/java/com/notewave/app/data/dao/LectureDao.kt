package com.notewave.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.notewave.app.data.entity.LectureEntity
import com.notewave.app.data.entity.LectureStatus
import com.notewave.app.data.model.LectureWithCourse
import com.notewave.app.data.model.TodayStats
import kotlinx.coroutines.flow.Flow

@Dao
interface LectureDao {

    @Query("SELECT * FROM lectures WHERE courseId = :courseId ORDER BY startTime DESC")
    fun observeByCourse(courseId: String): Flow<List<LectureEntity>>

    @Query("SELECT * FROM lectures WHERE courseId = :courseId ORDER BY startTime DESC")
    suspend fun getByCourseId(courseId: String): List<LectureEntity>

    @Query(
        """
        SELECT l.*, c.name AS courseName
        FROM lectures l
        INNER JOIN courses c ON c.id = l.courseId
        ORDER BY l.startTime DESC
        LIMIT :limit
        """
    )
    fun observeRecentWithCourse(limit: Int): Flow<List<LectureWithCourse>>

    @Query("SELECT * FROM lectures WHERE id = :id")
    fun observeById(id: String): Flow<LectureEntity?>

    @Query("SELECT * FROM lectures WHERE id = :id")
    suspend fun getById(id: String): LectureEntity?

    @Query(
        """
        SELECT l.*, c.name AS courseName
        FROM lectures l
        INNER JOIN courses c ON c.id = l.courseId
        WHERE l.id = :id
        """
    )
    fun observeWithCourse(id: String): Flow<LectureWithCourse?>

    @Query("SELECT * FROM lectures WHERE title = :title ORDER BY startTime DESC LIMIT 1")
    suspend fun getByTitle(title: String): LectureEntity?

    @Query(
        """
        SELECT l.*, c.name AS courseName
        FROM lectures l
        INNER JOIN courses c ON c.id = l.courseId
        WHERE l.title LIKE '%' || :query || '%'
        ORDER BY l.startTime DESC
        LIMIT 30
        """
    )
    suspend fun searchByTitle(query: String): List<LectureWithCourse>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(lecture: LectureEntity)

    @Update
    suspend fun update(lecture: LectureEntity)

    @Query("UPDATE lectures SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: LectureStatus)

    @Query("UPDATE lectures SET notes = :notes WHERE id = :id")
    suspend fun updateNotes(id: String, notes: String)

    @Query("UPDATE lectures SET duration = :duration WHERE id = :id")
    suspend fun updateDuration(id: String, duration: Long)

    @Query("UPDATE lectures SET keyPointsExtracted = :extracted WHERE id = :id")
    suspend fun updateKeyPointsExtracted(id: String, extracted: Boolean)

    @Query("DELETE FROM lectures WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM lectures WHERE courseId = :courseId")
    suspend fun deleteByCourseId(courseId: String)

    @Query(
        """
        SELECT
            (SELECT COALESCE(SUM(duration), 0) FROM lectures WHERE startTime >= :since) AS todayDurationMs,
            (SELECT COUNT(*) FROM lectures WHERE startTime >= :since) AS todayLectureCount,
            (SELECT COUNT(*) FROM key_points kp INNER JOIN lectures l ON l.id = kp.lectureId WHERE l.startTime >= :since AND kp.dismissed = 0) AS todayKeyPointCount
        """
    )
    fun observeTodayStats(since: Long): Flow<TodayStats>
}

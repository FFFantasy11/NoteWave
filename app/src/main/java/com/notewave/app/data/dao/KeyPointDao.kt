package com.notewave.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.notewave.app.data.entity.KeyPointEntity
import com.notewave.app.data.model.KeyPointSearchHit
import kotlinx.coroutines.flow.Flow

@Dao
interface KeyPointDao {

    @Query("SELECT * FROM key_points WHERE lectureId = :lectureId AND dismissed = 0 ORDER BY sourceStartMs ASC, id ASC")
    fun observeByLecture(lectureId: String): Flow<List<KeyPointEntity>>

    /** 包含已软删除的自动重点，供自动提取判断 autoKey 是否已存在（避免复活用户删除的条目） */
    @Query("SELECT * FROM key_points WHERE lectureId = :lectureId ORDER BY sourceStartMs ASC, id ASC")
    suspend fun getAllByLecture(lectureId: String): List<KeyPointEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(points: List<KeyPointEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(point: KeyPointEntity): Long

    @Query("UPDATE key_points SET content = :content, type = :type, userEdited = 1 WHERE id = :id")
    suspend fun updateUserPoint(id: Long, content: String, type: String)

    @Query("UPDATE key_points SET dismissed = 1 WHERE id = :id")
    suspend fun dismissById(id: Long)

    @Query("DELETE FROM key_points WHERE lectureId = :lectureId")
    suspend fun deleteByLecture(lectureId: String)

    @Query("DELETE FROM key_points WHERE lectureId IN (:lectureIds)")
    suspend fun deleteByLectureIds(lectureIds: List<String>)

    @Query("DELETE FROM key_points WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM key_points WHERE lectureId = :lectureId AND dismissed = 0")
    suspend fun countByLecture(lectureId: String): Int

    @Query(
        """
        SELECT kp.id AS id, kp.lectureId AS lectureId, l.title AS lectureTitle,
               c.name AS courseName, kp.sourceStartMs AS sourceStartMs, kp.content AS content,
               kp.type AS type
        FROM key_points kp
        INNER JOIN lectures l ON l.id = kp.lectureId
        INNER JOIN courses c ON c.id = l.courseId
        WHERE kp.content LIKE '%' || :query || '%' AND kp.dismissed = 0
        ORDER BY l.startTime DESC, kp.sourceStartMs ASC
        LIMIT 60
        """
    )
    suspend fun searchActive(query: String): List<KeyPointSearchHit>
}

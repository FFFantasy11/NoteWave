package com.notewave.app.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.notewave.app.data.entity.CourseEntity
import com.notewave.app.data.model.CourseWithStats
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {

    @Query(
        """
        SELECT c.*,
               (SELECT COUNT(*) FROM lectures l WHERE l.courseId = c.id) AS lectureCount,
               (SELECT COUNT(*) FROM lectures l WHERE l.courseId = c.id AND l.status = 'TRANSCRIBED') AS transcribedCount
        FROM courses c
        ORDER BY c.createdAt DESC
        """
    )
    fun observeAllWithStats(): Flow<List<CourseWithStats>>

    @Query("SELECT * FROM courses WHERE id = :id")
    fun observeById(id: String): Flow<CourseEntity?>

    @Query("SELECT * FROM courses WHERE id = :id")
    suspend fun getById(id: String): CourseEntity?

    @Query("SELECT * FROM courses WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): CourseEntity?

    @Query("SELECT * FROM courses WHERE name LIKE '%' || :query || '%' ORDER BY createdAt DESC LIMIT 30")
    suspend fun searchByName(query: String): List<CourseEntity>

    @Query("SELECT * FROM courses ORDER BY createdAt DESC LIMIT 1")
    suspend fun getFirst(): CourseEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(course: CourseEntity)

    @Update
    suspend fun update(course: CourseEntity)

    @Delete
    suspend fun delete(course: CourseEntity)

    @Query("DELETE FROM courses WHERE id = :id")
    suspend fun deleteById(id: String)
}

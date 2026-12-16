package com.notewave.app.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.notewave.app.data.entity.PersonalNoteEntity
import com.notewave.app.data.model.PersonalNoteSearchHit
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonalNoteDao {

    @Query("SELECT * FROM personal_notes WHERE lectureId = :lectureId ORDER BY updatedAt DESC, id DESC")
    fun observeByLecture(lectureId: String): Flow<List<PersonalNoteEntity>>

    @Query("SELECT * FROM personal_notes WHERE lectureId = :lectureId ORDER BY updatedAt DESC, id DESC")
    suspend fun getByLecture(lectureId: String): List<PersonalNoteEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(note: PersonalNoteEntity): Long

    @Query("UPDATE personal_notes SET content = :content, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateContent(id: Long, content: String, updatedAt: Long)

    @Query("DELETE FROM personal_notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM personal_notes WHERE lectureId = :lectureId")
    suspend fun deleteByLecture(lectureId: String)

    @Query("DELETE FROM personal_notes WHERE lectureId IN (:lectureIds)")
    suspend fun deleteByLectureIds(lectureIds: List<String>)

    @Query(
        """
        SELECT pn.id AS id, pn.lectureId AS lectureId, l.title AS lectureTitle,
               c.name AS courseName, pn.updatedAt AS updatedAt, pn.content AS content
        FROM personal_notes pn
        INNER JOIN lectures l ON l.id = pn.lectureId
        INNER JOIN courses c ON c.id = l.courseId
        WHERE pn.content LIKE '%' || :query || '%'
        ORDER BY l.startTime DESC, pn.updatedAt DESC
        LIMIT 60
        """
    )
    suspend fun search(query: String): List<PersonalNoteSearchHit>
}

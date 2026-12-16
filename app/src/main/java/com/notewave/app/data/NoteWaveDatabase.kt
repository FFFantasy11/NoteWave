package com.notewave.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.notewave.app.data.dao.AudioFileDao
import com.notewave.app.data.dao.CourseDao
import com.notewave.app.data.dao.KeyPointDao
import com.notewave.app.data.dao.LectureDao
import com.notewave.app.data.dao.PersonalNoteDao
import com.notewave.app.data.dao.RecordingMarkerDao
import com.notewave.app.data.dao.TranscriptionTaskDao
import com.notewave.app.data.dao.TranscriptSegmentDao
import com.notewave.app.data.entity.AudioFileEntity
import com.notewave.app.data.entity.CourseEntity
import com.notewave.app.data.entity.KeyPointEntity
import com.notewave.app.data.entity.LectureEntity
import com.notewave.app.data.entity.PersonalNoteEntity
import com.notewave.app.data.entity.RecordingMarkerEntity
import com.notewave.app.data.entity.TranscriptSegmentEntity
import com.notewave.app.data.entity.TranscriptionTaskEntity

@Database(
    entities = [
        CourseEntity::class,
        LectureEntity::class,
        TranscriptSegmentEntity::class,
        KeyPointEntity::class,
        AudioFileEntity::class,
        RecordingMarkerEntity::class,
        TranscriptionTaskEntity::class,
        PersonalNoteEntity::class
    ],
    version = 5,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class NoteWaveDatabase : RoomDatabase() {

    abstract fun courseDao(): CourseDao
    abstract fun lectureDao(): LectureDao
    abstract fun transcriptSegmentDao(): TranscriptSegmentDao
    abstract fun keyPointDao(): KeyPointDao
    abstract fun audioFileDao(): AudioFileDao
    abstract fun recordingMarkerDao(): RecordingMarkerDao
    abstract fun transcriptionTaskDao(): TranscriptionTaskDao
    abstract fun personalNoteDao(): PersonalNoteDao

    companion object {
        private const val DATABASE_NAME = "notewave.db"

        @Volatile
        private var INSTANCE: NoteWaveDatabase? = null

        fun getInstance(context: Context): NoteWaveDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NoteWaveDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(*DatabaseMigrations.ALL)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

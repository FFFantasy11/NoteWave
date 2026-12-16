package com.notewave.app.ui.session

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.entity.AudioFileEntity
import com.notewave.app.data.entity.KeyPointEntity
import com.notewave.app.data.entity.PersonalNoteEntity
import com.notewave.app.data.entity.RecordingMarkerEntity
import com.notewave.app.data.entity.TranscriptSegmentEntity
import com.notewave.app.data.entity.TranscriptionTaskEntity
import com.notewave.app.data.model.LectureWithCourse
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SessionDetailUiState(
    val lectureWithCourse: LectureWithCourse? = null,
    val transcriptCount: Int = 0,
    val transcriptPreview: List<TranscriptSegmentEntity> = emptyList(),
    val keyPointCount: Int = 0,
    val keyPoints: List<KeyPointEntity> = emptyList(),
    val audioFiles: List<AudioFileEntity> = emptyList(),
    val recordingMarkers: List<RecordingMarkerEntity> = emptyList(),
    val personalNotes: List<PersonalNoteEntity> = emptyList(),
    val transcriptionTask: TranscriptionTaskEntity? = null,
    val loaded: Boolean = false
)

class SessionDetailViewModel(
    application: Application,
    private val lectureId: String
) : AndroidViewModel(application) {

    private val repository = (application as NoteWaveApplication).repository

    init {
        // 打开课堂详情时，如尚未提取且已有文字稿，自动生成本地重点候选（失败不影响录音/转写）
        viewModelScope.launch {
            runCatching { repository.extractKeyPoints(lectureId) }
        }
    }

    private val baseState: Flow<SessionDetailUiState> = combine(
        repository.observeLectureWithCourse(lectureId),
        repository.observeTranscript(lectureId),
        repository.observeKeyPoints(lectureId),
        repository.observeAudioFiles(lectureId),
        repository.observeRecordingMarkers(lectureId)
    ) { lecture, transcript, keyPoints, audioFiles, markers ->
        SessionDetailUiState(
            lectureWithCourse = lecture,
            transcriptCount = transcript.size,
            transcriptPreview = transcript.take(4),
            keyPointCount = keyPoints.size,
            keyPoints = keyPoints,
            audioFiles = audioFiles,
            recordingMarkers = markers,
            loaded = true
        )
    }

    val uiState: StateFlow<SessionDetailUiState> = combine(
        baseState,
        repository.observePersonalNotes(lectureId),
        repository.observeTranscriptionTask(lectureId)
    ) { base, notes, task ->
        base.copy(personalNotes = notes, transcriptionTask = task)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SessionDetailUiState()
    )

    private val _lectureDeleted = MutableStateFlow(false)
    val lectureDeleted: StateFlow<Boolean> = _lectureDeleted.asStateFlow()

    fun updateKeyPoint(point: KeyPointEntity, content: String, type: String) {
        viewModelScope.launch {
            runCatching { repository.updateKeyPoint(point.id, content, type) }
        }
    }

    fun addKeyPoint(content: String, type: String) {
        viewModelScope.launch {
            runCatching { repository.addUserKeyPoint(lectureId, content, type) }
        }
    }

    fun deleteKeyPoint(point: KeyPointEntity) {
        viewModelScope.launch {
            runCatching { repository.deleteKeyPoint(point) }
        }
    }

    fun saveNotes(text: String) {
        viewModelScope.launch {
            runCatching { repository.updateLectureNotes(lectureId, text) }
        }
    }

    fun addPersonalNote(content: String) {
        viewModelScope.launch {
            runCatching { repository.addPersonalNote(lectureId, content) }
        }
    }

    fun updatePersonalNote(id: Long, content: String) {
        viewModelScope.launch {
            runCatching { repository.updatePersonalNote(id, content) }
        }
    }

    fun deletePersonalNote(id: Long) {
        viewModelScope.launch {
            runCatching { repository.deletePersonalNote(id) }
        }
    }

    /** 单独删除原始录音（保留文字稿、重点、个人笔记） */
    fun deleteAudioForLecture() {
        viewModelScope.launch {
            runCatching { repository.deleteAudioFilesForLecture(lectureId) }
        }
    }

    fun buildExportText(onReady: (String?) -> Unit) {
        viewModelScope.launch {
            val text = runCatching { repository.buildLectureExportText(lectureId) }.getOrNull()
            onReady(text)
        }
    }

    fun extractKeyPoints(force: Boolean = false) {
        viewModelScope.launch {
            runCatching { repository.extractKeyPoints(lectureId, force) }
        }
    }

    fun deleteLecture(deleteAudioFiles: Boolean = false) {
        viewModelScope.launch {
            repository.deleteLecture(lectureId, deleteAudioFiles = deleteAudioFiles)
            _lectureDeleted.value = true
        }
    }

    companion object {
        fun factory(application: Application, lectureId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { SessionDetailViewModel(application, lectureId) }
            }
    }
}

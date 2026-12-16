package com.notewave.app.ui.transcript

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.entity.AudioFileEntity
import com.notewave.app.data.entity.TranscriptSegmentEntity
import com.notewave.app.data.entity.TranscriptionTaskEntity
import com.notewave.app.data.model.LectureWithCourse
import com.notewave.app.transcription.TranscriptionManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TranscriptUiState(
    val lectureWithCourse: LectureWithCourse? = null,
    val audioFiles: List<AudioFileEntity> = emptyList(),
    val segments: List<TranscriptSegmentEntity> = emptyList(),
    val task: TranscriptionTaskEntity? = null,
    val loaded: Boolean = false
)

class TranscriptViewModel(
    application: Application,
    private val lectureId: String
) : AndroidViewModel(application) {

    private val repository = (application as NoteWaveApplication).repository

    val uiState: StateFlow<TranscriptUiState> = combine(
        repository.observeLectureWithCourse(lectureId),
        repository.observeAudioFiles(lectureId),
        repository.observeTranscript(lectureId),
        repository.observeTranscriptionTask(lectureId)
    ) { lecture, audioFiles, segments, task ->
        TranscriptUiState(
            lectureWithCourse = lecture,
            audioFiles = audioFiles,
            segments = segments,
            task = task,
            loaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TranscriptUiState()
    )

    fun startTranscription(modelId: String) {
        TranscriptionManager.startNewTask(lectureId, modelId)
    }

    fun retry() {
        TranscriptionManager.retryTask(lectureId)
    }

    fun cancel() {
        TranscriptionManager.cancelTask(lectureId)
    }

    fun updateSegmentText(segmentId: Long, text: String) {
        viewModelScope.launch {
            runCatching { repository.updateTranscriptSegmentText(segmentId, text) }
        }
    }

    companion object {
        fun factory(application: Application, lectureId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { TranscriptViewModel(application, lectureId) }
            }
    }
}

package com.notewave.app.ui.notes

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.entity.KeyPointEntity
import com.notewave.app.data.model.LectureWithCourse
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NotesUiState(
    val lectureWithCourse: LectureWithCourse? = null,
    val keyPoints: List<KeyPointEntity> = emptyList(),
    val loaded: Boolean = false
)

class NotesViewModel(
    application: Application,
    private val lectureId: String
) : AndroidViewModel(application) {

    private val repository = (application as NoteWaveApplication).repository

    init {
        viewModelScope.launch {
            runCatching { repository.extractKeyPoints(lectureId) }
        }
    }

    val uiState: StateFlow<NotesUiState> = combine(
        repository.observeLectureWithCourse(lectureId),
        repository.observeKeyPoints(lectureId)
    ) { lecture, keyPoints ->
        NotesUiState(lectureWithCourse = lecture, keyPoints = keyPoints, loaded = true)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NotesUiState()
    )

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

    fun extractKeyPoints(force: Boolean = false) {
        viewModelScope.launch {
            runCatching { repository.extractKeyPoints(lectureId, force) }
        }
    }

    companion object {
        fun factory(application: Application, lectureId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { NotesViewModel(application, lectureId) }
            }
    }
}

package com.notewave.app.ui.courses

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.entity.CourseEntity
import com.notewave.app.data.entity.LectureEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CourseDetailUiState(
    val course: CourseEntity? = null,
    val lectures: List<LectureEntity> = emptyList(),
    val loaded: Boolean = false
)

class CourseDetailViewModel(
    application: Application,
    private val courseId: String
) : AndroidViewModel(application) {

    private val repository = (application as NoteWaveApplication).repository

    val uiState: StateFlow<CourseDetailUiState> = combine(
        repository.observeCourse(courseId),
        repository.observeLecturesByCourse(courseId)
    ) { course, lectures ->
        CourseDetailUiState(course = course, lectures = lectures, loaded = true)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CourseDetailUiState()
    )

    private val _courseDeleted = MutableStateFlow(false)
    val courseDeleted: StateFlow<Boolean> = _courseDeleted.asStateFlow()

    fun updateCourse(name: String, description: String, color: Int) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.updateCourse(courseId, name, description, color)
        }
    }

    fun deleteLecture(lectureId: String) {
        viewModelScope.launch {
            repository.deleteLecture(lectureId)
        }
    }

    fun deleteCourse(deleteAudioFiles: Boolean = false) {
        viewModelScope.launch {
            repository.deleteCourse(courseId, deleteAudioFiles = deleteAudioFiles)
            _courseDeleted.value = true
        }
    }

    companion object {
        fun factory(application: Application, courseId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { CourseDetailViewModel(application, courseId) }
            }
    }
}

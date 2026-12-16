package com.notewave.app.ui.courses

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.model.CourseWithStats
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CourseListViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as NoteWaveApplication).repository

    val courses: StateFlow<List<CourseWithStats>> = repository.observeCoursesWithStats()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun createCourse(name: String, description: String, color: Int) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createCourse(name = name, description = description, color = color)
        }
    }
}

package com.notewave.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.model.CourseWithStats
import com.notewave.app.data.model.LectureWithCourse
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val todayMinutes: Int = 0,
    val todayLectureCount: Int = 0,
    val todayKeyPointCount: Int = 0,
    val recentLectures: List<LectureWithCourse> = emptyList(),
    val courses: List<CourseWithStats> = emptyList(),
    val loaded: Boolean = false
)

/**
 * 首页 ViewModel：数据全部来自 Room 数据库的 Flow。
 */
class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as NoteWaveApplication).repository

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeTodayStats(),
        repository.observeRecentLectures(limit = 3),
        repository.observeCoursesWithStats()
    ) { stats, recent, courses ->
        HomeUiState(
            todayMinutes = (stats.todayDurationMs / 60_000L).toInt(),
            todayLectureCount = stats.todayLectureCount,
            todayKeyPointCount = stats.todayKeyPointCount,
            recentLectures = recent,
            courses = courses,
            loaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    /**
     * 从首页新建课程：创建成功后把新课程 ID 回调给界面，用于直接进入录音。
     */
    fun createCourse(
        name: String,
        description: String,
        color: Int,
        onCreated: (String) -> Unit
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.createCourse(name = name, description = description, color = color)
            onCreated(id)
        }
    }
}

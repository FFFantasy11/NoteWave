package com.notewave.app.ui.recording

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.entity.CourseEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * 录音页 ViewModel：只负责提供当前课程信息。
 * 录音状态与计时由前台服务和全局 [com.notewave.app.audio.RecordingSession] 持有，
 * 这样切到后台、锁屏或界面重建时录音都不会中断。
 */
class RecordingViewModel(
    application: Application,
    courseId: String
) : AndroidViewModel(application) {

    private val repository = (application as NoteWaveApplication).repository

    val course: StateFlow<CourseEntity?> = repository.observeCourse(courseId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    companion object {
        fun factory(application: Application, courseId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { RecordingViewModel(application, courseId) }
            }
    }
}

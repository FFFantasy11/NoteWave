package com.notewave.app.ui.storage

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.entity.AudioFileEntity
import com.notewave.app.data.model.AudioFileWithInfo
import com.notewave.app.transcription.ModelManager
import com.notewave.app.transcription.ModelManager.ModelState
import com.notewave.app.transcription.ModelManager.ModelStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StorageUiState(
    val audioFiles: List<AudioFileWithInfo> = emptyList(),
    val modelStates: List<ModelState> = emptyList(),
    val loaded: Boolean = false
) {
    val totalAudioBytes: Long get() = audioFiles.sumOf { it.sizeBytes }
    val totalModelBytes: Long get() = modelStates
        .filter { it.status == ModelStatus.INSTALLED }
        .sumOf { it.fileSizeBytes }
    val installedModelCount: Int get() = modelStates.count { it.status == ModelStatus.INSTALLED }
}

class StorageViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as NoteWaveApplication).repository

    val uiState: StateFlow<StorageUiState> = combine(
        repository.observeAllAudioWithInfo(),
        ModelManager.states
    ) { audioFiles, models ->
        StorageUiState(audioFiles = audioFiles, modelStates = models, loaded = true)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StorageUiState()
    )

    fun refreshModels() {
        ModelManager.refresh()
    }

    fun deleteAudio(audio: AudioFileWithInfo) {
        viewModelScope.launch {
            runCatching {
                repository.deleteAudioFile(
                    AudioFileEntity(
                        id = audio.id,
                        lectureId = audio.lectureId,
                        filePath = audio.filePath,
                        format = audio.format,
                        sizeBytes = audio.sizeBytes,
                        retained = audio.retained
                    )
                )
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { StorageViewModel(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]!!) }
        }
    }
}

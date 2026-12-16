package com.notewave.app.ui.player

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.notewave.app.NoteWaveApplication
import com.notewave.app.data.entity.AudioFileEntity
import com.notewave.app.data.model.LectureWithCourse
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlayerUiState(
    val lectureWithCourse: LectureWithCourse? = null,
    val audioFiles: List<AudioFileEntity> = emptyList(),
    val loaded: Boolean = false
)

data class PlaybackState(
    val prepared: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val error: String? = null,
    val currentPath: String? = null
)

/**
 * 阶段 8：播放器 ViewModel 改用 Android Media3（ExoPlayer）。
 * 支持播放/暂停、快进/快退（±15 秒）、拖动进度、倍速、从文字稿/重点时间戳定位并播放。
 */
class PlayerViewModel(
    application: Application,
    lectureId: String,
    startMs: Long = 0L
) : AndroidViewModel(application) {

    private val repository = (application as NoteWaveApplication).repository
    private var pendingSeekMs: Long = startMs.coerceAtLeast(0L)
    private var pendingAutoPlay: Boolean = startMs > 0L

    val uiState: StateFlow<PlayerUiState> = combine(
        repository.observeLectureWithCourse(lectureId),
        repository.observeAudioFiles(lectureId)
    ) { lecture, audioFiles ->
        PlayerUiState(lectureWithCourse = lecture, audioFiles = audioFiles, loaded = true)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PlayerUiState()
    )

    private val _playback = MutableStateFlow(PlaybackState())
    val playback: StateFlow<PlaybackState> = _playback.asStateFlow()

    private var player: ExoPlayer? = null
    private var preparedPath: String? = null
    private var tickerJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeAudioFiles(lectureId).collect { files ->
                prepareAudio(files.firstOrNull()?.filePath)
            }
        }
    }

    private fun prepareAudio(path: String?) {
        if (path == preparedPath) return
        releasePlayer()
        preparedPath = path
        if (path.isNullOrBlank()) {
            _playback.value = PlaybackState()
            return
        }
        val file = File(path)
        if (!file.exists() || !file.isFile) {
            _playback.value = PlaybackState(error = "音频文件不存在（可能已被删除）", currentPath = path)
            return
        }
        try {
            val exo = ExoPlayer.Builder(getApplication()).build()
            exo.setAudioAttributes(AudioAttributes.DEFAULT, true)
            exo.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (player !== exo) return
                    when (playbackState) {
                        Player.STATE_READY -> {
                            val duration = exo.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                            val desiredSeek = pendingSeekMs
                            val autoPlay = pendingAutoPlay
                            val target = desiredSeek.coerceIn(0L, duration)
                            if (desiredSeek > 0L) {
                                exo.seekTo(target)
                                Log.i("NoteWavePlayer", "media3 seekTo startMs=$desiredSeek applied=$target duration=$duration")
                            }
                            pendingSeekMs = 0L
                            pendingAutoPlay = false
                            if (autoPlay) {
                                exo.playWhenReady = true
                            }
                            _playback.update {
                                it.copy(
                                    prepared = true,
                                    isPlaying = exo.playWhenReady && exo.isPlaying,
                                    durationMs = duration,
                                    positionMs = target,
                                    error = null,
                                    currentPath = path
                                )
                            }
                            startTicker()
                        }

                        Player.STATE_ENDED -> {
                            stopTicker()
                            _playback.update {
                                it.copy(isPlaying = false, positionMs = it.durationMs)
                            }
                        }

                        Player.STATE_IDLE, Player.STATE_BUFFERING -> Unit
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (player !== exo) return
                    _playback.update { it.copy(isPlaying = isPlaying) }
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (player !== exo) return
                    stopTicker()
                    Log.w("NoteWavePlayer", "media3 error code=${error.errorCodeName} message=${error.message}")
                    _playback.update {
                        it.copy(
                            isPlaying = false,
                            error = "播放失败：${error.message ?: error.errorCodeName}"
                        )
                    }
                }
            })
            player = exo
            _playback.value = PlaybackState(prepared = false, currentPath = path)
            exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            exo.prepare()
        } catch (t: Throwable) {
            runCatching { player?.release() }
            player = null
            _playback.value = PlaybackState(
                error = "无法播放该音频：${t.message ?: t.javaClass.simpleName}",
                currentPath = path
            )
        }
    }

    fun togglePlay() {
        val exo = player ?: return
        val current = _playback.value
        if (!current.prepared) return
        try {
            if (exo.isPlaying || exo.playWhenReady) {
                exo.pause()
                _playback.update {
                    it.copy(isPlaying = false, positionMs = exo.currentPosition.coerceAtLeast(0L))
                }
            } else {
                if (current.positionMs >= current.durationMs - 100L && current.durationMs > 0L) {
                    exo.seekTo(0L)
                    _playback.update { it.copy(positionMs = 0L) }
                }
                exo.play()
                _playback.update { it.copy(isPlaying = true, error = null) }
            }
        } catch (t: Throwable) {
            _playback.update {
                it.copy(isPlaying = false, error = "播放失败：${t.message ?: t.javaClass.simpleName}")
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val exo = player ?: return
        val current = _playback.value
        if (!current.prepared) return
        val clamped = positionMs.coerceIn(0L, current.durationMs.coerceAtLeast(0L))
        try {
            exo.seekTo(clamped)
            _playback.update { it.copy(positionMs = clamped) }
        } catch (t: Throwable) {
            _playback.update { it.copy(error = "跳转失败：${t.message ?: t.javaClass.simpleName}") }
        }
    }

    /** 快进/快退指定毫秒数（负数表示快退） */
    fun seekBy(deltaMs: Long) {
        val exo = player ?: return
        val current = _playback.value
        if (!current.prepared) return
        val base = exo.currentPosition.coerceAtLeast(0L).let { if (it == 0L && current.positionMs > 0L) current.positionMs else it }
        seekTo((base + deltaMs).coerceAtLeast(0L))
    }

    fun setSpeed(speed: Float) {
        val exo = player ?: return
        val current = _playback.value
        if (!current.prepared) return
        try {
            exo.setPlaybackSpeed(speed)
            _playback.update { it.copy(speed = speed, error = null) }
        } catch (t: Throwable) {
            _playback.update { it.copy(error = "该音频不支持倍速播放") }
        }
    }

    private fun startTicker() {
        stopTicker()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                delay(200L)
                val exo = player ?: break
                val position = runCatching { exo.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
                _playback.update { state ->
                    if (state.prepared) state.copy(positionMs = position) else state
                }
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun releasePlayer() {
        stopTicker()
        runCatching { player?.release() }
        player = null
        preparedPath = null
    }

    override fun onCleared() {
        releasePlayer()
        super.onCleared()
    }

    companion object {
        fun factory(
            application: Application,
            lectureId: String,
            startMs: Long = 0L
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { PlayerViewModel(application, lectureId, startMs) }
            }
    }
}

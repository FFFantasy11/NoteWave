package com.notewave.app.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 阶段 8 音频保存设置（SharedPreferences 持久化）。
 * 默认保留原始录音和文字稿；「转写完成后自动删除原始录音」默认关闭，
 * 只有用户主动开启后才会在转写成功后删除音频（文字稿/重点/笔记始终保留）。
 */
object AudioSettings {
    private const val PREFS_NAME = "notewave_settings"
    private const val KEY_AUTO_DELETE_AUDIO = "auto_delete_audio_after_transcription"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _autoDeleteAfterTranscription = MutableStateFlow(false)
    val autoDeleteAfterTranscription: StateFlow<Boolean> = _autoDeleteAfterTranscription.asStateFlow()

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        _autoDeleteAfterTranscription.value = p.getBoolean(KEY_AUTO_DELETE_AUDIO, false)
    }

    fun setAutoDeleteAfterTranscription(enabled: Boolean) {
        _autoDeleteAfterTranscription.value = enabled
        prefs?.edit()?.putBoolean(KEY_AUTO_DELETE_AUDIO, enabled)?.apply()
    }
}

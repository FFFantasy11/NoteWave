package com.notewave.app

import android.app.Application
import com.notewave.app.data.NoteWaveDatabase
import com.notewave.app.data.NoteWaveRepository
import com.notewave.app.settings.AudioSettings
import com.notewave.app.transcription.ModelManager
import com.notewave.app.transcription.TranscriptionManager

/**
 * 应用入口：持有全局唯一的数据库与仓库实例，并初始化本地模型与转写任务管理器。
 */
class NoteWaveApplication : Application() {

    val database: NoteWaveDatabase by lazy { NoteWaveDatabase.getInstance(this) }

    val repository: NoteWaveRepository by lazy { NoteWaveRepository(database) }

    override fun onCreate() {
        super.onCreate()
        AudioSettings.init(this)
        ModelManager.init(this)
        TranscriptionManager.init(this)
    }
}

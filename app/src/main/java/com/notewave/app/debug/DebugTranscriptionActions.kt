package com.notewave.app.debug

import android.util.Log
import com.notewave.app.data.NoteWaveRepository
import com.notewave.app.transcription.ModelManager
import com.notewave.app.transcription.TranscriptionManager

private const val TAG = "NoteWaveTranscribeTest"

/**
 * 仅 Debug 构建可用的转写/模型验收指令。
 */
suspend fun runDebugTranscribeAction(
    repository: NoteWaveRepository,
    action: String,
    lectureId: String?,
    title: String?,
    modelId: String?
) {
    try {
        val lecture = when {
            !lectureId.isNullOrBlank() -> repository.findLectureById(lectureId)
            !title.isNullOrBlank() -> repository.findLectureByTitle(title)
            else -> null
        }
        val model = modelId?.takeIf { it.isNotBlank() } ?: "base"
        when (action) {
            "start" -> {
                if (lecture == null) {
                    Log.w(TAG, "start fail | lecture not found id=$lectureId title=$title")
                    return
                }
                TranscriptionManager.startNewTask(lecture.id, model)
                Log.i(TAG, "start requested | lectureId=${lecture.id} | title=${lecture.title} | model=$model")
            }
            "retry" -> {
                if (lecture == null) {
                    Log.w(TAG, "retry fail | lecture not found")
                    return
                }
                TranscriptionManager.retryTask(lecture.id)
                Log.i(TAG, "retry requested | lectureId=${lecture.id} | title=${lecture.title}")
            }
            "cancel" -> {
                if (lecture == null) {
                    Log.w(TAG, "cancel fail | lecture not found")
                    return
                }
                TranscriptionManager.cancelTask(lecture.id)
                Log.i(TAG, "cancel requested | lectureId=${lecture.id} | title=${lecture.title}")
            }
            "status" -> {
                val task = lecture?.let { repository.getTranscriptionTask(it.id) }
                Log.i(TAG, "status | lectureId=${lecture?.id} | title=${lecture?.title} | task=$task")
            }
            "model_download" -> {
                ModelManager.download(model)
                Log.i(TAG, "model download requested | model=$model")
            }
            "model_cancel" -> {
                ModelManager.cancelDownload(model)
                Log.i(TAG, "model cancel requested | model=$model")
            }
            "model_delete" -> {
                ModelManager.delete(model)
                Log.i(TAG, "model delete requested | model=$model")
            }
            else -> Log.w(TAG, "unknown action | $action")
        }
    } catch (t: Throwable) {
        Log.e(TAG, "action=$action failed | ${t.message}", t)
    }
}

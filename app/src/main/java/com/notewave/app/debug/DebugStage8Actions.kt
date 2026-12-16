package com.notewave.app.debug

import android.content.Context
import android.util.Log
import com.notewave.app.data.NoteWaveRepository
import java.io.File

private const val TAG = "NoteWaveStage8Test"

/**
 * 仅 Debug 构建可用的阶段 8 验收指令（真实数据操作）。
 */
suspend fun runDebugStage8Action(
    context: Context,
    repository: NoteWaveRepository,
    action: String,
    lectureId: String?,
    arg: String?,
    arg2: String?
) {
    try {
        when (action) {
            "add_note" -> {
                if (lectureId.isNullOrBlank()) return
                val id = repository.addPersonalNote(lectureId, arg ?: "测试个人笔记")
                Log.i(TAG, "add_note ok | lecture=$lectureId | id=$id")
            }
            "update_note" -> {
                val id = arg?.toLongOrNull() ?: return
                repository.updatePersonalNote(id, arg2 ?: "")
                Log.i(TAG, "update_note ok | id=$id")
            }
            "delete_note" -> {
                val id = arg?.toLongOrNull() ?: return
                repository.deletePersonalNote(id)
                Log.i(TAG, "delete_note ok | id=$id")
            }
            "edit_transcript" -> {
                val id = arg?.toLongOrNull() ?: return
                repository.updateTranscriptSegmentText(id, arg2 ?: "")
                Log.i(TAG, "edit_transcript ok | segmentId=$id")
            }
            "delete_audio" -> {
                if (lectureId.isNullOrBlank()) return
                val removed = repository.deleteAudioFilesForLecture(lectureId)
                Log.i(TAG, "delete_audio ok | lecture=$lectureId | removedRecords=$removed")
            }
            "search" -> {
                val query = arg ?: ""
                val r = repository.searchAll(query)
                Log.i(
                    TAG,
                    "search ok | q=$query | courses=${r.courses.size} lectures=${r.lectures.size} " +
                        "transcripts=${r.transcriptHits.size} keyPoints=${r.keyPointHits.size} notes=${r.noteHits.size}"
                )
                r.transcriptHits.take(2).forEach { Log.i(TAG, "hit transcript | ${it.lectureTitle} | ${it.startMs} | ${it.text.take(40)}") }
                r.keyPointHits.take(2).forEach { Log.i(TAG, "hit keypoint | ${it.lectureTitle} | ${it.type} | ${it.content.take(40)}") }
                r.noteHits.take(2).forEach { Log.i(TAG, "hit note | ${it.lectureTitle} | ${it.content.take(40)}") }
            }
            "export" -> {
                if (lectureId.isNullOrBlank()) return
                val text = repository.buildLectureExportText(lectureId)
                val dir = context.getExternalFilesDir(null) ?: context.filesDir
                val file = File(dir, "export_check.txt")
                file.writeText(text, Charsets.UTF_8)
                Log.i(TAG, "export ok | lecture=$lectureId | length=${text.length} | file=${file.absolutePath}")
            }
            "status" -> {
                if (lectureId.isNullOrBlank()) return
                val notes = repository.getPersonalNotes(lectureId)
                val segments = repository.observeAllAudioWithInfo()
                Log.i(TAG, "status | lecture=$lectureId | notes=${notes.size} | audioTotal=${segments}")
            }
            else -> Log.w(TAG, "unknown action | $action")
        }
    } catch (t: Throwable) {
        Log.e(TAG, "action=$action failed | ${t.message}", t)
    }
}

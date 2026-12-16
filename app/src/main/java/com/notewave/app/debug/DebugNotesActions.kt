package com.notewave.app.debug

import android.util.Log
import com.notewave.app.data.NoteWaveRepository
import com.notewave.app.data.entity.KeyPointTypes

private const val TAG = "NoteWaveNotesTest"

/**
 * 仅 Debug 构建可用的重点/个人笔记验收指令。
 */
suspend fun runDebugNotesAction(
    repository: NoteWaveRepository,
    action: String,
    lectureId: String?,
    pointId: Long?,
    content: String?,
    type: String?
) {
    try {
        if (lectureId.isNullOrBlank()) {
            Log.w(TAG, "action=$action fail | missing lectureId")
            return
        }
        when (action) {
            "edit_point" -> {
                if (pointId == null) {
                    Log.w(TAG, "edit_point fail | missing pointId")
                    return
                }
                val point = repository.findKeyPointById(lectureId, pointId)
                if (point == null) {
                    Log.w(TAG, "edit_point fail | point not found id=$pointId")
                    return
                }
                repository.updateKeyPoint(point.id, content ?: point.content, type ?: point.type)
                Log.i(TAG, "edit_point ok | lecture=$lectureId | point=${point.id} | type=${type ?: point.type}")
            }
            "add_point" -> {
                val id = repository.addUserKeyPoint(
                    lectureId = lectureId,
                    content = content ?: "手动新增重点",
                    type = type ?: KeyPointTypes.KEY_POINT
                )
                Log.i(TAG, "add_point ok | lecture=$lectureId | point=$id | type=${type ?: KeyPointTypes.KEY_POINT}")
            }
            "delete_point" -> {
                if (pointId == null) {
                    Log.w(TAG, "delete_point fail | missing pointId")
                    return
                }
                val point = repository.findKeyPointById(lectureId, pointId)
                if (point == null) {
                    Log.w(TAG, "delete_point fail | point not found id=$pointId")
                    return
                }
                repository.deleteKeyPoint(point)
                Log.i(TAG, "delete_point ok | lecture=$lectureId | point=${point.id} | origin=${point.origin}")
            }
            "save_notes" -> {
                repository.updateLectureNotes(lectureId, content ?: "")
                Log.i(TAG, "save_notes ok | lecture=$lectureId")
            }
            "extract_more" -> {
                val added = repository.extractKeyPoints(lectureId, force = true)
                Log.i(TAG, "extract_more ok | lecture=$lectureId | added=$added")
            }
            "status" -> {
                val active = repository.getActiveKeyPoints(lectureId)
                val lecture = repository.findLectureById(lectureId)
                Log.i(TAG, "status | lecture=$lectureId | extracted=${lecture?.keyPointsExtracted} | notesLen=${lecture?.notes?.length} | activePoints=${active.size}")
                active.forEach { p ->
                    Log.i(TAG, "point | id=${p.id} | type=${p.type} | origin=${p.origin} | edited=${p.userEdited} | start=${p.sourceStartMs} | ${p.content}")
                }
            }
            else -> Log.w(TAG, "unknown action | $action")
        }
    } catch (t: Throwable) {
        Log.e(TAG, "action=$action failed | ${t.message}", t)
    }
}

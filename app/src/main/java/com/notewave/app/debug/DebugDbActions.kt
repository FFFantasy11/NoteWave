package com.notewave.app.debug

import android.util.Log
import com.notewave.app.data.NoteWaveRepository
import com.notewave.app.data.entity.LectureStatus
import com.notewave.app.data.model.KeyPointDraft
import com.notewave.app.data.model.TranscriptDraft

private const val TAG = "NoteWaveDBTest"

/**
 * 仅 Debug 构建可用的数据库验收指令：通过 adb 额外参数触发真实的仓库读写，
 * 用于在无法自动点击屏幕的真机上验证创建 / 编辑 / 删除 / 保存等接口。
 * 正常启动 App 时不会执行这里的任何代码。
 */
suspend fun runDebugDbAction(
    repository: NoteWaveRepository,
    action: String,
    arg: String?,
    arg2: String?
) {
    try {
        when (action) {
            "create_course" -> {
                val name = arg ?: "软件工程"
                val description = arg2 ?: "软件工程课程（本地数据库验收）"
                val id = repository.createCourse(name, description, 0xFF2563EB.toInt())
                Log.i(TAG, "create_course ok | id=$id | name=$name")
            }

            "edit_course" -> {
                val course = if (arg == null) repository.getFirstCourse() else repository.findCourseByName(arg)
                val oldName = course?.name
                val newName = arg2 ?: "${oldName}（已编辑）"
                if (course == null) {
                    Log.w(TAG, "edit_course fail | not_found=${arg ?: "first course"}")
                } else {
                    repository.updateCourse(course.id, newName, course.description, course.color)
                    Log.i(TAG, "edit_course ok | id=${course.id} | $oldName -> $newName")
                }
            }

            "delete_course" -> {
                val course = if (arg == null) repository.getFirstCourse() else repository.findCourseByName(arg)
                if (course == null) {
                    Log.w(TAG, "delete_course fail | not_found=${arg ?: "first course"}")
                } else {
                    val deleteAudioFiles = arg2 == "true"
                    val summary = repository.deleteCourse(course.id, deleteAudioFiles = deleteAudioFiles)
                    Log.i(
                        TAG,
                        "delete_course ok | course=${summary.courseName} | lectures=${summary.lectureCount}" +
                            " | segments=${summary.transcriptSegmentCount} | keyPoints=${summary.keyPointCount}" +
                            " | audioRecords=${summary.audioRecordCount} | physicalFilesDeleted=${summary.physicalFilesDeleted}" +
                            " | deletedAudioFiles=${summary.deletedAudioFileCount}" +
                            " | audioPaths=${summary.audioFilePaths}"
                    )
                }
            }

            "save_lecture" -> {
                val title = arg2 ?: "第 1 讲 · 数据库验收"
                val course = if (arg == null) repository.getFirstCourse() else repository.findCourseByName(arg)
                if (course == null) {
                    Log.w(TAG, "save_lecture fail | course_not_found=${arg ?: "first course"}")
                } else {
                    val id = repository.saveLecture(
                        courseId = course.id,
                        title = title,
                        startTime = System.currentTimeMillis(),
                        duration = 9 * 60 * 1000L,
                        status = LectureStatus.PENDING,
                        notes = "本地数据库验收课堂记录"
                    )
                    Log.i(TAG, "save_lecture ok | id=$id | courseId=${course.id} | title=$title")
                }
            }

            "save_content" -> {
                val title = arg ?: "第 1 讲 · 数据库验收"
                val audioPath = arg2 ?: "/sdcard/Download/notewave_audio_keep_test.m4a"
                val lecture = repository.findLectureByTitle(title)
                if (lecture == null) {
                    Log.w(TAG, "save_content fail | lecture_not_found=$title")
                } else {
                    val segments = repository.saveTranscript(
                        lecture.id,
                        listOf(
                            TranscriptDraft(0, 3200, "同学们好，今天我们学习卷积积分的计算方法。"),
                            TranscriptDraft(3200, 7600, "线性时不变系统的输出，等于输入信号与单位冲激响应的卷积。"),
                            TranscriptDraft(7600, 12000, "计算时先写出积分表达式，再结合图形判断积分上下限。")
                        )
                    )
                    val keyPoints = repository.saveKeyPoints(
                        lecture.id,
                        listOf(
                            KeyPointDraft(
                                content = "卷积积分三步法：写表达式、定积分限、分段积分并画波形。",
                                sourceStartMs = 0,
                                sourceEndMs = 7600,
                                type = "key_point"
                            ),
                            KeyPointDraft(
                                content = "易错点：积分上下限由阶跃信号决定，必须结合图形判断。",
                                sourceStartMs = 7600,
                                sourceEndMs = 12000,
                                type = "key_point"
                            )
                        )
                    )
                    val audioId = repository.addAudioFile(
                        lectureId = lecture.id,
                        filePath = audioPath,
                        format = "m4a",
                        sizeBytes = 4096L,
                        retained = true
                    )
                    Log.i(
                        TAG,
                        "save_content ok | lectureId=${lecture.id} | segments=$segments | keyPoints=$keyPoints" +
                            " | audioId=$audioId | audioPath=$audioPath"
                    )
                }
            }

            "delete_lecture" -> {
                val title = arg ?: "第 1 讲 · 数据库验收"
                val lecture = repository.findLectureByTitle(title)
                if (lecture == null) {
                    Log.w(TAG, "delete_lecture fail | lecture_not_found=$title")
                } else {
                    val deleteAudioFiles = arg2 == "true"
                    val summary = repository.deleteLecture(lecture.id, deleteAudioFiles = deleteAudioFiles)
                    Log.i(
                        TAG,
                        "delete_lecture ok | lecture=${summary.lectureTitle} | segments=${summary.transcriptSegmentCount}" +
                            " | keyPoints=${summary.keyPointCount} | audioRecords=${summary.audioRecordCount}" +
                            " | physicalFilesDeleted=${summary.physicalFilesDeleted}" +
                            " | deletedAudioFiles=${summary.deletedAudioFileCount}" +
                            " | audioPaths=${summary.audioFilePaths}"
                    )
                }
            }

            else -> Log.w(TAG, "unknown action | $action")
        }
    } catch (t: Throwable) {
        Log.e(TAG, "action=$action failed | ${t.message}", t)
    }
}

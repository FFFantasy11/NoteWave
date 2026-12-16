package com.notewave.app.debug

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.util.Log
import androidx.core.content.ContextCompat
import com.notewave.app.audio.RecordingService
import com.notewave.app.audio.RecordingSession
import com.notewave.app.data.NoteWaveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val TAG = "NoteWaveRecTest"

/**
 * 仅 Debug 构建可用的录音验收指令：通过 adb 额外参数驱动真实的前台录音服务，
 * 用于在无法自动点击屏幕的真机上验证开始 / 暂停 / 继续 / 标记 / 停止 / 播放。
 * 正常启动 App 时不会执行这里的任何代码。
 */
suspend fun runDebugRecordAction(
    context: Context,
    action: String,
    courseName: String?,
    title: String?,
    repository: NoteWaveRepository
) {
    try {
        when (action) {
            "start" -> {
                val course = if (courseName.isNullOrBlank()) {
                    repository.getFirstCourse()
                } else {
                    repository.findCourseByName(courseName)
                }
                if (course == null) {
                    Log.w(TAG, "start fail | course not found: $courseName")
                    return
                }
                val lectureTitle = title?.takeIf { it.isNotBlank() } ?: "阶段 5 录音验收"
                val intent = Intent(context, RecordingService::class.java).apply {
                    this.action = RecordingService.ACTION_START
                    putExtra(RecordingService.EXTRA_COURSE_ID, course.id)
                    putExtra(RecordingService.EXTRA_COURSE_NAME, course.name)
                    putExtra(RecordingService.EXTRA_TITLE, lectureTitle)
                }
                ContextCompat.startForegroundService(context, intent)
                Log.i(TAG, "start requested | course=${course.name} | courseId=${course.id} | title=$lectureTitle")
            }

            "pause", "resume", "mark", "stop" -> {
                val intent = Intent(RecordingService.DEBUG_BROADCAST_ACTION).apply {
                    setPackage(context.packageName)
                    putExtra(RecordingService.EXTRA_DEBUG_ACTION, action)
                }
                context.sendBroadcast(intent)
                Log.i(TAG, "$action requested (broadcast)")
            }

            "clear" -> {
                RecordingSession.clearIfIdle()
                Log.i(TAG, "state cleared")
            }

            "play_check" -> withContext(Dispatchers.Main) {
                val audio = repository.getLatestAudioFile()
                if (audio == null) {
                    Log.w(TAG, "play_check fail | no audio file record")
                    return@withContext
                }
                val player = MediaPlayer()
                try {
                    player.setDataSource(audio.filePath)
                    player.prepare()
                    val duration = player.duration
                    player.start()
                    delay(800L)
                    val position = player.currentPosition
                    Log.i(
                        TAG,
                        "play_check ok | path=${audio.filePath} | durationMs=$duration | positionMs=$position"
                    )
                } catch (t: Throwable) {
                    Log.e(TAG, "play_check fail | ${t.message}", t)
                } finally {
                    runCatching { player.release() }
                }
            }

            "play_file" -> withContext(Dispatchers.Main) {
                val path = title
                if (path.isNullOrBlank()) {
                    Log.w(TAG, "play_file fail | missing path")
                    return@withContext
                }
                val file = java.io.File(path)
                if (!file.exists()) {
                    Log.w(TAG, "play_file fail | file not found: $path")
                    return@withContext
                }
                val player = MediaPlayer()
                try {
                    player.setDataSource(path)
                    player.prepare()
                    val duration = player.duration
                    player.start()
                    delay(800L)
                    val position = player.currentPosition
                    Log.i(
                        TAG,
                        "play_file ok | path=$path | durationMs=$duration | positionMs=$position"
                    )
                } catch (t: Throwable) {
                    Log.e(TAG, "play_file fail | ${t.message}", t)
                } finally {
                    runCatching { player.release() }
                }
            }

            else -> Log.w(TAG, "unknown record action | $action")
        }
    } catch (t: Throwable) {
        Log.e(TAG, "record action=$action failed | ${t.message}", t)
    }
}

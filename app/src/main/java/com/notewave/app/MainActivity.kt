package com.notewave.app

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.notewave.app.debug.runDebugDbAction
import com.notewave.app.debug.runDebugNotesAction
import com.notewave.app.debug.runDebugRecordAction
import com.notewave.app.debug.runDebugStage8Action
import com.notewave.app.debug.runDebugTranscribeAction
import com.notewave.app.ui.NoteWaveApp
import com.notewave.app.ui.theme.NoteWaveTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingRecordAction: Triple<String, String?, String?>? = null
    private var debugRouteKeyState by mutableStateOf<String?>(null)
    private var debugRouteToken by mutableIntStateOf(0)

    /** 应用启动或复用已有实例时，统一处理路由参数（调试入口 / 通知栏点击回到录音页）。 */
    private fun applyRouteExtra(intent: Intent?) {
        val key = intent?.getStringExtra(EXTRA_DEBUG_ROUTE) ?: return
        debugRouteKeyState = key
        debugRouteToken += 1
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 调试入口 / 通知跳转：仅验收或录音通知点击时传入，正常启动为空。
        applyRouteExtra(intent)
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

        // 仅 Debug 构建可用的数据库验收指令（正常启动不触发）。
        val dbAction = intent?.getStringExtra(EXTRA_DEBUG_DB_ACTION)
        if (isDebuggable && dbAction != null) {
            val arg = intent.getStringExtra(EXTRA_DEBUG_DB_ARG)
            val arg2 = intent.getStringExtra(EXTRA_DEBUG_DB_ARG2)
            val application = application as NoteWaveApplication
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugDbAction(application.repository, dbAction, arg, arg2)
            }
        }

        // 仅 Debug 构建可用的真实录音验收指令，在界面可见后（onResume）再触发，
        // 以满足 Android 14+ 对麦克风前台服务启动时机的限制。
        val recordAction = intent?.getStringExtra(EXTRA_DEBUG_RECORD_ACTION)
        if (isDebuggable && recordAction != null) {
            pendingRecordAction = Triple(
                recordAction,
                intent.getStringExtra(EXTRA_DEBUG_RECORD_COURSE),
                intent.getStringExtra(EXTRA_DEBUG_RECORD_TITLE)
            )
        }

        // 仅 Debug 构建可用的转写/模型验收指令
        val transcribeAction = intent?.getStringExtra(EXTRA_DEBUG_TRANSCRIBE_ACTION)
        if (isDebuggable && transcribeAction != null) {
            val app = application as NoteWaveApplication
            val lectureId = intent.getStringExtra(EXTRA_DEBUG_TRANSCRIBE_LECTURE_ID)
            val title = intent.getStringExtra(EXTRA_DEBUG_TRANSCRIBE_TITLE)
            val model = intent.getStringExtra(EXTRA_DEBUG_TRANSCRIBE_MODEL)
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugTranscribeAction(app.repository, transcribeAction, lectureId, title, model)
            }
        }

        // 仅 Debug 构建可用的重点/个人笔记验收指令
        val notesAction = intent?.getStringExtra(EXTRA_DEBUG_NOTES_ACTION)
        if (isDebuggable && notesAction != null) {
            val app = application as NoteWaveApplication
            val lectureId = intent.getStringExtra(EXTRA_DEBUG_NOTES_LECTURE_ID)
            val pointId = intent.getStringExtra(EXTRA_DEBUG_NOTES_POINT_ID)?.toLongOrNull()
            val content = intent.getStringExtra(EXTRA_DEBUG_NOTES_CONTENT)
            val type = intent.getStringExtra(EXTRA_DEBUG_NOTES_TYPE)
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugNotesAction(app.repository, notesAction, lectureId, pointId, content, type)
            }
        }

        // 仅 Debug 构建可用的阶段 8 验收指令（个人笔记、文字稿编辑、搜索、导出、删除录音）
        val stage8Action = intent?.getStringExtra(EXTRA_DEBUG_STAGE8_ACTION)
        if (isDebuggable && stage8Action != null) {
            val app = application as NoteWaveApplication
            val lectureId = intent.getStringExtra(EXTRA_DEBUG_STAGE8_LECTURE_ID)
            val arg = intent.getStringExtra(EXTRA_DEBUG_STAGE8_ARG)
            val arg2 = intent.getStringExtra(EXTRA_DEBUG_STAGE8_ARG2)
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugStage8Action(applicationContext, app.repository, stage8Action, lectureId, arg, arg2)
            }
        }

        setContent {
            NoteWaveTheme {
                NoteWaveApp(debugRouteKey = debugRouteKeyState, debugRouteToken = debugRouteToken)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyRouteExtra(intent)
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) return
        val recordAction = intent.getStringExtra(EXTRA_DEBUG_RECORD_ACTION)
        if (recordAction != null) {
            val application = application as NoteWaveApplication
            val courseName = intent.getStringExtra(EXTRA_DEBUG_RECORD_COURSE)
            val title = intent.getStringExtra(EXTRA_DEBUG_RECORD_TITLE)
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugRecordAction(applicationContext, recordAction, courseName, title, application.repository)
            }
        }
        val dbAction = intent.getStringExtra(EXTRA_DEBUG_DB_ACTION)
        if (dbAction != null) {
            val application = application as NoteWaveApplication
            val arg = intent.getStringExtra(EXTRA_DEBUG_DB_ARG)
            val arg2 = intent.getStringExtra(EXTRA_DEBUG_DB_ARG2)
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugDbAction(application.repository, dbAction, arg, arg2)
            }
        }
        val transcribeAction = intent.getStringExtra(EXTRA_DEBUG_TRANSCRIBE_ACTION)
        if (transcribeAction != null) {
            val application = application as NoteWaveApplication
            val lectureId = intent.getStringExtra(EXTRA_DEBUG_TRANSCRIBE_LECTURE_ID)
            val title = intent.getStringExtra(EXTRA_DEBUG_TRANSCRIBE_TITLE)
            val model = intent.getStringExtra(EXTRA_DEBUG_TRANSCRIBE_MODEL)
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugTranscribeAction(application.repository, transcribeAction, lectureId, title, model)
            }
        }
        val notesAction = intent.getStringExtra(EXTRA_DEBUG_NOTES_ACTION)
        if (notesAction != null) {
            val application = application as NoteWaveApplication
            val lectureId = intent.getStringExtra(EXTRA_DEBUG_NOTES_LECTURE_ID)
            val pointId = intent.getStringExtra(EXTRA_DEBUG_NOTES_POINT_ID)?.toLongOrNull()
            val content = intent.getStringExtra(EXTRA_DEBUG_NOTES_CONTENT)
            val type = intent.getStringExtra(EXTRA_DEBUG_NOTES_TYPE)
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugNotesAction(application.repository, notesAction, lectureId, pointId, content, type)
            }
        }
        val stage8Action = intent.getStringExtra(EXTRA_DEBUG_STAGE8_ACTION)
        if (stage8Action != null) {
            val application = application as NoteWaveApplication
            val lectureId = intent.getStringExtra(EXTRA_DEBUG_STAGE8_LECTURE_ID)
            val arg = intent.getStringExtra(EXTRA_DEBUG_STAGE8_ARG)
            val arg2 = intent.getStringExtra(EXTRA_DEBUG_STAGE8_ARG2)
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugStage8Action(applicationContext, application.repository, stage8Action, lectureId, arg, arg2)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val action = pendingRecordAction
        if (action != null) {
            pendingRecordAction = null
            val application = application as NoteWaveApplication
            lifecycleScope.launch(Dispatchers.IO) {
                runDebugRecordAction(
                    context = applicationContext,
                    action = action.first,
                    courseName = action.second,
                    title = action.third,
                    repository = application.repository
                )
            }
        }
    }

    companion object {
        const val EXTRA_DEBUG_ROUTE = "nw_route"
        const val EXTRA_DEBUG_DB_ACTION = "nw_db_action"
        const val EXTRA_DEBUG_DB_ARG = "nw_db_arg"
        const val EXTRA_DEBUG_DB_ARG2 = "nw_db_arg2"
        const val EXTRA_DEBUG_RECORD_ACTION = "nw_record_action"
        const val EXTRA_DEBUG_RECORD_COURSE = "nw_record_course"
        const val EXTRA_DEBUG_RECORD_TITLE = "nw_record_title"
        const val EXTRA_DEBUG_TRANSCRIBE_ACTION = "nw_transcribe_action"
        const val EXTRA_DEBUG_TRANSCRIBE_LECTURE_ID = "nw_transcribe_lecture_id"
        const val EXTRA_DEBUG_TRANSCRIBE_TITLE = "nw_transcribe_title"
        const val EXTRA_DEBUG_TRANSCRIBE_MODEL = "nw_transcribe_model"
        const val EXTRA_DEBUG_NOTES_ACTION = "nw_notes_action"
        const val EXTRA_DEBUG_NOTES_LECTURE_ID = "nw_notes_lecture_id"
        const val EXTRA_DEBUG_NOTES_POINT_ID = "nw_notes_point_id"
        const val EXTRA_DEBUG_NOTES_CONTENT = "nw_notes_content"
        const val EXTRA_DEBUG_NOTES_TYPE = "nw_notes_type"
        const val EXTRA_DEBUG_STAGE8_ACTION = "nw_stage8_action"
        const val EXTRA_DEBUG_STAGE8_LECTURE_ID = "nw_stage8_lecture_id"
        const val EXTRA_DEBUG_STAGE8_ARG = "nw_stage8_arg"
        const val EXTRA_DEBUG_STAGE8_ARG2 = "nw_stage8_arg2"
    }
}

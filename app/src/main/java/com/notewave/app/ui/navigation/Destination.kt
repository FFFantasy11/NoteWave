package com.notewave.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.notewave.app.R

/**
 * 全部页面路由。课程与课堂的 id 均为数据库中的唯一 ID。
 */
object Routes {
    const val HOME = "home"
    const val COURSES = "courses"
    const val SETTINGS = "settings"
    const val MODELS = "models"
    const val SEARCH = "search?q={q}"
    fun search(query: String = ""): String = "search?q=${android.net.Uri.encode(query)}"
    const val STORAGE = "storage"

    const val COURSE_DETAIL = "course/{courseId}"
    fun courseDetail(courseId: String): String = "course/$courseId"

    const val RECORDING = "recording?courseId={courseId}"
    fun recording(courseId: String = "signals"): String = "recording?courseId=$courseId"

    const val SESSION_DETAIL = "session/{sessionId}?tab={tab}"
    fun sessionDetail(sessionId: String, tab: Int = 0): String = "session/$sessionId?tab=$tab"

    const val TRANSCRIPT = "transcript/{sessionId}"
    fun transcript(sessionId: String): String = "transcript/$sessionId"

    const val NOTES = "notes/{sessionId}"
    fun notes(sessionId: String): String = "notes/$sessionId"

    const val PLAYER = "player/{sessionId}?startMs={startMs}"
    fun player(sessionId: String, startMs: Long = 0L): String = "player/$sessionId?startMs=$startMs"

    /**
     * 调试入口：允许通过 `adb shell am start --es nw_route xxx` 直接打开指定页面。
     * 带数据库 ID 的页面使用 "页面:ID" 形式，例如 "session:<uuid>"。
     */
    fun debugTarget(key: String?): String? {
        if (key.isNullOrBlank()) return null
        if (key.startsWith("course:")) return courseDetail(key.removePrefix("course:"))
        if (key.startsWith("recording:")) return recording(key.removePrefix("recording:"))
        if (key.startsWith("session:")) {
            val rest = key.removePrefix("session:")
            val parts = rest.split("@", limit = 2)
            return if (parts.size == 2) {
                sessionDetail(parts[0], parts[1].toIntOrNull() ?: 0)
            } else {
                sessionDetail(rest)
            }
        }
        if (key.startsWith("transcript:")) return transcript(key.removePrefix("transcript:"))
        if (key.startsWith("notes:")) return notes(key.removePrefix("notes:"))
        if (key.startsWith("player:")) {
            val rest = key.removePrefix("player:")
            val parts = rest.split("@", limit = 2)
            return if (parts.size == 2) {
                player(parts[0], parts[1].toLongOrNull() ?: 0L)
            } else {
                player(rest)
            }
        }
        if (key == "search") return search()
        if (key.startsWith("search:")) return search(key.removePrefix("search:"))
        return when (key) {
            "home" -> HOME
            "courses" -> COURSES
            "settings" -> SETTINGS
            "models" -> MODELS
            "storage" -> STORAGE
            else -> null
        }
    }
}

/**
 * 底部导航的三个一级页面。
 */
sealed class BottomDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector
) {
    data object Home : BottomDestination(Routes.HOME, R.string.nav_home, Icons.Rounded.Home)
    data object Courses : BottomDestination(Routes.COURSES, R.string.nav_courses, Icons.AutoMirrored.Rounded.MenuBook)
    data object Settings : BottomDestination(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings)

    companion object {
        val items: List<BottomDestination> = listOf(Home, Courses, Settings)
    }
}

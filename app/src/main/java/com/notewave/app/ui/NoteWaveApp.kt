package com.notewave.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.notewave.app.R
import com.notewave.app.audio.RecordingSession
import com.notewave.app.audio.RecordingState
import com.notewave.app.ui.components.ActiveRecordingBanner
import com.notewave.app.ui.components.BrandMark
import com.notewave.app.ui.components.HairlineDivider
import com.notewave.app.ui.courses.CourseDetailScreen
import com.notewave.app.ui.courses.CourseListScreen
import com.notewave.app.ui.home.HomeScreen
import com.notewave.app.ui.models.ModelsScreen
import com.notewave.app.ui.navigation.BottomDestination
import com.notewave.app.ui.navigation.Routes
import com.notewave.app.ui.notes.NotesScreen
import com.notewave.app.ui.player.PlayerScreen
import com.notewave.app.ui.recording.RecordingScreen
import com.notewave.app.ui.search.SearchScreen
import com.notewave.app.ui.session.SessionDetailScreen
import com.notewave.app.ui.settings.SettingsScreen
import com.notewave.app.ui.storage.StorageScreen
import com.notewave.app.ui.transcript.TranscriptScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteWaveApp(debugRouteKey: String? = null, debugRouteToken: Int = 0) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val recordingState by RecordingSession.state.collectAsStateWithLifecycle()
    val activeRecording = recordingState as? RecordingState.Recording

    val topLevelRoutes = setOf(Routes.HOME, Routes.COURSES, Routes.SETTINGS)
    val isTopLevel = currentRoute in topLevelRoutes
    val isHome = currentRoute == Routes.HOME

    val pageTitle = when (currentRoute) {
        Routes.COURSES -> "课程"
        Routes.SETTINGS -> "设置"
        Routes.MODELS -> "模型管理"
        Routes.SEARCH -> "搜索"
        Routes.STORAGE -> "存储空间管理"
        Routes.COURSE_DETAIL -> "课程详情"
        Routes.RECORDING -> "录音"
        Routes.SESSION_DETAIL -> "课堂详情"
        Routes.TRANSCRIPT -> "完整文字稿"
        Routes.NOTES -> "重点笔记"
        Routes.PLAYER -> "音频播放器"
        else -> ""
    }

    // 路由入口：通过 adb 传入页面标识，或点击录音通知时传入 recording:<courseId>
    LaunchedEffect(debugRouteKey, debugRouteToken) {
        val target = Routes.debugTarget(debugRouteKey)
        if (target != null) {
            navController.navigate(target) {
                popUpTo(Routes.HOME) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (isHome) {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                        ) {
                            BrandMark(size = 26.dp)
                            Text(
                                text = "NoteWave",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "声记",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        if (isTopLevel) {
                            IconButton(onClick = { navController.navigate(Routes.search()) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "搜索"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            text = pageTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    navigationIcon = {
                        if (!isTopLevel) {
                            IconButton(onClick = { navController.popBackStack() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "返回"
                                )
                            }
                        }
                    },
                    actions = {
                        if (isTopLevel) {
                            IconButton(onClick = { navController.navigate(Routes.search()) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "搜索"
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        },
        bottomBar = {
            if (isTopLevel) {
                NoteWaveBottomBar(navController = navController, currentRoute = currentRoute)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (activeRecording != null && currentRoute != Routes.RECORDING) {
                ActiveRecordingBanner(
                    state = activeRecording,
                    onOpen = {
                        navController.navigate(Routes.recording(activeRecording.courseId)) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            // 缩短页面切换过渡，默认约 700ms 的淡入淡出会显得拖沓
            enterTransition = {
                fadeIn(animationSpec = tween(160)) +
                    slideInHorizontally(animationSpec = tween(200)) { it / 12 }
            },
            exitTransition = {
                fadeOut(animationSpec = tween(110))
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(160)) +
                    slideInHorizontally(animationSpec = tween(200)) { -it / 12 }
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(110)) +
                    slideOutHorizontally(animationSpec = tween(200)) { it / 12 }
            }
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onStartRecording = { courseId ->
                        navController.navigate(Routes.recording(courseId))
                    },
                    onOpenCourse = { courseId ->
                        navController.navigate(Routes.courseDetail(courseId))
                    },
                    onOpenSession = { lectureId ->
                        navController.navigate(Routes.sessionDetail(lectureId))
                    },
                    onOpenCourses = { navController.navigate(Routes.COURSES) }
                )
            }
            composable(Routes.COURSES) {
                CourseListScreen(
                    onOpenCourse = { courseId ->
                        navController.navigate(Routes.courseDetail(courseId))
                    }
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onOpenModels = { navController.navigate(Routes.MODELS) },
                    onOpenStorage = { navController.navigate(Routes.STORAGE) }
                )
            }
            composable(Routes.MODELS) {
                ModelsScreen()
            }
            composable(
                route = Routes.SEARCH,
                arguments = listOf(
                    navArgument("q") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val initialQuery = entry.arguments?.getString("q") ?: ""
                SearchScreen(
                    onOpenCourse = { id -> navController.navigate(Routes.courseDetail(id)) },
                    onOpenSession = { id -> navController.navigate(Routes.sessionDetail(id)) },
                    onOpenSessionNotes = { id -> navController.navigate(Routes.sessionDetail(id, 1)) },
                    onOpenPlayer = { id, startMs -> navController.navigate(Routes.player(id, startMs)) },
                    initialQuery = initialQuery
                )
            }
            composable(Routes.STORAGE) {
                StorageScreen(
                    onOpenModels = { navController.navigate(Routes.MODELS) }
                )
            }
            composable(
                route = Routes.COURSE_DETAIL,
                arguments = listOf(navArgument("courseId") { type = NavType.StringType })
            ) { entry ->
                val courseId = entry.arguments?.getString("courseId") ?: ""
                CourseDetailScreen(
                    courseId = courseId,
                    onStartRecording = { id -> navController.navigate(Routes.recording(id)) },
                    onOpenSession = { lectureId -> navController.navigate(Routes.sessionDetail(lectureId)) },
                    onDeleted = { navController.popBackStack() }
                )
            }
            composable(
                route = Routes.RECORDING,
                arguments = listOf(
                    navArgument("courseId") {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entry ->
                val courseId = entry.arguments?.getString("courseId") ?: ""
                RecordingScreen(
                    courseId = courseId,
                    onFinished = { lectureId ->
                        navController.popBackStack()
                        navController.navigate(Routes.sessionDetail(lectureId))
                    }
                )
            }
            composable(
                route = Routes.SESSION_DETAIL,
                arguments = listOf(
                    navArgument("sessionId") { type = NavType.StringType },
                    navArgument("tab") {
                        type = NavType.IntType
                        defaultValue = 0
                    }
                )
            ) { entry ->
                val lectureId = entry.arguments?.getString("sessionId") ?: ""
                val initialTab = entry.arguments?.getInt("tab") ?: 0
                SessionDetailScreen(
                    sessionId = lectureId,
                    initialTab = initialTab,
                    onOpenPlayer = { id, startMs -> navController.navigate(Routes.player(id, startMs)) },
                    onOpenTranscript = { id -> navController.navigate(Routes.transcript(id)) },
                    onDeleted = { navController.popBackStack() }
                )
            }
            composable(
                route = Routes.TRANSCRIPT,
                arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
            ) { entry ->
                TranscriptScreen(
                    sessionId = entry.arguments?.getString("sessionId") ?: "",
                    onOpenModels = { navController.navigate(Routes.MODELS) },
                    onOpenPlayer = { id, startMs -> navController.navigate(Routes.player(id, startMs)) }
                )
            }
            composable(
                route = Routes.NOTES,
                arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
            ) { entry ->
                NotesScreen(
                    sessionId = entry.arguments?.getString("sessionId") ?: "",
                    onOpenPlayer = { id, startMs -> navController.navigate(Routes.player(id, startMs)) }
                )
            }
            composable(
                route = Routes.PLAYER,
                arguments = listOf(
                    navArgument("sessionId") { type = NavType.StringType },
                    navArgument("startMs") {
                        type = NavType.LongType
                        defaultValue = 0L
                    }
                )
            ) { entry ->
                val lectureId = entry.arguments?.getString("sessionId") ?: ""
                val startMs = entry.arguments?.getLong("startMs") ?: 0L
                PlayerScreen(
                    sessionId = lectureId,
                    startMs = startMs,
                    onOpenTranscript = { id -> navController.navigate(Routes.transcript(id)) },
                    onOpenNotes = { id -> navController.navigate(Routes.notes(id)) }
                )
            }
        }
        }
    }
}

@Composable
private fun NoteWaveBottomBar(
    navController: NavHostController,
    currentRoute: String?
) {
    Column {
        HairlineDivider()
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            BottomDestination.items.forEach { destination ->
                val label = stringResource(destination.labelRes)
                NavigationBarItem(
                    selected = currentRoute == destination.route,
                    onClick = {
                        // 统一回到根页面再进入目标一级页：不恢复历史栈，避免状态恢复导致点击无响应
                        navController.navigate(destination.route) {
                            popUpTo(Routes.HOME) {
                                inclusive = destination.route == Routes.HOME
                            }
                            launchSingleTop = true
                        }
                    },
                    icon = { Icon(imageVector = destination.icon, contentDescription = label) },
                    label = { Text(text = label) }
                )
            }
        }
    }
}

package com.notewave.app.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.notewave.app.MainActivity
import com.notewave.app.R
import com.notewave.app.core.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 麦克风类型前台服务：
 * - 负责在前台运行并显示常驻通知（状态 / 暂停 / 继续 / 停止）；
 * - 持有 Partial WakeLock，保证锁屏后 AudioRecord 继续采集；
 * - 真正的录音逻辑在 [RecordingSession] 中，本服务只负责前台生命周期、通知与唤醒锁。
 */
class RecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notificationJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var debugReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerDebugReceiverIfNeeded()
    }

    /**
     * 仅 Debug 构建注册：允许通过 adb 广播在后台/锁屏状态下驱动暂停、继续、标记、停止，
     * 用于真机验收（Release 构建不会注册该接收器）。
     */
    private fun registerDebugReceiverIfNeeded() {
        val debuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!debuggable) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val action = intent.getStringExtra(EXTRA_DEBUG_ACTION) ?: return
                Log.i("NoteWaveRecTest", "broadcast action=$action")
                when (action) {
                    "pause" -> RecordingSession.pause()
                    "resume" -> RecordingSession.resume()
                    "mark" -> RecordingSession.addMark()
                    "stop" -> startService(
                        Intent(context, RecordingService::class.java).setAction(ACTION_STOP)
                    )
                }
            }
        }
        debugReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(DEBUG_BROADCAST_ACTION),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_STOP -> handleStop()
            ACTION_PAUSE -> RecordingSession.pause()
            ACTION_RESUME -> RecordingSession.resume()
            ACTION_MARK -> RecordingSession.addMark()
            else -> Unit
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        notificationJob?.cancel()
        notificationJob = null
        debugReceiver?.let { receiver -> runCatching { unregisterReceiver(receiver) } }
        debugReceiver = null
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun handleStart(intent: Intent) {
        val courseId = intent.getStringExtra(EXTRA_COURSE_ID)
        if (courseId.isNullOrBlank()) {
            stopSelf()
            return
        }
        val courseName = intent.getStringExtra(EXTRA_COURSE_NAME) ?: ""
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "课堂录音"

        // Android 14+ 要求 startForeground 尽快调用并声明麦克风类型
        startForegroundCompat(buildNotification(RecordingSession.state.value, courseId))
        acquireWakeLock()
        observeState(courseId)

        serviceScope.launch {
            RecordingSession.start(
                context = applicationContext,
                courseId = courseId,
                courseName = courseName,
                lectureTitle = title
            )
        }
    }

    private fun handleStop() {
        serviceScope.launch {
            RecordingSession.stopAndSave()
            stopRecordingService()
        }
    }

    private fun observeState(courseId: String) {
        notificationJob?.cancel()
        notificationJob = serviceScope.launch {
            var lastNotifyKey: String? = null
            RecordingSession.state.collect { state ->
                when (state) {
                    is RecordingState.Starting, is RecordingState.Recording -> {
                        val key = when (state) {
                            is RecordingState.Starting -> "starting:${state.lectureTitle}"
                            is RecordingState.Recording ->
                                "rec:${state.lectureId}:${state.isPaused}:${state.elapsedMs / 1000L}:${state.marks.size}"
                        }
                        if (key != lastNotifyKey) {
                            lastNotifyKey = key
                            runCatching {
                                val notificationsAllowed =
                                    android.os.Build.VERSION.SDK_INT < 33 ||
                                        ContextCompat.checkSelfPermission(
                                            this@RecordingService,
                                            android.Manifest.permission.POST_NOTIFICATIONS
                                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                if (notificationsAllowed && NotificationManagerCompat.from(this@RecordingService).areNotificationsEnabled()) {
                                    NotificationManagerCompat.from(this@RecordingService)
                                        .notify(NOTIFICATION_ID, buildNotification(state, courseId))
                                }
                            }
                        }
                    }
                    is RecordingState.Saved, is RecordingState.Failed -> {
                        stopRecordingService()
                    }
                    else -> Unit
                }
            }
        }
    }

    private fun stopRecordingService() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        releaseWakeLock()
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock = powerManager
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NoteWave:Recording")
            .apply {
                setReferenceCounted(false)
                acquire(10 * 60 * 60 * 1000L)
            }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "录音状态",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "显示课堂录音进行状态，并提供暂停、继续与停止操作"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: RecordingState, courseId: String): Notification {
        val title: String
        val text: String
        val isPaused: Boolean
        when (state) {
            is RecordingState.Starting -> {
                title = "声记 · 正在准备录音"
                text = state.lectureTitle
                isPaused = false
            }
            is RecordingState.Recording -> {
                title = if (state.isPaused) "声记 · 录音已暂停" else "声记 · 正在录音"
                val courseLabel = state.courseName.ifBlank { "课堂" }
                text = "$courseLabel · ${state.lectureTitle} · ${formatDuration((state.elapsedMs / 1000L).toInt())}"
                isPaused = state.isPaused
            }
            else -> {
                title = "声记录音"
                text = ""
                isPaused = false
            }
        }

        val contentIntent = PendingIntent.getActivity(
            this,
            REQUEST_CONTENT,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                // 点击通知直接回到正在录音的界面
                putExtra(MainActivity.EXTRA_DEBUG_ROUTE, "recording:$courseId")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (isPaused) {
            NotificationCompat.Action(
                R.drawable.ic_stat_notify,
                "继续",
                servicePendingIntent(ACTION_RESUME, REQUEST_RESUME)
            )
        } else {
            NotificationCompat.Action(
                R.drawable.ic_stat_notify,
                "暂停",
                servicePendingIntent(ACTION_PAUSE, REQUEST_PAUSE)
            )
        }
        val stopAction = NotificationCompat.Action(
            R.drawable.ic_stat_notify,
            "停止",
            servicePendingIntent(ACTION_STOP, REQUEST_STOP)
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .addAction(toggleAction)
            .addAction(stopAction)
            .build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, RecordingService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_START = "com.notewave.app.action.START_RECORDING"
        const val ACTION_STOP = "com.notewave.app.action.STOP_RECORDING"
        const val ACTION_PAUSE = "com.notewave.app.action.PAUSE_RECORDING"
        const val ACTION_RESUME = "com.notewave.app.action.RESUME_RECORDING"
        const val ACTION_MARK = "com.notewave.app.action.MARK_RECORDING"

        const val EXTRA_COURSE_ID = "extra_course_id"
        const val EXTRA_COURSE_NAME = "extra_course_name"
        const val EXTRA_TITLE = "extra_title"

        const val CHANNEL_ID = "notewave_recording"
        const val NOTIFICATION_ID = 1001

        /** 仅 Debug 构建使用的验收广播 */
        const val DEBUG_BROADCAST_ACTION = "com.notewave.app.DEBUG_RECORD"
        const val EXTRA_DEBUG_ACTION = "action"

        private const val REQUEST_CONTENT = 1
        private const val REQUEST_PAUSE = 2
        private const val REQUEST_RESUME = 3
        private const val REQUEST_STOP = 4
    }
}

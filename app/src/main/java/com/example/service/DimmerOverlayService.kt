package com.example.service

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.DimmerPreferencesRepository
import com.example.model.DimmerSettings
import com.example.model.OverlayColorMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DimmerOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: DimmerPreferencesRepository
    private lateinit var windowManager: WindowManager

    private var overlayView: View? = null
    private var currentRenderedColor: Int = Color.TRANSPARENT
    private var colorAnimator: ValueAnimator? = null
    private var settingsJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var pauseTimerJob: Job? = null

    private var latestSettings: DimmerSettings = DimmerSettings()
    private var isPaused: Boolean = false
    private var pauseRemainingSec: Int = 0
    private var sleepRemainingSec: Int = 0
    private var sleepTotalSec: Int = 0
    private var isForegroundStarted: Boolean = false

    override fun onCreate() {
        super.onCreate()
        repository = DimmerPreferencesRepository.getInstance(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        observeSettings()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                fadeOutAndStop()
                return START_NOT_STICKY
            }
            ACTION_DIMMER -> {
                serviceScope.launch {
                    val s = repository.getSettings()
                    repository.setDimLevel(s.dimLevel + 0.10f)
                }
                return START_STICKY
            }
            ACTION_BRIGHTER -> {
                serviceScope.launch {
                    val s = repository.getSettings()
                    repository.setDimLevel(s.dimLevel - 0.10f)
                }
                return START_STICKY
            }
            ACTION_PAUSE_30S -> {
                startPause30s()
                return START_STICKY
            }
            ACTION_RESUME -> {
                resumeFromPause()
                return START_STICKY
            }
            ACTION_SET_TIMER -> {
                val mins = intent.getIntExtra(EXTRA_TIMER_MINUTES, 0)
                startSleepTimer(mins)
                return START_STICKY
            }
            ACTION_EXTEND_TIMER -> {
                val extraMins = intent.getIntExtra(EXTRA_TIMER_MINUTES, 15).coerceAtLeast(1)
                extendSleepTimer(extraMins)
                return START_STICKY
            }
            ACTION_REFRESH -> {
                if (overlayView != null) {
                    applyOverlayColor(animate = false)
                    updateNotification()
                }
                return START_STICKY
            }
            else -> {
                if (!Settings.canDrawOverlays(this)) {
                    DimmerController.refreshPermissions(this)
                    DimmerController.updateActive(false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureForeground()
                ensureOverlayAttached()
                serviceScope.launch {
                    latestSettings = repository.getSettings()
                    isPaused = false
                    pauseRemainingSec = 0
                    pauseTimerJob?.cancel()
                    DimmerController.updateActive(true)
                    DimmerController.updatePaused(false, 0)
                    DimmerController.requestTileSync(this@DimmerOverlayService)
                    applyOverlayColor(animate = latestSettings.smoothFade)
                    if (latestSettings.sleepTimerMinutes > 0 && sleepTimerJob?.isActive != true) {
                        startSleepTimer(latestSettings.sleepTimerMinutes)
                    }
                    updateNotification()
                }
                return START_STICKY
            }
        }
    }

    private fun observeSettings() {
        settingsJob?.cancel()
        settingsJob = serviceScope.launch {
            repository.settingsFlow.collectLatest { settings ->
                latestSettings = settings
                if (overlayView != null) {
                    applyOverlayColor(animate = false)
                    updateNotification()
                }
            }
        }
    }

    private fun ensureForeground() {
        val notification = buildNotification()
        if (!isForegroundStarted) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                isForegroundStarted = true
            } catch (_: Exception) {
                // Keep service safe if foreground promotion is blocked by OS.
            }
        } else {
            updateNotification()
        }
    }

    private fun ensureOverlayAttached() {
        if (overlayView != null) return
        if (!Settings.canDrawOverlays(this)) return

        val view = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY
        }

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        runCatching {
            windowManager.addView(view, layoutParams)
            overlayView = view
        }
    }

    private fun applyOverlayColor(animate: Boolean) {
        val view = overlayView ?: return
        val targetColor = if (isPaused) {
            Color.TRANSPARENT
        } else {
            OverlayColorMath.computeOverlayArgb(
                dimLevel = latestSettings.dimLevel,
                warmth = latestSettings.warmth,
                mode = latestSettings.filterMode,
                maxDimLimit = latestSettings.maxDimLimit
            )
        }

        colorAnimator?.cancel()
        if (!animate || !latestSettings.smoothFade) {
            currentRenderedColor = targetColor
            view.setBackgroundColor(targetColor)
            return
        }

        val startColor = currentRenderedColor
        colorAnimator = ValueAnimator.ofObject(ArgbEvaluator(), startColor, targetColor).apply {
            duration = 320L
            addUpdateListener { anim ->
                val col = anim.animatedValue as Int
                currentRenderedColor = col
                view.setBackgroundColor(col)
            }
            start()
        }
    }

    private fun startPause30s() {
        pauseTimerJob?.cancel()
        isPaused = true
        pauseRemainingSec = 30
        DimmerController.updatePaused(true, pauseRemainingSec)
        applyOverlayColor(animate = true)
        updateNotification()

        pauseTimerJob = serviceScope.launch {
            while (pauseRemainingSec > 0 && isPaused) {
                delay(1_000L)
                pauseRemainingSec -= 1
                DimmerController.updatePaused(true, pauseRemainingSec)
                updateNotification()
            }
            if (isPaused) {
                resumeFromPause()
            }
        }
    }

    private fun resumeFromPause() {
        pauseTimerJob?.cancel()
        isPaused = false
        pauseRemainingSec = 0
        DimmerController.updatePaused(false, 0)
        applyOverlayColor(animate = true)
        updateNotification()
    }

    private fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            sleepRemainingSec = 0
            sleepTotalSec = 0
            DimmerController.updateSleepRemaining(0, 0)
            updateNotification()
            return
        }

        sleepTotalSec = minutes * 60
        sleepRemainingSec = sleepTotalSec
        DimmerController.updateSleepRemaining(sleepRemainingSec, sleepTotalSec)
        updateNotification()
        launchSleepCountdownLoop()
    }

    private fun extendSleepTimer(extraMinutes: Int) {
        val addSeconds = extraMinutes * 60
        if (sleepRemainingSec <= 0) {
            startSleepTimer(extraMinutes)
            return
        }
        sleepRemainingSec += addSeconds
        sleepTotalSec = maxOf(sleepTotalSec + addSeconds, sleepRemainingSec)
        DimmerController.updateSleepRemaining(sleepRemainingSec, sleepTotalSec)
        updateNotification()
        if (sleepTimerJob?.isActive != true) {
            launchSleepCountdownLoop()
        }
    }

    private fun launchSleepCountdownLoop() {
        sleepTimerJob?.cancel()
        sleepTimerJob = serviceScope.launch {
            while (sleepRemainingSec > 0) {
                delay(1_000L)
                sleepRemainingSec -= 1
                DimmerController.updateSleepRemaining(sleepRemainingSec, sleepTotalSec)
                if (sleepRemainingSec % 10 == 0 || sleepRemainingSec <= 10) {
                    updateNotification()
                }
            }
            // Use a gentler fade when the sleep timer completes so users aren't startled by sudden brightness.
            fadeOutAndStop(durationMs = 1_100L)
        }
    }

    private fun fadeOutAndStop(durationMs: Long = 280L) {
        sleepTimerJob?.cancel()
        pauseTimerJob?.cancel()
        colorAnimator?.cancel()

        val view = overlayView
        if (view != null && latestSettings.smoothFade) {
            val startColor = currentRenderedColor
            colorAnimator = ValueAnimator.ofObject(ArgbEvaluator(), startColor, Color.TRANSPARENT).apply {
                duration = durationMs
                addUpdateListener { anim ->
                    val col = anim.animatedValue as Int
                    currentRenderedColor = col
                    view.setBackgroundColor(col)
                }
                start()
            }
            serviceScope.launch {
                delay(durationMs + 20L)
                removeOverlayAndStop()
            }
        } else {
            removeOverlayAndStop()
        }
    }

    private fun removeOverlayAndStop() {
        overlayView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        overlayView = null
        currentRenderedColor = Color.TRANSPARENT
        isPaused = false
        pauseRemainingSec = 0
        sleepRemainingSec = 0
        sleepTotalSec = 0
        DimmerController.updateActive(false)
        DimmerController.requestTileSync(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        isForegroundStarted = false
        stopSelf()
    }

    override fun onDestroy() {
        colorAnimator?.cancel()
        settingsJob?.cancel()
        sleepTimerJob?.cancel()
        pauseTimerJob?.cancel()
        overlayView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        overlayView = null
        DimmerController.updateActive(false)
        DimmerController.requestTileSync(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        if (!isForegroundStarted) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            manager.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dimPercent = OverlayColorMath.formatPercent(latestSettings.dimLevel)
        val title = if (isPaused) {
            "Night Lite • Paused (${pauseRemainingSec}s)"
        } else {
            "Night Lite • $dimPercent dim"
        }

        val subtitleParts = mutableListOf(latestSettings.filterMode.label)
        if (latestSettings.filterMode != com.example.model.FilterMode.PURE_DIM) {
            subtitleParts.add(latestSettings.filterMode.kelvinLabel)
        }
        if (sleepRemainingSec > 0) {
            subtitleParts.add("Timer ${OverlayColorMath.formatCountdown(sleepRemainingSec)}")
        }

        val pauseOrResumeIntent = if (isPaused) {
            serviceActionPending(ACTION_RESUME, 104)
        } else {
            serviceActionPending(ACTION_PAUSE_30S, 105)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_moon)
            .setContentTitle(title)
            .setContentText(subtitleParts.joinToString(" · "))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.notif_action_brighter), serviceActionPending(ACTION_BRIGHTER, 101))
            .addAction(0, getString(R.string.notif_action_dimmer), serviceActionPending(ACTION_DIMMER, 102))
            .addAction(
                0,
                if (isPaused) getString(R.string.notif_action_resume) else getString(R.string.notif_action_pause),
                pauseOrResumeIntent
            )
            .addAction(0, getString(R.string.notif_action_off), serviceActionPending(ACTION_STOP, 103))

        if (sleepRemainingSec > 0 && !isPaused) {
            builder
                .setWhen(System.currentTimeMillis() + sleepRemainingSec * 1_000L)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder.setShowWhen(false)
        }

        return builder.build()
    }

    private fun serviceActionPending(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, DimmerOverlayService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_ID = "night_lite_dimmer_channel"
        const val NOTIFICATION_ID = 2201

        const val ACTION_START = "com.aistudio.nightlite.ACTION_START"
        const val ACTION_STOP = "com.aistudio.nightlite.ACTION_STOP"
        const val ACTION_REFRESH = "com.aistudio.nightlite.ACTION_REFRESH"
        const val ACTION_DIMMER = "com.aistudio.nightlite.ACTION_DIMMER"
        const val ACTION_BRIGHTER = "com.aistudio.nightlite.ACTION_BRIGHTER"
        const val ACTION_PAUSE_30S = "com.aistudio.nightlite.ACTION_PAUSE_30S"
        const val ACTION_RESUME = "com.aistudio.nightlite.ACTION_RESUME"
        const val ACTION_SET_TIMER = "com.aistudio.nightlite.ACTION_SET_TIMER"
        const val ACTION_EXTEND_TIMER = "com.aistudio.nightlite.ACTION_EXTEND_TIMER"
        const val EXTRA_TIMER_MINUTES = "extra_timer_minutes"
    }
}

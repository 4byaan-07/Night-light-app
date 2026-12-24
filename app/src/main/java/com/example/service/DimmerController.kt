package com.example.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.example.model.DimmerRuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared singleton synchronizing runtime state across the Compose UI,
 * DimmerOverlayService, Quick Settings tile, and bedtime AlarmReceiver.
 */
object DimmerController {
    private val _runtimeState = MutableStateFlow(DimmerRuntimeState())
    val runtimeState: StateFlow<DimmerRuntimeState> = _runtimeState.asStateFlow()

    fun refreshPermissions(context: Context) {
        val overlayGranted = hasOverlayPermission(context)
        val notifGranted = hasNotificationPermission(context)
        _runtimeState.update {
            it.copy(
                hasOverlayPermission = overlayGranted,
                hasNotificationPermission = notifGranted
            )
        }
    }

    fun hasOverlayPermission(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildOverlayPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun updateActive(isActive: Boolean) {
        _runtimeState.update {
            if (!isActive) {
                it.copy(
                    isActive = false,
                    isPaused = false,
                    pauseRemainingSec = 0,
                    sleepRemainingSec = 0,
                    sleepTotalSec = 0
                )
            } else {
                it.copy(isActive = true)
            }
        }
    }

    fun updatePaused(isPaused: Boolean, remainingSec: Int = 0) {
        _runtimeState.update {
            it.copy(isPaused = isPaused, pauseRemainingSec = if (isPaused) remainingSec else 0)
        }
    }

    fun updateSleepRemaining(seconds: Int, totalSeconds: Int? = null) {
        _runtimeState.update {
            val safeRemaining = seconds.coerceAtLeast(0)
            val safeTotal = when {
                safeRemaining == 0 -> 0
                totalSeconds != null -> totalSeconds.coerceAtLeast(safeRemaining)
                else -> it.sleepTotalSec.coerceAtLeast(safeRemaining)
            }
            it.copy(
                sleepRemainingSec = safeRemaining,
                sleepTotalSec = safeTotal
            )
        }
    }

    fun requestTileSync(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, NightLiteTileService::class.java)
                )
            }
        }
    }

    fun startOrUpdateOverlay(context: Context) {
        if (!hasOverlayPermission(context)) {
            refreshPermissions(context)
            return
        }
        val intent = Intent(context, DimmerOverlayService::class.java).apply {
            action = DimmerOverlayService.ACTION_START
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (_: Exception) {
            // Gracefully ignore background start restrictions if triggered from OS edge cases.
        }
    }

    fun stopOverlay(context: Context) {
        val intent = Intent(context, DimmerOverlayService::class.java).apply {
            action = DimmerOverlayService.ACTION_STOP
        }
        runCatching {
            context.startService(intent)
        }
    }

    fun togglePause30s(context: Context) {
        val intent = Intent(context, DimmerOverlayService::class.java).apply {
            action = if (_runtimeState.value.isPaused) {
                DimmerOverlayService.ACTION_RESUME
            } else {
                DimmerOverlayService.ACTION_PAUSE_30S
            }
        }
        runCatching {
            context.startService(intent)
        }
    }

    fun notifySleepTimerUpdated(context: Context, minutes: Int) {
        if (!_runtimeState.value.isActive) {
            _runtimeState.update { it.copy(sleepRemainingSec = 0, sleepTotalSec = 0) }
            return
        }
        val intent = Intent(context, DimmerOverlayService::class.java).apply {
            action = DimmerOverlayService.ACTION_SET_TIMER
            putExtra(DimmerOverlayService.EXTRA_TIMER_MINUTES, minutes)
        }
        runCatching {
            context.startService(intent)
        }
    }

    fun extendSleepTimer(context: Context, extraMinutes: Int) {
        if (!_runtimeState.value.isActive) return
        val intent = Intent(context, DimmerOverlayService::class.java).apply {
            action = DimmerOverlayService.ACTION_EXTEND_TIMER
            putExtra(DimmerOverlayService.EXTRA_TIMER_MINUTES, extraMinutes)
        }
        runCatching {
            context.startService(intent)
        }
    }

    fun notifySettingsChanged(context: Context) {
        if (!_runtimeState.value.isActive) return
        val intent = Intent(context, DimmerOverlayService::class.java).apply {
            action = DimmerOverlayService.ACTION_REFRESH
        }
        runCatching {
            context.startService(intent)
        }
    }
}

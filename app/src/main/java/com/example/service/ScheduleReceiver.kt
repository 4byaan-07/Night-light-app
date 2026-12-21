package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.data.DimmerPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val action = intent.action

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = DimmerPreferencesRepository.getInstance(appContext)
                val settings = repo.getSettings()
                when (action) {
                    Intent.ACTION_BOOT_COMPLETED -> {
                        if (settings.scheduleEnabled) {
                            ScheduleScheduler.syncSchedule(appContext, settings)
                        }
                    }
                    ScheduleScheduler.ACTION_SCHEDULE_START -> {
                        if (settings.scheduleEnabled) {
                            if (Settings.canDrawOverlays(appContext)) {
                                DimmerController.startOrUpdateOverlay(appContext)
                            }
                            ScheduleScheduler.scheduleNextOccurrence(
                                context = appContext,
                                action = ScheduleScheduler.ACTION_SCHEDULE_START,
                                hour = settings.scheduleStartHour,
                                minute = settings.scheduleStartMinute
                            )
                        }
                    }
                    ScheduleScheduler.ACTION_SCHEDULE_END -> {
                        if (settings.scheduleEnabled) {
                            DimmerController.stopOverlay(appContext)
                            ScheduleScheduler.scheduleNextOccurrence(
                                context = appContext,
                                action = ScheduleScheduler.ACTION_SCHEDULE_END,
                                hour = settings.scheduleEndHour,
                                minute = settings.scheduleEndMinute
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

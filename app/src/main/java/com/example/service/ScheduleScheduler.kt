package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.model.DimmerSettings
import java.util.Calendar

object ScheduleScheduler {
    const val ACTION_SCHEDULE_START = "com.aistudio.nightlite.ACTION_SCHEDULE_START"
    const val ACTION_SCHEDULE_END = "com.aistudio.nightlite.ACTION_SCHEDULE_END"

    private const val REQ_START = 4101
    private const val REQ_END = 4102

    fun syncSchedule(context: Context, settings: DimmerSettings) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        if (!settings.scheduleEnabled) {
            cancelSchedule(context, alarmManager)
            return
        }

        scheduleDailyAlarm(
            context = context,
            alarmManager = alarmManager,
            action = ACTION_SCHEDULE_START,
            requestCode = REQ_START,
            hour = settings.scheduleStartHour,
            minute = settings.scheduleStartMinute
        )
        scheduleDailyAlarm(
            context = context,
            alarmManager = alarmManager,
            action = ACTION_SCHEDULE_END,
            requestCode = REQ_END,
            hour = settings.scheduleEndHour,
            minute = settings.scheduleEndMinute
        )
    }

    fun scheduleNextOccurrence(context: Context, action: String, hour: Int, minute: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val requestCode = if (action == ACTION_SCHEDULE_START) REQ_START else REQ_END
        scheduleDailyAlarm(
            context = context,
            alarmManager = alarmManager,
            action = action,
            requestCode = requestCode,
            hour = hour,
            minute = minute,
            forceNextDay = true
        )
    }

    private fun scheduleDailyAlarm(
        context: Context,
        alarmManager: AlarmManager,
        action: String,
        requestCode: Int,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false
    ) {
        val triggerAt = nextTriggerMillis(hour, minute, forceNextDay)
        val pendingIntent = buildPendingIntent(context, action, requestCode)
        // Use setAndAllowWhileIdle (inexact) to avoid requiring restricted SCHEDULE_EXACT_ALARM permission.
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            pendingIntent
        )
    }

    private fun cancelSchedule(context: Context, alarmManager: AlarmManager) {
        alarmManager.cancel(buildPendingIntent(context, ACTION_SCHEDULE_START, REQ_START))
        alarmManager.cancel(buildPendingIntent(context, ACTION_SCHEDULE_END, REQ_END))
    }

    private fun buildPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun nextTriggerMillis(hour: Int, minute: Int, forceNextDay: Boolean): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (forceNextDay || target.timeInMillis <= now.timeInMillis + 1_000L) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis
    }
}

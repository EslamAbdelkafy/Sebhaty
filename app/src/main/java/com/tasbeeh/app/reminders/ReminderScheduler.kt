package com.tasbeeh.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.tasbeeh.app.data.preferences.AppSettings
import com.tasbeeh.app.data.preferences.MorningMode
import com.tasbeeh.app.domain.SunsetCalculator
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderScheduler {

    const val ACTION_MORNING_WINDOW_START = "com.tasbeeh.app.ACTION_MORNING_WINDOW_START"
    const val ACTION_MORNING_BACKUP = "com.tasbeeh.app.ACTION_MORNING_BACKUP"
    const val ACTION_MORNING_FIRE = "com.tasbeeh.app.ACTION_MORNING_FIRE"
    const val ACTION_EVENING_FIRE = "com.tasbeeh.app.ACTION_EVENING_FIRE"
    const val ACTION_STREAK_FIRE = "com.tasbeeh.app.ACTION_STREAK_FIRE"

    private const val REQ_MORNING_WINDOW = 1001
    private const val REQ_MORNING_BACKUP = 1002
    private const val REQ_MORNING_FIRE = 1003
    private const val REQ_EVENING_FIRE = 1004
    private const val REQ_STREAK_FIRE = 1005

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun requestIgnoreBatteryOptimizations(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun rescheduleAll(context: Context, settings: AppSettings) {
        scheduleMorning(context, settings)
        scheduleEvening(context, settings)
        scheduleStreakReminder(context, settings)
    }

    fun scheduleMorning(context: Context, settings: AppSettings) {
        cancelMorningAlarms(context)
        if (!settings.morningEnabled) {
            SmartMorningService.stopIfRunning(context)
            return
        }

        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val todayStr = today.toString()

        if (settings.morningMode == MorningMode.FIXED) {
            SmartMorningService.stopIfRunning(context)
            val fixedTime = LocalTime.of(settings.morningFixedHour, settings.morningFixedMinute)
            var target = LocalDateTime.of(today, fixedTime)
            if (!target.isAfter(now) || settings.lastMorningTriggeredDate == todayStr) {
                target = LocalDateTime.of(today.plusDays(1), fixedTime)
            }
            setExactOrIdle(
                context,
                target.atZone(zone).toInstant().toEpochMilli(),
                alarmPendingIntent(context, ACTION_MORNING_FIRE, REQ_MORNING_FIRE)
            )
            return
        }

        // الوضع الذكي
        val startTime = LocalTime.of(settings.morningSmartStartHour, settings.morningSmartStartMinute)
        val endTime = LocalTime.of(settings.morningSmartEndHour, settings.morningSmartEndMinute)

        // إذا كان هناك موعد مجدول بعد فتح القفل اليوم ولم ينتهِ بعد
        if (settings.smartMorningScheduledTriggerAt > System.currentTimeMillis() &&
            settings.lastMorningTriggeredDate != todayStr
        ) {
            setExactOrIdle(
                context,
                settings.smartMorningScheduledTriggerAt,
                alarmPendingIntent(context, ACTION_MORNING_FIRE, REQ_MORNING_FIRE)
            )
            return
        }

        val startToday = LocalDateTime.of(today, startTime)
        val endToday = if (endTime.isAfter(startTime)) {
            LocalDateTime.of(today, endTime)
        } else {
            LocalDateTime.of(today.plusDays(1), endTime)
        }

        if (settings.lastMorningTriggeredDate != todayStr &&
            !now.isBefore(startToday) &&
            now.isBefore(endToday)
        ) {
            // نحن حاليًا داخل نافذة الصباح ولم يتم التذكير اليوم
            SmartMorningService.startSafe(context)
            setExactOrIdle(
                context,
                endToday.atZone(zone).toInstant().toEpochMilli(),
                alarmPendingIntent(context, ACTION_MORNING_BACKUP, REQ_MORNING_BACKUP)
            )
        } else {
            SmartMorningService.stopIfRunning(context)
            val nextStart = if (now.isBefore(startToday) && settings.lastMorningTriggeredDate != todayStr) {
                startToday
            } else {
                LocalDateTime.of(today.plusDays(1), startTime)
            }
            setExactOrIdle(
                context,
                nextStart.atZone(zone).toInstant().toEpochMilli(),
                alarmPendingIntent(context, ACTION_MORNING_WINDOW_START, REQ_MORNING_WINDOW)
            )
        }
    }

    fun scheduleSmartMorningDelay(context: Context, delayMinutes: Int): Long {
        val triggerAt = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
        cancelAlarm(context, ACTION_MORNING_BACKUP, REQ_MORNING_BACKUP)
        setExactOrIdle(
            context,
            triggerAt,
            alarmPendingIntent(context, ACTION_MORNING_FIRE, REQ_MORNING_FIRE)
        )
        return triggerAt
    }

    fun scheduleSmartMorningBackup(context: Context, settings: AppSettings) {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val startTime = LocalTime.of(settings.morningSmartStartHour, settings.morningSmartStartMinute)
        val endTime = LocalTime.of(settings.morningSmartEndHour, settings.morningSmartEndMinute)
        val endToday = if (endTime.isAfter(startTime)) {
            LocalDateTime.of(today, endTime)
        } else {
            LocalDateTime.of(today.plusDays(1), endTime)
        }
        if (endToday.isAfter(now)) {
            setExactOrIdle(
                context,
                endToday.atZone(zone).toInstant().toEpochMilli(),
                alarmPendingIntent(context, ACTION_MORNING_BACKUP, REQ_MORNING_BACKUP)
            )
        }
    }

    fun scheduleEvening(context: Context, settings: AppSettings) {
        cancelAlarm(context, ACTION_EVENING_FIRE, REQ_EVENING_FIRE)
        if (!settings.eveningEnabled) return

        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        var targetDate = LocalDate.now(zone)
        var targetDateTime = computeEveningReminderDateTime(targetDate, settings, zone)

        if (!targetDateTime.isAfter(now)) {
            targetDate = targetDate.plusDays(1)
            targetDateTime = computeEveningReminderDateTime(targetDate, settings, zone)
        }

        setExactOrIdle(
            context,
            targetDateTime.atZone(zone).toInstant().toEpochMilli(),
            alarmPendingIntent(context, ACTION_EVENING_FIRE, REQ_EVENING_FIRE)
        )
    }

    fun scheduleNextDayEvening(context: Context, settings: AppSettings) {
        cancelAlarm(context, ACTION_EVENING_FIRE, REQ_EVENING_FIRE)
        if (!settings.eveningEnabled) return
        val zone = ZoneId.systemDefault()
        val tomorrow = LocalDate.now(zone).plusDays(1)
        val targetDateTime = computeEveningReminderDateTime(tomorrow, settings, zone)
        setExactOrIdle(
            context,
            targetDateTime.atZone(zone).toInstant().toEpochMilli(),
            alarmPendingIntent(context, ACTION_EVENING_FIRE, REQ_EVENING_FIRE)
        )
    }

    private fun computeEveningReminderDateTime(
        date: LocalDate,
        settings: AppSettings,
        zone: ZoneId
    ): LocalDateTime {
        val maghrib = SunsetCalculator.calculateSunset(
            latitude = settings.latitude,
            longitude = settings.longitude,
            date = date,
            zoneId = zone,
            offsetMinutes = settings.maghribOffsetMinutes
        )
        return LocalDateTime.of(date, maghrib)
            .minusMinutes(settings.eveningMinutesBeforeMaghrib.toLong())
    }

    fun scheduleStreakReminder(context: Context, settings: AppSettings) {
        cancelAlarm(context, ACTION_STREAK_FIRE, REQ_STREAK_FIRE)
        if (!settings.streakReminderEnabled) return

        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val targetTime = LocalTime.of(settings.streakReminderHour, settings.streakReminderMinute)
        var target = LocalDateTime.of(now.toLocalDate(), targetTime)
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }

        setExactOrIdle(
            context,
            target.atZone(zone).toInstant().toEpochMilli(),
            alarmPendingIntent(context, ACTION_STREAK_FIRE, REQ_STREAK_FIRE)
        )
    }

    fun scheduleNextDayStreakReminder(context: Context, settings: AppSettings) {
        cancelAlarm(context, ACTION_STREAK_FIRE, REQ_STREAK_FIRE)
        if (!settings.streakReminderEnabled) return
        val zone = ZoneId.systemDefault()
        val tomorrow = LocalDate.now(zone).plusDays(1)
        val target = LocalDateTime.of(
            tomorrow,
            LocalTime.of(settings.streakReminderHour, settings.streakReminderMinute)
        )
        setExactOrIdle(
            context,
            target.atZone(zone).toInstant().toEpochMilli(),
            alarmPendingIntent(context, ACTION_STREAK_FIRE, REQ_STREAK_FIRE)
        )
    }

    fun cancelMorningAlarms(context: Context) {
        cancelAlarm(context, ACTION_MORNING_WINDOW_START, REQ_MORNING_WINDOW)
        cancelAlarm(context, ACTION_MORNING_BACKUP, REQ_MORNING_BACKUP)
        cancelAlarm(context, ACTION_MORNING_FIRE, REQ_MORNING_FIRE)
    }

    private fun cancelAlarm(context: Context, action: String, requestCode: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(alarmPendingIntent(context, action, requestCode))
    }

    private fun alarmPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setExactOrIdle(
        context: Context,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        if (canScheduleExactAlarms(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }
}

package com.tasbeeh.app.reminders

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.tasbeeh.app.MainActivity
import com.tasbeeh.app.data.preferences.AppSettings
import com.tasbeeh.app.data.preferences.EveningMode
import com.tasbeeh.app.data.preferences.MorningMode
import com.tasbeeh.app.domain.PrayerTimes
import com.tasbeeh.app.domain.SunsetCalculator
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderScheduler {

    const val ACTION_MORNING_WINDOW_START = "com.tasbeeh.app.ACTION_MORNING_WINDOW_START"
    const val ACTION_MORNING_WATCHDOG = "com.tasbeeh.app.ACTION_MORNING_WATCHDOG"
    const val ACTION_MORNING_BACKUP = "com.tasbeeh.app.ACTION_MORNING_BACKUP"
    const val ACTION_MORNING_FIRE = "com.tasbeeh.app.ACTION_MORNING_FIRE"
    const val ACTION_EVENING_WINDOW_START = "com.tasbeeh.app.ACTION_EVENING_WINDOW_START"
    const val ACTION_EVENING_WATCHDOG = "com.tasbeeh.app.ACTION_EVENING_WATCHDOG"
    const val ACTION_EVENING_BACKUP = "com.tasbeeh.app.ACTION_EVENING_BACKUP"
    const val ACTION_EVENING_FIRE = "com.tasbeeh.app.ACTION_EVENING_FIRE"
    const val ACTION_STREAK_FIRE = "com.tasbeeh.app.ACTION_STREAK_FIRE"

    private const val REQ_MORNING_WINDOW = 1001
    private const val REQ_MORNING_BACKUP = 1002
    private const val REQ_MORNING_FIRE = 1003
    private const val REQ_EVENING_FIRE = 1004
    private const val REQ_STREAK_FIRE = 1005
    private const val REQ_EVENING_WINDOW = 1006
    private const val REQ_EVENING_BACKUP = 1007
    private const val REQ_MORNING_WATCHDOG = 1008
    private const val REQ_EVENING_WATCHDOG = 1009
    private const val REQ_ALARM_SHOW_APP = 1099

    private const val WINDOW_EARLY_GRACE_MINUTES = 2L
    private const val WATCHDOG_INTERVAL_MINUTES = 25L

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

    fun isDeviceCurrentlyUnlocked(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val screenOn = pm?.isInteractive ?: false
        val locked = km?.isKeyguardLocked ?: true
        return screenOn && !locked
    }

    fun getPrayerTimesForDate(
        date: LocalDate,
        settings: AppSettings,
        zone: ZoneId = ZoneId.systemDefault()
    ): PrayerTimes = SunsetCalculator.calculatePrayerTimes(
        latitude = settings.latitude,
        longitude = settings.longitude,
        date = date,
        zoneId = zone,
        maghribOffsetMinutes = settings.maghribOffsetMinutes
    )

    fun getMorningWindow(
        date: LocalDate,
        settings: AppSettings,
        zone: ZoneId = ZoneId.systemDefault()
    ): Pair<LocalTime, LocalTime> {
        return if (settings.morningUsePrayerWindow) {
            val times = getPrayerTimesForDate(date, settings, zone)
            times.fajr to times.dhuhr
        } else {
            LocalTime.of(settings.morningSmartStartHour, settings.morningSmartStartMinute) to
                LocalTime.of(settings.morningSmartEndHour, settings.morningSmartEndMinute)
        }
    }

    fun getMorningWindowBounds(
        date: LocalDate,
        settings: AppSettings,
        zone: ZoneId = ZoneId.systemDefault()
    ): Pair<LocalDateTime, LocalDateTime> {
        val (startTime, endTime) = getMorningWindow(date, settings, zone)
        val startToday = LocalDateTime.of(date, startTime)
        val endToday = if (endTime.isAfter(startTime)) {
            LocalDateTime.of(date, endTime)
        } else {
            LocalDateTime.of(date.plusDays(1), endTime)
        }
        return startToday to endToday
    }

    fun isMorningSmartWindowWaiting(
        settings: AppSettings,
        now: LocalDateTime = LocalDateTime.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        allowEarlyGrace: Boolean = false
    ): Boolean {
        if (!settings.morningEnabled || settings.morningMode != MorningMode.SMART) return false
        val today = now.toLocalDate()
        if (settings.lastMorningTriggeredDate == today.toString()) return false
        if (settings.smartMorningScheduledTriggerAt > System.currentTimeMillis()) return false
        val (startToday, endToday) = getMorningWindowBounds(today, settings, zone)
        val effectiveStart = if (allowEarlyGrace) startToday.minusMinutes(WINDOW_EARLY_GRACE_MINUTES) else startToday
        return !now.isBefore(effectiveStart) && now.isBefore(endToday)
    }

    fun isEveningSmartWindowWaiting(
        settings: AppSettings,
        now: LocalDateTime = LocalDateTime.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        allowEarlyGrace: Boolean = false
    ): Boolean {
        if (!settings.eveningEnabled || settings.eveningMode != EveningMode.SMART) return false
        val today = now.toLocalDate()
        if (settings.lastEveningTriggeredDate == today.toString()) return false
        if (settings.smartEveningScheduledTriggerAt > System.currentTimeMillis()) return false
        val times = getPrayerTimesForDate(today, settings, zone)
        val asrToday = LocalDateTime.of(today, times.asr)
        val maghribToday = LocalDateTime.of(today, times.maghrib)
        val effectiveStart = if (allowEarlyGrace) asrToday.minusMinutes(WINDOW_EARLY_GRACE_MINUTES) else asrToday
        return !now.isBefore(effectiveStart) && now.isBefore(maghribToday)
    }

    fun syncUnlockServiceState(context: Context, settings: AppSettings) {
        if (isMorningSmartWindowWaiting(settings) || isEveningSmartWindowWaiting(settings)) {
            SmartMorningService.startSafe(context)
        } else if (!SmartMorningService.hasPendingInServiceDelay) {
            SmartMorningService.stopIfRunning(context)
        }
    }

    fun rescheduleAll(context: Context, settings: AppSettings) {
        scheduleMorning(context, settings, syncService = false)
        scheduleEvening(context, settings, syncService = false)
        scheduleStreakReminder(context, settings)
        syncUnlockServiceState(context, settings)
    }

    fun scheduleMorning(context: Context, settings: AppSettings, syncService: Boolean = true) {
        cancelMorningAlarms(context)
        if (!settings.morningEnabled) {
            if (syncService && !isEveningSmartWindowWaiting(settings) && !SmartMorningService.hasPendingInServiceDelay) {
                SmartMorningService.stopIfRunning(context)
            }
            return
        }

        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val todayStr = today.toString()

        if (settings.morningMode == MorningMode.FIXED) {
            if (syncService && !isEveningSmartWindowWaiting(settings) && !SmartMorningService.hasPendingInServiceDelay) {
                SmartMorningService.stopIfRunning(context)
            }
            val fixedTime = LocalTime.of(settings.morningFixedHour, settings.morningFixedMinute)
            var target = LocalDateTime.of(today, fixedTime)
            if (!target.isAfter(now) || settings.lastMorningTriggeredDate == todayStr) {
                target = LocalDateTime.of(today.plusDays(1), fixedTime)
            }
            setExactOrIdle(
                context = context,
                triggerAtMillis = target.atZone(zone).toInstant().toEpochMilli(),
                pendingIntent = alarmPendingIntent(context, ACTION_MORNING_FIRE, REQ_MORNING_FIRE),
                preferAlarmClock = false
            )
            return
        }

        // الوضع الذكي (الفجر -> الظهر أو النافذة المخصصة)
        if (settings.smartMorningScheduledTriggerAt > System.currentTimeMillis() &&
            settings.lastMorningTriggeredDate != todayStr
        ) {
            setExactOrIdle(
                context = context,
                triggerAtMillis = settings.smartMorningScheduledTriggerAt,
                pendingIntent = alarmPendingIntent(context, ACTION_MORNING_FIRE, REQ_MORNING_FIRE),
                preferAlarmClock = true
            )
            return
        }

        val (startToday, endToday) = getMorningWindowBounds(today, settings, zone)

        if (settings.lastMorningTriggeredDate != todayStr &&
            !now.isBefore(startToday) &&
            now.isBefore(endToday)
        ) {
            if (syncService) {
                SmartMorningService.startSafe(context)
            }
            scheduleSmartMorningWatchdog(context, settings)
            scheduleSmartMorningBackup(context, settings)
        } else {
            if (syncService && !isEveningSmartWindowWaiting(settings) && !SmartMorningService.hasPendingInServiceDelay) {
                SmartMorningService.stopIfRunning(context)
            }
            val nextStart = if (now.isBefore(startToday) && settings.lastMorningTriggeredDate != todayStr) {
                startToday
            } else {
                val (tomorrowStart, _) = getMorningWindowBounds(today.plusDays(1), settings, zone)
                tomorrowStart
            }
            // Use setAlarmClock when not exempted from battery optimizations so Android 12+ grants
            // an official background FGS start exemption at Fajr/window start.
            val needFgsExemption = !isIgnoringBatteryOptimizations(context)
            setExactOrIdle(
                context = context,
                triggerAtMillis = nextStart.atZone(zone).toInstant().toEpochMilli(),
                pendingIntent = alarmPendingIntent(context, ACTION_MORNING_WINDOW_START, REQ_MORNING_WINDOW),
                preferAlarmClock = needFgsExemption
            )
        }
    }

    fun scheduleSmartMorningDelay(
        context: Context,
        settings: AppSettings,
        delayMinutes: Int = settings.morningSmartDelayMinutes
    ): Long {
        val nowMillis = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val (_, endToday) = getMorningWindowBounds(today, settings, zone)
        val endMillis = endToday.atZone(zone).toInstant().toEpochMilli()

        val desiredTriggerAt = nowMillis + delayMinutes.coerceAtLeast(1) * 60_000L
        val triggerAt = if (endMillis > nowMillis + 15_000L) {
            desiredTriggerAt.coerceAtMost(endMillis)
        } else {
            desiredTriggerAt
        }

        cancelAlarm(context, ACTION_MORNING_WATCHDOG, REQ_MORNING_WATCHDOG)
        cancelAlarm(context, ACTION_MORNING_BACKUP, REQ_MORNING_BACKUP)
        setExactOrIdle(
            context = context,
            triggerAtMillis = triggerAt,
            pendingIntent = alarmPendingIntent(context, ACTION_MORNING_FIRE, REQ_MORNING_FIRE),
            preferAlarmClock = true
        )
        return triggerAt
    }

    fun scheduleSmartMorningWatchdog(context: Context, settings: AppSettings) {
        cancelAlarm(context, ACTION_MORNING_WATCHDOG, REQ_MORNING_WATCHDOG)
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val (_, endToday) = getMorningWindowBounds(today, settings, zone)
        val nextCheck = now.plusMinutes(WATCHDOG_INTERVAL_MINUTES)
        if (nextCheck.isBefore(endToday.minusMinutes(10L))) {
            setExactOrIdle(
                context = context,
                triggerAtMillis = nextCheck.atZone(zone).toInstant().toEpochMilli(),
                pendingIntent = alarmPendingIntent(context, ACTION_MORNING_WATCHDOG, REQ_MORNING_WATCHDOG),
                preferAlarmClock = false
            )
        }
    }

    fun scheduleSmartMorningBackup(context: Context, settings: AppSettings) {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val (startToday, endToday) = getMorningWindowBounds(today, settings, zone)
        val fifteenMinBefore = endToday.minusMinutes(15L)
        val backupTime = when {
            fifteenMinBefore.isAfter(now) && !fifteenMinBefore.isBefore(startToday) -> fifteenMinBefore
            endToday.isAfter(now) -> endToday
            else -> null
        }
        if (backupTime != null) {
            setExactOrIdle(
                context = context,
                triggerAtMillis = backupTime.atZone(zone).toInstant().toEpochMilli(),
                pendingIntent = alarmPendingIntent(context, ACTION_MORNING_BACKUP, REQ_MORNING_BACKUP),
                preferAlarmClock = false
            )
        }
    }

    fun scheduleEvening(context: Context, settings: AppSettings, syncService: Boolean = true) {
        cancelEveningAlarms(context)
        if (!settings.eveningEnabled) {
            if (syncService && !isMorningSmartWindowWaiting(settings) && !SmartMorningService.hasPendingInServiceDelay) {
                SmartMorningService.stopIfRunning(context)
            }
            return
        }

        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val todayStr = today.toString()

        if (settings.eveningMode == EveningMode.SMART) {
            if (settings.smartEveningScheduledTriggerAt > System.currentTimeMillis() &&
                settings.lastEveningTriggeredDate != todayStr
            ) {
                setExactOrIdle(
                    context = context,
                    triggerAtMillis = settings.smartEveningScheduledTriggerAt,
                    pendingIntent = alarmPendingIntent(context, ACTION_EVENING_FIRE, REQ_EVENING_FIRE),
                    preferAlarmClock = true
                )
                return
            }

            val todayTimes = getPrayerTimesForDate(today, settings, zone)
            val asrToday = LocalDateTime.of(today, todayTimes.asr)
            val maghribToday = LocalDateTime.of(today, todayTimes.maghrib)

            if (settings.lastEveningTriggeredDate != todayStr &&
                !now.isBefore(asrToday) &&
                now.isBefore(maghribToday)
            ) {
                if (syncService) {
                    SmartMorningService.startSafe(context)
                }
                scheduleSmartEveningWatchdog(context, settings)
                scheduleSmartEveningBackup(context, settings)
            } else {
                if (syncService && !isMorningSmartWindowWaiting(settings) && !SmartMorningService.hasPendingInServiceDelay) {
                    SmartMorningService.stopIfRunning(context)
                }
                val nextStart = if (now.isBefore(asrToday) && settings.lastEveningTriggeredDate != todayStr) {
                    asrToday
                } else {
                    val tomorrow = today.plusDays(1)
                    val tomorrowTimes = getPrayerTimesForDate(tomorrow, settings, zone)
                    LocalDateTime.of(tomorrow, tomorrowTimes.asr)
                }
                val needFgsExemption = !isIgnoringBatteryOptimizations(context)
                setExactOrIdle(
                    context = context,
                    triggerAtMillis = nextStart.atZone(zone).toInstant().toEpochMilli(),
                    pendingIntent = alarmPendingIntent(context, ACTION_EVENING_WINDOW_START, REQ_EVENING_WINDOW),
                    preferAlarmClock = needFgsExemption
                )
            }
            return
        }

        if (syncService && !isMorningSmartWindowWaiting(settings) && !SmartMorningService.hasPendingInServiceDelay) {
            SmartMorningService.stopIfRunning(context)
        }

        var targetDate = today
        var targetDateTime = computeEveningReminderDateTime(targetDate, settings, zone)
        if (!targetDateTime.isAfter(now) || settings.lastEveningTriggeredDate == todayStr) {
            targetDate = targetDate.plusDays(1)
            targetDateTime = computeEveningReminderDateTime(targetDate, settings, zone)
        }

        setExactOrIdle(
            context = context,
            triggerAtMillis = targetDateTime.atZone(zone).toInstant().toEpochMilli(),
            pendingIntent = alarmPendingIntent(context, ACTION_EVENING_FIRE, REQ_EVENING_FIRE),
            preferAlarmClock = false
        )
    }

    fun scheduleSmartEveningDelay(
        context: Context,
        settings: AppSettings,
        delayMinutes: Int = settings.eveningSmartDelayMinutes
    ): Long {
        val nowMillis = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val times = getPrayerTimesForDate(today, settings, zone)
        val maghribMillis = LocalDateTime.of(today, times.maghrib).atZone(zone).toInstant().toEpochMilli()

        val desiredTriggerAt = nowMillis + delayMinutes.coerceAtLeast(1) * 60_000L
        val triggerAt = if (maghribMillis > nowMillis + 15_000L) {
            desiredTriggerAt.coerceAtMost(maghribMillis)
        } else {
            desiredTriggerAt
        }

        cancelAlarm(context, ACTION_EVENING_WATCHDOG, REQ_EVENING_WATCHDOG)
        cancelAlarm(context, ACTION_EVENING_BACKUP, REQ_EVENING_BACKUP)
        setExactOrIdle(
            context = context,
            triggerAtMillis = triggerAt,
            pendingIntent = alarmPendingIntent(context, ACTION_EVENING_FIRE, REQ_EVENING_FIRE),
            preferAlarmClock = true
        )
        return triggerAt
    }

    fun scheduleSmartEveningWatchdog(context: Context, settings: AppSettings) {
        cancelAlarm(context, ACTION_EVENING_WATCHDOG, REQ_EVENING_WATCHDOG)
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val times = getPrayerTimesForDate(today, settings, zone)
        val maghribToday = LocalDateTime.of(today, times.maghrib)
        val nextCheck = now.plusMinutes(WATCHDOG_INTERVAL_MINUTES)
        if (nextCheck.isBefore(maghribToday.minusMinutes(8L))) {
            setExactOrIdle(
                context = context,
                triggerAtMillis = nextCheck.atZone(zone).toInstant().toEpochMilli(),
                pendingIntent = alarmPendingIntent(context, ACTION_EVENING_WATCHDOG, REQ_EVENING_WATCHDOG),
                preferAlarmClock = false
            )
        }
    }

    fun scheduleSmartEveningBackup(context: Context, settings: AppSettings) {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate()
        val times = getPrayerTimesForDate(today, settings, zone)
        val asrToday = LocalDateTime.of(today, times.asr)
        val maghribToday = LocalDateTime.of(today, times.maghrib)
        val tenMinBefore = maghribToday.minusMinutes(10L)
        val backupTime = when {
            tenMinBefore.isAfter(now) && !tenMinBefore.isBefore(asrToday) -> tenMinBefore
            maghribToday.isAfter(now) -> maghribToday
            else -> null
        }
        if (backupTime != null) {
            setExactOrIdle(
                context = context,
                triggerAtMillis = backupTime.atZone(zone).toInstant().toEpochMilli(),
                pendingIntent = alarmPendingIntent(context, ACTION_EVENING_BACKUP, REQ_EVENING_BACKUP),
                preferAlarmClock = false
            )
        }
    }

    fun scheduleNextDayEvening(context: Context, settings: AppSettings) {
        scheduleEvening(context, settings)
    }

    private fun computeEveningReminderDateTime(
        date: LocalDate,
        settings: AppSettings,
        zone: ZoneId
    ): LocalDateTime {
        val times = getPrayerTimesForDate(date, settings, zone)
        val asrDateTime = LocalDateTime.of(date, times.asr)
        val maghribDateTime = LocalDateTime.of(date, times.maghrib)

        return when (settings.eveningMode) {
            EveningMode.AFTER_ASR -> {
                val candidate = asrDateTime.plusMinutes(settings.eveningMinutesAfterAsr.toLong())
                if (candidate.isAfter(maghribDateTime)) maghribDateTime else candidate
            }
            EveningMode.BEFORE_MAGHRIB,
            EveningMode.SMART -> {
                val candidate = maghribDateTime.minusMinutes(settings.eveningMinutesBeforeMaghrib.toLong())
                if (candidate.isBefore(asrDateTime)) asrDateTime else candidate
            }
        }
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
            context = context,
            triggerAtMillis = target.atZone(zone).toInstant().toEpochMilli(),
            pendingIntent = alarmPendingIntent(context, ACTION_STREAK_FIRE, REQ_STREAK_FIRE),
            preferAlarmClock = false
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
            context = context,
            triggerAtMillis = target.atZone(zone).toInstant().toEpochMilli(),
            pendingIntent = alarmPendingIntent(context, ACTION_STREAK_FIRE, REQ_STREAK_FIRE),
            preferAlarmClock = false
        )
    }

    fun cancelMorningAlarms(context: Context) {
        cancelAlarm(context, ACTION_MORNING_WINDOW_START, REQ_MORNING_WINDOW)
        cancelAlarm(context, ACTION_MORNING_WATCHDOG, REQ_MORNING_WATCHDOG)
        cancelAlarm(context, ACTION_MORNING_BACKUP, REQ_MORNING_BACKUP)
        cancelAlarm(context, ACTION_MORNING_FIRE, REQ_MORNING_FIRE)
    }

    fun cancelEveningAlarms(context: Context) {
        cancelAlarm(context, ACTION_EVENING_WINDOW_START, REQ_EVENING_WINDOW)
        cancelAlarm(context, ACTION_EVENING_WATCHDOG, REQ_EVENING_WATCHDOG)
        cancelAlarm(context, ACTION_EVENING_BACKUP, REQ_EVENING_BACKUP)
        cancelAlarm(context, ACTION_EVENING_FIRE, REQ_EVENING_FIRE)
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

    private fun showAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQ_ALARM_SHOW_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setExactOrIdle(
        context: Context,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        preferAlarmClock: Boolean = false
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        if (canScheduleExactAlarms(context)) {
            if (preferAlarmClock) {
                try {
                    val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showAppPendingIntent(context))
                    am.setAlarmClock(info, pendingIntent)
                    return
                } catch (_: SecurityException) {
                    // Fall through to exact/inexact alarm
                }
            }
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                return
            } catch (_: SecurityException) {
                // Fall back to inexact idle-safe alarm if permission was revoked mid-call
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }
}

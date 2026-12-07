package com.tasbeeh.app.reminders

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tasbeeh.app.MainActivity
import com.tasbeeh.app.R
import com.tasbeeh.app.TasbeehApplication
import com.tasbeeh.app.data.preferences.EveningMode
import com.tasbeeh.app.data.preferences.MorningMode
import com.tasbeeh.app.data.preferences.ReminderSoundType
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                NotificationChannels.createChannels(context)
                val app = context.applicationContext as TasbeehApplication
                val settings = app.settingsStore.getSettingsSync()
                val today = LocalDate.now()
                val todayStr = today.toString()

                when (action) {
                    ReminderScheduler.ACTION_MORNING_WINDOW_START -> {
                        if (settings.morningEnabled &&
                            settings.morningMode == MorningMode.SMART &&
                            settings.lastMorningTriggeredDate != todayStr
                        ) {
                            app.settingsStore.setSmartMorningScheduledAt(0L)
                            val updated = app.settingsStore.getSettingsSync()
                            // Never convert SMART mode to FIXED if background FGS start is restricted.
                            // Instead, start the unlock monitor service AND arm watchdog + backup alarms.
                            SmartMorningService.startSafe(
                                context = context.applicationContext,
                                fromWindowAlarm = true,
                                checkAlreadyUnlocked = false
                            )
                            ReminderScheduler.scheduleSmartMorningWatchdog(context.applicationContext, updated)
                            ReminderScheduler.scheduleSmartMorningBackup(context.applicationContext, updated)
                        }
                    }

                    ReminderScheduler.ACTION_MORNING_WATCHDOG -> {
                        if (ReminderScheduler.isMorningSmartWindowWaiting(settings, LocalDateTime.now())) {
                            if (ReminderScheduler.isDeviceCurrentlyUnlocked(context.applicationContext)) {
                                // User woke up and unlocked the phone while service was killed/restricted.
                                val triggerAt = ReminderScheduler.scheduleSmartMorningDelay(
                                    context = context.applicationContext,
                                    settings = settings,
                                    delayMinutes = settings.morningSmartDelayMinutes
                                )
                                app.settingsStore.setSmartMorningScheduledAt(triggerAt)
                            } else {
                                if (!SmartMorningService.isRunning) {
                                    SmartMorningService.startSafe(
                                        context = context.applicationContext,
                                        fromWindowAlarm = false,
                                        checkAlreadyUnlocked = true
                                    )
                                }
                                ReminderScheduler.scheduleSmartMorningWatchdog(context.applicationContext, settings)
                            }
                        }
                    }

                    ReminderScheduler.ACTION_MORNING_BACKUP,
                    ReminderScheduler.ACTION_MORNING_FIRE -> {
                        fireMorningReminderNow(context.applicationContext)
                    }

                    ReminderScheduler.ACTION_EVENING_WINDOW_START -> {
                        if (settings.eveningEnabled &&
                            settings.eveningMode == EveningMode.SMART &&
                            settings.lastEveningTriggeredDate != todayStr
                        ) {
                            app.settingsStore.setSmartEveningScheduledAt(0L)
                            val updated = app.settingsStore.getSettingsSync()
                            SmartMorningService.startSafe(
                                context = context.applicationContext,
                                fromWindowAlarm = true,
                                checkAlreadyUnlocked = false
                            )
                            ReminderScheduler.scheduleSmartEveningWatchdog(context.applicationContext, updated)
                            ReminderScheduler.scheduleSmartEveningBackup(context.applicationContext, updated)
                        }
                    }

                    ReminderScheduler.ACTION_EVENING_WATCHDOG -> {
                        if (ReminderScheduler.isEveningSmartWindowWaiting(settings, LocalDateTime.now())) {
                            if (ReminderScheduler.isDeviceCurrentlyUnlocked(context.applicationContext)) {
                                val triggerAt = ReminderScheduler.scheduleSmartEveningDelay(
                                    context = context.applicationContext,
                                    settings = settings,
                                    delayMinutes = settings.eveningSmartDelayMinutes
                                )
                                app.settingsStore.setSmartEveningScheduledAt(triggerAt)
                            } else {
                                if (!SmartMorningService.isRunning) {
                                    SmartMorningService.startSafe(
                                        context = context.applicationContext,
                                        fromWindowAlarm = false,
                                        checkAlreadyUnlocked = true
                                    )
                                }
                                ReminderScheduler.scheduleSmartEveningWatchdog(context.applicationContext, settings)
                            }
                        }
                    }

                    ReminderScheduler.ACTION_EVENING_BACKUP,
                    ReminderScheduler.ACTION_EVENING_FIRE -> {
                        fireEveningReminderNow(context.applicationContext)
                    }

                    ReminderScheduler.ACTION_STREAK_FIRE -> {
                        val isRestDay = settings.streakRestDayOfWeek in 1..7 &&
                            today.dayOfWeek.value == settings.streakRestDayOfWeek
                        if (settings.streakReminderEnabled && !isRestDay) {
                            val todayTotal = app.repository.getTodayTotalSync(todayStr)
                            val minDaily = settings.streakMinDaily.coerceAtLeast(1)
                            if (todayTotal < minDaily) {
                                val remaining = minDaily - todayTotal
                                showNotification(
                                    context = context,
                                    notificationId = NOTIF_ID_STREAK,
                                    channelId = settings.streakReminderSoundType.channelId,
                                    bodyText = "باقي $remaining تسبيحة للحفاظ على سلسلتك 🔥"
                                )
                            }
                        }
                        ReminderScheduler.scheduleNextDayStreakReminder(context, settings)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val NOTIF_ID_MORNING = 5001
        private const val NOTIF_ID_EVENING = 5002
        private const val NOTIF_ID_STREAK = 5003
        private val morningFireMutex = Mutex()
        private val eveningFireMutex = Mutex()

        suspend fun fireMorningReminderNow(context: Context) {
            morningFireMutex.withLock {
                NotificationChannels.createChannels(context)
                val app = context.applicationContext as? TasbeehApplication ?: return@withLock
                val settings = app.settingsStore.getSettingsSync()
                val today = LocalDate.now()
                val todayStr = today.toString()

                if (settings.morningEnabled && settings.lastMorningTriggeredDate != todayStr) {
                    val times = ReminderScheduler.getPrayerTimesForDate(today, settings, ZoneId.systemDefault())
                    val dhuhrStr = MainViewModel.formatArabicTime(times.dhuhr)
                    val body = if (settings.morningUsePrayerWindow) {
                        "حان وقت أذكار الصباح (حتى الظهر $dhuhrStr)\n${dailyVerse(today)}"
                    } else {
                        "حان وقت أذكار الصباح\n${dailyVerse(today)}"
                    }
                    val morningChannelId = if (settings.morningSoundType == ReminderSoundType.CUSTOM) {
                        NotificationChannels.CHANNEL_MORNING_CUSTOM
                    } else {
                        settings.morningSoundType.channelId
                    }
                    val shown = showNotification(
                        context = context,
                        notificationId = NOTIF_ID_MORNING,
                        channelId = morningChannelId,
                        bodyText = body
                    )
                    if (shown) {
                        app.settingsStore.setLastMorningTriggeredDate(todayStr)
                    }
                    app.settingsStore.setSmartMorningScheduledAt(0L)
                }
                val refreshed = app.settingsStore.getSettingsSync()
                ReminderScheduler.scheduleMorning(context, refreshed)
                ReminderScheduler.syncUnlockServiceState(context, refreshed)
            }
        }

        suspend fun fireEveningReminderNow(context: Context) {
            eveningFireMutex.withLock {
                NotificationChannels.createChannels(context)
                val app = context.applicationContext as? TasbeehApplication ?: return@withLock
                val settings = app.settingsStore.getSettingsSync()
                val today = LocalDate.now()
                val todayStr = today.toString()

                if (settings.eveningEnabled && settings.lastEveningTriggeredDate != todayStr) {
                    val times = ReminderScheduler.getPrayerTimesForDate(today, settings, ZoneId.systemDefault())
                    val maghribStr = MainViewModel.formatArabicTime(times.maghrib)
                    val body = "حان وقت أذكار المساء (حتى المغرب $maghribStr)\n${dailyVerse(today)}"
                    val eveningChannelId = if (settings.eveningSoundType == ReminderSoundType.CUSTOM) {
                        NotificationChannels.CHANNEL_EVENING_CUSTOM
                    } else {
                        settings.eveningSoundType.channelId
                    }
                    val shown = showNotification(
                        context = context,
                        notificationId = NOTIF_ID_EVENING,
                        channelId = eveningChannelId,
                        bodyText = body
                    )
                    if (shown) {
                        app.settingsStore.setLastEveningTriggeredDate(todayStr)
                    }
                    app.settingsStore.setSmartEveningScheduledAt(0L)
                }
                val refreshed = app.settingsStore.getSettingsSync()
                ReminderScheduler.scheduleEvening(context, refreshed)
                ReminderScheduler.syncUnlockServiceState(context, refreshed)
            }
        }

        private fun dailyVerse(date: LocalDate): String {
            val verses = listOf(
                "«أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ»",
                "«فَاذْكُرُونِي أَذْكُرْكُمْ»",
                "«وَاذْكُرُوا اللَّهَ كَثِيرًا لَعَلَّكُمْ تُفْلِحُونَ»"
            )
            val index = ((date.toEpochDay() % verses.size) + verses.size).toInt() % verses.size
            return verses[index]
        }

        private fun showNotification(
            context: Context,
            notificationId: Int,
            channelId: String,
            bodyText: String
        ): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }

            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                return false
            }

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("سبحتي")
                .setContentText(bodyText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            if (channelId == ReminderSoundType.SILENT.channelId) {
                builder.setSilent(true)
            }

            return runCatching {
                manager.notify(notificationId, builder.build())
                true
            }.getOrDefault(false)
        }
    }
}

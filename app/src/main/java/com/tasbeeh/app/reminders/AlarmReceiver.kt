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
import androidx.core.content.ContextCompat
import com.tasbeeh.app.MainActivity
import com.tasbeeh.app.R
import com.tasbeeh.app.TasbeehApplication
import com.tasbeeh.app.data.preferences.MorningMode
import com.tasbeeh.app.data.preferences.ReminderSoundType
import com.tasbeeh.app.data.repository.TasbeehRepository
import com.tasbeeh.app.domain.SunsetCalculator
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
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
                            val started = SmartMorningService.startSafe(context)
                            if (started) {
                                ReminderScheduler.scheduleSmartMorningBackup(context, settings)
                            }
                        }
                    }

                    ReminderScheduler.ACTION_MORNING_BACKUP,
                    ReminderScheduler.ACTION_MORNING_FIRE -> {
                        SmartMorningService.stopIfRunning(context)
                        if (settings.morningEnabled && settings.lastMorningTriggeredDate != todayStr) {
                            val body = "حان وقت أذكار الصباح\n${dailyVerse(today)}"
                            val morningChannelId = if (settings.morningSoundType == ReminderSoundType.CUSTOM) {
                                NotificationChannels.CHANNEL_MORNING_CUSTOM
                            } else {
                                settings.morningSoundType.channelId
                            }
                            showNotification(
                                context = context,
                                notificationId = NOTIF_ID_MORNING,
                                channelId = morningChannelId,
                                bodyText = body
                            )
                            app.settingsStore.setLastMorningTriggeredDate(todayStr)
                            app.settingsStore.setSmartMorningScheduledAt(0L)
                        }
                        val refreshed = app.settingsStore.getSettingsSync()
                        ReminderScheduler.scheduleMorning(context, refreshed)
                    }

                    ReminderScheduler.ACTION_EVENING_FIRE -> {
                        if (settings.eveningEnabled) {
                            val maghrib = SunsetCalculator.calculateSunset(
                                latitude = settings.latitude,
                                longitude = settings.longitude,
                                date = today,
                                zoneId = ZoneId.systemDefault(),
                                offsetMinutes = settings.maghribOffsetMinutes
                            )
                            val maghribStr = MainViewModel.formatArabicTime(maghrib)
                            val body = "المغرب $maghribStr، حان وقت أذكار المساء\n${dailyVerse(today)}"
                            val eveningChannelId = if (settings.eveningSoundType == ReminderSoundType.CUSTOM) {
                                NotificationChannels.CHANNEL_EVENING_CUSTOM
                            } else {
                                settings.eveningSoundType.channelId
                            }
                            showNotification(
                                context = context,
                                notificationId = NOTIF_ID_EVENING,
                                channelId = eveningChannelId,
                                bodyText = body
                            )
                        }
                        ReminderScheduler.scheduleNextDayEvening(context, settings)
                    }

                    ReminderScheduler.ACTION_STREAK_FIRE -> {
                        if (settings.streakReminderEnabled) {
                            val todayTotal = app.repository.getTodayTotalSync(
                                TasbeehRepository.todayDateString()
                            )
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
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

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

        manager.notify(notificationId, builder.build())
    }

    companion object {
        private const val NOTIF_ID_MORNING = 5001
        private const val NOTIF_ID_EVENING = 5002
        private const val NOTIF_ID_STREAK = 5003
    }
}

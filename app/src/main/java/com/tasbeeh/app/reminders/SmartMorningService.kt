package com.tasbeeh.app.reminders

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.tasbeeh.app.MainActivity
import com.tasbeeh.app.R
import com.tasbeeh.app.TasbeehApplication
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean

class SmartMorningService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var unlockReceiver: BroadcastReceiver? = null
    private var receiverRegistered = false
    private val handlingUnlock = AtomicBoolean(false)
    private var morningCountdownJob: Job? = null
    private var eveningCountdownJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        NotificationChannels.createChannels(this)
        promoteToForeground("سيصلك تذكير الأذكار تلقائيًا بعد أول فتح للهاتف")
        registerUnlockReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground("سيصلك تذكير الأذكار تلقائيًا بعد أول فتح للهاتف")

        if (intent?.action == ACTION_STOP_SERVICE || stopPending) {
            stopPending = false
            stopSelf()
            return START_NOT_STICKY
        }

        val fromWindowAlarm = intent?.getBooleanExtra(EXTRA_FROM_WINDOW_ALARM, false) ?: false
        val checkAlreadyUnlocked = intent?.getBooleanExtra(EXTRA_CHECK_ALREADY_UNLOCKED, false) ?: false

        serviceScope.launch {
            val app = applicationContext as? TasbeehApplication ?: return@launch
            val settings = app.settingsStore.getSettingsSync()
            val now = LocalDateTime.now()
            val allowGrace = fromWindowAlarm
            val morningWaiting = ReminderScheduler.isMorningSmartWindowWaiting(
                settings = settings,
                now = now,
                allowEarlyGrace = allowGrace
            )
            val eveningWaiting = ReminderScheduler.isEveningSmartWindowWaiting(
                settings = settings,
                now = now,
                allowEarlyGrace = allowGrace
            )

            if (!morningWaiting && !eveningWaiting && !hasActiveCountdown()) {
                stopSelf()
                return@launch
            }

            // If started by watchdog/recovery and user is already actively using the unlocked device,
            // trigger the configured delay right away.
            if (checkAlreadyUnlocked && ReminderScheduler.isDeviceCurrentlyUnlocked(applicationContext)) {
                handleUserUnlocked(allowEarlyGrace = allowGrace)
            }
        }
        return START_STICKY
    }

    private fun promoteToForeground(contentText: String) {
        val openAppIntent = PendingIntent.getActivity(
            this,
            901,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, NotificationChannels.CHANNEL_SMART_FGS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("التذكير الذكي مُفعّل")
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, FGS_NOTIFICATION_ID, notification, fgsType)
    }

    private fun registerUnlockReceiver() {
        if (receiverRegistered) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_USER_PRESENT,
                    Intent.ACTION_USER_UNLOCKED -> {
                        handleUserUnlocked(allowEarlyGrace = true)
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        // Supports devices with no lock screen (Swipe/None) or instant Smart Lock/Face Unlock
                        serviceScope.launch {
                            delay(450L)
                            if (ReminderScheduler.isDeviceCurrentlyUnlocked(applicationContext)) {
                                handleUserUnlocked(allowEarlyGrace = true)
                            }
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_UNLOCKED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        unlockReceiver = receiver
        receiverRegistered = true
    }

    private fun handleUserUnlocked(allowEarlyGrace: Boolean = false) {
        if (!handlingUnlock.compareAndSet(false, true)) return
        serviceScope.launch {
            try {
                val app = applicationContext as? TasbeehApplication ?: return@launch
                val settings = app.settingsStore.getSettingsSync()
                val now = LocalDateTime.now()
                val canExact = ReminderScheduler.canScheduleExactAlarms(applicationContext)

                var scheduledTriggerAt = 0L

                if (ReminderScheduler.isMorningSmartWindowWaiting(settings, now, allowEarlyGrace = allowEarlyGrace)) {
                    val triggerAt = ReminderScheduler.scheduleSmartMorningDelay(
                        context = applicationContext,
                        settings = settings,
                        delayMinutes = settings.morningSmartDelayMinutes
                    )
                    app.settingsStore.setSmartMorningScheduledAt(triggerAt)
                    scheduledTriggerAt = triggerAt

                    // When exact alarms aren't permitted, keep the active FGS alive for the short delay
                    // so the notification fires at the exact minute instead of being deferred by Doze.
                    if (!canExact) {
                        scheduleInServiceCountdown(isMorning = true, triggerAtMillis = triggerAt)
                    }
                }

                if (ReminderScheduler.isEveningSmartWindowWaiting(settings, now, allowEarlyGrace = allowEarlyGrace)) {
                    val triggerAt = ReminderScheduler.scheduleSmartEveningDelay(
                        context = applicationContext,
                        settings = settings,
                        delayMinutes = settings.eveningSmartDelayMinutes
                    )
                    app.settingsStore.setSmartEveningScheduledAt(triggerAt)
                    if (scheduledTriggerAt == 0L || triggerAt < scheduledTriggerAt) {
                        scheduledTriggerAt = triggerAt
                    }

                    if (!canExact) {
                        scheduleInServiceCountdown(isMorning = false, triggerAtMillis = triggerAt)
                    }
                }

                if (hasActiveCountdown() && scheduledTriggerAt > 0L) {
                    val formatted = MainViewModel.formatArabicTime(
                        Instant.ofEpochMilli(scheduledTriggerAt)
                            .atZone(ZoneId.systemDefault())
                            .toLocalTime()
                    )
                    promoteToForeground("تم رصد فتح الهاتف — سيصلك التذكير الساعة $formatted")
                }

                val refreshed = app.settingsStore.getSettingsSync()
                val stillWaiting = ReminderScheduler.isMorningSmartWindowWaiting(refreshed) ||
                    ReminderScheduler.isEveningSmartWindowWaiting(refreshed)
                if (!stillWaiting && !hasActiveCountdown()) {
                    stopSelf()
                }
            } finally {
                handlingUnlock.set(false)
            }
        }
    }

    private fun scheduleInServiceCountdown(isMorning: Boolean, triggerAtMillis: Long) {
        val waitMillis = (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val job = serviceScope.launch {
            try {
                delay(waitMillis)
                if (isMorning) {
                    AlarmReceiver.fireMorningReminderNow(applicationContext)
                } else {
                    AlarmReceiver.fireEveningReminderNow(applicationContext)
                }
            } finally {
                if (isMorning) {
                    morningCountdownJob = null
                } else {
                    eveningCountdownJob = null
                }
                updatePendingDelayFlag()
                val app = applicationContext as? TasbeehApplication
                val settings = app?.settingsStore?.getSettingsSync()
                val stillWaiting = settings != null && (
                    ReminderScheduler.isMorningSmartWindowWaiting(settings) ||
                        ReminderScheduler.isEveningSmartWindowWaiting(settings)
                    )
                if (!stillWaiting && !hasActiveCountdown()) {
                    stopSelf()
                }
            }
        }
        if (isMorning) {
            morningCountdownJob?.cancel()
            morningCountdownJob = job
        } else {
            eveningCountdownJob?.cancel()
            eveningCountdownJob = job
        }
        updatePendingDelayFlag()
    }

    private fun hasActiveCountdown(): Boolean {
        return (morningCountdownJob?.isActive == true) || (eveningCountdownJob?.isActive == true)
    }

    private fun updatePendingDelayFlag() {
        hasPendingInServiceDelay = hasActiveCountdown()
    }

    override fun onDestroy() {
        isRunning = false
        startRequested = false
        stopPending = false
        hasPendingInServiceDelay = false
        morningCountdownJob?.cancel()
        eveningCountdownJob?.cancel()
        if (receiverRegistered && unlockReceiver != null) {
            runCatching { unregisterReceiver(unlockReceiver) }
            receiverRegistered = false
            unlockReceiver = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val FGS_NOTIFICATION_ID = 4001
        const val ACTION_STOP_SERVICE = "com.tasbeeh.app.ACTION_STOP_SMART_SERVICE"
        const val EXTRA_FROM_WINDOW_ALARM = "extra_from_window_alarm"
        const val EXTRA_CHECK_ALREADY_UNLOCKED = "extra_check_already_unlocked"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var startRequested: Boolean = false

        @Volatile
        private var stopPending: Boolean = false

        @Volatile
        var hasPendingInServiceDelay: Boolean = false
            private set

        fun startSafe(
            context: Context,
            fromWindowAlarm: Boolean = false,
            checkAlreadyUnlocked: Boolean = false
        ): Boolean {
            return try {
                stopPending = false
                startRequested = true
                val intent = Intent(context, SmartMorningService::class.java).apply {
                    putExtra(EXTRA_FROM_WINDOW_ALARM, fromWindowAlarm)
                    putExtra(EXTRA_CHECK_ALREADY_UNLOCKED, checkAlreadyUnlocked)
                }
                context.startForegroundService(intent)
                true
            } catch (_: Exception) {
                startRequested = false
                // Never overwrite the user's SMART mode to FIXED; watchdog + backup alarms preserve SMART mode.
                false
            }
        }

        fun stopIfRunning(context: Context) {
            if (!isRunning && !startRequested) return
            if (!isRunning && startRequested) {
                // Service startForegroundService() is still in-flight; let it promote to foreground first, then stopSelf()
                stopPending = true
                return
            }
            runCatching {
                val stopIntent = Intent(context, SmartMorningService::class.java).apply {
                    action = ACTION_STOP_SERVICE
                }
                context.startService(stopIntent)
            }.onFailure {
                stopPending = true
                runCatching { context.stopService(Intent(context, SmartMorningService::class.java)) }
            }
        }
    }
}

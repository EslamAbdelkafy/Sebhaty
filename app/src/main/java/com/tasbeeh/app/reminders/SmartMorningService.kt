package com.tasbeeh.app.reminders

import android.app.ForegroundServiceStartNotAllowedException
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
import com.tasbeeh.app.data.preferences.EveningMode
import com.tasbeeh.app.data.preferences.MorningMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicBoolean

class SmartMorningService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var unlockReceiver: BroadcastReceiver? = null
    private var receiverRegistered = false
    private val handlingUnlock = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.createChannels(this)
        promoteToForeground()
        registerUnlockReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground()
        serviceScope.launch {
            val app = applicationContext as? TasbeehApplication ?: return@launch
            val settings = app.settingsStore.getSettingsSync()
            val now = LocalDateTime.now()
            val morningWaiting = ReminderScheduler.isMorningSmartWindowWaiting(settings, now)
            val eveningWaiting = ReminderScheduler.isEveningSmartWindowWaiting(settings, now)
            if (!morningWaiting && !eveningWaiting) {
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun promoteToForeground() {
        val openAppIntent = PendingIntent.getActivity(
            this,
            901,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, NotificationChannels.CHANNEL_SMART_FGS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("الوضع الذكي مُفعّل")
            .setContentText("سيصلك تذكير الأذكار تلقائيًا بعد فتح الهاتف")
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
                if (intent.action == Intent.ACTION_USER_PRESENT) {
                    handleUserUnlocked()
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        unlockReceiver = receiver
        receiverRegistered = true
    }

    private fun handleUserUnlocked() {
        if (!handlingUnlock.compareAndSet(false, true)) return
        serviceScope.launch {
            try {
                val app = applicationContext as TasbeehApplication
                val settings = app.settingsStore.getSettingsSync()
                val now = LocalDateTime.now()

                if (ReminderScheduler.isMorningSmartWindowWaiting(settings, now)) {
                    val triggerAt = ReminderScheduler.scheduleSmartMorningDelay(
                        applicationContext,
                        settings.morningSmartDelayMinutes
                    )
                    app.settingsStore.setSmartMorningScheduledAt(triggerAt)
                }

                if (ReminderScheduler.isEveningSmartWindowWaiting(settings, now)) {
                    val triggerAt = ReminderScheduler.scheduleSmartEveningDelay(
                        applicationContext,
                        settings.eveningSmartDelayMinutes
                    )
                    app.settingsStore.setSmartEveningScheduledAt(triggerAt)
                }
            } finally {
                handlingUnlock.set(false)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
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

        fun startSafe(context: Context, autoFallback: Boolean = true): Boolean {
            return try {
                val intent = Intent(context, SmartMorningService::class.java)
                context.startForegroundService(intent)
                true
            } catch (e: Exception) {
                if (autoFallback &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    e is ForegroundServiceStartNotAllowedException
                ) {
                    fallbackToScheduledMode(context)
                }
                false
            }
        }

        fun stopIfRunning(context: Context) {
            runCatching {
                context.stopService(Intent(context, SmartMorningService::class.java))
            }
        }

        suspend fun fallbackToScheduledModeNow(context: Context) {
            val app = context.applicationContext as? TasbeehApplication ?: return
            val current = app.settingsStore.getSettingsSync()
            val now = LocalDateTime.now()
            if (ReminderScheduler.isEveningSmartWindowWaiting(current, now)) {
                app.settingsStore.setEveningMode(EveningMode.BEFORE_MAGHRIB)
            }
            if (ReminderScheduler.isMorningSmartWindowWaiting(current, now)) {
                app.settingsStore.setMorningMode(MorningMode.FIXED)
            }
            val updated = app.settingsStore.getSettingsSync()
            ReminderScheduler.rescheduleAll(context.applicationContext, updated)
        }

        private fun fallbackToScheduledMode(context: Context) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                fallbackToScheduledModeNow(context)
            }
        }
    }
}

package com.tasbeeh.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tasbeeh.app.TasbeehApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootAndTimeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                NotificationChannels.createChannels(context)
                val app = context.applicationContext as TasbeehApplication
                val settings = app.settingsStore.getSettingsSync()
                ReminderScheduler.rescheduleAll(context.applicationContext, settings)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

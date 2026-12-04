package com.tasbeeh.app.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri

object NotificationChannels {
    const val CHANNEL_CUSTOM = "adhkar_custom"
    const val CHANNEL_SYSTEM = "adhkar_system"
    const val CHANNEL_SILENT = "adhkar_silent"
    const val CHANNEL_SMART_FGS = "smart_morning_fgs"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val systemSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val customRawResId = context.resources.getIdentifier(
            "adhkar_tone",
            "raw",
            context.packageName
        )
        val customSoundUri: Uri? = if (customRawResId != 0) {
            Uri.parse("android.resource://${context.packageName}/$customRawResId")
        } else {
            systemSoundUri
        }

        val customChannel = NotificationChannel(
            CHANNEL_CUSTOM,
            "تذكيرات الأذكار (نغمتي)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيهات الأذكار بنغمتك الخاصة"
            setSound(customSoundUri, audioAttrs)
            enableVibration(true)
        }

        val systemChannel = NotificationChannel(
            CHANNEL_SYSTEM,
            "تذكيرات الأذكار (نغمة النظام)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيهات الأذكار بنغمة النظام الافتراضية"
            setSound(systemSoundUri, audioAttrs)
            enableVibration(true)
        }

        val silentChannel = NotificationChannel(
            CHANNEL_SILENT,
            "تذكيرات الأذكار (صامت)",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "تنبيهات الأذكار بدون صوت"
            setSound(null, null)
            enableVibration(false)
        }

        val smartFgsChannel = NotificationChannel(
            CHANNEL_SMART_FGS,
            "مراقبة تذكير الصباح الذكي",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إشعار صامت أثناء انتظار بداية اليوم لتذكير الصباح الذكي"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        manager.createNotificationChannels(
            listOf(customChannel, systemChannel, silentChannel, smartFgsChannel)
        )
    }
}

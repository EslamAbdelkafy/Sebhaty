package com.tasbeeh.app.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import com.tasbeeh.app.R

object NotificationChannels {
    const val CHANNEL_CUSTOM = "adhkar_custom"
    const val CHANNEL_MORNING_CUSTOM = "adhkar_morning_custom"
    const val CHANNEL_EVENING_CUSTOM = "adhkar_evening_custom"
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

        fun resolveOptionalRawSound(rawName: String): Uri? {
            val resId = context.resources.getIdentifier(rawName, "raw", context.packageName)
            return if (resId != 0) {
                Uri.parse("android.resource://${context.packageName}/$resId")
            } else {
                systemSoundUri
            }
        }

        val customSoundUri = resolveOptionalRawSound("adhkar_tone")
        val morningCustomSoundUri = Uri.parse("android.resource://${context.packageName}/${R.raw.adhkar_morning_tone}")
        val eveningCustomSoundUri = Uri.parse("android.resource://${context.packageName}/${R.raw.adhkar_evening_tone}")

        val customChannel = NotificationChannel(
            CHANNEL_CUSTOM,
            "تذكيرات الأذكار (نغمتي)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيهات الأذكار بنغمتك الخاصة"
            setSound(customSoundUri, audioAttrs)
            enableVibration(true)
        }

        val morningCustomChannel = NotificationChannel(
            CHANNEL_MORNING_CUSTOM,
            "أذكار الصباح (نغمتي)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيه أذكار الصباح بنغمة أذكار الصباح"
            setSound(morningCustomSoundUri, audioAttrs)
            enableVibration(true)
        }

        val eveningCustomChannel = NotificationChannel(
            CHANNEL_EVENING_CUSTOM,
            "أذكار المساء (نغمتي)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيه أذكار المساء بنغمة أذكار المساء"
            setSound(eveningCustomSoundUri, audioAttrs)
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
            "مراقبة التذكير الذكي في الخلفية",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إشعار صامت يوضح أن التذكير الذكي ينتظر فتح الهاتف"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        manager.createNotificationChannels(
            listOf(
                customChannel,
                morningCustomChannel,
                eveningCustomChannel,
                systemChannel,
                silentChannel,
                smartFgsChannel
            )
        )
    }
}

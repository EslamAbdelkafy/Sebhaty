package com.tasbeeh.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tasbeeh.app.domain.EgyptGovernorates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sebhaty_settings")

enum class ThemeMode(val labelAr: String) {
    SYSTEM("تلقائي (النظام)"),
    LIGHT("نهاري"),
    DARK("ليلي")
}

enum class MorningMode(val labelAr: String) {
    SMART("الوضع الذكي (بعد أول فتح قفل)"),
    FIXED("وقت ثابت")
}

enum class EveningMode(val labelAr: String) {
    SMART("الوضع الذكي (من العصر إلى المغرب)"),
    AFTER_ASR("بعد أذان العصر"),
    BEFORE_MAGHRIB("قبل أذان المغرب")
}

enum class ReminderSoundType(val channelId: String, val labelAr: String) {
    CUSTOM("adhkar_custom", "نغمتي"),
    SYSTEM("adhkar_system", "نغمة النظام"),
    SILENT("adhkar_silent", "صامت")
}

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val hapticEnabled: Boolean = true,
    val hapticOnEveryTap: Boolean = true,
    val hapticOnTargetReached: Boolean = true,
    val tasbeehFullscreen: Boolean = false,
    val tasbeehStealthBlackMode: Boolean = false,
    val soundClickEnabled: Boolean = false,
    val volumeKeyCountingEnabled: Boolean = true,
    val edgeGuardEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val activeDhikrId: Long = 1L,

    val morningEnabled: Boolean = true,
    val morningMode: MorningMode = MorningMode.SMART,
    val morningUsePrayerWindow: Boolean = true,
    val morningFixedHour: Int = 7,
    val morningFixedMinute: Int = 0,
    val morningSmartStartHour: Int = 5,
    val morningSmartStartMinute: Int = 0,
    val morningSmartEndHour: Int = 11,
    val morningSmartEndMinute: Int = 0,
    val morningSmartDelayMinutes: Int = 5,
    val morningSoundType: ReminderSoundType = ReminderSoundType.CUSTOM,
    val lastMorningTriggeredDate: String = "",
    val smartMorningScheduledTriggerAt: Long = 0L,

    val eveningEnabled: Boolean = true,
    val eveningMode: EveningMode = EveningMode.SMART,
    val eveningMinutesAfterAsr: Int = 10,
    val eveningMinutesBeforeMaghrib: Int = 15,
    val eveningSmartDelayMinutes: Int = 5,
    val eveningSoundType: ReminderSoundType = ReminderSoundType.CUSTOM,
    val maghribOffsetMinutes: Int = 0,
    val lastEveningTriggeredDate: String = "",
    val smartEveningScheduledTriggerAt: Long = 0L,

    val locationAuto: Boolean = false,
    val latitude: Double = EgyptGovernorates.defaultGovernorate.latitude,
    val longitude: Double = EgyptGovernorates.defaultGovernorate.longitude,
    val locationLabel: String = EgyptGovernorates.defaultGovernorate.name,

    val streakReminderEnabled: Boolean = true,
    val streakReminderHour: Int = 21,
    val streakReminderMinute: Int = 30,
    val streakReminderSoundType: ReminderSoundType = ReminderSoundType.SYSTEM,
    val streakMinDaily: Int = 33,
    val streakRestDayOfWeek: Int = 5, // الجمعة افتراضيًا (1=Monday .. 7=Sunday, 0=بدون)

    val autoBackupTreeUri: String = "",
    val lastAutoBackupAt: Long = 0L,

    val activeSessionDhikrId: Long = 0L,
    val activeSessionCount: Int = 0,
    val activeSessionStartedAt: Long = 0L,
    val activeSessionDurationMs: Long = 0L
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val HAPTIC_ON_EVERY_TAP = booleanPreferencesKey("haptic_on_every_tap")
        val HAPTIC_ON_TARGET_REACHED = booleanPreferencesKey("haptic_on_target_reached")
        val TASBEEH_FULLSCREEN = booleanPreferencesKey("tasbeeh_fullscreen")
        val TASBEEH_STEALTH_BLACK_MODE = booleanPreferencesKey("tasbeeh_stealth_black_mode")
        val SOUND_CLICK_ENABLED = booleanPreferencesKey("sound_click_enabled")
        val VOLUME_KEY_COUNTING = booleanPreferencesKey("volume_key_counting")
        val EDGE_GUARD_ENABLED = booleanPreferencesKey("edge_guard_enabled")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val ACTIVE_DHIKR_ID = longPreferencesKey("active_dhikr_id")

        val MORNING_ENABLED = booleanPreferencesKey("morning_enabled")
        val MORNING_MODE = stringPreferencesKey("morning_mode")
        val MORNING_USE_PRAYER_WINDOW = booleanPreferencesKey("morning_use_prayer_window")
        val MORNING_FIXED_HOUR = intPreferencesKey("morning_fixed_hour")
        val MORNING_FIXED_MINUTE = intPreferencesKey("morning_fixed_minute")
        val MORNING_SMART_START_HOUR = intPreferencesKey("morning_smart_start_hour")
        val MORNING_SMART_START_MINUTE = intPreferencesKey("morning_smart_start_minute")
        val MORNING_SMART_END_HOUR = intPreferencesKey("morning_smart_end_hour")
        val MORNING_SMART_END_MINUTE = intPreferencesKey("morning_smart_end_minute")
        val MORNING_SMART_DELAY_MINUTES = intPreferencesKey("morning_smart_delay_minutes")
        val MORNING_SOUND_TYPE = stringPreferencesKey("morning_sound_type")
        val LAST_MORNING_TRIGGERED_DATE = stringPreferencesKey("last_morning_triggered_date")
        val SMART_MORNING_SCHEDULED_AT = longPreferencesKey("smart_morning_scheduled_at")

        val EVENING_ENABLED = booleanPreferencesKey("evening_enabled")
        val EVENING_MODE = stringPreferencesKey("evening_mode")
        val EVENING_MINUTES_AFTER_ASR = intPreferencesKey("evening_minutes_after_asr")
        val EVENING_MINUTES_BEFORE_MAGHRIB = intPreferencesKey("evening_minutes_before_maghrib")
        val EVENING_SMART_DELAY_MINUTES = intPreferencesKey("evening_smart_delay_minutes")
        val EVENING_SOUND_TYPE = stringPreferencesKey("evening_sound_type")
        val MAGHRIB_OFFSET_MINUTES = intPreferencesKey("maghrib_offset_minutes")
        val LAST_EVENING_TRIGGERED_DATE = stringPreferencesKey("last_evening_triggered_date")
        val SMART_EVENING_SCHEDULED_AT = longPreferencesKey("smart_evening_scheduled_at")

        val LOCATION_AUTO = booleanPreferencesKey("location_auto")
        val LATITUDE = doublePreferencesKey("latitude")
        val LONGITUDE = doublePreferencesKey("longitude")
        val LOCATION_LABEL = stringPreferencesKey("location_label")

        val STREAK_REMINDER_ENABLED = booleanPreferencesKey("streak_reminder_enabled")
        val STREAK_REMINDER_HOUR = intPreferencesKey("streak_reminder_hour")
        val STREAK_REMINDER_MINUTE = intPreferencesKey("streak_reminder_minute")
        val STREAK_REMINDER_SOUND_TYPE = stringPreferencesKey("streak_reminder_sound_type")
        val STREAK_MIN_DAILY = intPreferencesKey("streak_min_daily")
        val STREAK_REST_DAY = intPreferencesKey("streak_rest_day")

        val AUTO_BACKUP_TREE_URI = stringPreferencesKey("auto_backup_tree_uri")
        val LAST_AUTO_BACKUP_AT = longPreferencesKey("last_auto_backup_at")

        val ACTIVE_SESSION_DHIKR_ID = longPreferencesKey("active_session_dhikr_id")
        val ACTIVE_SESSION_COUNT = intPreferencesKey("active_session_count")
        val ACTIVE_SESSION_STARTED_AT = longPreferencesKey("active_session_started_at")
        val ACTIVE_SESSION_DURATION_MS = longPreferencesKey("active_session_duration_ms")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map(::mapPreferences)

    private fun mapPreferences(prefs: Preferences): AppSettings = AppSettings(
        onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        themeMode = parseEnum(prefs[Keys.THEME_MODE], ThemeMode.SYSTEM),
        hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
        hapticOnEveryTap = prefs[Keys.HAPTIC_ON_EVERY_TAP] ?: (prefs[Keys.HAPTIC_ENABLED] ?: true),
        hapticOnTargetReached = prefs[Keys.HAPTIC_ON_TARGET_REACHED] ?: (prefs[Keys.HAPTIC_ENABLED] ?: true),
        tasbeehFullscreen = prefs[Keys.TASBEEH_FULLSCREEN] ?: false,
        tasbeehStealthBlackMode = prefs[Keys.TASBEEH_STEALTH_BLACK_MODE] ?: false,
        soundClickEnabled = prefs[Keys.SOUND_CLICK_ENABLED] ?: false,
        volumeKeyCountingEnabled = prefs[Keys.VOLUME_KEY_COUNTING] ?: true,
        edgeGuardEnabled = prefs[Keys.EDGE_GUARD_ENABLED] ?: true,
        keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
        activeDhikrId = prefs[Keys.ACTIVE_DHIKR_ID] ?: 1L,

        morningEnabled = prefs[Keys.MORNING_ENABLED] ?: true,
        morningMode = parseEnum(prefs[Keys.MORNING_MODE], MorningMode.SMART),
        morningUsePrayerWindow = prefs[Keys.MORNING_USE_PRAYER_WINDOW] ?: true,
        morningFixedHour = prefs[Keys.MORNING_FIXED_HOUR] ?: 7,
        morningFixedMinute = prefs[Keys.MORNING_FIXED_MINUTE] ?: 0,
        morningSmartStartHour = prefs[Keys.MORNING_SMART_START_HOUR] ?: 5,
        morningSmartStartMinute = prefs[Keys.MORNING_SMART_START_MINUTE] ?: 0,
        morningSmartEndHour = prefs[Keys.MORNING_SMART_END_HOUR] ?: 11,
        morningSmartEndMinute = prefs[Keys.MORNING_SMART_END_MINUTE] ?: 0,
        morningSmartDelayMinutes = prefs[Keys.MORNING_SMART_DELAY_MINUTES] ?: 5,
        morningSoundType = parseEnum(prefs[Keys.MORNING_SOUND_TYPE], ReminderSoundType.CUSTOM),
        lastMorningTriggeredDate = prefs[Keys.LAST_MORNING_TRIGGERED_DATE] ?: "",
        smartMorningScheduledTriggerAt = prefs[Keys.SMART_MORNING_SCHEDULED_AT] ?: 0L,

        eveningEnabled = prefs[Keys.EVENING_ENABLED] ?: true,
        eveningMode = parseEnum(prefs[Keys.EVENING_MODE], EveningMode.SMART),
        eveningMinutesAfterAsr = prefs[Keys.EVENING_MINUTES_AFTER_ASR] ?: 10,
        eveningMinutesBeforeMaghrib = prefs[Keys.EVENING_MINUTES_BEFORE_MAGHRIB] ?: 15,
        eveningSmartDelayMinutes = prefs[Keys.EVENING_SMART_DELAY_MINUTES] ?: 5,
        eveningSoundType = parseEnum(prefs[Keys.EVENING_SOUND_TYPE], ReminderSoundType.CUSTOM),
        maghribOffsetMinutes = prefs[Keys.MAGHRIB_OFFSET_MINUTES] ?: 0,
        lastEveningTriggeredDate = prefs[Keys.LAST_EVENING_TRIGGERED_DATE] ?: "",
        smartEveningScheduledTriggerAt = prefs[Keys.SMART_EVENING_SCHEDULED_AT] ?: 0L,

        locationAuto = prefs[Keys.LOCATION_AUTO] ?: false,
        latitude = prefs[Keys.LATITUDE] ?: EgyptGovernorates.defaultGovernorate.latitude,
        longitude = prefs[Keys.LONGITUDE] ?: EgyptGovernorates.defaultGovernorate.longitude,
        locationLabel = prefs[Keys.LOCATION_LABEL] ?: EgyptGovernorates.defaultGovernorate.name,

        streakReminderEnabled = prefs[Keys.STREAK_REMINDER_ENABLED] ?: true,
        streakReminderHour = prefs[Keys.STREAK_REMINDER_HOUR] ?: 21,
        streakReminderMinute = prefs[Keys.STREAK_REMINDER_MINUTE] ?: 30,
        streakReminderSoundType = parseEnum(
            prefs[Keys.STREAK_REMINDER_SOUND_TYPE],
            ReminderSoundType.SYSTEM
        ),
        streakMinDaily = prefs[Keys.STREAK_MIN_DAILY] ?: 33,
        streakRestDayOfWeek = prefs[Keys.STREAK_REST_DAY] ?: 5,

        autoBackupTreeUri = prefs[Keys.AUTO_BACKUP_TREE_URI] ?: "",
        lastAutoBackupAt = prefs[Keys.LAST_AUTO_BACKUP_AT] ?: 0L,

        activeSessionDhikrId = prefs[Keys.ACTIVE_SESSION_DHIKR_ID] ?: 0L,
        activeSessionCount = prefs[Keys.ACTIVE_SESSION_COUNT] ?: 0,
        activeSessionStartedAt = prefs[Keys.ACTIVE_SESSION_STARTED_AT] ?: 0L,
        activeSessionDurationMs = prefs[Keys.ACTIVE_SESSION_DURATION_MS] ?: 0L
    )

    suspend fun getSettingsSync(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = mapPreferences(prefs)
            val updated = transform(current)
            prefs[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.HAPTIC_ENABLED] = updated.hapticOnEveryTap || updated.hapticOnTargetReached
            prefs[Keys.HAPTIC_ON_EVERY_TAP] = updated.hapticOnEveryTap
            prefs[Keys.HAPTIC_ON_TARGET_REACHED] = updated.hapticOnTargetReached
            prefs[Keys.TASBEEH_FULLSCREEN] = updated.tasbeehFullscreen
            prefs[Keys.TASBEEH_STEALTH_BLACK_MODE] = updated.tasbeehStealthBlackMode
            prefs[Keys.SOUND_CLICK_ENABLED] = updated.soundClickEnabled
            prefs[Keys.VOLUME_KEY_COUNTING] = updated.volumeKeyCountingEnabled
            prefs[Keys.EDGE_GUARD_ENABLED] = updated.edgeGuardEnabled
            prefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
            prefs[Keys.ACTIVE_DHIKR_ID] = updated.activeDhikrId

            prefs[Keys.MORNING_ENABLED] = updated.morningEnabled
            prefs[Keys.MORNING_MODE] = updated.morningMode.name
            prefs[Keys.MORNING_USE_PRAYER_WINDOW] = updated.morningUsePrayerWindow
            prefs[Keys.MORNING_FIXED_HOUR] = updated.morningFixedHour
            prefs[Keys.MORNING_FIXED_MINUTE] = updated.morningFixedMinute
            prefs[Keys.MORNING_SMART_START_HOUR] = updated.morningSmartStartHour
            prefs[Keys.MORNING_SMART_START_MINUTE] = updated.morningSmartStartMinute
            prefs[Keys.MORNING_SMART_END_HOUR] = updated.morningSmartEndHour
            prefs[Keys.MORNING_SMART_END_MINUTE] = updated.morningSmartEndMinute
            prefs[Keys.MORNING_SMART_DELAY_MINUTES] = updated.morningSmartDelayMinutes
            prefs[Keys.MORNING_SOUND_TYPE] = updated.morningSoundType.name
            prefs[Keys.LAST_MORNING_TRIGGERED_DATE] = updated.lastMorningTriggeredDate
            prefs[Keys.SMART_MORNING_SCHEDULED_AT] = updated.smartMorningScheduledTriggerAt

            prefs[Keys.EVENING_ENABLED] = updated.eveningEnabled
            prefs[Keys.EVENING_MODE] = updated.eveningMode.name
            prefs[Keys.EVENING_MINUTES_AFTER_ASR] = updated.eveningMinutesAfterAsr
            prefs[Keys.EVENING_MINUTES_BEFORE_MAGHRIB] = updated.eveningMinutesBeforeMaghrib
            prefs[Keys.EVENING_SMART_DELAY_MINUTES] = updated.eveningSmartDelayMinutes
            prefs[Keys.EVENING_SOUND_TYPE] = updated.eveningSoundType.name
            prefs[Keys.MAGHRIB_OFFSET_MINUTES] = updated.maghribOffsetMinutes
            prefs[Keys.LAST_EVENING_TRIGGERED_DATE] = updated.lastEveningTriggeredDate
            prefs[Keys.SMART_EVENING_SCHEDULED_AT] = updated.smartEveningScheduledTriggerAt

            prefs[Keys.LOCATION_AUTO] = updated.locationAuto
            prefs[Keys.LATITUDE] = updated.latitude
            prefs[Keys.LONGITUDE] = updated.longitude
            prefs[Keys.LOCATION_LABEL] = updated.locationLabel

            prefs[Keys.STREAK_REMINDER_ENABLED] = updated.streakReminderEnabled
            prefs[Keys.STREAK_REMINDER_HOUR] = updated.streakReminderHour
            prefs[Keys.STREAK_REMINDER_MINUTE] = updated.streakReminderMinute
            prefs[Keys.STREAK_REMINDER_SOUND_TYPE] = updated.streakReminderSoundType.name
            prefs[Keys.STREAK_MIN_DAILY] = updated.streakMinDaily
            prefs[Keys.STREAK_REST_DAY] = updated.streakRestDayOfWeek

            prefs[Keys.AUTO_BACKUP_TREE_URI] = updated.autoBackupTreeUri
            prefs[Keys.LAST_AUTO_BACKUP_AT] = updated.lastAutoBackupAt

            prefs[Keys.ACTIVE_SESSION_DHIKR_ID] = updated.activeSessionDhikrId
            prefs[Keys.ACTIVE_SESSION_COUNT] = updated.activeSessionCount.coerceAtLeast(0)
            prefs[Keys.ACTIVE_SESSION_STARTED_AT] = if (updated.activeSessionCount > 0) updated.activeSessionStartedAt else 0L
            prefs[Keys.ACTIVE_SESSION_DURATION_MS] = if (updated.activeSessionCount > 0) {
                updated.activeSessionDurationMs.coerceAtLeast(0L)
            } else {
                0L
            }
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setActiveDhikrId(id: Long) {
        context.dataStore.edit { it[Keys.ACTIVE_DHIKR_ID] = id }
    }

    suspend fun setLocation(latitude: Double, longitude: Double, label: String) {
        context.dataStore.edit {
            it[Keys.LATITUDE] = latitude
            it[Keys.LONGITUDE] = longitude
            it[Keys.LOCATION_LABEL] = label
        }
    }

    suspend fun setSmartMorningScheduledAt(timestampMillis: Long) {
        context.dataStore.edit { it[Keys.SMART_MORNING_SCHEDULED_AT] = timestampMillis }
    }

    suspend fun setMorningMode(mode: MorningMode) {
        context.dataStore.edit { it[Keys.MORNING_MODE] = mode.name }
    }

    suspend fun setLastMorningTriggeredDate(dateStr: String) {
        context.dataStore.edit { it[Keys.LAST_MORNING_TRIGGERED_DATE] = dateStr }
    }

    suspend fun setSmartEveningScheduledAt(timestampMillis: Long) {
        context.dataStore.edit { it[Keys.SMART_EVENING_SCHEDULED_AT] = timestampMillis }
    }

    suspend fun setEveningMode(mode: EveningMode) {
        context.dataStore.edit { it[Keys.EVENING_MODE] = mode.name }
    }

    suspend fun setLastEveningTriggeredDate(dateStr: String) {
        context.dataStore.edit { it[Keys.LAST_EVENING_TRIGGERED_DATE] = dateStr }
    }

    suspend fun setAutoBackupTreeUri(uri: String) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP_TREE_URI] = uri }
    }

    suspend fun setLastAutoBackupAt(timestampMillis: Long) {
        context.dataStore.edit { it[Keys.LAST_AUTO_BACKUP_AT] = timestampMillis }
    }

    suspend fun setActiveSession(
        dhikrId: Long,
        count: Int,
        startedAt: Long,
        durationMs: Long = 0L
    ) {
        val safeCount = count.coerceAtLeast(0)
        context.dataStore.edit {
            it[Keys.ACTIVE_SESSION_DHIKR_ID] = if (safeCount > 0) dhikrId else 0L
            it[Keys.ACTIVE_SESSION_COUNT] = safeCount
            it[Keys.ACTIVE_SESSION_STARTED_AT] = if (safeCount > 0) startedAt else 0L
            it[Keys.ACTIVE_SESSION_DURATION_MS] = if (safeCount > 0) durationMs.coerceAtLeast(0L) else 0L
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}

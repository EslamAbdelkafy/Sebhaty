package com.tasbeeh.app.data.repository

import androidx.room.withTransaction
import com.tasbeeh.app.data.local.AppDatabase
import com.tasbeeh.app.data.local.DailyStatEntity
import com.tasbeeh.app.data.local.DhikrEntity
import com.tasbeeh.app.data.local.SessionEntity
import com.tasbeeh.app.data.preferences.AppSettings
import com.tasbeeh.app.data.preferences.MorningMode
import com.tasbeeh.app.data.preferences.ReminderSoundType
import com.tasbeeh.app.data.preferences.SettingsDataStore
import com.tasbeeh.app.data.preferences.ThemeMode
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class TasbeehRepository(
    private val database: AppDatabase,
    private val settingsStore: SettingsDataStore
) {
    private val dhikrDao = database.dhikrDao()
    private val sessionDao = database.sessionDao()
    private val dailyStatDao = database.dailyStatDao()

    fun observeAdhkar(): Flow<List<DhikrEntity>> = dhikrDao.observeAll()
    fun observeSessions(): Flow<List<SessionEntity>> = sessionDao.observeAll()
    fun observeDailyStats(): Flow<List<DailyStatEntity>> = dailyStatDao.observeAll()
    fun observeSettings(): Flow<AppSettings> = settingsStore.settingsFlow

    suspend fun getAdhkarSync(): List<DhikrEntity> = dhikrDao.getAllSync()
    suspend fun getSettingsSync(): AppSettings = settingsStore.getSettingsSync()

    suspend fun getTodayTotalSync(dateStr: String): Int {
        return dailyStatDao.getByDate(dateStr)?.totalCount ?: 0
    }

    suspend fun recordCountDelta(dhikrId: Long, delta: Int, dateStr: String = todayDateString()) {
        if (delta <= 0) return
        database.withTransaction {
            dhikrDao.addDelta(dhikrId, delta)
            val existing = dailyStatDao.getByDate(dateStr)
            if (existing == null) {
                dailyStatDao.upsert(DailyStatEntity(dateStr = dateStr, totalCount = delta, sessionsCount = 0))
            } else {
                dailyStatDao.upsert(existing.copy(totalCount = existing.totalCount + delta))
            }
        }
    }

    suspend fun saveSessionIfNonZero(
        dhikrId: Long,
        dhikrText: String,
        count: Int,
        startedAt: Long,
        endedAt: Long = System.currentTimeMillis()
    ) {
        if (count <= 0) return
        val dateStr = Instant.ofEpochMilli(endedAt)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toString()

        database.withTransaction {
            sessionDao.insert(
                SessionEntity(
                    dhikrId = dhikrId,
                    dhikrText = dhikrText,
                    count = count,
                    dateStr = dateStr,
                    startedAt = if (startedAt > 0L) startedAt else endedAt,
                    endedAt = endedAt
                )
            )
            val existing = dailyStatDao.getByDate(dateStr)
            if (existing == null) {
                dailyStatDao.upsert(DailyStatEntity(dateStr = dateStr, totalCount = 0, sessionsCount = 1))
            } else {
                dailyStatDao.upsert(existing.copy(sessionsCount = existing.sessionsCount + 1))
            }
        }
    }

    suspend fun resetDhikrCurrentCount(dhikrId: Long) {
        dhikrDao.resetCurrentCount(dhikrId)
    }

    suspend fun addDhikr(text: String, targetCount: Int): Long {
        val cleanText = text.trim()
        val safeTarget = targetCount.coerceIn(1, 100_000)
        val maxOrder = dhikrDao.getMaxSortOrder()
        return dhikrDao.insert(
            DhikrEntity(
                text = cleanText,
                targetCount = safeTarget,
                currentCount = 0,
                totalCount = 0L,
                sortOrder = maxOrder + 1,
                isDefault = false
            )
        )
    }

    suspend fun updateDhikr(dhikr: DhikrEntity) {
        dhikrDao.update(dhikr.copy(text = dhikr.text.trim(), targetCount = dhikr.targetCount.coerceIn(1, 100_000)))
    }

    suspend fun deleteDhikr(dhikr: DhikrEntity) {
        dhikrDao.delete(dhikr)
    }

    suspend fun updateSortOrders(reordered: List<DhikrEntity>) {
        val updated = reordered.mapIndexed { idx, item -> item.copy(sortOrder = idx) }
        dhikrDao.updateAll(updated)
    }

    suspend fun setActiveDhikrId(id: Long) {
        settingsStore.setActiveDhikrId(id)
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        settingsStore.setOnboardingCompleted(completed)
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsStore.updateSettings(transform)
    }

    suspend fun exportSessionsCsv(): String {
        val sessions = sessionDao.getAllSync()
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault())

        val sb = StringBuilder()
        // UTF-8 BOM for clean Arabic rendering in Excel
        sb.append('\uFEFF')
        sb.appendLine("ID,Dhikr,Count,Date,StartedAt,EndedAt")
        sessions.forEach { s ->
            val escapedText = "\"${s.dhikrText.replace("\"", "\"\"")}\""
            val startFormatted = formatter.format(Instant.ofEpochMilli(s.startedAt))
            val endFormatted = formatter.format(Instant.ofEpochMilli(s.endedAt))
            sb.appendLine("${s.id},$escapedText,${s.count},${s.dateStr},$startFormatted,$endFormatted")
        }
        return sb.toString()
    }

    suspend fun exportBackupJson(): String {
        val adhkar = dhikrDao.getAllSync()
        val sessions = sessionDao.getAllSync()
        val dailyStats = dailyStatDao.getAllSync()
        val settings = settingsStore.getSettingsSync()

        val root = JSONObject().apply {
            put("app", "Sebhaty")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())

            put("adhkar", JSONArray().apply {
                adhkar.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("text", d.text)
                        put("targetCount", d.targetCount)
                        put("currentCount", d.currentCount)
                        put("totalCount", d.totalCount)
                        put("sortOrder", d.sortOrder)
                        put("isDefault", d.isDefault)
                        put("createdAt", d.createdAt)
                    })
                }
            })

            put("sessions", JSONArray().apply {
                sessions.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("dhikrId", s.dhikrId)
                        put("dhikrText", s.dhikrText)
                        put("count", s.count)
                        put("dateStr", s.dateStr)
                        put("startedAt", s.startedAt)
                        put("endedAt", s.endedAt)
                    })
                }
            })

            put("dailyStats", JSONArray().apply {
                dailyStats.forEach { st ->
                    put(JSONObject().apply {
                        put("dateStr", st.dateStr)
                        put("totalCount", st.totalCount)
                        put("sessionsCount", st.sessionsCount)
                    })
                }
            })

            put("settings", JSONObject().apply {
                put("themeMode", settings.themeMode.name)
                put("hapticEnabled", settings.hapticEnabled)
                put("soundClickEnabled", settings.soundClickEnabled)
                put("volumeKeyCountingEnabled", settings.volumeKeyCountingEnabled)
                put("edgeGuardEnabled", settings.edgeGuardEnabled)
                put("keepScreenOn", settings.keepScreenOn)
                put("activeDhikrId", settings.activeDhikrId)
                put("morningEnabled", settings.morningEnabled)
                put("morningMode", settings.morningMode.name)
                put("morningFixedHour", settings.morningFixedHour)
                put("morningFixedMinute", settings.morningFixedMinute)
                put("morningSmartStartHour", settings.morningSmartStartHour)
                put("morningSmartStartMinute", settings.morningSmartStartMinute)
                put("morningSmartEndHour", settings.morningSmartEndHour)
                put("morningSmartEndMinute", settings.morningSmartEndMinute)
                put("morningSmartDelayMinutes", settings.morningSmartDelayMinutes)
                put("morningSoundType", settings.morningSoundType.name)
                put("eveningEnabled", settings.eveningEnabled)
                put("eveningMinutesBeforeMaghrib", settings.eveningMinutesBeforeMaghrib)
                put("eveningSoundType", settings.eveningSoundType.name)
                put("maghribOffsetMinutes", settings.maghribOffsetMinutes)
                put("locationAuto", settings.locationAuto)
                put("latitude", settings.latitude)
                put("longitude", settings.longitude)
                put("locationLabel", settings.locationLabel)
                put("streakReminderEnabled", settings.streakReminderEnabled)
                put("streakReminderHour", settings.streakReminderHour)
                put("streakReminderMinute", settings.streakReminderMinute)
                put("streakReminderSoundType", settings.streakReminderSoundType.name)
                put("streakMinDaily", settings.streakMinDaily)
                put("streakRestDayOfWeek", settings.streakRestDayOfWeek)
            })
        }
        return root.toString(2)
    }

    suspend fun importBackupJson(rawJson: String): Result<Unit> = runCatching {
        val root = JSONObject(rawJson)
        val adhkarArr = root.optJSONArray("adhkar") ?: JSONArray()
        val sessionsArr = root.optJSONArray("sessions") ?: JSONArray()
        val statsArr = root.optJSONArray("dailyStats") ?: JSONArray()
        val settingsObj = root.optJSONObject("settings")

        val adhkarList = buildList {
            for (i in 0 until adhkarArr.length()) {
                val obj = adhkarArr.getJSONObject(i)
                add(
                    DhikrEntity(
                        id = obj.optLong("id", 0L),
                        text = obj.getString("text"),
                        targetCount = obj.optInt("targetCount", 33).coerceAtLeast(1),
                        currentCount = obj.optInt("currentCount", 0).coerceAtLeast(0),
                        totalCount = obj.optLong("totalCount", 0L).coerceAtLeast(0L),
                        sortOrder = obj.optInt("sortOrder", i),
                        isDefault = obj.optBoolean("isDefault", false),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val sessionList = buildList {
            for (i in 0 until sessionsArr.length()) {
                val obj = sessionsArr.getJSONObject(i)
                add(
                    SessionEntity(
                        id = obj.optLong("id", 0L),
                        dhikrId = obj.optLong("dhikrId", 1L),
                        dhikrText = obj.getString("dhikrText"),
                        count = obj.optInt("count", 0).coerceAtLeast(0),
                        dateStr = obj.getString("dateStr"),
                        startedAt = obj.optLong("startedAt", System.currentTimeMillis()),
                        endedAt = obj.optLong("endedAt", System.currentTimeMillis())
                    )
                )
            }
        }

        val statsList = buildList {
            for (i in 0 until statsArr.length()) {
                val obj = statsArr.getJSONObject(i)
                add(
                    DailyStatEntity(
                        dateStr = obj.getString("dateStr"),
                        totalCount = obj.optInt("totalCount", 0).coerceAtLeast(0),
                        sessionsCount = obj.optInt("sessionsCount", 0).coerceAtLeast(0)
                    )
                )
            }
        }

        database.withTransaction {
            if (adhkarList.isNotEmpty()) {
                dhikrDao.deleteAll()
                dhikrDao.insertAll(adhkarList)
            }
            sessionDao.deleteAll()
            if (sessionList.isNotEmpty()) {
                sessionDao.insertAll(sessionList)
            }
            dailyStatDao.deleteAll()
            if (statsList.isNotEmpty()) {
                dailyStatDao.upsertAll(statsList)
            }
        }

        if (settingsObj != null) {
            settingsStore.updateSettings { current ->
                current.copy(
                    themeMode = safeEnum(settingsObj.optString("themeMode"), current.themeMode),
                    hapticEnabled = settingsObj.optBoolean("hapticEnabled", current.hapticEnabled),
                    soundClickEnabled = settingsObj.optBoolean("soundClickEnabled", current.soundClickEnabled),
                    volumeKeyCountingEnabled = settingsObj.optBoolean("volumeKeyCountingEnabled", current.volumeKeyCountingEnabled),
                    edgeGuardEnabled = settingsObj.optBoolean("edgeGuardEnabled", current.edgeGuardEnabled),
                    keepScreenOn = settingsObj.optBoolean("keepScreenOn", current.keepScreenOn),
                    activeDhikrId = settingsObj.optLong("activeDhikrId", current.activeDhikrId),
                    morningEnabled = settingsObj.optBoolean("morningEnabled", current.morningEnabled),
                    morningMode = safeEnum(settingsObj.optString("morningMode"), current.morningMode),
                    morningFixedHour = settingsObj.optInt("morningFixedHour", current.morningFixedHour),
                    morningFixedMinute = settingsObj.optInt("morningFixedMinute", current.morningFixedMinute),
                    morningSmartStartHour = settingsObj.optInt("morningSmartStartHour", current.morningSmartStartHour),
                    morningSmartStartMinute = settingsObj.optInt("morningSmartStartMinute", current.morningSmartStartMinute),
                    morningSmartEndHour = settingsObj.optInt("morningSmartEndHour", current.morningSmartEndHour),
                    morningSmartEndMinute = settingsObj.optInt("morningSmartEndMinute", current.morningSmartEndMinute),
                    morningSmartDelayMinutes = settingsObj.optInt("morningSmartDelayMinutes", current.morningSmartDelayMinutes),
                    morningSoundType = safeEnum(settingsObj.optString("morningSoundType"), current.morningSoundType),
                    eveningEnabled = settingsObj.optBoolean("eveningEnabled", current.eveningEnabled),
                    eveningMinutesBeforeMaghrib = settingsObj.optInt("eveningMinutesBeforeMaghrib", current.eveningMinutesBeforeMaghrib),
                    eveningSoundType = safeEnum(settingsObj.optString("eveningSoundType"), current.eveningSoundType),
                    maghribOffsetMinutes = settingsObj.optInt("maghribOffsetMinutes", current.maghribOffsetMinutes),
                    locationAuto = settingsObj.optBoolean("locationAuto", current.locationAuto),
                    latitude = settingsObj.optDouble("latitude", current.latitude),
                    longitude = settingsObj.optDouble("longitude", current.longitude),
                    locationLabel = settingsObj.optString("locationLabel", current.locationLabel),
                    streakReminderEnabled = settingsObj.optBoolean("streakReminderEnabled", current.streakReminderEnabled),
                    streakReminderHour = settingsObj.optInt("streakReminderHour", current.streakReminderHour),
                    streakReminderMinute = settingsObj.optInt("streakReminderMinute", current.streakReminderMinute),
                    streakReminderSoundType = safeEnum(settingsObj.optString("streakReminderSoundType"), current.streakReminderSoundType),
                    streakMinDaily = settingsObj.optInt("streakMinDaily", current.streakMinDaily),
                    streakRestDayOfWeek = settingsObj.optInt("streakRestDayOfWeek", current.streakRestDayOfWeek)
                )
            }
        }
    }

    private inline fun <reified T : Enum<T>> safeEnum(raw: String, fallback: T): T {
        if (raw.isBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    companion object {
        fun todayDateString(): String = LocalDate.now().toString()
    }
}

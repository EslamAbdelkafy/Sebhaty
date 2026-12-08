package com.tasbeeh.app.data.repository

import androidx.room.withTransaction
import com.tasbeeh.app.data.backup.AutoBackupInfo
import com.tasbeeh.app.data.backup.AutoBackupManager
import com.tasbeeh.app.data.local.AppDatabase
import com.tasbeeh.app.data.local.DailyStatEntity
import com.tasbeeh.app.data.local.DhikrEntity
import com.tasbeeh.app.data.local.SessionEntity
import com.tasbeeh.app.data.preferences.AppSettings
import com.tasbeeh.app.data.preferences.EveningMode
import com.tasbeeh.app.data.preferences.MorningMode
import com.tasbeeh.app.data.preferences.ReminderSoundType
import com.tasbeeh.app.data.preferences.SettingsDataStore
import com.tasbeeh.app.data.preferences.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class TasbeehRepository(
    private val database: AppDatabase,
    private val settingsStore: SettingsDataStore,
    private val autoBackupManager: AutoBackupManager? = null
) {
    private val dhikrDao = database.dhikrDao()
    private val sessionDao = database.sessionDao()
    private val dailyStatDao = database.dailyStatDao()

    val appIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val backupMutex = Mutex()
    private var debouncedBackupJob: Job? = null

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
        scheduleAutoBackup(immediate = false)
    }

    suspend fun saveSessionIfNonZero(
        dhikrId: Long,
        dhikrText: String,
        count: Int,
        startedAt: Long,
        endedAt: Long = System.currentTimeMillis(),
        durationMs: Long = 0L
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
                    endedAt = endedAt,
                    durationMs = durationMs.coerceAtLeast(0L)
                )
            )
            val existing = dailyStatDao.getByDate(dateStr)
            if (existing == null) {
                dailyStatDao.upsert(DailyStatEntity(dateStr = dateStr, totalCount = 0, sessionsCount = 1))
            } else {
                dailyStatDao.upsert(existing.copy(sessionsCount = existing.sessionsCount + 1))
            }
        }
        scheduleAutoBackup(immediate = true)
    }

    suspend fun resetDhikrCurrentCount(dhikrId: Long) {
        dhikrDao.resetCurrentCount(dhikrId)
        scheduleAutoBackup(immediate = true)
    }

    suspend fun addDhikr(text: String, targetCount: Int): Long {
        val cleanText = text.trim()
        val safeTarget = targetCount.coerceIn(1, 100_000)
        val maxOrder = dhikrDao.getMaxSortOrder()
        val id = dhikrDao.insert(
            DhikrEntity(
                text = cleanText,
                targetCount = safeTarget,
                currentCount = 0,
                totalCount = 0L,
                sortOrder = maxOrder + 1,
                isDefault = false
            )
        )
        scheduleAutoBackup(immediate = true)
        return id
    }

    suspend fun updateDhikrTarget(dhikrId: Long, targetCount: Int) {
        dhikrDao.updateTarget(dhikrId, targetCount.coerceIn(1, 100_000))
        scheduleAutoBackup(immediate = true)
    }

    suspend fun updateDhikrTextAndTarget(dhikrId: Long, text: String, targetCount: Int) {
        dhikrDao.updateTextAndTarget(dhikrId, text.trim(), targetCount.coerceIn(1, 100_000))
        scheduleAutoBackup(immediate = true)
    }

    suspend fun updateDhikrTargetAndResetCurrent(dhikrId: Long, targetCount: Int) {
        dhikrDao.updateTargetAndResetCurrent(dhikrId, targetCount.coerceIn(1, 100_000))
        scheduleAutoBackup(immediate = true)
    }

    suspend fun deleteDhikr(dhikr: DhikrEntity) {
        dhikrDao.delete(dhikr)
        scheduleAutoBackup(immediate = true)
    }

    suspend fun updateSortOrders(reordered: List<DhikrEntity>) {
        database.withTransaction {
            reordered.forEachIndexed { idx, item ->
                dhikrDao.updateSortOrder(item.id, idx)
            }
        }
        scheduleAutoBackup(immediate = true)
    }

    suspend fun setActiveDhikrId(id: Long) {
        settingsStore.setActiveDhikrId(id)
        scheduleAutoBackup(immediate = false)
    }

    suspend fun setActiveSession(
        dhikrId: Long,
        count: Int,
        startedAt: Long,
        durationMs: Long = 0L
    ) {
        settingsStore.setActiveSession(dhikrId, count, startedAt, durationMs)
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        settingsStore.setOnboardingCompleted(completed)
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsStore.updateSettings(transform)
        scheduleAutoBackup(immediate = false)
    }

    suspend fun setAutoBackupTreeUri(uri: String): LinkFolderResult {
        if (uri.isBlank()) {
            settingsStore.setAutoBackupTreeUri("")
            return LinkFolderResult(linked = false, existingBackupFound = false)
        }
        val manager = autoBackupManager
        if (manager == null || !manager.hasPersistedSafPermission(uri) || !manager.canAccessSafTree(uri)) {
            return LinkFolderResult(linked = false, existingBackupFound = false)
        }
        settingsStore.setAutoBackupTreeUri(uri)
        if (manager.hasSafBackup(uri)) {
            return LinkFolderResult(linked = true, existingBackupFound = true)
        }
        val saved = performAutoBackupNow()
        return LinkFolderResult(linked = saved, existingBackupFound = false)
    }

    fun scheduleAutoBackup(immediate: Boolean = false) {
        if (autoBackupManager == null) return
        debouncedBackupJob?.cancel()
        debouncedBackupJob = appIoScope.launch {
            if (!immediate) {
                delay(6_000L)
            }
            performAutoBackupNow()
        }
    }

    suspend fun performAutoBackupNow(): Boolean {
        val manager = autoBackupManager ?: return false
        return backupMutex.withLock {
            val json = exportBackupJson(pretty = false)
            val treeUri = settingsStore.getSettingsSync().autoBackupTreeUri
            val result = manager.saveRollingAutoBackup(json, treeUri)
            if (result.internalSaved) {
                settingsStore.setLastAutoBackupAt(System.currentTimeMillis())
            }
            result.fullySucceeded
        }
    }

    suspend fun restoreFromAutoBackup(usePrevious: Boolean = false): Result<Unit> {
        val manager = autoBackupManager ?: return Result.failure(IllegalStateException("Backup manager unavailable"))
        val treeUri = settingsStore.getSettingsSync().autoBackupTreeUri
        val raw = if (usePrevious) {
            manager.readPreviousAutoBackup(treeUri)
        } else {
            manager.readLatestAutoBackup(treeUri)
        } ?: return Result.failure(IllegalStateException("No automatic backup found"))
        return importBackupJson(raw)
    }

    suspend fun getAutoBackupInfo(): AutoBackupInfo {
        val manager = autoBackupManager ?: return AutoBackupInfo()
        val treeUri = settingsStore.getSettingsSync().autoBackupTreeUri
        return manager.getAutoBackupInfo(treeUri)
    }

    suspend fun hasAutoBackup(): Boolean {
        val manager = autoBackupManager ?: return false
        val treeUri = settingsStore.getSettingsSync().autoBackupTreeUri
        return manager.hasInternalBackup() || !manager.readLatestAutoBackup(treeUri).isNullOrBlank()
    }

    suspend fun exportSessionsCsv(): String {
        val sessions = sessionDao.getAllSync()
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault())

        val sb = StringBuilder()
        // UTF-8 BOM for clean Arabic rendering in Excel
        sb.append('\uFEFF')
        sb.appendLine("ID,Dhikr,Count,Date,StartedAt,EndedAt,DurationSeconds")
        sessions.forEach { s ->
            val escapedText = sanitizeCsvCell(s.dhikrText)
            val startFormatted = formatter.format(Instant.ofEpochMilli(s.startedAt))
            val endFormatted = formatter.format(Instant.ofEpochMilli(s.endedAt))
            val durationSec = (s.durationMs / 1000L).coerceAtLeast(0L)
            sb.appendLine("${s.id},$escapedText,${s.count},${s.dateStr},$startFormatted,$endFormatted,$durationSec")
        }
        return sb.toString()
    }

    private fun sanitizeCsvCell(raw: String): String {
        val singleLine = raw
            .replace("\r\n", " ")
            .replace('\r', ' ')
            .replace('\n', ' ')
        val trimmedLeading = singleLine.trimStart()
        val needsFormulaGuard = trimmedLeading.isNotEmpty() &&
            trimmedLeading[0] in charArrayOf('=', '+', '-', '@', '\t')
        val safeValue = if (needsFormulaGuard) "'$singleLine" else singleLine
        return "\"${safeValue.replace("\"", "\"\"")}\""
    }

    suspend fun exportBackupJson(pretty: Boolean = true): String {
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
                        put("durationMs", s.durationMs)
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
                put("onboardingCompleted", settings.onboardingCompleted)
                put("themeMode", settings.themeMode.name)
                put("hapticEnabled", settings.hapticEnabled)
                put("hapticOnEveryTap", settings.hapticOnEveryTap)
                put("hapticOnTargetReached", settings.hapticOnTargetReached)
                put("tasbeehFullscreen", settings.tasbeehFullscreen)
                put("tasbeehStealthBlackMode", settings.tasbeehStealthBlackMode)
                put("soundClickEnabled", settings.soundClickEnabled)
                put("volumeKeyCountingEnabled", settings.volumeKeyCountingEnabled)
                put("edgeGuardEnabled", settings.edgeGuardEnabled)
                put("keepScreenOn", settings.keepScreenOn)
                put("activeDhikrId", settings.activeDhikrId)
                put("morningEnabled", settings.morningEnabled)
                put("morningMode", settings.morningMode.name)
                put("morningUsePrayerWindow", settings.morningUsePrayerWindow)
                put("morningFixedHour", settings.morningFixedHour)
                put("morningFixedMinute", settings.morningFixedMinute)
                put("morningSmartStartHour", settings.morningSmartStartHour)
                put("morningSmartStartMinute", settings.morningSmartStartMinute)
                put("morningSmartEndHour", settings.morningSmartEndHour)
                put("morningSmartEndMinute", settings.morningSmartEndMinute)
                put("morningSmartDelayMinutes", settings.morningSmartDelayMinutes)
                put("morningSoundType", settings.morningSoundType.name)
                put("eveningEnabled", settings.eveningEnabled)
                put("eveningMode", settings.eveningMode.name)
                put("eveningMinutesAfterAsr", settings.eveningMinutesAfterAsr)
                put("eveningMinutesBeforeMaghrib", settings.eveningMinutesBeforeMaghrib)
                put("eveningSmartDelayMinutes", settings.eveningSmartDelayMinutes)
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
                put("autoBackupTreeUri", settings.autoBackupTreeUri)
            })
        }
        return if (pretty) root.toString(2) else root.toString()
    }

    suspend fun importBackupJson(rawJson: String): Result<Unit> = runCatching {
        val root = JSONObject(rawJson)
        val hasAppSignature = root.optString("app") == "Sebhaty"
        val adhkarArr = root.optJSONArray("adhkar")
        require(hasAppSignature || (adhkarArr != null && adhkarArr.length() > 0)) {
            "Invalid Sebhaty backup file"
        }

        val sessionsArr = root.optJSONArray("sessions") ?: JSONArray()
        val statsArr = root.optJSONArray("dailyStats") ?: JSONArray()
        val settingsObj = root.optJSONObject("settings")

        val adhkarList = buildList {
            if (adhkarArr != null) {
                for (i in 0 until adhkarArr.length()) {
                    val obj = adhkarArr.getJSONObject(i)
                    val text = obj.getString("text").trim()
                    if (text.isEmpty()) continue
                    add(
                        DhikrEntity(
                            id = obj.optLong("id", 0L),
                            text = text,
                            targetCount = obj.optInt("targetCount", 33).coerceIn(1, 100_000),
                            currentCount = obj.optInt("currentCount", 0).coerceAtLeast(0),
                            totalCount = obj.optLong("totalCount", 0L).coerceAtLeast(0L),
                            sortOrder = obj.optInt("sortOrder", i),
                            isDefault = obj.optBoolean("isDefault", false),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }

        val sessionList = buildList {
            for (i in 0 until sessionsArr.length()) {
                val obj = sessionsArr.getJSONObject(i)
                val dateStr = obj.getString("dateStr")
                LocalDate.parse(dateStr)
                add(
                    SessionEntity(
                        id = obj.optLong("id", 0L),
                        dhikrId = obj.optLong("dhikrId", 1L),
                        dhikrText = obj.getString("dhikrText"),
                        count = obj.optInt("count", 0).coerceAtLeast(0),
                        dateStr = dateStr,
                        startedAt = obj.optLong("startedAt", System.currentTimeMillis()),
                        endedAt = obj.optLong("endedAt", System.currentTimeMillis()),
                        durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L)
                    )
                )
            }
        }

        val statsList = buildList {
            for (i in 0 until statsArr.length()) {
                val obj = statsArr.getJSONObject(i)
                val dateStr = obj.getString("dateStr")
                LocalDate.parse(dateStr)
                add(
                    DailyStatEntity(
                        dateStr = dateStr,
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
                val legacyHaptic = settingsObj.optBoolean("hapticEnabled", current.hapticEnabled)
                val onEveryTap = settingsObj.optBoolean("hapticOnEveryTap", legacyHaptic)
                val onTarget = settingsObj.optBoolean("hapticOnTargetReached", legacyHaptic)
                val rawLat = settingsObj.optDouble("latitude", current.latitude)
                val rawLon = settingsObj.optDouble("longitude", current.longitude)
                val safeLat = if (rawLat.isFinite()) rawLat.coerceIn(-90.0, 90.0) else current.latitude
                val safeLon = if (rawLon.isFinite()) rawLon.coerceIn(-180.0, 180.0) else current.longitude
                current.copy(
                    onboardingCompleted = settingsObj.optBoolean("onboardingCompleted", current.onboardingCompleted),
                    themeMode = safeEnum(settingsObj.optString("themeMode"), current.themeMode),
                    hapticEnabled = onEveryTap || onTarget,
                    hapticOnEveryTap = onEveryTap,
                    hapticOnTargetReached = onTarget,
                    tasbeehFullscreen = settingsObj.optBoolean("tasbeehFullscreen", current.tasbeehFullscreen),
                    tasbeehStealthBlackMode = settingsObj.optBoolean("tasbeehStealthBlackMode", current.tasbeehStealthBlackMode),
                    soundClickEnabled = settingsObj.optBoolean("soundClickEnabled", current.soundClickEnabled),
                    volumeKeyCountingEnabled = settingsObj.optBoolean("volumeKeyCountingEnabled", current.volumeKeyCountingEnabled),
                    edgeGuardEnabled = settingsObj.optBoolean("edgeGuardEnabled", current.edgeGuardEnabled),
                    keepScreenOn = settingsObj.optBoolean("keepScreenOn", current.keepScreenOn),
                    activeDhikrId = settingsObj.optLong("activeDhikrId", current.activeDhikrId),
                    morningEnabled = settingsObj.optBoolean("morningEnabled", current.morningEnabled),
                    morningMode = safeEnum(settingsObj.optString("morningMode"), current.morningMode),
                    morningUsePrayerWindow = settingsObj.optBoolean("morningUsePrayerWindow", current.morningUsePrayerWindow),
                    morningFixedHour = settingsObj.optInt("morningFixedHour", current.morningFixedHour).coerceIn(0, 23),
                    morningFixedMinute = settingsObj.optInt("morningFixedMinute", current.morningFixedMinute).coerceIn(0, 59),
                    morningSmartStartHour = settingsObj.optInt("morningSmartStartHour", current.morningSmartStartHour).coerceIn(0, 23),
                    morningSmartStartMinute = settingsObj.optInt("morningSmartStartMinute", current.morningSmartStartMinute).coerceIn(0, 59),
                    morningSmartEndHour = settingsObj.optInt("morningSmartEndHour", current.morningSmartEndHour).coerceIn(0, 23),
                    morningSmartEndMinute = settingsObj.optInt("morningSmartEndMinute", current.morningSmartEndMinute).coerceIn(0, 59),
                    morningSmartDelayMinutes = settingsObj.optInt("morningSmartDelayMinutes", current.morningSmartDelayMinutes).coerceIn(1, 60),
                    morningSoundType = safeEnum(settingsObj.optString("morningSoundType"), current.morningSoundType),
                    eveningEnabled = settingsObj.optBoolean("eveningEnabled", current.eveningEnabled),
                    eveningMode = safeEnum(settingsObj.optString("eveningMode"), current.eveningMode),
                    eveningMinutesAfterAsr = settingsObj.optInt("eveningMinutesAfterAsr", current.eveningMinutesAfterAsr).coerceIn(0, 120),
                    eveningMinutesBeforeMaghrib = settingsObj.optInt("eveningMinutesBeforeMaghrib", current.eveningMinutesBeforeMaghrib).coerceIn(0, 120),
                    eveningSmartDelayMinutes = settingsObj.optInt("eveningSmartDelayMinutes", current.eveningSmartDelayMinutes).coerceIn(1, 60),
                    eveningSoundType = safeEnum(settingsObj.optString("eveningSoundType"), current.eveningSoundType),
                    maghribOffsetMinutes = settingsObj.optInt("maghribOffsetMinutes", current.maghribOffsetMinutes).coerceIn(-30, 30),
                    locationAuto = settingsObj.optBoolean("locationAuto", current.locationAuto),
                    latitude = safeLat,
                    longitude = safeLon,
                    locationLabel = settingsObj.optString("locationLabel", current.locationLabel).ifBlank { current.locationLabel },
                    streakReminderEnabled = settingsObj.optBoolean("streakReminderEnabled", current.streakReminderEnabled),
                    streakReminderHour = settingsObj.optInt("streakReminderHour", current.streakReminderHour).coerceIn(0, 23),
                    streakReminderMinute = settingsObj.optInt("streakReminderMinute", current.streakReminderMinute).coerceIn(0, 59),
                    streakReminderSoundType = safeEnum(settingsObj.optString("streakReminderSoundType"), current.streakReminderSoundType),
                    streakMinDaily = settingsObj.optInt("streakMinDaily", current.streakMinDaily).coerceIn(1, 10_000),
                    streakRestDayOfWeek = settingsObj.optInt("streakRestDayOfWeek", current.streakRestDayOfWeek).coerceIn(0, 7),
                    autoBackupTreeUri = run {
                        val importedUri = settingsObj.optString("autoBackupTreeUri", "")
                        when {
                            current.autoBackupTreeUri.isNotBlank() &&
                                autoBackupManager?.hasPersistedSafPermission(current.autoBackupTreeUri) == true ->
                                current.autoBackupTreeUri
                            importedUri.isNotBlank() &&
                                autoBackupManager?.hasPersistedSafPermission(importedUri) == true ->
                                importedUri
                            else -> ""
                        }
                    },
                    activeSessionDhikrId = 0L,
                    activeSessionCount = 0,
                    activeSessionStartedAt = 0L,
                    activeSessionDurationMs = 0L
                )
            }
        }
        performAutoBackupNow()
    }

    private inline fun <reified T : Enum<T>> safeEnum(raw: String, fallback: T): T {
        if (raw.isBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    companion object {
        fun todayDateString(): String = LocalDate.now().toString()
    }
}

data class LinkFolderResult(
    val linked: Boolean,
    val existingBackupFound: Boolean
)

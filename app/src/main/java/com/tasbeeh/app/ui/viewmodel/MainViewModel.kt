package com.tasbeeh.app.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tasbeeh.app.TasbeehApplication
import com.tasbeeh.app.data.backup.AutoBackupInfo
import com.tasbeeh.app.data.local.DailyStatEntity
import com.tasbeeh.app.data.local.DhikrEntity
import com.tasbeeh.app.data.local.SessionEntity
import com.tasbeeh.app.data.preferences.AppSettings
import com.tasbeeh.app.data.preferences.EveningMode
import com.tasbeeh.app.data.preferences.MorningMode
import com.tasbeeh.app.data.preferences.ReminderSoundType
import com.tasbeeh.app.data.preferences.ThemeMode
import com.tasbeeh.app.data.repository.TasbeehRepository
import com.tasbeeh.app.domain.BadgeItem
import com.tasbeeh.app.domain.Governorate
import com.tasbeeh.app.domain.StreakAndBadges
import com.tasbeeh.app.domain.StreakSummary
import com.tasbeeh.app.reminders.LocationHelper
import com.tasbeeh.app.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicBoolean

class MainViewModel(
    private val app: TasbeehApplication,
    private val repository: TasbeehRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.observeSettings()
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val adhkar: StateFlow<List<DhikrEntity>> = repository.observeAdhkar()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sessions: StateFlow<List<SessionEntity>> = repository.observeSessions()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dailyStats: StateFlow<List<DailyStatEntity>> = repository.observeDailyStats()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val pendingLock = Any()
    private val _pendingByDhikr = MutableStateFlow<Map<Long, Int>>(emptyMap())
    private val _inFlightByDhikr = MutableStateFlow<Map<Long, Int>>(emptyMap())
    private val _sessionCount = MutableStateFlow(0)
    private val _sessionStartedAt = MutableStateFlow(0L)
    private val _isTasbeehActive = MutableStateFlow(false)

    private val flushMutex = Mutex()
    private var debouncedFlushJob: Job? = null
    private val isForegroundRescheduling = AtomicBoolean(false)

    val themeMode: StateFlow<ThemeMode> = settings
        .map { it.themeMode }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val isTasbeehImmersive: StateFlow<Boolean> = settings
        .map { it.tasbeehFullscreen || it.tasbeehStealthBlackMode }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val cachedVibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    private val cachedAudioManager: AudioManager? by lazy {
        runCatching { app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
    }

    private val tapVibrationEffect: VibrationEffect by lazy {
        VibrationEffect.createOneShot(18L, 90)
    }

    private val milestoneVibrationEffect: VibrationEffect by lazy {
        VibrationEffect.createWaveform(
            longArrayOf(0L, 55L, 55L, 85L),
            intArrayOf(0, 220, 0, 255),
            -1
        )
    }

    val activeDhikr: StateFlow<DhikrEntity?> = combine(adhkar, settings) { list, prefs ->
        list.firstOrNull { it.id == prefs.activeDhikrId } ?: list.firstOrNull()
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val displayedCount: StateFlow<Int> = combine(
        activeDhikr,
        _pendingByDhikr,
        _inFlightByDhikr
    ) { active, pending, inFlight ->
        if (active == null) 0
        else active.currentCount + (pending[active.id] ?: 0) + (inFlight[active.id] ?: 0)
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val sessionCount: StateFlow<Int> = _sessionCount

    val streakSummary: StateFlow<StreakSummary> = combine(
        dailyStats,
        settings.map { it.streakMinDaily to it.streakRestDayOfWeek }.distinctUntilChanged(),
        _pendingByDhikr,
        _inFlightByDhikr
    ) { stats, (minDaily, restDay), pending, inFlight ->
        val pendingTotal = pending.values.sum() + inFlight.values.sum()
        val today = LocalDate.now()
        val todayStr = today.toString()
        val adjustedStats = if (pendingTotal > 0) {
            val hasToday = stats.any { it.dateStr == todayStr }
            if (hasToday) {
                stats.map {
                    if (it.dateStr == todayStr) it.copy(totalCount = it.totalCount + pendingTotal)
                    else it
                }
            } else {
                stats + DailyStatEntity(dateStr = todayStr, totalCount = pendingTotal, sessionsCount = 0)
            }
        } else {
            stats
        }
        StreakAndBadges.calculateStreak(
            stats = adjustedStats,
            minDaily = minDaily,
            restDayOfWeek = restDay,
            today = today
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, StreakSummary(0, 0, 0, 0L))

    val badges: StateFlow<List<BadgeItem>> = combine(streakSummary, sessions) { summary, sessionList ->
        StreakAndBadges.evaluateBadges(summary, sessionList.size)
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    fun setTasbeehScreenActive(active: Boolean) {
        _isTasbeehActive.value = active
    }

    fun onAppForeground() {
        if (!isForegroundRescheduling.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                LocationHelper.updateLocationIfPermitted(app, app.settingsStore)
                val current = repository.getSettingsSync()
                ReminderScheduler.rescheduleAll(app, current)
            } finally {
                isForegroundRescheduling.set(false)
            }
        }
    }

    fun onTapCount() {
        val currentActive = activeDhikr.value ?: return
        val currentSettings = settings.value

        val totalUnflushedForActive: Int
        val totalPendingAcrossAll: Int
        synchronized(pendingLock) {
            val updated = _pendingByDhikr.value.toMutableMap()
            val nextForActive = (updated[currentActive.id] ?: 0) + 1
            updated[currentActive.id] = nextForActive
            _pendingByDhikr.value = updated
            totalUnflushedForActive = nextForActive + (_inFlightByDhikr.value[currentActive.id] ?: 0)
            totalPendingAcrossAll = updated.values.sum()
        }

        if (_sessionStartedAt.value == 0L) {
            _sessionStartedAt.value = System.currentTimeMillis()
        }
        _sessionCount.update { it + 1 }

        val newCount = currentActive.currentCount + totalUnflushedForActive
        val targetReached = currentActive.targetCount > 0 && newCount % currentActive.targetCount == 0

        triggerFeedback(currentSettings, targetReached)
        scheduleDebouncedFlush(totalPendingAcrossAll)
    }

    fun isVolumeKeyCountingActive(): Boolean {
        return settings.value.volumeKeyCountingEnabled && _isTasbeehActive.value
    }

    fun onVolumeKeyPressed(): Boolean {
        if (!isVolumeKeyCountingActive()) {
            return false
        }
        onTapCount()
        return true
    }

    fun resetCurrentDhikr() {
        val active = activeDhikr.value ?: return
        val capturedSessionCount = _sessionCount.value
        val capturedStart = _sessionStartedAt.value

        viewModelScope.launch {
            flushPendingLocked()
            if (capturedSessionCount > 0) {
                repository.saveSessionIfNonZero(
                    dhikrId = active.id,
                    dhikrText = active.text,
                    count = capturedSessionCount,
                    startedAt = capturedStart
                )
            }
            _sessionCount.value = 0
            _sessionStartedAt.value = 0L
            repository.resetDhikrCurrentCount(active.id)
        }
    }

    fun selectDhikr(dhikr: DhikrEntity) {
        viewModelScope.launch {
            selectDhikrInternal(dhikr)
        }
    }

    private suspend fun selectDhikrInternal(dhikr: DhikrEntity) {
        val previous = activeDhikr.value
        if (previous != null && previous.id == dhikr.id) {
            // نفس الذكر: يكمل العدّ بدون تصفير
            return
        }

        val capturedSessionCount = _sessionCount.value
        val capturedStart = _sessionStartedAt.value

        flushPendingLocked()
        if (previous != null && capturedSessionCount > 0) {
            repository.saveSessionIfNonZero(
                dhikrId = previous.id,
                dhikrText = previous.text,
                count = capturedSessionCount,
                startedAt = capturedStart
            )
        }
        _sessionCount.value = 0
        _sessionStartedAt.value = 0L
        repository.resetDhikrCurrentCount(dhikr.id)
        repository.setActiveDhikrId(dhikr.id)
    }

    fun flushPendingOnlyAsync() {
        debouncedFlushJob?.cancel()
        repository.appIoScope.launch {
            flushPendingLocked()
        }
    }

    fun flushPendingWritesAsync() {
        debouncedFlushJob?.cancel()
        repository.appIoScope.launch {
            flushPendingLocked()
            repository.performAutoBackupNow()
        }
    }

    private fun scheduleDebouncedFlush(totalPending: Int) {
        if (totalPending >= 20) {
            flushPendingOnlyAsync()
            return
        }
        debouncedFlushJob?.cancel()
        debouncedFlushJob = repository.appIoScope.launch {
            delay(600L)
            flushPendingLocked()
        }
    }

    private suspend fun flushPendingLocked() {
        flushMutex.withLock {
            val batch: Map<Long, Int>
            synchronized(pendingLock) {
                batch = _pendingByDhikr.value.filterValues { it > 0 }
                if (batch.isEmpty()) return@withLock
                _pendingByDhikr.value = emptyMap()
                val nextInFlight = _inFlightByDhikr.value.toMutableMap()
                batch.forEach { (id, delta) ->
                    nextInFlight[id] = (nextInFlight[id] ?: 0) + delta
                }
                _inFlightByDhikr.value = nextInFlight
            }

            val currentSnapshot = adhkar.value.associateBy { it.id }
            val expectedTotals = mutableMapOf<Long, Long>()
            try {
                batch.forEach { (dhikrId, delta) ->
                    val prevTotal = currentSnapshot[dhikrId]?.totalCount ?: 0L
                    expectedTotals[dhikrId] = prevTotal + delta
                    repository.recordCountDelta(dhikrId, delta)
                }
                withTimeoutOrNull(300L) {
                    adhkar.first { list ->
                        expectedTotals.all { (id, expectedTotal) ->
                            val item = list.firstOrNull { it.id == id }
                            item == null || item.totalCount >= expectedTotal
                        }
                    }
                }
            } finally {
                synchronized(pendingLock) {
                    val nextInFlight = _inFlightByDhikr.value.toMutableMap()
                    batch.forEach { (id, delta) ->
                        val remaining = (nextInFlight[id] ?: 0) - delta
                        if (remaining > 0) nextInFlight[id] = remaining else nextInFlight.remove(id)
                    }
                    _inFlightByDhikr.value = nextInFlight
                }
            }
        }
    }

    override fun onCleared() {
        flushPendingWritesAsync()
        super.onCleared()
    }

    fun selectDhikrWithTarget(dhikr: DhikrEntity, newTarget: Int) {
        val safeTarget = newTarget.coerceIn(1, 100_000)
        val previous = activeDhikr.value
        val capturedSessionCount = _sessionCount.value
        val capturedStart = _sessionStartedAt.value

        viewModelScope.launch {
            flushPendingLocked()
            if (previous != null && previous.id == dhikr.id) {
                repository.updateDhikrTarget(dhikr.id, safeTarget)
                return@launch
            }
            if (previous != null && capturedSessionCount > 0) {
                repository.saveSessionIfNonZero(
                    dhikrId = previous.id,
                    dhikrText = previous.text,
                    count = capturedSessionCount,
                    startedAt = capturedStart
                )
            }
            _sessionCount.value = 0
            _sessionStartedAt.value = 0L
            repository.updateDhikrTargetAndResetCurrent(dhikr.id, safeTarget)
            repository.setActiveDhikrId(dhikr.id)
        }
    }

    fun updateActiveDhikrTarget(newTarget: Int) {
        val active = activeDhikr.value ?: return
        val safeTarget = newTarget.coerceIn(1, 100_000)
        viewModelScope.launch {
            repository.updateDhikrTarget(active.id, safeTarget)
        }
    }

    private fun triggerFeedback(prefs: AppSettings, isMilestone: Boolean) {
        val shouldVibrateOnMilestone = isMilestone && prefs.hapticOnTargetReached
        val shouldVibrateOnTap = prefs.hapticOnEveryTap
        val shouldPlayClick = prefs.soundClickEnabled
        if (!shouldVibrateOnMilestone && !shouldVibrateOnTap && !shouldPlayClick) return

        viewModelScope.launch(Dispatchers.Default) {
            if (shouldVibrateOnMilestone || shouldVibrateOnTap) {
                runCatching {
                    val effect = if (shouldVibrateOnMilestone) milestoneVibrationEffect else tapVibrationEffect
                    cachedVibrator?.vibrate(effect)
                }
            }
            if (shouldPlayClick) {
                runCatching {
                    cachedAudioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.5f)
                }
                if (isMilestone) {
                    runCatching {
                        val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 50)
                        tg.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
                        try {
                            delay(140L)
                        } finally {
                            runCatching { tg.release() }
                        }
                    }
                }
            }
        }
    }

    // --- Adhkar CRUD ---
    fun addDhikr(text: String, targetCount: Int, selectImmediately: Boolean = true) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val newId = repository.addDhikr(text, targetCount)
            if (selectImmediately) {
                val list = repository.getAdhkarSync()
                list.firstOrNull { it.id == newId }?.let { selectDhikrInternal(it) }
            }
        }
    }

    fun updateDhikr(dhikr: DhikrEntity, newText: String, newTarget: Int) {
        if (newText.isBlank()) return
        viewModelScope.launch {
            repository.updateDhikrTextAndTarget(dhikr.id, newText.trim(), newTarget.coerceIn(1, 100_000))
        }
    }

    fun deleteDhikr(dhikr: DhikrEntity) {
        val currentList = adhkar.value
        if (currentList.size <= 1) return
        viewModelScope.launch {
            if (activeDhikr.value?.id == dhikr.id) {
                val fallback = currentList.firstOrNull { it.id != dhikr.id }
                if (fallback != null) {
                    selectDhikrInternal(fallback)
                }
            } else {
                flushPendingLocked()
            }
            repository.deleteDhikr(dhikr)
        }
    }

    fun moveDhikrUp(index: Int) {
        val list = adhkar.value.toMutableList()
        if (index <= 0 || index >= list.size) return
        val item = list.removeAt(index)
        list.add(index - 1, item)
        viewModelScope.launch { repository.updateSortOrders(list) }
    }

    fun moveDhikrDown(index: Int) {
        val list = adhkar.value.toMutableList()
        if (index < 0 || index >= list.size - 1) return
        val item = list.removeAt(index)
        list.add(index + 1, item)
        viewModelScope.launch { repository.updateSortOrders(list) }
    }

    // --- Onboarding & Settings ---
    fun completeOnboarding() {
        viewModelScope.launch {
            repository.setOnboardingCompleted(true)
            val updated = repository.getSettingsSync()
            ReminderScheduler.rescheduleAll(app, updated)
        }
    }

    private fun updateUiSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
        }
    }

    fun updateSettingsAndReschedule(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
            val updated = repository.getSettingsSync()
            ReminderScheduler.rescheduleAll(app, updated)
        }
    }

    fun setThemeMode(mode: ThemeMode) = updateUiSettings { it.copy(themeMode = mode) }
    fun setHapticEnabled(enabled: Boolean) = updateUiSettings {
        it.copy(
            hapticEnabled = enabled,
            hapticOnEveryTap = enabled,
            hapticOnTargetReached = enabled
        )
    }
    fun setHapticOnEveryTap(enabled: Boolean) = updateUiSettings {
        it.copy(
            hapticOnEveryTap = enabled,
            hapticEnabled = enabled || it.hapticOnTargetReached
        )
    }
    fun setHapticOnTargetReached(enabled: Boolean) = updateUiSettings {
        it.copy(
            hapticOnTargetReached = enabled,
            hapticEnabled = it.hapticOnEveryTap || enabled
        )
    }
    fun setTasbeehFullscreen(enabled: Boolean) = updateUiSettings {
        it.copy(tasbeehFullscreen = enabled)
    }
    fun setTasbeehStealthBlackMode(enabled: Boolean) = updateUiSettings {
        it.copy(tasbeehStealthBlackMode = enabled)
    }
    fun exitStealthBlackMode() = updateUiSettings {
        it.copy(tasbeehStealthBlackMode = false, tasbeehFullscreen = false)
    }
    fun setSoundClickEnabled(enabled: Boolean) = updateUiSettings { it.copy(soundClickEnabled = enabled) }
    fun setVolumeKeyCounting(enabled: Boolean) = updateUiSettings { it.copy(volumeKeyCountingEnabled = enabled) }
    fun setEdgeGuardEnabled(enabled: Boolean) = updateUiSettings { it.copy(edgeGuardEnabled = enabled) }
    fun setKeepScreenOn(enabled: Boolean) = updateUiSettings { it.copy(keepScreenOn = enabled) }

    fun setMorningEnabled(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(
            morningEnabled = enabled,
            smartMorningScheduledTriggerAt = if (!enabled) 0L else it.smartMorningScheduledTriggerAt
        )
    }
    fun setMorningMode(mode: MorningMode) = updateSettingsAndReschedule {
        it.copy(morningMode = mode, smartMorningScheduledTriggerAt = 0L)
    }
    fun setMorningUsePrayerWindow(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(morningUsePrayerWindow = enabled, smartMorningScheduledTriggerAt = 0L)
    }
    fun setMorningFixedTime(hour: Int, minute: Int) = updateSettingsAndReschedule {
        it.copy(morningFixedHour = hour, morningFixedMinute = minute)
    }
    fun setMorningSmartStart(hour: Int, minute: Int) = updateSettingsAndReschedule {
        it.copy(morningSmartStartHour = hour, morningSmartStartMinute = minute, smartMorningScheduledTriggerAt = 0L)
    }
    fun setMorningSmartEnd(hour: Int, minute: Int) = updateSettingsAndReschedule {
        it.copy(morningSmartEndHour = hour, morningSmartEndMinute = minute, smartMorningScheduledTriggerAt = 0L)
    }
    fun setMorningSmartDelay(minutes: Int) = updateSettingsAndReschedule {
        it.copy(morningSmartDelayMinutes = minutes.coerceIn(1, 60))
    }
    fun setMorningSoundType(type: ReminderSoundType) = updateSettingsAndReschedule {
        it.copy(morningSoundType = type)
    }

    fun setEveningEnabled(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(
            eveningEnabled = enabled,
            smartEveningScheduledTriggerAt = if (!enabled) 0L else it.smartEveningScheduledTriggerAt
        )
    }
    fun setEveningMode(mode: EveningMode) = updateSettingsAndReschedule {
        it.copy(eveningMode = mode, smartEveningScheduledTriggerAt = 0L)
    }
    fun setEveningMinutesAfterAsr(minutes: Int) = updateSettingsAndReschedule {
        it.copy(eveningMinutesAfterAsr = minutes.coerceIn(0, 120))
    }
    fun setEveningMinutesBeforeMaghrib(minutes: Int) = updateSettingsAndReschedule {
        it.copy(eveningMinutesBeforeMaghrib = minutes.coerceIn(0, 120))
    }
    fun setEveningSmartDelay(minutes: Int) = updateSettingsAndReschedule {
        it.copy(eveningSmartDelayMinutes = minutes.coerceIn(1, 60))
    }
    fun setMaghribOffset(offsetMinutes: Int) = updateSettingsAndReschedule {
        it.copy(maghribOffsetMinutes = offsetMinutes.coerceIn(-30, 30))
    }
    fun setEveningSoundType(type: ReminderSoundType) = updateSettingsAndReschedule {
        it.copy(eveningSoundType = type)
    }

    fun setGovernorate(gov: Governorate) = updateSettingsAndReschedule {
        it.copy(
            locationAuto = false,
            latitude = gov.latitude,
            longitude = gov.longitude,
            locationLabel = gov.name
        )
    }

    fun setLocationAuto(auto: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(locationAuto = auto) }
            if (auto) {
                LocationHelper.updateLocationIfPermitted(app, app.settingsStore)
            }
            val updated = repository.getSettingsSync()
            ReminderScheduler.rescheduleAll(app, updated)
        }
    }

    fun setStreakReminderEnabled(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(streakReminderEnabled = enabled)
    }
    fun setStreakReminderTime(hour: Int, minute: Int) = updateSettingsAndReschedule {
        it.copy(streakReminderHour = hour, streakReminderMinute = minute)
    }
    fun setStreakReminderSound(type: ReminderSoundType) = updateSettingsAndReschedule {
        it.copy(streakReminderSoundType = type)
    }
    fun setStreakMinDaily(minDaily: Int) = updateSettingsAndReschedule {
        it.copy(streakMinDaily = minDaily.coerceIn(1, 10_000))
    }
    fun setStreakRestDay(dayOfWeek: Int) = updateSettingsAndReschedule {
        it.copy(streakRestDayOfWeek = dayOfWeek)
    }

    // --- Export / Import ---
    suspend fun buildCsvExport(): String {
        flushPendingLocked()
        return repository.exportSessionsCsv()
    }

    suspend fun buildJsonBackup(): String {
        flushPendingLocked()
        return repository.exportBackupJson()
    }

    suspend fun restoreJsonBackup(rawJson: String): Result<Unit> {
        debouncedFlushJob?.cancel()
        val result = repository.importBackupJson(rawJson)
        if (result.isSuccess) {
            synchronized(pendingLock) {
                _pendingByDhikr.value = emptyMap()
                _inFlightByDhikr.value = emptyMap()
            }
            _sessionCount.value = 0
            _sessionStartedAt.value = 0L
            val updated = repository.getSettingsSync()
            ReminderScheduler.rescheduleAll(app, updated)
        }
        return result
    }

    suspend fun triggerAutoBackupNow(): Boolean {
        flushPendingLocked()
        return repository.performAutoBackupNow()
    }

    suspend fun restoreFromAutoBackup(usePrevious: Boolean = false): Result<Unit> {
        debouncedFlushJob?.cancel()
        val result = repository.restoreFromAutoBackup(usePrevious = usePrevious)
        if (result.isSuccess) {
            synchronized(pendingLock) {
                _pendingByDhikr.value = emptyMap()
                _inFlightByDhikr.value = emptyMap()
            }
            _sessionCount.value = 0
            _sessionStartedAt.value = 0L
            val updated = repository.getSettingsSync()
            ReminderScheduler.rescheduleAll(app, updated)
        }
        return result
    }

    suspend fun getAutoBackupInfo(): AutoBackupInfo {
        return repository.getAutoBackupInfo()
    }

    suspend fun linkAutoBackupFolder(uri: Uri?): Boolean {
        if (uri == null) {
            repository.setAutoBackupTreeUri("")
            return false
        }
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, flags)
        }
        flushPendingLocked()
        return repository.setAutoBackupTreeUri(uri.toString())
    }

    companion object {
        fun factory(
            app: TasbeehApplication,
            repository: TasbeehRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(app, repository) as T
            }
        }

        fun formatArabicTime(time: LocalTime): String {
            val hour12 = when {
                time.hour == 0 -> 12
                time.hour > 12 -> time.hour - 12
                else -> time.hour
            }
            val period = if (time.hour < 12) "ص" else "م"
            val minStr = time.minute.toString().padStart(2, '0')
            return "$hour12:$minStr $period"
        }
    }
}

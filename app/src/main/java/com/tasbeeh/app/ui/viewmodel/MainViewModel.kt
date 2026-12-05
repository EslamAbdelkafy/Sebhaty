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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    private val _pendingDelta = MutableStateFlow(0)
    private val _pendingDhikrId = MutableStateFlow<Long?>(null)
    private val _sessionCount = MutableStateFlow(0)
    private val _sessionStartedAt = MutableStateFlow(0L)
    private val _isTasbeehActive = MutableStateFlow(false)

    private val flushMutex = Mutex()
    private var debouncedFlushJob: Job? = null
    private val isForegroundRescheduling = AtomicBoolean(false)

    val activeDhikr: StateFlow<DhikrEntity?> = combine(adhkar, settings) { list, prefs ->
        list.firstOrNull { it.id == prefs.activeDhikrId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val displayedCount: StateFlow<Int> = combine(
        activeDhikr,
        _pendingDelta,
        _pendingDhikrId
    ) { active, delta, pendingId ->
        if (active == null) 0
        else if (pendingId == active.id) active.currentCount + delta
        else active.currentCount
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val sessionCount: StateFlow<Int> = _sessionCount

    val streakSummary: StateFlow<StreakSummary> = combine(
        dailyStats,
        settings,
        _pendingDelta
    ) { stats, prefs, pending ->
        val base = StreakAndBadges.calculateStreak(
            stats = stats,
            minDaily = prefs.streakMinDaily,
            restDayOfWeek = prefs.streakRestDayOfWeek
        )
        base.copy(
            todayTotal = base.todayTotal + pending,
            allTimeTotal = base.allTimeTotal + pending
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, StreakSummary(0, 0, 0, 0L))

    val badges: StateFlow<List<BadgeItem>> = combine(streakSummary, sessions) { summary, sessionList ->
        StreakAndBadges.evaluateBadges(summary, sessionList.size)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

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

        if (_pendingDhikrId.value != null && _pendingDhikrId.value != currentActive.id) {
            flushPendingWritesAsync()
        }
        _pendingDhikrId.value = currentActive.id
        if (_sessionStartedAt.value == 0L) {
            _sessionStartedAt.value = System.currentTimeMillis()
        }
        _pendingDelta.value += 1
        _sessionCount.value += 1

        val newCount = currentActive.currentCount + _pendingDelta.value
        val targetReached = currentActive.targetCount > 0 && newCount % currentActive.targetCount == 0

        triggerFeedback(currentSettings, targetReached)
        scheduleDebouncedFlush()
    }

    fun onVolumeKeyPressed(): Boolean {
        val prefs = settings.value
        if (!prefs.volumeKeyCountingEnabled || !_isTasbeehActive.value) {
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
        val previous = activeDhikr.value
        if (previous != null && previous.id == dhikr.id) {
            // نفس الذكر: يكمل العدّ بدون تصفير
            return
        }

        val capturedSessionCount = _sessionCount.value
        val capturedStart = _sessionStartedAt.value

        viewModelScope.launch {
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
    }

    fun flushPendingWritesAsync() {
        debouncedFlushJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            flushPendingLocked()
            repository.performAutoBackupNow()
        }
    }

    private fun scheduleDebouncedFlush() {
        if (_pendingDelta.value >= 10) {
            flushPendingWritesAsync()
            return
        }
        debouncedFlushJob?.cancel()
        debouncedFlushJob = viewModelScope.launch(Dispatchers.IO) {
            delay(450L)
            flushPendingLocked()
        }
    }

    private suspend fun flushPendingLocked() {
        flushMutex.withLock {
            val delta = _pendingDelta.value
            val dhikrId = _pendingDhikrId.value
            if (delta > 0 && dhikrId != null) {
                _pendingDelta.value = 0
                repository.recordCountDelta(dhikrId, delta)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Flush any remaining counts synchronously on application scope isn't needed if onPause/onStop fired,
        // but keep safety launch on IO.
    }

    fun selectDhikrWithTarget(dhikr: DhikrEntity, newTarget: Int) {
        val safeTarget = newTarget.coerceIn(1, 100_000)
        val previous = activeDhikr.value
        val capturedSessionCount = _sessionCount.value
        val capturedStart = _sessionStartedAt.value

        viewModelScope.launch {
            flushPendingLocked()
            if (previous != null && previous.id == dhikr.id) {
                repository.updateDhikr(dhikr.copy(targetCount = safeTarget))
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
            repository.updateDhikr(dhikr.copy(targetCount = safeTarget, currentCount = 0))
            repository.setActiveDhikrId(dhikr.id)
        }
    }

    fun updateActiveDhikrTarget(newTarget: Int) {
        val active = activeDhikr.value ?: return
        val safeTarget = newTarget.coerceIn(1, 100_000)
        viewModelScope.launch {
            repository.updateDhikr(active.copy(targetCount = safeTarget))
        }
    }

    private fun triggerFeedback(prefs: AppSettings, isMilestone: Boolean) {
        val shouldVibrateOnMilestone = isMilestone && prefs.hapticOnTargetReached
        val shouldVibrateOnTap = prefs.hapticOnEveryTap
        if (shouldVibrateOnMilestone || shouldVibrateOnTap) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (shouldVibrateOnMilestone) {
                    vibrator?.vibrate(
                        VibrationEffect.createWaveform(
                            longArrayOf(0L, 55L, 55L, 85L),
                            intArrayOf(0, 220, 0, 255),
                            -1
                        )
                    )
                } else {
                    vibrator?.vibrate(VibrationEffect.createOneShot(18L, 90))
                }
            }
        }
        if (prefs.soundClickEnabled) {
            runCatching {
                val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                am?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.5f)
            }
            if (isMilestone) {
                runCatching {
                    val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 50)
                    tg.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
                    viewModelScope.launch {
                        delay(120L)
                        tg.release()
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
                list.firstOrNull { it.id == newId }?.let { selectDhikr(it) }
            }
        }
    }

    fun updateDhikr(dhikr: DhikrEntity, newText: String, newTarget: Int) {
        if (newText.isBlank()) return
        viewModelScope.launch {
            repository.updateDhikr(dhikr.copy(text = newText.trim(), targetCount = newTarget.coerceIn(1, 100_000)))
        }
    }

    fun deleteDhikr(dhikr: DhikrEntity) {
        val currentList = adhkar.value
        if (currentList.size <= 1) return
        viewModelScope.launch {
            if (activeDhikr.value?.id == dhikr.id) {
                val fallback = currentList.firstOrNull { it.id != dhikr.id }
                if (fallback != null) {
                    selectDhikr(fallback)
                }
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

    fun updateSettingsAndReschedule(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            repository.updateSettings(transform)
            val updated = repository.getSettingsSync()
            ReminderScheduler.rescheduleAll(app, updated)
        }
    }

    fun setThemeMode(mode: ThemeMode) = updateSettingsAndReschedule { it.copy(themeMode = mode) }
    fun setHapticEnabled(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(
            hapticEnabled = enabled,
            hapticOnEveryTap = enabled,
            hapticOnTargetReached = enabled
        )
    }
    fun setHapticOnEveryTap(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(
            hapticOnEveryTap = enabled,
            hapticEnabled = enabled || it.hapticOnTargetReached
        )
    }
    fun setHapticOnTargetReached(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(
            hapticOnTargetReached = enabled,
            hapticEnabled = it.hapticOnEveryTap || enabled
        )
    }
    fun setTasbeehFullscreen(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(tasbeehFullscreen = enabled)
    }
    fun setTasbeehStealthBlackMode(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(tasbeehStealthBlackMode = enabled)
    }
    fun exitStealthBlackMode() = updateSettingsAndReschedule {
        it.copy(tasbeehStealthBlackMode = false, tasbeehFullscreen = false)
    }
    fun setSoundClickEnabled(enabled: Boolean) = updateSettingsAndReschedule { it.copy(soundClickEnabled = enabled) }
    fun setVolumeKeyCounting(enabled: Boolean) = updateSettingsAndReschedule { it.copy(volumeKeyCountingEnabled = enabled) }
    fun setEdgeGuardEnabled(enabled: Boolean) = updateSettingsAndReschedule { it.copy(edgeGuardEnabled = enabled) }
    fun setKeepScreenOn(enabled: Boolean) = updateSettingsAndReschedule { it.copy(keepScreenOn = enabled) }

    fun setMorningEnabled(enabled: Boolean) = updateSettingsAndReschedule { it.copy(morningEnabled = enabled) }
    fun setMorningMode(mode: MorningMode) = updateSettingsAndReschedule { it.copy(morningMode = mode) }
    fun setMorningUsePrayerWindow(enabled: Boolean) = updateSettingsAndReschedule {
        it.copy(morningUsePrayerWindow = enabled)
    }
    fun setMorningFixedTime(hour: Int, minute: Int) = updateSettingsAndReschedule {
        it.copy(morningFixedHour = hour, morningFixedMinute = minute)
    }
    fun setMorningSmartStart(hour: Int, minute: Int) = updateSettingsAndReschedule {
        it.copy(morningSmartStartHour = hour, morningSmartStartMinute = minute)
    }
    fun setMorningSmartEnd(hour: Int, minute: Int) = updateSettingsAndReschedule {
        it.copy(morningSmartEndHour = hour, morningSmartEndMinute = minute)
    }
    fun setMorningSmartDelay(minutes: Int) = updateSettingsAndReschedule {
        it.copy(morningSmartDelayMinutes = minutes.coerceIn(1, 60))
    }
    fun setMorningSoundType(type: ReminderSoundType) = updateSettingsAndReschedule {
        it.copy(morningSoundType = type)
    }

    fun setEveningEnabled(enabled: Boolean) = updateSettingsAndReschedule { it.copy(eveningEnabled = enabled) }
    fun setEveningMode(mode: EveningMode) = updateSettingsAndReschedule { it.copy(eveningMode = mode) }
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
        val result = repository.importBackupJson(rawJson)
        if (result.isSuccess) {
            _pendingDelta.value = 0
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
        val result = repository.restoreFromAutoBackup(usePrevious = usePrevious)
        if (result.isSuccess) {
            _pendingDelta.value = 0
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

    fun setAutoBackupFolderUri(uri: Uri?) {
        viewModelScope.launch(Dispatchers.IO) {
            if (uri == null) {
                repository.setAutoBackupTreeUri("")
                return@launch
            }
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                app.contentResolver.takePersistableUriPermission(uri, flags)
            }
            flushPendingLocked()
            repository.setAutoBackupTreeUri(uri.toString())
        }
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

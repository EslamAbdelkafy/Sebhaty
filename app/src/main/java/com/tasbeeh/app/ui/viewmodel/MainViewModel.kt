package com.tasbeeh.app.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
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
import com.tasbeeh.app.data.repository.LinkFolderResult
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private data class InFlightDhikrWrite(
    val baseTotal: Long,
    val delta: Int
) {
    fun remainingFor(currentDbTotal: Long): Int {
        val persisted = (currentDbTotal - baseTotal).coerceAtLeast(0L)
        return (delta - persisted.toInt()).coerceAtLeast(0)
    }
}

private data class InFlightDailyWrite(
    val dateStr: String,
    val baseTodayTotal: Int,
    val delta: Int
) {
    fun remainingFor(stats: List<DailyStatEntity>, todayStr: String): Int {
        if (dateStr != todayStr) return 0
        val currentDbToday = stats.firstOrNull { it.dateStr == todayStr }?.totalCount ?: 0
        val persisted = (currentDbToday - baseTodayTotal).coerceAtLeast(0)
        return (delta - persisted).coerceAtLeast(0)
    }
}

class MainViewModel(
    private val app: TasbeehApplication,
    private val repository: TasbeehRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.observeSettings()
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val onboardingCompleted: StateFlow<Boolean?> = repository.observeSettings()
        .map<AppSettings, Boolean?> { it.onboardingCompleted }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val adhkar: StateFlow<List<DhikrEntity>> = repository.observeAdhkar()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sessions: StateFlow<List<SessionEntity>> = repository.observeSessions()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dailyStats: StateFlow<List<DailyStatEntity>> = repository.observeDailyStats()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val pendingLock = Any()
    private val _pendingByDhikr = MutableStateFlow<Map<Long, Int>>(emptyMap())
    private val _inFlightByDhikr = MutableStateFlow<Map<Long, InFlightDhikrWrite>>(emptyMap())
    private val _inFlightDaily = MutableStateFlow<InFlightDailyWrite?>(null)
    private val _sessionDhikrId = MutableStateFlow(0L)
    private val _sessionCount = MutableStateFlow(0)
    private val _sessionStartedAt = MutableStateFlow(0L)
    private val _sessionDurationMs = MutableStateFlow(0L)
    private val _isSessionTimerRunning = MutableStateFlow(false)
    private var sessionAccumulatedMs: Long = 0L
    private var sessionRunningSinceElapsedMs: Long = 0L
    private var sessionLastTapElapsedMs: Long = 0L
    private var sessionTimerJob: Job? = null
    private val _isTasbeehActive = MutableStateFlow(false)

    private val flushMutex = Mutex()
    private var debouncedFlushJob: Job? = null
    private val isForegroundRescheduling = AtomicBoolean(false)

    private val toneLock = Any()
    private var clickToneGenerator: ToneGenerator? = null
    private var milestoneToneGenerator: ToneGenerator? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = repository.getSettingsSync()
            if (saved.activeSessionCount > 0 && saved.activeSessionDhikrId > 0L) {
                synchronized(pendingLock) {
                    val currentCount = _sessionCount.value
                    val currentDhikr = _sessionDhikrId.value
                    val savedDuration = saved.activeSessionDurationMs.coerceAtLeast(0L)
                    if (currentCount == 0) {
                        _sessionDhikrId.value = saved.activeSessionDhikrId
                        _sessionCount.value = saved.activeSessionCount
                        _sessionStartedAt.value = saved.activeSessionStartedAt
                        sessionAccumulatedMs = savedDuration
                        _sessionDurationMs.value = savedDuration
                    } else if (currentDhikr == saved.activeSessionDhikrId) {
                        _sessionCount.value = currentCount + saved.activeSessionCount
                        if (saved.activeSessionStartedAt > 0L &&
                            (_sessionStartedAt.value == 0L || saved.activeSessionStartedAt < _sessionStartedAt.value)
                        ) {
                            _sessionStartedAt.value = saved.activeSessionStartedAt
                        }
                        sessionAccumulatedMs += savedDuration
                        _sessionDurationMs.value = computeCurrentSessionDurationLocked(SystemClock.elapsedRealtime())
                    }
                }
            }
        }
    }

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
        if (active == null) {
            0
        } else {
            val pendingForActive = pending[active.id] ?: 0
            val inFlightRemaining = inFlight[active.id]?.remainingFor(active.totalCount) ?: 0
            active.currentCount + pendingForActive + inFlightRemaining
        }
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val sessionCount: StateFlow<Int> = _sessionCount
    val sessionDurationMs: StateFlow<Long> = _sessionDurationMs
    val isSessionTimerRunning: StateFlow<Boolean> = _isSessionTimerRunning

    val streakSummary: StateFlow<StreakSummary> = combine(
        dailyStats,
        settings.map { it.streakMinDaily to it.streakRestDayOfWeek }.distinctUntilChanged(),
        _pendingByDhikr,
        _inFlightDaily
    ) { stats, (minDaily, restDay), pending, inFlightDaily ->
        val today = LocalDate.now()
        val todayStr = today.toString()
        val inFlightRemaining = inFlightDaily?.remainingFor(stats, todayStr) ?: 0
        val pendingTotal = pending.values.sum() + inFlightRemaining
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
        if (!active) {
            pauseSessionTimer(persist = true)
        }
    }

    private fun computeCurrentSessionDurationLocked(nowElapsed: Long): Long {
        val runningDelta = if (sessionRunningSinceElapsedMs > 0L) {
            (nowElapsed - sessionRunningSinceElapsedMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return sessionAccumulatedMs + runningDelta
    }

    private fun pauseSessionTimerLocked(nowElapsed: Long, capToLastTap: Boolean = true): Long {
        if (sessionRunningSinceElapsedMs > 0L) {
            val activeEnd = if (capToLastTap && sessionLastTapElapsedMs > 0L) {
                minOf(nowElapsed, sessionLastTapElapsedMs + 1_000L)
                    .coerceAtLeast(sessionRunningSinceElapsedMs)
            } else {
                nowElapsed
            }
            sessionAccumulatedMs += (activeEnd - sessionRunningSinceElapsedMs).coerceAtLeast(0L)
            sessionRunningSinceElapsedMs = 0L
            _isSessionTimerRunning.value = false
            _sessionDurationMs.value = sessionAccumulatedMs
        }
        return sessionAccumulatedMs
    }

    private fun resetSessionTimerLocked() {
        sessionAccumulatedMs = 0L
        sessionRunningSinceElapsedMs = 0L
        sessionLastTapElapsedMs = 0L
        _sessionDurationMs.value = 0L
        _isSessionTimerRunning.value = false
    }

    fun pauseSessionTimer(persist: Boolean = true) {
        val dhikrSnapshot: Long
        val countSnapshot: Int
        val startSnapshot: Long
        val durationSnapshot: Long
        val wasRunning: Boolean
        synchronized(pendingLock) {
            wasRunning = sessionRunningSinceElapsedMs > 0L
            durationSnapshot = pauseSessionTimerLocked(SystemClock.elapsedRealtime(), capToLastTap = true)
            dhikrSnapshot = _sessionDhikrId.value
            countSnapshot = _sessionCount.value
            startSnapshot = _sessionStartedAt.value
        }
        sessionTimerJob?.cancel()
        sessionTimerJob = null
        if (persist && wasRunning && countSnapshot > 0 && dhikrSnapshot > 0L) {
            repository.appIoScope.launch {
                repository.setActiveSession(
                    dhikrId = dhikrSnapshot,
                    count = countSnapshot,
                    startedAt = startSnapshot,
                    durationMs = durationSnapshot
                )
            }
        }
    }

    private fun ensureSessionTimerRunning() {
        if (sessionTimerJob?.isActive == true) return
        sessionTimerJob = viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                delay(SESSION_TIMER_TICK_MS)
                val nowElapsed = SystemClock.elapsedRealtime()
                var timedOutToPersist: Triple<Long, Int, Pair<Long, Long>>? = null
                var shouldStop = false
                synchronized(pendingLock) {
                    if (sessionRunningSinceElapsedMs == 0L) {
                        shouldStop = true
                    } else if (nowElapsed - sessionLastTapElapsedMs >= SESSION_IDLE_TIMEOUT_MS) {
                        val finalDuration = pauseSessionTimerLocked(nowElapsed, capToLastTap = true)
                        if (_sessionCount.value > 0 && _sessionDhikrId.value > 0L) {
                            timedOutToPersist = Triple(
                                _sessionDhikrId.value,
                                _sessionCount.value,
                                _sessionStartedAt.value to finalDuration
                            )
                        }
                        shouldStop = true
                    } else {
                        _sessionDurationMs.value = computeCurrentSessionDurationLocked(nowElapsed)
                    }
                }
                if (timedOutToPersist != null) {
                    val (dhikrId, count, startAndDuration) = timedOutToPersist!!
                    repository.appIoScope.launch {
                        repository.setActiveSession(
                            dhikrId = dhikrId,
                            count = count,
                            startedAt = startAndDuration.first,
                            durationMs = startAndDuration.second
                        )
                    }
                }
                if (shouldStop) break
            }
        }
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
            val nowElapsed = SystemClock.elapsedRealtime()
            val updated = _pendingByDhikr.value.toMutableMap()
            val nextForActive = (updated[currentActive.id] ?: 0) + 1
            updated[currentActive.id] = nextForActive
            _pendingByDhikr.value = updated

            val inFlightRemaining = _inFlightByDhikr.value[currentActive.id]
                ?.remainingFor(currentActive.totalCount) ?: 0
            totalUnflushedForActive = nextForActive + inFlightRemaining
            totalPendingAcrossAll = updated.values.sum()

            if (_sessionDhikrId.value != currentActive.id) {
                _sessionDhikrId.value = currentActive.id
                _sessionCount.value = 1
                _sessionStartedAt.value = System.currentTimeMillis()
                sessionAccumulatedMs = 0L
                sessionRunningSinceElapsedMs = nowElapsed
                sessionLastTapElapsedMs = nowElapsed
                _sessionDurationMs.value = 0L
                _isSessionTimerRunning.value = true
            } else {
                if (_sessionStartedAt.value == 0L) {
                    _sessionStartedAt.value = System.currentTimeMillis()
                }
                _sessionCount.value = _sessionCount.value + 1
                sessionLastTapElapsedMs = nowElapsed
                if (sessionRunningSinceElapsedMs == 0L) {
                    sessionRunningSinceElapsedMs = nowElapsed
                    _isSessionTimerRunning.value = true
                }
                _sessionDurationMs.value = computeCurrentSessionDurationLocked(nowElapsed)
            }
        }

        ensureSessionTimerRunning()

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

        viewModelScope.launch {
            flushPendingLocked()
            val freshActive = repository.getAdhkarSync().firstOrNull { it.id == active.id } ?: active
            val capturedSessionCount: Int
            val capturedStart: Long
            val capturedDhikrId: Long
            val capturedDurationMs: Long
            synchronized(pendingLock) {
                capturedDurationMs = pauseSessionTimerLocked(SystemClock.elapsedRealtime(), capToLastTap = true)
                capturedSessionCount = _sessionCount.value
                capturedStart = _sessionStartedAt.value
                capturedDhikrId = _sessionDhikrId.value
                _sessionCount.value = 0
                _sessionStartedAt.value = 0L
                _sessionDhikrId.value = freshActive.id
                resetSessionTimerLocked()
            }
            sessionTimerJob?.cancel()
            sessionTimerJob = null
            val countToSave = when {
                capturedSessionCount > 0 && (capturedDhikrId == 0L || capturedDhikrId == freshActive.id) ->
                    capturedSessionCount
                freshActive.currentCount > 0 -> freshActive.currentCount
                else -> 0
            }
            if (countToSave > 0) {
                repository.saveSessionIfNonZero(
                    dhikrId = freshActive.id,
                    dhikrText = freshActive.text,
                    count = countToSave,
                    startedAt = capturedStart,
                    durationMs = capturedDurationMs
                )
            }
            repository.setActiveSession(freshActive.id, 0, 0L, 0L)
            repository.resetDhikrCurrentCount(freshActive.id)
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

        flushPendingLocked()
        val capturedSessionCount: Int
        val capturedStart: Long
        val capturedDhikrId: Long
        val capturedDurationMs: Long
        synchronized(pendingLock) {
            capturedDurationMs = pauseSessionTimerLocked(SystemClock.elapsedRealtime(), capToLastTap = true)
            capturedSessionCount = _sessionCount.value
            capturedStart = _sessionStartedAt.value
            capturedDhikrId = _sessionDhikrId.value
        }
        sessionTimerJob?.cancel()
        sessionTimerJob = null

        if (previous != null) {
            val freshPrevious = repository.getAdhkarSync().firstOrNull { it.id == previous.id } ?: previous
            val countToSave = when {
                capturedSessionCount > 0 && (capturedDhikrId == 0L || capturedDhikrId == freshPrevious.id) ->
                    capturedSessionCount
                freshPrevious.currentCount > 0 -> freshPrevious.currentCount
                else -> 0
            }
            if (countToSave > 0) {
                repository.saveSessionIfNonZero(
                    dhikrId = freshPrevious.id,
                    dhikrText = freshPrevious.text,
                    count = countToSave,
                    startedAt = capturedStart,
                    durationMs = capturedDurationMs
                )
            }
            if (freshPrevious.currentCount > 0) {
                repository.resetDhikrCurrentCount(freshPrevious.id)
            }
        }

        // عند التبديل إلى ذكر جديد يبدأ العداد والجلسة والتايمر من الصفر مع الحفاظ على إجمالي التسبيحات وسجل الجلسات
        repository.resetDhikrCurrentCount(dhikr.id)
        synchronized(pendingLock) {
            _sessionDhikrId.value = dhikr.id
            _sessionCount.value = 0
            _sessionStartedAt.value = 0L
            resetSessionTimerLocked()
        }
        repository.setActiveSession(dhikr.id, 0, 0L, 0L)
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
            val dateStr = TasbeehRepository.todayDateString()
            val dbAdhkarBefore = repository.getAdhkarSync().associateBy { it.id }
            val dbTodayTotalBefore = repository.getTodayTotalSync(dateStr)

            val batch: Map<Long, Int>
            val sessionDhikrSnapshot: Long
            val sessionCountSnapshot: Int
            val sessionStartSnapshot: Long
            val sessionDurationSnapshot: Long
            synchronized(pendingLock) {
                batch = _pendingByDhikr.value.filterValues { it > 0 }
                sessionDhikrSnapshot = _sessionDhikrId.value
                sessionCountSnapshot = _sessionCount.value
                sessionStartSnapshot = _sessionStartedAt.value
                sessionDurationSnapshot = computeCurrentSessionDurationLocked(SystemClock.elapsedRealtime())

                if (batch.isNotEmpty()) {
                    _pendingByDhikr.value = emptyMap()
                    val nextInFlight = batch.mapValues { (id, delta) ->
                        val baseTotal = dbAdhkarBefore[id]?.totalCount ?: 0L
                        InFlightDhikrWrite(baseTotal = baseTotal, delta = delta)
                    }
                    _inFlightByDhikr.value = nextInFlight
                    val totalDelta = batch.values.sum()
                    _inFlightDaily.value = InFlightDailyWrite(
                        dateStr = dateStr,
                        baseTodayTotal = dbTodayTotalBefore,
                        delta = totalDelta
                    )
                }
            }

            if (batch.isEmpty()) {
                return@withLock
            }

            val expectedTotals = batch.mapValues { (dhikrId, delta) ->
                (dbAdhkarBefore[dhikrId]?.totalCount ?: 0L) + delta
            }
            val expectedTodayTotal = dbTodayTotalBefore + batch.values.sum()

            try {
                batch.forEach { (dhikrId, delta) ->
                    repository.recordCountDelta(dhikrId, delta, dateStr)
                }
                repository.setActiveSession(
                    dhikrId = sessionDhikrSnapshot,
                    count = sessionCountSnapshot,
                    startedAt = sessionStartSnapshot,
                    durationMs = sessionDurationSnapshot
                )
                withTimeoutOrNull(450L) {
                    adhkar.first { list ->
                        expectedTotals.all { (id, expectedTotal) ->
                            val item = list.firstOrNull { it.id == id }
                            item == null || item.totalCount >= expectedTotal
                        }
                    }
                }
                withTimeoutOrNull(450L) {
                    dailyStats.first { stats ->
                        val todayStat = stats.firstOrNull { it.dateStr == dateStr }
                        todayStat != null && todayStat.totalCount >= expectedTodayTotal
                    }
                }
            } finally {
                synchronized(pendingLock) {
                    _inFlightByDhikr.value = emptyMap()
                    _inFlightDaily.value = null
                }
            }
        }
    }

    override fun onCleared() {
        pauseSessionTimer(persist = true)
        flushPendingWritesAsync()
        synchronized(toneLock) {
            runCatching { clickToneGenerator?.release() }
            runCatching { milestoneToneGenerator?.release() }
            clickToneGenerator = null
            milestoneToneGenerator = null
        }
        super.onCleared()
    }

    fun selectDhikrWithTarget(dhikr: DhikrEntity, newTarget: Int) {
        val safeTarget = newTarget.coerceIn(1, 100_000)
        val previous = activeDhikr.value

        viewModelScope.launch {
            flushPendingLocked()
            if (previous != null && previous.id == dhikr.id) {
                repository.updateDhikrTarget(dhikr.id, safeTarget)
                return@launch
            }

            val capturedSessionCount: Int
            val capturedStart: Long
            val capturedDhikrId: Long
            val capturedDurationMs: Long
            synchronized(pendingLock) {
                capturedDurationMs = pauseSessionTimerLocked(SystemClock.elapsedRealtime(), capToLastTap = true)
                capturedSessionCount = _sessionCount.value
                capturedStart = _sessionStartedAt.value
                capturedDhikrId = _sessionDhikrId.value
            }
            sessionTimerJob?.cancel()
            sessionTimerJob = null

            if (previous != null) {
                val freshPrevious = repository.getAdhkarSync().firstOrNull { it.id == previous.id } ?: previous
                val countToSave = when {
                    capturedSessionCount > 0 && (capturedDhikrId == 0L || capturedDhikrId == freshPrevious.id) ->
                        capturedSessionCount
                    freshPrevious.currentCount > 0 -> freshPrevious.currentCount
                    else -> 0
                }
                if (countToSave > 0) {
                    repository.saveSessionIfNonZero(
                        dhikrId = freshPrevious.id,
                        dhikrText = freshPrevious.text,
                        count = countToSave,
                        startedAt = capturedStart,
                        durationMs = capturedDurationMs
                    )
                }
                if (freshPrevious.currentCount > 0) {
                    repository.resetDhikrCurrentCount(freshPrevious.id)
                }
            }

            // تحديث الهدف للذكر الجديد وتصفير عدّاده وتايمر الجلسة ليبدأ من الصفر مع الحفاظ على الإجمالي
            repository.updateDhikrTargetAndResetCurrent(dhikr.id, safeTarget)
            synchronized(pendingLock) {
                _sessionDhikrId.value = dhikr.id
                _sessionCount.value = 0
                _sessionStartedAt.value = 0L
                resetSessionTimerLocked()
            }
            repository.setActiveSession(dhikr.id, 0, 0L, 0L)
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
                val touchSoundsEnabled = runCatching {
                    Settings.System.getInt(
                        app.contentResolver,
                        Settings.System.SOUND_EFFECTS_ENABLED,
                        1
                    ) != 0
                }.getOrDefault(false)

                if (touchSoundsEnabled) {
                    runCatching {
                        cachedAudioManager?.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.5f)
                    }
                } else if (cachedAudioManager?.ringerMode != AudioManager.RINGER_MODE_SILENT) {
                    // بديل خفيف لصوت النقرة عندما تكون "أصوات اللمس" مغلقة في إعدادات النظام
                    playClickFallbackTone()
                }

                if (isMilestone && cachedAudioManager?.ringerMode != AudioManager.RINGER_MODE_SILENT) {
                    playMilestoneTone()
                }
            }
        }
    }

    private fun playClickFallbackTone() {
        synchronized(toneLock) {
            runCatching {
                val tg = clickToneGenerator ?: ToneGenerator(AudioManager.STREAM_MUSIC, 35).also {
                    clickToneGenerator = it
                }
                tg.startTone(ToneGenerator.TONE_PROP_ACK, 22)
            }
        }
    }

    private fun playMilestoneTone() {
        synchronized(toneLock) {
            runCatching {
                val tg = milestoneToneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55).also {
                    milestoneToneGenerator = it
                }
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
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
    fun exitStealthBlackModeIfActive() {
        if (settings.value.tasbeehStealthBlackMode) {
            exitStealthBlackMode()
        }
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
    fun setMorningSmartDelay(minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 60)
        viewModelScope.launch {
            val before = repository.getSettingsSync()
            val nowMillis = System.currentTimeMillis()
            val hadFutureSmart = before.morningEnabled &&
                before.morningMode == MorningMode.SMART &&
                before.smartMorningScheduledTriggerAt > nowMillis

            repository.updateSettings {
                it.copy(
                    morningSmartDelayMinutes = safeMinutes,
                    smartMorningScheduledTriggerAt = if (hadFutureSmart) 0L else it.smartMorningScheduledTriggerAt
                )
            }
            var updated = repository.getSettingsSync()
            if (hadFutureSmart) {
                val newTriggerAt = ReminderScheduler.scheduleSmartMorningDelay(
                    context = app,
                    settings = updated,
                    delayMinutes = safeMinutes
                )
                repository.updateSettings { it.copy(smartMorningScheduledTriggerAt = newTriggerAt) }
                updated = repository.getSettingsSync()
            }
            ReminderScheduler.rescheduleAll(app, updated)
        }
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
    fun setEveningSmartDelay(minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 60)
        viewModelScope.launch {
            val before = repository.getSettingsSync()
            val nowMillis = System.currentTimeMillis()
            val hadFutureSmart = before.eveningEnabled &&
                before.eveningMode == EveningMode.SMART &&
                before.smartEveningScheduledTriggerAt > nowMillis

            repository.updateSettings {
                it.copy(
                    eveningSmartDelayMinutes = safeMinutes,
                    smartEveningScheduledTriggerAt = if (hadFutureSmart) 0L else it.smartEveningScheduledTriggerAt
                )
            }
            var updated = repository.getSettingsSync()
            if (hadFutureSmart) {
                val newTriggerAt = ReminderScheduler.scheduleSmartEveningDelay(
                    context = app,
                    settings = updated,
                    delayMinutes = safeMinutes
                )
                repository.updateSettings { it.copy(smartEveningScheduledTriggerAt = newTriggerAt) }
                updated = repository.getSettingsSync()
            }
            ReminderScheduler.rescheduleAll(app, updated)
        }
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
            sessionTimerJob?.cancel()
            sessionTimerJob = null
            synchronized(pendingLock) {
                _pendingByDhikr.value = emptyMap()
                _inFlightByDhikr.value = emptyMap()
                _inFlightDaily.value = null
                _sessionDhikrId.value = 0L
                _sessionCount.value = 0
                _sessionStartedAt.value = 0L
                resetSessionTimerLocked()
            }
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
            sessionTimerJob?.cancel()
            sessionTimerJob = null
            synchronized(pendingLock) {
                _pendingByDhikr.value = emptyMap()
                _inFlightByDhikr.value = emptyMap()
                _inFlightDaily.value = null
                _sessionDhikrId.value = 0L
                _sessionCount.value = 0
                _sessionStartedAt.value = 0L
                resetSessionTimerLocked()
            }
            val updated = repository.getSettingsSync()
            ReminderScheduler.rescheduleAll(app, updated)
        }
        return result
    }

    suspend fun getAutoBackupInfo(): AutoBackupInfo {
        return repository.getAutoBackupInfo()
    }

    suspend fun linkAutoBackupFolder(uri: Uri?): LinkFolderResult {
        if (uri == null) {
            return repository.setAutoBackupTreeUri("")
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
        private const val SESSION_IDLE_TIMEOUT_MS = 8_000L
        private const val SESSION_TIMER_TICK_MS = 500L

        fun factory(
            app: TasbeehApplication,
            repository: TasbeehRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(app, repository) as T
            }
        }

        fun formatSessionDuration(durationMs: Long): String {
            val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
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

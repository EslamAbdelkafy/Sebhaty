package com.tasbeeh.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tasbeeh.app.R
import com.tasbeeh.app.data.preferences.AppSettings
import com.tasbeeh.app.data.preferences.EveningMode
import com.tasbeeh.app.data.preferences.MorningMode
import com.tasbeeh.app.data.preferences.ReminderSoundType
import com.tasbeeh.app.data.preferences.ThemeMode
import com.tasbeeh.app.domain.EgyptGovernorates
import com.tasbeeh.app.domain.StreakAndBadges
import com.tasbeeh.app.domain.SunsetCalculator
import com.tasbeeh.app.reminders.ReminderScheduler
import com.tasbeeh.app.ui.theme.SebhatyDesign
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

private enum class ActiveTimeDialog {
    MORNING_FIXED,
    MORNING_SMART_START,
    MORNING_SMART_END,
    STREAK_TIME
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val extColors = SebhatyDesign.colors

    var activeTimeDialog by remember { mutableStateOf<ActiveTimeDialog?>(null) }
    var showGovernorateDialog by remember { mutableStateOf(false) }
    var showRestDayDialog by remember { mutableStateOf(false) }
    var activePreviewTag by remember { mutableStateOf<String?>(null) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopSoundPreview() {
        runCatching {
            previewPlayer?.stop()
        }
        runCatching {
            previewPlayer?.release()
        }
        previewPlayer = null
        activePreviewTag = null
    }

    fun toggleSoundPreview(tag: String, soundType: ReminderSoundType, customRawRes: Int?) {
        if (activePreviewTag == tag) {
            stopSoundPreview()
            return
        }
        stopSoundPreview()
        if (soundType == ReminderSoundType.SILENT) return

        val uri = when (soundType) {
            ReminderSoundType.CUSTOM -> {
                val resolvedResId = if (customRawRes != null && customRawRes != 0) {
                    customRawRes
                } else {
                    context.resources.getIdentifier("adhkar_tone", "raw", context.packageName)
                }
                if (resolvedResId != 0) {
                    Uri.parse("android.resource://${context.packageName}/$resolvedResId")
                } else {
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                }
            }
            ReminderSoundType.SYSTEM ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ReminderSoundType.SILENT -> return
        } ?: return

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                setOnCompletionListener {
                    stopSoundPreview()
                }
                prepare()
                start()
            }
            previewPlayer = mp
            activePreviewTag = tag
        }.onFailure {
            stopSoundPreview()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopSoundPreview()
        }
    }

    var notificationsAllowed by remember {
        mutableStateOf(hasNotificationPermission(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsAllowed = granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun requestNotificationsIfNeeded() {
        if (!notificationsAllowed) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                openAppNotificationSettings(context)
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setLocationAuto(true)
        }
    }

    val today = LocalDate.now()
    val prayerTimesToday = remember(
        today,
        settings.latitude,
        settings.longitude,
        settings.maghribOffsetMinutes
    ) {
        SunsetCalculator.calculatePrayerTimes(
            latitude = settings.latitude,
            longitude = settings.longitude,
            date = today,
            zoneId = ZoneId.systemDefault(),
            maghribOffsetMinutes = settings.maghribOffsetMinutes
        )
    }
    var canExactAlarms by remember {
        mutableStateOf(ReminderScheduler.canScheduleExactAlarms(context))
    }
    var ignoringBattery by remember {
        mutableStateOf(ReminderScheduler.isIgnoringBatteryOptimizations(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsAllowed = hasNotificationPermission(context)
                canExactAlarms = ReminderScheduler.canScheduleExactAlarms(context)
                ignoringBattery = ReminderScheduler.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "الإعدادات",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "تخصيص تجربة التسبيح والمظهر ومواعيد التذكير",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // المظهر وتجربة التسبيح
        item {
            SettingsCard(
                title = "التسبيح والمظهر",
                subtitle = "تخصيص الألوان واللمس والاهتزاز",
                icon = Icons.Rounded.Palette,
                iconBg = MaterialTheme.colorScheme.primaryContainer,
                iconTint = MaterialTheme.colorScheme.primary
            ) {
                Text(
                    text = "المظهر",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.labelAr) },
                            shape = CircleShape
                        )
                    }
                }
                HorizontalDivider(color = extColors.cardBorder)
                SwitchRow("الاهتزاز مع كل تسبيحة", settings.hapticOnEveryTap) {
                    viewModel.setHapticOnEveryTap(it)
                }
                SwitchRow("الاهتزاز عند الوصول للهدف", settings.hapticOnTargetReached) {
                    viewModel.setHapticOnTargetReached(it)
                }
                SwitchRow("وضع ملء الشاشة للتسبيح", settings.tasbeehFullscreen) {
                    viewModel.setTasbeehFullscreen(it)
                }
                SwitchRow("الشاشة السوداء الخافتة للتسبيح", settings.tasbeehStealthBlackMode) {
                    viewModel.setTasbeehStealthBlackMode(it)
                }
                SwitchRow("صوت النقرة عند التسبيح", settings.soundClickEnabled) {
                    viewModel.setSoundClickEnabled(it)
                }
                SwitchRow("التسبيح بأزرار الصوت", settings.volumeKeyCountingEnabled) {
                    viewModel.setVolumeKeyCounting(it)
                }
                SwitchRow("حماية الحواف من اللمس العشوائي", settings.edgeGuardEnabled) {
                    viewModel.setEdgeGuardEnabled(it)
                }
                SwitchRow("إبقاء الشاشة مضاءة أثناء التسبيح", settings.keepScreenOn) {
                    viewModel.setKeepScreenOn(it)
                }
            }
        }

        // تذكير أذكار الصباح
        item {
            SettingsCard(
                title = "تذكير أذكار الصباح",
                subtitle = "ذكي عند فتح الهاتف أو في موعد ثابت",
                icon = Icons.Rounded.WbSunny,
                iconBg = extColors.goldContainer,
                iconTint = extColors.gold
            ) {
                SwitchRow("تفعيل تذكير الصباح", settings.morningEnabled) {
                    if (it) requestNotificationsIfNeeded()
                    if (!it && activePreviewTag == "MORNING") stopSoundPreview()
                    viewModel.setMorningEnabled(it)
                }
                if (settings.morningEnabled) {
                    HorizontalDivider(color = extColors.cardBorder)
                    Text(
                        text = "نمط التذكير",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MorningMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.morningMode == mode,
                                onClick = { viewModel.setMorningMode(mode) },
                                label = { Text(mode.labelAr) },
                                shape = CircleShape
                            )
                        }
                    }

                    if (settings.morningMode == MorningMode.FIXED) {
                        TimeButtonRow(
                            label = "الوقت الثابت",
                            time = LocalTime.of(settings.morningFixedHour, settings.morningFixedMinute),
                            onClick = { activeTimeDialog = ActiveTimeDialog.MORNING_FIXED }
                        )
                    } else {
                        SwitchRow(
                            label = "تلقائي حسب الصلاة (الفجر ← الظهر)",
                            checked = settings.morningUsePrayerWindow
                        ) {
                            viewModel.setMorningUsePrayerWindow(it)
                        }
                        if (settings.morningUsePrayerWindow) {
                            PrayerWindowCard(
                                locationLabel = settings.locationLabel,
                                firstLabel = "الفجر اليوم",
                                firstTime = MainViewModel.formatArabicTime(prayerTimesToday.fajr),
                                secondLabel = "الظهر اليوم",
                                secondTime = MainViewModel.formatArabicTime(prayerTimesToday.dhuhr)
                            )
                        } else {
                            TimeButtonRow(
                                label = "بداية نافذة الصباح",
                                time = LocalTime.of(settings.morningSmartStartHour, settings.morningSmartStartMinute),
                                onClick = { activeTimeDialog = ActiveTimeDialog.MORNING_SMART_START }
                            )
                            TimeButtonRow(
                                label = "نهاية النافذة (الوقت الاحتياطي)",
                                time = LocalTime.of(settings.morningSmartEndHour, settings.morningSmartEndMinute),
                                onClick = { activeTimeDialog = ActiveTimeDialog.MORNING_SMART_END }
                            )
                        }
                        DiscreteSettingSlider(
                            committedValue = settings.morningSmartDelayMinutes,
                            valueRange = 1f..30f,
                            steps = 28,
                            labelProvider = { mins -> "التأخير بعد أول فتح قفل: $mins دقيقة" },
                            onCommit = viewModel::setMorningSmartDelay
                        )
                        SmartMorningStatusCard(
                            settings = settings,
                            today = today,
                            notificationsAllowed = notificationsAllowed,
                            canExactAlarms = canExactAlarms,
                            ignoringBattery = ignoringBattery
                        )
                    }

                    HorizontalDivider(color = extColors.cardBorder)
                    SoundSelectorRow(
                        selected = settings.morningSoundType,
                        onSelect = {
                            if (activePreviewTag == "MORNING") stopSoundPreview()
                            viewModel.setMorningSoundType(it)
                        },
                        testLabel = "تجربة نغمة الصباح",
                        isPlayingTest = activePreviewTag == "MORNING",
                        onTestClick = {
                            toggleSoundPreview(
                                tag = "MORNING",
                                soundType = settings.morningSoundType,
                                customRawRes = R.raw.adhkar_morning_tone
                            )
                        }
                    )
                }
            }
        }

        // تذكير أذكار المساء والموقع
        item {
            SettingsCard(
                title = "تذكير أذكار المساء",
                subtitle = "نافذة العصر إلى المغرب حسب موقعك",
                icon = Icons.Rounded.NightsStay,
                iconBg = MaterialTheme.colorScheme.primaryContainer,
                iconTint = MaterialTheme.colorScheme.primary
            ) {
                SwitchRow("تفعيل تذكير المساء", settings.eveningEnabled) {
                    if (it) requestNotificationsIfNeeded()
                    if (!it && activePreviewTag == "EVENING") stopSoundPreview()
                    viewModel.setEveningEnabled(it)
                }
                if (settings.eveningEnabled) {
                    HorizontalDivider(color = extColors.cardBorder)

                    PrayerWindowCard(
                        locationLabel = settings.locationLabel,
                        firstLabel = "العصر اليوم",
                        firstTime = MainViewModel.formatArabicTime(prayerTimesToday.asr),
                        secondLabel = "المغرب اليوم",
                        secondTime = MainViewModel.formatArabicTime(prayerTimesToday.maghrib)
                    )

                    Text(
                        text = "نمط التذكير",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EveningMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.eveningMode == mode,
                                onClick = { viewModel.setEveningMode(mode) },
                                label = { Text(mode.labelAr) },
                                shape = CircleShape
                            )
                        }
                    }

                    when (settings.eveningMode) {
                        EveningMode.SMART -> {
                            DiscreteSettingSlider(
                                committedValue = settings.eveningSmartDelayMinutes,
                                valueRange = 1f..30f,
                                steps = 28,
                                labelProvider = { mins -> "التأخير بعد أول فتح قفل: $mins دقيقة" },
                                onCommit = viewModel::setEveningSmartDelay
                            )
                            Text(
                                text = "يراقب فتح الهاتف من أذان العصر، وفي حال عدم الفتح يصلك تنبيه احتياطي قبل المغرب.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        EveningMode.AFTER_ASR -> {
                            DiscreteSettingSlider(
                                committedValue = settings.eveningMinutesAfterAsr,
                                valueRange = 0f..60f,
                                steps = 11,
                                labelProvider = { mins ->
                                    val candidate = prayerTimesToday.asr.plusMinutes(mins.toLong())
                                    val clamped = if (candidate.isAfter(prayerTimesToday.maghrib)) prayerTimesToday.maghrib else candidate
                                    "بعد أذان العصر بـ $mins دقيقة (${MainViewModel.formatArabicTime(clamped)})"
                                },
                                onCommit = viewModel::setEveningMinutesAfterAsr
                            )
                        }
                        EveningMode.BEFORE_MAGHRIB -> {
                            DiscreteSettingSlider(
                                committedValue = settings.eveningMinutesBeforeMaghrib,
                                valueRange = 0f..60f,
                                steps = 11,
                                labelProvider = { mins ->
                                    val candidate = prayerTimesToday.maghrib.minusMinutes(mins.toLong())
                                    val clamped = if (candidate.isBefore(prayerTimesToday.asr)) prayerTimesToday.asr else candidate
                                    "قبل أذان المغرب بـ $mins دقيقة (${MainViewModel.formatArabicTime(clamped)})"
                                },
                                onCommit = viewModel::setEveningMinutesBeforeMaghrib
                            )
                        }
                    }

                    DiscreteSettingSlider(
                        committedValue = settings.maghribOffsetMinutes,
                        valueRange = -15f..15f,
                        steps = 29,
                        labelProvider = { offset ->
                            "تصحيح وقت المغرب: ${if (offset >= 0) "+" else ""}$offset دقيقة"
                        },
                        onCommit = viewModel::setMaghribOffset
                    )

                    HorizontalDivider(color = extColors.cardBorder)

                    SwitchRow("تحديد الموقع تلقائيًا", settings.locationAuto) { checked ->
                        if (checked) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                viewModel.setLocationAuto(true)
                            } else {
                                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }
                        } else {
                            viewModel.setLocationAuto(false)
                        }
                    }

                    OutlinedButton(
                        onClick = { showGovernorateDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, extColors.cardBorder)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("اختيار المحافظة يدويًا: ${settings.locationLabel}")
                    }

                    HorizontalDivider(color = extColors.cardBorder)

                    SoundSelectorRow(
                        selected = settings.eveningSoundType,
                        onSelect = {
                            if (activePreviewTag == "EVENING") stopSoundPreview()
                            viewModel.setEveningSoundType(it)
                        },
                        testLabel = "تجربة نغمة المساء",
                        isPlayingTest = activePreviewTag == "EVENING",
                        onTestClick = {
                            toggleSoundPreview(
                                tag = "EVENING",
                                soundType = settings.eveningSoundType,
                                customRawRes = R.raw.adhkar_evening_tone
                            )
                        }
                    )
                }
            }
        }

        // تذكير المواظبة والـ Streak
        item {
            SettingsCard(
                title = "المواظبة (Streak)",
                subtitle = "الهدف اليومي وتذكير الحفاظ على السلسلة",
                icon = Icons.Rounded.LocalFireDepartment,
                iconBg = extColors.goldContainer,
                iconTint = extColors.gold
            ) {
                SwitchRow("تذكير الحفاظ على السلسلة", settings.streakReminderEnabled) {
                    if (it) requestNotificationsIfNeeded()
                    if (!it && activePreviewTag == "STREAK") stopSoundPreview()
                    viewModel.setStreakReminderEnabled(it)
                }
                if (settings.streakReminderEnabled) {
                    TimeButtonRow(
                        label = "وقت التذكير اليومي",
                        time = LocalTime.of(settings.streakReminderHour, settings.streakReminderMinute),
                        onClick = { activeTimeDialog = ActiveTimeDialog.STREAK_TIME }
                    )
                    SoundSelectorRow(
                        selected = settings.streakReminderSoundType,
                        onSelect = {
                            if (activePreviewTag == "STREAK") stopSoundPreview()
                            viewModel.setStreakReminderSound(it)
                        },
                        testLabel = "تجربة نغمة السلسلة",
                        isPlayingTest = activePreviewTag == "STREAK",
                        onTestClick = {
                            toggleSoundPreview(
                                tag = "STREAK",
                                soundType = settings.streakReminderSoundType,
                                customRawRes = null
                            )
                        }
                    )
                }
                HorizontalDivider(color = extColors.cardBorder)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(33, 50, 100, 300).forEach { preset ->
                        FilterChip(
                            selected = settings.streakMinDaily == preset,
                            onClick = { viewModel.setStreakMinDaily(preset) },
                            label = { Text("$preset") },
                            shape = CircleShape
                        )
                    }
                }
                DiscreteSettingSlider(
                    committedValue = settings.streakMinDaily,
                    valueRange = 10f..300f,
                    steps = 0,
                    labelProvider = { minDaily -> "الحد الأدنى اليومي للسلسلة: $minDaily تسبيحة" },
                    onCommit = viewModel::setStreakMinDaily
                )
                OutlinedButton(
                    onClick = { showRestDayDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, extColors.cardBorder)
                ) {
                    Text("يوم الإجازة الأسبوعي: ${StreakAndBadges.arabicDayName(settings.streakRestDayOfWeek)}")
                }
            }
        }

        // صحة التذكيرات والبطارية
        item {
            SettingsCard(
                title = "اعتمادية التذكيرات في الخلفية",
                subtitle = "ضمان وصول التذكيرات بدقة دون تأخير",
                icon = Icons.Rounded.VerifiedUser,
                iconBg = extColors.successContainer,
                iconTint = extColors.success
            ) {
                if (!notificationsAllowed) {
                    FilledTonalButton(
                        onClick = { requestNotificationsIfNeeded() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("السماح بإظهار الإشعارات")
                    }
                } else {
                    StatusVerifiedPill(text = "إذن الإشعارات مُفعّل")
                }

                if (!canExactAlarms) {
                    FilledTonalButton(
                        onClick = { ReminderScheduler.openExactAlarmSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("السماح بجدولة المنبهات الدقيقة")
                    }
                } else {
                    StatusVerifiedPill(text = "إذن المنبهات الدقيقة مُفعّل")
                }

                if (!ignoringBattery) {
                    OutlinedButton(
                        onClick = { ReminderScheduler.requestIgnoreBatteryOptimizations(context) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, extColors.cardBorder)
                    ) {
                        Text("استثناء التطبيق من تحسين البطارية")
                    }
                } else {
                    StatusVerifiedPill(text = "التطبيق مستثنى من قيود البطارية")
                }
            }
        }
    }

    activeTimeDialog?.let { dialogType ->
        val (initHour, initMinute) = when (dialogType) {
            ActiveTimeDialog.MORNING_FIXED -> settings.morningFixedHour to settings.morningFixedMinute
            ActiveTimeDialog.MORNING_SMART_START -> settings.morningSmartStartHour to settings.morningSmartStartMinute
            ActiveTimeDialog.MORNING_SMART_END -> settings.morningSmartEndHour to settings.morningSmartEndMinute
            ActiveTimeDialog.STREAK_TIME -> settings.streakReminderHour to settings.streakReminderMinute
        }
        MaterialTimePickerDialog(
            initialHour = initHour,
            initialMinute = initMinute,
            onDismiss = { activeTimeDialog = null },
            onConfirm = { h, m ->
                when (dialogType) {
                    ActiveTimeDialog.MORNING_FIXED -> viewModel.setMorningFixedTime(h, m)
                    ActiveTimeDialog.MORNING_SMART_START -> viewModel.setMorningSmartStart(h, m)
                    ActiveTimeDialog.MORNING_SMART_END -> viewModel.setMorningSmartEnd(h, m)
                    ActiveTimeDialog.STREAK_TIME -> viewModel.setStreakReminderTime(h, m)
                }
                activeTimeDialog = null
            }
        )
    }

    if (showGovernorateDialog) {
        AlertDialog(
            onDismissRequest = { showGovernorateDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = extColors.cardSurface,
            title = {
                Text(
                    text = "اختر المحافظة",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(EgyptGovernorates.all) { gov ->
                        val isCurrent = gov.name == settings.locationLabel
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.setGovernorate(gov)
                                    showGovernorateDialog = false
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                Color.Transparent
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 11.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = gov.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGovernorateDialog = false }) { Text("إغلاق") }
            }
        )
    }

    if (showRestDayDialog) {
        val dayOptions = listOf(0, 5, 6, 7, 1, 2, 3, 4)
        AlertDialog(
            onDismissRequest = { showRestDayDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = extColors.cardSurface,
            title = {
                Text(
                    text = "يوم الإجازة الأسبوعي",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(dayOptions) { dayVal ->
                        val isCurrent = dayVal == settings.streakRestDayOfWeek
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.setStreakRestDay(dayVal)
                                    showRestDayDialog = false
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                Color.Transparent
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 11.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = StreakAndBadges.arabicDayName(dayVal),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRestDayDialog = false }) { Text("إغلاق") }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    content: @Composable () -> Unit
) {
    val extColors = SebhatyDesign.colors
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, extColors.cardBorder),
        colors = CardDefaults.cardColors(containerColor = extColors.cardSurface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun PrayerWindowCard(
    locationLabel: String,
    firstLabel: String,
    firstTime: String,
    secondLabel: String,
    secondTime: String
) {
    val extColors = SebhatyDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = extColors.subtleSurface,
        border = BorderStroke(1.dp, extColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "مواقيت اليوم • $locationLabel",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = extColors.cardSurface
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = firstLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = firstTime,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = extColors.cardSurface
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = secondLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = secondTime,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusVerifiedPill(text: String) {
    val extColors = SebhatyDesign.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = extColors.successContainer,
        border = BorderStroke(1.dp, extColors.success.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = extColors.success,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = extColors.success
            )
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TimeButtonRow(
    label: String,
    time: LocalTime,
    onClick: () -> Unit
) {
    val extColors = SebhatyDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        )
        Surface(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onClick),
            shape = CircleShape,
            color = extColors.subtleSurface,
            border = BorderStroke(1.dp, extColors.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = MainViewModel.formatArabicTime(time),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun DiscreteSettingSlider(
    committedValue: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    labelProvider: (Int) -> String,
    onCommit: (Int) -> Unit
) {
    var sliderValue by remember(committedValue) {
        mutableFloatStateOf(committedValue.toFloat().coerceIn(valueRange.start, valueRange.endInclusive))
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = labelProvider(sliderValue.roundToInt()),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Slider(
            value = sliderValue,
            onValueChange = { sliderValue = it },
            onValueChangeFinished = {
                val finalInt = sliderValue.roundToInt()
                if (finalInt != committedValue) {
                    onCommit(finalInt)
                }
            },
            valueRange = valueRange,
            steps = steps
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundSelectorRow(
    selected: ReminderSoundType,
    onSelect: (ReminderSoundType) -> Unit,
    testLabel: String? = null,
    isPlayingTest: Boolean = false,
    onTestClick: (() -> Unit)? = null
) {
    val extColors = SebhatyDesign.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "صوت التنبيه",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ReminderSoundType.entries.forEach { sound ->
                FilterChip(
                    selected = selected == sound,
                    onClick = { onSelect(sound) },
                    label = { Text(sound.labelAr) },
                    shape = CircleShape
                )
            }
        }
        if (testLabel != null && onTestClick != null && selected != ReminderSoundType.SILENT) {
            OutlinedButton(
                onClick = onTestClick,
                shape = CircleShape,
                border = BorderStroke(1.dp, extColors.cardBorder)
            ) {
                Icon(
                    imageVector = if (isPlayingTest) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(if (isPlayingTest) "إيقاف الصوت" else testLabel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val extColors = SebhatyDesign.colors
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = extColors.cardSurface,
        title = {
            Text(
                text = "اختر الوقت",
                fontWeight = FontWeight.Bold
            )
        },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                Text("تأكيد", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
private fun SmartMorningStatusCard(
    settings: AppSettings,
    today: LocalDate,
    notificationsAllowed: Boolean,
    canExactAlarms: Boolean,
    ignoringBattery: Boolean
) {
    val extColors = SebhatyDesign.colors
    val zone = ZoneId.systemDefault()
    val now = LocalDateTime.now(zone)
    val nowMillis = System.currentTimeMillis()
    val todayStr = today.toString()

    val (statusText, containerColor, contentColor) = when {
        settings.lastMorningTriggeredDate == todayStr -> {
            Triple(
                "تم إرسال تذكير أذكار الصباح لليوم ✓",
                extColors.successContainer,
                extColors.success
            )
        }
        settings.smartMorningScheduledTriggerAt > nowMillis -> {
            val scheduledTime = Instant.ofEpochMilli(settings.smartMorningScheduledTriggerAt)
                .atZone(zone)
                .toLocalTime()
            Triple(
                "تم رصد فتح الهاتف — سيصلك التنبيه الساعة ${MainViewModel.formatArabicTime(scheduledTime)}",
                extColors.goldContainer,
                extColors.onGoldContainer
            )
        }
        ReminderScheduler.isMorningSmartWindowWaiting(settings, now, zone) -> {
            Triple(
                "الوضع الذكي نشط الآن — بانتظار أول فتح للهاتف",
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        else -> {
            val (startToday, _) = ReminderScheduler.getMorningWindowBounds(today, settings, zone)
            val nextStart = if (now.isBefore(startToday)) {
                startToday
            } else {
                ReminderScheduler.getMorningWindowBounds(today.plusDays(1), settings, zone).first
            }
            Triple(
                "بانتظار دخول نافذة الصباح الساعة ${MainViewModel.formatArabicTime(nextStart.toLocalTime())}",
                extColors.subtleSurface,
                MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, extColors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
            if (!notificationsAllowed || !canExactAlarms || !ignoringBattery) {
                Text(
                    text = "لضمان وصول التذكير بدقة بعد استيقاظك، يُنصح بتفعيل «الإشعارات» و«المنبهات الدقيقة» و«استثناء البطارية» من القسم السفلي.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun hasNotificationPermission(context: Context): Boolean {
    val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}


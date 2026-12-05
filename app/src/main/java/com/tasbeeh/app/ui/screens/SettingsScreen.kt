package com.tasbeeh.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tasbeeh.app.R
import com.tasbeeh.app.data.preferences.EveningMode
import com.tasbeeh.app.data.preferences.MorningMode
import com.tasbeeh.app.data.preferences.ReminderSoundType
import com.tasbeeh.app.data.preferences.ThemeMode
import com.tasbeeh.app.domain.EgyptGovernorates
import com.tasbeeh.app.domain.StreakAndBadges
import com.tasbeeh.app.domain.SunsetCalculator
import com.tasbeeh.app.reminders.ReminderScheduler
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

private enum class ActiveTimeDialog {
    MORNING_FIXED,
    MORNING_SMART_START,
    MORNING_SMART_END,
    STREAK_TIME
}

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()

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

    fun toggleSoundPreview(tag: String, soundType: ReminderSoundType, customRawRes: Int) {
        if (activePreviewTag == tag) {
            stopSoundPreview()
            return
        }
        stopSoundPreview()
        if (soundType == ReminderSoundType.SILENT) return

        val uri = when (soundType) {
            ReminderSoundType.CUSTOM ->
                Uri.parse("android.resource://${context.packageName}/$customRawRes")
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

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setLocationAuto(true)
        }
    }

    val prayerTimesToday = remember(
        settings.latitude,
        settings.longitude,
        settings.maghribOffsetMinutes
    ) {
        SunsetCalculator.calculatePrayerTimes(
            latitude = settings.latitude,
            longitude = settings.longitude,
            date = LocalDate.now(),
            zoneId = ZoneId.systemDefault(),
            maghribOffsetMinutes = settings.maghribOffsetMinutes
        )
    }
    val eveningScheduledToday = remember(
        prayerTimesToday,
        settings.eveningMode,
        settings.eveningMinutesAfterAsr,
        settings.eveningMinutesBeforeMaghrib
    ) {
        when (settings.eveningMode) {
            EveningMode.AFTER_ASR -> {
                val t = prayerTimesToday.asr.plusMinutes(settings.eveningMinutesAfterAsr.toLong())
                if (t.isAfter(prayerTimesToday.maghrib)) prayerTimesToday.maghrib else t
            }
            EveningMode.BEFORE_MAGHRIB -> {
                val t = prayerTimesToday.maghrib.minusMinutes(settings.eveningMinutesBeforeMaghrib.toLong())
                if (t.isBefore(prayerTimesToday.asr)) prayerTimesToday.asr else t
            }
            EveningMode.SMART -> prayerTimesToday.asr
        }
    }

    val canExactAlarms = ReminderScheduler.canScheduleExactAlarms(context)
    val ignoringBattery = ReminderScheduler.isIgnoringBatteryOptimizations(context)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "الإعدادات",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // المظهر وتجربة التسبيح
        item {
            SettingsCard(title = "التسبيح والمظهر") {
                Text("المظهر", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(mode.labelAr) }
                        )
                    }
                }
                HorizontalDivider()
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
            SettingsCard(title = "تذكير أذكار الصباح") {
                SwitchRow("تفعيل تذكير الصباح", settings.morningEnabled) {
                    viewModel.setMorningEnabled(it)
                }
                if (settings.morningEnabled) {
                    HorizontalDivider()
                    Text("نمط التذكير", style = MaterialTheme.typography.labelLarge)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MorningMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.morningMode == mode,
                                onClick = { viewModel.setMorningMode(mode) },
                                label = { Text(mode.labelAr) }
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
                            Text(
                                text = "الفجر اليوم (${settings.locationLabel}): ${MainViewModel.formatArabicTime(prayerTimesToday.fajr)} • الظهر: ${MainViewModel.formatArabicTime(prayerTimesToday.dhuhr)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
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
                        Text(
                            text = "التأخير بعد أول فتح قفل: ${settings.morningSmartDelayMinutes} دقيقة",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Slider(
                            value = settings.morningSmartDelayMinutes.toFloat(),
                            onValueChange = { viewModel.setMorningSmartDelay(it.roundToInt()) },
                            valueRange = 1f..30f,
                            steps = 28
                        )
                    }

                    SoundSelectorRow(
                        selected = settings.morningSoundType,
                        onSelect = viewModel::setMorningSoundType,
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
            SettingsCard(title = "تذكير أذكار المساء (من العصر إلى المغرب)") {
                SwitchRow("تفعيل تذكير المساء", settings.eveningEnabled) {
                    viewModel.setEveningEnabled(it)
                }
                if (settings.eveningEnabled) {
                    HorizontalDivider()
                    Text(
                        text = "العصر اليوم (${settings.locationLabel}): ${MainViewModel.formatArabicTime(prayerTimesToday.asr)} • المغرب: ${MainViewModel.formatArabicTime(prayerTimesToday.maghrib)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Text("نمط التذكير", style = MaterialTheme.typography.labelLarge)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        EveningMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.eveningMode == mode,
                                onClick = { viewModel.setEveningMode(mode) },
                                label = { Text(mode.labelAr) }
                            )
                        }
                    }

                    when (settings.eveningMode) {
                        EveningMode.SMART -> {
                            Text(
                                text = "التأخير بعد أول فتح قفل: ${settings.eveningSmartDelayMinutes} دقيقة",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = settings.eveningSmartDelayMinutes.toFloat(),
                                onValueChange = { viewModel.setEveningSmartDelay(it.roundToInt()) },
                                valueRange = 1f..30f,
                                steps = 28
                            )
                            Text(
                                text = "يراقب فتح الهاتف من أذان العصر، وفي حال عدم الفتح يصلك تنبيه احتياطي قبل المغرب.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        EveningMode.AFTER_ASR -> {
                            Text(
                                text = "بعد أذان العصر بـ ${settings.eveningMinutesAfterAsr} دقيقة (${MainViewModel.formatArabicTime(eveningScheduledToday)})",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = settings.eveningMinutesAfterAsr.toFloat(),
                                onValueChange = { viewModel.setEveningMinutesAfterAsr(it.roundToInt()) },
                                valueRange = 0f..60f,
                                steps = 11
                            )
                        }
                        EveningMode.BEFORE_MAGHRIB -> {
                            Text(
                                text = "قبل أذان المغرب بـ ${settings.eveningMinutesBeforeMaghrib} دقيقة (${MainViewModel.formatArabicTime(eveningScheduledToday)})",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = settings.eveningMinutesBeforeMaghrib.toFloat(),
                                onValueChange = { viewModel.setEveningMinutesBeforeMaghrib(it.roundToInt()) },
                                valueRange = 0f..60f,
                                steps = 11
                            )
                        }
                    }

                    Text(
                        text = "تصحيح وقت المغرب: ${if (settings.maghribOffsetMinutes >= 0) "+" else ""}${settings.maghribOffsetMinutes} دقيقة",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.maghribOffsetMinutes.toFloat(),
                        onValueChange = { viewModel.setMaghribOffset(it.roundToInt()) },
                        valueRange = -15f..15f,
                        steps = 29
                    )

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
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("اختيار المحافظة يدويًا: ${settings.locationLabel}")
                    }

                    SoundSelectorRow(
                        selected = settings.eveningSoundType,
                        onSelect = viewModel::setEveningSoundType,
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
            SettingsCard(title = "المواظبة (Streak)") {
                SwitchRow("تذكير الحفاظ على السلسلة", settings.streakReminderEnabled) {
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
                        onSelect = viewModel::setStreakReminderSound
                    )
                }
                HorizontalDivider()
                Text(
                    text = "الحد الأدنى اليومي للسلسلة: ${settings.streakMinDaily} تسبيحة",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.streakMinDaily.toFloat(),
                    onValueChange = { viewModel.setStreakMinDaily(it.roundToInt()) },
                    valueRange = 10f..300f,
                    steps = 28
                )
                OutlinedButton(
                    onClick = { showRestDayDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("يوم الإجازة الأسبوعي: ${StreakAndBadges.arabicDayName(settings.streakRestDayOfWeek)}")
                }
            }
        }

        // صحة التذكيرات والبطارية
        item {
            SettingsCard(title = "اعتمادية التذكيرات في الخلفية") {
                if (!canExactAlarms) {
                    OutlinedButton(
                        onClick = { ReminderScheduler.openExactAlarmSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("السماح بجدولة المنبهات الدقيقة")
                    }
                } else {
                    Text(
                        text = "✓ إذن المنبهات الدقيقة مُفعّل",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (!ignoringBattery) {
                    OutlinedButton(
                        onClick = { ReminderScheduler.requestIgnoreBatteryOptimizations(context) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("استثناء التطبيق من تحسين البطارية")
                    }
                } else {
                    Text(
                        text = "✓ التطبيق مستثنى من قيود البطارية",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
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
            title = { Text("اختر المحافظة") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(EgyptGovernorates.all) { gov ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setGovernorate(gov)
                                    showGovernorateDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(gov.name, style = MaterialTheme.typography.bodyLarge)
                            if (gov.name == settings.locationLabel) {
                                Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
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
            title = { Text("يوم الإجازة الأسبوعي") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(dayOptions) { dayVal ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setStreakRestDay(dayVal)
                                    showRestDayDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(StreakAndBadges.arabicDayName(dayVal), style = MaterialTheme.typography.bodyLarge)
                            if (dayVal == settings.streakRestDayOfWeek) {
                                Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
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
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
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
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onClick, shape = RoundedCornerShape(10.dp)) {
            Text(MainViewModel.formatArabicTime(time))
        }
    }
}

@Composable
private fun SoundSelectorRow(
    selected: ReminderSoundType,
    onSelect: (ReminderSoundType) -> Unit,
    testLabel: String? = null,
    isPlayingTest: Boolean = false,
    onTestClick: (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("صوت التنبيه", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReminderSoundType.entries.forEach { sound ->
                FilterChip(
                    selected = selected == sound,
                    onClick = { onSelect(sound) },
                    label = { Text(sound.labelAr) }
                )
            }
        }
        if (testLabel != null && onTestClick != null && selected != ReminderSoundType.SILENT) {
            OutlinedButton(
                onClick = onTestClick,
                shape = RoundedCornerShape(10.dp)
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
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("اختر الوقت") },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                Text("تأكيد")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

package com.tasbeeh.app.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tasbeeh.app.data.backup.AutoBackupInfo
import com.tasbeeh.app.data.local.DailyStatEntity
import com.tasbeeh.app.domain.StreakAndBadges
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun StatsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val streak by viewModel.streakSummary.collectAsStateWithLifecycle()
    val dailyStats by viewModel.dailyStats.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val csv = viewModel.buildCsvExport()
                val ok = writeTextToUri(context, uri, csv)
                snackbarHostState.showSnackbar(
                    if (ok) "تم تصدير ملف CSV بنجاح" else "تعذر حفظ ملف CSV"
                )
            }
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.buildJsonBackup()
                val ok = writeTextToUri(context, uri, json)
                snackbarHostState.showSnackbar(
                    if (ok) "تم إنشاء النسخة الاحتياطية بنجاح" else "تعذر حفظ النسخة الاحتياطية"
                )
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val raw = readTextFromUri(context, uri)
                if (raw == null) {
                    snackbarHostState.showSnackbar("تعذر قراءة الملف المحدد")
                    return@launch
                }
                val result = viewModel.restoreJsonBackup(raw)
                snackbarHostState.showSnackbar(
                    if (result.isSuccess) "تمت استعادة النسخة الاحتياطية بنجاح"
                    else "ملف النسخ الاحتياطي غير صالح"
                )
            }
        }
    }

    var showAutoRestoreConfirm by remember { mutableStateOf(false) }
    var autoBackupInfo by remember { mutableStateOf(AutoBackupInfo()) }

    LaunchedEffect(settings.lastAutoBackupAt, settings.autoBackupTreeUri, showAutoRestoreConfirm) {
        autoBackupInfo = withContext(Dispatchers.IO) {
            viewModel.getAutoBackupInfo()
        }
    }

    val autoBackupFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setAutoBackupFolderUri(uri)
            scope.launch {
                snackbarHostState.showSnackbar("تم ربط مجلد النسخ التلقائي وتفعيل الاحتفاظ بآخر نسختين")
            }
        }
    }

    val last7Days = remember(dailyStats, streak.todayTotal) {
        buildLast7Days(dailyStats, streak.todayTotal)
    }

    val sessionTimeFormatter = remember {
        DateTimeFormatter.ofPattern("yyyy/MM/dd • hh:mm a").withZone(ZoneId.systemDefault())
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "الإحصائيات والمواظبة",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            // ملخص الأرقام والسلسلة
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        title = "السلسلة الحالية",
                        value = "${streak.currentStreak} يوم 🔥",
                        subtitle = "الأطول: ${streak.longestStreak}",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        title = "اليوم",
                        value = "${streak.todayTotal}",
                        subtitle = "الهدف: ${settings.streakMinDaily}",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        title = "الإجمالي",
                        value = "${streak.allTimeTotal}",
                        subtitle = "يوم الإجازة: ${StreakAndBadges.arabicDayName(settings.streakRestDayOfWeek)}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // رسم بياني لآخر 7 أيام
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "نشاط آخر 7 أيام",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        SevenDaysBarChart(days = last7Days)
                    }
                }
            }

            // شارات الإنجاز
            item {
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
                            text = "شارات الإنجاز",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        badges.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { badge ->
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (badge.unlocked) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = if (badge.unlocked) "${badge.iconEmoji} ${badge.title}" else "🔒 ${badge.title}",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = badge.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // التصدير والنسخ الاحتياطي
            item {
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
                            text = "النسخ الاحتياطي التلقائي (آخر نسختين)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (settings.lastAutoBackupAt > 0L) {
                                "آخر تحديث تلقائي: ${sessionTimeFormatter.format(Instant.ofEpochMilli(settings.lastAutoBackupAt))}"
                            } else {
                                "يحتفظ تلقائيًا بآخر نسختين (الأحدث والسابقة) عند أي تغيير أو تسبيح ويحذف الأقدم."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (settings.autoBackupTreeUri.isNotBlank()) {
                                "✓ مرتبطة بمجلد على الهاتف (تبقى حتى بعد حذف التطبيق)"
                            } else {
                                "تُحفظ حاليًا داخل التطبيق — يمكنك اختيار مجلد على الهاتف لتبقى بعد الحذف."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { autoBackupFolderLauncher.launch(null) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                Spacer(modifier = Modifier.padding(2.dp))
                                Text("مجلد الحفظ")
                            }
                            OutlinedButton(
                                onClick = { showAutoRestoreConfirm = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Backup, contentDescription = null)
                                Spacer(modifier = Modifier.padding(2.dp))
                                Text("استعادة التلقائية")
                            }
                        }

                        HorizontalDivider()

                        Text(
                            text = "التصدير والنسخ اليدوي",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    csvLauncher.launch("sebhaty_sessions_${LocalDate.now()}.csv")
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null)
                                Spacer(modifier = Modifier.padding(2.dp))
                                Text("CSV")
                            }
                            OutlinedButton(
                                onClick = {
                                    backupLauncher.launch("sebhaty_backup_${LocalDate.now()}.json")
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(modifier = Modifier.padding(2.dp))
                                Text("نسخ JSON")
                            }
                            OutlinedButton(
                                onClick = {
                                    restoreLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Restore, contentDescription = null)
                                Spacer(modifier = Modifier.padding(2.dp))
                                Text("استعادة")
                            }
                        }
                    }
                }
            }

            // سجل الجلسات
            item {
                Text(
                    text = "سجل الجلسات (${sessions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (sessions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = "لا توجد جلسات محفوظة بعد. تُحفظ الجلسة تلقائيًا عند التصفير أو الانتقال لذكر آخر.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(sessions.take(50), key = { it.id }) { session ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = session.dhikrText,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = sessionTimeFormatter.format(Instant.ofEpochMilli(session.endedAt)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${session.count}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAutoRestoreConfirm) {
        val latestLabel = if (autoBackupInfo.latestTimestamp > 0L) {
            sessionTimeFormatter.format(Instant.ofEpochMilli(autoBackupInfo.latestTimestamp))
        } else "متوفرة"
        val prevLabel = if (autoBackupInfo.previousTimestamp > 0L) {
            sessionTimeFormatter.format(Instant.ofEpochMilli(autoBackupInfo.previousTimestamp))
        } else "متوفرة"

        AlertDialog(
            onDismissRequest = { showAutoRestoreConfirm = false },
            title = { Text("استعادة النسخة التلقائية") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (autoBackupInfo.hasPrevious) {
                            "يوجد نسختان محفوظتان تلقائيًا. اختر النسخة التي تريد استعادتها:"
                        } else {
                            "سيتم استعادة جميع الأذكار والجلسات والإحصائيات والإعدادات من آخر نسخة تلقائية محفوظة."
                        }
                    )
                    if (autoBackupInfo.hasLatest) {
                        Text(
                            text = "• الأحدث: $latestLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (autoBackupInfo.hasPrevious) {
                        Text(
                            text = "• السابقة: $prevLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                showAutoRestoreConfirm = false
                                scope.launch {
                                    val result = viewModel.restoreFromAutoBackup(usePrevious = true)
                                    snackbarHostState.showSnackbar(
                                        if (result.isSuccess) "تمت استعادة النسخة السابقة بنجاح"
                                        else "تعذر قراءة النسخة السابقة"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("استعادة النسخة السابقة")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAutoRestoreConfirm = false
                        scope.launch {
                            val result = viewModel.restoreFromAutoBackup(usePrevious = false)
                            snackbarHostState.showSnackbar(
                                if (result.isSuccess) "تمت استعادة النسخة الأحدث بنجاح"
                                else "لا توجد نسخة تلقائية محفوظة بعد"
                            )
                        }
                    }
                ) {
                    Text(if (autoBackupInfo.hasPrevious) "استعادة الأحدث" else "استعادة")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAutoRestoreConfirm = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class DayBarItem(
    val shortLabel: String,
    val count: Int
)

private fun buildLast7Days(stats: List<DailyStatEntity>, liveTodayTotal: Int): List<DayBarItem> {
    val today = LocalDate.now()
    val todayStr = today.toString()
    val map = stats.associate { it.dateStr to it.totalCount }
    return (6 downTo 0).map { offset ->
        val d = today.minusDays(offset.toLong())
        val key = d.toString()
        val count = if (key == todayStr) liveTodayTotal else (map[key] ?: 0)
        val label = "${d.dayOfMonth}/${d.monthValue}"
        DayBarItem(shortLabel = label, count = count)
    }
}

@Composable
private fun SevenDaysBarChart(days: List<DayBarItem>) {
    val maxCount = (days.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val slotWidth = size.width / days.size
            val barWidth = (slotWidth * 0.48f).coerceAtMost(36.dp.toPx())
            days.forEachIndexed { idx, day ->
                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(12f, 12f)
                )
                val fraction = day.count.toFloat() / maxCount.toFloat()
                val barHeight = (size.height * fraction).coerceAtLeast(if (day.count > 0) 8f else 0f)
                if (barHeight > 0f) {
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            days.forEach { day ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = day.count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = day.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private suspend fun writeTextToUri(context: Context, uri: Uri, content: String): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Cannot open output stream")
        }.isSuccess
    }

private suspend fun readTextFromUri(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            }
        }.getOrNull()
    }

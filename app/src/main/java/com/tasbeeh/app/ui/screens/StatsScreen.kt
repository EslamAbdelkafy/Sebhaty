package com.tasbeeh.app.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tasbeeh.app.data.backup.AutoBackupInfo
import com.tasbeeh.app.data.local.DailyStatEntity
import com.tasbeeh.app.domain.StreakAndBadges
import com.tasbeeh.app.ui.theme.SebhatyDesign
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun StatsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val extColors = SebhatyDesign.colors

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
            scope.launch {
                val linkResult = withContext(Dispatchers.IO) {
                    viewModel.linkAutoBackupFolder(uri)
                }
                autoBackupInfo = withContext(Dispatchers.IO) {
                    viewModel.getAutoBackupInfo()
                }
                when {
                    !linkResult.linked -> {
                        snackbarHostState.showSnackbar("تعذر ربط المجلد أو الكتابة فيه — جرّب اختيار مجلد آخر")
                    }
                    linkResult.existingBackupFound -> {
                        showAutoRestoreConfirm = true
                        snackbarHostState.showSnackbar("تم العثور على نسخة احتياطية محفوظة في هذا المجلد — يمكنك استعادتها الآن")
                    }
                    else -> {
                        snackbarHostState.showSnackbar("تم ربط مجلد النسخ التلقائي وتفعيل الاحتفاظ بآخر نسختين")
                    }
                }
            }
        }
    }

    val today = LocalDate.now()
    val last7Days = remember(today, dailyStats, streak.todayTotal) {
        buildLast7Days(dailyStats, streak.todayTotal, today)
    }
    val weekTotal = remember(last7Days) { last7Days.sumOf { it.count } }
    val unlockedBadgesCount = remember(badges) { badges.count { it.unlocked } }

    val dailyGoal = settings.streakMinDaily.coerceAtLeast(1)
    val todayProgress = (streak.todayTotal.toFloat() / dailyGoal.toFloat()).coerceIn(0f, 1f)
    val goalAchieved = streak.todayTotal >= dailyGoal

    val sessionTimeFormatter = remember {
        DateTimeFormatter.ofPattern("yyyy/MM/dd • hh:mm a").withZone(ZoneId.systemDefault())
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "الإحصائيات والمواظبة",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "تتبّع وردك اليومي وإنجازاتك ونسخك الاحتياطية",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // بطاقة السلسلة الرئيسية (Hero Streak Card)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(extColors.heroStart, extColors.heroEnd)
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = Color(0xFFF3CF6B),
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "السلسلة الحالية",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.82f)
                                        )
                                        Row(
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = String.format(Locale.US, "%,d", streak.currentStreak),
                                                style = MaterialTheme.typography.displaySmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White
                                            )
                                            Text(
                                                text = "يوم",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = Color.White.copy(alpha = 0.9f),
                                                modifier = Modifier.padding(bottom = 5.dp)
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.EmojiEvents,
                                            contentDescription = null,
                                            tint = Color(0xFFF3CF6B),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "الأطول: ${streak.longestStreak}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(
                                thickness = 1.dp,
                                color = Color.White.copy(alpha = 0.15f)
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "تقدّم اليوم: ${String.format(Locale.US, "%,d", streak.todayTotal)} / ${String.format(Locale.US, "%,d", dailyGoal)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                    if (goalAchieved) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xFFF3CF6B)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = Color(0xFF2B2000),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = "تحقق الهدف",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF2B2000)
                                                )
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "${(todayProgress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFF3CF6B)
                                        )
                                    }
                                }

                                LinearProgressIndicator(
                                    progress = { todayProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape),
                                    color = Color(0xFFF3CF6B),
                                    trackColor = Color.White.copy(alpha = 0.2f),
                                    strokeCap = StrokeCap.Round
                                )

                                Text(
                                    text = "يوم الإجازة الأسبوعي: ${StreakAndBadges.arabicDayName(settings.streakRestDayOfWeek)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }
                }
            }

            // ملخص رقمين بارزين
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SummaryMetricTile(
                        title = "إجمالي التسبيحات",
                        value = String.format(Locale.US, "%,d", streak.allTimeTotal),
                        icon = Icons.Rounded.WorkspacePremium,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricTile(
                        title = "الجلسات المحفوظة",
                        value = String.format(Locale.US, "%,d", sessions.size),
                        icon = Icons.Rounded.History,
                        iconBg = extColors.goldContainer,
                        iconTint = extColors.gold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // رسم بياني لآخر 7 أيام
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, extColors.cardBorder),
                    colors = CardDefaults.cardColors(containerColor = extColors.cardSurface)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "نشاط آخر 7 أيام",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = CircleShape,
                                color = extColors.subtleSurface
                            ) {
                                Text(
                                    text = "المجموع: ${String.format(Locale.US, "%,d", weekTotal)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        SevenDaysBarChart(
                            days = last7Days,
                            dailyGoal = dailyGoal
                        )
                    }
                }
            }

            // شارات الإنجاز
            item {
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "شارات الإنجاز",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = CircleShape,
                                color = extColors.goldContainer
                            ) {
                                Text(
                                    text = "$unlockedBadgesCount / ${badges.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = extColors.onGoldContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        badges.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { badge ->
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (badge.unlocked) {
                                            extColors.goldContainer.copy(
                                                alpha = if (extColors.isDark) 0.55f else 0.65f
                                            )
                                        } else {
                                            extColors.subtleSurface.copy(alpha = 0.7f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (badge.unlocked) extColors.gold.copy(alpha = 0.45f)
                                            else extColors.cardBorder
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (badge.unlocked) extColors.cardSurface
                                                        else extColors.cardBorder.copy(alpha = 0.5f)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (badge.unlocked) {
                                                    Text(
                                                        text = badge.iconEmoji,
                                                        fontSize = 17.sp
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Lock,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = badge.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (badge.unlocked) {
                                                        MaterialTheme.colorScheme.onSurface
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                                Text(
                                                    text = badge.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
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
                val isSafConfigured = settings.autoBackupTreeUri.isNotBlank()
                val isSafHealthy = isSafConfigured && autoBackupInfo.isSafAccessible
                val isSafBroken = isSafConfigured && !autoBackupInfo.isSafAccessible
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "النسخ الاحتياطي التلقائي",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    isSafHealthy -> extColors.successContainer
                                    isSafBroken -> MaterialTheme.colorScheme.errorContainer
                                    else -> extColors.subtleSurface
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isSafHealthy) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudDone,
                                            contentDescription = null,
                                            tint = extColors.success,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else if (isSafBroken) {
                                        Icon(
                                            imageVector = Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = when {
                                            isSafHealthy -> "مرتبط بمجلد"
                                            isSafBroken -> "تعذر الوصول للمجلد"
                                            else -> "حفظ داخلي"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = when {
                                            isSafHealthy -> extColors.success
                                            isSafBroken -> MaterialTheme.colorScheme.onErrorContainer
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (settings.lastAutoBackupAt > 0L) {
                                "آخر تحديث تلقائي: ${sessionTimeFormatter.format(Instant.ofEpochMilli(settings.lastAutoBackupAt))}"
                            } else {
                                "يحتفظ تلقائيًا بآخر نسختين (الأحدث والسابقة) عند أي تغيير أو تسبيح ويحذف الأقدم."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (isSafBroken) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = autoBackupInfo.safErrorMessage
                                            ?: "تعذر الوصول لمجلد الحفظ الخارجي — اضغط «مجلد الحفظ» لإعادة ربطه.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = if (isSafHealthy) {
                                    "تُحفظ النسخ في مجلد على الهاتف وتبقى آمنة حتى بعد حذف التطبيق."
                                } else {
                                    "تُحفظ حاليًا داخل التطبيق — يمكنك ربط مجلد على الهاتف لتبقى بعد الحذف."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSafHealthy) extColors.success else MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { autoBackupFolderLauncher.launch(null) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("مجلد الحفظ", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { showAutoRestoreConfirm = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, extColors.cardBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Backup,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("استعادة تلقائية", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        HorizontalDivider(color = extColors.cardBorder)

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
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                border = BorderStroke(1.dp, extColors.cardBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.TableChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("CSV", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = {
                                    backupLauncher.launch("sebhaty_backup_${LocalDate.now()}.json")
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                border = BorderStroke(1.dp, extColors.cardBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("JSON", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = {
                                    restoreLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                border = BorderStroke(1.dp, extColors.cardBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("استعادة", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // سجل الجلسات
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "سجل الجلسات",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = CircleShape,
                        color = extColors.subtleSurface
                    ) {
                        Text(
                            text = "${sessions.size}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (sessions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, extColors.cardBorder),
                        colors = CardDefaults.cardColors(containerColor = extColors.cardSurface)
                    ) {
                        Text(
                            text = "لا توجد جلسات محفوظة بعد. تُحفظ الجلسة تلقائيًا عند التصفير أو الانتقال لذكر آخر.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(sessions.take(50), key = { it.id }) { session ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, extColors.cardBorder),
                        colors = CardDefaults.cardColors(containerColor = extColors.cardSurface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = sessionTimeFormatter.format(Instant.ofEpochMilli(session.endedAt)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (session.durationMs > 0L) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Schedule,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = MainViewModel.formatSessionDuration(session.durationMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%,d", session.count),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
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
            shape = RoundedCornerShape(24.dp),
            containerColor = extColors.cardSurface,
            title = {
                Text(
                    text = "استعادة النسخة التلقائية",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        when {
                            !autoBackupInfo.hasLatest && !autoBackupInfo.hasPrevious ->
                                "لا توجد نسخة تلقائية محفوظة بعد."
                            autoBackupInfo.hasPrevious ->
                                "يوجد نسختان محفوظتان تلقائيًا. اختر النسخة التي تريد استعادتها:"
                            else ->
                                "سيتم استعادة جميع الأذكار والجلسات والإحصائيات والإعدادات من آخر نسخة تلقائية محفوظة."
                        }
                    )
                    if (autoBackupInfo.hasLatest) {
                        Text(
                            text = "• الأحدث: $latestLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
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
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("استعادة النسخة السابقة")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = autoBackupInfo.hasLatest || autoBackupInfo.hasPrevious,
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
                    Text(
                        text = if (autoBackupInfo.hasPrevious) "استعادة الأحدث" else "استعادة",
                        fontWeight = FontWeight.Bold
                    )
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
private fun SummaryMetricTile(
    title: String,
    value: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    val extColors = SebhatyDesign.colors
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, extColors.cardBorder),
        colors = CardDefaults.cardColors(containerColor = extColors.cardSurface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private data class DayBarItem(
    val shortLabel: String,
    val count: Int
)

private fun buildLast7Days(
    stats: List<DailyStatEntity>,
    liveTodayTotal: Int,
    today: LocalDate = LocalDate.now()
): List<DayBarItem> {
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
private fun SevenDaysBarChart(
    days: List<DayBarItem>,
    dailyGoal: Int
) {
    val extColors = SebhatyDesign.colors
    val maxCount = (days.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
    val trackColor = extColors.subtleSurface
    val guideColor = extColors.cardBorder.copy(alpha = 0.6f)
    val barStart = extColors.progressStart
    val barEnd = extColors.progressEnd
    val goldColor = extColors.gold

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
            ) {
                val guideFractions = listOf(0.25f, 0.5f, 0.75f)
                guideFractions.forEach { frac ->
                    val y = size.height * frac
                    drawLine(
                        color = guideColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val slotWidth = size.width / days.size
                val barWidth = (slotWidth * 0.44f).coerceAtMost(28.dp.toPx())
                val radiusPx = 10.dp.toPx()

                days.forEachIndexed { idx, day ->
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                    val fraction = day.count.toFloat() / maxCount.toFloat()
                    val barHeight = (size.height * fraction).coerceAtLeast(if (day.count > 0) 10.dp.toPx() else 0f)
                    if (barHeight > 0f) {
                        val isToday = idx == days.lastIndex
                        val barTop = size.height - barHeight
                        val brush = if (isToday) {
                            Brush.verticalGradient(
                                colors = listOf(goldColor, barEnd),
                                startY = barTop,
                                endY = size.height
                            )
                        } else {
                            Brush.verticalGradient(
                                colors = listOf(barEnd, barStart),
                                startY = barTop,
                                endY = size.height
                            )
                        }
                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(x, barTop),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(radiusPx, radiusPx)
                        )
                    }
                }

                if (dailyGoal in 1..maxCount) {
                    val goalY = size.height * (1f - dailyGoal.toFloat() / maxCount.toFloat())
                    drawLine(
                        color = goldColor.copy(alpha = 0.75f),
                        start = Offset(0f, goalY),
                        end = Offset(size.width, goalY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                days.forEachIndexed { idx, day ->
                    val isToday = idx == days.lastIndex
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = day.count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (isToday) "اليوم" else day.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (isToday) extColors.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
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

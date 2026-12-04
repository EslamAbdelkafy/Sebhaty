package com.tasbeeh.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import kotlin.math.roundToInt

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TasbeehScreen(
    viewModel: MainViewModel,
    onOpenAdhkarPicker: () -> Unit
) {
    val activeDhikr by viewModel.activeDhikr.collectAsStateWithLifecycle()
    val count by viewModel.displayedCount.collectAsStateWithLifecycle()
    val sessionCount by viewModel.sessionCount.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val streakSummary by viewModel.streakSummary.collectAsStateWithLifecycle()

    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(settings.keepScreenOn, settings.tasbeehStealthBlackMode) {
        view.keepScreenOn = settings.keepScreenOn || settings.tasbeehStealthBlackMode
        onDispose { view.keepScreenOn = false }
    }

    DisposableEffect(settings.tasbeehStealthBlackMode, context) {
        val window = context.findActivity()?.window
        val isStealth = settings.tasbeehStealthBlackMode
        val previousBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (isStealth && window != null) {
            val lp = window.attributes
            lp.screenBrightness = 0.02f
            window.attributes = lp
        }
        onDispose {
            if (isStealth && window != null) {
                val lp = window.attributes
                lp.screenBrightness = previousBrightness
                window.attributes = lp
            }
        }
    }

    BackHandler(enabled = settings.tasbeehStealthBlackMode) {
        viewModel.exitStealthBlackMode()
    }

    DisposableEffect(Unit) {
        viewModel.setTasbeehScreenActive(true)
        onDispose {
            viewModel.setTasbeehScreenActive(false)
            viewModel.flushPendingWritesAsync()
        }
    }

    var pulseTrigger by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pulseTrigger) 0.96f else 1f,
        animationSpec = tween(durationMillis = 90),
        finishedListener = { pulseTrigger = false },
        label = "counterScale"
    )

    var showResetConfirm by remember { mutableStateOf(false) }
    var showQuickSettings by remember { mutableStateOf(false) }
    var showTargetDialog by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val edgeGuardPx = with(density) { 24.dp.toPx() }

    val target = (activeDhikr?.targetCount ?: 33).coerceAtLeast(1)
    val inCycleCount = if (count == 0) 0 else ((count - 1) % target) + 1
    val completedCycles = count / target
    val progress by animateFloatAsState(
        targetValue = inCycleCount.toFloat() / target.toFloat(),
        animationSpec = tween(durationMillis = 140),
        label = "ringProgress"
    )

    if (settings.tasbeehStealthBlackMode) {
        var tapOffset by remember { mutableStateOf<Offset?>(null) }
        var tapPulseSeq by remember { mutableIntStateOf(0) }
        var stealthSize by remember { mutableStateOf(IntSize.Zero) }
        var counterLabelSize by remember { mutableStateOf(IntSize.Zero) }
        val glowAlpha = remember { Animatable(0f) }

        LaunchedEffect(tapPulseSeq) {
            if (tapPulseSeq > 0) {
                glowAlpha.snapTo(1f)
                glowAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
                )
            }
        }

        val glowRadiusPx = with(density) { 130.dp.toPx() }
        val marginPx = with(density) { 16.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { stealthSize = it }
                    .pointerInput(activeDhikr?.id, settings.edgeGuardEnabled) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val x = down.position.x
                            val withinSafeArea = !settings.edgeGuardEnabled ||
                                (x >= edgeGuardPx && x <= size.width - edgeGuardPx)
                            if (withinSafeArea) {
                                tapOffset = down.position
                                tapPulseSeq += 1
                                viewModel.onTapCount()
                            }
                        }
                    }
            ) {
                val currentTap = tapOffset
                val alpha = glowAlpha.value

                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (currentTap != null && alpha > 0.01f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF9BE7C4).copy(alpha = 0.24f * alpha),
                                    Color(0xFF4CAF82).copy(alpha = 0.10f * alpha),
                                    Color.Transparent
                                ),
                                center = currentTap,
                                radius = glowRadiusPx
                            ),
                            radius = glowRadiusPx,
                            center = currentTap
                        )
                    }
                }

                if (currentTap != null && alpha > 0.01f) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopStart
                        ) {
                            val maxX = (stealthSize.width - counterLabelSize.width - marginPx)
                                .coerceAtLeast(marginPx)
                            val maxY = (stealthSize.height - counterLabelSize.height - marginPx)
                                .coerceAtLeast(marginPx)
                            val posX = (currentTap.x - counterLabelSize.width / 2f)
                                .coerceIn(marginPx, maxX)
                                .roundToInt()
                            val posY = (currentTap.y - counterLabelSize.height * 0.75f)
                                .coerceIn(marginPx, maxY)
                                .roundToInt()

                            Column(
                                modifier = Modifier
                                    .absoluteOffset { IntOffset(posX, posY) }
                                    .onSizeChanged { counterLabelSize = it },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = count.toString(),
                                    fontSize = 48.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFE0EFE7).copy(alpha = (alpha * 0.9f).coerceIn(0f, 1f))
                                )
                                Text(
                                    text = "$inCycleCount / $target",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color(0xFF9BE7C4).copy(alpha = (alpha * 0.75f).coerceIn(0f, 1f))
                                )
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = { viewModel.exitStealthBlackMode() },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FullscreenExit,
                    contentDescription = "الخروج من الشاشة السوداء",
                    tint = Color.White.copy(alpha = 0.22f)
                )
            }
        }
        return
    }

    val containerModifier = if (settings.tasbeehFullscreen) {
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    } else {
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    }

    Column(modifier = containerModifier) {
        if (settings.tasbeehFullscreen) {
            // شريط علوي مختصر في وضع ملء الشاشة
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenAdhkarPicker() },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ) {
                    Text(
                        text = activeDhikr?.text ?: "سُبْحَانَ اللَّهِ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
                Spacer(modifier = Modifier.size(6.dp))
                Surface(
                    modifier = Modifier.clickable { showTargetDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "الهدف: $target",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "تعديل الهدف",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                IconButton(onClick = { viewModel.setTasbeehStealthBlackMode(true) }) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = "الشاشة السوداء الخافتة"
                    )
                }
                IconButton(onClick = { showQuickSettings = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "إعدادات التسبيح"
                    )
                }
                IconButton(onClick = { viewModel.setTasbeehFullscreen(false) }) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = "إلغاء ملء الشاشة"
                    )
                }
            }
        } else {
            // الكارت العلوي: يكمل العدّ أو يفتح اختيار الأذكار + أزرار التحكم السريعة
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "اليوم: ${streakSummary.todayTotal} • ${streakSummary.currentStreak} 🔥",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.clickable { showTargetDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "الهدف: $target",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "تغيير الهدف",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.setTasbeehStealthBlackMode(true) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bedtime,
                                    contentDescription = "الشاشة السوداء الخافتة",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { showQuickSettings = true },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "إعدادات التسبيح",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.setTasbeehFullscreen(true) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fullscreen,
                                    contentDescription = "ملء الشاشة",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAdhkarPicker() }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = activeDhikr?.text ?: "سُبْحَانَ اللَّهِ",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "تغيير الذكر",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // منطقة اللمس بملء الشاشة مع استجابة فورية عند finger down وحماية الحواف
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(activeDhikr?.id, settings.edgeGuardEnabled) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val x = down.position.x
                        val withinSafeArea = !settings.edgeGuardEnabled ||
                            (x >= edgeGuardPx && x <= size.width - edgeGuardPx)
                        if (withinSafeArea) {
                            pulseTrigger = true
                            viewModel.onTapCount()
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            val progressColor = MaterialTheme.colorScheme.primary
            val secondaryColor = MaterialTheme.colorScheme.secondary

            Box(
                modifier = Modifier
                    .size(if (settings.tasbeehFullscreen) 300.dp else 270.dp)
                    .scale(scale),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 16.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = if (inCycleCount == target) secondaryColor else progressColor,
                        startAngle = -90f,
                        sweepAngle = progress * 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = count.toString(),
                        fontSize = if (settings.tasbeehFullscreen) 70.sp else 62.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Surface(
                        modifier = Modifier.clickable { showTargetDialog = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text = "$inCycleCount / $target",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    if (completedCycles > 0) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "الدورات المكتملة: $completedCycles",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (!settings.tasbeehFullscreen) {
                Text(
                    text = "اضغط في أي مكان للتسبيح",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                )
            }
        }

        // الشريط السفلي: عدد الجلسة الحالية وزر التصفير
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Text(
                    text = "الجلسة الحالية: $sessionCount",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }

            OutlinedButton(
                onClick = {
                    if (count > 0 || sessionCount > 0) {
                        showResetConfirm = true
                    }
                },
                enabled = count > 0 || sessionCount > 0,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "تصفير",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("تصفير وحفظ الجلسة")
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("تصفير العداد") },
            text = {
                Text(
                    if (sessionCount > 0) {
                        "سيتم حفظ هذه الجلسة ($sessionCount تسبيحة) في السجل ثم تصفير العداد."
                    } else {
                        "هل تريد تصفير عداد هذا الذكر إلى الصفر؟"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetCurrentDhikr()
                        showResetConfirm = false
                    }
                ) {
                    Text("تأكيد")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("إلغاء")
                }
            }
        )
    }

    if (showTargetDialog) {
        TargetCountDialog(
            title = "تغيير هدف التسبيح",
            initialTarget = target,
            confirmLabel = "حفظ الهدف",
            onDismiss = { showTargetDialog = false },
            onConfirm = { chosenTarget ->
                viewModel.updateActiveDhikrTarget(chosenTarget)
                showTargetDialog = false
            }
        )
    }

    if (showQuickSettings) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQuickSettings = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "إعدادات واجهة التسبيح",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "هدف التسبيح الحالي: $target",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(33, 99, 100, 1000).forEach { preset ->
                        FilterChip(
                            selected = target == preset,
                            onClick = { viewModel.updateActiveDhikrTarget(preset) },
                            label = { Text("$preset") }
                        )
                    }
                    FilterChip(
                        selected = target !in listOf(33, 99, 100, 1000),
                        onClick = {
                            showQuickSettings = false
                            showTargetDialog = true
                        },
                        label = { Text("عدد مخصص...") }
                    )
                }

                HorizontalDivider()

                QuickSettingSwitch(
                    label = "الاهتزاز مع كل تسبيحة",
                    checked = settings.hapticOnEveryTap,
                    onCheckedChange = viewModel::setHapticOnEveryTap
                )
                QuickSettingSwitch(
                    label = "الاهتزاز عند الوصول للعدد المطلوب",
                    checked = settings.hapticOnTargetReached,
                    onCheckedChange = viewModel::setHapticOnTargetReached
                )
                QuickSettingSwitch(
                    label = "وضع ملء الشاشة (Full Screen)",
                    checked = settings.tasbeehFullscreen,
                    onCheckedChange = viewModel::setTasbeehFullscreen
                )
                QuickSettingSwitch(
                    label = "الشاشة السوداء الخافتة للتسبيح",
                    checked = settings.tasbeehStealthBlackMode,
                    onCheckedChange = { enabled ->
                        viewModel.setTasbeehStealthBlackMode(enabled)
                        if (enabled) showQuickSettings = false
                    }
                )
                QuickSettingSwitch(
                    label = "صوت النقرة عند التسبيح",
                    checked = settings.soundClickEnabled,
                    onCheckedChange = viewModel::setSoundClickEnabled
                )
                QuickSettingSwitch(
                    label = "التسبيح بأزرار الصوت",
                    checked = settings.volumeKeyCountingEnabled,
                    onCheckedChange = viewModel::setVolumeKeyCounting
                )
                QuickSettingSwitch(
                    label = "حماية الحواف من اللمس العشوائي",
                    checked = settings.edgeGuardEnabled,
                    onCheckedChange = viewModel::setEdgeGuardEnabled
                )
                QuickSettingSwitch(
                    label = "إبقاء الشاشة مضاءة أثناء التسبيح",
                    checked = settings.keepScreenOn,
                    onCheckedChange = viewModel::setKeepScreenOn
                )

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun QuickSettingSwitch(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TargetCountDialog(
    title: String,
    initialTarget: Int,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var targetText by remember(initialTarget) { mutableStateOf(initialTarget.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "اختر عددًا جاهزًا أو اكتب الهدف المطلوب:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(3, 7, 10, 33, 99, 100, 1000).forEach { preset ->
                        FilterChip(
                            selected = targetText.toIntOrNull() == preset,
                            onClick = { targetText = preset.toString() },
                            label = { Text("$preset") }
                        )
                    }
                }
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { value ->
                        targetText = value.filter { it.isDigit() }
                    },
                    label = { Text("الهدف المطلوب") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = targetText.toIntOrNull()?.coerceIn(1, 100_000) ?: initialTarget.coerceAtLeast(1)
                    onConfirm(parsed)
                },
                enabled = (targetText.toIntOrNull() ?: 0) > 0
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

package com.tasbeeh.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.tasbeeh.app.ui.theme.SebhatyDesign
import com.tasbeeh.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val BEAD_COUNT = 33

private val BEAD_UNIT_COORDS: List<Pair<Float, Float>> = List(BEAD_COUNT) { i ->
    val angleRad = ((-90.0 + (360.0 / BEAD_COUNT) * i) * PI / 180.0)
    cos(angleRad).toFloat() to sin(angleRad).toFloat()
}

@Immutable
private data class TasbeehScreenPrefs(
    val keepScreenOn: Boolean = false,
    val tasbeehStealthBlackMode: Boolean = false,
    val tasbeehFullscreen: Boolean = false,
    val edgeGuardEnabled: Boolean = true
)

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
    val uiPrefs by remember(viewModel) {
        viewModel.settings
            .map {
                TasbeehScreenPrefs(
                    keepScreenOn = it.keepScreenOn,
                    tasbeehStealthBlackMode = it.tasbeehStealthBlackMode,
                    tasbeehFullscreen = it.tasbeehFullscreen,
                    edgeGuardEnabled = it.edgeGuardEnabled
                )
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = viewModel.settings.value.let {
            TasbeehScreenPrefs(
                keepScreenOn = it.keepScreenOn,
                tasbeehStealthBlackMode = it.tasbeehStealthBlackMode,
                tasbeehFullscreen = it.tasbeehFullscreen,
                edgeGuardEnabled = it.edgeGuardEnabled
            )
        }
    )
    val extColors = SebhatyDesign.colors

    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(uiPrefs.keepScreenOn, uiPrefs.tasbeehStealthBlackMode) {
        view.keepScreenOn = uiPrefs.keepScreenOn || uiPrefs.tasbeehStealthBlackMode
        onDispose { view.keepScreenOn = false }
    }

    DisposableEffect(uiPrefs.tasbeehStealthBlackMode, context) {
        val window = context.findActivity()?.window
        val isStealth = uiPrefs.tasbeehStealthBlackMode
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

    BackHandler(enabled = uiPrefs.tasbeehStealthBlackMode) {
        viewModel.exitStealthBlackMode()
    }

    DisposableEffect(Unit) {
        viewModel.setTasbeehScreenActive(true)
        onDispose {
            viewModel.setTasbeehScreenActive(false)
            viewModel.flushPendingOnlyAsync()
        }
    }

    var lastAnimatedCount by remember(activeDhikr?.id) { mutableIntStateOf(count) }
    val pulseScale = remember { Animatable(1f) }
    val rippleProgress = remember { Animatable(1f) }
    var lastTapOffset by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(activeDhikr?.id, count) {
        if (count > lastAnimatedCount) {
            pulseScale.snapTo(0.955f)
            pulseScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)
            )
        }
        lastAnimatedCount = count
    }

    var normalTapSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(normalTapSeq) {
        if (normalTapSeq > 0) {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
        }
    }

    var showResetConfirm by remember { mutableStateOf(false) }
    var showQuickSettings by remember { mutableStateOf(false) }
    var showTargetDialog by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val edgeGuardPx = with(density) { 24.dp.toPx() }
    val bottomEdgeGuardPx = with(density) {
        if (uiPrefs.tasbeehFullscreen) 32.dp.toPx() else 20.dp.toPx()
    }

    val target = (activeDhikr?.targetCount ?: 33).coerceAtLeast(1)
    val inCycleCount = if (count == 0) 0 else ((count - 1) % target) + 1
    val completedCycles = count / target
    val isCycleComplete = inCycleCount == target && count > 0

    // Keep animated values as State objects so reads happen ONLY in Draw phase (zero recompositions per frame)
    val progressState = animateFloatAsState(
        targetValue = inCycleCount.toFloat() / target.toFloat(),
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "ringProgress"
    )
    val activeHaloColorState = animateColorAsState(
        targetValue = if (isCycleComplete) extColors.gold else extColors.dialGlow,
        animationSpec = tween(durationMillis = 220),
        label = "haloColor"
    )

    if (uiPrefs.tasbeehStealthBlackMode) {
        StealthBlackTasbeehOverlay(
            activeDhikrId = activeDhikr?.id,
            edgeGuardEnabled = uiPrefs.edgeGuardEnabled,
            edgeGuardPx = edgeGuardPx,
            count = count,
            inCycleCount = inCycleCount,
            target = target,
            onTap = viewModel::onTapCount,
            onExit = viewModel::exitStealthBlackMode
        )
        return
    }

    val containerModifier = if (uiPrefs.tasbeehFullscreen) {
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    } else {
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    }

    Column(modifier = containerModifier) {
        if (uiPrefs.tasbeehFullscreen) {
            // شريط علوي أنيق ومختصر في وضع ملء الشاشة
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = extColors.cardSurface,
                border = BorderStroke(1.dp, extColors.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenAdhkarPicker() }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = activeDhikr?.text ?: "سُبْحَانَ اللَّهِ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "تغيير الذكر",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showTargetDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        color = extColors.goldContainer
                    ) {
                        Text(
                            text = "$target",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = extColors.onGoldContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setTasbeehStealthBlackMode(true) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "الشاشة السوداء الخافتة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = { showQuickSettings = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "إعدادات التسبيح",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setTasbeehFullscreen(false) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FullscreenExit,
                            contentDescription = "إلغاء ملء الشاشة",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        } else {
            // شريط الحالة العلوي: إحصاء اليوم والسلسلة + أزرار الأدوات السريعة
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TasbeehStatusPill(viewModel = viewModel)

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TopActionIcon(
                        icon = Icons.Rounded.Bedtime,
                        contentDescription = "الشاشة السوداء الخافتة",
                        onClick = { viewModel.setTasbeehStealthBlackMode(true) }
                    )
                    TopActionIcon(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "إعدادات التسبيح",
                        onClick = { showQuickSettings = true }
                    )
                    TopActionIcon(
                        icon = Icons.Rounded.Fullscreen,
                        contentDescription = "ملء الشاشة",
                        onClick = { viewModel.setTasbeehFullscreen(true) }
                    )
                }
            }

            // بطاقة الذكر النشط
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = extColors.cardSurface,
                border = BorderStroke(1.dp, extColors.cardBorder),
                shadowElevation = if (extColors.isDark) 0.dp else 2.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                        extColors.gold
                                    )
                                )
                            )
                    )

                    Text(
                        text = activeDhikr?.text ?: "سُبْحَانَ اللَّهِ",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 21.sp,
                            lineHeight = 32.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenAdhkarPicker() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenAdhkarPicker() },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "تغيير الذكر",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showTargetDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = extColors.goldContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Flag,
                                    contentDescription = null,
                                    tint = extColors.onGoldContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "الهدف: $target",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = extColors.onGoldContainer
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "تغيير الهدف",
                                    tint = extColors.onGoldContainer.copy(alpha = 0.8f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // منطقة اللمس بملء الشاشة مع استجابة فورية عند finger down وحماية الحواف
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            // طبقة استقبال اللمس والتموّج الخفيف خلف عناصر القرص (تقرأ الحركة في مرحلة الرسم فقط)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(activeDhikr?.id, uiPrefs.edgeGuardEnabled, uiPrefs.tasbeehFullscreen) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            val x = down.position.x
                            val y = down.position.y
                            val withinSafeArea = !uiPrefs.edgeGuardEnabled || (
                                x >= edgeGuardPx &&
                                    x <= size.width - edgeGuardPx &&
                                    y <= size.height - bottomEdgeGuardPx
                                )
                            if (withinSafeArea) {
                                lastTapOffset = down.position
                                normalTapSeq += 1
                                viewModel.onTapCount()
                            }
                        }
                    }
            ) {
                TasbeehAmbientBackdrop(
                    isDark = extColors.isDark,
                    haloColorProvider = { activeHaloColorState.value },
                    rippleProgressProvider = { rippleProgress.value },
                    tapOriginProvider = { lastTapOffset }
                )
            }

            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            val borderColor = extColors.cardBorder
            val innerTopColor = extColors.dialInnerSurface
            val innerBottomColor = extColors.subtleSurface
            val arcStartColor = if (isCycleComplete) extColors.gold else extColors.progressStart
            val arcEndColor = if (isCycleComplete) Color(0xFFF0D278) else extColors.progressEnd
            val beadInactiveColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
            val beadActiveColor = if (isCycleComplete) extColors.gold else MaterialTheme.colorScheme.primary

            Box(
                modifier = Modifier
                    .size(if (uiPrefs.tasbeehFullscreen) 316.dp else 284.dp)
                    .graphicsLayer {
                        val s = pulseScale.value
                        scaleX = s
                        scaleY = s
                    },
                contentAlignment = Alignment.Center
            ) {
                TasbeehBeadDialCanvas(
                    trackColor = trackColor,
                    borderColor = borderColor,
                    innerTopColor = innerTopColor,
                    innerBottomColor = innerBottomColor,
                    arcStartColor = arcStartColor,
                    arcEndColor = arcEndColor,
                    beadInactiveColor = beadInactiveColor,
                    beadActiveColor = beadActiveColor,
                    progressProvider = { progressState.value }
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%,d", count),
                        fontSize = if (uiPrefs.tasbeehFullscreen) 72.sp else 64.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        letterSpacing = (-1).sp
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (isCycleComplete) {
                            extColors.goldContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isCycleComplete) extColors.gold.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        )
                    ) {
                        Text(
                            text = "$inCycleCount / $target",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isCycleComplete) extColors.onGoldContainer else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                    }
                    if (completedCycles > 0) {
                        Surface(
                            shape = CircleShape,
                            color = extColors.goldContainer
                        ) {
                            Text(
                                text = "الدورات: $completedCycles",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = extColors.onGoldContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (!uiPrefs.tasbeehFullscreen) {
                Text(
                    text = "اضغط في أي مكان للتسبيح",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                )
            }
        }

        // الشريط السفلي: عدد الجلسة الحالية وزر التصفير
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = extColors.cardSurface,
            border = BorderStroke(1.dp, extColors.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "الجلسة الحالية",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%,d", sessionCount),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        SessionTimerChip(viewModel = viewModel)
                    }
                }

                FilledTonalButton(
                    onClick = {
                        if (count > 0 || sessionCount > 0) {
                            showResetConfirm = true
                        }
                    },
                    enabled = count > 0 || sessionCount > 0,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = extColors.subtleSurface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "تصفير",
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = "تصفير وحفظ",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = extColors.cardSurface,
            title = { Text("تصفير العداد", fontWeight = FontWeight.Bold) },
            text = {
                val durationMs = viewModel.sessionDurationMs.value
                val durationLabel = if (durationMs >= 1_000L) {
                    " • المدة ${MainViewModel.formatSessionDuration(durationMs)}"
                } else {
                    ""
                }
                Text(
                    if (sessionCount > 0) {
                        "سيتم حفظ هذه الجلسة ($sessionCount تسبيحة$durationLabel) في السجل ثم تصفير العداد."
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
                    Text("تأكيد", fontWeight = FontWeight.Bold)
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
        TasbeehQuickSettingsSheet(
            viewModel = viewModel,
            target = target,
            onOpenCustomTarget = {
                showQuickSettings = false
                showTargetDialog = true
            },
            onDismiss = { showQuickSettings = false }
        )
    }
}

@Composable
private fun SessionTimerChip(viewModel: MainViewModel) {
    val durationMs by viewModel.sessionDurationMs.collectAsStateWithLifecycle()
    val isRunning by viewModel.isSessionTimerRunning.collectAsStateWithLifecycle()
    val extColors = SebhatyDesign.colors

    val containerColor = if (isRunning) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
    } else {
        extColors.subtleSurface
    }
    val contentColor = if (isRunning) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(
            1.dp,
            if (isRunning) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else extColors.cardBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = "مدة الجلسة",
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = MainViewModel.formatSessionDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
private fun TasbeehStatusPill(viewModel: MainViewModel) {
    val streakSummary by viewModel.streakSummary.collectAsStateWithLifecycle()
    val extColors = SebhatyDesign.colors

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = extColors.cardSurface,
        border = BorderStroke(1.dp, extColors.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "اليوم ${String.format(Locale.US, "%,d", streakSummary.todayTotal)}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(extColors.gold)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = extColors.gold,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${streakSummary.currentStreak}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun TasbeehAmbientBackdrop(
    isDark: Boolean,
    haloColorProvider: () -> Color,
    rippleProgressProvider: () -> Float,
    tapOriginProvider: () -> Offset?
) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val ambientRadius = size.minDimension * 0.52f
                val baseRippleRadius = 36.dp.toPx()
                val expandRippleRadius = 120.dp.toPx()
                val maxRippleStroke = 3.dp.toPx()
                val haloPeakAlpha = if (isDark) 0.14f else 0.10f

                onDrawBehind {
                    val haloColor = haloColorProvider()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                haloColor.copy(alpha = haloPeakAlpha),
                                haloColor.copy(alpha = 0.03f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = ambientRadius
                        ),
                        radius = ambientRadius,
                        center = center
                    )

                    val tapOrigin = tapOriginProvider()
                    val rProg = rippleProgressProvider()
                    if (tapOrigin != null && rProg < 0.99f) {
                        val rippleRadius = baseRippleRadius + expandRippleRadius * rProg
                        val rippleAlpha = (1f - rProg) * 0.18f
                        drawCircle(
                            color = haloColor.copy(alpha = rippleAlpha),
                            radius = rippleRadius,
                            center = tapOrigin,
                            style = Stroke(width = (maxRippleStroke * (1f - rProg * 0.6f)).coerceAtLeast(1f))
                        )
                    }
                }
            }
    )
}

@Composable
private fun TasbeehBeadDialCanvas(
    trackColor: Color,
    borderColor: Color,
    innerTopColor: Color,
    innerBottomColor: Color,
    arcStartColor: Color,
    arcEndColor: Color,
    beadInactiveColor: Color,
    beadActiveColor: Color,
    progressProvider: () -> Float
) {
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val centerOffset = Offset(size.width / 2f, size.height / 2f)
                val outerBeadRadius = size.minDimension / 2f - 4.dp.toPx()
                val litBeadRadius = 2.5.dp.toPx()
                val dimBeadRadius = 1.8.dp.toPx()
                val litBeadColor = beadActiveColor.copy(alpha = 0.85f)
                val beadOffsets = BEAD_UNIT_COORDS.map { (ux, uy) ->
                    Offset(centerOffset.x + outerBeadRadius * ux, centerOffset.y + outerBeadRadius * uy)
                }

                val ringInset = 18.dp.toPx()
                val ringDiameter = size.minDimension - ringInset * 2f
                val ringTopLeft = Offset(
                    (size.width - ringDiameter) / 2f,
                    (size.height - ringDiameter) / 2f
                )
                val ringSize = Size(ringDiameter, ringDiameter)
                val strokeWidth = 14.dp.toPx()
                val ringStroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                val borderStroke = Stroke(width = 1.dp.toPx())
                val arcRadius = ringDiameter / 2f
                val tipDotRadius = 3.5.dp.toPx()

                val innerDiscRadius = (ringDiameter - strokeWidth) / 2f - 6.dp.toPx()
                val innerDiscBrush = Brush.verticalGradient(
                    colors = listOf(innerTopColor, innerBottomColor),
                    startY = centerOffset.y - innerDiscRadius,
                    endY = centerOffset.y + innerDiscRadius
                )
                val innerBorderColor = borderColor.copy(alpha = 0.7f)
                val trackRingColor = trackColor.copy(alpha = 0.75f)
                val arcBrush = Brush.linearGradient(
                    colors = listOf(arcStartColor, arcEndColor),
                    start = ringTopLeft,
                    end = Offset(ringTopLeft.x + ringDiameter, ringTopLeft.y + ringDiameter)
                )
                val tipDotColor = Color.White.copy(alpha = 0.9f)

                onDrawBehind {
                    val progress = progressProvider()
                    val litBeads = (progress * BEAD_COUNT).roundToInt()

                    // حبات المسبحة الـ 33 المحيطة بالقرص
                    for (i in 0 until BEAD_COUNT) {
                        val isLit = i < litBeads
                        drawCircle(
                            color = if (isLit) litBeadColor else beadInactiveColor,
                            radius = if (isLit) litBeadRadius else dimBeadRadius,
                            center = beadOffsets[i]
                        )
                    }

                    // القرص الداخلي المتدرج
                    drawCircle(
                        brush = innerDiscBrush,
                        radius = innerDiscRadius,
                        center = center
                    )
                    drawCircle(
                        color = innerBorderColor,
                        radius = innerDiscRadius,
                        center = center,
                        style = borderStroke
                    )

                    // مسار الحلقة الخلفي
                    drawArc(
                        color = trackRingColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = ringTopLeft,
                        size = ringSize,
                        style = ringStroke
                    )

                    // قوس التقدم المتدرج
                    val sweep = (progress * 360f).coerceIn(0f, 360f)
                    if (sweep > 0.5f) {
                        drawArc(
                            brush = arcBrush,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = ringTopLeft,
                            size = ringSize,
                            style = ringStroke
                        )

                        // نقطة مضيئة في مقدمة قوس التقدم
                        val tipAngleRad = ((-90.0 + sweep) * PI / 180.0)
                        val tipX = center.x + (arcRadius * cos(tipAngleRad)).toFloat()
                        val tipY = center.y + (arcRadius * sin(tipAngleRad)).toFloat()
                        drawCircle(
                            color = tipDotColor,
                            radius = tipDotRadius,
                            center = Offset(tipX, tipY)
                        )
                    }
                }
            }
    )
}

@Composable
private fun StealthBlackTasbeehOverlay(
    activeDhikrId: Long?,
    edgeGuardEnabled: Boolean,
    edgeGuardPx: Float,
    count: Int,
    inCycleCount: Int,
    target: Int,
    onTap: () -> Unit,
    onExit: () -> Unit
) {
    val density = LocalDensity.current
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
                animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
            )
        }
    }

    val glowRadiusPx = with(density) { 130.dp.toPx() }
    val marginPx = with(density) { 16.dp.toPx() }
    val stealthBottomGuardPx = with(density) { 36.dp.toPx() }
    val exitButtonGuardPx = with(density) { 10.dp.toPx() }
    var stealthTouchCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var exitButtonBounds by remember { mutableStateOf<Rect?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { stealthTouchCoords = it }
                .onSizeChanged { stealthSize = it }
                .pointerInput(activeDhikrId, edgeGuardEnabled) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val rootPos = stealthTouchCoords?.takeIf { it.isAttached }?.localToRoot(down.position)
                        val hitExitButton = rootPos != null &&
                            exitButtonBounds?.inflate(exitButtonGuardPx)?.contains(rootPos) == true
                        if (hitExitButton) return@awaitEachGesture

                        val x = down.position.x
                        val y = down.position.y
                        val withinSafeArea = !edgeGuardEnabled || (
                            x >= edgeGuardPx &&
                                x <= size.width - edgeGuardPx &&
                                y <= size.height - stealthBottomGuardPx
                            )
                        if (withinSafeArea) {
                            tapOffset = down.position
                            tapPulseSeq += 1
                            onTap()
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val currentTap = tapOffset
                val alpha = glowAlpha.value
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

            val currentTap = tapOffset
            if (currentTap != null) {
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
                                .onSizeChanged { counterLabelSize = it }
                                .graphicsLayer {
                                    alpha = (glowAlpha.value * 0.9f).coerceIn(0f, 1f)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = count.toString(),
                                fontSize = 48.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE0EFE7)
                            )
                            Text(
                                text = "$inCycleCount / $target",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFF9BE7C4)
                            )
                        }
                    }
                }
            }
        }

        IconButton(
            onClick = onExit,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
                .onGloballyPositioned { exitButtonBounds = it.boundsInRoot() }
        ) {
            Icon(
                imageVector = Icons.Rounded.FullscreenExit,
                contentDescription = "الخروج من الشاشة السوداء",
                tint = Color.White.copy(alpha = 0.22f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TasbeehQuickSettingsSheet(
    viewModel: MainViewModel,
    target: Int,
    onOpenCustomTarget: () -> Unit,
    onDismiss: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val extColors = SebhatyDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = extColors.cardSurface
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
                    onClick = onOpenCustomTarget,
                    label = { Text("عدد مخصص...") }
                )
            }

            HorizontalDivider(color = extColors.cardBorder)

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
                    if (enabled) onDismiss()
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

@Composable
private fun TopActionIcon(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val extColors = SebhatyDesign.colors
    Surface(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = extColors.cardSurface,
        border = BorderStroke(1.dp, extColors.cardBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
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
    val extColors = SebhatyDesign.colors
    var targetText by remember(initialTarget) { mutableStateOf(initialTarget.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = extColors.cardSurface,
        title = { Text(title, fontWeight = FontWeight.Bold) },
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
                    shape = RoundedCornerShape(14.dp),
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
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

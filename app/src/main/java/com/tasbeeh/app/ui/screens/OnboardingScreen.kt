package com.tasbeeh.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tasbeeh.app.reminders.ReminderScheduler
import com.tasbeeh.app.ui.theme.SebhatyDesign
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OnboardingScreen(
    onLocationGranted: () -> Unit = {},
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extColors = SebhatyDesign.colors

    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    var locationGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var exactAlarmGranted by remember {
        mutableStateOf(ReminderScheduler.canScheduleExactAlarms(context))
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        locationGranted = granted
        if (granted) {
            onLocationGranted()
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
                locationGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                exactAlarmGranted = ReminderScheduler.canScheduleExactAlarms(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        extColors.dialGlow.copy(alpha = if (extColors.isDark) 0.14f else 0.08f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            TasbeehBrandEmblem()

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "سبحتي",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Surface(
                    shape = CircleShape,
                    color = extColors.goldContainer,
                    border = BorderStroke(1.dp, extColors.gold.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "سكينة في الذكر • تعمل بدون إنترنت",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = extColors.onGoldContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }

                Text(
                    text = "سبحة إلكترونية هادئة وموثوقة مع تذكيرات ذكية لأذكار الصباح والمساء وتتبع مستمر لمواظبتك.",
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            PermissionCard(
                icon = Icons.Rounded.NotificationsActive,
                title = "إشعارات التذكير",
                description = "لتنبيهك بأذكار الصباح والمساء وتذكير المواظبة اليومي.",
                granted = notifGranted,
                buttonLabel = "السماح بالإشعارات",
                onRequest = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        notifGranted = true
                    }
                }
            )

            PermissionCard(
                icon = Icons.Rounded.Alarm,
                title = "دقة المنبهات",
                description = "لضمان وصول التذكير في موعده الدقيق حتى مع وضع توفير البطارية.",
                granted = exactAlarmGranted,
                buttonLabel = "تفعيل المنبه الدقيق",
                onRequest = {
                    ReminderScheduler.openExactAlarmSettings(context)
                    exactAlarmGranted = ReminderScheduler.canScheduleExactAlarms(context)
                }
            )

            PermissionCard(
                icon = Icons.Rounded.LocationOn,
                title = "الموقع التقريبي (اختياري)",
                description = "لحساب موعد غروب الشمس بدقة أوفلاين لأذكار المساء، أو يمكنك اختيار المحافظة يدويًا.",
                granted = locationGranted,
                buttonLabel = "تحديد الموقع تلقائيًا",
                onRequest = {
                    locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            )

            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onFinish,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(18.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
            ) {
                Text(
                    text = "ابدأ التسبيح",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "يمكنك تعديل جميع الأذونات والإعدادات لاحقًا في أي وقت",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TasbeehBrandEmblem() {
    val extColors = SebhatyDesign.colors
    val heroStart = extColors.heroStart
    val heroEnd = extColors.heroEnd
    val gold = extColors.gold

    Canvas(modifier = Modifier.size(96.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRadius = size.minDimension / 2f - 4.dp.toPx()

        // Ambient glow behind emblem
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(gold.copy(alpha = 0.28f), Color.Transparent),
                center = center,
                radius = size.minDimension / 2f
            ),
            radius = size.minDimension / 2f,
            center = center
        )

        // Core emerald medallion
        val coreRadius = outerRadius * 0.72f
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(heroStart, heroEnd),
                start = Offset(center.x - coreRadius, center.y - coreRadius),
                end = Offset(center.x + coreRadius, center.y + coreRadius)
            ),
            radius = coreRadius,
            center = center
        )

        // Delicate gold inner ring
        drawCircle(
            color = gold.copy(alpha = 0.7f),
            radius = coreRadius * 0.84f,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )

        // 12 symbolic tasbeeh beads orbiting the medallion
        val beadOrbitRadius = outerRadius * 0.90f
        val beadCount = 12
        for (i in 0 until beadCount) {
            val angleRad = (-90.0 + i * (360.0 / beadCount)) * PI / 180.0
            val bx = center.x + (beadOrbitRadius * cos(angleRad)).toFloat()
            val by = center.y + (beadOrbitRadius * sin(angleRad)).toFloat()
            val isCardinal = i % 3 == 0
            drawCircle(
                color = if (isCardinal) gold else gold.copy(alpha = 0.55f),
                radius = if (isCardinal) 3.6.dp.toPx() else 2.4.dp.toPx(),
                center = Offset(bx, by)
            )
        }

        // Center golden pearl motif
        drawCircle(
            color = Color(0xFFF7DF94),
            radius = 9.dp.toPx(),
            center = center
        )
        drawCircle(
            color = heroStart,
            radius = 4.dp.toPx(),
            center = center
        )
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    buttonLabel: String,
    onRequest: () -> Unit
) {
    val extColors = SebhatyDesign.colors
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (granted) extColors.success.copy(alpha = 0.45f) else extColors.cardBorder
        ),
        colors = CardDefaults.cardColors(containerColor = extColors.cardSurface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (granted) extColors.successContainer
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                        contentDescription = null,
                        tint = if (granted) extColors.success else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(23.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (granted) {
                            Surface(
                                shape = CircleShape,
                                color = extColors.successContainer
                            ) {
                                Text(
                                    text = "مُفعّل",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = extColors.success,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!granted) {
                FilledTonalButton(
                    onClick = onRequest,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = buttonLabel,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

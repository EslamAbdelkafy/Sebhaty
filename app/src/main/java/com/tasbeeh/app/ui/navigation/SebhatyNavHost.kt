package com.tasbeeh.app.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.tasbeeh.app.ui.screens.AdhkarScreen
import com.tasbeeh.app.ui.screens.OnboardingScreen
import com.tasbeeh.app.ui.screens.SettingsScreen
import com.tasbeeh.app.ui.screens.StatsScreen
import com.tasbeeh.app.ui.screens.TasbeehScreen
import com.tasbeeh.app.ui.theme.SebhatyDesign
import com.tasbeeh.app.ui.viewmodel.MainViewModel

sealed class SebhatyRoute(
    val route: String,
    val label: String,
    val icon: ImageVector? = null
) {
    data object Onboarding : SebhatyRoute("onboarding", "الترحيب")
    data object Tasbeeh : SebhatyRoute("tasbeeh", "التسبيح", Icons.Rounded.AutoAwesome)
    data object Adhkar : SebhatyRoute("adhkar", "الأذكار", Icons.Rounded.FormatListBulleted)
    data object Stats : SebhatyRoute("stats", "الإحصائيات", Icons.Rounded.BarChart)
    data object Settings : SebhatyRoute("settings", "الإعدادات", Icons.Rounded.Settings)
}

private val bottomNavItems = listOf(
    SebhatyRoute.Tasbeeh,
    SebhatyRoute.Adhkar,
    SebhatyRoute.Stats,
    SebhatyRoute.Settings
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SebhatyNavHost(
    viewModel: MainViewModel,
    initialOnboardingCompleted: Boolean
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isTasbeehImmersive by viewModel.isTasbeehImmersive.collectAsStateWithLifecycle()
    val extColors = SebhatyDesign.colors

    val isTasbeehRoute = currentDestination?.route == SebhatyRoute.Tasbeeh.route
    val isFullscreen = isTasbeehRoute && isTasbeehImmersive
    val showBottomBar = currentDestination?.route != SebhatyRoute.Onboarding.route && !isFullscreen

    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(isFullscreen, view) {
        val window = context.findActivity()?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        if (controller != null) {
            if (isFullscreen) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val startRoute = remember {
        if (initialOnboardingCompleted) {
            SebhatyRoute.Tasbeeh.route
        } else {
            SebhatyRoute.Onboarding.route
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = extColors.cardBorder.copy(alpha = 0.85f)
                    )
                    NavigationBar(
                        containerColor = extColors.cardSurface,
                        tonalElevation = 0.dp
                    ) {
                        bottomNavItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(SebhatyRoute.Tasbeeh.route) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    item.icon?.let { Icon(it, contentDescription = item.label) }
                                },
                                label = {
                                    Text(
                                        text = item.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = if (isFullscreen) Modifier else Modifier.padding(innerPadding),
            enterTransition = { fadeIn(animationSpec = tween(140)) },
            exitTransition = { fadeOut(animationSpec = tween(110)) },
            popEnterTransition = { fadeIn(animationSpec = tween(140)) },
            popExitTransition = { fadeOut(animationSpec = tween(110)) }
        ) {
            composable(SebhatyRoute.Onboarding.route) {
                OnboardingScreen(
                    onLocationGranted = {
                        viewModel.setLocationAuto(true)
                    },
                    onFinish = {
                        viewModel.completeOnboarding()
                        navController.navigate(SebhatyRoute.Tasbeeh.route) {
                            popUpTo(SebhatyRoute.Onboarding.route) { inclusive = true }
                        }
                    }
                )
            }
            composable(SebhatyRoute.Tasbeeh.route) {
                TasbeehScreen(
                    viewModel = viewModel,
                    onOpenAdhkarPicker = {
                        navController.navigate(SebhatyRoute.Adhkar.route) {
                            popUpTo(SebhatyRoute.Tasbeeh.route) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(SebhatyRoute.Adhkar.route) {
                AdhkarScreen(
                    viewModel = viewModel,
                    onDhikrSelected = {
                        navController.navigate(SebhatyRoute.Tasbeeh.route) {
                            popUpTo(SebhatyRoute.Tasbeeh.route) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(SebhatyRoute.Stats.route) {
                StatsScreen(viewModel = viewModel)
            }
            composable(SebhatyRoute.Settings.route) {
                SettingsScreen(viewModel = viewModel)
            }
        }
    }
}

package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppTab
import com.example.model.OverlayColorMath
import com.example.service.DimmerController
import com.example.ui.components.SleepTimerModalSheet
import com.example.ui.screens.DimmerScreen
import com.example.ui.screens.ModesScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.theme.NightLiteTheme
import com.example.viewmodel.DimmerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            NightLiteTheme {
                NightLiteApp()
            }
        }
    }
}

private data class NavItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NavigationItems = listOf(
    NavItem(AppTab.DIMMER, R.string.nav_dimmer, Icons.Rounded.Bedtime, Icons.Outlined.Bedtime),
    NavItem(AppTab.MODES, R.string.nav_modes, Icons.Rounded.Palette, Icons.Outlined.Palette),
    NavItem(AppTab.SCHEDULE, R.string.nav_schedule, Icons.Rounded.Schedule, Icons.Outlined.Schedule)
)

@Composable
fun NightLiteApp(
    viewModel: DimmerViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val inAppPreviewActive by viewModel.inAppPreviewActive.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissions()
    }

    // Refresh overlay & notification permissions every time user returns from Android Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    // Return to Dimmer home tab on system Back when browsing secondary tabs.
    BackHandler(enabled = uiState.activeTab != AppTab.DIMMER) {
        viewModel.selectTab(AppTab.DIMMER)
    }

    val openOverlaySettings = {
        runCatching {
            context.startActivity(DimmerController.buildOverlayPermissionIntent(context))
        }
        Unit
    }

    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // When system overlay permission isn't granted yet, allow gentle in-app dimming preview
    // (capped at 70% inside the app UI so controls always remain clearly visible).
    val previewColorTarget = if (!uiState.runtime.hasOverlayPermission && inAppPreviewActive) {
        Color(
            OverlayColorMath.computeOverlayArgb(
                dimLevel = uiState.settings.dimLevel.coerceAtMost(0.70f),
                warmth = uiState.settings.warmth,
                mode = uiState.settings.filterMode,
                maxDimLimit = 0.70f
            )
        )
    } else {
        Color.Transparent
    }
    val previewOverlayColor by animateColorAsState(
        targetValue = previewColorTarget,
        animationSpec = tween(durationMillis = if (uiState.settings.smoothFade) 280 else 0),
        label = "inAppPreviewOverlay"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 2.dp
                        ) {
                            NavigationItems.forEach { item ->
                                val selected = uiState.activeTab == item.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${item.tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            NavigationItems.forEach { item ->
                                val selected = uiState.activeTab == item.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("rail_${item.tab.route}")
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Crossfade(
                            targetState = uiState.activeTab,
                            animationSpec = tween(220),
                            label = "tabCrossfade"
                        ) { tab ->
                            when (tab) {
                                AppTab.DIMMER -> DimmerScreen(
                                    state = uiState,
                                    inAppPreviewActive = inAppPreviewActive,
                                    onTogglePower = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            uiState.runtime.hasOverlayPermission &&
                                            !uiState.runtime.isActive &&
                                            !uiState.runtime.hasNotificationPermission
                                        ) {
                                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        viewModel.togglePower()
                                    },
                                    onTogglePause30s = viewModel::togglePause30s,
                                    onGrantOverlayClick = openOverlaySettings,
                                    onDimChange = viewModel::setDimLevel,
                                    onDimStep = viewModel::stepDimLevel,
                                    onWarmthChange = viewModel::setWarmth,
                                    onWarmthStep = viewModel::stepWarmth,
                                    onApplyPreset = viewModel::applyPreset,
                                    onOpenSleepTimerSheet = viewModel::openSleepTimerSheet,
                                    onExtendSleepTimer = { viewModel.extendSleepTimer(15) },
                                    onCancelSleepTimer = viewModel::cancelSleepTimer,
                                    onOpenModesTab = { viewModel.selectTab(AppTab.MODES) }
                                )

                                AppTab.MODES -> ModesScreen(
                                    state = uiState,
                                    onSelectMode = viewModel::selectFilterMode,
                                    onWarmthChange = viewModel::setWarmth,
                                    onWarmthStep = viewModel::stepWarmth,
                                    onApplyPreset = viewModel::applyPreset,
                                    onOpenSavePresetDialog = viewModel::openCreatePresetDialog,
                                    onDismissSavePresetDialog = viewModel::dismissCreatePresetDialog,
                                    onConfirmSavePreset = viewModel::saveCurrentAsPreset,
                                    onDeleteCustomPreset = viewModel::deleteCustomPreset
                                )

                                AppTab.SCHEDULE -> ScheduleScreen(
                                    state = uiState,
                                    onSelectSleepTimer = { mins -> viewModel.setSleepTimer(mins) },
                                    onOpenCustomTimerSheet = viewModel::openSleepTimerSheet,
                                    onExtendSleepTimer = { viewModel.extendSleepTimer(15) },
                                    onCancelSleepTimer = viewModel::cancelSleepTimer,
                                    onUpdateSchedule = viewModel::updateSchedule,
                                    onSetMaxDimLimit = viewModel::setMaxDimLimit,
                                    onSetSmoothFade = viewModel::setSmoothFade,
                                    onSetHaptics = viewModel::setHapticsEnabled,
                                    onGrantOverlayClick = openOverlaySettings,
                                    onRequestNotificationPermission = requestNotifications,
                                    onResetDefaults = viewModel::resetDefaults
                                )
                            }
                        }
                    }
                }
            }
        }

        // Non-interactive in-app dimmer preview layer (only active when system overlay permission isn't granted yet).
        if (previewOverlayColor.alpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(previewOverlayColor)
            )
        }

        if (uiState.showSleepTimerSheet) {
            val dimmerActiveNow = if (uiState.runtime.hasOverlayPermission) {
                uiState.runtime.isActive
            } else {
                inAppPreviewActive
            }
            SleepTimerModalSheet(
                currentMinutes = uiState.settings.sleepTimerMinutes,
                isDimmerActive = dimmerActiveNow,
                hasActiveCountdown = uiState.runtime.sleepRemainingSec > 0,
                onDismiss = viewModel::dismissSleepTimerSheet,
                onConfirmTimer = { mins, startIfOff ->
                    if (startIfOff &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        uiState.runtime.hasOverlayPermission &&
                        !uiState.runtime.hasNotificationPermission
                    ) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    viewModel.setSleepTimer(mins, startDimmerIfOff = startIfOff)
                },
                onCancelTimer = viewModel::cancelSleepTimer
            )
        }
    }
}

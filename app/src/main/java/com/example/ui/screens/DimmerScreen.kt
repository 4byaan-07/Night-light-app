package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BuiltInPresets
import com.example.model.DimmerPreset
import com.example.model.DimmerUiState
import com.example.model.FilterMode
import com.example.model.OverlayColorMath
import com.example.ui.components.ActiveSleepTimerCard
import com.example.ui.components.FilterLivePreviewCard
import com.example.ui.components.NightAmbientBanner
import com.example.ui.components.PermissionCalloutCard
import com.example.ui.components.PowerDialButton
import com.example.ui.components.PrecisionSliderCard

@Composable
fun DimmerScreen(
    state: DimmerUiState,
    inAppPreviewActive: Boolean,
    onTogglePower: () -> Unit,
    onTogglePause30s: () -> Unit,
    onGrantOverlayClick: () -> Unit,
    onDimChange: (Float) -> Unit,
    onDimStep: (Float) -> Unit,
    onWarmthChange: (Float) -> Unit,
    onWarmthStep: (Float) -> Unit,
    onApplyPreset: (DimmerPreset) -> Unit,
    onOpenSleepTimerSheet: () -> Unit,
    onExtendSleepTimer: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onOpenModesTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val settings = state.settings
    val runtime = state.runtime
    val visuallyOn = if (runtime.hasOverlayPermission) runtime.isActive else inAppPreviewActive

    val statusLabel = when {
        runtime.hasOverlayPermission && runtime.isActive && runtime.isPaused ->
            stringResource(R.string.status_paused)
        runtime.hasOverlayPermission && runtime.isActive ->
            stringResource(R.string.status_active)
        !runtime.hasOverlayPermission && inAppPreviewActive ->
            stringResource(R.string.status_preview_only)
        else -> stringResource(R.string.status_standby)
    }

    val effectiveBrightness = (1f - settings.dimLevel).coerceIn(0.05f, 0.95f)
    val detailParts = mutableListOf(
        "${settings.filterMode.label} (${settings.filterMode.kelvinLabel})",
        "Screen ~${OverlayColorMath.formatPercent(effectiveBrightness)}"
    )
    if (runtime.sleepRemainingSec > 0) {
        detailParts.add("Timer ${OverlayColorMath.formatCountdown(runtime.sleepRemainingSec)}")
    } else if (runtime.isPaused && runtime.pauseRemainingSec > 0) {
        detailParts.add("Resumes in ${runtime.pauseRemainingSec}s")
    }

    val allQuickPresets = (BuiltInPresets + settings.customPresets).take(6)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 600.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Ultra-low brightness & blue-light shield",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AssistChip(
                    onClick = onOpenModesTab,
                    label = {
                        Text(
                            text = settings.filterMode.kelvinLabel,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        labelColor = MaterialTheme.colorScheme.primary,
                        leadingIconContentColor = MaterialTheme.colorScheme.primary
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.testTag("open_modes_chip")
                )
            }
        }

        item {
            NightAmbientBanner(
                statusLabel = statusLabel,
                isActive = visuallyOn,
                isPaused = runtime.isPaused,
                detailText = detailParts.joinToString("  ·  ")
            )
        }

        item {
            AnimatedVisibility(
                visible = !runtime.hasOverlayPermission,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                PermissionCalloutCard(onGrantClick = onGrantOverlayClick)
            }
        }

        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                PowerDialButton(
                    isOn = visuallyOn,
                    isPaused = runtime.isPaused,
                    dimLevel = settings.dimLevel,
                    maxDimLimit = settings.maxDimLimit,
                    mode = settings.filterMode,
                    onToggle = {
                        if (settings.hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onTogglePower()
                    }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = {
                            if (settings.hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onTogglePause30s()
                        },
                        enabled = visuallyOn,
                        label = {
                            Text(
                                text = when {
                                    runtime.isPaused -> "Resume (${runtime.pauseRemainingSec}s)"
                                    else -> "Pause 30s"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (runtime.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            leadingIconContentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("pause_30s_button")
                    )

                    AssistChip(
                        onClick = onOpenSleepTimerSheet,
                        label = {
                            Text(
                                text = when {
                                    runtime.sleepRemainingSec > 0 ->
                                        OverlayColorMath.formatCountdown(runtime.sleepRemainingSec)
                                    settings.sleepTimerMinutes > 0 ->
                                        "Timer ${OverlayColorMath.formatDurationShort(settings.sleepTimerMinutes)}"
                                    settings.scheduleEnabled ->
                                        OverlayColorMath.formatTime12h(
                                            settings.scheduleStartHour,
                                            settings.scheduleStartMinute
                                        )
                                    else -> "Sleep Timer"
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (runtime.sleepRemainingSec > 0 || settings.sleepTimerMinutes > 0) {
                                    Icons.Rounded.Timer
                                } else if (settings.scheduleEnabled) {
                                    Icons.Rounded.Schedule
                                } else {
                                    Icons.Rounded.Timer
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (runtime.sleepRemainingSec > 0 || settings.sleepTimerMinutes > 0 || settings.scheduleEnabled) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            labelColor = if (runtime.sleepRemainingSec > 0 || settings.sleepTimerMinutes > 0 || settings.scheduleEnabled) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            leadingIconContentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("timer_shortcut_chip")
                    )
                }
            }
        }

        item {
            AnimatedVisibility(
                visible = runtime.sleepRemainingSec > 0,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                ActiveSleepTimerCard(
                    remainingSec = runtime.sleepRemainingSec,
                    totalSec = runtime.sleepTotalSec,
                    onExtend15m = onExtendSleepTimer,
                    onCancel = onCancelSleepTimer
                )
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Quick Presets",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allQuickPresets.forEach { preset ->
                        val selected = settings.activePresetId == preset.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (settings.hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onApplyPreset(preset)
                            },
                            label = { Text(preset.name) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (preset.filterMode == FilterMode.PURE_DIM) {
                                        Icons.Rounded.Bedtime
                                    } else {
                                        Icons.Rounded.WbSunny
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                labelColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("preset_chip_${preset.id}")
                        )
                    }
                }
            }
        }

        item {
            PrecisionSliderCard(
                title = "Dim Level",
                subtitle = "Safety limit capped at ${OverlayColorMath.formatPercent(settings.maxDimLimit)}",
                valueLabel = OverlayColorMath.formatPercent(settings.dimLevel),
                value = settings.dimLevel,
                valueRange = OverlayColorMath.MIN_DIM..settings.maxDimLimit,
                onValueChange = onDimChange,
                onDecrement = { onDimStep(-0.05f) },
                onIncrement = { onDimStep(0.05f) },
                decrementCd = stringResource(R.string.cd_decrease_dim),
                incrementCd = stringResource(R.string.cd_increase_dim),
                sliderTestTag = "dim_level_slider"
            )
        }

        item {
            PrecisionSliderCard(
                title = "Warmth & Tint",
                subtitle = "${settings.filterMode.label} filter strength",
                valueLabel = OverlayColorMath.formatPercent(settings.warmth),
                value = settings.warmth,
                valueRange = 0f..1f,
                onValueChange = onWarmthChange,
                onDecrement = { onWarmthStep(-0.05f) },
                onIncrement = { onWarmthStep(0.05f) },
                decrementCd = stringResource(R.string.cd_decrease_warmth),
                incrementCd = stringResource(R.string.cd_increase_warmth),
                sliderTestTag = "warmth_slider",
                accentColor = MaterialTheme.colorScheme.secondary
            )
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterLivePreviewCard(
                    dimLevel = settings.dimLevel,
                    warmth = settings.warmth,
                    mode = settings.filterMode,
                    maxDimLimit = settings.maxDimLimit
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = "Tip: Pull down Android Quick Settings and tap Edit to add the Night Lite tile for one-tap dimming from any screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

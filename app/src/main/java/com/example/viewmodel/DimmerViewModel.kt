package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DimmerPreferencesRepository
import com.example.model.AppTab
import com.example.model.DimmerPreset
import com.example.model.DimmerUiState
import com.example.model.FilterMode
import com.example.model.OverlayColorMath
import com.example.service.DimmerController
import com.example.service.ScheduleScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class DimmerViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = DimmerPreferencesRepository.getInstance(appContext)

    private val _activeTab = MutableStateFlow(AppTab.DIMMER)
    private val _showCreatePresetDialog = MutableStateFlow(false)
    private val _showSleepTimerSheet = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _previewActive = MutableStateFlow(false)
    private var previewTimerJob: Job? = null

    val uiState: StateFlow<DimmerUiState> = combine(
        repository.settingsFlow,
        DimmerController.runtimeState,
        _activeTab,
        _showCreatePresetDialog,
        combine(_showSleepTimerSheet, _statusMessage) { sheet, msg -> sheet to msg }
    ) { settings, runtime, tab, showDialog, (showTimerSheet, message) ->
        DimmerUiState(
            settings = settings,
            runtime = runtime,
            activeTab = tab,
            showCreatePresetDialog = showDialog,
            showSleepTimerSheet = showTimerSheet,
            statusMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DimmerUiState()
    )

    val inAppPreviewActive: StateFlow<Boolean> = _previewActive

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        DimmerController.refreshPermissions(appContext)
        val hasOverlay = DimmerController.hasOverlayPermission(appContext)
        if (hasOverlay && _previewActive.value) {
            // Seamlessly promote in-app preview to the real system overlay once permission is granted.
            previewTimerJob?.cancel()
            _previewActive.value = false
            DimmerController.startOrUpdateOverlay(appContext)
        }
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun togglePower() {
        val hasOverlay = DimmerController.hasOverlayPermission(appContext)
        if (!hasOverlay) {
            val nextPreview = !_previewActive.value
            _previewActive.value = nextPreview
            if (nextPreview) {
                val mins = uiState.value.settings.sleepTimerMinutes
                if (mins > 0) {
                    startPreviewSleepTimer(mins)
                    _statusMessage.value = "Preview on · turns off in ${OverlayColorMath.formatDurationLabel(mins)}"
                } else {
                    _statusMessage.value = "Preview active in-app. Grant Display over other apps for system-wide dimming."
                }
            } else {
                stopPreviewSleepTimer()
                _statusMessage.value = "Preview turned off."
            }
            return
        }

        stopPreviewSleepTimer()
        _previewActive.value = false
        if (DimmerController.runtimeState.value.isActive) {
            DimmerController.stopOverlay(appContext)
        } else {
            DimmerController.startOrUpdateOverlay(appContext)
        }
    }

    fun togglePause30s() {
        if (!DimmerController.hasOverlayPermission(appContext)) {
            if (_previewActive.value) {
                _previewActive.value = false
                stopPreviewSleepTimer()
                _statusMessage.value = "Preview paused."
            }
            return
        }
        if (DimmerController.runtimeState.value.isActive) {
            DimmerController.togglePause30s(appContext)
        }
    }

    fun setDimLevel(level: Float) {
        viewModelScope.launch {
            repository.setDimLevel(level)
        }
    }

    fun stepDimLevel(delta: Float) {
        val current = uiState.value.settings
        val next = (current.dimLevel + delta).coerceIn(0.05f, current.maxDimLimit)
        setDimLevel(next)
    }

    fun setWarmth(warmth: Float) {
        viewModelScope.launch {
            repository.setWarmth(warmth)
        }
    }

    fun stepWarmth(delta: Float) {
        val current = uiState.value.settings.warmth
        setWarmth((current + delta).coerceIn(0f, 1f))
    }

    fun selectFilterMode(mode: FilterMode) {
        viewModelScope.launch {
            repository.setFilterMode(mode, applyDefaultWarmth = true)
            _statusMessage.value = "${mode.label} (${mode.kelvinLabel}) selected"
        }
    }

    fun applyPreset(preset: DimmerPreset) {
        viewModelScope.launch {
            repository.applyPreset(preset)
            _statusMessage.value = "Applied ${preset.name}"
        }
    }

    fun openCreatePresetDialog() {
        _showCreatePresetDialog.value = true
    }

    fun dismissCreatePresetDialog() {
        _showCreatePresetDialog.value = false
    }

    fun openSleepTimerSheet() {
        _showSleepTimerSheet.value = true
    }

    fun dismissSleepTimerSheet() {
        _showSleepTimerSheet.value = false
    }

    fun saveCurrentAsPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val current = uiState.value.settings
        val preset = DimmerPreset(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = trimmed.take(24),
            dimLevel = current.dimLevel,
            warmth = current.warmth,
            modeId = current.filterModeId,
            isCustom = true
        )
        viewModelScope.launch {
            repository.addCustomPreset(preset)
            _showCreatePresetDialog.value = false
            _statusMessage.value = "Saved preset \"${preset.name}\""
        }
    }

    fun deleteCustomPreset(presetId: String) {
        viewModelScope.launch {
            repository.deleteCustomPreset(presetId)
            _statusMessage.value = "Preset removed"
        }
    }

    fun setSleepTimer(minutes: Int, startDimmerIfOff: Boolean = false) {
        val clamped = minutes.coerceIn(0, 240)
        viewModelScope.launch {
            repository.setSleepTimerMinutes(clamped)
            _showSleepTimerSheet.value = false

            val hasOverlay = DimmerController.hasOverlayPermission(appContext)
            if (clamped <= 0) {
                stopPreviewSleepTimer()
                DimmerController.notifySleepTimerUpdated(appContext, 0)
                _statusMessage.value = "Sleep timer cancelled"
                return@launch
            }

            val label = OverlayColorMath.formatDurationLabel(clamped)
            val endClock = OverlayColorMath.formatEndTime12h(clamped * 60)

            if (hasOverlay) {
                val isCurrentlyActive = DimmerController.runtimeState.value.isActive
                if (isCurrentlyActive) {
                    DimmerController.notifySleepTimerUpdated(appContext, clamped)
                    _statusMessage.value = "Dimmer will turn off in $label ($endClock)"
                } else if (startDimmerIfOff) {
                    DimmerController.startOrUpdateOverlay(appContext)
                    _statusMessage.value = "Dimmer started · off in $label ($endClock)"
                } else {
                    _statusMessage.value = "Sleep timer armed for $label · starts with dimmer"
                }
            } else {
                if (_previewActive.value) {
                    startPreviewSleepTimer(clamped)
                    _statusMessage.value = "Preview will turn off in $label ($endClock)"
                } else if (startDimmerIfOff) {
                    _previewActive.value = true
                    startPreviewSleepTimer(clamped)
                    _statusMessage.value = "Preview started · off in $label ($endClock)"
                } else {
                    _statusMessage.value = "Sleep timer armed for $label · starts with dimmer"
                }
            }
        }
    }

    fun extendSleepTimer(extraMinutes: Int = 15) {
        val addSec = extraMinutes.coerceAtLeast(1) * 60
        val hasOverlay = DimmerController.hasOverlayPermission(appContext)
        if (hasOverlay && DimmerController.runtimeState.value.isActive) {
            DimmerController.extendSleepTimer(appContext, extraMinutes)
            _statusMessage.value = "Added +${extraMinutes} min to sleep timer"
        } else if (_previewActive.value) {
            val currentRemaining = DimmerController.runtimeState.value.sleepRemainingSec
            val currentTotal = DimmerController.runtimeState.value.sleepTotalSec
            val nextRemaining = currentRemaining + addSec
            val nextTotal = maxOf(currentTotal + addSec, nextRemaining)
            DimmerController.updateSleepRemaining(nextRemaining, nextTotal)
            if (previewTimerJob?.isActive != true) {
                launchPreviewTimerLoop()
            }
            _statusMessage.value = "Added +${extraMinutes} min to sleep timer"
        }
    }

    fun cancelSleepTimer() {
        setSleepTimer(0)
    }

    private fun startPreviewSleepTimer(minutes: Int) {
        previewTimerJob?.cancel()
        if (minutes <= 0) {
            DimmerController.updateSleepRemaining(0, 0)
            return
        }
        val totalSec = minutes * 60
        DimmerController.updateSleepRemaining(totalSec, totalSec)
        launchPreviewTimerLoop()
    }

    private fun launchPreviewTimerLoop() {
        previewTimerJob?.cancel()
        previewTimerJob = viewModelScope.launch {
            while (DimmerController.runtimeState.value.sleepRemainingSec > 0 && _previewActive.value) {
                delay(1_000L)
                val next = DimmerController.runtimeState.value.sleepRemainingSec - 1
                DimmerController.updateSleepRemaining(next)
            }
            if (_previewActive.value) {
                _previewActive.value = false
                DimmerController.updateSleepRemaining(0, 0)
                _statusMessage.value = "Sleep timer finished · dimmer turned off"
            }
        }
    }

    private fun stopPreviewSleepTimer() {
        previewTimerJob?.cancel()
        previewTimerJob = null
        if (!DimmerController.runtimeState.value.isActive) {
            DimmerController.updateSleepRemaining(0, 0)
        }
    }

    fun updateSchedule(
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ) {
        viewModelScope.launch {
            repository.setSchedule(enabled, startHour, startMinute, endHour, endMinute)
            val updated = repository.getSettings()
            ScheduleScheduler.syncSchedule(appContext, updated)
            _statusMessage.value = if (enabled) {
                "Daily bedtime schedule enabled"
            } else {
                "Schedule turned off"
            }
        }
    }

    fun setMaxDimLimit(limit: Float) {
        viewModelScope.launch {
            repository.setMaxDimLimit(limit)
        }
    }

    fun setSmoothFade(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSmoothFade(enabled)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setHapticsEnabled(enabled)
        }
    }

    fun resetDefaults() {
        viewModelScope.launch {
            stopPreviewSleepTimer()
            repository.resetDefaults()
            val updated = repository.getSettings()
            ScheduleScheduler.syncSchedule(appContext, updated)
            DimmerController.notifySleepTimerUpdated(appContext, 0)
            _statusMessage.value = "Defaults restored"
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }
}

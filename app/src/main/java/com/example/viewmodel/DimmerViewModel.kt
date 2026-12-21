package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DimmerPreferencesRepository
import com.example.model.AppTab
import com.example.model.DimmerPreset
import com.example.model.DimmerUiState
import com.example.model.FilterMode
import com.example.service.DimmerController
import com.example.service.ScheduleScheduler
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
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _previewActive = MutableStateFlow(false)

    val uiState: StateFlow<DimmerUiState> = combine(
        repository.settingsFlow,
        DimmerController.runtimeState,
        _activeTab,
        _showCreatePresetDialog,
        _statusMessage
    ) { settings, runtime, tab, showDialog, message ->
        DimmerUiState(
            settings = settings,
            runtime = runtime,
            activeTab = tab,
            showCreatePresetDialog = showDialog,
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
            _statusMessage.value = if (nextPreview) {
                "Preview active in-app. Grant Display over other apps for system-wide dimming."
            } else {
                "Preview turned off."
            }
            return
        }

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

    fun setSleepTimer(minutes: Int) {
        viewModelScope.launch {
            repository.setSleepTimerMinutes(minutes)
            DimmerController.notifySleepTimerUpdated(appContext, minutes)
            _statusMessage.value = if (minutes > 0) {
                "Sleep timer set for $minutes min"
            } else {
                "Sleep timer cleared"
            }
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

package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DimmerPreset
import com.example.model.DimmerSettings
import com.example.model.FilterMode
import com.example.model.OverlayColorMath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.nightLiteDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "night_lite_preferences"
)

class DimmerPreferencesRepository(private val context: Context) {

    private object Keys {
        val DIM_LEVEL = floatPreferencesKey("dim_level")
        val WARMTH = floatPreferencesKey("warmth")
        val FILTER_MODE = stringPreferencesKey("filter_mode")
        val MAX_DIM_LIMIT = floatPreferencesKey("max_dim_limit")
        val SLEEP_TIMER_MINUTES = intPreferencesKey("sleep_timer_minutes")
        val SCHEDULE_ENABLED = booleanPreferencesKey("schedule_enabled")
        val SCHEDULE_START_HOUR = intPreferencesKey("schedule_start_hour")
        val SCHEDULE_START_MINUTE = intPreferencesKey("schedule_start_minute")
        val SCHEDULE_END_HOUR = intPreferencesKey("schedule_end_hour")
        val SCHEDULE_END_MINUTE = intPreferencesKey("schedule_end_minute")
        val SMOOTH_FADE = booleanPreferencesKey("smooth_fade")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val CUSTOM_PRESETS = stringPreferencesKey("custom_presets")
        val ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
    }

    val settingsFlow: Flow<DimmerSettings> = context.nightLiteDataStore.data.map { prefs ->
        val maxLimit = (prefs[Keys.MAX_DIM_LIMIT] ?: 0.90f).coerceIn(0.70f, OverlayColorMath.ABSOLUTE_MAX_DIM)
        val dimLevel = (prefs[Keys.DIM_LEVEL] ?: 0.50f).coerceIn(OverlayColorMath.MIN_DIM, maxLimit)
        DimmerSettings(
            dimLevel = dimLevel,
            warmth = (prefs[Keys.WARMTH] ?: 0.55f).coerceIn(0f, 1f),
            filterModeId = prefs[Keys.FILTER_MODE] ?: FilterMode.AMBER_CANDLE.id,
            maxDimLimit = maxLimit,
            sleepTimerMinutes = (prefs[Keys.SLEEP_TIMER_MINUTES] ?: 0).coerceAtLeast(0),
            scheduleEnabled = prefs[Keys.SCHEDULE_ENABLED] ?: false,
            scheduleStartHour = (prefs[Keys.SCHEDULE_START_HOUR] ?: 22).coerceIn(0, 23),
            scheduleStartMinute = (prefs[Keys.SCHEDULE_START_MINUTE] ?: 0).coerceIn(0, 59),
            scheduleEndHour = (prefs[Keys.SCHEDULE_END_HOUR] ?: 7).coerceIn(0, 23),
            scheduleEndMinute = (prefs[Keys.SCHEDULE_END_MINUTE] ?: 0).coerceIn(0, 59),
            smoothFade = prefs[Keys.SMOOTH_FADE] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            customPresets = decodePresets(prefs[Keys.CUSTOM_PRESETS]),
            activePresetId = prefs[Keys.ACTIVE_PRESET_ID]?.takeIf { it.isNotEmpty() } ?: "preset_bedtime"
        )
    }

    suspend fun getSettings(): DimmerSettings = settingsFlow.first()

    suspend fun setDimLevel(value: Float) {
        context.nightLiteDataStore.edit { prefs ->
            val maxLimit = (prefs[Keys.MAX_DIM_LIMIT] ?: 0.90f).coerceIn(0.70f, OverlayColorMath.ABSOLUTE_MAX_DIM)
            prefs[Keys.DIM_LEVEL] = value.coerceIn(OverlayColorMath.MIN_DIM, maxLimit)
            prefs[Keys.ACTIVE_PRESET_ID] = ""
        }
    }

    suspend fun setWarmth(value: Float) {
        context.nightLiteDataStore.edit { prefs ->
            prefs[Keys.WARMTH] = value.coerceIn(0f, 1f)
            prefs[Keys.ACTIVE_PRESET_ID] = ""
        }
    }

    suspend fun setFilterMode(mode: FilterMode, applyDefaultWarmth: Boolean = false) {
        context.nightLiteDataStore.edit { prefs ->
            prefs[Keys.FILTER_MODE] = mode.id
            if (applyDefaultWarmth) {
                prefs[Keys.WARMTH] = mode.defaultWarmth
            }
            prefs[Keys.ACTIVE_PRESET_ID] = ""
        }
    }

    suspend fun applyPreset(preset: DimmerPreset) {
        context.nightLiteDataStore.edit { prefs ->
            val maxLimit = (prefs[Keys.MAX_DIM_LIMIT] ?: 0.90f).coerceIn(0.70f, OverlayColorMath.ABSOLUTE_MAX_DIM)
            prefs[Keys.DIM_LEVEL] = preset.dimLevel.coerceIn(OverlayColorMath.MIN_DIM, maxLimit)
            prefs[Keys.WARMTH] = preset.warmth.coerceIn(0f, 1f)
            prefs[Keys.FILTER_MODE] = preset.modeId
            prefs[Keys.ACTIVE_PRESET_ID] = preset.id
        }
    }

    suspend fun setMaxDimLimit(limit: Float) {
        val safeLimit = limit.coerceIn(0.70f, OverlayColorMath.ABSOLUTE_MAX_DIM)
        context.nightLiteDataStore.edit { prefs ->
            prefs[Keys.MAX_DIM_LIMIT] = safeLimit
            val currentDim = prefs[Keys.DIM_LEVEL] ?: 0.50f
            if (currentDim > safeLimit) {
                prefs[Keys.DIM_LEVEL] = safeLimit
            }
        }
    }

    suspend fun setSleepTimerMinutes(minutes: Int) {
        context.nightLiteDataStore.edit { prefs ->
            prefs[Keys.SLEEP_TIMER_MINUTES] = minutes.coerceAtLeast(0)
        }
    }

    suspend fun setSchedule(
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ) {
        context.nightLiteDataStore.edit { prefs ->
            prefs[Keys.SCHEDULE_ENABLED] = enabled
            prefs[Keys.SCHEDULE_START_HOUR] = startHour.coerceIn(0, 23)
            prefs[Keys.SCHEDULE_START_MINUTE] = startMinute.coerceIn(0, 59)
            prefs[Keys.SCHEDULE_END_HOUR] = endHour.coerceIn(0, 23)
            prefs[Keys.SCHEDULE_END_MINUTE] = endMinute.coerceIn(0, 59)
        }
    }

    suspend fun setSmoothFade(enabled: Boolean) {
        context.nightLiteDataStore.edit { prefs ->
            prefs[Keys.SMOOTH_FADE] = enabled
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.nightLiteDataStore.edit { prefs ->
            prefs[Keys.HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun addCustomPreset(preset: DimmerPreset) {
        context.nightLiteDataStore.edit { prefs ->
            val current = decodePresets(prefs[Keys.CUSTOM_PRESETS]).toMutableList()
            current.add(0, preset)
            prefs[Keys.CUSTOM_PRESETS] = encodePresets(current.take(12))
            prefs[Keys.ACTIVE_PRESET_ID] = preset.id
        }
    }

    suspend fun deleteCustomPreset(presetId: String) {
        context.nightLiteDataStore.edit { prefs ->
            val updated = decodePresets(prefs[Keys.CUSTOM_PRESETS]).filterNot { it.id == presetId }
            prefs[Keys.CUSTOM_PRESETS] = encodePresets(updated)
            if (prefs[Keys.ACTIVE_PRESET_ID] == presetId) {
                prefs[Keys.ACTIVE_PRESET_ID] = ""
            }
        }
    }

    suspend fun resetDefaults() {
        context.nightLiteDataStore.edit { prefs ->
            prefs[Keys.DIM_LEVEL] = 0.50f
            prefs[Keys.WARMTH] = 0.55f
            prefs[Keys.FILTER_MODE] = FilterMode.AMBER_CANDLE.id
            prefs[Keys.MAX_DIM_LIMIT] = 0.90f
            prefs[Keys.SLEEP_TIMER_MINUTES] = 0
            prefs[Keys.SCHEDULE_ENABLED] = false
            prefs[Keys.SCHEDULE_START_HOUR] = 22
            prefs[Keys.SCHEDULE_START_MINUTE] = 0
            prefs[Keys.SCHEDULE_END_HOUR] = 7
            prefs[Keys.SCHEDULE_END_MINUTE] = 0
            prefs[Keys.SMOOTH_FADE] = true
            prefs[Keys.HAPTICS_ENABLED] = true
            prefs[Keys.ACTIVE_PRESET_ID] = "preset_bedtime"
        }
    }

    private fun encodePresets(presets: List<DimmerPreset>): String {
        return presets.joinToString(separator = RECORD_SEP) { preset ->
            val safeName = preset.name
                .replace(FIELD_SEP, " ")
                .replace(RECORD_SEP, " ")
                .trim()
                .ifEmpty { "Custom" }
            listOf(
                preset.id,
                safeName,
                preset.dimLevel.toString(),
                preset.warmth.toString(),
                preset.modeId
            ).joinToString(FIELD_SEP)
        }
    }

    private fun decodePresets(raw: String?): List<DimmerPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { entry ->
            val parts = entry.split(FIELD_SEP)
            if (parts.size < 5) return@mapNotNull null
            val dim = parts[2].toFloatOrNull() ?: return@mapNotNull null
            val warmth = parts[3].toFloatOrNull() ?: return@mapNotNull null
            DimmerPreset(
                id = parts[0],
                name = parts[1],
                dimLevel = dim.coerceIn(OverlayColorMath.MIN_DIM, OverlayColorMath.ABSOLUTE_MAX_DIM),
                warmth = warmth.coerceIn(0f, 1f),
                modeId = FilterMode.fromId(parts[4]).id,
                isCustom = true
            )
        }
    }

    companion object {
        private const val RECORD_SEP = ";;;"
        private const val FIELD_SEP = ":::"

        @Volatile
        private var instance: DimmerPreferencesRepository? = null

        fun getInstance(context: Context): DimmerPreferencesRepository {
            return instance ?: synchronized(this) {
                instance ?: DimmerPreferencesRepository(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}

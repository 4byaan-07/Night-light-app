package com.example.model

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

enum class AppTab(val route: String) {
    DIMMER("dimmer"),
    MODES("modes"),
    SCHEDULE("schedule")
}

enum class FilterMode(
    val id: String,
    val label: String,
    val subtitle: String,
    val kelvinLabel: String,
    val tintHex: Long,
    val defaultWarmth: Float
) {
    PURE_DIM(
        id = "pure_dim",
        label = "Pure Dim",
        subtitle = "Neutral OLED black layer for maximum battery saving",
        kelvinLabel = "OLED",
        tintHex = 0xFF000000,
        defaultWarmth = 0f
    ),
    AMBER_CANDLE(
        id = "amber_candle",
        label = "Candle",
        subtitle = "Deep warm amber blocking harsh blue wavelengths",
        kelvinLabel = "2200K",
        tintHex = 0xFF6B2B04,
        defaultWarmth = 0.65f
    ),
    WARM_SUNSET(
        id = "warm_sunset",
        label = "Sunset",
        subtitle = "Balanced warm reading tone with crisp text clarity",
        kelvinLabel = "3000K",
        tintHex = 0xFF5C3312,
        defaultWarmth = 0.42f
    ),
    DEEP_RED(
        id = "deep_red",
        label = "Night Vision",
        subtitle = "Deep crimson light ideal for astronomy and bedrooms",
        kelvinLabel = "650nm",
        tintHex = 0xFF5E0602,
        defaultWarmth = 0.78f
    ),
    FOREST_SAGE(
        id = "forest_sage",
        label = "Quiet Sage",
        subtitle = "Low-glare muted olive tint for late-night reading",
        kelvinLabel = "4200K",
        tintHex = 0xFF142919,
        defaultWarmth = 0.45f
    );

    val previewColor: Color
        get() = Color(tintHex)

    companion object {
        fun fromId(id: String?): FilterMode =
            entries.firstOrNull { it.id == id } ?: AMBER_CANDLE
    }
}

data class DimmerPreset(
    val id: String,
    val name: String,
    val dimLevel: Float,      // 0.05f .. 0.90f
    val warmth: Float,        // 0.0f .. 1.0f
    val modeId: String,
    val isCustom: Boolean = false
) {
    val filterMode: FilterMode
        get() = FilterMode.fromId(modeId)
}

val BuiltInPresets: List<DimmerPreset> = listOf(
    DimmerPreset(
        id = "preset_reading",
        name = "Reading",
        dimLevel = 0.30f,
        warmth = 0.38f,
        modeId = FilterMode.WARM_SUNSET.id
    ),
    DimmerPreset(
        id = "preset_bedtime",
        name = "Bedtime",
        dimLevel = 0.58f,
        warmth = 0.65f,
        modeId = FilterMode.AMBER_CANDLE.id
    ),
    DimmerPreset(
        id = "preset_ultra",
        name = "Ultra Dark",
        dimLevel = 0.82f,
        warmth = 0.15f,
        modeId = FilterMode.PURE_DIM.id
    ),
    DimmerPreset(
        id = "preset_astronomy",
        name = "Astronomy",
        dimLevel = 0.74f,
        warmth = 0.82f,
        modeId = FilterMode.DEEP_RED.id
    )
)

data class DimmerSettings(
    val dimLevel: Float = 0.50f,           // 0.05f .. maxDimLimit
    val warmth: Float = 0.55f,             // 0.0f .. 1.0f
    val filterModeId: String = FilterMode.AMBER_CANDLE.id,
    val maxDimLimit: Float = 0.90f,        // safety cap: 0.75f, 0.85f, or 0.90f
    val sleepTimerMinutes: Int = 0,        // 0 = off
    val scheduleEnabled: Boolean = false,
    val scheduleStartHour: Int = 22,
    val scheduleStartMinute: Int = 0,
    val scheduleEndHour: Int = 7,
    val scheduleEndMinute: Int = 0,
    val smoothFade: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val customPresets: List<DimmerPreset> = emptyList(),
    val activePresetId: String? = "preset_bedtime"
) {
    val filterMode: FilterMode
        get() = FilterMode.fromId(filterModeId)
}

data class DimmerRuntimeState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val pauseRemainingSec: Int = 0,
    val sleepRemainingSec: Int = 0,
    val sleepTotalSec: Int = 0,
    val hasOverlayPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true
)

data class DimmerUiState(
    val settings: DimmerSettings = DimmerSettings(),
    val runtime: DimmerRuntimeState = DimmerRuntimeState(),
    val activeTab: AppTab = AppTab.DIMMER,
    val showCreatePresetDialog: Boolean = false,
    val showSleepTimerSheet: Boolean = false,
    val statusMessage: String? = null
)

object OverlayColorMath {
    const val MIN_DIM = 0.05f
    const val ABSOLUTE_MAX_DIM = 0.90f

    /**
     * Computes the exact ARGB color rendered over the display by the overlay window
     * and the in-app preview. Alpha is strictly capped at [maxDimLimit] (never > 0.90f)
     * so users can never black out their display completely.
     */
    fun computeOverlayArgb(
        dimLevel: Float,
        warmth: Float,
        mode: FilterMode,
        maxDimLimit: Float = ABSOLUTE_MAX_DIM
    ): Int {
        val clampedMax = maxDimLimit.coerceIn(0.60f, ABSOLUTE_MAX_DIM)
        val alphaFloat = dimLevel.coerceIn(MIN_DIM, clampedMax)
        val alpha = (alphaFloat * 255f).roundToInt().coerceIn(0, 230)

        val tintWeight = if (mode == FilterMode.PURE_DIM) {
            (warmth * 0.25f).coerceIn(0f, 0.25f)
        } else {
            warmth.coerceIn(0f, 1f)
        }

        val targetRgb = if (mode == FilterMode.PURE_DIM && warmth > 0.01f) {
            0xFF5A2B0A.toInt() // subtle warm ember tint when user lifts warmth on Pure Dim
        } else {
            mode.tintHex.toInt()
        }

        val r = (AndroidColor.red(targetRgb) * tintWeight).roundToInt().coerceIn(0, 255)
        val g = (AndroidColor.green(targetRgb) * tintWeight).roundToInt().coerceIn(0, 255)
        val b = (AndroidColor.blue(targetRgb) * tintWeight).roundToInt().coerceIn(0, 255)

        return AndroidColor.argb(alpha, r, g, b)
    }

    fun formatPercent(value: Float): String = "${(value * 100f).roundToInt()}%"

    fun formatCountdown(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format("%02d:%02d", mins, secs)
        }
    }

    fun formatTime12h(hour: Int, minute: Int): String {
        val period = if (hour < 12) "AM" else "PM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return String.format("%d:%02d %s", displayHour, minute, period)
    }

    fun formatDurationLabel(minutes: Int): String {
        if (minutes <= 0) return "Off"
        val hours = minutes / 60
        val mins = minutes % 60
        return when {
            hours == 0 -> "$mins min"
            mins == 0 && hours == 1 -> "1 hr"
            mins == 0 -> "$hours hrs"
            else -> "${hours}h ${mins}m"
        }
    }

    fun formatDurationShort(minutes: Int): String {
        if (minutes <= 0) return "Off"
        val hours = minutes / 60
        val mins = minutes % 60
        return when {
            hours == 0 -> "${mins}m"
            mins == 0 -> "${hours}h"
            else -> "${hours}h ${mins}m"
        }
    }

    fun formatEndTime12h(secondsFromNow: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.SECOND, secondsFromNow.coerceAtLeast(0))
        return formatTime12h(
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MINUTE)
        )
    }
}

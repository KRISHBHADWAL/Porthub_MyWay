package dev.porthub.device

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.view.Display
import dev.porthub.ports.OptionSpec
import dev.porthub.ports.Performance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs

/** Android reports thermal pressure, not a sensor temperature. Unknown readings stay conservative. */
internal data class TuningSignals(
    val ramMb: Long, val gpu: String, val modes: List<Float>, val thermal: Int?,
    val lowMemory: Boolean, val saver: Boolean,
) {
    // At 120 Hz, 40 FPS gives three display intervals per frame. Don't select 40 on a 60 Hz panel.
    fun supports(fps: Int) = when (fps) {
        40, 90, 120 -> modes.any { hz -> (1..4).any { n -> abs(hz - n * fps) < 1f } }
        else -> fps == 30 || (fps == 60 && modes.any { it >= 59f })
    }

    private val fastGraphics: Boolean get() = Regex(
        """adreno[^0-9]*(?:7[3-9]\d|[89]\d{2})|immortalis|xclipse\s*9[45]\d|mali-g(?:715|720|725|9[0-9]{2})""",
        RegexOption.IGNORE_CASE
    ).containsMatchIn(gpu)

    val ceiling: Int get() = when {
        lowMemory || saver || (thermal ?: 0) >= 3 || ramMb < 4300 -> 30
        thermal == 2 || ramMb < 6200 -> if (supports(40)) 40 else 30
        thermal == null || thermal > 0 || !fastGraphics -> 60
        ramMb >= 10000 -> 120
        ramMb >= 6900 -> 90
        else -> 60
    }

    fun recommend(options: List<OptionSpec>): Performance? {
        val wanted = options.flatMap { it.choices }.mapNotNull { it.runner["fps"] }
            .filter { it <= ceiling && supports(it) }.maxOrNull() ?: return null
        return Performance.choices(options, ::supports).firstOrNull { choice ->
            options.any { it.choice(choice.values[it.id]).runner["fps"] == wanted } &&
                options.none { (it.choice(choice.values[it.id]).runner["height"] ?: 0) > 720 }
        } ?: Performance.choices(options, ::supports).firstOrNull { choice ->
            options.any { it.choice(choice.values[it.id]).runner["fps"] == wanted }
        }
    }

    val summary: String get() = when {
        saver -> "Battery saver"
        lowMemory || ramMb < 4300 -> "Low memory"
        thermal == null -> "Thermal status unavailable"
        thermal >= 3 -> "High thermal pressure"
        thermal == 2 -> "Moderate thermal pressure"
        thermal == 1 -> "Light thermal pressure"
        else -> "Normal thermal status"
    }
}

internal class Tuning(private val context: Context, private val profiles: DeviceProfiles) {
    private val prefs = context.getSharedPreferences("arcshift_tuning", Context.MODE_PRIVATE)
    private val am = context.getSystemService(ActivityManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private val automaticLow = am.isLowRamDevice || (profiles.profile.value.ramMb ?: Long.MAX_VALUE) < 4300
    val low = MutableStateFlow(prefs.getBoolean("low", automaticLow))
    fun setLow(on: Boolean) {
        prefs.edit().putBoolean("low", on).apply()
        low.value = on
    }

    fun read(display: Display? = null): TuningSignals {
        val p = profiles.profile.value
        val modes = runCatching {
            val d = display ?: context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val active = d?.mode
            d?.supportedModes?.filter { it.physicalWidth == active?.physicalWidth && it.physicalHeight == active?.physicalHeight }
                ?.map { it.refreshRate }.orEmpty()
        }.getOrDefault(emptyList()).ifEmpty { listOf(60f) }
        val pressure = if (Build.VERSION.SDK_INT >= 29) runCatching { power.currentThermalStatus }.getOrNull() else null
        val memory = ActivityManager.MemoryInfo().also(am::getMemoryInfo)
        return TuningSignals(p.ramMb ?: (memory.totalMem shr 20), p.gpu.orEmpty(), modes, pressure,
            low.value || memory.lowMemory, power.isPowerSaveMode)
    }
}

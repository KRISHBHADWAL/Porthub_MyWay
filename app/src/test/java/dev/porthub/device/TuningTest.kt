package dev.porthub.device

import dev.porthub.ports.RecipeRepository
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Synthetic hardware observations. No device name is needed by the policy. */
class TuningTest {
    private val recipes = RecipeRepository.parse(File("src/main/assets/recipes.json").readText())
    private val godot = recipes.filter { it.godot != null && it.settings != null }
    private val fast = TuningSignals(12288, "Adreno (TM) 830", listOf(60f, 119.88f), 0, false, false)

    private fun expect(fps: Int, signals: TuningSignals) {
        assertTrue(godot.isNotEmpty())
        for (r in godot) {
            val options = r.settings!!.usable(r)
            val preset = requireNotNull(signals.recommend(options))
            val values = options.flatMap { it.choice(preset.values[it.id]).runner.toList() }.toMap()
            assertEquals(r.id, mapOf("fps" to fps, "height" to 720), values)
        }
    }

    @Test fun snapdragon() = expect(120, fast)
    @Test fun mediatek() = expect(90, fast.copy(ramMb = 8192, gpu = "Immortalis-G720", modes = listOf(60f, 90f)))
    @Test fun exynos() = expect(60, fast.copy(ramMb = 8192, gpu = "Xclipse 940"))
    @Test fun tensor() = expect(40, fast.copy(thermal = 2, gpu = "Mali-G715"))
    @Test fun limits() {
        expect(30, fast.copy(lowMemory = true))
        expect(30, fast.copy(saver = true))
        expect(30, fast.copy(thermal = 3))
        expect(30, fast.copy(ramMb = 3500))
        expect(30, fast.copy(thermal = 2, modes = listOf(60f)))
        expect(60, fast.copy(thermal = null))
        expect(60, fast.copy(gpu = "Unknown"))
        assertFalse(fast.supports(90))
        assertFalse(fast.copy(modes = listOf(90f)).supports(40))
        assertNull(fast.recommend(emptyList()))
        val mono = recipes.single { it.id == "etg-unity" }
        assertEquals("60", fast.recommend(mono.settings!!.usable(mono))?.values?.get("fps"))
    }
}

package dev.porthub.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceVerdictTest {
    private fun of(meets: Int, limited: Int = 0, unfit: Int = 0) =
        DeviceVerdict.of(List(meets) { Fit.MEETS } + List(limited) { Fit.LIMITED } + List(unfit) { Fit.UNFIT })

    @Test fun `says most when a few don't fit, and how many`() {
        val v = of(80, limited = 2, unfit = 1)
        assertEquals("Your device suits most games", v.title)
        assertEquals(listOf(83, 80, 2, 1), listOf(v.all, v.fine, v.doubtful, v.unfit))
        assertTrue(v.good)
    }

    @Test fun `is honest about a device that runs few`() {
        assertEquals("Your device suits some games", of(10, unfit = 30).title)
        assertFalse(of(10, unfit = 30).good)
        assertEquals("Your device suits every game", of(5).title)
    }

    @Test fun unknownIsNotAMatch() {
        val v = DeviceVerdict.of(listOf(Fit.UNKNOWN, Fit.TESTED))
        assertEquals(1, v.fine)
        assertEquals(1, v.unknown)
        assertFalse(Fit.UNKNOWN.matchesDevice)
        assertEquals("Compatibility unknown", DeviceVerdict.of(listOf(Fit.UNKNOWN)).title)
        assertEquals(listOf(Fit.TESTED, Fit.MEETS, Fit.UNKNOWN, Fit.LIMITED, Fit.UNFIT), Fit.entries.sortedBy { it.priority })
    }

    @Test fun onePlusAdviceIsSpecific() {
        val phone = DeviceProfile("OnePlus", "CPH2723", 35, listOf("arm64-v8a"))
        assertTrue(phone.isOnePlus13s())
        assertFalse(phone.copy(model = "CPH2653").isOnePlus13s())
        assertFalse(phone.copy(manufacturer = "other").isOnePlus13s())
    }
}

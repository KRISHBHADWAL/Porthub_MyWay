package dev.porthub.touch

import dev.porthub.ports.ApkSource
import dev.porthub.ports.DataSpec
import dev.porthub.ports.PortBridge
import dev.porthub.ports.Recipe
import dev.porthub.ports.RecipeRepository
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class StandaloneTouchTest {
    private val signer = byteArrayOf(1, 2, 3)
    private val pin = PortBridge.sha256(signer)
    private val app = ApkSource(packageName = "example.port", touchSignerSha256 = pin)
    private fun port(apk: ApkSource) = Recipe(id = "test", name = "Test", apk = apk, data = DataSpec(mode = "none"))

    @Test fun onlyAnExplicitlyPairedStandaloneAppGetsControls() {
        assertFalse(port(app.copy(touchSignerSha256 = null)).touch)
        assertFalse(port(app.copy(packageName = null)).touch)
        assertEquals("example.port", port(app).touchPackage)
        assertNull(port(app).bridgePackage)
        assertFalse(port(app).drivers)
    }

    @Test fun mismatchedMissingAndAmbiguousSignersAreRejected() {
        val other = byteArrayOf(3, 2, 1)
        assertArrayEquals(signer, PortBridge.pinnedCertificate(listOf(signer), pin.uppercase()))
        assertNull(PortBridge.pinnedCertificate(listOf(other), pin))
        assertNull(PortBridge.pinnedCertificate(listOf(signer, other), pin))
        assertNull(PortBridge.pinnedCertificate(emptyList(), pin))
        assertNull(PortBridge.pinnedCertificate(listOf(signer), ""))
    }

    @Test fun standalonePinsRequireAnAppNameAndNeverOverrideTheBuiltInBridge() {
        val recipes = RecipeRepository.parse(File("src/main/assets/recipes.json").readText())
        val pinned = recipes.filter { it.apk.touchSignerSha256 != null }
        assertTrue(pinned.any { it.id == "mistria-android" })
        for (r in pinned) {
            assertTrue(r.id, r.apk.touchSignerSha256!!.matches(Regex("[0-9a-f]{64}")))
            assertFalse(r.id, r.touchPackage.isNullOrBlank())
            assertNull(r.id, r.bridgePackage)
        }
    }
}

package dev.porthub.ports

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DishonoredSetupTest {
    private val recipe = RecipeRepository.parse(File("src/main/assets/recipes.json").readText())
        .single { it.id == DishonoredSetup.ID }

    @Test fun isolatedLazyRuntime() {
        assertTrue(recipe.automatic && recipe.experimental && !recipe.verified)
        assertEquals("dev.porthub.dishonored", recipe.apk.packageName)
        assertEquals("v0.1.13", recipe.apk.tag)
        assertEquals("https://github.com/karasuchan89/dishonored-android/releases/download/v0.1.13/Dishonored-Android-0.1.13-lazy.apk", recipe.apk.directUrl)
        assertTrue(Regex(recipe.apk.assetPattern).matches("Dishonored-Android-0.1.13-lazy.apk"))
        assertFalse(Regex(recipe.apk.assetPattern).matches("Dishonored-Android-0.1.13-aot.apk"))
        assertThrows(IllegalStateException::class.java) { DishonoredSetup.validateRuntime(File("src/main/assets/recipes.json")) }
    }

    @Test fun needsTheWindowsRuntimeAndData() {
        DishonoredSetup.checkArchive(emptyList())
        for (name in listOf("Dishonored.exe", "binkw32.dll", "PhysXLoader.dll", "PhysXCore.dll", "PhysXCooking.dll", "NxCharacter.dll")) {
            val path = "Binaries/Win32/" + name
            assertTrue(path in recipe.data.requiredFiles)
            assertThrows(IllegalArgumentException::class.java) { DishonoredSetup.checkArchive(listOf(path)) }
        }
    }
}

package dev.porthub.ports

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class FuriSetupTest {
    private val draft = RecipeRepository.parse(File("src/main/assets/recipes.json").readText())
        .single { it.id == FuriSetup.ID }

    @Test fun automaticSetupUsesIsolatedAppAndPinnedRelease() {
        assertTrue(draft.automatic)
        assertFalse(draft.verified)
        assertTrue(draft.experimental)
        assertEquals("dev.porthub.furi", draft.apk.packageName)
        assertEquals("v0.1.2", draft.apk.tag)
        assertEquals("private", draft.data.mode)
        assertEquals(draft.steam.files, draft.data.include)
        assertEquals(listOf("Furi_Data/**"), draft.data.include)
        assertTrue(draft.stepsInPort().isEmpty())
    }

    @Test fun rejectsUnexpectedFiles() {
        val file = File("src/main/assets/recipes.json")
        assertThrows(IllegalArgumentException::class.java) { FuriSetup.validateIndex(file) }
        assertThrows(IllegalStateException::class.java) { FuriSetup.validateRuntime(file) }
    }

    @Test fun noEscapeFromGameDirectory() {
        val path = "Furi_Data/Managed/Assembly-CSharp.dll"
        FuriSetup.checkPaths(listOf(path))
        assertThrows(IllegalArgumentException::class.java) { FuriSetup.checkPaths(listOf(path, path)) }
        for (name in listOf("/root", "../x", "x/../y", "./x", "x\\y", "x//y", "", "a\nb")) {
            assertThrows(IllegalArgumentException::class.java) { FuriSetup.checkPaths(listOf("Furi_Data/$name")) }
        }
    }
}

package dev.porthub.ports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GameLogsTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun put(path: String, at: Long, text: String = "x") = File(tmp.root, path).apply { parentFile!!.mkdirs(); writeText(text); setLastModified(at) }
    private fun found(before: Boolean = false) = GameLogs.find(listOf(File(tmp.root, "missing"), tmp.root), before)?.relativeTo(tmp.root)?.invariantSeparatorsPath

    @Test fun anotherEnginesLogIsFound() {
        assertNull(found())
        put("CHANGELOG.txt", 9_000_000); put("Saves/dialog.txt", 9_000_000); put("Saves/save.dat", 9_000_000); put("Saves/deep/er/x.log", 9_000_000); put("empty.log", 9_000_000, "")
        assertNull(found())
        put("Saves/logs/godot2026.log", 2_000_000); assertEquals("Saves/logs/godot2026.log", found()); assertEquals("the only one there is", "Saves/logs/godot2026.log", found(true))
        put("Saves/logs/godot.log", 3_000_000); assertEquals("Saves/logs/godot.log", found()); assertEquals("Saves/logs/godot2026.log", found(true))
        put("crash_report.txt", 4_000_000); assertEquals("crash_report.txt", found()); put("log.txt", 5_000_000); assertEquals("log.txt", found())
    }

    @Test fun ourOwnComesFirst() {
        put("Saves/logs/godot.log", 9_000_000); put("last-run.log", 1_000_000); put("previous-run.log", 500_000)
        assertEquals("last-run.log", found()); assertEquals("previous-run.log", found(true))
    }
}

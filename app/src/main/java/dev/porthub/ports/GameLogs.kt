package dev.porthub.ports

import java.io.File

/** Finds what a game wrote about its own runs in its folder. PortHub's own runners use fixed names; other engines and ports have theirs. */
internal object GameLogs {
    private val ours = listOf("last-run.log" to "previous-run.log", "Logs/game.log" to "Logs/game.prev.log")
    /** Where ports and engines usually put them. Only these are looked through: a game's folder can hold thousands of files. */
    private val folders = listOf("", "Logs", "logs", "log", "Saves", "Saves/Logs", "Saves/logs")
    private val name = Regex("""(?i).*\.log|(?:.*[_ -])?(?:log|output|crash|error|stderr|stdout)s?(?:[_ -].*)?\.txt|player\.txt""")

    /**
     * The log of the last run in one of [dirs], or with [before] of the one before it. An empty log says nothing, so it's passed over.
     * Of a game with names of its own the newest counts, and with [before] the one after that.
     */
    fun find(dirs: List<File>, before: Boolean = false): File? {
        for (dir in dirs) {
            for ((last, previous) in ours) File(dir, if (before) previous else last).takeIf(::says)?.let { return it }
        }
        val others = dirs.flatMap { dir -> folders.map { if (it.isEmpty()) dir else File(dir, it) } }.map { runCatching { it.canonicalFile }.getOrDefault(it) }.distinct()
            .flatMap { it.listFiles { f -> name.matches(f.name) }.orEmpty().toList() }.filter(::says).sortedByDescending { it.lastModified() }
        return if (before) others.getOrNull(1) ?: others.firstOrNull() else others.firstOrNull()
    }

    private fun says(f: File) = f.isFile && f.canRead() && f.length() > 0
}

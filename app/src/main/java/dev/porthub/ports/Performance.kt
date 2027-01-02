package dev.porthub.ports

/** A preset contains only settings exposed by both the recipe and the installed runner. */
internal data class Performance(val label: String, val values: Map<String, String>) {
    companion object {
        fun choices(options: List<OptionSpec>, highRefresh: Boolean): List<Performance> =
            choices(options) { it <= 60 && it != 40 || highRefresh }

        fun choices(options: List<OptionSpec>, supports: (Int) -> Boolean): List<Performance> {
            val knobs = options.filter { it.tab == OptionTab.GRAPHICS && it.runner.size == 1 }
            if (knobs.isEmpty()) return emptyList()
            val choices = mutableListOf(Performance("Game defaults", knobs.associate { it.id to it.default }))
            fun add(name: String, height: Int, fps: Int) {
                if (!supports(fps)) return
                val settings = knobs.map { option ->
                    val key = option.runner.single()
                    val target = if (key == "height") height else fps
                    val choice = option.choices.firstOrNull { it.runner[key] == target } ?: return
                    option.id to choice.value
                }.toMap()
                if (choices.any { it.values == settings }) return
                val detail = listOfNotNull(
                    "${height}p".takeIf { knobs.any { "height" in it.runner } },
                    "$fps FPS".takeIf { knobs.any { "fps" in it.runner } },
                ).joinToString(" · ")
                choices += Performance("$name · $detail", settings)
            }
            add("Endurance", 720, 30)
            add("Performance", 720, 60)
            add("Clarity", 900, 60)
            add("Balanced", 900, 40)
            add("Cool", 720, 40)
            add("Smooth", 720, 90)
            add("High refresh (trial)", 720, 120)
            return choices.takeIf { it.size > 1 }.orEmpty()
        }
    }
}

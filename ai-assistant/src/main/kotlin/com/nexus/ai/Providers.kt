package com.nexus.ai

/** The AI services the app can talk to. Each one keeps its own key and model. */
enum class AiProvider(val id: String, val label: String, val models: List<String>) {
    GEMINI("gemini", "Gemini", listOf("gemini-3.8-flash", "gemini-4-argon", "gemini-3.5-flash-lite")),
    CLAUDE("claude", "Claude", listOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5", "claude-fable-5-2")),
    /** Any OpenAI-compatible endpoint the user types in. */
    CUSTOM("custom", "Custom", emptyList());

    val defaultModel get() = models.firstOrNull().orEmpty()

    /** The model after [current] in this provider's list, wrapping round. */
    fun nextModel(current: String): String {
        if (models.isEmpty()) return current
        val at = models.indexOf(current)
        return models[(at + 1) % models.size]
    }

    companion object {
        const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta/openai"

        fun of(id: String) = entries.firstOrNull { it.id == id } ?: CUSTOM

        /** Short spoken or shown name for a model id, for example "Sonnet 5.5" or "Gemini 3.8 Flash". */
        fun modelLabel(model: String): String {
            val parts = model.split('-').filter { it.isNotEmpty() }
            if (parts.isEmpty()) return model
            return when (parts.first()) {
                "claude" -> {
                    val name = parts.getOrNull(1)?.replaceFirstChar { it.uppercase() } ?: return model
                    val version = parts.drop(2).joinToString(".")
                    if (version.isEmpty()) name else "$name $version"
                }
                "gemini" -> parts.joinToString(" ") { p -> p.replaceFirstChar { it.uppercase() } }
                else -> model
            }
        }

        /** Spoken nicknames, checked in order so "flash lite" wins over "flash". */
        private val NICKNAMES = listOf(
            "opus" to (CLAUDE to "claude-opus-5-5"),
            "sonnet" to (CLAUDE to "claude-sonnet-5-5"),
            "haiku" to (CLAUDE to "claude-haiku-5-5"),
            "fable" to (CLAUDE to "claude-fable-5-2"),
            "argon" to (GEMINI to "gemini-4-argon"),
            "flash lite" to (GEMINI to "gemini-3.5-flash-lite"),
            "lite" to (GEMINI to "gemini-3.5-flash-lite"),
            "flash" to (GEMINI to "gemini-3.8-flash"),
            "claude" to (CLAUDE to "claude-opus-5-5"),
            "gemini" to (GEMINI to "gemini-3.8-flash"),
        )

        /**
         * Finds a provider and model named in a spoken request such as "switch to Claude Haiku" or
         * "use Gemini". Returns null when the request names neither.
         */
        fun match(spoken: String): Pair<AiProvider, String>? {
            val words = " " + spoken.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ") + " "
            return NICKNAMES.firstOrNull { words.contains(" ${it.first} ") }?.second
        }
    }
}

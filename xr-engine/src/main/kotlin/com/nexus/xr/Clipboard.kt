package com.nexus.xr

/**
 * The last few things copied, newest first, for pasting again from the keyboard. Kept in memory
 * only, never saved, so nothing copied outlives the session. Blank text and repeats are skipped.
 */
class ClipboardHistory(private val size: Int = 10, private val maxChars: Int = 2000) {
    private val items = ArrayDeque<String>()

    val entries: List<String> get() = items.toList()

    fun add(text: String?) {
        val clean = text?.take(maxChars) ?: return
        if (clean.isBlank()) return
        items.remove(clean)
        items.addFirst(clean)
        while (items.size > size) items.removeLast()
    }

    fun clear() = items.clear()

    companion object {
        /** A short one-line label for a key. */
        fun label(text: String, max: Int = 24): String {
            val line = text.trim().replace(Regex("\\s+"), " ")
            return if (line.length <= max) line else line.take(max - 1) + "…"
        }
    }
}

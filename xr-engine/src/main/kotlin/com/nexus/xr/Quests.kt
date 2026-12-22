package com.nexus.xr

/** A quest's rank, from a quick errand (E) to a big job (S), and the experience it is worth. */
enum class Rank(val xp: Int) { E(10), D(20), C(35), B(55), A(80), S(120) }

/**
 * Tasks as quests: each gets a rank from how big it sounds, finishing one earns its experience,
 * and enough experience raises the level shown in the status window.
 */
object Quests {
    private val BIG = listOf("project", "report", "exam", "presentation", "launch", "build", "finish", "write", "study", "prepare", "plan")
    private val SMALL = listOf("call", "buy", "text", "reply", "email", "pay", "book", "check", "send")

    fun rank(task: String): Rank {
        val words = task.lowercase().split(Regex("\\W+")).filter { it.isNotBlank() }
        var score = when {
            words.size <= 2 -> 0
            words.size <= 4 -> 1
            words.size <= 7 -> 2
            else -> 3
        }
        if (words.any { it in BIG }) score += 2
        if (words.any { it in SMALL }) score -= 1
        if (words.any { it == "urgent" || it == "important" }) score += 1
        return Rank.entries[score.coerceIn(0, Rank.entries.size - 1)]
    }

    /** Experience needed to go from [level] to the next one: 60, 120, 180 and so on. */
    fun toNext(level: Int) = 60 * level

    /** The level reached with [xp] in total, how far into it, and how much it needs. */
    fun level(xp: Int): Triple<Int, Int, Int> {
        var level = 1
        var left = xp.coerceAtLeast(0)
        while (left >= toNext(level)) { left -= toNext(level); level++ }
        return Triple(level, left, toNext(level))
    }
}

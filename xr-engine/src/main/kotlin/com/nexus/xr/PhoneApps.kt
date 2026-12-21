package com.nexus.xr

/**
 * Finding an installed phone app that was asked for by voice. This is deliberately not a
 * [VoiceCommand]: neither the AI model nor a shortcut can produce it, and hearing it only offers
 * the app. The person opens it with their own pinch or touch.
 */
object PhoneApps {
    const val MAX_CHOICES = 3

    private fun words(text: String) = VoiceCommands.normalize(text).split(' ').filter { it.isNotEmpty() }
    private fun set(vararg values: String) = values.map { VoiceCommands.normalize(it) }.toSet()

    private val LEADS = set("open", "launch", "start", "افتح", "شغل", "افتحلي", "شغلي", "شغللي")
    private val POLITE = set("please", "arise", "nexus", "لو", "سمحت", "من", "فضلك", "ممكن", "يا", "نكسس")
    private val BEFORE = POLITE + set("can", "you")
    /** Dropped around the name. "You" is not among them: "you tube" is a name. */
    private val FILLER = POLITE + set("the", "app", "application", "my", "for", "me", "لي", "لى", "تطبيق", "برنامج", "ابليكيشن")

    /** Arabic ways of saying well known app names, which the phone usually lists in English. */
    private val ALIASES: Map<String, String> = listOf(
        "يوتيوب" to "youtube", "واتساب" to "whatsapp", "واتس اب" to "whatsapp", "الواتس" to "whatsapp", "واتس" to "whatsapp",
        "فيسبوك" to "facebook", "فيس بوك" to "facebook", "الفيس" to "facebook", "انستجرام" to "instagram",
        "انستغرام" to "instagram", "انستا" to "instagram", "تليجرام" to "telegram", "تيليجرام" to "telegram",
        "تلجرام" to "telegram", "ماسنجر" to "messenger", "تيك توك" to "tiktok", "سناب شات" to "snapchat",
        "تويتر" to "twitter", "كروم" to "chrome", "جيميل" to "gmail", "خرائط جوجل" to "maps",
        "سبوتيفاي" to "spotify", "نتفليكس" to "netflix", "زووم" to "zoom"
    ).associate { (spoken, name) -> VoiceCommands.normalize(spoken) to name }

    /** The app name in "open …", or null when the sentence does not ask to open something. */
    fun request(sentence: String): String? {
        val all = words(sentence).dropWhile { it in BEFORE }
        if (all.firstOrNull() !in LEADS) return null
        val name = all.drop(1).dropWhile { it in FILLER }.dropLastWhile { it in FILLER }
        return name.takeIf { it.size in 1..5 }?.joinToString(" ")
    }

    /**
     * The packages among [apps] (package to shown name) that [spoken] could mean, best first.
     * An exact name wins on its own; otherwise every near match is offered for the person to choose.
     */
    fun match(spoken: String, apps: List<Pair<String, String>>): List<String> {
        val asked = words(spoken).joinToString(" ")
        if (asked.isEmpty()) return emptyList()
        val choices = listOfNotNull(asked, ALIASES[asked])
        val ranked = apps.mapNotNull { (packageName, label) ->
            val rank = choices.mapNotNull { rank(it, words(label)) }.minOrNull() ?: return@mapNotNull null
            Triple(rank, label, packageName)
        }.sortedWith(compareBy({ it.first }, { it.second.length }, { it.second }))
        val exact = ranked.filter { it.first == 0 }
        return (exact.ifEmpty { ranked }).take(MAX_CHOICES).map { it.third }
    }

    private fun rank(asked: String, label: List<String>): Int? {
        if (label.isEmpty()) return null
        val parts = asked.split(' ')
        // Spacing is not heard: "you tube" is YouTube.
        val said = parts.joinToString("")
        val name = label.joinToString("")
        return when {
            said == name -> 0
            said.length >= 3 && name.startsWith(said) -> 1
            parts.all { part -> part.length >= 2 && label.any { it.startsWith(part) } } -> 2
            // A maker's name in front, as in "Google Maps" for an app listed as "Maps".
            parts.size > label.size && name.length >= 3 && parts.takeLast(label.size) == label -> 3
            else -> null
        }
    }
}

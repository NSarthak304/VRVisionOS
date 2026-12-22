package com.nexus.xr

/** Actions without a parameter. [phrases] are the complete sentences that trigger them. */
enum class Act(val group: String, vararg val phrases: String) {
    // Windows
    CLOSE_THIS("windows", "close this", "close window", "close this window"),
    MINIMIZE("windows", "minimize", "minimize window", "hide window"),
    RESTORE_ALL("windows", "restore all", "show all windows"),
    BIGGER("windows", "bigger", "make it bigger", "enlarge"),
    SMALLER("windows", "smaller", "make it smaller", "shrink"),
    WIDER("windows", "wider", "make it wider"),
    NARROWER("windows", "narrower", "make it narrower"),
    TALLER("windows", "taller", "make it taller"),
    SHORTER("windows", "shorter", "make it shorter"),
    CLOSER("windows", "closer", "bring it closer", "come closer"),
    FARTHER("windows", "farther", "further", "move it away"),
    MOVE_LEFT("windows", "move left", "move window left"),
    MOVE_RIGHT("windows", "move right", "move window right"),
    MOVE_UP("windows", "move up", "move window up"),
    MOVE_DOWN("windows", "move down", "move window down"),
    BRING_HERE("windows", "bring here", "bring it here", "come here"),
    NEXT_WINDOW("windows", "next window", "switch window"),
    LOCK_WINDOW("windows", "lock window", "lock this", "lock this window"),
    UNLOCK_WINDOW("windows", "unlock window", "unlock this", "unlock this window"),
    TILT_LEFT("windows", "tilt left", "tilt window left"),
    TILT_RIGHT("windows", "tilt right", "tilt window right"),
    LEVEL_WINDOW("windows", "level window", "straighten window", "level this"),
    SAVE_LAYOUT("windows", "save layout"),
    RESTORE_LAYOUT("windows", "restore layout", "load layout"),
    SHOW_DESKTOP("windows", "show desktop", "minimize all", "minimize all windows", "hide all windows"),
    ALL_APPS("windows", "all apps", "show all apps", "open all apps", "app list"),
    SHOW_TASKBAR("windows", "show taskbar", "show dock"),
    HIDE_TASKBAR("windows", "hide taskbar", "hide dock"),

    // Pointing
    CLICK("pointer", "click", "select", "tap", "press"),
    LONG_CLICK("pointer", "long press", "long click", "hold"),
    DOUBLE_CLICK("pointer", "double click", "double tap", "double press", "click twice"),
    SCROLL_DOWN("pointer", "scroll down", "swipe up", "down"),
    SCROLL_UP("pointer", "scroll up", "swipe down", "up"),
    SCROLL_LEFT("pointer", "scroll left", "swipe right"),
    SCROLL_RIGHT("pointer", "scroll right", "swipe left"),
    AGAIN("pointer", "again", "repeat", "do it again", "do that again"),
    PAGE_TOP("pointer", "go to top", "top of page", "scroll to top"),
    PAGE_BOTTOM("pointer", "go to bottom", "bottom of page", "scroll to bottom"),

    // Typing
    DELETE("typing", "delete", "backspace"),
    DELETE_WORD("typing", "delete word"),
    CLEAR_TEXT("typing", "clear text", "clear all text", "delete all text"),
    ENTER("typing", "enter", "press enter", "submit", "new line"),
    SPACE("typing", "space", "add space"),
    SELECT_ALL("typing", "select all"),
    COPY("typing", "copy"),
    CUT("typing", "cut"),
    PASTE("typing", "paste"),
    UNDO("typing", "undo"),
    SHOW_KEYBOARD("typing", "show keyboard"),
    HIDE_KEYBOARD("typing", "hide keyboard"),

    // Browser
    BACK("browser", "go back", "back"),
    FORWARD("browser", "go forward", "forward"),
    RELOAD("browser", "reload", "refresh"),
    STOP_LOADING("browser", "stop loading"),
    NEW_TAB("browser", "new tab"),
    CLOSE_TAB("browser", "close tab"),
    NEXT_TAB("browser", "next tab"),
    PREVIOUS_TAB("browser", "previous tab", "last tab"),
    BOOKMARK("browser", "bookmark", "bookmark this page", "save page"),
    SHOW_BOOKMARKS("browser", "show bookmarks", "bookmarks"),
    SHOW_HISTORY("browser", "show history", "history"),
    SHOW_DOWNLOADS("browser", "show downloads", "downloads"),
    CLOSE_FIND("browser", "close find", "stop finding"),
    FIND_NEXT("browser", "find next", "next result"),
    ZOOM_IN("browser", "zoom in"),
    ZOOM_OUT("browser", "zoom out"),
    HOME_PAGE("browser", "home page"),

    // Media and sound
    PLAY("media", "play", "resume"),
    PAUSE("media", "pause", "stop video"),
    SKIP("media", "skip", "skip forward"),
    REWIND("media", "rewind", "skip back"),
    VOLUME_UP("media", "volume up", "louder"),
    VOLUME_DOWN("media", "volume down", "quieter"),
    MUTE("media", "mute"),
    UNMUTE("media", "unmute"),

    // View
    BRIGHTER("view", "brighter", "increase brightness"),
    DIMMER("view", "dimmer", "decrease brightness"),
    DIM_MORE("view", "darker background", "dim more"),
    DIM_LESS("view", "lighter background", "dim less"),
    GAP_WIDER("view", "wider gap", "screens apart"),
    GAP_NARROWER("view", "smaller gap", "screens closer"),
    SCREENS_BIGGER("view", "bigger screens"),
    SCREENS_SMALLER("view", "smaller screens"),
    HEADSET_ON("view", "headset mode", "headset on"),
    HEADSET_OFF("view", "flat mode", "headset off"),
    CAMERA_VIEW("view", "camera view", "show real world"),
    VIRTUAL_VIEW("view", "virtual world", "virtual environment"),
    NEXT_SCENE("view", "next scene", "change scene"),
    WALK_ON("view", "walk mode on", "start walk mode"),
    WALK_OFF("view", "walk mode off", "stop walk mode"),
    SIT_MODE("view", "sit mode", "seated mode", "sitting mode"),
    DRIVE_MODE("view", "drive mode", "car mode", "travel mode"),
    PIN_WALLS("view", "pin to walls", "pin to wall", "stick to walls", "stick to wall", "pin windows"),
    SCAN_ROOM("view", "scan room", "scan the room", "room scan"),
    GRAVITY_ON("view", "gravity on", "turn on gravity", "turn gravity on", "drop objects"),
    GRAVITY_OFF("view", "gravity off", "turn off gravity", "turn gravity off", "zero gravity", "float objects"),
    ADD_CUBE("view", "add cube", "add a cube", "new cube"),
    ADD_SPHERE("view", "add ball", "add a ball", "add sphere", "add a sphere", "new ball"),
    CLEAR_OBJECTS("view", "clear objects", "remove objects", "remove all objects"),
    SHOW_STATUS("view", "status", "show status", "status window", "my level"),
    SKILL_WHEEL("view", "skills", "skill wheel", "open skills"),
    STOP_TASK("system", "stop task", "cancel task", "abort task", "stop the task"),

    // Capture and system
    START_RECORDING("system", "start recording", "record video"),
    STOP_RECORDING("system", "stop recording"),
    TIME("system", "what time is it", "the time"),
    BATTERY("system", "battery", "battery level"),
    HELP("system", "what can i say", "voice commands", "commands"),
    STOP_LISTENING("system", "stop listening", "voice off");
}

/** The only things speech or the AI model can make the shell do. There is no free-form execution. */
sealed interface VoiceCommand {
    data class Open(val app: AppType) : VoiceCommand
    data class Close(val app: AppType) : VoiceCommand
    data object CloseAll : VoiceCommand
    data object Exit : VoiceCommand
    data object Recenter : VoiceCommand
    data object Arrange : VoiceCommand
    data object Cinema : VoiceCommand
    data object Photo : VoiceCommand
    data class Do(val act: Act) : VoiceCommand
    /** Text goes into the focused field, exactly as spoken. */
    data class Type(val text: String) : VoiceCommand
    data class Search(val query: String) : VoiceCommand
    data class GoTo(val address: String) : VoiceCommand
    /** Looks for the words inside the web page that is open. */
    data class Find(val text: String) : VoiceCommand
    data class ClickLabel(val label: String) : VoiceCommand
    data class Timer(val minutes: Int) : VoiceCommand
    data class AddTask(val text: String) : VoiceCommand
    /** Shows [text] again after [minutes], even if spatial mode is closed by then. */
    data class Remind(val minutes: Int, val text: String) : VoiceCommand
    /** Switches to a saved set of windows, or saves the current ones into it. */
    data class Workspace(val space: Space, val save: Boolean) : VoiceCommand
}

enum class Space { WORK, STUDY, CINEMA }

sealed interface CommandResult {
    data class Run(val command: VoiceCommand) : CommandResult
    /** The command loses work or acts for the user, so they must confirm it first. */
    data class AskToConfirm(val command: VoiceCommand) : CommandResult
    data object Cancelled : CommandResult
}

/**
 * Matches a whole English sentence, or a sentence starting with a command that takes
 * text ("type ...", "search for ..."). Anything else is left for the AI model.
 */
class VoiceCommands(private val confirmWindowMs: Long = 20_000) {
    private var pending: VoiceCommand? = null
    private var pendingSince = 0L

    fun handle(sentence: String, nowMs: Long): CommandResult? {
        val text = normalize(sentence)
        val waiting = pending?.takeIf { nowMs - pendingSince <= confirmWindowMs }
        pending = null
        if (waiting != null) {
            if (text in CONFIRM) return CommandResult.Run(waiting)
            if (text in CANCEL) return CommandResult.Cancelled
        }
        val command = parse(sentence) ?: return null
        if (command is VoiceCommand.CloseAll || command is VoiceCommand.Exit) return askFirst(command, nowMs)
        return CommandResult.Run(command)
    }

    /** Drops a command that was waiting to be confirmed. */
    fun forget() { pending = null }

    /** Holds [command] until the user says "confirm". */
    fun askFirst(command: VoiceCommand, nowMs: Long): CommandResult.AskToConfirm {
        pending = command
        pendingSince = nowMs
        return CommandResult.AskToConfirm(command)
    }

    fun parse(sentence: String): VoiceCommand? {
        val original = sentence.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val exact = normalize(sentence)
        // Whole sentences are matched first with every word, then without politeness words.
        fixed(exact)?.let { return it }
        val words = exact.split(' ').filter { it.isNotEmpty() && it !in FILLER }
        fixed(words.joinToString(" "))?.let { return it }
        appCommand(words)?.let { return it }
        return withText(original)
    }

    private fun fixed(text: String): VoiceCommand? =
        FIXED[text] ?: ACTS[text]?.let { VoiceCommand.Do(it) }

    private fun appCommand(words: List<String>): VoiceCommand? {
        if (words.size < 2 || words.size > 5) return null
        val name = words.drop(1).joinToString(" ")
        val app = NAMES.entries.firstOrNull { name in it.value }?.key ?: return null
        return when (words.first()) {
            in OPEN -> VoiceCommand.Open(app)
            in CLOSE -> VoiceCommand.Close(app)
            else -> null
        }
    }

    /** Commands that carry the rest of the sentence. The user's own spelling is kept. */
    private fun withText(original: List<String>): VoiceCommand? {
        // One entry per original word that has any letters, so positions stay aligned.
        val spoken = original.filter { normalize(it).isNotEmpty() }
        var start = 0
        while (start < spoken.size && normalize(spoken[start]) in POLITE) start++
        val clean = spoken.drop(start).map { normalize(it) }
        fun rest(prefix: List<String>) = spoken.drop(start + prefix.size).joinToString(" ").trim().trimEnd('.', '،')
        timer(clean)?.let { return it }
        reminder(clean, spoken.drop(start))?.let { return it }
        for ((prefix, build) in PREFIXES) {
            if (clean.size > prefix.size && clean.subList(0, prefix.size) == prefix) {
                val value = rest(prefix)
                if (value.isNotEmpty()) return build(value)
            }
        }
        return null
    }

    /** "remind me in 10 minutes to call home" and the same with the time at the end. */
    private fun reminder(words: List<String>, spoken: List<String>): VoiceCommand? {
        val lead = REMIND_LEADS.firstOrNull { words.size > it.size && words.subList(0, it.size) == it }?.size ?: return null
        /** A duration starting at [at]: its minutes and how many words it took. */
        fun duration(at: Int): Pair<Int, Int>? {
            if (words.getOrNull(at) !in AFTER) return null
            val first = words.getOrNull(at + 1) ?: return null
            ONE_UNIT[first]?.let { return it to 2 }
            val count = number(first) ?: return null
            val unit = UNITS[words.getOrNull(at + 2)] ?: return null
            return count * unit to 3
        }
        fun result(minutes: Int, from: Int, to: Int): VoiceCommand? {
            var begin = from
            if (begin < to && words[begin] in LINKS) begin++
            val text = spoken.subList(begin, to).joinToString(" ").trim().trimEnd('.', '،')
            return if (minutes in 1..MAX_REMIND_MINUTES && text.isNotEmpty()) VoiceCommand.Remind(minutes, text) else null
        }
        duration(lead)?.let { (minutes, used) -> return result(minutes, lead + used, words.size) }
        for (at in words.size - 2 downTo lead + 1) {
            val (minutes, used) = duration(at) ?: continue
            if (at + used == words.size) return result(minutes, lead, at)
        }
        return null
    }

    private fun number(word: String): Int? =
        NUMBERS[word] ?: word.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("").toIntOrNull()

    private fun timer(words: List<String>): VoiceCommand? {
        val joined = words.joinToString(" ")
        val match = TIMER.firstNotNullOfOrNull { it.matchEntire(joined) } ?: return null
        val raw = match.groupValues[1]
        val minutes = number(raw)
        return minutes?.takeIf { it in 1..600 }?.let { VoiceCommand.Timer(it) }
    }

    companion object {
        /** A reply to a question the shell asked. */
        fun isAnswer(text: String) = normalize(text).let { it in CONFIRM || it in CANCEL }

        const val MAX_REMIND_MINUTES = 7 * 24 * 60

        /** Lower case, no punctuation, and Arabic spelling variants folded together. */
        fun normalize(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
            // Recognisers sometimes add invisible marks or non-breaking spaces around a capitalised word.
            .replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060\\uFEFF]"), "")
            .replace('\u00A0', ' ').replace('\u2019', '\'')
            .lowercase(java.util.Locale.ROOT)
            .replace(Regex("[\\u064B-\\u0652\\u0640]"), "")
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي')
            .replace("'", "")
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ").trim()

        private fun set(vararg values: String) = values.map { normalize(it) }.toSet()

        private val FILLER = set("please", "the", "app", "arise", "nexus")
        private val POLITE = set("please", "arise", "nexus")
        private val OPEN = set("open", "show", "start", "launch")
        private val CLOSE = set("close", "hide")
        private val CONFIRM = set("confirm", "yes confirm")
        private val CANCEL = set("cancel", "no")

        private val ACTS: Map<String, Act> = buildMap {
            for (act in Act.entries) for (phrase in act.phrases) put(normalize(phrase), act)
        }

        private val REMIND_LEADS = listOf("remind me").map { normalize(it).split(' ') }
        private val AFTER = set("in", "after")
        private val LINKS = set("to", "that", "about")
        private val UNITS = buildMap {
            for (word in listOf("minute", "minutes").map { normalize(it) }) put(word, 1)
            for (word in listOf("hour", "hours").map { normalize(it) }) put(word, 60)
        }
        /** Durations said as a single word after "after". */
        private val ONE_UNIT = mapOf(normalize("hour") to 60, normalize("minute") to 1)

        private val FIXED: Map<String, VoiceCommand> = buildMap {
            fun add(command: VoiceCommand, vararg phrases: String) = phrases.forEach { put(normalize(it), command) }
            add(VoiceCommand.CloseAll, "close all", "close all windows", "close everything")
            add(VoiceCommand.Exit, "exit", "exit spatial mode", "quit")
            add(VoiceCommand.Recenter, "recenter", "recentre", "re center", "center view")
            add(VoiceCommand.Arrange, "arrange", "arrange windows")
            add(VoiceCommand.Cinema, "cinema", "cinema mode")
            add(VoiceCommand.Photo, "take photo", "take a photo", "screenshot", "take screenshot")
            add(VoiceCommand.Open(AppType.HOME), "go home", "home")
            add(VoiceCommand.Workspace(Space.WORK, false), "work space", "work mode")
            add(VoiceCommand.Workspace(Space.STUDY, false), "study space", "study mode")
            add(VoiceCommand.Workspace(Space.CINEMA, false), "cinema space", "movie mode")
            add(VoiceCommand.Workspace(Space.WORK, true), "save work space")
            add(VoiceCommand.Workspace(Space.STUDY, true), "save study space")
            add(VoiceCommand.Workspace(Space.CINEMA, true), "save cinema space")
        }

        private val PREFIXES: List<Pair<List<String>, (String) -> VoiceCommand>> = buildList<Pair<List<String>, (String) -> VoiceCommand>> {
            fun add(build: (String) -> VoiceCommand, vararg prefixes: String) =
                prefixes.forEach { add(normalize(it).split(' ') to build) }
            add({ VoiceCommand.Type(it) }, "type", "write")
            add({ VoiceCommand.Search(it) }, "search for", "search", "google")
            add({ VoiceCommand.Find(it) }, "find in page", "find on page", "find")
            add({ VoiceCommand.GoTo(it) }, "go to", "visit", "open website")
            add({ VoiceCommand.ClickLabel(it) }, "click on", "click", "tap on", "press on")
            add({ VoiceCommand.AddTask(it) }, "add task", "new task")
        }.sortedByDescending { it.first.size }

        private val TIMER = listOf(
            Regex("(?:set (?:a )?)?timer (?:for )?(\\S+) minutes?"), Regex("(\\S+) minutes? timer")
        )
        private val NUMBERS = mapOf(
            "one" to 1, "two" to 2, "three" to 3, "five" to 5, "ten" to 10, "fifteen" to 15, "twenty" to 20,
            "thirty" to 30
        )

        /** App names, English first. */
        val NAMES: Map<AppType, Set<String>> = mapOf(
            AppType.HOME to set("home"),
            AppType.BROWSER to set("browser", "web browser"),
            AppType.NOTES to set("notes", "note"),
            AppType.CALCULATOR to set("calculator"),
            AppType.CLOCK to set("clock", "timer", "stopwatch"),
            AppType.MEDIA to set("player", "video player", "media"),
            AppType.SETTINGS to set("settings"),
            AppType.CENTER to set("control center", "controls"),
            AppType.KEYBOARD to set("keyboard"),
            AppType.TUTORIAL to set("tutorial", "help"),
            AppType.PHOTOS to set("photos", "gallery"),
            AppType.FILES to set("files", "my files"),
            AppType.CAMERA to set("camera", "capture"),
            AppType.PRACTICE to set("practice", "hand practice", "gestures"),
            AppType.CHECKUP to set("check up", "checkup", "performance"),
            AppType.SPACES to set("shortcuts", "my shortcuts", "spaces"),
            AppType.FIT to set("screen fit", "headset fit", "fit screens", "lens settings"),
            AppType.TASKS to set("tasks", "to do", "todo list", "to do list"),
            AppType.CALENDAR to set("calendar"),
            AppType.PAINT to set("paint", "drawing", "draw"),
            AppType.CONVERTER to set("converter", "unit converter"),
            AppType.GAMES to set("games", "game"),
            AppType.STORE to set("app store", "store", "play store", "f droid"),
            AppType.OBJECTS to set("3d objects", "objects", "3d", "shapes"),
            AppType.STATUS to set("status window", "stats"),
            AppType.SKILLS to set("skill wheel", "skills menu"),
            AppType.WEATHER to set("weather"),
            AppType.VOICE to set("voice", "voice control"),
            AppType.ASSISTANT to set("assistant")
        )
    }
}

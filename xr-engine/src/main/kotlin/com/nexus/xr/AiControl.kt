package com.nexus.xr

/** [done] is set when the model says the task is finished, so the operator stops asking it for more. */
class AiPlan(val steps: List<VoiceCommand>, val say: String, val rejected: List<String>, val done: Boolean = true)

/**
 * Lets an AI model drive the shell using only the commands a user could speak. Its answer is
 * parsed with the same parser, so it can never do anything outside that list.
 */
object AiControl {
    const val MAX_STEPS = 8
    /** How many look-then-act rounds one command may take before the operator stops. */
    const val MAX_ROUNDS = 5

    private val parser = VoiceCommands()

    fun systemPrompt(focused: AppType?): String = buildString {
        appendLine("You control a spatial computing shell on a phone. Turn the user's request into steps.")
        appendLine("Reply ONLY with lines in these two forms:")
        appendLine("DO: <one command>")
        appendLine("SAY: <short answer in the user's language>")
        appendLine("At most $MAX_STEPS DO lines, in order. Use SAY alone for questions or when no command fits.")
        appendLine("Never claim to have done something that no DO line does.")
        appendLine("Commands with text: type <text> | search for <query> | go to <website> | click <button label> |")
        appendLine("set timer for <n> minutes | add task <text> | remind me in <n> minutes to <text> |")
        appendLine("remind me in <n> hours to <text>")
        append("Open or close an app: open <app> | close <app>. Apps: ")
        appendLine(VoiceCommands.NAMES.values.joinToString(", ") { it.first() })
        append("Other commands: close all, exit, recenter, arrange, cinema, take photo, work space, study space, cinema space, ")
        appendLine(Act.entries.joinToString(", ") { it.phrases.first() })
        append("The window in use is: ${focused?.name?.lowercase() ?: "none"}.")
    }

    /**
     * The operator: the model works through a task over several rounds, like operating a computer.
     * Each round it sees what is open and sends the next steps, then ends with DONE when finished.
     */
    fun operatorPrompt(focused: AppType?): String = systemPrompt(focused) + "\n" + """
        You are the operator of this shell, working like a person at a computer. Work in rounds:
        send a few DO lines, then you will be shown what is on screen now. Continue until the task
        is complete, then reply with a final SAY line and the line DONE. If the task cannot be done,
        say why and reply DONE. Never repeat a step that already worked. Ask before anything that
        spends money, sends messages, deletes or installs: the user must confirm those steps.
        At most $MAX_ROUNDS rounds.
    """.trimIndent()

    /** What the operator is shown after a round: the open windows, the one in use and its visible text. */
    fun observation(round: Int, windows: List<SpatialWindow>, focused: SpatialWindow?, focusedText: String, results: List<String>): String = buildString {
        appendLine("Round $round of $MAX_ROUNDS.")
        if (results.isNotEmpty()) appendLine("Steps run: " + results.joinToString("; "))
        val open = windows.filter { !it.app.isFixture && it.app != AppType.HOME }
        appendLine("Open windows: " + if (open.isEmpty()) "none" else open.joinToString(", ") {
            it.app.name.lowercase() + (if (it.minimized) " (minimized)" else "") + (if (it.locked) " (locked)" else "")
        })
        appendLine("In use: " + (focused?.app?.name?.lowercase() ?: "none"))
        if (focusedText.isNotBlank()) appendLine("It shows:\n" + focusedText.take(1500))
        append("Send the next DO lines, or SAY and DONE if the task is complete.")
    }

    fun parse(reply: String): AiPlan {
        val steps = mutableListOf<VoiceCommand>()
        val said = mutableListOf<String>()
        val rejected = mutableListOf<String>()
        var marked = false
        var done = false
        for (raw in reply.lines()) {
            val line = raw.trim().removePrefix("- ").trim('`', '*', ' ')
            when {
                line.startsWith("DO:", ignoreCase = true) -> {
                    marked = true
                    val text = line.substring(3).trim()
                    val command = parser.parse(text)
                    if (command == null || steps.size >= MAX_STEPS) rejected += text else steps += command
                }
                line.startsWith("SAY:", ignoreCase = true) -> { marked = true; said += line.substring(4).trim() }
                line.equals("DONE", ignoreCase = true) || line.startsWith("DONE:", ignoreCase = true) -> { marked = true; done = true }
            }
        }
        // A model that ignores the format is only ever heard, never obeyed.
        // A round with no steps is finished too, so the operator never loops on talk alone.
        return AiPlan(steps, if (marked) said.joinToString(" ") else reply.trim(), rejected, done || steps.isEmpty() || !marked)
    }

    private val RISKY = listOf(
        "delete", "remove", "buy", "purchase", "pay", "order", "send", "confirm", "transfer", "sign out", "log out",
        "post", "publish", "subscribe", "submit", "accept", "agree", "install"
    ).map { VoiceCommands.normalize(it) }

    /** Steps chosen by the AI that the user must approve. Its aim cannot be verified, so presses count. */
    fun needsConfirmation(command: VoiceCommand): Boolean = when (command) {
        VoiceCommand.CloseAll, VoiceCommand.Exit -> true
        is VoiceCommand.Do -> command.act in setOf(Act.CLICK, Act.LONG_CLICK, Act.ENTER, Act.CLEAR_TEXT, Act.CUT, Act.PASTE, Act.CLOSE_TAB)
        is VoiceCommand.Workspace -> command.save
        is VoiceCommand.ClickLabel -> VoiceCommands.normalize(command.label).let { label -> RISKY.any { it in label } }
        else -> false
    }
}

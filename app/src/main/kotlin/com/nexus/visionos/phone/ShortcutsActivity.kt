package com.nexus.visionos.phone

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.nexus.visionos.R
import com.nexus.visionos.xr.XrActivity
import com.nexus.visionos.xr.XrSettings
import com.nexus.xr.Act
import com.nexus.xr.AiControl
import com.nexus.xr.AppType
import com.nexus.xr.RoutineBook
import com.nexus.xr.RoutineEntry
import com.nexus.xr.RoutineList
import com.nexus.xr.VoiceCommands

/**
 * The user's own voice shortcuts, made by picking steps from a list. A shortcut can only be made of
 * Nexus's built-in commands, and ones that close things still ask first when they run.
 */
class ShortcutsActivity : ComponentActivity() {
    private lateinit var settings: XrSettings
    private lateinit var list: LinearLayout

    private fun entries() = RoutineList.read(settings.routines.ifBlank { getString(R.string.routines_example) })

    private fun save(entries: List<RoutineEntry>) {
        // A lone mark keeps an emptied list empty, where blank text would bring the example back.
        settings.routines = RoutineList.write(entries).ifBlank { RoutineList.OFF }
        draw()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        darkBars()
        settings = XrSettings(this)
        setContentView(page {
            heading(getString(R.string.routines_title))
            body(getString(R.string.routines_editor_help))
            pill(getString(R.string.routines_new), primary = true) { edit(null) }
            list = group()
            pill(getString(R.string.routines_restore)) { restore() }
        })
    }

    override fun onResume() {
        super.onResume()
        draw()
    }

    private fun draw() {
        list.removeAllViews()
        val all = entries()
        if (all.isEmpty()) list.body(getString(R.string.routines_none))
        all.forEachIndexed { index, entry ->
            list.card {
                toggle(entry.name, entry.steps.joinToString("  →  "), entry.enabled) { on ->
                    save(entries().mapIndexed { i, e -> if (i == index) e.copy(enabled = on) else e })
                }
                // A line typed by hand can hold something that is not a command; it is said here.
                RoutineList.problem(entry, all.filterIndexed { i, _ -> i != index && i < index })?.let {
                    body(getString(R.string.routines_broken, why(it)), PhoneColors.WARN, 13f)
                }
                pill(getString(R.string.routines_try)) {
                    startActivity(Intent(this@ShortcutsActivity, XrActivity::class.java).putExtra(XrActivity.EXTRA_ROUTINE, entry.name))
                }
                pill(getString(R.string.routines_edit)) { edit(index) }
                pill(getString(R.string.routines_delete)) {
                    AlertDialog.Builder(this@ShortcutsActivity).setTitle(entry.name).setMessage(R.string.routines_delete_ask)
                        .setPositiveButton(R.string.routines_delete) { _, _ -> save(entries().filterIndexed { i, _ -> i != index }) }
                        .setNegativeButton(android.R.string.cancel, null).show()
                }
            }
        }
    }

    private fun why(problem: RoutineBook.Problem) = getString(
        when (problem.kind) {
            RoutineBook.Kind.FORMAT -> R.string.routine_format
            RoutineBook.Kind.NAME_TAKEN -> R.string.routine_taken
            RoutineBook.Kind.UNKNOWN_STEP -> R.string.routine_unknown
            RoutineBook.Kind.TOO_MANY -> R.string.routine_too_many
        }
    ) + " " + problem.detail

    private fun restore() {
        AlertDialog.Builder(this).setTitle(R.string.routines_restore).setMessage(R.string.routines_restore_ask)
            .setPositiveButton(R.string.routines_restore) { _, _ -> settings.routines = ""; draw() }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /** [index] is the shortcut being changed; null makes a new one. */
    private fun edit(index: Int?) {
        val current = index?.let { entries().getOrNull(it) }
        val steps = current?.steps.orEmpty().toMutableList()
        val name = EditText(this).apply {
            hint = getString(R.string.routines_name_hint)
            setText(current?.name.orEmpty())
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        lateinit var shown: LinearLayout
        fun drawSteps() {
            shown.removeAllViews()
            steps.forEachIndexed { i, step ->
                shown.row("${i + 1}.  $step", getString(R.string.routines_remove_step)) { steps.removeAt(i); drawSteps() }
            }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(8), px(20), px(8))
            addView(name)
            shown = group()
            pill(getString(R.string.routines_add_step)) {
                if (steps.size >= AiControl.MAX_STEPS) {
                    Toast.makeText(context, R.string.routine_too_many, Toast.LENGTH_LONG).show()
                } else pickStep { steps += it; drawSteps() }
            }
        }
        drawSteps()
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (current == null) R.string.routines_new else R.string.routines_edit)
            .setView(ScrollView(this).apply { addView(column) })
            .setPositiveButton(R.string.set_save, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.show()
        // Set after showing, so that a shortcut with a problem leaves the editor open.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val entry = RoutineEntry(name.text.toString().trim(), steps.toList(), current?.enabled ?: true)
            val others = entries().filterIndexed { i, _ -> i != index }
            val problem = RoutineList.problem(entry, others)
            if (problem != null) Toast.makeText(this, why(problem), Toast.LENGTH_LONG).show()
            else {
                val all = entries()
                save(if (index == null) all + entry else all.mapIndexed { i, e -> if (i == index) entry else e })
                dialog.dismiss()
            }
        }
    }

    /** The commands as they would be said, and a box for the ones that take words. */
    private fun pickStep(picked: (String) -> Unit) {
        val parser = VoiceCommands()
        val apps = VoiceCommands.NAMES.filterKeys { it != AppType.HOME }.values.mapNotNull { names ->
            names.firstOrNull()?.let { "open $it" }
        }
        val acts = Act.entries.filter { it != Act.AGAIN }.mapNotNull { act -> act.phrases.firstOrNull() }
        val choices = (apps + acts).filter { parser.parse(it) != null }
        val own = getString(R.string.routines_type_step)
        AlertDialog.Builder(this).setTitle(R.string.routines_add_step)
            .setItems((listOf(own) + choices).toTypedArray()) { _, i ->
                if (i > 0) picked(choices[i - 1]) else typeStep(picked)
            }.show()
    }

    private fun typeStep(picked: (String) -> Unit) {
        val box = EditText(this).apply { hint = getString(R.string.routines_type_hint); isSingleLine = true }
        AlertDialog.Builder(this).setTitle(R.string.routines_type_step).setView(box)
            .setPositiveButton(R.string.set_save) { _, _ ->
                val step = box.text.toString().trim()
                if (VoiceCommands().parse(step) != null) picked(step)
                else Toast.makeText(this, getString(R.string.routine_unknown) + " " + step, Toast.LENGTH_LONG).show()
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
}

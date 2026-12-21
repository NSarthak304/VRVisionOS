package com.nexus.visionos.phone

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.nexus.visionos.Crashes
import com.nexus.visionos.MainActivity
import com.nexus.visionos.PassthroughActivity
import com.nexus.visionos.R
import com.nexus.visionos.SettingsActivity
import com.nexus.visionos.UpdateChecker
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.nexus.visionos.xr.BrowserData
import com.nexus.visionos.xr.Dial
import com.nexus.visionos.xr.dialGroups
import com.nexus.visionos.xr.Places
import com.nexus.visionos.xr.XrSettings
import com.nexus.visionos.xr.actionName
import com.nexus.visionos.xr.poseName
import com.nexus.visionos.xr.searchEngineName
import com.nexus.xr.HandPose
import com.nexus.xr.InputButton
import com.nexus.xr.PoseAction
import com.nexus.xr.Shortcuts
import com.nexus.xr.TextSearch
import kotlin.math.abs

/** [name] replaces the title where it is not a fixed string, such as a hand shape's name. */
private class Item(val title: Int, val detail: Int? = null, val name: String? = null, val add: LinearLayout.(String, String?) -> Unit)
/** [reset] names the settings that "reset this section" puts back; empty when there is nothing safe to reset. */
private class Category(val title: Int, val items: List<Item>, val reset: List<String> = emptyList(), val note: Int? = null)

private fun MainActivity.dialItem(dial: Dial) =
    choice(dial.title, { dial.names(this) }, dial.selected) { dial.pick(it) }

/** The settings each section can put back. Lists of the person's own things are never among them. */
private val LOOK_KEYS = listOf("passthrough", "scene", "dim", "quality", "walkTracking", "occlusion")
private val HEADSET_KEYS = listOf(
    "fitGap", "fitWidth", "fitHeight", "fitLeftX", "fitLeftY", "fitRightX", "fitRightY", "cameraTurns", "ipd", "distortion", "lensZoom"
)
private val WINDOW_KEYS = listOf(
    "windowDistance", "textScale", "freeResize", "keepApparentSize", "reduceMotion", "restoreLayout", "showStatus", "cursorSize"
)
private val INPUT_KEYS = listOf(
    "lookAndPinch", "poke", "handChoice", "smoothing", "longPressMs", "showHands", "palmShortcuts", "airInput", "swapHandSides",
    "pressRatio", "releaseRatio"
)
private val SOUND_KEYS = listOf("sounds", "spatialSound", "haptics")
private val VOICE_KEYS = listOf("voiceAutoStart", "voiceOfflineOnly", "wakeWord", "duckMedia", "voiceAi", "voiceLanguage", "conversation")
private val BROWSER_KEYS = listOf(
    "saveHistory", "restoreTabs", "desktopSites", "thirdPartyCookies", "searchEngine", "webTextZoom", "homePage"
)

private fun MainActivity.flag(title: Int, detail: Int?, read: () -> Boolean, write: (Boolean) -> Unit) =
    Item(title, detail) { name, about -> toggle(name, about, read()) { write(it) } }

private fun MainActivity.link(title: Int, detail: Int?, open: () -> Unit) =
    Item(title, detail) { name, about -> row(name, about, trailing = context.text("›", 22f, PhoneColors.SOFT)) { open() } }

private fun MainActivity.choice(
    title: Int, names: () -> List<String>, selected: () -> Int, label: String? = null, pick: (Int) -> Unit
) =
    Item(title, name = label) { name, _ ->
        val options = names()
        row(name, options.getOrNull(selected())) {
            AlertDialog.Builder(this@choice).setTitle(name)
                .setSingleChoiceItems(options.toTypedArray(), selected()) { dialog, i -> pick(i); dialog.dismiss(); refresh() }
                .show()
        }
    }

/** A line of text kept as typed; saving it empty goes back to the usual value. */
private fun MainActivity.typed(title: Int, detail: Int?, lines: Int, read: () -> String, write: (String) -> Unit) =
    Item(title, detail) { name, about ->
        row(name, read().lineSequence().firstOrNull()?.takeIf { it.isNotBlank() } ?: about) {
            val box = EditText(this@typed).apply {
                setText(read())
                if (lines == 1) {
                    isSingleLine = true
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                } else {
                    minLines = lines
                    gravity = Gravity.TOP or Gravity.START
                }
            }
            AlertDialog.Builder(this@typed).setTitle(name).apply { if (about != null) setMessage(about) }
                .setView(box)
                .setPositiveButton(R.string.set_save) { _, _ -> write(box.text.toString().trim().take(4000)); refresh() }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

/** Something that cannot be undone, so it is always asked about first. */
private fun MainActivity.erase(title: Int, detail: Int, action: () -> Unit) =
    Item(title, detail) { name, about ->
        row(name, about) {
            AlertDialog.Builder(this@erase).setTitle(name).setMessage(about)
                .setPositiveButton(name) { _, _ ->
                    action()
                    Toast.makeText(this@erase, R.string.cleared, Toast.LENGTH_SHORT).show()
                    refresh()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

private fun <T : Number> nearest(values: List<T>, value: T) =
    values.indices.minByOrNull { abs(values[it].toFloat() - value.toFloat()) } ?: 0

/** A shortcut and what it does, with a note when something else does the same. */
private fun LinearLayout.shortcutRow(name: String, now: PoseAction, also: List<String>, pick: (PoseAction) -> Unit) {
    val activity = context as MainActivity
    val actions = PoseAction.entries.map { actionName(activity, it) }
    val detail = actions[now.ordinal] + if (also.isEmpty()) "" else "  ·  " + activity.getString(R.string.shortcut_also, also.joinToString("، "))
    row(name, detail) {
        AlertDialog.Builder(activity).setTitle(name)
            .setSingleChoiceItems(actions.toTypedArray(), now.ordinal) { dialog, i ->
                pick(PoseAction.entries[i]); dialog.dismiss(); activity.refresh()
            }
            .show()
    }
}

private fun MainActivity.categories(): List<Category> {
    val xr = XrSettings(this)
    val distances = listOf(1.3f, 1.75f, 2.3f)
    val textSizes = listOf(0.85f, 1f, 1.15f, 1.35f)
    val dims = listOf(0f, 0.3f, 0.6f)
    val presses = listOf(1500, 2000, 3000, 4000)
    val pointers = listOf(0.6f, 0.8f, 1f, 1.25f, 1.5f, 1.8f)
    val webSizes = listOf(70, 85, 100, 120, 140, 170, 200)
    // How closely finger and thumb must come together; letting go is a little wider.
    val pinches = listOf(0.33f, 0.30f, 0.27f, 0.23f, 0.19f)
    fun strings(id: Int) = resources.getStringArray(id).toList()
    fun activity(type: Class<*>) = startActivity(Intent(this, type))
    return listOf(
        Category(R.string.set_look, listOf(
            flag(R.string.set_camera_view, R.string.set_camera_view_note, { xr.passthrough }) { xr.passthrough = it },
            choice(R.string.set_place, { strings(R.array.scenes).take(Places.count(this)) }, { xr.scene }) { xr.scene = it },
            choice(R.string.set_dim, { strings(R.array.set_dim_levels) }, { nearest(dims, xr.dim) }) { xr.dim = dims[it] },
            choice(R.string.set_glass, { strings(R.array.glass_levels) }, { xr.quality }) { xr.quality = it },
            link(R.string.photo_place, R.string.set_photo_note) { pickPhotoPlace() },
            flag(R.string.walk_mode, R.string.walk_safety, { xr.walkTracking }) { xr.walkTracking = it },
            flag(R.string.occlusion, R.string.set_occlusion_note, { xr.occlusion }) { xr.occlusion = it }
        ), LOOK_KEYS),
        Category(R.string.section_headset, listOf(
            link(R.string.lens_title, R.string.lens_note) { activity(LensActivity::class.java) },
            choice(R.string.set_camera_turn, { (0..3).map { "${it * 90}°" } }, { xr.cameraTurns }) { xr.cameraTurns = it }
        ), HEADSET_KEYS),
        Category(R.string.set_windows, listOf(
            choice(R.string.set_distance, { strings(R.array.set_distances) }, { nearest(distances, xr.windowDistance) }) { xr.windowDistance = distances[it] },
            choice(R.string.set_text_size, { textSizes.map { "${(it * 100).toInt()}%" } }, { nearest(textSizes, xr.textScale) }) { xr.textScale = textSizes[it] },
            flag(R.string.set_free_resize, null, { xr.freeResize }) { xr.freeResize = it },
            flag(R.string.keep_size, R.string.keep_size_note, { xr.keepApparentSize }) { xr.keepApparentSize = it },
            flag(R.string.reduce_motion, R.string.reduce_motion_note, { xr.reduceMotion }) { xr.reduceMotion = it },
            flag(R.string.set_restore, R.string.set_restore_note, { xr.restoreLayout }) { xr.restoreLayout = it },
            flag(R.string.set_status, null, { xr.showStatus }) { xr.showStatus = it },
            choice(R.string.cursor_size, { pointers.map { "${(it * 100).toInt()}%" } }, { nearest(pointers, xr.cursorSize) }) {
                xr.cursorSize = pointers[it]
            }
        ), WINDOW_KEYS),
        Category(R.string.set_input, listOf(
            flag(R.string.set_look_pinch, R.string.set_look_pinch_note, { xr.lookAndPinch }) { xr.lookAndPinch = it },
            flag(R.string.set_poke, R.string.set_poke_note, { xr.poke }) { xr.poke = it },
            choice(R.string.set_hand, { strings(R.array.hand_choices) }, { xr.handChoice }) { xr.handChoice = it },
            choice(R.string.set_smoothing, { strings(R.array.smoothing_levels) }, { xr.smoothing }) { xr.smoothing = it },
            choice(R.string.set_long_press, { presses.map { getString(R.string.set_seconds, it / 1000f) } },
                { nearest(presses, xr.longPressMs) }) { xr.longPressMs = presses[it] },
            flag(R.string.set_show_hands, null, { xr.showHands }) { xr.showHands = it },
            flag(R.string.set_palm, null, { xr.palmShortcuts }) { xr.palmShortcuts = it },
            flag(R.string.set_air_input, null, { xr.airInput }) { xr.airInput = it },
            flag(R.string.swap_sides, R.string.set_swap_note, { xr.swapHandSides }) { xr.swapHandSides = it },
            choice(R.string.set_pinch, { strings(R.array.set_pinch_levels) }, { nearest(pinches, xr.pressRatio) }) {
                xr.pressRatio = pinches[it]
                xr.releaseRatio = pinches[it] + 0.15f
            }
        ), INPUT_KEYS),
        Category(R.string.pose_heading, HandPose.entries.map { pose ->
            val also = Shortcuts.alsoOn(xr.poseAction(pose), HandPose.entries.associateWith { xr.poseAction(it) }, pose)
            Item(
                R.string.pose_heading, name = poseName(this, pose)
            ) { name, _ ->
                shortcutRow(name, xr.poseAction(pose), also.map { poseName(context, it) }) { xr.setPoseAction(pose, it) }
            }
        }, HandPose.entries.map { "pose_" + it.name }, R.string.pose_help),
        Category(R.string.input_buttons_heading, InputButton.entries.map { button ->
            val names = resources.getStringArray(R.array.input_button_names)
            val also = Shortcuts.alsoOn(xr.buttonAction(button), InputButton.entries.associateWith { xr.buttonAction(it) }, button)
            Item(R.string.input_buttons_heading, name = names[button.ordinal]) { name, _ ->
                shortcutRow(name, xr.buttonAction(button), also.map { names[it.ordinal] }) { xr.setButtonAction(button, it) }
            }
        }, InputButton.entries.map { "button_" + it.name }, R.string.input_buttons_note)
    ) + dialGroups(xr).map { group ->
        Category(group.title, group.dials.map { dialItem(it) }, group.dials.map { it.key }, group.note)
    } + listOf(
        Category(R.string.set_sound, listOf(
            flag(R.string.set_sounds, null, { xr.sounds }) { xr.sounds = it },
            flag(R.string.set_spatial_sound, R.string.set_spatial_sound_note, { xr.spatialSound }) { xr.spatialSound = it },
            flag(R.string.set_haptics, null, { xr.haptics }) { xr.haptics = it }
        ), SOUND_KEYS),
        Category(R.string.set_voice, listOf(
            link(R.string.voice_settings, R.string.set_voice_keys_note) { activity(SettingsActivity::class.java) },
            flag(R.string.set_voice_start, null, { xr.voiceAutoStart }) { xr.voiceAutoStart = it },
            flag(R.string.set_voice_offline, R.string.set_voice_offline_note, { xr.voiceOfflineOnly }) { xr.voiceOfflineOnly = it },
            flag(R.string.set_wake_word, null, { xr.wakeWord }) { xr.wakeWord = it },
            flag(R.string.set_duck_media, R.string.set_duck_media_note, { xr.duckMedia }) { xr.duckMedia = it },
            flag(R.string.set_voice_ai, R.string.set_voice_ai_note, { xr.voiceAi }) { xr.voiceAi = it },
            choice(R.string.set_voice_language, { strings(R.array.voice_languages) }, { xr.voiceLanguage }) { xr.voiceLanguage = it },
            flag(R.string.conversation_mode, R.string.set_conversation_note, { xr.conversation }) { xr.conversation = it },
            link(R.string.routines_title, R.string.routines_editor_note) { activity(ShortcutsActivity::class.java) }
        ), VOICE_KEYS),
        Category(R.string.app_browser, listOf(
            flag(R.string.set_history, null, { xr.saveHistory }) { xr.saveHistory = it },
            flag(R.string.set_tabs, null, { xr.restoreTabs }) { xr.restoreTabs = it },
            flag(R.string.set_desktop, null, { xr.desktopSites }) { xr.desktopSites = it },
            flag(R.string.set_cookies, R.string.set_cookies_note, { xr.thirdPartyCookies }) { xr.thirdPartyCookies = it },
            choice(R.string.set_search_engine, { (0..3).map(::searchEngineName) }, { xr.searchEngine }) { xr.searchEngine = it },
            choice(R.string.web_text_size, { webSizes.map { "$it%" } }, { nearest(webSizes, xr.webTextZoom) }) {
                xr.webTextZoom = webSizes[it]
            },
            typed(R.string.set_home_page, R.string.set_home_page_note, 1, { xr.homePage }) { xr.homePage = it }
        ), BROWSER_KEYS),
        Category(R.string.set_apps, listOf(
            link(R.string.native_open_setup, R.string.home_native_optional) { openNativeSetup() },
            typed(R.string.set_weather_city, R.string.set_weather_note, 1, { xr.weatherCity }) { xr.weatherCity = it }
        )),
        Category(R.string.set_system, listOf(
            flag(R.string.set_heat, R.string.set_heat_note, { xr.adaptiveHeat }) { xr.adaptiveHeat = it },
            flag(R.string.set_crashes, R.string.set_crashes_note, { Crashes.isOn(this) }) { Crashes.setOn(this, it) },
            link(R.string.passthrough, null) { activity(PassthroughActivity::class.java) },
            link(R.string.learn_setup_again, null) {
                startActivity(Intent(this, OnboardingActivity::class.java).putExtra(OnboardingActivity.EXTRA_REVIEW, true))
            },
            flag(R.string.gpu_tracking, R.string.set_gpu_note, { xr.gpuTracking }) { xr.gpuTracking = it }
        )),
        Category(R.string.section_data, listOf(
            erase(R.string.clear_history, R.string.set_clear_history_note) { BrowserData.clearHistory(this) },
            erase(R.string.sign_out_all, R.string.set_sign_out_note) { BrowserData.clearAll(this) },
            erase(R.string.clear_words, R.string.set_clear_words_note) {
                getSharedPreferences("words", Context.MODE_PRIVATE).edit().clear().apply()
            },
            erase(R.string.reset_settings, R.string.set_reset_note) { xr.reset() }
        ))
    )
}

/** Settings grouped by subject, with one search across all of them. */
fun MainActivity.settingsTab(page: LinearLayout) {
    page.heading(getString(R.string.tab_settings))
    lateinit var results: LinearLayout
    page.searchBox(getString(R.string.set_search), settingQuery) {
        settingQuery = it
        fillSettings(results)
    }
    results = page.group()
    fillSettings(results)
    val version = packageManager.getPackageInfo(packageName, 0).versionName
    page.body(getString(R.string.set_version, version.orEmpty()) + "\n" + getString(R.string.check_updates) + " ›", size = 13f)
    // Tapping the version line checks GitHub for a newer release right now.
    val activity = this
    page.getChildAt(page.childCount - 1)?.setOnClickListener {
        lifecycleScope.launch { UpdateChecker.check(activity, manual = true) }
    }
}

private fun MainActivity.fillSettings(into: LinearLayout) {
    into.removeAllViews()
    var shown = 0
    for (category in categories()) {
        val heading = getString(category.title)
        val matching = category.items.filter {
            TextSearch.matches(settingQuery, heading, it.name ?: getString(it.title), it.detail?.let(::getString).orEmpty())
        }
        if (matching.isEmpty()) continue
        shown += matching.size
        into.card {
            section(heading)
            category.note?.let { body(getString(it), size = 13f) }
            matching.forEach { item -> item.add(this, item.name ?: getString(item.title), item.detail?.let(::getString)) }
            // Only under a whole section, not under search results that show part of one.
            if (settingQuery.isBlank() && category.reset.isNotEmpty()) pill(getString(R.string.reset_section)) {
                AlertDialog.Builder(this@fillSettings)
                    .setTitle(getString(R.string.reset_section))
                    .setMessage(getString(R.string.reset_section_ask, heading))
                    .setPositiveButton(R.string.reset_section) { _, _ ->
                        XrSettings(this@fillSettings).resetOnly(category.reset)
                        refresh()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }
    if (shown == 0) into.body(getString(R.string.set_nothing))
}

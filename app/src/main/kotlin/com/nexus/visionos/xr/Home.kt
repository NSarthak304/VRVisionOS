package com.nexus.visionos.xr

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.nexus.visionos.R
import com.nexus.xr.PoseAction
import com.nexus.xr.InputButton
import com.nexus.xr.Act
import com.nexus.xr.AppType
import com.nexus.xr.Lesson
import com.nexus.xr.MicUse
import com.nexus.xr.SecondPress
import com.nexus.xr.TutorialProgress
import kotlin.math.roundToInt

private class Entry(val label: String, val icon: Int, val colours: IntArray, val action: () -> Unit)

/** A staggered grid of round app icons, in pages. */
internal fun home(context: Context, shell: Shell): SpatialApp {
    fun app(type: AppType) = APP_INFO.getValue(type).let { Entry(context.getString(it.title), it.icon, it.colours) { shell.open(type) } }
    val exit = Entry(context.getString(R.string.exit_spatial), R.drawable.ic_ui_exit, intArrayOf(0xFF8A93A6.toInt(), 0xFF3B414F.toInt())) {
        shell.exit()
    }
    // The calculator sits in the very middle of the first page.
    val pages = listOf(
        listOf(
            listOf(app(AppType.BROWSER), app(AppType.PHOTOS), app(AppType.FILES)),
            listOf(app(AppType.NOTES), app(AppType.CLOCK), app(AppType.CALCULATOR), app(AppType.MEDIA), app(AppType.ASSISTANT)),
            listOf(app(AppType.CAMERA), app(AppType.FIT), app(AppType.CENTER), app(AppType.SETTINGS))
        ),
        listOf(
            listOf(app(AppType.TASKS), app(AppType.CALENDAR), app(AppType.WEATHER), app(AppType.PAINT), app(AppType.NATIVE_APPS)),
            listOf(app(AppType.STORE), app(AppType.OBJECTS), app(AppType.CONVERTER), app(AppType.GAMES), app(AppType.VOICE)),
            listOf(app(AppType.TUTORIAL), app(AppType.SPACES), app(AppType.CHECKUP), app(AppType.STATUS), app(AppType.SKILLS), exit)
        )
    )
    var page = 0
    var openLibrary: () -> Unit = {}
    lateinit var status: TextView
    lateinit var grid: LinearLayout
    lateinit var indicator: TextView
    fun show() {
        grid.removeAllViews()
        for (items in pages[page]) {
            val line = LinearLayout(context).apply { gravity = Gravity.CENTER; clipChildren = false; layoutDirection = View.LAYOUT_DIRECTION_LTR }
            for (entry in items) {
                line.addView(
                    context.appIcon(entry.icon, entry.label, entry.colours, context.px(60), entry.action),
                    LinearLayout.LayoutParams(context.px(94), -2).apply { setMargins(context.px(3), 0, context.px(3), 0) }
                )
            }
            grid.addView(line, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        indicator.text = (pages.indices).joinToString("  ") { if (it == page) "●" else "○" }
    }
    val view = context.vertical {
        if (Look.arise) addView(android.widget.TextClock(context).apply {
            format12Hour = "h:mm"; format24Hour = "HH:mm"
            textSize = 22f; setTextColor(-1); gravity = Gravity.CENTER
            dotMatrix()
        }, LinearLayout.LayoutParams(-1, context.px(34)))
        status = text(size = 12f).apply { gravity = Gravity.CENTER; maxLines = 2 }
        status.layoutParams = LinearLayout.LayoutParams(-1, context.px(if (Look.arise) 30 else 40))
        grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
        addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        // As tall as the status line, so the middle row is centred in the window.
        row(height = context.px(40)) {
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            val back = iconKey(R.drawable.ic_ui_back) { page = (page + pages.size - 1) % pages.size; show() }
            indicator = TextView(context).apply { setTextColor(-1); gravity = Gravity.CENTER; textSize = 12f }
            addView(indicator, LinearLayout.LayoutParams(context.px(90), -1))
            val next = iconKey(R.drawable.ic_ui_forward) { page = (page + 1) % pages.size; show() }
            for (button in listOf(back, next)) button.layoutParams = LinearLayout.LayoutParams(context.px(54), context.px(30))
            removeView(next)
            addView(next)
            key(context.getString(R.string.library_open)) { openLibrary() }.also {
                it.textSize = 12f
                it.layoutParams = LinearLayout.LayoutParams(context.px(130), context.px(30)).apply { marginStart = context.px(14) }
            }
        }
    }
    // The grid of icons and the searchable list take turns in the same window.
    val frame = FrameLayout(context).apply { clipChildren = false; addView(view) }
    var library: LibraryPanel? = null
    var listing = false
    openLibrary = {
        val panel = library ?: LibraryPanel(context, shell) {
            listing = false
            library?.view?.visibility = View.GONE
            view.visibility = View.VISIBLE
        }.also { library = it; frame.addView(it.view) }
        listing = true
        view.visibility = View.GONE
        panel.view.visibility = View.VISIBLE
        panel.show()
    }
    show()
    Log.i("NexusXR", "Home built")
    val stop = ticker(2000) {
        status.text = if (shell.settings.showStatus) shell.statusLine() else ""
        if (listing) library?.refresh()
    }
    if (shell.takeAllAppsRequest()) openLibrary()
    return SpatialApp(frame, stop).apply {
        handOnly = { listing && library?.showsPhoneApps == true }
        command = { act ->
            when {
                act == Act.ALL_APPS -> { if (!listing) openLibrary(); true }
                !listing && (act == Act.SCROLL_LEFT || act == Act.SCROLL_RIGHT) -> {
                    page = (page + (if (act == Act.SCROLL_RIGHT) 1 else pages.size - 1)) % pages.size
                    show()
                    true
                }
                else -> false
            }
        }
    }
}

private fun networkName(context: Context): String {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
    return context.getString(
        when {
            capabilities == null -> R.string.net_offline
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> R.string.net_wifi
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> R.string.net_mobile
            else -> R.string.net_other
        }
    )
}

/** Quick settings: sound, light, surroundings, microphone, windows, tracking and the way out. */
internal fun controlCenter(context: Context, shell: Shell): SpatialApp {
    val settings = shell.settings
    val exitPress = SecondPress()
    var places = false
    lateinit var header: TextView
    lateinit var state: TextView
    lateinit var tiles: LinearLayout
    var exitWasArmed = false
    fun refresh() {
        val battery = context.applicationContext.getSystemService(BatteryManager::class.java)
        val time = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date())
        header.text = "$time    ${context.getString(R.string.battery, battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))}" +
            (if (battery.isCharging) " +" else "") + "    ${networkName(context)}"
        val microphone = context.getString(
            when (shell.microphoneUse()) {
                MicUse.NOT_ALLOWED -> R.string.mic_state_not_allowed
                MicUse.OFF -> R.string.mic_state_off
                MicUse.VOICE_CONTROL -> R.string.mic_state_voice
                MicUse.DICTATION -> R.string.mic_state_dictation
                MicUse.ASSISTANT -> R.string.mic_state_assistant
                MicUse.TEST -> R.string.mic_state_test
            }
        )
        val immersion = (settings.dim / XrSettings.MAX_DIM * 100).roundToInt()
        state.text = microphone + "  ·  " + context.getString(R.string.volume_level, shell.volumePercent()) + "  ·  " +
            context.getString(R.string.immersion_level, immersion) + "\n" + shell.trackingLine().replace("\n", "  ·  ")
    }
    fun build() {
        tiles.removeAllViews()
        exitWasArmed = exitPress.armed(SystemClock.uptimeMillis())
        if (places) {
            Log.i("NexusXR", "Control Center lists places")
            tiles.scrollingArea { placeRows(shell) { build() } }
            tiles.row(height = context.px(44)) { key(context.getString(R.string.library_back)) { places = false; build() } }
            return
        }
        fun line(add: LinearLayout.() -> Unit) = tiles.row(1f) { add() }
        fun LinearLayout.tile(icon: Int, label: Int, active: Boolean = false, action: () -> Unit) =
            iconKey(icon, context.getString(label), active = active) { action(); build(); refresh() }
        line {
            tile(R.drawable.ic_ui_volume_down, R.string.volume_less) { shell.volume(-1) }
            tile(R.drawable.ic_ui_volume_up, R.string.volume_more) { shell.volume(1) }
            tile(R.drawable.ic_ui_dim, R.string.bright_less) { shell.brightness(-0.15f) }
            tile(R.drawable.ic_ui_bright, R.string.bright_more) { shell.brightness(0.15f) }
        }
        line {
            tile(R.drawable.ic_ui_camera, if (settings.passthrough) R.string.env_camera else R.string.env_virtual, settings.passthrough) {
                settings.passthrough = !settings.passthrough; shell.settingsChanged()
            }
            tile(R.drawable.ic_ui_photos, R.string.library_places) { places = true }
            tile(R.drawable.ic_ui_farther, R.string.immersion_less) { settings.dim -= 0.2f }
            tile(R.drawable.ic_ui_nearer, R.string.immersion_more) { settings.dim += 0.2f }
        }
        line {
            tile(R.drawable.ic_ui_farther, R.string.crown_less) { shell.turnCrown(-1) }
            tile(R.drawable.ic_ui_nearer, R.string.crown_more) { shell.turnCrown(1) }
            tile(R.drawable.ic_ui_launcher, R.string.floating_home, settings.floatingHome) { settings.floatingHome = !settings.floatingHome }
            tile(R.drawable.ic_ui_bright, R.string.torch, shell.isTorch()) { shell.toggleTorch() }
            iconKey(R.drawable.ic_ui_assistant, shell.aiLabel()) { shell.nextAi(); build(); refresh() }
        }
        line {
            tile(R.drawable.ic_ui_assistant, R.string.ask_window) { shell.askAboutWindow(null) }
            tile(R.drawable.ic_ui_photos, R.string.window_picture) { shell.screenshotWindow() }
        }
        line {
            tile(R.drawable.ic_ui_reload, R.string.ctl_recenter) { shell.recenter() }
            tile(R.drawable.ic_ui_launcher, R.string.ctl_arrange) { shell.arrange() }
            tile(R.drawable.ic_ui_media, R.string.cinema) { shell.toggleCinema() }
            tile(R.drawable.ic_ui_tabs, R.string.ctl_headset, shell.isHeadset()) { shell.toggleHeadset() }
            tile(R.drawable.ic_ui_mic, R.string.app_voice, shell.isListening()) { shell.toggleVoiceControl() }
        }
        line {
            tile(R.drawable.ic_ui_practice, R.string.ctl_hands, settings.showHands) { settings.showHands = !settings.showHands }
            tile(R.drawable.ic_ui_center, if (settings.lookAndPinch) R.string.ctl_aim_look else R.string.ctl_aim_hand, settings.lookAndPinch) {
                settings.lookAndPinch = !settings.lookAndPinch; shell.settingsChanged()
            }
            tile(R.drawable.ic_ui_spaces, modeLabel(settings.mode), settings.mode != XrSettings.MODE_SIT) { shell.nextMode(); build(); refresh() }
            tile(R.drawable.ic_ui_fit, R.string.calibrate) { shell.startCalibration() }
            val locked = shell.windowLocked(AppType.CENTER) == true
            tile(R.drawable.ic_ui_lock, if (locked) R.string.unlock_window else R.string.lock_window, locked) { shell.toggleWindowLock() }
        }
        // Walk mode's room tools.
        if (settings.mode == XrSettings.MODE_WALK) line {
            tile(R.drawable.ic_ui_fit, R.string.room_scan) { shell.scanRoom() }
            tile(R.drawable.ic_ui_lock, R.string.room_pin) { shell.pinToWalls() }
        }
        line {
            tile(R.drawable.ic_ui_launcher, R.string.app_home) { shell.open(AppType.HOME) }
            tile(R.drawable.ic_ui_settings, R.string.app_controls) { shell.open(AppType.SETTINGS) }
            // One stray pinch must not end the session.
            tile(R.drawable.ic_ui_exit, if (exitWasArmed) R.string.exit_again else R.string.exit_spatial, exitWasArmed) {
                if (exitPress.press(SystemClock.uptimeMillis())) shell.exit()
            }
        }
    }
    val view = context.vertical {
        header = text(size = 15f).apply { gravity = Gravity.CENTER }
        state = text(size = 11f).apply { gravity = Gravity.CENTER; maxLines = 2 }
        tiles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(tiles, LinearLayout.LayoutParams(-1, 0, 1f))
    }
    build()
    val stop = ticker(1000) {
        refresh()
        // The second-press offer lapses by itself.
        if (exitWasArmed && !exitPress.armed(SystemClock.uptimeMillis())) build()
    }
    return SpatialApp(view, stop)
}

/** All spatial settings, grouped, in one scrolling list. */
internal fun settingsApp(context: Context, shell: Shell): SpatialApp {
    val settings = shell.settings
    val refreshers = mutableListOf<() -> Unit>()
    lateinit var status: TextView
    fun refresh() = refreshers.forEach { it() }
    fun LinearLayout.heading(id: Int) = text(context.getString(id), 13f).also { it.alpha = 0.75f }
    /** A button whose label always shows the current value. */
    fun LinearLayout.option(label: () -> String, action: () -> Unit) {
        val button = key(label()) { action(); shell.settingsChanged(); refresh() }
        refreshers += { button.text = label() }
    }
    fun onOff(value: Boolean) = context.getString(if (value) R.string.on else R.string.off)
    fun named(id: Int, value: String) = context.getString(id) + ": " + value
    /** An on/off setting: its name with a visionOS-style switch that slides when it changes. */
    fun LinearLayout.switchOption(label: Int, value: () -> Boolean, action: () -> Unit) {
        val knob = SwitchDrawable(context.resources.displayMetrics.density, value())
        val button = key(context.getString(label)) { action(); shell.settingsChanged(); refresh() }
        button.contentDescription = named(label, onOff(value()))
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, knob, null)
        button.compoundDrawablePadding = context.px(6)
        refreshers += {
            knob.set(value())
            button.contentDescription = named(label, onOff(value()))
        }
    }
    fun choice(id: Int, index: Int) = context.resources.getStringArray(id)[index]
    val view = context.scrolling {
        status = text(size = 12f)
        heading(R.string.section_view)
        row(height = context.px(56)) {
            option({ context.getString(if (settings.passthrough) R.string.env_camera else R.string.env_virtual) }) { settings.passthrough = !settings.passthrough }
            option({ named(R.string.scene, choice(R.array.scenes, settings.scene)) }) { settings.scene = Places.next(context, settings.scene) }
            option({ named(R.string.ctl_glass, choice(R.array.glass_levels, settings.quality)) }) { settings.quality = (settings.quality + 1) % 3 }
        }
        row(height = context.px(52)) { key(context.getString(R.string.photo_place)) { shell.pickPhotoPlace() } }
        row(height = context.px(56)) {
            option({ named(R.string.mode, modeName(context, settings.mode)) }) { shell.nextMode() }
            switchOption(R.string.heat_adapt, { settings.adaptiveHeat }) { settings.adaptiveHeat = !settings.adaptiveHeat }
        }
        row(height = context.px(56)) {
            switchOption(R.string.ctl_hands, { settings.showHands }) { settings.showHands = !settings.showHands }
            switchOption(R.string.occlusion, { settings.occlusion }) { settings.occlusion = !settings.occlusion }
            option({ context.getString(R.string.cinema) }) { shell.toggleCinema() }
        }
        heading(R.string.section_hands)
        row(height = context.px(56)) {
            option({ named(R.string.click_style, context.getString(if (settings.poke) R.string.click_poke else R.string.click_pinch)) }) { settings.poke = !settings.poke }
            option({ named(R.string.aim, context.getString(if (settings.lookAndPinch) R.string.aim_head else R.string.aim_hand)) }) { settings.lookAndPinch = !settings.lookAndPinch }
            option({ named(R.string.which_hand, choice(R.array.hand_choices, settings.handChoice)) }) { settings.handChoice = (settings.handChoice + 1) % 3 }
        }
        row(height = context.px(56)) {
            option({ named(R.string.smoothing, choice(R.array.smoothing_levels, settings.smoothing)) }) { settings.smoothing = (settings.smoothing + 1) % 3 }
            option({ context.getString(R.string.calibrate) }) { shell.startCalibration() }
            switchOption(R.string.swap_sides, { settings.swapHandSides }) { settings.swapHandSides = !settings.swapHandSides }
        }
        row(height = context.px(52)) {
            option({ named(R.string.mode, modeName(context, settings.mode)) }) { shell.nextMode() }
            switchOption(R.string.air_input, { settings.airInput }) { settings.airInput = !settings.airInput }
        }
        text(context.getString(R.string.air_input_help), 11f).alpha = 0.7f
        heading(R.string.section_headset)
        row(height = context.px(52)) { option({ context.getString(R.string.app_fit) }) { shell.open(AppType.FIT) } }
        row(height = context.px(46)) {
            option({ context.getString(R.string.ctl_headset) }) { shell.toggleHeadset() }
            option({ context.getString(R.string.lens_grid) }) { shell.toggleLensGrid() }
            option({ context.getString(R.string.ctl_rotate_camera) }) { settings.cameraTurns = (settings.cameraTurns + 1) % 4 }
        }
        row(height = context.px(52)) {
            switchOption(R.string.headset_tap, { settings.headsetTap }) { settings.headsetTap = !settings.headsetTap }
            switchOption(R.string.dwell_select, { settings.dwellSelect }) { settings.dwellSelect = !settings.dwellSelect }
        }
        row(height = context.px(52)) {
            switchOption(R.string.vr_remote, { settings.vrRemote }) { settings.vrRemote = !settings.vrRemote }
            switchOption(R.string.gaze_keyboard, { settings.gazeKeyboard }) { settings.gazeKeyboard = !settings.gazeKeyboard }
            switchOption(R.string.floating_home, { settings.floatingHome }) { settings.floatingHome = !settings.floatingHome }
        }
        row(height = context.px(52)) {
            switchOption(R.string.hold_to_talk, { settings.holdToTalk }) { settings.holdToTalk = !settings.holdToTalk }
            switchOption(R.string.tidy_dictation, { settings.tidyDictation }) { settings.tidyDictation = !settings.tidyDictation }
            switchOption(R.string.speak_ai, { settings.speakAi }) { settings.speakAi = !settings.speakAi }
        }
        row(height = context.px(52)) {
            switchOption(R.string.focus_brackets, { settings.focusBrackets }) { settings.focusBrackets = !settings.focusBrackets }
            switchOption(R.string.confirm_sheets, { settings.confirmSheets }) { settings.confirmSheets = !settings.confirmSheets }
        }
        text(context.getString(R.string.vr_remote_help), 11f).alpha = 0.7f
        row(height = context.px(52)) {
            switchOption(R.string.headset_look_pinch, { settings.headsetLookPinch }) { settings.headsetLookPinch = !settings.headsetLookPinch }
            switchOption(R.string.pinch_ring, { settings.pinchRing }) { settings.pinchRing = !settings.pinchRing }
            switchOption(R.string.pinch_home, { settings.pinchHome }) { settings.pinchHome = !settings.pinchHome }
        }
        row(height = context.px(46)) {
            switchOption(R.string.torch, { shell.isTorch() }) { shell.toggleTorch() }
            switchOption(R.string.compact_bars, { settings.compactBars }) { settings.compactBars = !settings.compactBars }
        }
        row(height = context.px(46)) {
            switchOption(R.string.title_strips, { !settings.noTitleStrip }) { settings.noTitleStrip = !settings.noTitleStrip }
            switchOption(R.string.hide_corners, { settings.hideCorners }) { settings.hideCorners = !settings.hideCorners }
        }
        row(height = context.px(46)) {
            switchOption(R.string.arise_look, { settings.ariseLook }) { shell.setAriseLook(!settings.ariseLook) }
            switchOption(R.string.holo_effects, { settings.holoEffects }) { settings.holoEffects = !settings.holoEffects }
            switchOption(R.string.hud_readout, { settings.hudReadout }) { settings.hudReadout = !settings.hudReadout }
        }
        row(height = context.px(46)) {
            switchOption(R.string.anime_effects, { settings.animeEffects }) { settings.animeEffects = !settings.animeEffects }
            switchOption(R.string.ai_operator, { settings.aiOperator }) { settings.aiOperator = !settings.aiOperator }
            switchOption(R.string.think_longer, { settings.thinkLonger }) { settings.thinkLonger = !settings.thinkLonger }
        }
        text(context.getString(R.string.vr_box_help), 11f).alpha = 0.7f
        fun LinearLayout.stepper(label: () -> String, less: () -> Unit, more: () -> Unit) = row(height = context.px(46)) {
            iconKey(R.drawable.ic_ui_farther) { less(); shell.settingsChanged(); refresh() }
            val title = text(label(), 13f)
            removeView(title)
            addView(title, LinearLayout.LayoutParams(0, -1, 3f))
            title.gravity = Gravity.CENTER
            refreshers += { title.text = label() }
            iconKey(R.drawable.ic_ui_nearer) { more(); shell.settingsChanged(); refresh() }
        }
        stepper({ "IPD %.0f mm".format(settings.ipd * 1000) }, { settings.ipd -= 0.002f }, { settings.ipd += 0.002f })
        stepper({ named(R.string.lens_curve, "%.2f".format(settings.distortion)) }, { settings.distortion -= 0.03f }, { settings.distortion += 0.03f })
        stepper({ named(R.string.lens_zoom, "%.2f".format(settings.lensZoom)) }, { settings.lensZoom -= 0.03f }, { settings.lensZoom += 0.03f })
        heading(R.string.app_voice)
        row(height = context.px(56)) {
            option({ context.getString(if (shell.isListening()) R.string.voice_stop else R.string.voice_start) }) { shell.toggleVoiceControl() }
            switchOption(R.string.voice_auto, { settings.voiceAutoStart }) { settings.voiceAutoStart = !settings.voiceAutoStart }
            option({ named(R.string.voice_language, choice(R.array.voice_languages, settings.voiceLanguage)) }) { settings.voiceLanguage = (settings.voiceLanguage + 1) % 2 }
        }
        row(height = context.px(56)) {
            switchOption(R.string.voice_offline_only, { settings.voiceOfflineOnly }) { settings.voiceOfflineOnly = !settings.voiceOfflineOnly }
            switchOption(R.string.voice_wake, { settings.wakeWord }) { settings.wakeWord = !settings.wakeWord }
            switchOption(R.string.voice_ai, { settings.voiceAi }) { settings.voiceAi = !settings.voiceAi }
        }
        text(context.getString(R.string.voice_privacy), 11f).alpha = 0.7f
        row(height = context.px(46)) { option({ context.getString(R.string.voice_command_list) }) { shell.open(AppType.VOICE) } }
        heading(R.string.section_windows)
        row(height = context.px(56)) {
            switchOption(R.string.free_resize, { settings.freeResize }) { settings.freeResize = !settings.freeResize }
            switchOption(R.string.palm_shortcuts, { settings.palmShortcuts }) { settings.palmShortcuts = !settings.palmShortcuts }
            switchOption(R.string.status_line, { settings.showStatus }) { settings.showStatus = !settings.showStatus }
        }
        row(height = context.px(56)) {
            switchOption(R.string.reduce_motion, { settings.reduceMotion }) { settings.reduceMotion = !settings.reduceMotion }
            switchOption(R.string.keep_size, { settings.keepApparentSize }) { settings.keepApparentSize = !settings.keepApparentSize }
        }
        stepper({ named(R.string.window_distance, "%.2f m".format(settings.windowDistance)) }, { settings.windowDistance -= 0.15f }, { settings.windowDistance += 0.15f })
        stepper({ named(R.string.text_size, "%.0f%%".format(settings.textScale * 100)) }, { settings.textScale -= 0.05f }, { settings.textScale += 0.05f })
        stepper({ named(R.string.cursor_size, "%.1f".format(settings.cursorSize)) }, { settings.cursorSize -= 0.2f }, { settings.cursorSize += 0.2f })
        stepper({ named(R.string.long_press_time, "%.2f s".format(settings.longPressMs / 1000f)) }, { settings.longPressMs -= 250 }, { settings.longPressMs += 250 })
        text(context.getString(R.string.size_buttons_note), 11f).alpha = 0.7f
        row(height = context.px(56)) {
            switchOption(R.string.gpu_tracking, { settings.gpuTracking }) {
                settings.gpuTracking = !settings.gpuTracking
                status.text = context.getString(R.string.restart_needed)
            }
        }
        heading(R.string.app_browser)
        row(height = context.px(56)) {
            option({ named(R.string.search_engine, searchEngineName(settings.searchEngine)) }) { settings.searchEngine = (settings.searchEngine + 1) % 4 }
            switchOption(R.string.restore_tabs, { settings.restoreTabs }) { settings.restoreTabs = !settings.restoreTabs }
            switchOption(R.string.save_history, { settings.saveHistory }) { settings.saveHistory = !settings.saveHistory }
        }
        row(height = context.px(56)) {
            switchOption(R.string.desktop_sites, { settings.desktopSites }) { settings.desktopSites = !settings.desktopSites }
            switchOption(R.string.third_party_cookies, { settings.thirdPartyCookies }) { settings.thirdPartyCookies = !settings.thirdPartyCookies }
        }
        stepper({ named(R.string.web_text_size, "${settings.webTextZoom}%") }, { settings.webTextZoom -= 10 }, { settings.webTextZoom += 10 })
        text(context.getString(R.string.browser_data_note), 11f).alpha = 0.7f
        for (group in dialGroups(settings)) {
            heading(group.title)
            if (group.note != null) text(context.getString(group.note), 11f).alpha = 0.7f
            for (pair in group.dials.chunked(2)) row(height = context.px(52)) {
                for (dial in pair) option({ context.getString(dial.title) + ": " + dial.names(context)[dial.selected()] }) {
                    dial.pick((dial.selected() + 1) % dial.names(context).size)
                }
            }
        }
        heading(R.string.input_buttons_heading)
        text(context.getString(R.string.input_buttons_note), 11f).alpha = 0.7f
        for (pair in InputButton.entries.chunked(2)) row(height = context.px(52)) {
            for (button in pair) option({
                context.resources.getStringArray(R.array.input_button_names)[button.ordinal] + ": " +
                    actionName(context, settings.buttonAction(button))
            }) { settings.setButtonAction(button, PoseAction.entries[(settings.buttonAction(button).ordinal + 1) % PoseAction.entries.size]) }
        }
        heading(R.string.section_data)
        /** Destructive choices ask a second time on the same button. */
        fun LinearLayout.careful(label: Int, action: () -> Unit) {
            var armedAt = 0L
            lateinit var button: android.widget.Button
            button = key(context.getString(label), tint = 0xFF9A9A) {
                val now = android.os.SystemClock.uptimeMillis()
                if (armedAt == 0L || now - armedAt > 6000) {
                    armedAt = now
                    button.text = context.getString(R.string.press_again)
                } else {
                    armedAt = 0
                    button.text = context.getString(label)
                    action()
                    status.text = context.getString(R.string.cleared)
                }
            }
        }
        row(height = context.px(56)) {
            careful(R.string.clear_history) { BrowserData.clearHistory(context) }
            careful(R.string.sign_out_all) { BrowserData.clearAll(context) }
            careful(R.string.reset_settings) { settings.reset(); shell.settingsChanged(); refresh() }
        }
        heading(R.string.section_feedback)
        row(height = context.px(52)) {
            switchOption(R.string.spatial_sound, { settings.spatialSound }) { settings.spatialSound = !settings.spatialSound }
        }
        row(height = context.px(56)) {
            switchOption(R.string.sounds, { settings.sounds }) { settings.sounds = !settings.sounds }
            switchOption(R.string.vibration, { settings.haptics }) { settings.haptics = !settings.haptics }
            switchOption(R.string.restore_layout, { settings.restoreLayout }) { settings.restoreLayout = !settings.restoreLayout }
        }
        row(height = context.px(46)) {
            option({ context.getString(R.string.ctl_recenter) }) { shell.recenter() }
            option({ context.getString(R.string.ctl_arrange) }) { shell.arrange() }
            option({ context.getString(R.string.app_tutorial) }) { shell.open(AppType.TUTORIAL) }
        }
        row(height = context.px(46)) {
            option({ context.getString(R.string.clear_words) }) {
                context.applicationContext.getSharedPreferences("words", Context.MODE_PRIVATE).edit().clear().apply()
                status.text = context.getString(R.string.words_cleared)
            }
            option({ context.getString(R.string.exit_spatial) }) { shell.exit() }
        }
    }
    val stop = ticker(1000) { status.text = shell.statusLine() }
    return SpatialApp(view, stop)
}

/** Walks through the gestures; a lesson is practised only by doing its own action. */
internal fun tutorial(context: Context, shell: Shell): SpatialApp {
    val progress = TutorialProgress(shell.settings.tutorialMastered)
    var targetTaps = 0
    var longPresses = 0
    lateinit var title: TextView
    lateinit var target: android.widget.Button
    lateinit var practice: ScrollView
    lateinit var button: android.widget.Button
    val stats = shell.stats
    val steps = context.resources.getStringArray(R.array.tutorial_steps)
    fun counter() = when (progress.current) {
        Lesson.TAP -> targetTaps
        // Counts as one action once the list has really been scrolled.
        Lesson.SCROLL -> if (practice.scrollY > context.px(60)) 1 else 0
        Lesson.MOVE -> stats.moves
        Lesson.RESIZE -> stats.resizes
        Lesson.PALM -> stats.palms
        Lesson.LONG_PRESS -> longPresses
        Lesson.DISTANCE -> stats.distances
        Lesson.OPEN_APP -> stats.opens
        Lesson.MINIMIZE -> stats.minimizes
        Lesson.CLOSE -> stats.closes
        Lesson.RECENTER -> stats.recenters
        Lesson.LOCK -> stats.locks
        null -> 0
    }
    fun show() {
        val lesson = progress.current
        title.text = if (lesson != null) "${progress.number}/${steps.size}  ${steps[lesson.ordinal]}"
        else context.getString(R.string.tutorial_summary, progress.practised.size, steps.size)
        target.visibility = if (lesson == Lesson.TAP || lesson == Lesson.LONG_PRESS) View.VISIBLE else View.GONE
        target.setText(if (lesson == Lesson.LONG_PRESS) R.string.tutorial_hold_target else R.string.tutorial_target)
        practice.visibility = if (lesson == Lesson.SCROLL) View.VISIBLE else View.INVISIBLE
        practice.scrollTo(0, 0)
        progress.begin(counter())
        button.setText(if (lesson != null) R.string.skip_step else R.string.start_over)
    }
    val view = context.vertical {
        title = text(size = 17f)
        row(height = context.px(56)) {
            target = key(context.getString(R.string.tutorial_target), tint = 0x5AB0FF) { targetTaps++ }
            target.setOnLongClickListener { longPresses++; true }
        }
        practice = context.scrolling { for (i in 1..30) text("•  $i", 18f) }
        addView(FrameLayout(context).apply { addView(practice) }, LinearLayout.LayoutParams(-1, 0, 1f))
        row(height = context.px(56)) {
            key(context.getString(R.string.app_practice), tint = 0x9CD2FF) { shell.open(AppType.PRACTICE) }
            button = key("") {
                // Having used the tutorial stops it opening by itself; it is not the same as practising.
                shell.settings.tutorialSeen = true
                if (progress.current != null) progress.skip() else progress.restart()
                show()
            }
        }
    }
    show()
    val stop = ticker(250) {
        if (progress.observe(counter())) {
            shell.settings.tutorialMastered = progress.encode()
            if (progress.current == null) shell.settings.tutorialSeen = true
            show()
        }
    }
    return SpatialApp(view, stop)
}

/** Sit, Walk or Drive: how windows behave as the person moves. */
internal fun modeLabel(mode: Int) = when (mode) {
    XrSettings.MODE_WALK -> R.string.mode_walk
    XrSettings.MODE_DRIVE -> R.string.mode_drive
    else -> R.string.mode_sit
}

internal fun modeName(context: Context, mode: Int): String = context.getString(modeLabel(mode))

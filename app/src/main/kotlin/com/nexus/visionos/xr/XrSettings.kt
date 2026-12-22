package com.nexus.visionos.xr

import android.content.Context
import com.nexus.xr.ClickStyle
import com.nexus.xr.GestureConfig
import com.nexus.xr.HandChoice
import com.nexus.xr.HandPose
import com.nexus.xr.HeadsetFit
import com.nexus.xr.InputButton
import com.nexus.xr.PoseAction
import kotlin.reflect.KProperty

/** Everything adjustable in spatial mode, kept between launches. */
class XrSettings(context: Context) {
    private val prefs = context.getSharedPreferences("xr", Context.MODE_PRIVATE)

    init {
        // The old Walk switch becomes Walk mode.
        if (prefs.contains("walkTracking")) {
            prefs.edit().putInt("mode", if (prefs.getBoolean("walkTracking", false)) MODE_WALK else MODE_SIT)
                .remove("walkTracking").apply()
        }
    }

    private inner class Bool(private val default: Boolean) {
        operator fun getValue(owner: Any?, p: KProperty<*>) = prefs.getBoolean(p.name, default)
        operator fun setValue(owner: Any?, p: KProperty<*>, v: Boolean) = prefs.edit().putBoolean(p.name, v).apply()
    }
    private inner class Number(private val default: Int, private val range: IntRange) {
        operator fun getValue(owner: Any?, p: KProperty<*>) = prefs.getInt(p.name, default).coerceIn(range)
        operator fun setValue(owner: Any?, p: KProperty<*>, v: Int) = prefs.edit().putInt(p.name, v.coerceIn(range)).apply()
    }
    private inner class Text(private val default: String) {
        operator fun getValue(owner: Any?, p: KProperty<*>) = prefs.getString(p.name, default) ?: default
        operator fun setValue(owner: Any?, p: KProperty<*>, v: String) = prefs.edit().putString(p.name, v).apply()
    }
    /** Returns every setting to its starting value. Files, notes and sign-ins are not touched. */
    fun reset() {
        // The user's own shortcuts and saved workspaces are their content, not settings.
        val keep = listOf("routines", "workWindows", "studyWindows", "cinemaWindows").associateWith { prefs.getString(it, null) }
        val edit = prefs.edit().clear()
        keep.forEach { (name, value) -> if (value != null) edit.putString(name, value) }
        edit.apply()
    }
    private inner class Decimal(private val default: Float, private val low: Float, private val high: Float) {
        operator fun getValue(owner: Any?, p: KProperty<*>) = prefs.getFloat(p.name, default).coerceIn(low, high)
        operator fun setValue(owner: Any?, p: KProperty<*>, v: Float) = prefs.edit().putFloat(p.name, v.coerceIn(low, high)).apply()
    }

    var passthrough by Bool(true)
    /**
     * How windows behave as the person moves. Sit: arranged all around. Walk: ARCore position
     * tracking, so windows stay in place in the room. Drive: windows travel along, for passengers.
     */
    var mode by Number(MODE_SIT, MODE_SIT..MODE_DRIVE)
    /** Walk mode, which is the one that uses ARCore position tracking. */
    var walkTracking: Boolean
        get() = mode == MODE_WALK
        set(on) { mode = if (on) MODE_WALK else MODE_SIT }
    /** Does less work as the phone heats up. It never stops the app. */
    var adaptiveHeat by Bool(true)
    /** The assistant keeps listening after each reply until the user says goodbye. */
    var conversation by Bool(true)
    /** 0 flat tint, 1 frosted, 2 frosted with colour fringes. */
    var quality by Number(1, 0..2)
    /** Virtual place; see [Places]. */
    var scene by Number(0, 0..7)
    var spatialSound by Bool(true)
    /** The user's voice shortcuts, one per line; empty until they save their own. */
    var routines by Text("")
    var workWindows by Text("")
    var studyWindows by Text("")
    var cinemaWindows by Text("")
    var dim by Decimal(0f, 0f, MAX_DIM)
    var showHands by Bool(true)
    /** A Bluetooth or USB mouse, keyboard or game controller works inside the view. */
    var airInput by Bool(true)
    fun poseAction(pose: HandPose): PoseAction =
        PoseAction.entries.firstOrNull { it.name == prefs.getString("pose_" + pose.name, null) } ?: pose.usual
    fun setPoseAction(pose: HandPose, action: PoseAction) = prefs.edit().putString("pose_" + pose.name, action.name).apply()
    fun buttonAction(button: InputButton): PoseAction =
        PoseAction.entries.firstOrNull { it.name == prefs.getString("button_" + button.name, null) } ?: button.usual
    fun setButtonAction(button: InputButton, action: PoseAction) = prefs.edit().putString("button_" + button.name, action.name).apply()
    var occlusion by Bool(false)
    var cameraTurns by Number(0, 0..3)

    var ipd by Decimal(0.063f, 0.052f, 0.074f)
    var distortion by Decimal(0.22f, 0f, 0.6f)
    private var fitGap by Decimal(0f, -HeadsetFit.MAX_GAP, HeadsetFit.MAX_GAP)
    private var fitWidth by Decimal(1f, HeadsetFit.MIN_SIZE, HeadsetFit.MAX_SIZE)
    private var fitHeight by Decimal(1f, HeadsetFit.MIN_SIZE, HeadsetFit.MAX_SIZE)
    private var fitLeftX by Decimal(0f, -HeadsetFit.MAX_MOVE, HeadsetFit.MAX_MOVE)
    private var fitLeftY by Decimal(0f, -HeadsetFit.MAX_MOVE, HeadsetFit.MAX_MOVE)
    private var fitRightX by Decimal(0f, -HeadsetFit.MAX_MOVE, HeadsetFit.MAX_MOVE)
    private var fitRightY by Decimal(0f, -HeadsetFit.MAX_MOVE, HeadsetFit.MAX_MOVE)
    /** Where the two headset pictures sit on the screen. */
    var fit: HeadsetFit
        get() = HeadsetFit(fitGap, fitWidth, fitHeight, fitLeftX, fitLeftY, fitRightX, fitRightY)
        set(value) = value.clamped().let {
            fitGap = it.gap; fitWidth = it.width; fitHeight = it.height
            fitLeftX = it.leftX; fitLeftY = it.leftY; fitRightX = it.rightX; fitRightY = it.rightY
        }
    var lensZoom by Decimal(1f, 0.7f, 1.3f)

    var lookAndPinch by Bool(false)
    /** In the headset, a tap anywhere on the screen (a VR Box trigger) clicks what the view centre aims at. */
    var headsetTap by Bool(true)
    /** In the headset, looking at a control for a moment clicks it, for viewers with no button at all. */
    var dwellSelect by Bool(true)
    /** In the headset, a Bluetooth VR remote or selfie button clicks (volume up, play) and opens Home (volume down). */
    var vrRemote by Bool(true)
    /** Holding the remote's Home key talks to the AI assistant; a short press still opens Home. */
    var holdToTalk by Bool(true)
    /** In the headset, corner brackets mark the control being looked at. */
    var focusBrackets by Bool(true)
    /** Steps that wait for "confirm", and deleting files, ask with a glass sheet as well as by voice. */
    var confirmSheets by Bool(true)
    /** Dictated sentences are cleaned up by the AI model (punctuation, capitals, filler words) before typing. */
    var tidyDictation by Bool(true)
    /** The AI model's answers to voice requests are spoken aloud as well as shown. */
    var speakAi by Bool(true)
    /** The Crown: how much of the chosen virtual place fades in over the camera view. */
    var blend by Decimal(0f, 0f, 1f)
    /** Home floats without a frame, as on visionOS. */
    var floatingHome by Bool(true)
    /** In the headset the keyboard opens larger and its keys click after a shorter look. */
    var gazeKeyboard by Bool(true)
    /** In the headset the head aims and a pinch anywhere clicks, even with look-and-pinch off. */
    var headsetLookPinch by Bool(true)
    /** A ring around the hand cursor closes as the fingers come together. */
    var pinchRing by Bool(true)
    /** A pinch held for a second where no window is brings Home. */
    var pinchHome by Bool(true)
    /** Gravity for the 3D objects. Windows never fall. */
    var gravity by Bool(true)
    /** Windows not in use show only their bar and close button, as on visionOS. */
    var compactBars by Bool(true)
    /** No title strip above each window, as on visionOS. */
    var noTitleStrip by Bool(true)
    /** The Arise look (black, white and red, dot-matrix numbers). Off brings back the visionOS glass. */
    var ariseLook by Bool(true)
    /** Arise HUD: hologram edges, scan lines and the readout along the top of the view. */
    var holoEffects by Bool(true)
    var hudReadout by Bool(true)
    /** Anime touches: level-up bursts, speed lines when apps open, cel-shaded 3D objects, the skill wheel. */
    var animeEffects by Bool(true)
    /** The AI works through a request in rounds, looking at the result after each, like operating a computer. */
    var aiOperator by Bool(true)
    /** Lets the operator's model think more before acting (Claude effort "high" instead of "medium"). */
    var thinkLonger by Bool(false)
    /** Experience from finished quests. */
    var xp by Number(0, 0..10_000_000)
    /** Resize corners appear only on the window being looked at. */
    var hideCorners by Bool(true)
    var poke by Bool(false)
    var handChoice by Number(0, 0..2)
    var smoothing by Number(1, 0..2)
    var pressRatio by Decimal(0.27f, 0.1f, 0.5f)
    var releaseRatio by Decimal(0.42f, 0.2f, 0.75f)
    var swapHandSides by Bool(false)

    var longPressMs by Number(2000, 1500..4000)
    var freeResize by Bool(true)
    /** Windows jump into place and only fade; Android's own "remove animations" does the same. */
    var reduceMotion by Bool(false)
    /** Windows look as big when moved nearer or farther. */
    var keepApparentSize by Bool(false)
    /** Text size inside windows. Takes effect for windows opened afterwards. */
    var textScale by Decimal(1f, 0.85f, 1.35f)
    var windowDistance by Decimal(1.75f, 1.1f, 2.8f)
    var palmShortcuts by Bool(true)
    var cursorSize by Decimal(1f, 0.6f, 1.8f)
    var showStatus by Bool(true)
    var gpuTracking by Bool(false)

    /** Hands-free voice control starts together with spatial mode. */
    var voiceAutoStart by Bool(false)
    /** Refuse any recognizer that may send audio off the phone. */
    var voiceOfflineOnly by Bool(true)
    /** 0 the phone's language, 1 English. */
    var voiceLanguage by Number(0, 0..1)
    /** The space opened last, as a [com.nexus.xr.Space] ordinal; Claude answers only in Work. */
    var space by Number(0, 0..2)
    /** Only react to sentences that start with "Arise". */
    var wakeWord by Bool(false)
    /** Play in-app video and sound quietly while the microphone is listening. */
    var duckMedia by Bool(true)
    /** Sentences that are not commands go to the configured AI model as text. */
    var voiceAi by Bool(true)

    var searchEngine by Number(0, 0..3)
    var homePage by Text("")
    var thirdPartyCookies by Bool(false)
    var desktopSites by Bool(false)
    var saveHistory by Bool(true)
    var restoreTabs by Bool(true)
    var webTextZoom by Number(100, 60..200)
    var weatherCity by Text("")

    // The listening caption.
    var captionShow by Bool(true)
    /** A [com.nexus.xr.CaptionSpot]. */
    var captionSpot by Number(0, 0..3)
    var captionSize by Decimal(1f, 0.7f, 1.7f)
    /** How far in from the corner, in percent of the way to the middle. */
    var captionInset by Number(18, 0..40)
    var captionHoldSeconds by Number(4, 0..30)
    var captionLines by Number(2, 1..4)
    /** 0 clear, 1 soft, 2 solid. */
    var captionBackground by Number(2, 0..2)
    var captionEngineName by Bool(true)

    /** How long short messages stay, in percent of the usual time. */
    var messageTime by Number(100, 50..300)
    var messageSize by Decimal(1f, 0.8f, 1.5f)
    /** 0 white, 1 blue, 2 green, 3 yellow, 4 pink. */
    var cursorColour by Number(0, 0..4)
    var windowOpacity by Number(100, 60..100)
    var soundVolume by Number(100, 20..100)
    /** 0 light, 1 normal, 2 strong. */
    var hapticStrength by Number(1, 0..2)
    /** How far one spoken scroll goes, in percent of the window. */
    var scrollStep by Number(70, 30..100)
    var photoCountdown by Number(0, 0..10)
    /** Stops a recording after this many minutes; 0 leaves it running. */
    var recordMinutes by Number(0, 0..30)
    /** A quiet sound that belongs to the chosen virtual place. */
    var ambientSound by Bool(false)
    var ambientVolume by Number(35, 5..100)
    /** Short hints that can each be dismissed for good. */
    var tips by Bool(true)

    /** Puts only these settings back to their starting values. */
    fun resetOnly(names: List<String>) = prefs.edit().apply { names.forEach(::remove) }.apply()

    var sounds by Bool(true)
    var haptics by Bool(true)
    var restoreLayout by Bool(true)
    var tutorialSeen by Bool(false)
    /** Lessons really practised, as saved by TutorialProgress. */
    var tutorialMastered: String
        get() = prefs.getString("tutorialMastered", "") ?: ""
        set(v) = prefs.edit().putString("tutorialMastered", v).apply()
    var folder: String
        get() = prefs.getString("folder", "") ?: ""
        set(v) = prefs.edit().putString("folder", v).apply()
    var savedLayout: String
        get() = prefs.getString("savedLayout", "") ?: ""
        set(v) = prefs.edit().putString("savedLayout", v).apply()
    var layout: String
        get() = prefs.getString("layout", "") ?: ""
        set(v) = prefs.edit().putString("layout", v).apply()

    companion object {
        /** The darkest the surroundings are made; Control Center calls this full immersion. */
        const val MAX_DIM = 0.85f
        const val MODE_SIT = 0
        const val MODE_WALK = 1
        const val MODE_DRIVE = 2
    }

    fun gestures() = GestureConfig(
        if (poke) ClickStyle.POKE else ClickStyle.PINCH, pressRatio, releaseRatio, smoothing, HandChoice.entries[handChoice]
    )
}

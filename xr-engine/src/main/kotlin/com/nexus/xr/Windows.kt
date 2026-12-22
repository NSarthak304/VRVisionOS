package com.nexus.xr

import kotlin.math.*

enum class AppType {
    HOME, BROWSER, NOTES, CALCULATOR, CLOCK, MEDIA, SETTINGS, ASSISTANT, KEYBOARD,
    CENTER, TUTORIAL, PHOTOS, FILES, CAMERA, FIT, SPACES, PRACTICE, CHECKUP,
    TASKS, CALENDAR, PAINT, CONVERTER, GAMES, WEATHER, VOICE,
    /** The list of installed Android apps, and the window one of them runs in. */
    NATIVE_APPS, NATIVE,
    /** Free apps from F-Droid, and links to Google Play. */
    STORE,
    /** Solid 3D shapes that feel gravity; windows never do. */
    OBJECTS,
    /** Anime-style status screen: level, experience and the phone's stats. */
    STATUS,
    /** A round menu of favourite actions. */
    SKILLS,
    /** The taskbar under the windows. */
    DOCK;

    /** Part of the room, not an app window: never the window in use, never saved or rearranged. */
    val isFixture get() = this == KEYBOARD || this == DOCK || this == SKILLS
}

/** A flat window on a sphere around the user, always facing the centre. */
data class SpatialWindow(
    val id: Int,
    val app: AppType,
    val yaw: Float,
    val pitch: Float,
    val distance: Float,
    val width: Float,
    val height: Float,
    val scale: Float = 1f,
    val minimized: Boolean = false,
    /** Bent around the viewer like a cinema screen. */
    val curved: Boolean = false,
    /** The middle of the sphere the window sits on: where the viewer stood when it was placed. */
    val anchor: Vec3 = Vec3(0f, 0f, 0f),
    /** A slide in the room without turning, left by dragging one corner while the other stays put. */
    val nudge: Vec3 = Vec3(0f, 0f, 0f),
    /** The distance at which [scale] is the true size; the window then looks as big from nearer or farther. Zero: fixed size. */
    val sizeAt: Float = 0f,
    /** Stays where it is: no dragging, resizing or moving, and tidying up leaves it alone. It can still be used and closed. */
    val locked: Boolean = false,
    /** Turned about the line of sight, in radians: a tilted window. Zero is upright. */
    val roll: Float = 0f
) {
    /** How much the window grows or shrinks to make up for its distance. */
    val follow get() = if (sizeAt > 0f) (distance / sizeAt).coerceIn(MIN_FOLLOW, MAX_FOLLOW) else 1f
    /** Metres on screen for each metre of the window's own width or height. */
    val zoom get() = scale * follow
    val w get() = width * zoom
    val h get() = height * zoom
    val pivot get() = anchor + nudge
    val center get() = pivot + direction(yaw, pitch) * distance
    private val levelRight get() = Vec3(cos(yaw), 0f, sin(yaw))
    private val levelUp get() = Vec3(-sin(yaw) * sin(pitch), cos(pitch), cos(yaw) * sin(pitch))
    val right get() = if (roll == 0f) levelRight else levelRight * cos(roll) + levelUp * sin(roll)
    val up get() = if (roll == 0f) levelUp else levelUp * cos(roll) - levelRight * sin(roll)
    val forward get() = direction(yaw, pitch)
    fun point(u: Float, v: Float): Vec3 {
        if (!curved) return center + right * u + up * v
        // A cylinder of radius [distance] around the viewer; [u] is arc length.
        val angle = u / distance
        return pivot + (forward * cos(angle) + right * sin(angle)) * distance + up * v
    }

    companion object {
        const val BAR = 0.075f
        /** Distance from the content's lower edge to the middle of the control row. */
        const val CONTROL_DROP = 0.062f
        const val CONTROL_RADIUS = 0.032f
        const val CONTROL_GAP = 0.03f
        const val MIN_SCALE = 0.5f
        const val MAX_SCALE = 2.2f
        const val MIN_FOLLOW = 0.6f
        const val MAX_FOLLOW = 2f
        /** Limits for a window's own width and height in metres, before scaling. */
        const val MIN_SIDE = 0.4f
        const val MAX_SIDE = 2.0f
        /** A window can be tilted this far either way. */
        const val MAX_ROLL = 1.5708f
        const val ROLL_STEP = 0.2618f
    }
}

/** BACK and ROTATE exist only on a window running another Android app. */
enum class Region {
    CONTENT, TITLE, GRAB, CLOSE, MINIMIZE, FARTHER, NEARER, RESIZE, RESIZE_LEFT, BACK, ROTATE, LOCK,
    /** The ornament beside the window in use: Home, bring here, keyboard and voice. */
    ORN_HOME, ORN_HERE, ORN_KEYBOARD, ORN_VOICE;

    val isOrnament get() = this == ORN_HOME || this == ORN_HERE || this == ORN_KEYBOARD || this == ORN_VOICE
}

/** [u] and [v] are content coordinates in [0,1] from the top left (clamped outside it). */
data class Hit(val windowId: Int, val region: Region, val t: Float, val u: Float, val v: Float)

/** One item under a window, centred at ([x], [y]) in window-local metres. */
data class Control(val region: Region, val x: Float, val y: Float, val halfWidth: Float, val halfHeight: Float)

/**
 * The separated controls under a window: close, minimize, grab bar, farther, nearer and the
 * pin that locks the window to its place in the room, with a
 * gap between each. A resize handle hugs each lower corner, clear of the row and the content.
 * Drawing and hit testing share this.
 */
fun controlLayout(win: SpatialWindow, ornament: Boolean = false, compact: Boolean = false): List<Control> {
    // The taskbar has only a handle under it, to move it by. It has no close or minimize button.
    if (win.app == AppType.DOCK) return listOf(
        Control(Region.GRAB, 0f, -win.h / 2 - Dock.HANDLE_DROP, (win.w * 0.25f).coerceIn(0.05f, 0.12f), 0.02f)
    )
    val r = SpatialWindow.CONTROL_RADIUS
    val gap = SpatialWindow.CONTROL_GAP
    val grabHalf = (win.w * 0.15f).coerceIn(0.06f, 0.13f)
    val y = -win.h / 2 - SpatialWindow.CONTROL_DROP
    val first = grabHalf + gap + r
    val second = first + 2 * r + gap
    val back = second + 2 * r + gap
    val cornerX = win.w / 2 + CORNER
    val cornerY = -win.h / 2 + 0.025f
    val native = if (win.app != AppType.NATIVE) emptyList() else listOf(
        Control(Region.ROTATE, -(back + 2 * r + gap), y, r, r),
        Control(Region.BACK, -back, y, r, r)
    )
    // As on visionOS, a window not in use shows only its bar and a small close button beside it.
    if (compact) return listOf(
        // Where the full row has it, so pressing it (which brings the window into use) still lands.
        Control(Region.CLOSE, -second, y, r * COMPACT_CLOSE, r * COMPACT_CLOSE),
        Control(Region.GRAB, 0f, y, grabHalf, r),
        Control(Region.RESIZE_LEFT, -cornerX, cornerY, CORNER, CORNER),
        Control(Region.RESIZE, cornerX, cornerY, CORNER, CORNER)
    )
    return native + ornamentLayout(win, ornament) + listOf(
        Control(Region.CLOSE, -second, y, r, r),
        Control(Region.MINIMIZE, -first, y, r, r),
        Control(Region.GRAB, 0f, y, grabHalf, r),
        Control(Region.FARTHER, first, y, r, r),
        Control(Region.NEARER, second, y, r, r),
        Control(Region.LOCK, back, y, r, r),
        Control(Region.RESIZE_LEFT, -cornerX, cornerY, CORNER, CORNER),
        Control(Region.RESIZE, cornerX, cornerY, CORNER, CORNER)
    )
}

private const val CORNER = 0.035f

/** The close button of a window not in use is this much smaller. */
const val COMPACT_CLOSE = 0.75f

/** Gap between the buttons stacked in an ornament. */
const val ORNAMENT_GAP = 0.016f

/**
 * Like a visionOS ornament: a vertical pill of shortcuts floating beside the left edge of the
 * window in use, clear of its resize corner. Home and the keyboard have none of their own.
 */
fun ornamentLayout(win: SpatialWindow, shown: Boolean): List<Control> {
    if (!shown || win.app == AppType.HOME || win.app.isFixture) return emptyList()
    val r = SpatialWindow.CONTROL_RADIUS
    val x = -(win.w / 2 + 2 * CORNER + 0.03f + r)
    val step = 2 * r + ORNAMENT_GAP
    val order = listOf(Region.ORN_HOME, Region.ORN_HERE, Region.ORN_KEYBOARD, Region.ORN_VOICE)
    return order.mapIndexed { i, region -> Control(region, x, (1.5f - i) * step, r, r) }
}

/** Where a ray meets a window: distance along the ray, then local metres from the centre. */
fun planeHit(ray: Ray, win: SpatialWindow): Triple<Float, Float, Float>? {
    if (win.curved) {
        // A cylinder around the window's anchor; the viewer may have walked away from its middle.
        val from = ray.origin - win.pivot
        val a = ray.direction dot win.right
        val b = ray.direction dot win.up
        val c = ray.direction dot win.forward
        val ox = from dot win.right
        val oy = from dot win.up
        val oz = from dot win.forward
        val flat = a * a + c * c
        if (flat < 1e-8f) return null
        val half = ox * a + oz * c
        val under = half * half - flat * (ox * ox + oz * oz - win.distance * win.distance)
        if (under < 0f) return null
        val t = (-half + sqrt(under)) / flat
        val z = oz + t * c
        if (t <= 0f || z <= 0f) return null
        return Triple(t, atan2(ox + t * a, z) * win.distance, oy + t * b)
    }
    val normal = win.forward
    val denom = ray.direction dot normal
    if (denom <= 1e-4f) return null
    val t = ((win.center - ray.origin) dot normal) / denom
    if (t <= 0f) return null
    val p = ray.origin + ray.direction * t - win.center
    return Triple(t, p dot win.right, p dot win.up)
}

fun contentCoords(win: SpatialWindow, x: Float, y: Float) =
    Pair((x / win.w + 0.5f).coerceIn(0f, 1f), (0.5f - y / win.h).coerceIn(0f, 1f))

fun hitTest(ray: Ray, win: SpatialWindow, ornament: Boolean = false, compact: Boolean = false, titleStrip: Boolean = true): Hit? {
    val (t, x, y) = planeHit(ray, win) ?: return null
    val halfW = win.w / 2
    val halfH = win.h / 2
    val region = when {
        abs(x) <= halfW && abs(y) <= halfH -> Region.CONTENT
        titleStrip && win.app != AppType.DOCK && abs(x) <= halfW && y > halfH && y <= halfH + SpatialWindow.BAR -> Region.TITLE
        y < -halfH || abs(x) > halfW -> {
            // Hit areas reach into half of each gap, which forgives an unsteady hand.
            val slack = SpatialWindow.CONTROL_GAP * 0.45f
            controlLayout(win, ornament, compact).firstOrNull {
                abs(x - it.x) <= it.halfWidth + slack && abs(y - it.y) <= it.halfHeight + slack
            }?.region ?: return null
        }
        else -> return null
    }
    val (u, v) = contentCoords(win, x, y)
    return Hit(win.id, region, t, u, v)
}

/** The same spot and size in the room, turned to face [viewer] and described from there. */
fun SpatialWindow.seenFrom(viewer: Vec3): SpatialWindow {
    val to = center - viewer
    val far = to.length
    if (far < 0.3f) return this
    val way = to * (1f / far)
    return copy(
        anchor = viewer, nudge = Vec3(0f, 0f, 0f), distance = far,
        yaw = atan2(way.x, -way.z), pitch = asin(way.y.coerceIn(-1f, 1f)),
        sizeAt = if (sizeAt > 0f) sizeAt * far / distance else 0f
    )
}

/**
 * The order windows are painted in, farthest first. The renderer has no depth test, so the last
 * window painted is the one seen where two overlap. Distances are compared in whole centimetres, so
 * windows at the same distance keep the given (focus) order instead of rounding noise deciding.
 * Drawing and picking both use this.
 */
fun paintOrder(windows: List<SpatialWindow>, eye: Vec3): List<SpatialWindow> =
    windows.sortedByDescending { ((it.center - eye).length * 100f).roundToInt() }

/**
 * Saves window arrangements relative to the viewing direction, so they come back in the same
 * shape wherever the user faces next time.
 */
/** One window as it was left. [packageName] is set only for an Android app window. */
data class SavedWindow(val window: SpatialWindow, val packageName: String? = null)

object LayoutCodec {
    fun encode(windows: List<SpatialWindow>, headYaw: Float, headPitch: Float): String =
        windows.filter { !it.minimized && it.app != AppType.DOCK }.joinToString(";") { entry(it, headYaw, headPitch) }

    fun decode(text: String, headYaw: Float, headPitch: Float): List<SpatialWindow> =
        decodeSession(text, headYaw, headPitch).filter { it.packageName == null }.map { it.window }

    /**
     * Everything that was open, to be put back next time: minimized windows too, and each Android
     * app window with the package it showed ([packages], by window id). An Android app window
     * whose package is not known is left out, as there would be nothing to put in it.
     */
    fun encodeSession(
        windows: List<SpatialWindow>, headYaw: Float, headPitch: Float, packages: Map<Int, String> = emptyMap()
    ): String = windows.filter { it.app != AppType.DOCK }.mapNotNull { window ->
        val packageName = if (window.app == AppType.NATIVE) packages[window.id] ?: return@mapNotNull null else null
        entry(window, headYaw, headPitch) + "," + window.minimized + (packageName?.let { ",$it" } ?: "")
    }.joinToString(";")

    fun decodeSession(text: String, headYaw: Float, headPitch: Float): List<SavedWindow> =
        text.split(';').mapNotNull { item ->
            val p = item.split(',')
            if (p.size != 6 && p.size !in 8..11) return@mapNotNull null
            val app = AppType.entries.firstOrNull { it.name == p[0] && it != AppType.DOCK } ?: return@mapNotNull null
            val packageName = if (app == AppType.NATIVE) p.getOrNull(10)?.takeIf(PACKAGE::matches) ?: return@mapNotNull null else null
            val n = (1..4).map { p[it].toFloatOrNull()?.takeIf { v -> v.isFinite() } ?: return@mapNotNull null }
            val window = SpatialWindow(
                0, app, headYaw + n[0], (headPitch + n[1]).coerceIn(-1.1f, 1.1f), n[2].coerceIn(0.9f, 3.5f),
                side(p.getOrNull(6)), side(p.getOrNull(7)),
                n[3].coerceIn(SpatialWindow.MIN_SCALE, SpatialWindow.MAX_SCALE), curved = p[5].substringBefore('+') == "true",
                locked = p[5].endsWith(LOCK),
                minimized = p.getOrNull(9) == "true",
                sizeAt = p.getOrNull(8)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.3f, 10f) ?: 0f
            )
            SavedWindow(window, packageName)
            // One window for each built-in app, and one for each Android app.
        }.distinctBy { it.window.app to it.packageName }

    private fun entry(window: SpatialWindow, headYaw: Float, headPitch: Float): String {
        val it = flatten(window)
        val yaw = atan2(sin(it.yaw - headYaw), cos(it.yaw - headYaw))
        val flags = it.curved.toString() + if (it.locked) LOCK else ""
        return "${it.app.name},$yaw,${it.pitch - headPitch},${it.distance},${it.scale},$flags,${it.width},${it.height},${it.sizeAt}"
    }

    private const val LOCK = "+lock"
    private val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

    /** A slid window is saved as where it is from its anchor, since only angles and distance are stored. */
    private fun flatten(window: SpatialWindow) =
        if (window.nudge.length < 0.001f) window else window.seenFrom(window.anchor)

    /** Zero means "use the app's normal size". */
    private fun side(text: String?) = text?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }
        ?.coerceIn(SpatialWindow.MIN_SIDE, SpatialWindow.MAX_SIDE) ?: 0f
}

private val ORIGIN = Vec3(0f, 0f, 0f)
private val FAN = floatArrayOf(0f, 0.62f, -0.62f, 1.24f, -1.24f, 0f)
private val NEAR_TURNS = listOf(0f, 0.62f, -0.62f, 1.24f, -1.24f)
private val FAR_TURNS = listOf(1.86f, -1.86f, 2.48f, -2.48f)
/** How far apart rows are, in radians: a little more than a tall app window takes up. */
private const val ROW = 0.72f

/** Window list in focus order: the last element is focused. Not thread safe. */
class WindowManager(
    /** No limit unless one is given; then the window used longest ago makes room. */
    private val maxWindows: Int = Int.MAX_VALUE
) {
    private val items = mutableListOf<SpatialWindow>()
    private var nextId = 1

    /** Where the viewer is now. New, restored and rearranged windows are placed around this point. */
    var viewer = Vec3(0f, 0f, 0f)

    /**
     * The view is about to be recentred: the place at [from] becomes the middle and the direction
     * [turn] (a yaw) becomes straight ahead. Locked windows are moved the opposite way, so they
     * stay exactly where they were put in the room. Unlocked ones are left to be rearranged.
     */
    fun keepLockedThrough(turn: Float, from: Vec3 = Vec3(0f, 0f, 0f)) {
        fun turned(v: Vec3): Vec3 {
            val c = kotlin.math.cos(turn)
            val s = kotlin.math.sin(turn)
            // Yaw is atan2(x, -z): the vector's yaw drops by [turn].
            val ahead = -v.z
            return Vec3(v.x * c - ahead * s, v.y, -(ahead * c + v.x * s))
        }
        for (i in items.indices) {
            val w = items[i]
            if (!w.locked) continue
            val yaw = w.yaw - turn
            items[i] = w.copy(
                yaw = kotlin.math.atan2(kotlin.math.sin(yaw), kotlin.math.cos(yaw)),
                anchor = turned(w.anchor - from), nudge = turned(w.nudge)
            )
        }
    }

    /**
     * Turns every window, the dock and keyboard included, by [by] radians about the viewer, as if
     * they were carried along. Used in Drive mode, where the car's turns must not leave them behind.
     */
    fun turnAll(by: Float) {
        if (by == 0f) return
        val c = kotlin.math.cos(by)
        val s = kotlin.math.sin(by)
        fun turned(v: Vec3): Vec3 {
            val ahead = -v.z
            return Vec3(v.x * c + ahead * s, v.y, -(ahead * c - v.x * s))
        }
        for (i in items.indices) {
            val w = items[i]
            val yaw = w.yaw + by
            items[i] = w.copy(
                yaw = kotlin.math.atan2(kotlin.math.sin(yaw), kotlin.math.cos(yaw)),
                anchor = viewer + turned(w.anchor - viewer), nudge = turned(w.nudge)
            )
        }
    }

    /** Moves every window along, for when the world under them shifts. */
    fun shift(by: Vec3) {
        for (i in items.indices) items[i] = items[i].copy(anchor = items[i].anchor + by)
    }

    /** Windows not in use show only their bar and close button, as on visionOS. */
    var compactBars = false

    /** A title strip above each window, which can also be grabbed. visionOS has none. */
    var titleStrips = true

    /** How far away new and rearranged windows are placed, in metres. */
    var defaultDistance = 1.7f

    /**
     * Windows look as big when moved nearer or farther. Switching it changes no window's size at
     * that moment.
     */
    var keepApparentSize = false
        set(on) {
            if (on == field) return
            field = on
            for (i in items.indices) items[i] = sized(items[i])
        }

    private fun sized(window: SpatialWindow) = when {
        keepApparentSize && window.sizeAt <= 0f -> window.copy(sizeAt = window.distance)
        !keepApparentSize && window.sizeAt > 0f -> window.copy(
            scale = window.zoom.coerceIn(SpatialWindow.MIN_SCALE, SpatialWindow.MAX_SCALE), sizeAt = 0f
        )
        else -> window
    }

    val windows: List<SpatialWindow> get() = items.toList()
    val focused: SpatialWindow? get() = items.lastOrNull { !it.minimized && !it.app.isFixture }
    fun get(id: Int) = items.firstOrNull { it.id == id }

    private var presented = emptyMap<Int, SpatialWindow>()

    /** Records the geometry in the frame on screen, which can lag the targets while animating. */
    fun present(frame: List<SpatialWindow>) { presented = frame.associateBy { it.id } }

    /** [window] where the user currently sees it; a window not drawn yet is at its target. */
    fun onScreen(window: SpatialWindow) = presented[window.id] ?: window
    fun find(app: AppType) = items.firstOrNull { it.app == app }

    /** Opens or restores the single window of [app]. Returns evicted window ids through [onEvict]. */
    fun open(app: AppType, headYaw: Float, headPitch: Float = 0f, onEvict: (Int) -> Unit = {}): SpatialWindow {
        val eye = headPitch.coerceIn(-0.7f, 0.7f)
        find(app)?.let { existing ->
            val shown = if (existing.minimized) {
                existing.copy(
                    minimized = false, yaw = headYaw, pitch = restingPitch(app, eye), anchor = viewer, nudge = ORIGIN
                )
            }
            else existing
            replace(shown)
            focus(shown.id)
            return shown
        }
        return add(app, headYaw, eye, onEvict)
    }

    /** Opens a further window of [app] beside the others; only Android app windows have several. */
    fun openAnother(app: AppType, headYaw: Float, headPitch: Float = 0f, onEvict: (Int) -> Unit = {}) =
        add(app, headYaw, headPitch.coerceIn(-0.7f, 0.7f), onEvict, beside = true)

    private fun add(app: AppType, headYaw: Float, eye: Float, onEvict: (Int) -> Unit, beside: Boolean = false): SpatialWindow {
        if (items.size >= maxWindows) {
            // A running Android app is the last thing to make room: closing it loses the user's place.
            val spare = items.filter { it.app != AppType.HOME && !it.app.isFixture }
            val victim = spare.firstOrNull { it.app != AppType.NATIVE } ?: spare.firstOrNull() ?: items.first()
            close(victim.id)
            onEvict(victim.id)
        }
        val keyboard = app == AppType.KEYBOARD
        val (width, height) = sizeOf(app)
        // Fan new windows out around the current heading so they do not cover each other.
        val used = items.count { !it.minimized && !it.app.isFixture }
        val spot = if (beside) freeSpot(headYaw, eye) else null
        val offset = when {
            keyboard -> 0f
            beside -> spot?.first ?: 0f
            else -> FAN[used % FAN.size]
        }
        // With every place taken, the new window goes in front of the others so it is not hidden.
        val distance = when {
            keyboard -> 1.35f
            beside && spot == null -> minOf(defaultDistance, nearestDistance() ?: defaultDistance).coerceAtLeast(0.9f)
            else -> defaultDistance
        }
        val window = SpatialWindow(
            nextId++, app, headYaw + offset, spot?.second ?: restingPitch(app, eye),
            distance, width, height, anchor = viewer, sizeAt = if (keepApparentSize) distance else 0f
        )
        items += window
        return window
    }

    /**
     * The most comfortable place no visible window already covers, as a turn from straight ahead and
     * a height: first around eye level, then a row above and below, then farther round.
     */
    private fun freeSpot(headYaw: Float, eye: Float): Pair<Float, Float>? {
        val taken = items.filter { !it.minimized && !it.app.isFixture }
        val rows = floatArrayOf(eye, eye + ROW, eye - ROW).filter { abs(it) <= 1.1f }
        val near = rows.flatMap { pitch -> NEAR_TURNS.map { it to pitch } }
        val far = rows.flatMap { pitch -> FAR_TURNS.map { it to pitch } }
        return (near + far).firstOrNull { (turn, pitch) ->
            taken.none {
                abs(atan2(sin(it.yaw - headYaw - turn), cos(it.yaw - headYaw - turn))) < 0.45f && abs(it.pitch - pitch) < 0.6f
            }
        }
    }

    private fun nearestDistance(except: Int = -1) =
        items.filter { it.id != except && !it.minimized && !it.app.isFixture }.minOfOrNull { it.distance }

    private fun sizeOf(app: AppType) = when (app) {
        AppType.KEYBOARD -> 0.95f to 0.48f
        AppType.DOCK -> Dock.width(0) to Dock.HEIGHT
        AppType.CALCULATOR -> 0.55f to 0.72f
        AppType.BROWSER, AppType.MEDIA, AppType.PHOTOS, AppType.FILES, AppType.PAINT -> 1.2f to 0.75f
        AppType.GAMES -> 0.7f to 0.75f
        AppType.CENTER -> 0.9f to 0.74f
        // Most phone apps are drawn for a tall screen.
        AppType.NATIVE -> 0.62f to 1.0f
        AppType.PRACTICE, AppType.CHECKUP -> 0.9f to 0.78f
        AppType.STORE -> 0.95f to 0.85f
        AppType.OBJECTS -> 0.75f to 0.55f
        AppType.STATUS -> 0.8f to 0.7f
        AppType.SKILLS -> 0.7f to 0.7f
        else -> 0.9f to 0.65f
    }

    /** Reopens saved windows where they were; the keyboard is never restored. */
    fun restore(saved: List<SpatialWindow>) {
        // Another app's window is never reopened by itself: which app it ran is not saved.
        for (want in saved.filter { !it.app.isFixture && it.app != AppType.NATIVE }.take(maxWindows)) {
            val window = find(want.app) ?: open(want.app, want.yaw, want.pitch)
            replace(placedAs(window, want))
        }
    }

    /**
     * Puts a whole session back as it was left: places, order, which window was in use and which
     * were minimized. With [wholeSession], a Home that had been closed stays closed; without it,
     * [saved] is only a late part of a session. [startNative] is told which Android app each new
     * app window is for.
     */
    fun restoreSession(
        saved: List<SavedWindow>, wholeSession: Boolean = true, startNative: (id: Int, packageName: String) -> Unit = { _, _ -> }
    ) {
        if (saved.isEmpty()) return
        if (wholeSession && saved.none { it.window.app == AppType.HOME }) find(AppType.HOME)?.let { close(it.id) }
        for ((want, packageName) in saved) {
            if (want.app.isFixture) continue
            val window = when {
                packageName != null -> openAnother(AppType.NATIVE, want.yaw, want.pitch)
                else -> find(want.app) ?: open(want.app, want.yaw, want.pitch)
            }
            replace(placedAs(window, want).copy(minimized = want.minimized))
            focus(window.id)
            packageName?.let { startNative(window.id, it) }
        }
    }

    private fun placedAs(window: SpatialWindow, want: SpatialWindow) = sized(
        window.copy(
            yaw = want.yaw, pitch = want.pitch, distance = want.distance,
            width = if (want.width > 0f) want.width else window.width,
            height = if (want.height > 0f) want.height else window.height,
            scale = want.scale, curved = want.curved, minimized = false, anchor = viewer,
            nudge = ORIGIN, sizeAt = want.sizeAt, locked = want.locked
        )
    )

    /** The keyboard rests below the line of sight, everything else on it. */
    private fun restingPitch(app: AppType, eye: Float) = if (app == AppType.KEYBOARD) eye - 0.38f else eye

    /** Adds the dock if there is none. It does not count as a window that was opened or used. */
    fun ensureDock(yaw: Float, pitch: Float): SpatialWindow = find(AppType.DOCK) ?: SpatialWindow(
        nextId++, AppType.DOCK, yaw, pitch, Dock.DISTANCE, Dock.width(0), Dock.HEIGHT, anchor = viewer
    ).also { items.add(0, it) }

    fun replace(window: SpatialWindow) {
        val i = items.indexOfFirst { it.id == window.id }
        if (i >= 0) items[i] = window
    }

    fun focus(id: Int) {
        val window = get(id) ?: return
        items.remove(window)
        items += window
    }

    /**
     * Puts a window straight ahead where it is seen: in use, and no farther than any other window,
     * because a nearer one is painted over it and takes the pinch.
     */
    fun bringForward(id: Int, headYaw: Float, headPitch: Float, distance: Float = 1.45f) {
        val window = get(id) ?: return
        // A locked window is only brought into use; it stays where it was put.
        if (window.locked) {
            replace(window.copy(minimized = false))
            focus(id)
            return
        }
        val nearest = nearestDistance(except = id) ?: distance
        replace(
            window.copy(
                minimized = false, yaw = headYaw, pitch = headPitch.coerceIn(-0.7f, 0.7f),
                distance = minOf(distance, nearest).coerceAtLeast(0.9f), anchor = viewer, nudge = ORIGIN
            )
        )
        focus(id)
    }

    /** Brings a window to the front where it is, no farther than any other, and makes it the one in use. */
    fun raise(id: Int) {
        val window = get(id) ?: return
        val nearest = nearestDistance(except = id) ?: window.distance
        if (!window.locked) replace(window.copy(distance = minOf(window.distance, nearest).coerceAtLeast(0.9f)))
        focus(id)
    }

    /** The taskbar is never closed. */
    fun close(id: Int) { items.removeAll { it.id == id && it.app != AppType.DOCK } }
    fun minimize(id: Int) { get(id)?.let { replace(it.copy(minimized = true)) } }

    /** The window seen under the ray: closing and minimized windows take no input. */
    fun pick(ray: Ray): Hit? {
        val shown = items.filter { !it.minimized }.map { onScreen(it) }
        val inUse = focused?.id
        return paintOrder(shown, ray.origin).asReversed().firstNotNullOfOrNull { hitTest(ray, it, it.id == inUse, compactBars && it.id != inUse, titleStrips) }
    }

    /** Lays visible windows side by side around [headYaw]. */
    /**
     * Tidies the windows into a row in front. With [around] (Sit mode) they are spread all the way
     * round the viewer instead, further apart the fewer there are.
     */
    fun arrange(headYaw: Float, headPitch: Float = 0f, around: Boolean = false) {
        val eye = headPitch.coerceIn(-0.7f, 0.7f)
        val visible = items.filter { !it.minimized && !it.app.isFixture && !it.locked && it.app != AppType.KEYBOARD }
        val step = if (around && visible.isNotEmpty()) (2 * PI.toFloat() / visible.size).coerceIn(0.68f, 1.1f) else 0.68f
        visible.forEachIndexed { i, w ->
            val slot = if (i % 2 == 0) i / 2 else -(i + 1) / 2
            replace(
                w.copy(
                    yaw = headYaw + slot * step, pitch = eye, distance = defaultDistance + 0.05f, scale = 1f,
                    curved = false, anchor = viewer, nudge = ORIGIN,
                    sizeAt = if (keepApparentSize) defaultDistance + 0.05f else 0f
                )
            )
        }
        find(AppType.KEYBOARD)?.let {
            replace(
                it.copy(
                    yaw = headYaw, pitch = eye - 0.38f, distance = 1.35f, scale = 1f, anchor = viewer, nudge = ORIGIN,
                    sizeAt = if (keepApparentSize) 1.35f else 0f
                )
            )
        }
    }
}

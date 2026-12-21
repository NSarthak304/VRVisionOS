package com.nexus.xr

import kotlin.math.*

enum class TouchAction { DOWN, MOVE, UP, CANCEL }

interface InteractionListener {
    fun onContentTouch(windowId: Int, action: TouchAction, u: Float, v: Float)
    fun onClosed(windowId: Int)
    /** A free pointer is over a window's content. */
    fun onContentHover(windowId: Int, u: Float, v: Float) {}
    fun onHoverEnd(windowId: Int) {}
    /** Something was pressed: content, a control or a drag handle. */
    fun onPressed(region: Region) {}
    /** A drag or resize that really changed the window was released. */
    fun onAdjusted(region: Region) {}
    fun onBack(windowId: Int) {}
    /** One of the buttons under a window was used. */
    fun onButton(region: Region) {}
    /** Something tried to move or resize a locked window. */
    fun onLocked(windowId: Int) {}
    /** The pin under a window was pressed: lock it in place, or free it again. */
    fun onLockButton(windowId: Int) {}
    /** A button in the ornament beside the window in use was pressed. */
    fun onOrnament(windowId: Int, region: Region) {}
    /** A press on a window's content has been dragged outside the window: a drag and drop has begun. */
    fun onDragOutside(windowId: Int) {}
    /** A press that began on [windowId]'s content was let go outside it, along [ray]. */
    fun onDraggedOut(windowId: Int, ray: Ray) {}
}

/**
 * Turns rays plus pointer phases into window operations. Each pointer captures its target
 * from DOWN until UP or CANCEL, even when the ray leaves the window.
 */
class InteractionController(private val windows: WindowManager, private val listener: InteractionListener) {
    private sealed interface Capture { val windowId: Int }
    private data class Content(override val windowId: Int, var u: Float, var v: Float, var outside: Boolean = false) : Capture
    private data class Drag(
        override val windowId: Int, val yawOffset: Float, val pitchOffset: Float, val startYaw: Float, val startPitch: Float
    ) : Capture
    /**
     * Dragging a lower corner. [side] is +1 for the right one and -1 for the left. [start] is the
     * window as grabbed: the pointer is measured on its plane, and its opposite top corner stays put.
     */
    private data class Resize(val start: SpatialWindow, val side: Int, val startX: Float, val startY: Float) : Capture {
        override val windowId get() = start.id
    }
    /** As [Resize], but width and height change separately. */
    private data class Stretch(val start: SpatialWindow, val side: Int, val startX: Float, val startY: Float) : Capture {
        override val windowId get() = start.id
    }
    private data class Button(override val windowId: Int, val region: Region) : Capture
    private data class TwoHand(override val windowId: Int, val startSeparation: Float, val startScale: Float) : Capture

    /** The parts that move, turn or resize a window. */
    private val MOVES = setOf(Region.TITLE, Region.GRAB, Region.RESIZE, Region.RESIZE_LEFT, Region.FARTHER, Region.NEARER, Region.ROTATE)

    private val captures = mutableMapOf<Int, Capture>()
    private val rays = mutableMapOf<Int, Ray>()

    private val hovers = mutableMapOf<Int, Hit>()

    /** When set, the resize corner changes width and height independently. */
    var freeResize = false

    fun isCapturing(pointer: Int) = pointer in captures
    fun isHeld(windowId: Int) = captures.values.any { it.windowId == windowId }

    /** What each free pointer is aiming at, for highlighting. */
    fun hovered(): Collection<Hit> = hovers.values

    /** What one free pointer is aiming at. */
    fun hoveredBy(pointer: Int): Hit? = hovers[pointer]

    private fun hover(pointer: Int, hit: Hit?) {
        val previous = if (hit == null) hovers.remove(pointer) else hovers.put(pointer, hit)
        val leftContent = previous?.region == Region.CONTENT &&
            (hit?.region != Region.CONTENT || hit.windowId != previous.windowId)
        if (leftContent) listener.onHoverEnd(previous!!.windowId)
        if (hit?.region == Region.CONTENT) listener.onContentHover(hit.windowId, hit.u, hit.v)
    }

    fun handle(pointer: Int, phase: PointerPhase, ray: Ray) {
        rays[pointer] = ray
        when (phase) {
            PointerPhase.HOVER -> if (pointer !in captures) hover(pointer, windows.pick(ray))
            PointerPhase.DOWN -> { hover(pointer, null); down(pointer, ray) }
            PointerPhase.MOVE -> move(pointer, ray)
            PointerPhase.UP -> release(pointer, ray, cancelled = false)
            PointerPhase.CANCEL -> { hover(pointer, null); release(pointer, ray, cancelled = true) }
        }
    }

    private fun down(pointer: Int, ray: Ray) {
        if (pointer in captures) release(pointer, ray, cancelled = true)
        // A second pinch while another hand drags a window starts two-hand scaling.
        val dragging = captures.entries.firstOrNull { it.value is Drag }
        if (dragging != null) {
            val win = windows.get(dragging.value.windowId) ?: return
            val other = rays[dragging.key] ?: return
            captures.remove(dragging.key)
            captures[pointer] = TwoHand(win.id, separation(other, ray).coerceAtLeast(0.02f), win.scale)
            captures[dragging.key] = captures.getValue(pointer)
            return
        }
        val hit = windows.pick(ray) ?: return
        // One pointer per window keeps touch streams well formed.
        if (captures.values.any { it.windowId == hit.windowId }) return
        windows.focus(hit.windowId)
        if (hit.region in MOVES && windows.get(hit.windowId)?.locked == true) {
            listener.onLocked(hit.windowId)
            return
        }
        // A window grabbed while still animating is picked up where it is seen, so it does not jump.
        if (hit.region == Region.TITLE || hit.region == Region.GRAB) {
            windows.get(hit.windowId)?.let {
                val seen = windows.onScreen(it)
                windows.replace(
                    it.copy(yaw = seen.yaw, pitch = seen.pitch, distance = seen.distance, anchor = seen.anchor, nudge = seen.nudge)
                )
            }
        }
        // A grabbed window turns to face the viewer, wherever they have walked, then follows the ray.
        if (hit.region == Region.TITLE || hit.region == Region.GRAB) {
            windows.get(hit.windowId)?.let { windows.replace(facing(it, ray.origin)) }
        }
        val win = windows.get(hit.windowId) ?: return
        listener.onPressed(hit.region)
        captures[pointer] = when (hit.region) {
            Region.CONTENT -> {
                listener.onContentTouch(win.id, TouchAction.DOWN, hit.u, hit.v)
                Content(win.id, hit.u, hit.v)
            }
            Region.TITLE, Region.GRAB -> Drag(win.id, wrap(win.yaw - yaw(ray)), win.pitch - pitch(ray), win.yaw, win.pitch)
            Region.RESIZE, Region.RESIZE_LEFT -> {
                val side = if (hit.region == Region.RESIZE) 1 else -1
                val (_, x, y) = planeHit(ray, win) ?: return
                if (freeResize) Stretch(win, side, x, y) else Resize(win, side, x, y)
            }
            else -> Button(win.id, hit.region)
        }
    }

    private fun move(pointer: Int, ray: Ray) {
        val capture = captures[pointer] ?: return
        val win = windows.get(capture.windowId) ?: run { captures.remove(pointer); return }
        when (capture) {
            is Content -> {
                val seen = windows.onScreen(win)
                val (_, x, y) = planeHit(ray, seen) ?: return
                val (u, v) = contentCoords(seen, x, y)
                capture.u = u
                capture.v = v
                val out = abs(x / seen.w) > 0.5f + DROP_MARGIN || abs(y / seen.h) > 0.5f + DROP_MARGIN
                if (out && !capture.outside) listener.onDragOutside(win.id)
                capture.outside = out
                listener.onContentTouch(win.id, TouchAction.MOVE, u, v)
            }
            is Drag -> windows.replace(
                win.copy(
                    yaw = yaw(ray) + capture.yawOffset,
                    pitch = (pitch(ray) + capture.pitchOffset).coerceIn(-1.1f, 1.1f)
                )
            )
            is Stretch -> {
                val start = capture.start
                val (_, x, y) = planeHit(ray, start) ?: return
                val width = side(start.width + capture.side * (x - capture.startX) / start.zoom)
                val height = side(start.height - (y - capture.startY) / start.zoom)
                windows.replace(pinned(win.copy(width = width, height = height), start, capture.side))
            }
            is Resize -> {
                val start = capture.start
                val (_, x, y) = planeHit(ray, start) ?: return
                // How far the pointer is from the corner that stays put, compared with the start.
                val fixedX = -capture.side * start.w / 2
                val fixedY = start.h / 2
                val before = hypot(capture.startX - fixedX, capture.startY - fixedY).coerceAtLeast(0.05f)
                val now = hypot(x - fixedX, y - fixedY)
                windows.replace(pinned(win.copy(scale = clampScale(start.scale * now / before)), start, capture.side))
            }
            is TwoHand -> {
                val others = captures.filter { it.value === capture }.keys.mapNotNull { rays[it] }
                if (others.size == 2) windows.replace(
                    win.copy(scale = clampScale(capture.startScale * separation(others[0], others[1]) / capture.startSeparation))
                )
            }
            is Button -> {}
        }
    }

    private fun release(pointer: Int, ray: Ray, cancelled: Boolean) {
        val capture = captures.remove(pointer) ?: return
        when (capture) {
            is Content -> {
                // Let go outside the window: a drop, not a tap on whatever was under the press.
                val dropped = !cancelled && capture.outside
                listener.onContentTouch(
                    capture.windowId, if (cancelled || dropped) TouchAction.CANCEL else TouchAction.UP, capture.u, capture.v
                )
                if (dropped) listener.onDraggedOut(capture.windowId, ray)
            }
            is TwoHand -> captures.entries.removeAll { it.value === capture }
            is Button -> {
                // Like a normal button: it only fires when released on the same target.
                val hit = windows.pick(ray)
                if (!cancelled && hit?.windowId == capture.windowId && hit.region == capture.region) press(capture)
            }
            is Drag -> windows.get(capture.windowId)?.let {
                if (!cancelled && abs(wrap(it.yaw - capture.startYaw)) + abs(it.pitch - capture.startPitch) > 0.08f)
                    listener.onAdjusted(Region.GRAB)
            }
            is Stretch -> windows.get(capture.windowId)?.let {
                if (!cancelled && abs(it.width - capture.start.width) + abs(it.height - capture.start.height) > 0.08f)
                    listener.onAdjusted(Region.RESIZE)
            }
            is Resize -> windows.get(capture.windowId)?.let {
                if (!cancelled && abs(it.scale - capture.start.scale) > 0.08f) listener.onAdjusted(Region.RESIZE)
            }
        }
    }

    /** The window a held pointer is working on. */
    fun capturedWindow(pointer: Int): Int? = captures[pointer]?.windowId

    private fun press(button: Button) {
        val win = windows.get(button.windowId) ?: return
        listener.onButton(button.region)
        when (button.region) {
            Region.CLOSE -> { windows.close(win.id); listener.onClosed(win.id) }
            Region.MINIMIZE -> windows.minimize(win.id)
            Region.BACK -> listener.onBack(win.id)
            Region.LOCK -> listener.onLockButton(win.id)
            Region.ORN_HOME, Region.ORN_HERE, Region.ORN_KEYBOARD, Region.ORN_VOICE -> listener.onOrnament(win.id, button.region)
            // Swaps the sides, so a tall (portrait) window becomes a wide (landscape) one and back.
            Region.ROTATE -> windows.replace(win.copy(width = win.height, height = win.width))
            Region.NEARER -> windows.replace(win.copy(distance = (win.distance - 0.2f).coerceAtLeast(0.9f)))
            Region.FARTHER -> windows.replace(win.copy(distance = (win.distance + 0.2f).coerceAtMost(3.5f)))
            else -> {}
        }
    }

    companion object {
        /** How far past a window's edge, as a share of its size, a drag must go to count as dragged out. */
        const val DROP_MARGIN = 0.06f
    }

    /** Forgets pointers that are gone, so no highlight stays behind. */
    fun retainHovers(alive: Set<Int>) = hovers.keys.filter { it !in alive }.forEach { hover(it, null) }

    fun cancelAll() {
        retainHovers(emptySet())
        captures.keys.toList().forEach { release(it, rays[it] ?: Ray(Vec3(0f, 0f, 0f), Vec3(0f, 0f, -1f)), true) }
    }

    /** [resized] slid, without turning, so the top corner opposite the dragged one has not moved. */
    private fun pinned(resized: SpatialWindow, start: SpatialWindow, side: Int): SpatialWindow {
        val across = start.right * (side * (resized.w - start.w) / 2)
        val down = start.up * ((resized.h - start.h) / 2)
        return resized.copy(nudge = start.nudge + across - down)
    }

    /** The same spot in the room, described from [viewer], so dragging circles around that point. */
    private fun facing(win: SpatialWindow, viewer: Vec3): SpatialWindow =
        if ((viewer - win.anchor).length < 0.05f && win.nudge.length < 0.001f) win else win.seenFrom(viewer)

    private fun yaw(r: Ray) = atan2(r.direction.x, -r.direction.z)
    private fun pitch(r: Ray) = asin(r.direction.y.coerceIn(-1f, 1f))
    private fun wrap(a: Float) = atan2(sin(a), cos(a))
    private fun separation(a: Ray, b: Ray) = (a.direction - b.direction).length
    private fun side(s: Float) = s.coerceIn(SpatialWindow.MIN_SIDE, SpatialWindow.MAX_SIDE)
    private fun clampScale(s: Float) = s.coerceIn(SpatialWindow.MIN_SCALE, SpatialWindow.MAX_SCALE)
}

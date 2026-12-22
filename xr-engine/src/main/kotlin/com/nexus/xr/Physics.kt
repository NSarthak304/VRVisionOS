package com.nexus.xr

import kotlin.math.abs
import kotlin.math.sqrt

enum class BodyShape { CUBE, SPHERE }

/**
 * A solid 3D object in the room. Only these feel gravity: windows and other flat panels never fall.
 * [size] is a cube's edge or a sphere's diameter, in metres. Cubes turn only about the vertical, so
 * they always come to rest flat.
 */
data class Body(
    val id: Int,
    val shape: BodyShape,
    val size: Float,
    val position: Vec3,
    val velocity: Vec3 = Vec3(0f, 0f, 0f),
    val colour: Int = 0,
    /** Turn about the vertical, in radians, and how fast it is turning. */
    val angle: Float = 0f,
    val spin: Float = 0f,
    val held: Boolean = false
) {
    val radius get() = size / 2
}

/**
 * Gravity and collisions for the 3D objects. Each step moves every free body, lands it on the floor
 * or a table from the room scan, bounces it off walls and the other bodies, and lets friction stop it.
 * With gravity off the bodies drift and slowly come to rest where they are.
 */
class Physics {
    var gravity = true
    /** Floor height in world coordinates. The viewer's eyes are at y = 0. */
    var floorY = DEFAULT_FLOOR
    /** Tables and walls from the room scan. */
    var surfaces: List<RoomSurface> = emptyList()

    private val list = ArrayList<Body>()
    private var nextId = 1
    /** Pointer id to (body id, distance along the ray it was grabbed at). */
    private val grips = HashMap<Int, Pair<Int, Float>>()
    /** Recent held positions, to work out the throw. */
    private val trail = HashMap<Int, ArrayDeque<Pair<Long, Vec3>>>()
    /** Where each gripping pointer holds, for two-handed handling. */
    private val points = HashMap<Int, Vec3>()
    private val rays = HashMap<Int, Ray>()

    /** A body held by two pointers: spreading them scales it, turning them turns it. */
    private class TwoHand(val body: Int, val a: Int, val b: Int, val distance: Float, val turn: Float, val size: Float, val angle: Float)
    private var twoHand: TwoHand? = null

    val bodies: List<Body> get() = list.toList()
    val isEmpty get() = list.isEmpty()

    /** Adds a body [distance] metres along [forward] from [eye]. The oldest goes when there are too many. */
    fun add(shape: BodyShape, eye: Vec3, forward: Vec3, distance: Float = 1.2f): Body {
        if (list.size >= MAX_BODIES) list.removeAt(0)
        val size = if (shape == BodyShape.CUBE) 0.22f else 0.24f
        val dir = forward.normalized()
        var spot = eye + dir * distance
        // Never inside the floor, and a little apart from the one added before.
        spot = Vec3(spot.x, maxOf(spot.y, floorY + size), spot.z)
        list.lastOrNull()?.let { last ->
            if ((last.position - spot).length < size * 1.2f) spot = spot + Vec3(size * 1.3f, size * 0.5f, 0f)
        }
        val body = Body(nextId++, shape, size, spot, colour = (nextId - 2) % COLOURS)
        list.add(body)
        return body
    }

    fun clear() { list.clear(); grips.clear(); trail.clear(); points.clear(); rays.clear(); twoHand = null }

    fun remove(id: Int) {
        list.removeAll { it.id == id }
        grips.entries.removeAll { it.value.first == id }
    }

    /** The nearest body along [ray], and how far along it. */
    fun pick(ray: Ray): Pair<Body, Float>? {
        val d = ray.direction.normalized()
        return list.mapNotNull { b ->
            val r = b.radius * PICK_GROW
            val oc = ray.origin - b.position
            val half = oc dot d
            val c = (oc dot oc) - r * r
            val disc = half * half - c
            if (disc < 0) return@mapNotNull null
            val t = -half - sqrt(disc)
            if (t < 0.05f) null else b to t
        }.minByOrNull { it.second }
    }

    fun isHolding(pointer: Int) = pointer in grips

    /**
     * Pinch or tap on a body in front of any window grabs it. Returns true when the pointer event
     * belongs to a body, so it does not also reach the windows. [windowT] is how far along the ray
     * the nearest window is.
     */
    fun handle(pointer: Int, phase: PointerPhase, ray: Ray, windowT: Float?, nowMs: Long): Boolean {
        when (phase) {
            PointerPhase.DOWN -> {
                val (body, t) = pick(ray) ?: return false
                if (windowT != null && windowT < t) return false
                // A second hand on a body already held turns it into a hologram to scale and turn.
                val other = grips.entries.firstOrNull { it.value.first == body.id && it.key != pointer }?.key
                if (other != null && twoHand == null) {
                    // Both hands hold at the body's middle distance, so spreading them scales it evenly.
                    val reach = (body.position - ray.origin).length
                    grips[pointer] = body.id to reach
                    val here = ray.origin + ray.direction.normalized() * reach
                    points[pointer] = here
                    val otherRay = rays[other]
                    val there = if (otherRay == null) body.position else {
                        val otherReach = (body.position - otherRay.origin).length
                        grips[other] = body.id to otherReach
                        otherRay.origin + otherRay.direction.normalized() * otherReach
                    }
                    points[other] = there
                    val span = here - there
                    twoHand = TwoHand(body.id, other, pointer, maxOf(span.length, 0.05f), kotlin.math.atan2(span.z, span.x), body.size, body.angle)
                    return true
                }
                grips[pointer] = body.id to t
                trail[body.id] = ArrayDeque()
                replace(body.id) { it.copy(held = true, velocity = Vec3(0f, 0f, 0f), spin = 0f) }
                hold(pointer, ray, nowMs)
                return true
            }
            PointerPhase.MOVE -> {
                if (pointer !in grips) return false
                hold(pointer, ray, nowMs)
                return true
            }
            PointerPhase.UP -> {
                if (endTwoHand(pointer)) return true
                val (id, _) = grips.remove(pointer) ?: return false
                points.remove(pointer)
                val throwVelocity = throwOf(id)
                replace(id) { it.copy(held = false, velocity = throwVelocity, spin = throwVelocity.length * 2f) }
                trail.remove(id)
                return true
            }
            PointerPhase.CANCEL -> {
                if (endTwoHand(pointer)) return false
                val (id, _) = grips.remove(pointer) ?: return false
                points.remove(pointer)
                replace(id) { it.copy(held = false) }
                trail.remove(id)
                return false
            }
            else -> return pointer in grips
        }
    }

    /** Letting go with one of two hands leaves the body in the other, without a throw. */
    private fun endTwoHand(pointer: Int): Boolean {
        val pair = twoHand ?: return false
        if (pointer != pair.a && pointer != pair.b) return false
        twoHand = null
        grips.remove(pointer)
        points.remove(pointer)
        trail[pair.body]?.clear()
        return true
    }

    /** How much bigger or smaller two hands have made a body. */
    fun isTwoHanded(id: Int) = twoHand?.body == id

    private fun hold(pointer: Int, ray: Ray, nowMs: Long) {
        val (id, t) = grips[pointer] ?: return
        val target = ray.origin + ray.direction.normalized() * t
        points[pointer] = target
        rays[pointer] = ray
        val pair = twoHand
        if (pair != null && pair.body == id) {
            val a = points[pair.a] ?: return
            val b = points[pair.b] ?: return
            val span = b - a
            val size = (pair.size * span.length / pair.distance).coerceIn(MIN_SIZE, MAX_SIZE)
            val angle = pair.angle - (kotlin.math.atan2(span.z, span.x) - pair.turn)
            val middle = (a + b) * 0.5f
            replace(id) { it.copy(size = size, angle = angle, position = Vec3(middle.x, maxOf(middle.y, floorY + size / 2), middle.z)) }
            return
        }
        val spot = Vec3(target.x, maxOf(target.y, floorY + 0.01f), target.z)
        replace(id) { it.copy(position = spot) }
        trail[id]?.let { path ->
            path.addLast(nowMs to spot)
            while (path.size > 2 && nowMs - path.first().first > THROW_WINDOW_MS) path.removeFirst()
        }
    }

    private fun throwOf(id: Int): Vec3 {
        val path = trail[id] ?: return Vec3(0f, 0f, 0f)
        if (path.size < 2) return Vec3(0f, 0f, 0f)
        val (t0, p0) = path.first()
        val (t1, p1) = path.last()
        val seconds = (t1 - t0) / 1000f
        if (seconds < 0.01f) return Vec3(0f, 0f, 0f)
        val v = (p1 - p0) * (1f / seconds)
        return if (v.length > MAX_THROW) v.normalized() * MAX_THROW else v
    }

    private inline fun replace(id: Int, change: (Body) -> Body) {
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) list[i] = change(list[i])
    }

    /** Where a body at [p] would rest: the highest table under it, or the floor. */
    fun supportUnder(p: Vec3, radius: Float): Float {
        var best = floorY
        for (s in surfaces) {
            if (s.kind != SurfaceKind.TABLE || s.normal.y < 0.8f) continue
            if (s.center.y > p.y - radius * 0.5f) continue // the body is under or inside it
            val local = p - s.center
            val zAxis = RoomMap.cross(s.normal, s.xAxis)
            if (abs(local dot s.xAxis) <= s.extentX / 2 && abs(local dot zAxis) <= s.extentZ / 2) best = maxOf(best, s.center.y)
        }
        return best
    }

    /** Moves everything on by [dt] seconds. */
    fun step(dt: Float) {
        if (list.isEmpty()) return
        val h = dt.coerceIn(0f, 0.05f)
        for (i in list.indices) {
            val b = list[i]
            if (b.held) continue
            var v = b.velocity
            if (gravity) v = v + Vec3(0f, -G * h, 0f) else v = v * (1f - FLOAT_DRAG * h).coerceAtLeast(0f)
            var p = b.position + v * h
            var spin = b.spin * (1f - SPIN_DRAG * h).coerceAtLeast(0f)
            val ground = supportUnder(b.position, b.radius)
            if (p.y - b.radius < ground) {
                p = Vec3(p.x, ground + b.radius, p.z)
                if (v.y < 0) v = Vec3(v.x, if (-v.y * BOUNCE < REST_SPEED) 0f else -v.y * BOUNCE, v.z)
                // Rolling and sliding slow down on the ground.
                val keep = (1f - FRICTION * h).coerceAtLeast(0f)
                v = Vec3(v.x * keep, v.y, v.z * keep)
                spin *= keep
            }
            for (wall in surfaces) {
                if (wall.kind != SurfaceKind.WALL && wall.kind != SurfaceKind.CEILING) continue
                val gap = (p - wall.center) dot wall.normal
                if (gap >= b.radius || gap < -b.radius * 2) continue
                val local = p - wall.center
                val zAxis = RoomMap.cross(wall.normal, wall.xAxis)
                if (abs(local dot wall.xAxis) > wall.extentX / 2 + RoomMap.MARGIN || abs(local dot zAxis) > wall.extentZ / 2 + RoomMap.MARGIN) continue
                p = p + wall.normal * (b.radius - gap)
                val into = v dot wall.normal
                if (into < 0) v = v - wall.normal * (into * (1f + BOUNCE))
            }
            // Something thrown far away comes back to rest within reach.
            if (Vec3(p.x, 0f, p.z).length > MAX_REACH) {
                p = Vec3(p.x, 0f, p.z).normalized() * MAX_REACH + Vec3(0f, p.y, 0f)
                v = Vec3(-v.x * BOUNCE, v.y, -v.z * BOUNCE)
            }
            if (!gravity && v.length < STOP_SPEED) v = Vec3(0f, 0f, 0f)
            list[i] = b.copy(position = p, velocity = v, spin = spin, angle = (b.angle + spin * h) % (2 * Math.PI.toFloat()))
        }
        collide()
    }

    /** Pushes overlapping bodies apart and trades their speed along the line between them. */
    private fun collide() {
        for (i in list.indices) for (j in i + 1 until list.size) {
            val a = list[i]
            val b = list[j]
            val delta = b.position - a.position
            val distance = delta.length
            val reach = a.radius + b.radius
            if (distance >= reach || distance < 1e-5f) continue
            val n = delta * (1f / distance)
            val push = reach - distance
            val (ma, mb) = when {
                a.held -> 0f to 1f
                b.held -> 1f to 0f
                else -> 0.5f to 0.5f
            }
            var va = a.velocity
            var vb = b.velocity
            val closing = (va - vb) dot n
            if (closing > 0) {
                val impulse = closing * (1f + BOUNCE) / 2
                if (!a.held) va = va - n * (impulse * if (b.held) 2f else 1f)
                if (!b.held) vb = vb + n * (impulse * if (a.held) 2f else 1f)
            }
            list[i] = a.copy(position = a.position - n * (push * ma), velocity = va)
            list[j] = b.copy(position = b.position + n * (push * mb), velocity = vb)
        }
    }

    companion object {
        const val G = 9.81f
        const val DEFAULT_FLOOR = -1.2f
        const val BOUNCE = 0.38f
        const val FRICTION = 2.2f
        const val SPIN_DRAG = 0.8f
        const val FLOAT_DRAG = 1.6f
        const val REST_SPEED = 0.35f
        const val STOP_SPEED = 0.01f
        const val MAX_THROW = 6f
        const val MAX_REACH = 6f
        const val MAX_BODIES = 12
        const val THROW_WINDOW_MS = 120L
        /** Bodies are a little easier to grab than their exact size. */
        const val PICK_GROW = 1.35f
        const val COLOURS = 6
        const val MIN_SIZE = 0.08f
        const val MAX_SIZE = 1.2f
    }
}

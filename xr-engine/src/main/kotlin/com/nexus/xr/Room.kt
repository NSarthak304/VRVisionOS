package com.nexus.xr

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

enum class SurfaceKind { WALL, FLOOR, CEILING, TABLE }

/**
 * A flat surface found by the room scan, in the app's world coordinates. [normal] points out into
 * the room; [xAxis] lies in the surface, and the surface is [extentX] by [extentZ] metres.
 */
data class RoomSurface(
    val kind: SurfaceKind, val center: Vec3, val normal: Vec3, val xAxis: Vec3,
    val extentX: Float, val extentZ: Float
) {
    val area get() = extentX * extentZ
}

/** Where a ray meets a surface. */
data class SurfaceHit(val surface: RoomSurface, val point: Vec3, val t: Float)

/** What the room scan has found so far. */
class RoomMap(val surfaces: List<RoomSurface> = emptyList()) {
    val walls get() = surfaces.filter { it.kind == SurfaceKind.WALL }
    val floorArea get() = surfaces.filter { it.kind == SurfaceKind.FLOOR }.sumOf { it.area.toDouble() }.toFloat()
    val hasCeiling get() = surfaces.any { it.kind == SurfaceKind.CEILING }
    /** The height of the floor, once one is found. */
    val floorY: Float? get() = surfaces.filter { it.kind == SurfaceKind.FLOOR }.minOfOrNull { it.center.y }

    /**
     * The nearest wall or ceiling along a ray. ARCore usually finds only part of a wall, so a hit
     * up to [MARGIN] beyond the found part still counts.
     */
    fun hit(origin: Vec3, dir: Vec3, kinds: Set<SurfaceKind> = PIN_KINDS): SurfaceHit? = surfaces
        .filter { it.kind in kinds }
        .mapNotNull { s ->
            val facing = dir dot s.normal
            if (facing > -0.2f) return@mapNotNull null // seen edge-on or from behind
            val t = ((s.center - origin) dot s.normal) / facing
            if (t < MIN_T || t > MAX_T) return@mapNotNull null
            val point = origin + dir * t
            val local = point - s.center
            val zAxis = cross(s.normal, s.xAxis)
            val inside = abs(local dot s.xAxis) <= s.extentX / 2 + MARGIN && abs(local dot zAxis) <= s.extentZ / 2 + MARGIN
            if (inside) SurfaceHit(s, point, t) else null
        }
        .minByOrNull { it.t }

    /**
     * [window] moved flat onto the wall or ceiling it faces from [viewer], a little in front of it,
     * and locked there. Null when no surface lies that way.
     */
    fun pin(window: SpatialWindow, viewer: Vec3): SpatialWindow? {
        val look = direction(window.yaw, window.pitch)
        val kinds = if (window.pitch > CEILING_PITCH) setOf(SurfaceKind.CEILING, SurfaceKind.WALL) else setOf(SurfaceKind.WALL)
        val hit = hit(viewer, look, kinds) ?: return null
        val forward = hit.surface.normal * -1f
        val yaw = if (hit.surface.kind == SurfaceKind.CEILING) window.yaw else atan2(forward.x, -forward.z)
        val pitch = asin(forward.y.coerceIn(-1f, 1f)).coerceIn(-MAX_PITCH, MAX_PITCH)
        val distance = window.distance.coerceIn(0.8f, 3f)
        val spot = hit.point + hit.surface.normal * GAP
        val anchor = spot - direction(yaw, pitch) * distance
        return window.copy(yaw = yaw, pitch = pitch, distance = distance, anchor = anchor, nudge = Vec3(0f, 0f, 0f), roll = 0f, locked = true)
    }

    companion object {
        val PIN_KINDS = setOf(SurfaceKind.WALL, SurfaceKind.CEILING)
        const val MARGIN = 0.6f
        const val MIN_T = 0.3f
        const val MAX_T = 8f
        /** Windows looked at this far up go to the ceiling. */
        const val CEILING_PITCH = 0.6f
        const val MAX_PITCH = 1.45f
        /** How far in front of the surface a pinned window floats, so it never sinks into it. */
        const val GAP = 0.03f

        fun cross(a: Vec3, b: Vec3) = Vec3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)
    }
}

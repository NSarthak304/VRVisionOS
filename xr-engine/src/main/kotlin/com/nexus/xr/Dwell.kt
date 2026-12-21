package com.nexus.xr

/**
 * Look to select, for a phone in a VR Box with no hands in view: resting the gaze on one target
 * for [dwellMs] clicks it once. Looking somewhere else starts over, and the same target only
 * clicks again after the gaze has left it, so a reader is never surprised by repeated presses.
 */
class DwellClick(var dwellMs: Long = 1200, private val maxStepMs: Long = 250) {
    private var target: Any? = null
    private var held = 0L
    private var lastMs = -1L
    private var fired = false

    /** How far the current look is towards a click, from 0 to 1, for the ring around the cursor. */
    val progress: Float get() = if (target == null || fired) 0f else (held.toFloat() / dwellMs).coerceIn(0f, 1f)

    /**
     * [key] names what the gaze rests on, or null when that cannot be clicked. Returns true on the
     * one frame the click should happen. A stalled frame counts for at most [maxStepMs].
     */
    fun update(key: Any?, timeMs: Long): Boolean {
        val step = if (lastMs < 0) 0L else (timeMs - lastMs).coerceIn(0L, maxStepMs)
        lastMs = timeMs
        if (key != target) {
            target = key
            held = 0
            fired = false
            return false
        }
        if (key == null || fired) return false
        held += step
        if (held >= dwellMs) {
            fired = true
            return true
        }
        return false
    }

    /** The gaze is on [key], which was just clicked another way (a tap): no dwell click follows. */
    fun clicked(key: Any?) {
        target = key
        held = 0
        fired = true
    }

    /** Forgets the current look, for example after a tap clicked it another way. */
    fun reset() {
        target = null
        held = 0
        fired = false
    }
}

/**
 * How far a hand is towards a pinch, from 0 (fingers at the release gap or wider) to 1 (at the
 * press gap), for the ring that closes around the cursor as the fingers come together.
 */
fun pinchCloseness(ratio: Float, pressRatio: Float, releaseRatio: Float): Float {
    if (releaseRatio <= pressRatio) return if (ratio <= pressRatio) 1f else 0f
    return ((releaseRatio - ratio) / (releaseRatio - pressRatio)).coerceIn(0f, 1f)
}

/** What the camera picture's brightness says about tracking hands inside a viewer. */
enum class CameraLight { UNKNOWN, COVERED, DARK, FINE }

fun cameraLight(brightness: Float): CameraLight = when {
    brightness < 0f -> CameraLight.UNKNOWN
    brightness < 10f -> CameraLight.COVERED
    brightness < 40f -> CameraLight.DARK
    else -> CameraLight.FINE
}

package com.nexus.visionos.xr

import android.content.Context
import com.nexus.visionos.R
import com.nexus.xr.BodyShape

/**
 * Solid 3D shapes to place in the room. Gravity pulls only on these: windows and other flat panels
 * stay where they are. Pinch one (or look at it and tap in the headset) to pick it up, and let go
 * while moving to throw it.
 */
internal fun objectsApp(context: Context, shell: Shell): SpatialApp {
    lateinit var gravity: android.widget.Button
    lateinit var count: android.widget.TextView
    fun refresh() {
        gravity.text = context.getString(if (shell.isGravity()) R.string.objects_gravity_on else R.string.objects_gravity_off)
        count.text = context.resources.getQuantityString(R.plurals.objects_count, shell.objectCount(), shell.objectCount())
    }
    val view = context.scrolling {
        text(context.getString(R.string.objects_help), 13f).alpha = 0.75f
        row(height = context.px(56)) {
            key(context.getString(R.string.objects_cube)) { shell.addObject(BodyShape.CUBE); refresh() }
            key(context.getString(R.string.objects_sphere)) { shell.addObject(BodyShape.SPHERE); refresh() }
        }
        row(height = context.px(56)) {
            gravity = key("", 2f) { shell.setGravity(!shell.isGravity()); refresh() }
            key(context.getString(R.string.objects_clear)) { shell.clearObjects(); refresh() }
        }
        count = text("", 13f).also { it.alpha = 0.75f }
    }
    refresh()
    return SpatialApp(view)
}

package com.nexus.visionos.xr

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.nexus.visionos.R
import com.nexus.xr.Act
import com.nexus.xr.AppType
import com.nexus.xr.BodyShape
import com.nexus.xr.Quests

/** An experience bar: a thin line that fills in cyan, like a game's status screen. */
private class Bar(context: Context) : View(context) {
    var fraction = 0f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }
    private val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2A2A.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4DD9FF.toInt() }
    override fun onDraw(canvas: Canvas) {
        val r = height / 2f
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, back)
        if (fraction > 0f) canvas.drawRoundRect(RectF(0f, 0f, width * fraction, height.toFloat()), r, r, fill)
    }
}

/** The status window: your level and experience from finished quests, and the system's stats. */
internal fun statusApp(context: Context, shell: Shell): SpatialApp {
    lateinit var level: TextView
    lateinit var xp: TextView
    lateinit var bar: Bar
    lateinit var stats: TextView
    fun refresh() {
        val (lv, into, need) = Quests.level(shell.settings.xp)
        level.text = context.getString(R.string.status_level, lv)
        xp.text = context.getString(R.string.status_xp, into, need)
        bar.fraction = into / need.toFloat()
        stats.text = shell.statusLine() + "\n" + context.getString(R.string.status_quests, TaskStore.all(context).count { !it.done }) +
            "\n" + context.getString(R.string.status_ai, shell.aiLabel())
    }
    val view = context.vertical {
        text(context.getString(R.string.status_title), 12f).also { it.alpha = 0.7f; it.letterSpacing = 0.2f }
        level = text("", 34f).also { it.dotMatrix(); it.setTextColor(0xFFBFF0FF.toInt()) }
        xp = text("", 13f).also { it.alpha = 0.8f }
        bar = Bar(context)
        addView(bar, LinearLayout.LayoutParams(-1, context.px(8)).apply { setMargins(context.px(6), context.px(2), context.px(6), context.px(10)) })
        stats = text("", 14f)
        row(height = context.px(48)) {
            key(context.getString(R.string.app_tasks)) { shell.open(AppType.TASKS) }
            key(context.getString(R.string.app_skills)) { shell.open(AppType.SKILLS) }
        }
    }
    refresh()
    val stop = ticker(2000) { refresh() }
    return SpatialApp(view, stop)
}

/**
 * The skill wheel: eight favourite actions round a centre button that brings Home, so a VR Box user
 * reaches them with a look and a tap instead of a trip through Home.
 */
internal fun skillsApp(context: Context, shell: Shell): SpatialApp {
    class Skill(val icon: Int, val label: Int, val run: () -> Unit)
    val ring = listOf(
        Skill(R.drawable.ic_ui_lock, R.string.skill_lock) { shell.doAct(Act.LOCK_WINDOW) },
        Skill(R.drawable.ic_ui_nearer, R.string.skill_bring) { shell.doAct(Act.BRING_HERE) },
        Skill(R.drawable.ic_ui_spaces, R.string.skill_desktop) { shell.doAct(Act.SHOW_DESKTOP) },
        Skill(R.drawable.ic_ui_star, R.string.skill_status) { shell.open(AppType.STATUS) },
        Skill(R.drawable.ic_ui_launcher, R.string.skill_home) { shell.summonHome() },
        Skill(R.drawable.ic_ui_photos, R.string.skill_scene) { shell.doAct(Act.NEXT_SCENE) },
        Skill(R.drawable.ic_ui_record, R.string.skill_record) { shell.doAct(Act.START_RECORDING) },
        Skill(R.drawable.ic_ui_objects, R.string.skill_cube) { shell.addObject(BodyShape.CUBE) },
        Skill(R.drawable.ic_ui_center, R.string.skill_gravity) { shell.setGravity(!shell.isGravity()) }
    )
    val view = context.vertical {
        gravity = Gravity.CENTER
        for (line in ring.chunked(3)) row(1f) {
            gravity = Gravity.CENTER
            // The wheel goes away once a skill is used, as a radial menu does.
            for (skill in line) iconKey(skill.icon, context.getString(skill.label)) { shell.closeApp(AppType.SKILLS); skill.run() }
        }
    }
    return SpatialApp(view)
}

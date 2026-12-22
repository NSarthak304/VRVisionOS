package com.nexus.visionos.xr

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.*
import com.nexus.visionos.R
import kotlin.math.min

/** Shared motion level from the performance governor: 0 full, 1 reduced, 2 no animation. */
object Motion {
    @Volatile var level = 0
}

internal fun Context.px(dp: Int) = (dp * resources.displayMetrics.density).toInt()

/**
 * The Arise look: true black, white text, one red accent and dot-matrix numbers, in the spirit of
 * Nothing's phones. Off, the calm visionOS glass comes back.
 */
object Look {
    @Volatile var arise = true
    const val RED = 0xFFD71921.toInt()
    const val FILL = 0x161616
    const val LINE = 0x3C3C3C
    @Volatile private var dots: android.graphics.Typeface? = null

    /** Doto, an open dot-matrix font (SIL Open Font License), at a bold weight so it reads through lenses. */
    fun dots(context: Context): android.graphics.Typeface = dots ?: runCatching {
        android.graphics.Typeface.Builder(context.assets, "fonts/doto.ttf").setFontVariationSettings("'wght' 800").build()
    }.getOrDefault(android.graphics.Typeface.MONOSPACE).also { dots = it }
}

/** Shows numbers in the dot-matrix face when the Arise look is on. */
internal fun TextView.dotMatrix(): TextView {
    if (Look.arise) {
        typeface = Look.dots(context)
        letterSpacing = 0.06f
    }
    return this
}

/** A flat Arise control: a near-black body and a thin line round it. */
class MatrixKey(
    private val fill: Int = Look.FILL, private val fillAlpha: Int = 0xD8,
    private val line: Int = Look.LINE, private val lineWidth: Float = 2f,
    /** Negative means a full capsule or circle. */
    private val radius: Float = -1f
) : Drawable() {
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private var opacity = 255

    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        rect.inset(lineWidth, lineWidth)
        if (rect.width() <= 0 || rect.height() <= 0) return
        val r = if (radius < 0) min(rect.width(), rect.height()) / 2 else min(radius, rect.height() / 2)
        body.color = ((fillAlpha * opacity / 255) shl 24) or (fill and 0xFFFFFF)
        canvas.drawRoundRect(rect, r, r, body)
        edge.color = ((0xFF * opacity / 255) shl 24) or (line and 0xFFFFFF)
        edge.strokeWidth = lineWidth
        canvas.drawRoundRect(rect, r, r, edge)
    }

    override fun setAlpha(alpha: Int) { opacity = alpha; invalidateSelf() }
    override fun setColorFilter(filter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Resting, looked-at and pressed looks of an Arise control. A coloured [accent] marks the active one in red. */
internal fun matrixStates(accent: Boolean, radius: Float, width: Float = 2f): Drawable = StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_pressed), MatrixKey(0x2A2A2A, 0xF0, Look.RED, width * 1.4f, radius))
    addState(intArrayOf(android.R.attr.state_hovered), MatrixKey(0x202020, 0xE8, 0xFFFFFF, width * 1.2f, radius))
    addState(intArrayOf(), MatrixKey(Look.FILL, 0xD8, if (accent) Look.RED else Look.LINE, width, radius))
}

/**
 * Liquid glass surface for controls inside windows: a translucent body, a light rim that is
 * brightest at the top, and a soft reflection. Draws without blur, so it stays cheap.
 */
class LiquidGlass(
    private val tint: Int = 0xFFFFFF,
    private val bodyAlpha: Int = 0x2E,
    private val rimAlpha: Int = 0x8C,
    /** Negative means a full capsule or circle. */
    private val radius: Float = -1f
) : Drawable() {
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f }
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var opacity = 255

    private fun colour(alpha: Int, rgb: Int = tint) = (alpha * opacity / 255 shl 24) or (rgb and 0xFFFFFF)

    override fun draw(canvas: Canvas) {
        rect.set(bounds)
        rect.inset(1f, 1f)
        if (rect.width() <= 0 || rect.height() <= 0) return
        val r = if (radius < 0) min(rect.width(), rect.height()) / 2 else min(radius, rect.height() / 2)
        body.shader = LinearGradient(
            0f, rect.top, 0f, rect.bottom,
            intArrayOf(colour(bodyAlpha + 0x16), colour(bodyAlpha), colour(bodyAlpha + 0x08)), null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, r, r, body)
        shine.shader = LinearGradient(
            0f, rect.top, 0f, rect.top + rect.height() * 0.5f,
            colour(0x2C, 0xFFFFFF), colour(0, 0xFFFFFF), Shader.TileMode.CLAMP
        )
        val inner = RectF(rect.left + 3, rect.top + 2, rect.right - 3, rect.top + rect.height() * 0.5f)
        canvas.drawRoundRect(inner, r, r, shine)
        rim.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(colour(rimAlpha, 0xFFFFFF), colour(0x14, 0xFFFFFF), colour(rimAlpha / 2, 0xFFFFFF)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, r, r, rim)
    }

    override fun setAlpha(alpha: Int) { opacity = alpha; invalidateSelf() }
    override fun setColorFilter(filter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Resting, aimed-at and pressed looks. */
fun glassStates(tint: Int = 0xFFFFFF, body: Int = 0x26, radius: Float = -1f): Drawable =
    if (Look.arise) matrixStates(tint and 0xFFFFFF != 0xFFFFFF, radius) else StateListDrawable().apply {
    addState(intArrayOf(android.R.attr.state_pressed), LiquidGlass(tint, body + 0x4C, 0xF0, radius))
    addState(intArrayOf(android.R.attr.state_hovered), LiquidGlass(tint, body + 0x2C, 0xE0, radius))
    addState(intArrayOf(), LiquidGlass(tint, body, 0x86, radius))
}

/** The gap kept between any two buttons. */
internal const val GAP_DP = 5

internal fun Context.vertical(build: LinearLayout.() -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(px(10), px(10), px(10), px(10))
    layoutDirection = View.LAYOUT_DIRECTION_LOCALE
    clipChildren = false
    clipToPadding = false
    build()
}

internal fun LinearLayout.row(weight: Float = 0f, height: Int = -2, build: LinearLayout.() -> Unit) = LinearLayout(context).also {
    it.orientation = LinearLayout.HORIZONTAL
    it.clipChildren = false
    it.clipToPadding = false
    it.build()
    addView(it, LinearLayout.LayoutParams(-1, if (weight > 0) 0 else height, weight))
}

private fun LinearLayout.place(view: View, weight: Float, height: Int) {
    val horizontal = orientation == LinearLayout.HORIZONTAL
    val params = if (horizontal) LinearLayout.LayoutParams(0, -1, weight) else LinearLayout.LayoutParams(-1, height)
    val gap = context.px(GAP_DP)
    params.setMargins(gap, gap, gap, gap)
    addView(view, params)
}

/** A glass text button with space around it. */
internal fun LinearLayout.key(text: String, weight: Float = 1f, tint: Int = 0xFFFFFF, click: () -> Unit) = Button(context).also {
    it.text = text
    it.isAllCaps = false
    it.textSize = 15f
    it.setTextColor(-1)
    it.background = glassStates(tint, radius = context.px(18).toFloat())
    it.stateListAnimator = null
    it.isFocusable = false
    it.minWidth = 0
    it.minimumWidth = 0
    it.minHeight = 0
    it.minimumHeight = 0
    it.maxLines = 2
    it.ellipsize = TextUtils.TruncateAt.END
    it.setPadding(context.px(2), 0, context.px(2), 0)
    it.setOnClickListener { _ -> click() }
    place(it, weight, context.px(46))
}

/** A glass button showing an icon, optionally with a label under or beside it. */
internal fun LinearLayout.iconKey(
    icon: Int, label: String? = null, weight: Float = 1f, active: Boolean = false, click: () -> Unit
): LinearLayout = LinearLayout(context).also {
    it.orientation = LinearLayout.VERTICAL
    it.gravity = Gravity.CENTER
    it.background = glassStates(if (active) 0x7FC4FF else 0xFFFFFF, if (active) 0x5A else 0x26, context.px(18).toFloat())
    it.isClickable = true
    it.contentDescription = label
    // An icon on its own gets a name, shown in a small label when it is looked at.
    if (label == null) ICON_HINTS[icon]?.let { hint -> it.setTag(R.id.look_hint, context.getString(hint)) }
    it.setOnClickListener { _ -> click() }
    it.addView(ImageView(context).apply { setImageResource(icon) }, LinearLayout.LayoutParams(context.px(20), context.px(20)))
    if (label != null) it.addView(TextView(context).apply {
        text = label
        textSize = 11f
        setTextColor(-1)
        gravity = Gravity.CENTER
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }, LinearLayout.LayoutParams(-1, -2))
    place(it, weight, context.px(if (label == null) 42 else 56))
}

/** A small round coloured icon for a row in a list, matching the ones on Home. */
internal fun Context.discIcon(icon: Int, colours: IntArray, size: Int): Drawable {
    val disc: Drawable = if (Look.arise) MatrixKey(lineWidth = px(1).toFloat()) else android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TL_BR, colours
    ).apply { shape = android.graphics.drawable.GradientDrawable.OVAL }
    return android.graphics.drawable.LayerDrawable(arrayOf(disc, getDrawable(icon)!!.mutate())).apply {
        val inset = (size * 0.22f).toInt()
        setLayerInset(1, inset, inset, inset, inset)
        setBounds(0, 0, size, size)
    }
}

/** Puts [icon], already given its bounds, in front of a button's text. */
internal fun TextView.leadingIcon(icon: Drawable?) {
    if (icon == null) return
    setCompoundDrawablesRelative(icon, null, null, null)
    compoundDrawablePadding = context.px(10)
    gravity = Gravity.CENTER_VERTICAL or Gravity.START
    setPadding(context.px(12), 0, context.px(8), 0)
}

/** A round coloured app icon with its name under it, as used on Home. */
internal fun Context.appIcon(icon: Int, label: String, colours: IntArray, size: Int, click: () -> Unit): View {
    val arise = Look.arise
    val disc = FrameLayout(this).apply {
        // Arise: a line icon on a black disc with a thin grey ring. Glass: a coloured gradient disc.
        background = if (arise) MatrixKey(fillAlpha = 0xF0, lineWidth = px(1).toFloat() * 1.5f) else android.graphics.drawable.LayerDrawable(
            arrayOf(
                android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR, colours
                ).apply { shape = android.graphics.drawable.GradientDrawable.OVAL },
                LiquidGlass(bodyAlpha = 0x08, rimAlpha = 0xC0)
            )
        )
        val inset = (size * 0.23f).toInt()
        addView(ImageView(context).apply { setImageResource(icon) }, FrameLayout.LayoutParams(-1, -1).apply { setMargins(inset, inset, inset, inset) })
    }
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        isClickable = true
        clipChildren = false
        contentDescription = label
        setOnClickListener { click() }
        // The disc follows the item's pressed and hovered state.
        disc.isDuplicateParentStateEnabled = true
        disc.foreground = if (arise) StateListDrawable().apply {
            val w = px(1).toFloat() * 2f
            addState(intArrayOf(android.R.attr.state_pressed), MatrixKey(0xFFFFFF, 0x18, Look.RED, w))
            addState(intArrayOf(android.R.attr.state_hovered), MatrixKey(0xFFFFFF, 0x10, 0xFFFFFF, w))
        } else StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), LiquidGlass(bodyAlpha = 0x50, rimAlpha = 0xFF))
            addState(intArrayOf(android.R.attr.state_hovered), LiquidGlass(bodyAlpha = 0x24, rimAlpha = 0xFF))
        }
        addView(disc, LinearLayout.LayoutParams(size, size))
        addView(TextView(context).apply {
            text = label
            textSize = 11f
            setTextColor(-1)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(4f, 0f, 1f, 0xCC000000.toInt())
        }, LinearLayout.LayoutParams(-1, -2))
    }
}

internal fun LinearLayout.text(value: String = "", size: Float = 15f) = TextView(context).also {
    it.text = value
    it.textSize = size
    it.setTextColor(-1)
    it.setPadding(context.px(6), context.px(3), context.px(6), context.px(3))
    addView(it, LinearLayout.LayoutParams(-1, -2))
}

internal fun editor(context: Context) = EditText(context).apply {
    showSoftInputOnFocus = false // typing comes from the spatial keyboard
    setTextColor(-1)
    setHintTextColor(0x99FFFFFF.toInt())
    background = if (Look.arise) MatrixKey(0x000000, 0xC0, Look.LINE, context.px(1).toFloat(), context.px(12).toFloat())
    else LiquidGlass(0x000000, 0x4A, 0x66, context.px(16).toFloat())
    setPadding(context.px(12), context.px(8), context.px(12), context.px(8))
}

/**
 * A scrolling view that never draws outside itself. The columns made by [vertical] let their
 * children draw past their edges, so without this, rows scrolled out of a list would show through
 * the search field and the buttons around it.
 */
internal class ClippedScrollView(context: Context) : ScrollView(context) {
    override fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.clipRect(scrollX, scrollY, scrollX + width, scrollY + height)
        super.draw(canvas)
        canvas.restoreToCount(saved)
    }
}

/** A scrolling column, for lists. */
internal fun Context.scrolling(build: LinearLayout.() -> Unit): ScrollView {
    val column = vertical(build)
    return ClippedScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        addView(column, FrameLayout.LayoutParams(-1, -2))
    }
}

/** A scrolling list that takes the space left in a column and stays inside it. */
internal fun LinearLayout.scrollingArea(build: LinearLayout.() -> Unit) {
    val frame = FrameLayout(context)
    frame.addView(context.scrolling(build), FrameLayout.LayoutParams(-1, -1))
    addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
}

/** Re-runs [update] every [periodMs] until the returned stop function is called. */
internal fun ticker(periodMs: Long, update: () -> Unit): () -> Unit {
    val handler = Handler(Looper.getMainLooper())
    val task = object : Runnable {
        override fun run() { update(); handler.postDelayed(this, periodMs) }
    }
    handler.post(task)
    return { handler.removeCallbacks(task) }
}

internal val closeIcon get() = R.drawable.ic_ui_close


/** Names for buttons that show only an icon. */
private val ICON_HINTS = mapOf(
    R.drawable.ic_ui_back to R.string.hint_back,
    R.drawable.ic_ui_forward to R.string.hint_forward,
    R.drawable.ic_ui_close to R.string.hint_close,
    R.drawable.ic_ui_play to R.string.hint_play,
    R.drawable.ic_ui_pause to R.string.hint_pause,
    R.drawable.ic_ui_rewind to R.string.hint_rewind,
    R.drawable.ic_ui_skip to R.string.hint_skip,
    R.drawable.ic_ui_mic to R.string.hint_dictate,
    R.drawable.ic_ui_keyboard to R.string.hint_keyboard,
    R.drawable.ic_ui_shift to R.string.hint_shift,
    R.drawable.ic_ui_up to R.string.hint_up,
    R.drawable.ic_ui_delete to R.string.hint_delete,
    R.drawable.ic_ui_settings to R.string.hint_options,
    R.drawable.ic_ui_reload to R.string.hint_reload,
    R.drawable.ic_ui_enter to R.string.hint_enter,
)

/** A glass placeholder with a soft light sweeping across it, shown while something loads. */
internal class ShimmerDrawable(private val radius: Float) : Drawable(), Runnable {
    private val base = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1FFFFFFF }
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val start = android.os.SystemClock.uptimeMillis()

    override fun draw(canvas: Canvas) {
        box.set(bounds)
        canvas.drawRoundRect(box, radius, radius, base)
        if (Motion.level == 0) {
            val width = bounds.width().toFloat().coerceAtLeast(1f)
            val t = ((android.os.SystemClock.uptimeMillis() - start) % 1400) / 1400f
            val x = bounds.left - width + t * width * 3
            shine.shader = LinearGradient(x, 0f, x + width, 0f, intArrayOf(0, 0x26FFFFFF, 0), null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(box, radius, radius, shine)
            scheduleSelf(this, android.os.SystemClock.uptimeMillis() + 40)
        }
    }

    override fun run() = invalidateSelf()
    override fun setAlpha(alpha: Int) { base.alpha = alpha / 8 }
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Rows of placeholders standing in for a list that is still loading. */
internal fun Context.placeholderRows(count: Int, height: Int): View = vertical {
    repeat(count) {
        addView(View(context).apply { background = ShimmerDrawable(px(14).toFloat()) },
            LinearLayout.LayoutParams(-1, height).apply { setMargins(px(6), px(4), px(6), px(4)) })
    }
}

/** The small glass label over a looked-at icon button. */
internal class HintDrawable(text: String, density: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; textSize = 13 * density }
    private val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6262B36.toInt() }
    private val label = text
    private val pad = 8 * density
    val width = (paint.measureText(text) + pad * 2).toInt()
    val height = (paint.textSize + pad * 1.4f).toInt()

    override fun draw(canvas: Canvas) {
        val box = RectF(bounds)
        canvas.drawRoundRect(box, box.height() / 2, box.height() / 2, back)
        canvas.drawText(label, box.left + pad, box.centerY() - (paint.ascent() + paint.descent()) / 2, paint)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha; back.alpha = alpha * 0xE6 / 255 }
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** A small switch drawn beside a setting's name. The knob slides and the track turns green when on. */
internal class SwitchDrawable(density: Float, on: Boolean) : Drawable() {
    private val w = (34 * density).toInt()
    private val h = (20 * density).toInt()
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
    private var shown = if (on) 1f else 0f
    private var animator: android.animation.ValueAnimator? = null

    fun set(on: Boolean) {
        val target = if (on) 1f else 0f
        if (target == shown && animator == null) return
        animator?.cancel()
        if (Motion.level != 0) { shown = target; invalidateSelf(); return }
        animator = android.animation.ValueAnimator.ofFloat(shown, target).apply {
            duration = 180
            addUpdateListener { shown = it.animatedValue as Float; invalidateSelf() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) { animator = null }
            })
            start()
        }
    }

    override fun getIntrinsicWidth() = w
    override fun getIntrinsicHeight() = h

    override fun draw(canvas: Canvas) {
        val box = RectF(bounds)
        val off = 0x5AFFFFFF
        val on = 0xFF34C759.toInt()
        track.color = android.animation.ArgbEvaluator().evaluate(shown, off, on) as Int
        canvas.drawRoundRect(box, box.height() / 2, box.height() / 2, track)
        val r = box.height() / 2 - box.height() * 0.1f
        val x = box.left + box.height() / 2 + shown * (box.width() - box.height())
        canvas.drawCircle(x, box.centerY(), r, knob)
    }

    override fun setAlpha(alpha: Int) { knob.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Soft corner brackets around the control the eyes rest on. [progress] is the look-to-select
 * timer: the brackets grow along the edges and brighten as it fills.
 */
internal class BracketDrawable(private val density: Float) : Drawable() {
    var progress = 0f
        set(value) { if (field != value) { field = value; invalidateSelf() } }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.5f * density
    }

    override fun draw(canvas: Canvas) {
        val b = RectF(bounds)
        val arm = (6 * density + progress * minOf(b.width(), b.height()) * 0.35f)
        line.color = android.animation.ArgbEvaluator().evaluate(progress, 0x99FFFFFF.toInt(), if (Look.arise) 0xFF4DD9FF.toInt() else 0xFF7FC4FF.toInt()) as Int
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            canvas.drawLine(x, y, x + dx * arm, y, line)
            canvas.drawLine(x, y, x, y + dy * arm, line)
        }
        corner(b.left, b.top, 1f, 1f)
        corner(b.right, b.top, -1f, 1f)
        corner(b.left, b.bottom, 1f, -1f)
        corner(b.right, b.bottom, -1f, -1f)
    }

    override fun setAlpha(alpha: Int) { line.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

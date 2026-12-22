package com.nexus.visionos.phone

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged

/**
 * The look of the phone screens, in the spirit of Nothing's phones: true black, flat dark cards with a
 * thin line, white text, one red accent and dot-matrix headings. Large touch targets throughout.
 */
object PhoneColors {
    val TOP = Color.BLACK
    val BOTTOM = Color.BLACK
    val CARD = Color.parseColor("#141414")
    val EDGE = Color.parseColor("#2C2C2C")
    val TEXT = Color.WHITE
    val SOFT = Color.parseColor("#A6A6A6")
    val ACCENT = Color.parseColor("#D71921")
    val ON_ACCENT = Color.WHITE
    val GOOD = Color.parseColor("#6FE3A1")
    val WARN = Color.parseColor("#FFC66B")
}

fun Context.px(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Context.screenBackground(): Drawable =
    GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(PhoneColors.TOP, PhoneColors.BOTTOM))

private fun Context.rounded(fill: Int, radius: Int, edge: Int? = null) = GradientDrawable().apply {
    setColor(fill)
    cornerRadius = px(radius).toFloat()
    if (edge != null) setStroke(px(1), edge)
}

private fun Context.pressable(shape: Drawable) =
    RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), shape, null)

fun Context.text(value: CharSequence, size: Float = 15f, color: Int = PhoneColors.TEXT, bold: Boolean = false) =
    TextView(this).also {
        it.text = value
        it.textSize = size
        it.setTextColor(color)
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        it.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        it.setPadding(0, px(3), 0, px(3))
    }

/** Doto, an open dot-matrix font (SIL Open Font License), used for headings and big numbers. */
fun Context.dotFont(): Typeface = com.nexus.visionos.xr.Look.dots(this)

fun LinearLayout.heading(value: CharSequence) = context.text(value, 30f).also {
    it.typeface = context.dotFont()
    it.letterSpacing = 0.06f
    it.setPadding(0, context.px(8), 0, context.px(10))
    it.isAccessibilityHeading = true
    addView(it)
}

fun LinearLayout.section(value: CharSequence) = context.text(value, 15f, PhoneColors.SOFT, bold = true).also {
    it.letterSpacing = 0.04f
    it.setPadding(0, context.px(14), 0, context.px(4))
    it.isAccessibilityHeading = true
    addView(it)
}

fun LinearLayout.body(value: CharSequence, color: Int = PhoneColors.SOFT, size: Float = 15f) =
    context.text(value, size, color).also { addView(it) }

/** A rounded glass panel. */
fun LinearLayout.card(build: LinearLayout.() -> Unit): LinearLayout = LinearLayout(context).also {
    it.orientation = LinearLayout.VERTICAL
    it.background = context.rounded(PhoneColors.CARD, 18, PhoneColors.EDGE)
    it.setPadding(context.px(16), context.px(12), context.px(16), context.px(12))
    it.build()
    addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.px(10) })
}

fun LinearLayout.pill(value: CharSequence, primary: Boolean = false, onClick: () -> Unit): TextView =
    context.text(value, 16f, if (primary) PhoneColors.ON_ACCENT else PhoneColors.TEXT, bold = primary).also {
        it.gravity = Gravity.CENTER
        it.textAlignment = View.TEXT_ALIGNMENT_CENTER
        it.minHeight = context.px(50)
        it.setPadding(context.px(18), context.px(12), context.px(18), context.px(12))
        it.background = context.pressable(
            context.rounded(if (primary) PhoneColors.ACCENT else PhoneColors.CARD, 25, if (primary) null else PhoneColors.EDGE)
        )
        it.isClickable = true
        it.isFocusable = true
        it.accessibilityDelegate = ButtonRole
        it.setOnClickListener { _ -> onClick() }
        addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.px(8) })
    }

/** Tells screen readers that a styled row is a button. */
private object ButtonRole : View.AccessibilityDelegate() {
    override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(host, info)
        info.className = "android.widget.Button"
    }
}

/** A tappable line with an optional icon, second line and trailing control. */
fun LinearLayout.row(
    title: CharSequence,
    detail: CharSequence? = null,
    icon: Drawable? = null,
    iconTint: Int? = null,
    trailing: View? = null,
    onClick: (() -> Unit)? = null
): LinearLayout = LinearLayout(context).also { line ->
    line.orientation = LinearLayout.HORIZONTAL
    line.gravity = Gravity.CENTER_VERTICAL
    line.minimumHeight = context.px(56)
    line.setPadding(context.px(4), context.px(6), context.px(4), context.px(6))
    if (icon != null) line.addView(ImageView(context).also {
        it.setImageDrawable(icon)
        if (iconTint != null) it.setColorFilter(iconTint)
        it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, LinearLayout.LayoutParams(context.px(36), context.px(36)).apply { marginEnd = context.px(14) })
    val words = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    words.addView(context.text(title, 16f))
    if (!detail.isNullOrEmpty()) words.addView(context.text(detail, 13f, PhoneColors.SOFT))
    line.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
    if (trailing != null) line.addView(trailing, LinearLayout.LayoutParams(-2, -2).apply { marginStart = context.px(8) })
    if (onClick != null) {
        line.background = context.pressable(context.rounded(Color.TRANSPARENT, 12))
        line.isClickable = true
        line.isFocusable = true
        line.setOnClickListener { onClick() }
    }
    addView(line, LinearLayout.LayoutParams(-1, -2))
}

fun LinearLayout.toggle(title: CharSequence, detail: CharSequence?, value: Boolean, onChange: (Boolean) -> Unit) {
    val switch = Switch(context)
    switch.isChecked = value
    switch.contentDescription = title
    switch.setOnCheckedChangeListener { _, on -> onChange(on) }
    row(title, detail, trailing = switch) { switch.toggle() }
}

fun LinearLayout.searchBox(hint: CharSequence, value: String, onChange: (String) -> Unit) = EditText(context).also {
    it.hint = hint
    it.setText(value)
    it.isSingleLine = true
    it.setTextColor(PhoneColors.TEXT)
    it.setHintTextColor(PhoneColors.SOFT)
    it.textSize = 16f
    it.minHeight = context.px(50)
    it.setPadding(context.px(18), context.px(10), context.px(18), context.px(10))
    it.background = context.rounded(PhoneColors.CARD, 25, PhoneColors.EDGE)
    it.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    it.doAfterTextChanged { text -> onChange(text.toString()) }
    addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.px(6) })
}

fun LinearLayout.group(): LinearLayout = LinearLayout(context).also {
    it.orientation = LinearLayout.VERTICAL
    addView(it, LinearLayout.LayoutParams(-1, -2))
}

fun Activity.darkBars() {
    window.decorView.setBackgroundColor(PhoneColors.BOTTOM)
}

/** Shows a pill as the chosen one among several. */
fun paintPill(pill: TextView, chosen: Boolean) {
    val context = pill.context
    pill.background = context.pressable(
        context.rounded(if (chosen) PhoneColors.ACCENT else PhoneColors.CARD, 25, if (chosen) null else PhoneColors.EDGE)
    )
    pill.setTextColor(if (chosen) PhoneColors.ON_ACCENT else PhoneColors.TEXT)
    pill.isSelected = chosen
}

/** A whole phone screen in the app's look: one scrolling column that keeps clear of the system bars and keyboard. */
fun Activity.page(build: LinearLayout.() -> Unit): View {
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(18), px(12), px(18), px(28))
        build()
    }
    val scroll = android.widget.ScrollView(this).apply {
        background = screenBackground()
        clipToPadding = false
        addView(column)
    }
    androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
        val bars = insets.getInsets(
            androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.ime()
        )
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        insets
    }
    return scroll
}

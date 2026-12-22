package com.nexus.visionos.xr

import android.app.Activity
import android.app.Presentation
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.content.res.Configuration
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import android.widget.AbsListView
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import com.nexus.xr.Act
import com.nexus.xr.VoiceCommands
import org.json.JSONObject
import com.nexus.xr.PressAction
import com.nexus.xr.PressEvent
import com.nexus.xr.PressGate
import com.nexus.xr.TouchAction

/** Content of a spatial window. */
/**
 * Something that can be dragged out of one window and dropped on another, or into empty space to
 * open it in a window of its own. A phone-folder entry also names its folder so it can be moved.
 */
data class DragItem(
    val uri: android.net.Uri,
    val name: String,
    val mime: String,
    /** The imported copy in My files, when it is one. */
    val file: java.io.File? = null,
    /** For an entry of the chosen phone folder: the tree, its own document and the folder it is in. */
    val tree: android.net.Uri? = null,
    val documentId: String? = null,
    val parentId: String? = null,
    /** For a folder: the way down to it from the chosen folder, as (document id, name) pairs. */
    val path: List<Pair<String, String>> = emptyList()
) {
    val isFolder get() = mime == android.provider.DocumentsContract.Document.MIME_TYPE_DIR
    val isPicture get() = mime.startsWith("image/")
    val isPlayable get() = mime.startsWith("video/") || mime.startsWith("audio/")
}

/** Makes this view draggable out of its window. */
fun View.draggable(item: DragItem): View = apply { setTag(com.nexus.visionos.R.id.drag_item, item) }

class SpatialApp(val view: View, val dispose: () -> Unit = {}) {
    /** Carries out a spoken action the app understands. Returns false when it does not apply. */
    var command: ((Act) -> Boolean)? = null
    /** Looks for words inside what the app is showing. Null when the app has no such search. */
    var find: ((String) -> Boolean)? = null
    /** Saves anything that must survive the app being closed by the system. */
    var flush: () -> Unit = {}
    /** Takes something dropped on the window. Returns false when the app cannot use it. */
    var drop: ((DragItem) -> Boolean)? = null
    /** Handles Android Back inside the app, such as leaving full screen. */
    var back: () -> Boolean = { false }
    /** Runs before the views move to a window of a new shape. */
    var beforeReshape: () -> Unit = {}
    /** True while buttons that a spoken click must not press are on screen. */
    var handOnly: () -> Boolean = { false }
}

/** Marks a view that spoken and AI-chosen clicks pass over: the person presses it themselves. */
const val HAND_ONLY = "hand-only"

/**
 * A real Android view hierarchy rendered into a GPU texture: a private virtual display
 * hosts a Presentation. Used only for this app's own screens, never other apps.
 */
class SpatialSurface(
    private val activity: Activity,
    private val name: String,
    width: Int,
    height: Int,
    private val textScale: Float,
    private val longPressMs: () -> Long,
    private val onHoverTarget: () -> Unit,
    private val create: (android.content.Context) -> SpatialApp
) {
    var width = width
        private set
    var height = height
        private set
    private var display: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private var app: SpatialApp? = null
    private val gate = PressGate(SLOP)
    private var downTime = 0L
    /** True while the app has a DOWN without a matching UP or CANCEL. */
    private var delivering = false
    private var pressed: View? = null
    private var hovered: View? = null
    private val trail = ArrayDeque<Triple<Long, Float, Float>>()

    val handOnlyShowing get() = sheet != null || app?.handOnly?.invoke() == true

    /** What the latest press began on, if it can be dragged out. Kept after the press ends, for the drop. */
    var dragItem: DragItem? = null
        private set

    fun drop(item: DragItem): Boolean = app?.drop?.invoke(item) == true

    /** The control being aimed at, if any: what a look-to-select dwell waits on. */
    val hoverTarget: View? get() = hovered

    /** Progress of a still hold towards a long press. */
    val holdProgress get() = gate.progress

    fun attach(surface: Surface) {
        if (!surface.isValid) return
        display?.let { it.surface = surface; return }
        val manager = activity.getSystemService(DisplayManager::class.java)
        val virtual = manager.createVirtualDisplay(
            name, width, height, DPI, surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        ) ?: return
        display = virtual
        try {
            present(virtual) { context ->
                val content = create(scaled(context))
                app = content
                content.view
            }
            Log.i("NexusXR", "Spatial surface $name ready")
        } catch (e: RuntimeException) {
            Log.e("NexusXR", "Spatial surface $name failed", e)
        }
    }

    private fun present(on: VirtualDisplay, content: (android.content.Context) -> View) {
        val window = Presentation(activity, on.display, android.R.style.Theme_DeviceDefault_NoActionBar)
        window.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.window?.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        window.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        window.setCancelable(false)
        window.setContentView(content(window.context))
        window.show()
        presentation = window
    }

    private fun scaled(context: android.content.Context): android.content.Context {
        if (textScale == 1f) return context
        return ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_NoActionBar).apply {
            applyOverrideConfiguration(Configuration().also { it.fontScale = textScale })
        }
    }

    /**
     * Gives the window a new shape. Android closes a Presentation whose display changes size, so the
     * same views move into a new one and keep their state. [resizeTexture] runs before the display.
     */
    fun resize(newWidth: Int, newHeight: Int, resizeTexture: () -> Unit) {
        val virtual = display ?: return
        val view = app?.view ?: return
        app?.beforeReshape?.invoke()
        show(null)
        gate.cancel()
        delivering = false
        (view.parent as? ViewGroup)?.removeView(view)
        runCatching { presentation?.dismiss() }
        presentation = null
        width = newWidth
        height = newHeight
        resizeTexture()
        virtual.resize(newWidth, newHeight, DPI)
        runCatching { present(virtual) { view } }.onFailure { Log.e("NexusXR", "Resizing $name failed", it) }
    }

    private val root: View? get() = presentation?.window?.decorView

    /** Forwards a pointer as touch input, through the gate that separates taps from long presses. */
    fun touch(action: TouchAction, u: Float, v: Float) {
        val x = u * width
        val y = v * height
        val now = SystemClock.uptimeMillis()
        val events = when (action) {
            TouchAction.DOWN -> {
                gate.longPressMs = longPressMs()
                trail.clear()
                dragItem = generateSequence(deepestAt(x, y)) { it.parent as? View }
                    .firstNotNullOfOrNull { it.getTag(com.nexus.visionos.R.id.drag_item) as? DragItem }
                show(clickableAt(x, y))
                gate.down(x, y, now)
            }
            TouchAction.MOVE -> {
                trail.addLast(Triple(now, x, y))
                while (trail.size > 12) trail.removeFirst()
                gate.move(x, y, now)
            }
            TouchAction.UP -> gate.up(x, y)
            TouchAction.CANCEL -> gate.cancel()
        }
        events.forEach { deliver(it, now) }
        if (action == TouchAction.UP || action == TouchAction.CANCEL) {
            pressed = null
            show(null)
            keepPhoneKeyboardAway()
        }
    }

    /**
     * A web page's text field can ask for the phone's keyboard, which would cover the headset view.
     * It is put away again at once; typing comes from the spatial keyboard.
     */
    private fun keepPhoneKeyboardAway() {
        val target = root ?: return
        val keyboard = target.context.getSystemService(InputMethodManager::class.java) ?: return
        for (delay in longArrayOf(30, 250, 700)) target.postDelayed({ keyboard.hideSoftInputFromWindow(target.windowToken, 0) }, delay)
    }

    private fun deliver(event: PressEvent, now: Long) {
        when (event.action) {
            PressAction.DOWN -> {
                downTime = now
                delivering = true
                send(MotionEvent.ACTION_DOWN, event.x, event.y, now)
                // Dragging must not leave a button looking held.
                show(null)
            }
            PressAction.MOVE -> if (delivering) send(MotionEvent.ACTION_MOVE, event.x, event.y, now)
            PressAction.UP -> if (delivering) {
                delivering = false
                if (!fling(event.x, event.y, now)) send(MotionEvent.ACTION_UP, event.x, event.y, now)
            }
            PressAction.CANCEL -> if (delivering) {
                delivering = false
                send(MotionEvent.ACTION_CANCEL, event.x, event.y, now)
            }
            PressAction.LONG_PRESS -> {
                val target = deepestAt(event.x, event.y)
                // Web pages time their own long press from the DOWN that is now being held.
                if (target !is WebView) {
                    var view: View? = target
                    while (view != null && !view.isLongClickable) view = view.parent as? View
                    view?.performLongClick()
                    delivering = false
                    send(MotionEvent.ACTION_CANCEL, event.x, event.y, now)
                }
                Log.i("NexusXR", "long press on $name")
            }
        }
    }

    private fun send(code: Int, x: Float, y: Float, now: Long) {
        val target = root ?: return
        val event = MotionEvent.obtain(downTime, now, code, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        val consumed = target.dispatchTouchEvent(event)
        if (code != MotionEvent.ACTION_MOVE) {
            Log.i("NexusXR", "touch $name ${MotionEvent.actionToString(code)} at %.0f,%.0f consumed=$consumed".format(x, y))
        }
        event.recycle()
    }

    /**
     * Hand tracking delivers positions too slowly for Android's fling detection, so a quick
     * drag is turned into momentum here. Screen touches are fast enough and are left alone.
     */
    private fun fling(x: Float, y: Float, now: Long): Boolean {
        val recent = trail.filter { now - it.first <= 350 }
        if (recent.size < 2) return false
        val first = recent.first()
        val last = recent.last()
        val span = last.first - first.first
        if (span <= 0 || span / (recent.size - 1) < 40) return false
        val vx = (last.second - first.second) * 1000f / span
        val vy = (last.third - first.third) * 1000f / span
        if (kotlin.math.abs(vy) < 350 && kotlin.math.abs(vx) < 350) return false
        var view: View? = deepestAt(x, y)
        while (view != null) {
            if (view is WebView || view is ScrollView || view is AbsListView) {
                send(MotionEvent.ACTION_CANCEL, x, y, now)
                when (view) {
                    is WebView -> view.flingScroll(-vx.toInt(), -vy.toInt())
                    is ScrollView -> view.fling(-vy.toInt())
                    is AbsListView -> view.fling(-vy.toInt())
                }
                return true
            }
            view = view.parent as? View
        }
        return false
    }

    private fun deepestAt(x: Float, y: Float): View? {
        fun search(view: View): View? {
            val bounds = Rect()
            if (view.visibility != View.VISIBLE || !view.getGlobalVisibleRect(bounds) || !bounds.contains(x.toInt(), y.toInt())) return null
            if (view is ViewGroup && view !is WebView) {
                for (i in view.childCount - 1 downTo 0) search(view.getChildAt(i))?.let { return it }
            }
            return view
        }
        return root?.let(::search)
    }

    private fun clickableAt(x: Float, y: Float): View? {
        var view = deepestAt(x, y)
        while (view != null && !view.isClickable) view = view.parent as? View
        return view?.takeIf { it.isEnabled && it !is WebView && it !is ScrollView }
    }

    /** Lights up and slightly lifts the one control being aimed at. */
    private var hint: HintDrawable? = null
    private val showHint = Runnable { hovered?.let(::hintOver) }

    /** A small label over an icon-only button, once it has been looked at for a moment. */
    private fun hintOver(view: View) {
        val text = view.getTag(com.nexus.visionos.R.id.look_hint) as? String ?: return
        val overlay = (root as? ViewGroup)?.overlay ?: return
        clearHint()
        val label = HintDrawable(text, view.resources.displayMetrics.density)
        val at = IntArray(2).also(view::getLocationInWindow)
        val left = (at[0] + view.width / 2 - label.width / 2).coerceIn(0, (width - label.width).coerceAtLeast(0))
        // Above the button, or below it at the top edge.
        val top = (at[1] - label.height - 6).let { if (it < 0) at[1] + view.height + 6 else it }
        label.setBounds(left, top, left + label.width, top + label.height)
        overlay.add(label)
        hint = label
    }

    private fun clearHint() {
        hint?.let { (root as? ViewGroup)?.overlay?.remove(it) }
        hint = null
    }

    private var sheet: View? = null

    /** A centred glass card over the app with a question and two buttons. [answer] gets true for [yes]. */
    fun showSheet(message: String, yes: String, no: String, answer: (Boolean) -> Unit) {
        val host = root as? ViewGroup ?: return
        hideSheet()
        val context = host.context
        lateinit var card: View
        fun close(result: Boolean) { hideSheet(); answer(result) }
        val shade = android.widget.FrameLayout(context).apply {
            setBackgroundColor(0x66000000)
            isClickable = true // presses outside the card do not reach the app underneath
        }
        card = context.vertical {
            background = LiquidGlass(radius = context.px(26).toFloat())
            setPadding(context.px(18), context.px(16), context.px(18), context.px(12))
            text(message, 16f).gravity = android.view.Gravity.CENTER
            row(height = context.px(52)) {
                key(no) { close(false) }
                // A spoken or AI-chosen click must not answer for the person.
                key(yes, 1f, 0x5AB0FF) { close(true) }.tag = HAND_ONLY
            }
        }
        shade.addView(card, android.widget.FrameLayout.LayoutParams(
            (width * 0.78f).toInt(), -2, android.view.Gravity.CENTER
        ))
        host.addView(shade, ViewGroup.LayoutParams(-1, -1))
        if (Motion.level == 0) {
            card.scaleX = 0.92f; card.scaleY = 0.92f; card.alpha = 0f
            card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(160).start()
        }
        sheet = shade
    }

    fun hideSheet() {
        val shown = sheet ?: return
        sheet = null
        (shown.parent as? ViewGroup)?.removeView(shown)
    }

    private var brackets: BracketDrawable? = null

    /**
     * Corner brackets around the control being looked at, filling with the look-to-select timer.
     * Called every frame for the window in view; [on] false takes them away.
     */
    fun focusBrackets(progress: Float, on: Boolean) {
        val target = hovered
        val overlay = (root as? ViewGroup)?.overlay
        if (!on || target == null || overlay == null) { clearBrackets(); return }
        val mark = brackets ?: BracketDrawable(target.resources.displayMetrics.density).also {
            overlay.add(it)
            brackets = it
        }
        val at = IntArray(2).also(target::getLocationInWindow)
        val pad = (4 * target.resources.displayMetrics.density).toInt()
        val left = at[0] - pad
        val top = at[1] - pad
        if (mark.bounds.left != left || mark.bounds.top != top || mark.bounds.width() != target.width + pad * 2) {
            mark.setBounds(left, top, left + target.width + pad * 2, top + target.height + pad * 2)
            mark.invalidateSelf()
        }
        mark.progress = progress
    }

    private fun clearBrackets() {
        brackets?.let { (root as? ViewGroup)?.overlay?.remove(it) }
        brackets = null
    }

    private fun show(next: View?) {
        if (next === hovered) return
        root?.removeCallbacks(showHint)
        clearHint()
        clearBrackets()
        if (next?.getTag(com.nexus.visionos.R.id.look_hint) != null) root?.postDelayed(showHint, HINT_DELAY_MS)
        hovered?.let { old ->
            old.isHovered = false
            old.animate().cancel()
            if (Motion.level == 0) old.animate().scaleX(1f).scaleY(1f).translationZ(0f).setDuration(120).start()
            else { old.scaleX = 1f; old.scaleY = 1f }
        }
        hovered = next
        if (next != null) {
            next.isHovered = true
            if (Motion.level == 0) next.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120).start()
        }
    }

    fun hover(u: Float, v: Float) {
        val next = clickableAt(u * width, v * height)
        if (next != null && next !== hovered) onHoverTarget()
        show(next)
    }

    fun hoverEnd() { if (!delivering) show(null) }

    private fun input(): Pair<View, InputConnection>? {
        val focused = root?.findFocus() ?: return null
        val connection = focused.onCreateInputConnection(EditorInfo()) ?: return null
        return focused to connection
    }

    /** Virtual keyboard entry. Returns false when nothing editable is focused. */
    fun type(text: String): Boolean = input()?.second?.commitText(text, 1) == true

    /** Replaces the word being typed with a suggestion. */
    fun replaceBeforeCursor(count: Int, text: String) {
        val connection = input()?.second ?: return
        connection.deleteSurroundingText(count, 0)
        connection.commitText(text, 1)
    }

    /** Only this app's own ordinary text fields; never passwords or web content. */
    fun canSuggest(): Boolean {
        val focused = root?.findFocus() as? android.widget.EditText ?: return false
        val variation = focused.inputType and android.text.InputType.TYPE_MASK_VARIATION
        return variation != android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD &&
            variation != android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD &&
            variation != android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
    }

    /** The words a window shows, for the AI operator to read. Password fields are never read. */
    fun visibleText(limit: Int = 1500): String {
        val out = StringBuilder()
        fun walk(v: View) {
            if (out.length >= limit || !v.isShown) return
            if (v is android.widget.EditText) {
                val variation = v.inputType and android.text.InputType.TYPE_MASK_VARIATION
                val secret = variation == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                if (!secret) v.text?.takeIf { it.isNotBlank() }?.let { out.append(it).append('\n') }
            } else if (v is android.widget.TextView) v.text?.takeIf { it.isNotBlank() }?.let { out.append(it).append('\n') }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        root?.let(::walk)
        return out.toString().take(limit)
    }

    fun textBeforeCursor(): String = input()?.second?.getTextBeforeCursor(40, 0)?.toString().orEmpty()

    fun key(code: Int) {
        val focused = root?.findFocus() ?: return
        focused.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        focused.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    @Suppress("UNCHECKED_CAST")
    fun navigate(url: String) { (app?.view?.tag as? (String) -> Unit)?.invoke(url) }

    fun menu(action: Int): Boolean = input()?.second?.performContextMenuAction(action) == true

    fun command(act: Act): Boolean = app?.command?.invoke(act) == true

    fun find(text: String): Boolean = app?.find?.invoke(text) == true

    fun flush() { app?.flush?.invoke() }

    fun back(): Boolean = app?.back?.invoke() == true

    /** True when something that accepts text has the focus. */
    val hasTextFocus get() = root?.findFocus()?.let { it is android.widget.EditText || it is WebView } == true

    fun deleteWord(): Boolean {
        val connection = input()?.second ?: return false
        val before = connection.getTextBeforeCursor(200, 0)?.toString().orEmpty()
        if (before.isEmpty()) return false
        val trimmed = before.trimEnd()
        val keep = trimmed.lastIndexOfAny(charArrayOf(' ', '\n')) + 1
        return connection.deleteSurroundingText(before.length - keep, 0)
    }

    fun clearText(): Boolean {
        val focused = root?.findFocus()
        if (focused is android.widget.EditText) { focused.text.clear(); return true }
        return menu(android.R.id.selectAll) && type("")
    }

    private fun scroller(view: View? = root): View? {
        if (view == null || view.visibility != View.VISIBLE) return null
        if (view is WebView || view is ScrollView || view is AbsListView) return view
        if (view is ViewGroup) for (i in view.childCount - 1 downTo 0) scroller(view.getChildAt(i))?.let { return it }
        return null
    }

    /** Scrolls by a share of the window height; [toEnd] jumps to the top or bottom instead. */
    fun scroll(direction: Int, toEnd: Boolean = false, share: Float = 0.7f): Boolean {
        val view = scroller() ?: return false
        val amount = direction * (view.height * share).toInt()
        when (view) {
            is WebView -> if (toEnd) { if (direction < 0) view.pageUp(true) else view.pageDown(true) }
            else view.flingScroll(0, amount * 3)
            is ScrollView -> if (toEnd) view.fullScroll(if (direction < 0) View.FOCUS_UP else View.FOCUS_DOWN)
            else view.smoothScrollBy(0, amount)
            is AbsListView -> view.smoothScrollBy(amount, 300)
        }
        return true
    }

    private fun sideScroller(view: View? = root): View? {
        if (view == null || view.visibility != View.VISIBLE) return null
        if (view is WebView || view is HorizontalScrollView) return view
        if (view is ViewGroup) for (i in view.childCount - 1 downTo 0) sideScroller(view.getChildAt(i))?.let { return it }
        return null
    }

    /** Scrolls sideways by a share of the window width. False when nothing here goes that way. */
    fun scrollSide(direction: Int): Boolean {
        val view = sideScroller()?.takeIf { it.canScrollHorizontally(direction) } ?: return false
        val amount = direction * (view.width * 0.7f).toInt()
        if (view is HorizontalScrollView) view.smoothScrollBy(amount, 0) else view.scrollBy(amount, 0)
        return true
    }

    /** Presses the visible control whose text or description is [label]. Reports through [done]. */
    fun clickLabel(label: String, done: (Boolean) -> Unit) {
        val wanted = VoiceCommands.normalize(label)
        if (wanted.isEmpty()) return done(false)
        val found = mutableListOf<Pair<Int, View>>()
        var web: WebView? = null
        fun visit(view: View) {
            if (view.visibility != View.VISIBLE || !view.isShown || view.tag == HAND_ONLY) return
            if (view is WebView) { web = view; return }
            val text = VoiceCommands.normalize(
                (view as? android.widget.TextView)?.text?.toString() ?: view.contentDescription?.toString().orEmpty()
            )
            if (text.isNotEmpty() && (text == wanted || wanted.length > 2 && text.startsWith(wanted))) {
                var target: View? = view
                while (target != null && !target.isClickable) target = target.parent as? View
                if (target != null) found += (if (text == wanted) 0 else 1) to target
            }
            if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i))
        }
        root?.let(::visit)
        found.minByOrNull { it.first }?.let { it.second.performClick(); return done(true) }
        val page = web ?: return done(false)
        // The label is passed as a quoted string literal; the script only looks for it and clicks.
        val script = "(function(w){var l=document.querySelectorAll('a,button,input,[role=button],summary,label');" +
            "var best=null;for(var i=0;i<l.length;i++){var e=l[i];var r=e.getBoundingClientRect();if(!r.width||!r.height)continue;" +
            "var t=(e.innerText||e.value||e.getAttribute('aria-label')||'').trim().toLowerCase();" +
            "if(t===w){best=e;break}if(!best&&w.length>2&&t.indexOf(w)===0)best=e}" +
            "if(!best)return false;best.focus();best.click();return true})(" + JSONObject.quote(label.trim().lowercase()) + ")"
        page.evaluateJavascript(script) { done(it == "true") }
    }

    /** A long press at a point, for the spoken "long press". */
    fun longPressAt(u: Float, v: Float): Boolean {
        var view: View? = deepestAt(u * width, v * height)
        while (view != null && !view.isLongClickable) view = view.parent as? View
        return view?.performLongClick() == true
    }

    fun release() {
        show(null)
        app?.dispose?.invoke()
        app = null
        runCatching { presentation?.dismiss() }
        presentation = null
        display?.release()
        display = null
    }

    private companion object {
        const val DPI = 200
        /** Movement, in window pixels, before a held press becomes a drag. */
        const val SLOP = 32f
        /** How long an icon is looked at before its name shows. */
        const val HINT_DELAY_MS = 450L
    }
}

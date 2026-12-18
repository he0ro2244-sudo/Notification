package com.example.notiftiles.v2

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.notiftiles.Feed
import com.example.notiftiles.Look
import com.example.notiftiles.PanelEdit
import com.example.notiftiles.Prefs
import com.example.notiftiles.R
import com.example.notiftiles.TilesWidget

/** 2.0 editor: edits the real current layout without rewriting old 1.x settings. */
class EditorActivity : Activity() {
    private lateinit var board: FrameLayout
    private var history: History? = null
    private var layout: Layout? = null
    private var d = 1f
    private val arabic = java.util.Locale.getDefault().language == "ar"
    private var selected: String? = null
    private var widgetId = 0
    private var fitScale = 1f
    private var stageW = 320f
    private val offsets = HashMap<String, Pair<Float, Float>>()
    private val sizedKeys = setOf("maps", "music", "title", "count", "merge", "merge2", "merge3", "merge4")
    private var stageView: FrameLayout? = null
    private var previewView: View? = null
    /** true: the boxes are on and the preview is the layout being edited. false: the preview is exactly what the home screen shows now. */
    private var editing = true
    private var lastLivePreview = 0L

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        d = resources.displayMetrics.density
        val current = PrefsBridge.load(this)
        if (current.items.isEmpty()) {
            Toast.makeText(this, "No widget items to edit", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        layout = current
        history = History(current)
        board = FrameLayout(this)
        board.layoutDirection = View.LAYOUT_DIRECTION_LTR // saved places are measured from the left

        val bar = LinearLayout(this)
        // Switches the preview between the layout being edited and the home screen exactly as it is now
        val modeBtn = button(modeLabel()) {}
        modeBtn.setOnClickListener { editing = !editing; modeBtn.text = modeLabel(); draw() }
        bar.addView(modeBtn)
        bar.addView(button(Names.of("undo", arabic)) { history?.undo(); draw() })
        bar.addView(button(Names.of("redo", arabic)) { history?.redo(); draw() })
        bar.addView(button(Names.of("align", arabic)) { history?.let { it.apply(it.current.alignRows()) }; draw() })
        bar.addView(button("Space") { history?.let { it.apply(it.current.tidyRows(spaceEvenly = true)) }; draw() })
        // Pack and Fix layout use the gap from Settings, as the old Move screen did (Fix layout never less than 6)
        bar.addView(button("Pack") { history?.let { it.apply(it.current.tidyRows(spaceEvenly = false, gap = Prefs.freeGap(this).toFloat())) }; draw() })
        // Fix all: separate overlaps, then pack every row from one shared left edge (like the old Fix all, without the shape tidy)
        bar.addView(button("Fix layout") {
            history?.let { h -> h.apply(h.current.reflowBelow(gap = Prefs.freeGap(this).toFloat().coerceAtLeast(6f))) }
            draw()
        })
        bar.addView(button("Fix all") { fixAll(); draw() })
        bar.addView(button("Options") { OptionsSheet.show(this) { reloadFromPrefs() } })
        bar.addView(button("Neat all") { neatAll() })
        bar.addView(button(Names.of("save", arabic)) { save(false) })
        bar.addView(button(Names.of("use", arabic)) { save(true) })
        bar.addView(button("-") { grow(90) })
        bar.addView(button("+") { grow(110) })

        val status = TextView(this)
        status.setTextColor(itemText())
        status.text = statusText()
        status.tag = "status"

        // The buttons scroll sideways, so none is cut off on a narrow screen
        val barScroll = android.widget.HorizontalScrollView(this)
        barScroll.addView(bar)

        // The same look as the panel: a dim layer over the wallpaper, and a rounded sheet with the panel colour
        val outer = FrameLayout(this)
        outer.fitsSystemWindows = true
        outer.setBackgroundColor(Prefs.scrimArgb(this))
        val sheet = LinearLayout(this)
        sheet.orientation = LinearLayout.VERTICAL
        sheet.background = Look.panelBackground(this, Prefs.panelBgColor(this), (24 * d).toInt())
        (12 * d).toInt().let { sheet.setPadding(it, it, it, it) }
        sheet.addView(barScroll)
        sheet.addView(status, LinearLayout.LayoutParams(-1, -2))
        sheet.addView(board, LinearLayout.LayoutParams(-1, 0, 1f))
        val lp = FrameLayout.LayoutParams(-1, -1)
        val m = (8 * d).toInt()
        lp.setMargins(m, m, m, m)
        outer.addView(sheet, lp)
        setContentView(outer)
        // Drags that start near the left or right edge would be taken as the system Back gesture and close the editor
        board.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val e = (40 * d).toInt()
            v.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, e, v.height), android.graphics.Rect(v.width - e, 0, v.width, v.height))
        }
        draw()
        runRequested()
    }

    private fun statusText(): String {
        if (!editing) return "Showing the home screen exactly as it is now (saved). Press Preview: edit to move things."
        val source = when {
            LayoutStore.load(this) != null -> "2.0 layout"
            Prefs.freeOn(this) -> "legacy free layout"
            else -> "legacy rows layout"
        }
        return "Editing: $source. Save stores the layout; Use also turns on free layout, so the home screen shows it."
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { action() }
    }

    private fun grow(percent: Int) {
        val key = selected ?: return Toast.makeText(this, "Tap an item first", Toast.LENGTH_SHORT).show()
        history?.let { it.apply(it.current.resize(key, percent)) }
        draw()
    }

    /** Widget width in dp as the widget reads it (0 when unknown); also finds the widget id. */
    private fun widgetWidthRaw(): Float = try {
        val mgr = android.appwidget.AppWidgetManager.getInstance(this)
        widgetId = mgr.getAppWidgetIds(android.content.ComponentName(this, com.example.notiftiles.TilesWidget::class.java)).firstOrNull() ?: 0
        if (widgetId == 0) 0f else mgr.getAppWidgetOptions(widgetId).getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
    } catch (e: Throwable) {
        0f
    }

    /**
     * The real widget (the same RemoteViews the home screen gets), built from [layout], or from the saved home screen
     * when [layout] is null. The preview is set only while it is built, so nothing unsaved reaches the home screen.
     */
    private fun buildPreview(stage: FrameLayout, layout: Layout?): View? = try {
        PrefsBridge.preview = layout
        val view = com.example.notiftiles.TilesWidget.build(this, widgetId).apply(this, stage)
        view.isClickable = false
        view
    } catch (e: Throwable) {
        null
    } finally {
        PrefsBridge.preview = null
    }

    private fun addPreview(stage: FrameLayout, layout: Layout?): Boolean {
        val view = buildPreview(stage, layout) ?: return false
        stage.addView(view, 0, FrameLayout.LayoutParams(-1, -1)) // under the grid and the boxes
        previewView = view
        return true
    }

    /** Redraws only the widget, while a box is dragged: the dragged box itself is not rebuilt. */
    private fun refreshPreview(layout: Layout) {
        val stage = stageView ?: return
        val old = previewView
        val view = buildPreview(stage, layout) ?: return
        stage.addView(view, 0, FrameLayout.LayoutParams(-1, -1))
        if (old != null) stage.removeView(old)
        previewView = view
    }

    private fun modeLabel(): String = if (editing) "Preview: edit" else "Preview: home"

    private fun draw() {
        val current = history?.current ?: return
        layout = current
        board.removeAllViews()
        // The widget is laid out at its own width and scale, so the stage is that size and the boxes use the same numbers
        val curW = widgetWidthRaw()
        stageW = if (curW > 0f) curW else 320f
        fitScale = com.example.notiftiles.Prefs.freeScaleFor(this, curW)
        val stage = FrameLayout(this)
        stageView = stage
        board.addView(stage, FrameLayout.LayoutParams((stageW * d).toInt(), -1))
        val preview = addPreview(stage, if (editing) current else null)
        stage.addView(GridView(), FrameLayout.LayoutParams(-1, -1))
        if (current.visibleItems.isEmpty()) {
            val empty = TextView(this)
            empty.text = "Nothing to edit yet. Open Options and choose Reset widget arrangement to pick a layout."
            empty.setTextColor(itemText())
            empty.setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), 0)
            board.addView(empty)
        }
        offsets.clear()
        // In the home preview there are no boxes: nothing can be dragged until the edit preview is back
        for (item in if (editing) current.items else emptyList()) {
            val off = com.example.notiftiles.TilesWidget.editorOffset(this, item.key)
            offsets[item.key] = off
            val sw = if (item.key in sizedKeys) item.w * fitScale else item.w
            val box = TextView(this)
            // The real widget is underneath, so the box only catches touches; the name shows only without the preview
            box.text = if (preview) "" else Names.of(item.key, arabic)
            box.gravity = Gravity.CENTER
            box.setTextColor(itemText())
            box.background = if (item.key == selected) android.graphics.drawable.GradientDrawable().apply {
                setColor(Prefs.accent(this@EditorActivity) and 0x00FFFFFF or 0x40000000)
                setStroke((2 * d).toInt().coerceAtLeast(1), Prefs.accent(this@EditorActivity))
                cornerRadius = 8 * d
            } else null
            stage.addView(box, FrameLayout.LayoutParams((sw * d).toInt().coerceAtLeast(1), (item.h * d).toInt().coerceAtLeast(1)))
            box.x = (item.x.coerceAtLeast(0f) * fitScale + off.first) * d
            box.y = (item.y.coerceAtLeast(0f) + off.second) * d
            box.alpha = if (item.visible) 1f else 0.35f
            drag(box, item.key)
        }
        addMessagesBar()
        findViewById<View>(android.R.id.content)?.rootView?.findViewWithTag<TextView>("status")?.text = statusText()
    }

    /** The widget's own background and text colours, so the editor looks like the widget and panel. */
    private fun itemBg(): Int {
        val v = Prefs.widgetBg(this)
        val base = if (v != 0) v else getColor(R.color.nt_bg)
        return 0xFF000000.toInt() or (base and 0xFFFFFF)
    }

    private fun itemText(): Int {
        val v = Prefs.textColor(this)
        return if (v != 0) v else if (Feed.isDark(this)) Color.WHITE else Color.rgb(30, 30, 35)
    }

    /** Faint grid every 40 dp, so you can see where things sit. */
    private inner class GridView : View(this@EditorActivity) {
        private val paint = android.graphics.Paint().apply {
            color = Color.argb(50, 128, 128, 128)
            strokeWidth = 1f
        }
        override fun onDraw(canvas: android.graphics.Canvas) {
            val step = 40f * d
            var x = 0f
            while (x <= width) {
                canvas.drawLine(x, 0f, x, height.toFloat(), paint)
                x += step
            }
            var y = 0f
            while (y <= height) {
                canvas.drawLine(0f, y, width.toFloat(), y, paint)
                y += step
            }
        }
    }

    /** Shows the item's name and its place and size in the status line while it is dragged. */
    private fun showPos(key: String, x: Float, y: Float) {
        val item = history?.current?.item(key) ?: return
        findViewById<View>(android.R.id.content)?.rootView?.findViewWithTag<TextView>("status")?.text =
            "${Names.of(key, arabic)}: x=${x.toInt()} y=${y.toInt()} w=${item.w.toInt()} h=${item.h.toInt()}"
    }

    /** Drag to move an item. A tap (no real drag) opens the item's look, colour, size and show/hide dialog. */
    /** Box position (screen px relative to the stage) back to the layout's own numbers (dp, before the widget's scale and shift). */
    private fun layoutX(key: String, v: View): Float = (v.x / d - (offsets[key]?.first ?: 0f)) / fitScale
    private fun layoutY(key: String, v: View): Float = v.y / d - (offsets[key]?.second ?: 0f)

    /** Shows what went wrong on screen instead of closing the editor, so the cause can be read and reported. */
    private fun reportError(t: Throwable) {
        val where = t.stackTrace.take(3).joinToString(" < ") { (it.fileName ?: "?") + ":" + it.lineNumber }
        val text = "Error: " + t.javaClass.simpleName + ": " + (t.message ?: "") + " at " + where
        findViewById<View>(android.R.id.content)?.rootView?.findViewWithTag<TextView>("status")?.text = text
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    /**
     * The drag of the old Move screen: while the finger is down the box moves by a visual offset (translation), and the new
     * place is saved when it is let go. A touch that does not move opens the item's look.
     */
    private fun drag(box: View, key: String) {
        var downX = 0f
        var downY = 0f
        var startLx = 0f
        var startLy = 0f
        var moving = false
        box.setOnTouchListener { v, e ->
            try {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        selected = key
                        downX = e.rawX
                        downY = e.rawY
                        moving = false
                        startLx = layoutX(key, v)
                        startLy = layoutY(key, v)
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (!moving && (kotlin.math.abs(dx) > 8 * d || kotlin.math.abs(dy) > 8 * d)) {
                            moving = true
                            v.elevation = 6 * d
                            v.alpha = 0.85f
                        }
                        if (moving) {
                            v.translationX = dx
                            v.translationY = dy
                            val nx = startLx + dx / d / fitScale
                            val ny = startLy + dy / d
                            showPos(key, nx, ny)
                            // The widget under the boxes follows the drag, about ten times a second
                            val now = System.currentTimeMillis()
                            if (now - lastLivePreview >= 100) {
                                lastLivePreview = now
                                history?.current?.let { refreshPreview(it.snappedMove(key, nx, ny)) }
                            }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        v.elevation = 0f
                        v.alpha = 1f
                        v.translationX = 0f
                        v.translationY = 0f
                        if (moving && e.actionMasked == MotionEvent.ACTION_UP) {
                            val nx = startLx + dx / d / fitScale
                            val ny = startLy + dy / d
                            history?.let { it.apply(it.current.snappedMove(key, nx, ny)) }
                            // The drop shows at once in the boxes and in the widget preview. The home screen changes only on Save or Use.
                            draw()
                        } else if (!moving && e.actionMasked == MotionEvent.ACTION_UP) {
                            draw()
                            openLook(key)
                        } else {
                            draw()
                        }
                    }
                }
            } catch (t: Throwable) {
                reportError(t)
            }
            true
        }
    }

    /** Reuses the existing per-item dialog (show/hide, size, colour, emoji, animation). */
    private fun openLook(key: String) {
        PanelEdit.openWidget(this, key, { draw() }) {
            TilesWidget.refresh(this)
            draw()
        }
    }

    /** Reload the layout the widget is now using (after a saved layout is loaded or the layout is reset). */
    private fun reloadFromPrefs() {
        history = History(PrefsBridge.load(this))
        draw()
    }

    /** Separate overlaps, then pack every row from one shared left edge. */
    private fun fixAll() {
        val h = history ?: return
        val fixed = h.current.separated()
        h.apply(fixed.tidyRows(spaceEvenly = false, gap = Prefs.freeGap(this).toFloat(), startX = fixed.commonLeft()))
    }

    /** Actions asked for by other screens and the voice helper, with the extras the old Move screen took. */
    private fun runRequested() {
        val i = intent ?: return
        val h = history ?: return
        when {
            i.getIntExtra("tidy_mode", -1) >= 0 -> {
                h.apply(when (i.getIntExtra("tidy_mode", 0)) {
                    0 -> h.current.alignRows()
                    1 -> h.current.tidyRows(spaceEvenly = true)
                    2 -> h.current.tidyRows(spaceEvenly = false, gap = Prefs.freeGap(this).toFloat())
                    else -> h.current.separated().tidyRows(spaceEvenly = true)
                })
            }
            i.getBooleanExtra("neat_all", false) -> neatAll()
            i.getBooleanExtra("fix_all", false) -> fixAll()
        }
        draw()
        if (i.getBooleanExtra("auto_tidy", false)) {
            save(false)
            board.postDelayed({ if (!isFinishing) finish() }, 900)
        }
    }

    /** The "Messages start here" line: drag it to choose where the message tiles begin. Saved like the old Move screen. */
    private fun addMessagesBar() {
        val bar = TextView(this)
        bar.text = "\u25BC  Messages start here  (drag)"
        bar.textSize = 11f
        bar.setTextColor(Color.WHITE)
        bar.setBackgroundColor(Prefs.accent(this))
        board.addView(bar, FrameLayout.LayoutParams(-1, (16 * d).toInt()))
        bar.y = Prefs.freeGridTop(this) * d
        var dy = 0f
        bar.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> dy = v.y - e.rawY
                MotionEvent.ACTION_MOVE -> v.y = (e.rawY + dy).coerceAtLeast(0f)
                MotionEvent.ACTION_UP -> {
                    Prefs.setFreeGridTop(this, v.y / d)
                    TilesWidget.refresh(this)
                }
            }
            true
        }
    }

    /**
     * Neat all, as the old Move screen did it: merged shapes go back to their standard size and spacing (6 dp gaps,
     * no margins, side by side on one line), then every row is lined up from one left edge. The shape settings are
     * saved first as the preset "Before neat". The layout itself is saved with Save or Use.
     */
    private fun neatAll() {
        Prefs.savePreset(this, "Before neat")
        Prefs.saveFreePrev(this)
        for (n in 1..4) {
            if (!Prefs.shapeOn(this, n)) continue
            val wasAbs = Prefs.shapeAbs(this, n)
            for (k in Prefs.shapeParts(this, n)) {
                Prefs.setItemOff(this, k, 0, 0)
                Prefs.clearItemPos(this, k)
                PanelEdit.scaleKeyOf(k)?.let { sc ->
                    Prefs.setItemScale(this, sc, 100)
                    Prefs.setItemW(this, sc, 100)
                    Prefs.setItemH(this, sc, 100)
                }
            }
            Prefs.setShapeTidyGap(this, n, 6)
            for (side in listOf("t", "b", "l", "r")) Prefs.setShapeMargin(this, n, side, 0)
            if (wasAbs) {
                Prefs.setShapeAbs(this, n, false)
                Prefs.setShapeHoriz(this, n, true)
            }
            if (n >= 2) {
                Prefs.setShapeCentre(this, n, false)
                Prefs.setShapeRight(this, n, false)
            }
        }
        TilesWidget.rebuildAll(applicationContext)
        history?.let { it.apply(it.current.reflowBelow(gap = 6f)) }
        draw()
    }

    private fun save(activate: Boolean) {
        val current = history?.current ?: return
        LayoutStore.save(this, current)
        // Use also turns on free layout: the widget draws the 2.0 store only when it is on,
        // so without this the home screen would keep the old rows layout and the drag looks lost.
        if (activate) Prefs.setFreeOn(this, true)
        TilesWidget.refresh(this)
        Toast.makeText(
            this,
            if (activate) "Saved and set on the home screen" else "Saved to the home screen",
            Toast.LENGTH_SHORT,
        ).show()
    }
}

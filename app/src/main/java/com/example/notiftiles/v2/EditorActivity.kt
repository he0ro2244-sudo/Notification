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
import com.example.notiftiles.PanelEdit
import com.example.notiftiles.Prefs
import com.example.notiftiles.TilesWidget

/** 2.0 editor: edits the real current layout without rewriting old 1.x settings. */
class EditorActivity : Activity() {
    private lateinit var board: FrameLayout
    private var history: History? = null
    private var layout: Layout? = null
    private var d = 1f
    private val arabic = java.util.Locale.getDefault().language == "ar"
    private var selected: String? = null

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
        status.setTextColor(Color.rgb(190, 200, 220))
        status.text = statusText()
        status.tag = "status"

        // The buttons scroll sideways, so none is cut off on a narrow screen
        val barScroll = android.widget.HorizontalScrollView(this)
        barScroll.addView(bar)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true
        root.setBackgroundColor(Color.rgb(18, 18, 22))
        root.addView(barScroll)
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(board, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        draw()
        runRequested()
    }

    private fun statusText(): String {
        val source = when {
            LayoutStore.load(this) != null -> "2.0 layout"
            Prefs.freeOn(this) -> "legacy free layout"
            else -> "legacy rows layout"
        }
        return "Editing: $source. Save keeps the old settings; Use also turns on free layout."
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

    private fun draw() {
        val current = history?.current ?: return
        layout = current
        board.removeAllViews()
        if (current.visibleItems.isEmpty()) {
            val empty = TextView(this)
            empty.text = "Nothing to edit yet. Open Options and choose Reset widget arrangement to pick a layout."
            empty.setTextColor(Color.rgb(190, 200, 220))
            empty.setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), 0)
            board.addView(empty)
        }
        // Keep every item on screen, even if its saved place is off the edge (the place is only moved back for display)
        val screenW = resources.displayMetrics.widthPixels / d
        for (item in current.visibleItems) {
            val shown = item.copy(
                x = item.x.coerceIn(0f, maxOf(0f, screenW - item.w)),
                y = item.y.coerceAtLeast(0f),
            )
            val box = TextView(this)
            box.text = Names.of(item.key, arabic)
            box.gravity = Gravity.CENTER
            box.setTextColor(Color.WHITE)
            box.setBackgroundColor(if (item.key == selected) Color.rgb(110, 90, 200) else Color.rgb(60, 70, 110))
            board.addView(box, FrameLayout.LayoutParams((item.w * d).toInt().coerceAtLeast(1), (item.h * d).toInt().coerceAtLeast(1)))
            box.x = shown.x * d
            box.y = shown.y * d
            drag(box, item.key)
        }
        addMessagesBar()
        findViewById<View>(android.R.id.content)?.rootView?.findViewWithTag<TextView>("status")?.text = statusText()
    }

    /** Drag to move an item. A tap (no real drag) opens the item's look, colour, size and show/hide dialog. */
    private fun drag(box: View, key: String) {
        var dx = 0f
        var dy = 0f
        var startX = 0f
        var startY = 0f
        box.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // No redraw here: rebuilding the board mid-gesture would cancel the tap.
                    selected = key
                    dx = v.x - e.rawX
                    dy = v.y - e.rawY
                    startX = e.rawX
                    startY = e.rawY
                }
                MotionEvent.ACTION_MOVE -> { v.x = e.rawX + dx; v.y = e.rawY + dy }
                MotionEvent.ACTION_UP -> {
                    val moved = kotlin.math.hypot((e.rawX - startX).toDouble(), (e.rawY - startY).toDouble())
                    if (moved < 10.0 * d) {
                        draw()
                        openLook(key)
                    } else {
                        history?.let { it.apply(it.current.snappedMove(key, v.x / d, v.y / d)) }
                        draw()
                    }
                }
                MotionEvent.ACTION_CANCEL -> draw()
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
        bar.setBackgroundColor(Color.argb(176, 40, 90, 160))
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
        // Test build: Use no longer turns on free layout, so the home screen is not changed.
        TilesWidget.refresh(this)
        Toast.makeText(
            this,
            "Saved as 2.0 layout (home screen not changed)",
            Toast.LENGTH_SHORT,
        ).show()
    }
}

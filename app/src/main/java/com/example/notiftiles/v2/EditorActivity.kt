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
        bar.addView(button("Pack") { history?.let { it.apply(it.current.tidyRows(spaceEvenly = false)) }; draw() })
        // Fix all: separate overlaps, then pack every row from one shared left edge (like the old Fix all, without the shape tidy)
        bar.addView(button("Fix layout") {
            history?.let { h -> h.apply(h.current.reflowBelow()) }
            draw()
        })
        bar.addView(button("Fix all") {
            history?.let { h ->
                val fixed = h.current.separated()
                h.apply(fixed.tidyRows(spaceEvenly = false, startX = fixed.commonLeft()))
            }
            draw()
        })
        bar.addView(button(Names.of("save", arabic)) { save(false) })
        bar.addView(button(Names.of("use", arabic)) { save(true) })
        bar.addView(button("-") { grow(90) })
        bar.addView(button("+") { grow(110) })

        val status = TextView(this)
        status.setTextColor(Color.rgb(190, 200, 220))
        status.text = statusText()
        status.tag = "status"

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true
        root.setBackgroundColor(Color.rgb(18, 18, 22))
        root.addView(bar)
        root.addView(status, LinearLayout.LayoutParams(-1, -2))
        root.addView(board, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        draw()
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
        for (item in current.visibleItems) {
            val box = TextView(this)
            box.text = Names.of(item.key, arabic)
            box.gravity = Gravity.CENTER
            box.setTextColor(Color.WHITE)
            box.setBackgroundColor(if (item.key == selected) Color.rgb(110, 90, 200) else Color.rgb(60, 70, 110))
            board.addView(box, FrameLayout.LayoutParams((item.w * d).toInt().coerceAtLeast(1), (item.h * d).toInt().coerceAtLeast(1)))
            box.x = item.x * d
            box.y = item.y * d
            drag(box, item.key)
        }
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

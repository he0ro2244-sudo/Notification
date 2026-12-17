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
import com.example.notiftiles.Prefs
import com.example.notiftiles.TilesWidget

/** First version of the 2.0 editor: drag boxes, undo, align rows, save positions. */
class EditorActivity : Activity() {
    private lateinit var board: FrameLayout
    private var history: History? = null
    private var d = 1f
    private val arabic = java.util.Locale.getDefault().language == "ar"
    private var selected: String? = null
    private var start: Map<String, Item> = emptyMap()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        d = resources.displayMetrics.density
        val layout = PrefsBridge.load(this)
        if (layout == null || layout.items.isEmpty()) {
            Toast.makeText(this, "Move an item once with the pencil first", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        history = History(layout)
        start = layout.items.associateBy { it.key }
        board = FrameLayout(this)
        board.layoutDirection = View.LAYOUT_DIRECTION_LTR // saved places are measured from the left
        val bar = LinearLayout(this)
        bar.addView(button(Names.of("undo", arabic)) { history?.undo(); draw() })
        bar.addView(button(Names.of("align", arabic)) { history?.let { it.apply(it.current.alignRows()) }; draw() })
        bar.addView(button(Names.of("save", arabic)) { save() })
        bar.addView(button("-") { grow(90) })
        bar.addView(button("+") { grow(110) })
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true
        root.setBackgroundColor(Color.rgb(18, 18, 22))
        root.addView(bar)
        root.addView(board, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        draw()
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
        val layout = history?.current ?: return
        board.removeAllViews()
        for (item in layout.items.filter { it.visible }) {
            val box = TextView(this)
            box.text = Names.of(item.key, arabic)
            box.gravity = Gravity.CENTER
            box.setTextColor(Color.WHITE)
            box.setBackgroundColor(if (item.key == selected) Color.rgb(110, 90, 200) else Color.rgb(60, 70, 110))
            board.addView(box, FrameLayout.LayoutParams((item.w * d).toInt(), (item.h * d).toInt()))
            box.x = item.x * d
            box.y = item.y * d
            drag(box, item.key)
        }
    }

    private fun drag(box: View, key: String) {
        var dx = 0f
        var dy = 0f
        box.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { selected = key; dx = v.x - e.rawX; dy = v.y - e.rawY }
                MotionEvent.ACTION_MOVE -> { v.x = e.rawX + dx; v.y = e.rawY + dy }
                MotionEvent.ACTION_UP -> {
                    history?.let { it.apply(it.current.snappedMove(key, v.x / d, v.y / d)) }
                    draw()
                }
                MotionEvent.ACTION_CANCEL -> draw()
            }
            true
        }
    }

    private fun save() {
        val layout = history?.current ?: return
        val places = LinkedHashMap(Prefs.freePos(this))
        for (item in layout.items) {
            val old = places[item.key] ?: continue
            places[item.key] = Prefs.FreePos(item.x, item.y, old.w)
        }
        Prefs.setFreePos(this, places)
        for (item in layout.items) {
            val before = start[item.key] ?: continue
            if (before.w <= 0f || item.h == before.h) continue
            val scale = Prefs.itemScale(this, item.key) * item.h / before.h
            Prefs.setItemScale(this, item.key, scale.toInt())
        }
        start = layout.items.associateBy { it.key }
        TilesWidget.refresh(this)
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
    }
}

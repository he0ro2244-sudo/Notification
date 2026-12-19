package com.example.notiftiles.v3

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.notiftiles.Prefs
import com.example.notiftiles.TilesWidget
import com.example.notiftiles.v2.LayoutStore
import com.example.notiftiles.v2.PrefsBridge

/**
 * v3 editor. One model (Board), one set of actions (Engine), one view (EditorView).
 * Save keeps the v3 layout and also hands the boxes (and the places inside merged shapes) to the existing widget drawing,
 * so the home screen shows it today. Nothing from 1.x or 2.x is deleted.
 */
class EditorV3Activity : Activity() {
    private lateinit var view: EditorView
    private lateinit var status: TextView
    private val history = History<Board>()
    private var gap = 8f

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#101418")) }
        status = TextView(this).apply { setTextColor(Color.parseColor("#7DD3FC")); textSize = 12f; setPadding(16, 12, 16, 8) }
        view = EditorView(this)
        view.board = (BoardStore.load(this) ?: importCurrent()).let { it.copy(width = placesWidth(it.width)) }
        view.onChange = { before, _, what -> history.push(before); say(what) }
        view.onSelect = { say(null) }
        root.addView(status)
        // Few buttons; the actions are in drop-down menus so nothing is cut off
        val top = LinearLayout(this)
        top.addView(button("Undo") { undo() }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(button("Redo") { redo() }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(menu("Arrange", listOf(
            "Space" to { act("Spaced") { Engine.space(it, gap) } },
            "Pack" to { act("Packed") { Engine.pack(it, gap) } },
            "Align rows" to { act("Rows aligned") { Engine.alignRows(it) } },
            "Stretch to width" to { act("Stretched to the widget width") { Engine.stretch(it) } },
            "Neat all" to { act("Neatened") { Engine.neat(it, gap) } },
        )), LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(menu("Shape", listOf(
            "Spread +" to { spread(4f) },
            "Spread -" to { spread(-4f) },
            "Gap +" to { gap += 2f; say("Gap ${gap.toInt()} dp") },
            "Gap -" to { gap = maxOf(0f, gap - 2f); say("Gap ${gap.toInt()} dp") },
            "Hide / show item" to { toggle() },
        )), LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(button("Save") { save() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(top, LinearLayout.LayoutParams(-1, -2))
        val scroll = ScrollView(this)
        scroll.addView(view)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        say("Drag a box to move it. Tap a merged shape, then drag its corner (or Spread) to put room between its parts.")
    }

    /**
     * The width the saved places are measured in: the width they were made for, else this widget's own width, else [fallback].
     * The home screen stretches places by (its real width / this width), so every action here works in this width.
     */
    private fun placesWidth(fallback: Float): Float {
        val ref = Prefs.freeRefW(this)
        if (ref > 0f) return ref
        return try {
            val mgr = android.appwidget.AppWidgetManager.getInstance(this)
            val id = mgr.getAppWidgetIds(android.content.ComponentName(this, TilesWidget::class.java)).firstOrNull() ?: 0
            val w = if (id == 0) 0 else mgr.getAppWidgetOptions(id).getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            if (w > 0) w.toFloat() else fallback
        } catch (e: Throwable) {
            fallback
        }
    }

    /** The current widget (v2 store, legacy free layout or rows) plus the insides of each merged shape. */
    private fun importCurrent(): Board {
        val shapes = HashMap<String, List<Part>>()
        for (n in 1..4) {
            if (!Prefs.shapeOn(this, n)) continue
            val keys = Prefs.shapeParts(this, n)
            if (keys.isEmpty()) continue
            val sizes = keys.associateWith { Prefs.estSize(this, it) }
            val places = if (Prefs.shapeAbs(this, n)) keys.withIndex().associate { (i, k) -> k to Prefs.itemPos(this, k, i) }
            else Prefs.tidyPlaces(this, n, keys, sizes)
            val key = if (n == 1) "merge" else "merge$n"
            shapes[key] = keys.map { k ->
                val (w, h) = sizes[k] ?: (44 to 44)
                val (x, y) = places[k] ?: (0 to 0)
                Part(k, x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat())
            }
        }
        return Importer.fromV2(PrefsBridge.load(this), shapes)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 13f
        setOnClickListener { action() }
    }

    private fun menu(label: String, entries: List<Pair<String, () -> Unit>>): Button {
        val b = button("$label \u25BE") {}
        b.setOnClickListener { v ->
            val m = PopupMenu(this, v)
            entries.forEachIndexed { i, e -> m.menu.add(0, i, i, e.first) }
            m.setOnMenuItemClickListener { item -> entries[item.itemId].second(); true }
            m.show()
        }
        return b
    }

    private fun act(what: String, f: (Board) -> Board) {
        val before = view.board
        val after = f(before)
        if (after == before) { say("Nothing to change"); return }
        history.push(before)
        view.board = after
        say(what)
    }

    private fun spread(delta: Float) {
        val id = view.selected
        val n = id?.let { view.board.node(it) }
        if (n == null || !n.isShape) { say("Tap a merged shape first"); return }
        act("Parts spread") { Engine.spread(it, id, delta) }
    }

    private fun toggle() {
        val id = view.selected ?: return say("Tap an item first")
        val n = view.board.node(id) ?: return
        act(if (n.visible) "Hidden" else "Shown") { Engine.setVisible(it, id, !n.visible) }
    }

    private fun undo() { view.board = history.undo(view.board) ?: return say("Nothing to undo"); say("Undone") }
    private fun redo() { view.board = history.redo(view.board) ?: return say("Nothing to redo"); say("Redone") }

    private fun say(msg: String?) {
        val b = view.board
        val sel = view.selected?.let { b.node(it) }
        val selText = if (sel == null) "" else "  |  ${sel.id}: x ${sel.x.toInt()}, y ${sel.y.toInt()}, ${sel.w.toInt()} x ${sel.h.toInt()} dp"
        status.text = (msg ?: "") + "\nMessages start at ${b.messagesTop.toInt()} dp  |  gap ${gap.toInt()} dp$selText"
    }

    private fun save() {
        val b = view.board
        BoardStore.save(this, b)
        // Hand it to the existing widget drawing: the boxes, and for every merged shape the places of its parts.
        LayoutStore.save(this, Importer.toV2(b))
        for (node in b.nodes.filter { it.isShape }) {
            val n = when (node.id) { "merge" -> 1; "merge2" -> 2; "merge3" -> 3; "merge4" -> 4; else -> continue }
            Prefs.setShapeAbs(this, n, true)
            for (p in node.parts) Prefs.setItemPos(this, p.id, Math.round(p.dx), Math.round(p.dy))
        }
        Prefs.setFreeOn(this, true)
        TilesWidget.rebuildAll(applicationContext)
        Toast.makeText(this, "Saved. The home screen now shows this layout", Toast.LENGTH_SHORT).show()
    }
}

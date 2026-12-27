package com.example.notiftiles.v2

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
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

/**
 * 2.0 editor: edits the real current layout without rewriting old 1.x settings.
 *
 * Like the old Move screen, the items you drag are the real views of the widget drawn in the preview, so what you
 * grab and move is what the home screen draws. The layout is only changed when you let go.
 */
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
    private var previewView: View? = null
    /** The real rendered item views of the preview, one per item key on show. */
    private val targets = ArrayList<Pair<String, View>>()
    /** How many more times the shape sizes may be read back and the preview redrawn (a stop against a redraw loop). */
    private var syncLeft = 2
    /** true: the preview is the layout being edited and can be dragged. false: the preview is exactly what the home screen shows now. */
    private var editing = true
    private var widgetW = 0f
    /** Actions asked for by other screens wait until the places have been read from the home screen. */
    private var requestedPending = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        d = resources.displayMetrics.density
        // With free layout on, the saved places are the start. Otherwise the home screen is drawn from rows, and the
        // places are read from that drawing first (history stays empty until then), as the old Move screen did.
        history = startHistory()
        layout = history?.current
        board = FrameLayout(this)
        // Dark like the home wallpaper, so white text (clock, date, temperature) can be seen while editing
        board.setBackgroundColor(0xFF1C1A3A.toInt())
        board.layoutDirection = View.LAYOUT_DIRECTION_LTR // saved places are measured from the left

        // Few buttons on two rows; the many actions are in drop-down menus (Arrange, Shape, Save), so nothing scrolls out of sight
        val modeBtn = button(modeLabel()) {}
        modeBtn.setOnClickListener { editing = !editing; modeBtn.text = modeLabel(); draw() }
        val row1 = LinearLayout(this)
        row1.addView(modeBtn, LinearLayout.LayoutParams(0, -2, 1.4f))
        row1.addView(button(Names.of("undo", arabic)) { if (sizing) Unit else if (sizedLayout != null && history?.current == sizedLayout) undoSize() else { history?.undo(); draw() } }, LinearLayout.LayoutParams(0, -2, 1f))
        row1.addView(button(Names.of("redo", arabic)) { if (!sizing) { history?.redo(); draw() } }, LinearLayout.LayoutParams(0, -2, 1f))
        // The one button: lines everything up from the real sizes of the items
        row1.addView(button("Neat") { if (!sizing) arrangeRows(InkRows.Mode.FIT) }, LinearLayout.LayoutParams(0, -2, 1f))
        // Fit the saved rows inside the widget
        row1.addView(button("Fit") { if (!sizing) arrangeRows(InkRows.Mode.FIT) }, LinearLayout.LayoutParams(0, -2, 1.2f))
        // One tap: every row starts at the same left edge (the gaps inside a row stay)
        row1.addView(button("Left") {
            if (!sizing) arrangeRows(InkRows.Mode.LEFT)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        // alpha214: drag one part of a merged shape by itself. Long press puts all parts back.
        val oneBtn = button("Push in row: off") {}
        oneBtn.setOnClickListener { moveOne = !moveOne; oneBtn.text = if (moveOne) "Push in row: on" else "Push in row: off" }
        oneBtn.setOnLongClickListener {
            TilesWidget.clearPartShifts(this); TilesWidget.rebuildAll(applicationContext); draw(); true
        }
        // Every item at once: smaller, same size for similar ones, bigger
        val rowAll = LinearLayout(this)
        rowAll.addView(allSizeBar(), LinearLayout.LayoutParams(0, -2, 2f))
        rowAll.addView(button("Same size") { if (!sizing) sameMeasured() }, LinearLayout.LayoutParams(0, -2, 1f))
        rowAll.addView(button("Undo size") { undoSize() }, LinearLayout.LayoutParams(0, -2, 1f))
        val row2 = LinearLayout(this)
        row2.addView(menuButton("Arrange", listOf(
            Names.of("align", arabic) to { history?.let { it.apply(it.current.alignRows(previewView?.let { r -> readInsets(r, it.current.visibleItems.map { i -> i.key }) } ?: emptyMap())) }; draw() },
            // One tap, nothing else changes: pulls only what sticks out past the right edge back in (launcher Padding on or off; it takes 8 dp from each side)
            "Fit (padding on/off)" to {
                // The right margin is the space the layout already has on the left
                onDrawnNow { l -> l.fitInside(l.visibleItems.filter { it.key != "refresh" && it.key != "updated" }.minOfOrNull { it.x }?.coerceAtLeast(0f) ?: 0f) }
                draw(); Toast.makeText(this, "Fitted. Press Save to keep it", Toast.LENGTH_SHORT).show() },
            "Row space..." to { askRowGap() },
            "Space" to { onDrawnNow { it.tidyRows(spaceEvenly = true, minGap = Prefs.freeGap(this).toFloat()) }; draw() },
            // Pack and Fix layout use the gap from Settings, as the old Move screen did (Fix layout never less than 6)
            "Pack" to { leftNow() },
            "Fix layout" to {
                onDrawnNow { it.reflowBelow(gap = Prefs.freeGap(this).toFloat()) }
                draw()
            },
            // Fix all: separate overlaps, then pack every row from one shared left edge (like the old Fix all, without the shape tidy)
            "Fix all" to { fixAll(); draw() },
            "Stretch to width" to { onDrawnNow { it.stretchToWidth(target = placesWidth()) }; draw() },
            "Widget width..." to { askWidgetWidth() },
            "Left space..." to { askEdge() },
            "Keep neat: " + (if (LayoutStore.keepNeat(this)) "on (tap to turn off)" else "off (tap to turn on)") to {
                val on = !LayoutStore.keepNeat(this)
                LayoutStore.setKeepNeat(this, on)
                Toast.makeText(this, if (on) "Keep neat is on" else "Keep neat is off", Toast.LENGTH_SHORT).show()
                if (on) neatNow(true)
            },
            "Trim" to { trimShapes() },
            "Export layout" to { exportLayout() },
        )), LinearLayout.LayoutParams(0, -2, 1f))
        row2.addView(menuButton("Shape", listOf(
            "Space between parts..." to { spaceSlider() },
            "Width..." to { widthSlider() },
            "Size of this item..." to { val k = selected; if (k == null) Toast.makeText(this, "Tap an item first", Toast.LENGTH_SHORT).show() else sizeSlider(k) },
        )), LinearLayout.LayoutParams(0, -2, 1f))
        row2.addView(button("Options") { OptionsSheet.show(this) { reloadFromPrefs() } }, LinearLayout.LayoutParams(0, -2, 1f))
        row2.addView(button(Names.of("save", arabic)) { if (!sizing) save(true); Thread { com.example.notiftiles.Snapshot.save(applicationContext) }.start() }, LinearLayout.LayoutParams(0, -2, 1f))
        val bars = LinearLayout(this)
        bars.orientation = LinearLayout.VERTICAL
        // The board under the buttons runs edge to edge (the widget is that wide on the home screen); the buttons keep their margin
        (20 * d).toInt().let { bars.setPadding(it, 0, it, 0) }
        bars.addView(row1, LinearLayout.LayoutParams(-1, -2))
        bars.addView(row2, LinearLayout.LayoutParams(-1, -2))
        bars.addView(rowAll, LinearLayout.LayoutParams(-1, -2))
        val pushRow = LinearLayout(this)
        pushRow.addView(oneBtn, LinearLayout.LayoutParams(0, -2, 1.4f))
        pushRow.addView(button("Even this row") { if (!sizing) evenRow() }, LinearLayout.LayoutParams(0, -2, 1.2f))
        pushRow.addView(button("Undo row") { undoRowStep?.invoke(); undoRowStep = null; TilesWidget.rebuildAll(applicationContext); draw() }, LinearLayout.LayoutParams(0, -2, 1f))
        bars.addView(pushRow, LinearLayout.LayoutParams(-1, -2))
        bars.addView(bellSpaceBar(), LinearLayout.LayoutParams(-1, -2))
        val last = LinearLayout(this)
        last.addView(button("Smart layouts") { if (!sizing) smartLayouts() }, LinearLayout.LayoutParams(0, -2, 1f))
        last.addView(button("My layout") { if (!sizing) askMyLayout() }, LinearLayout.LayoutParams(0, -2, 1f))
        bars.addView(last, LinearLayout.LayoutParams(-1, -2))

        val status = TextView(this)
        status.setTextColor(itemText())
        status.text = statusText()
        status.tag = "status"
        (20 * d).toInt().let { status.setPadding(it, 0, it, 0) }

        // The same look as the panel: a dim layer over the wallpaper, and a rounded sheet with the panel colour
        val outer = FrameLayout(this)
        outer.fitsSystemWindows = true
        outer.setBackgroundColor(Prefs.scrimArgb(this))
        val sheet = LinearLayout(this)
        sheet.orientation = LinearLayout.VERTICAL
        sheet.background = Look.panelBackground(this, Prefs.panelBgColor(this), (24 * d).toInt())
        (12 * d).toInt().let { sheet.setPadding(0, it, 0, it) }
        sheet.addView(bars, LinearLayout.LayoutParams(-1, -2))
        sheet.addView(status, LinearLayout.LayoutParams(-1, -2))
        sheet.addView(board, LinearLayout.LayoutParams(-1, 0, 1f))
        val lp = FrameLayout.LayoutParams(-1, -1)
        val m = (8 * d).toInt()
        lp.setMargins(0, m, 0, m)
        outer.addView(sheet, lp)
        setContentView(outer)
        // Drags that start near the left or right edge would be taken as the system Back gesture and close the editor
        board.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val e = (40 * d).toInt()
            v.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, e, v.height), android.graphics.Rect(v.width - e, 0, v.width, v.height))
        }
        draw()
        neatSoon(true)
        if (history != null) runRequested() else requestedPending = true
    }

    private fun statusText(): String {
        if (!editing) return "Showing the home screen exactly as it is now (saved). Press Preview: edit to move things."
        val source = when {
            LayoutStore.load(this) != null -> "2.0 layout"
            Prefs.freeOn(this) -> "legacy free layout"
            else -> "legacy rows layout"
        }
        val low = history?.current?.visibleItems?.filter { it.key != "refresh" && it.key != "updated" }?.maxByOrNull { it.bottom }
        val under = if (low != null) " Messages start under: ${low.key} (${low.bottom.toInt()} dp)." else ""
        val ref = Prefs.freeRefW(this)
        val widths = " Widget ${widgetW.toInt()} dp (Arrange > Widget width), places made for ${if (ref > 0f) ref.toInt().toString() else "this width"} dp."
        return "Editing: $source. Drag an item to move it; tap one to change its look. Tap a merged shape, then drag the corner arrow (or Shape > Space between parts) to put space between its parts. Save stores the layout; Use also turns on free layout, so the home screen shows it.$under$widths"
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 13f
        setOnClickListener { action() }
    }

    /**
     * The width the saved places are measured in: the width they were made for (the widget stretches places by its real width
     * divided by this), or this widget's own width when none is known. Stretch to width must aim at this, not at the layout's
     * stored width (a default of 360 dp), or the home screen ends up short of or past the right edge.
     */
    private fun placesWidth(): Float = Prefs.freeRefW(this).takeIf { it > 0f } ?: stageW

    /** A button that opens a drop-down list of actions under it. */
    private fun menuButton(label: String, entries: List<Pair<String, () -> Unit>>): Button {
        val b = button("$label \u25BE") {}
        b.setOnClickListener { v ->
            val menu = android.widget.PopupMenu(this, v)
            entries.forEachIndexed { i, e -> menu.menu.add(0, i, i, e.first) }
            menu.setOnMenuItemClickListener { item -> if (!sizing) entries[item.itemId].second(); true }
            menu.show()
        }
        return b
    }

    /** A slider at the bottom of the screen, so the preview stays in sight. The change is applied when the finger lifts. */
    private fun askSlider(title: String, min: Int, max: Int, now: Int, unit: String, apply: (Int) -> Unit) {
        val label = TextView(this)
        val bar = android.widget.SeekBar(this)
        bar.max = max - min
        bar.progress = now.coerceIn(min, max) - min
        label.text = "${bar.progress + min}$unit"
        label.gravity = android.view.Gravity.CENTER
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), 0)
        box.addView(label)
        box.addView(bar, LinearLayout.LayoutParams(-1, -2))
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: android.widget.SeekBar, p: Int, fromUser: Boolean) { label.text = "${p + min}$unit" }
            override fun onStartTrackingTouch(b: android.widget.SeekBar) {}
            override fun onStopTrackingTouch(b: android.widget.SeekBar) {
                try { apply(b.progress + min) } catch (t: Throwable) { reportError(t) }
            }
        })
        val dialog = android.app.AlertDialog.Builder(this).setTitle(title).setView(box).setPositiveButton("Done", null).show()
        dialog.window?.setGravity(android.view.Gravity.BOTTOM)
        dialog.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    }

    /** alpha212: the space between the count and the bell, as a slider always on the editor screen. */
    private var moveOne = false
    // alpha216: push in a row, and Even this row
    private var dragged: Ink? = null
    private var row: List<Ink> = emptyList()
    private var oneX = 0f
    private var oneY = 0f
    private var picked: Pair<String, Int?>? = null
    private var undoRowStep: (() -> Unit)? = null

    private fun sameRow(a: Ink, b: Ink) = kotlin.math.abs((a.top + a.bottom) / 2 - (b.top + b.bottom) / 2) < maxOf(a.bottom - a.top, b.bottom - b.top) / 2

    private fun viewsOf(i: Ink): List<View> {
        val id = if (i.shape != null) TilesWidget.partId(i.key, i.shape) else viewIdOf(i.key) ?: -1
        val ids = if (id == R.id.wmx_count) listOf(id, R.id.mx_cbell_box) else listOf(id)
        return ids.mapNotNull { previewView?.findViewById<View>(it) }
    }

    private var bases: List<Triple<View, Float, Float>> = emptyList()

    /** The drag held to what fits: not past the edge, not onto the item before it, not onto another row. */
    private fun held(dx: Float, dy: Float): Pair<Float, Float> {
        val me = dragged ?: return 0f to 0f
        val line = row
        val at = line.indexOf(me)
        val floor = if (at > 0) line[at - 1].right else 0f
        val x = dx.coerceIn(minOf(0f, floor - me.left), maxOf(0f, stageW - line.last().right))
        val hits = measuredAll.any { o -> o !in line && o.left < me.right + x && o.right > me.left + x && o.top < me.bottom + dy && o.bottom > me.top + dy }
        return x to if (hits) 0f else dy
    }

    private var measuredAll: List<Ink> = emptyList()

    /** Moves each listed item by (dx, dy) dp: parts of a shape by their own shift, loose items in the layout. */
    private fun shiftAll(moves: List<Triple<Ink, Float, Float>>) {
        val h = history ?: return
        val before = h.current
        var next = before
        for ((i, dx, dy) in moves) {
            if (i.shape != null) TilesWidget.addPartShift(this, i.key, dx, dy)
            else next.item(i.key)?.let { next = next.replacing(i.key, it.copy(x = it.x + dx / fitScale, y = it.y + dy)) }
        }
        if (next != before) h.apply(next)
        undoRowStep = {
            for ((i, dx, dy) in moves) if (i.shape != null) TilesWidget.addPartShift(this, i.key, -dx, -dy)
            if (next != before && h.current == next) h.undo()
        }
        TilesWidget.rebuildAll(applicationContext)
        draw()
    }

    /** "Push in row": the item under the finger and every item after it on the same row move together. */
    private fun dragPart(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val o = IntArray(2)
                previewView?.getLocationOnScreen(o)
                val px = (e.rawX - o[0]) / d
                val py = (e.rawY - o[1]) / d
                measuredAll = measureInk()
                dragged = measuredAll.filter { px >= it.left - 4 && px <= it.right + 4 && py >= it.top - 4 && py <= it.bottom + 4 }
                    .minByOrNull { (it.right - it.left) * (it.bottom - it.top) }
                val me = dragged ?: return false
                picked = me.key to me.shape
                row = measuredAll.filter { it === me || sameRow(it, me) }.sortedBy { it.left }
                bases = row.drop(row.indexOf(me)).flatMap { viewsOf(it) }.map { Triple(it, it.translationX, it.translationY) }
                oneX = e.rawX
                oneY = e.rawY
            }
            MotionEvent.ACTION_MOVE -> {
                val (x, y) = held((e.rawX - oneX) / d, (e.rawY - oneY) / d)
                val mine = dragged?.let { viewsOf(it) } ?: emptyList()
                for ((v, bx, by) in bases) {
                    v.translationX = bx + x * d
                    if (v in mine) v.translationY = by + y * d
                }
            }
            MotionEvent.ACTION_UP -> dragged?.let { me ->
                val (x, y) = held((e.rawX - oneX) / d, (e.rawY - oneY) / d)
                if (kotlin.math.abs(x) >= 1f || kotlin.math.abs(y) >= 1f)
                    shiftAll(row.drop(row.indexOf(me)).map { Triple(it, x, if (it === me) y else 0f) })
                else Toast.makeText(this, "Picked: " + Names.of(me.key, arabic), Toast.LENGTH_SHORT).show()
                dragged = null
            }
            MotionEvent.ACTION_CANCEL -> { dragged = null; draw() }
        }
        return true
    }

    /** Equal gaps between the items of the picked row; the first and the last stay where they are. */
    private fun evenRow() {
        val all = measureInk()
        val me = all.firstOrNull { it.key == picked?.first && it.shape == picked?.second }
            ?: return Toast.makeText(this, "Turn Push in row on and tap an item in the row first", Toast.LENGTH_LONG).show()
        val line = all.filter { it === me || sameRow(it, me) }.sortedBy { it.left }
        if (line.size < 3) return Toast.makeText(this, "This row needs at least 3 items", Toast.LENGTH_SHORT).show()
        val gap = (line.last().right - line.first().left - line.sumOf { (it.right - it.left).toDouble() }.toFloat()) / (line.size - 1)
        if (gap < 0f) return Toast.makeText(this, "They do not fit: nothing changed", Toast.LENGTH_SHORT).show()
        var x = line.first().right + gap
        val moves = ArrayList<Triple<Ink, Float, Float>>()
        for (i in line.drop(1).dropLast(1)) {
            moves.add(Triple(i, x - i.left, 0f))
            x += i.right - i.left + gap
        }
        shiftAll(moves)
    }

    private fun bellSpaceBar(): android.view.View {
        val label = TextView(this)
        label.text = "Space between count and bell: ${Prefs.bellGap(this)}"
        label.gravity = android.view.Gravity.CENTER
        label.setTextColor(Color.WHITE)
        val bar = android.widget.SeekBar(this)
        bar.max = 20
        bar.progress = Prefs.bellGap(this)
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: android.widget.SeekBar, p: Int, fromUser: Boolean) { label.text = "Space between count and bell: $p" }
            override fun onStartTrackingTouch(b: android.widget.SeekBar) {}
            override fun onStopTrackingTouch(b: android.widget.SeekBar) {
                try {
                    Prefs.setBellGap(this@EditorActivity, b.progress)
                    TilesWidget.rebuildAll(applicationContext)
                    draw()
                } catch (t: Throwable) { reportError(t) }
            }
        })
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.addView(label)
        box.addView(bar, LinearLayout.LayoutParams(-1, -2))
        return box
    }

    /** "All size" as a slider in the toolbar: it applies when the finger lifts, then goes back to the middle. */
    private fun allSizeBar(): android.view.View {
        val label = TextView(this)
        label.text = "All size 100%"
        label.gravity = android.view.Gravity.CENTER
        label.setTextColor(Color.WHITE)
        val bar = android.widget.SeekBar(this)
        bar.max = 100
        bar.progress = 50
        bar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: android.widget.SeekBar, p: Int, fromUser: Boolean) { label.text = "All size ${p + 50}%" }
            override fun onStartTrackingTouch(b: android.widget.SeekBar) {}
            override fun onStopTrackingTouch(b: android.widget.SeekBar) {
                try {
                    val percent = b.progress + 50
                    val start = readyToSize()?.current
                    if (start != null && percent != 100) {
                        rememberSizes()
                        val keys = shapesOn().map { shapeSizeKey(it) } + start.visibleItems.filter { isLoose(it.key) }.map { looseScaleKey(it.key) }
                        for (k in keys) Prefs.setItemScale(this@EditorActivity, k, Math.round(Prefs.itemScale(this@EditorActivity, k) * percent / 100f).coerceIn(60, 180))
                        afterShapeChange("Size: $percent%")
                    }
                } catch (t: Throwable) { reportError(t) }
                b.progress = 50
            }
        })
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.addView(label)
        box.addView(bar, LinearLayout.LayoutParams(-1, -2))
        return box
    }

    /** Size of one item, or of everything when [key] is null. Percent of the sizes the slider started from. */
    private fun sizeSlider(key: String?) {
        val start = readyToSize()?.current ?: return
        val shape = key?.let { shapeNoOf(it) }
        if (key != null && shape == null) {
            // a single item: its box is resized, like the old Bigger / Smaller
            var last = 100
            askSlider("Size of this item", 50, 200, 100, "%") { v ->
                history?.let { it.apply(it.current.resize(key, Math.round(v * 100f / last))) }
                last = v
                draw()
            }
            return
        }
        val keys = if (shape != null) listOf(shapeSizeKey(shape))
        else shapesOn().map { shapeSizeKey(it) } + start.visibleItems.filter { isLoose(it.key) }.map { looseScaleKey(it.key) }
        val before = keys.associateWith { Prefs.itemScale(this, it) }
        var remembered = false
        askSlider(if (key == null) "Size of everything" else "Size of this shape", 50, 150, 100, "%") { v ->
            if (!remembered) { rememberSizes(); remembered = true }
            for ((k, now) in before) Prefs.setItemScale(this, k, Math.round(now * v / 100f).coerceIn(60, 180))
            afterShapeChange("Size: $v%")
        }
    }

    private fun spaceSlider() {
        val n = selected?.let { shapeNoOf(it) }
            ?: return Toast.makeText(this, "Tap a merged shape first", Toast.LENGTH_SHORT).show()
        if (Prefs.shapeAbs(this, n)) {
            // Free placement: stretch the places from where they were when the slider opened
            val start = Prefs.shapeParts(this, n).mapIndexed { i, k -> k to Prefs.itemPos(this, k, i) }
            askSlider("Spread of the parts", 50, 200, 100, "%") { v ->
                for ((k, p) in start) Prefs.setItemPos(this, k, Math.round(p.first * v / 100f), Math.round(p.second * v / 100f))
                afterShapeChange("Parts spread: $v%")
            }
        } else {
            askSlider("Space between parts", 0, 80, Prefs.shapeTidyGap(this, n), " dp") { v ->
                Prefs.setShapeTidyGap(this, n, v)
                afterShapeChange("Space between the parts: $v dp")
            }
        }
    }

    private fun widthSlider() {
        val key = selected ?: return Toast.makeText(this, "Tap an item first", Toast.LENGTH_SHORT).show()
        val me = history?.current?.item(key)
        if (me == null || key !in WIDTH_ITEMS) return Toast.makeText(this, "This item has no width setting: use Size", Toast.LENGTH_SHORT).show()
        askSlider("Width (press Save to keep it)", 24, stageW.toInt().coerceAtLeast(100), me.w.toInt(), " dp") { v ->
            val now = history?.current?.item(key)?.w
            if (now != null) widenBy(key, v - now)
        }
    }

    private fun grow(percent: Int) {
        val key = selected ?: return Toast.makeText(this, "Tap an item first", Toast.LENGTH_SHORT).show()
        // A merged shape draws its own size from its parts, so the box resize was read back and undone: + and - spread its parts instead
        if (shapeNoOf(key) != null) return spreadSelected(if (percent > 100) 4 else -4)
        history?.let { it.apply(it.current.resize(key, percent)) }
        draw()
    }

    private fun shapesOn(): List<Int> = (1..4).filter { Prefs.shapeOn(this, it) }

    /** The overall "Size" of merged shape n: the same value its Size - / + changes. */
    private fun shapeSizeKey(n: Int): String = if (n == 1) "w_merge" else "w_merge$n"

    private fun isLoose(key: String): Boolean =
        key != "refresh" && key != "updated" && key != "music" && shapeNoOf(key) == null

    private var sizing = false
    private var sizedLayout: com.example.notiftiles.v2.Layout? = null

    /** Sizes change the home screen at once: only while editing, and one tap at a time. */
    private fun readyToSize(): History? {
        if (!editing) { Toast.makeText(this, "Press Preview: edit first", Toast.LENGTH_SHORT).show(); return null }
        if (sizing) return null
        return history
    }

    private fun sizeStore() = getSharedPreferences("size_undo", MODE_PRIVATE)

    private fun sizeSteps(): org.json.JSONArray = org.json.JSONArray(sizeStore().getString("steps", "[]") ?: "[]")

    /** Keeps every value the All buttons can change (saved, so "Undo size" still works after the editor is closed). Last 10 steps. */
    private fun rememberSizes() {
        Prefs.savePreset(this, "Before size")
        val layout = history?.current ?: return
        val shapes = org.json.JSONArray()
        for (n in shapesOn()) shapes.put(org.json.JSONArray(listOf(n, Prefs.shapeIconSize(this, n), Prefs.shapeTidyGap(this, n))))
        val parts = org.json.JSONArray()
        for (k in shapesOn().flatMap { n -> listOf(shapeSizeKey(n)) + Prefs.shapeParts(this, n).map { partScaleKey(it) } } +
            layout.visibleItems.filter { isLoose(it.key) }.map { looseScaleKey(it.key) })
            parts.put(org.json.JSONArray(listOf(k, Prefs.itemScale(this, k), Prefs.itemW(this, k), Prefs.itemH(this, k))))
        val old = sizeSteps()
        val next = org.json.JSONArray()
        for (i in maxOf(0, old.length() - 9) until old.length()) next.put(old.get(i))
        next.put(org.json.JSONObject().put("layout", LayoutCodec.encode(layout)).put("shapes", shapes).put("parts", parts))
        sizeStore().edit().putString("steps", next.toString()).apply()
    }

    private fun undoSize() {
        if (sizing) return
        val steps = sizeSteps()
        if (steps.length() == 0) return Toast.makeText(this, "Nothing to undo", Toast.LENGTH_SHORT).show()
        val step = steps.getJSONObject(steps.length() - 1)
        val shapes = step.getJSONArray("shapes")
        for (i in 0 until shapes.length()) shapes.getJSONArray(i).let {
            Prefs.setShapeIconSize(this, it.getInt(0), it.getInt(1))
            Prefs.setShapeTidyGap(this, it.getInt(0), it.getInt(2))
        }
        val parts = step.getJSONArray("parts")
        for (i in 0 until parts.length()) parts.getJSONArray(i).let {
            Prefs.setItemScale(this, it.getString(0), it.getInt(1))
            Prefs.setItemW(this, it.getString(0), it.getInt(2))
            Prefs.setItemH(this, it.getString(0), it.getInt(3))
        }
        LayoutCodec.decode(step.getString("layout"))?.let { history?.apply(it); LayoutStore.save(this, it) }
        steps.remove(steps.length() - 1)
        sizeStore().edit().putString("steps", steps.toString()).apply()
        sizedLayout = null
        syncLeft = 0
        TilesWidget.rebuildAll(applicationContext)
        draw()
    }

    /** Everything one step bigger or smaller: what is inside every merged shape, and the loose items. */
    private fun scaleAll(percent: Int) {
        val h = readyToSize() ?: return
        // Each merged widget has its own limit (60 to 180): one already there stays, and everything else still changes
        val grow = percent > 100
        fun next(n: Int): Int {
            val now = Prefs.itemScale(this, shapeSizeKey(n))
            return if (grow) maxOf(now, minOf(now + 10, 180)) else minOf(now, maxOf(now - 10, 60))
        }
        val shapesChange = shapesOn().any { next(it) != Prefs.itemScale(this, shapeSizeKey(it)) }
        if (!shapesChange && h.current.visibleItems.none { isLoose(it.key) })
            return Toast.makeText(this, if (grow) "Already at the biggest size" else "Already at the smallest size", Toast.LENGTH_SHORT).show()
        rememberSizes()
        for (n in shapesOn()) Prefs.setItemScale(this, shapeSizeKey(n), next(n))
        // Growing: close up the gaps inside merged widgets first to make room; Neat then shares out what is left
        if (percent > 100) for (n in shapesOn()) Prefs.setShapeTidyGap(this, n, minOf(Prefs.shapeTidyGap(this, n), 4))
        var next = h.current
        for (i in h.current.visibleItems) if (isLoose(i.key)) {
            if (i.key in WIDTH_ITEMS) next = next.resize(i.key, percent)
            else {
                val k = looseScaleKey(i.key)
                val now = Prefs.itemScale(this, k)
                Prefs.setItemScale(this, k, if (grow) maxOf(now, minOf(now + 10, 180)) else minOf(now, maxOf(now - 10, 60)))
            }
        }
        tidyAfter(next)
    }

    /** One size for everything: every merged shape gets the same Size and icon size, and parts lose their own extra sizing. */
    /** "Same size" asks first which things to make the same; nothing changes until OK. */
    private fun askSameSizes() {
        val names = arrayOf("Fast-dial circles", "Shortcuts", "Mic, note, gear, pencil, refresh", "Text (clock, date, Where to?, Clear all...)", "Merged shapes (one size for all)")
        val on = BooleanArray(names.size)
        android.app.AlertDialog.Builder(this)
            .setTitle("Put which back to the same size?")
            .setMultiChoiceItems(names, on) { _, i, v -> on[i] = v }
            .setPositiveButton("OK") { _, _ -> if (on.any { it }) sameSizes(on) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** One visible letter or icon as drawn in the preview, in dp from the widget's corner. */
    private class Ink(val key: String, val shape: Int?, val left: Float, val top: Float, val right: Float, val bottom: Float)

    /** The one record Fit, Neat, Left and Same size all work from: the visible edges of everything, parts of rows included. */
    private fun measureInk(): List<Ink> {
        val h = history ?: return emptyList()
        val root = previewView?.takeIf { it.isLaidOut } ?: return emptyList()
        val rl = IntArray(2)
        root.getLocationOnScreen(rl)
        fun ink(key: String, shape: Int?, id: Int?): Ink? {
            val v = id?.takeIf { it > 0 }?.let { root.findViewById<View>(it) } ?: return null
            if (!v.isShown) return null
            val b = visibleBounds(v) ?: return null
            val at = IntArray(2)
            v.getLocationOnScreen(at)
            val x = (at[0] - rl[0]).toFloat()
            val y = (at[1] - rl[1]).toFloat()
            return Ink(key, shape, (x + b.left) / d, (y + b.top) / d, (x + b.right) / d, (y + b.bottom) / d)
        }
        val out = ArrayList<Ink>()
        for (item in h.current.items) {
            if (item.key == "music" || item.key == "updated") continue
            val n = shapeNoOf(item.key)
            if (n != null) {
                val parts = Prefs.shapeParts(this, n).mapNotNull { ink(it, n, TilesWidget.partId(it, n)) }
                if (parts.isNotEmpty()) out.addAll(parts) else ink(item.key, n, TilesWidget.shapeViewId(n))?.let { out.add(it) }
            } else if (item.visible) ink(item.key, null, viewIdOf(item.key))?.let { out.add(it) }
        }
        return out
    }

    /** Fit, Neat and Left: measure, say what will change, then move rows and their spacing and save. */
    private fun arrangeRows(mode: InkRows.Mode) {
        val h = history ?: return
        if (readyToSize() == null) return
        val inks = measureInk()
        if (inks.isEmpty()) return Toast.makeText(this, "Nothing could be measured", Toast.LENGTH_SHORT).show()
        val units = inks.groupBy { i -> i.shape?.let { n -> h.current.items.first { shapeNoOf(it.key) == n }.key } ?: i.key }.map { (key, list) ->
            val left = list.minOf { it.left }
            val right = list.maxOf { it.right }
            val middle = (list.minOf { it.top } + list.maxOf { it.bottom }) / 2f
            val n = shapeNoOf(key)
            val top = list.minOf { it.top }
            val bottom = list.maxOf { it.bottom }
            // alpha215: a shape moves as one block, so the spacing set by hand inside it is never changed
            InkRows.Unit(key, left, right, middle, top = top, bottom = bottom)
        }
        val width = minOf(stageW, resources.displayMetrics.widthPixels / d)
        val moves = InkRows.arrange(units, width, InkRows.side(units, width), mode)
        val changes = moves.mapNotNull { m ->
            val u = units.first { it.key == m.key }
            val shift = m.left - u.left
            val inside = m.shifts.filter { it.value != Prefs.itemOffX(this, it.key) }
            if (m.gap == u.gap && kotlin.math.abs(shift) < 1f && kotlin.math.abs(m.down) < 1f && inside.isEmpty()) null
            else Names.of(u.key, arabic) + ": now " + u.left.toInt() + " to " + u.right.toInt() +
                (if (m.gap != u.gap) ", space " + u.gap + " → " + m.gap else "") +
                (if (kotlin.math.abs(shift) >= 1f) ", moves " + kotlin.math.abs(shift).toInt() + (if (shift > 0) " right" else " left") else "") +
                (if (kotlin.math.abs(m.down) >= 1f) ", moves " + kotlin.math.abs(m.down).toInt() + (if (m.down > 0) " down" else " up") else "") +
                inside.entries.joinToString("") { "\n   " + Names.of(it.key, arabic) + ": shift " + Prefs.itemOffX(this, it.key) + " → " + it.value }
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Measured " + inks.size + " items, screen " + width.toInt())
            .setMessage(if (changes.isEmpty()) "Nothing needs to move." else changes.joinToString("\n"))
            .setPositiveButton("Apply") { _, _ ->
                var next = h.current
                for (m in moves) {
                    val u = units.first { it.key == m.key }
                    val item = next.item(m.key) ?: continue
                    val n = shapeNoOf(m.key)
                    var from = u.left
                    if (n != null && m.gap != u.gap) {
                        Prefs.setShapeTidyGap(this, n, m.gap)
                        // the first part of an outer shape carries half the space before it, so it moves with the space
                        if (n != 1) from += (m.gap - u.gap) / 2f
                    }
                    for ((key, x) in m.shifts) Prefs.setItemOff(this, key, x, Prefs.itemOffY(this, key))
                    next = next.replacing(m.key, item.copy(x = item.x + (m.left - from) / fitScale, y = item.y + m.down / fitScale))
                }
                if (next != h.current) h.apply(next)
                save(true)
                draw()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Same size from the same record: smaller circles and buttons grow to the middle one; nothing shrinks. */
    private fun sameMeasured() {
        if (readyToSize() == null) return
        class Sized(val name: String, val group: Int, val scaleKey: String, val size: Float)
        val seen = measureInk().mapNotNull { i ->
            val group = sizeGroup(i.key).let { if (it == 1) 0 else it }
            if (group == 3) return@mapNotNull null
            val scaleKey = if (i.shape != null) partScaleKey(i.key) else looseScaleKey(i.key)
            Sized(Names.of(i.key, arabic), group, scaleKey, maxOf(i.right - i.left, i.bottom - i.top))
        }
        val changes = ArrayList<Pair<String, Int>>()
        val lines = ArrayList<String>()
        for ((_, group) in seen.groupBy { it.group }) {
            val middle = group.map { it.size }.sorted()[group.size / 2]
            for (c in group) {
                if (c.size <= 0f || c.size >= middle) continue
                val old = Prefs.itemScale(this, c.scaleKey)
                val wanted = Math.round(old * middle / c.size)
                if (wanted <= old) continue
                changes.add(c.scaleKey to wanted)
                lines.add(c.name + ": " + old + "% → " + wanted + "%")
            }
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Same size")
            .setMessage(if (lines.isEmpty()) "Icons already match. Text sizes are left as you set them." else lines.joinToString("\n") + "\n\nTap Neat afterwards.")
            .setPositiveButton("Apply") { _, _ ->
                rememberSizes()
                for ((key, value) in changes) Prefs.setItemScale(this, key, value)
                TilesWidget.rebuildAll(applicationContext)
                draw()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun sizeGroup(k: String): Int = when {
        k.length == 2 && k[0] == 'd' && k[1].isDigit() -> 0
        k.length == 2 && k[0] == 'q' && k[1].isDigit() -> 1
        k.removePrefix("w_") in setOf("mic", "note", "gear", "edit", "refresh") -> 2
        else -> 3
    }

    private fun sameSizes(on: BooleanArray) {
        val h = readyToSize() ?: return
        rememberSizes()
        val shapes = shapesOn()
        if (on[4] && shapes.isNotEmpty()) {
            val size = shapes.map { Prefs.itemScale(this, shapeSizeKey(it)) }.sorted()[shapes.size / 2]
            val icon = shapes.map { Prefs.shapeIconSize(this, it) }.sorted()[shapes.size / 2]
            for (n in shapes) {
                Prefs.setItemScale(this, shapeSizeKey(n), size)
                Prefs.setShapeIconSize(this, n, icon)
            }
        }
        // Icons: each group gets the middle size of what is drawn now (the longer side, so a flat letter is not blown up)
        val root = previewView
        fun drawnSize(id: Int?): Float? {
            val v = id?.takeIf { it != -1 }?.let { root?.findViewById<View>(it) } ?: return null
            val b = visibleBounds(v) ?: return null
            return maxOf(b.width(), b.height()) / d
        }
        class Icon(val group: Int, val scaleKey: String, val size: Float)
        val icons = ArrayList<Icon>()
        for (n in shapes) for (k in Prefs.shapeParts(this, n)) {
            val g = sizeGroup(k)
            if (!on[g]) continue
            val size = if (g < 3) drawnSize(TilesWidget.partId(k, n)) else null
            if (size != null) icons.add(Icon(g, partScaleKey(k), size))
            else if (g == 3) partScaleKey(k).let { // text keeps its own sizes: back to 100 %
                Prefs.setItemScale(this, it, 100)
                Prefs.setItemW(this, it, 100)
                Prefs.setItemH(this, it, 100)
            }
        }
        for (i in h.current.visibleItems) {
            val g = sizeGroup(i.key)
            if (!isLoose(i.key) || i.key in WIDTH_ITEMS || !on[g]) continue
            val size = if (g < 3) drawnSize(viewIdOf(i.key)) else null
            if (size != null) icons.add(Icon(g, looseScaleKey(i.key), size))
            else if (g == 3) Prefs.setItemScale(this, looseScaleKey(i.key), 100)
        }
        for ((_, group) in icons.groupBy { it.group }) {
            val want = group.map { it.size }.sorted()[group.size / 2]
            for (c in group) Prefs.setItemScale(this, c.scaleKey, Math.round(Prefs.itemScale(this, c.scaleKey) * want / c.size).coerceIn(60, 180))
        }
        tidyAfter(h.current)
    }

    /**
     * Copies the look and layout settings for the virtual-phone test. Only numbers and on/off values, plus the text of
     * layout and merged-shape settings, so names, notes and messages are left out.
     */
    private fun exportLayout() {
        fun esc(t: String) = android.text.TextUtils.htmlEncode(t)
        val out = StringBuilder()
        val files = java.io.File(applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty()
        for (file in files.filter { it.name.endsWith(".xml") }) {
            val rows = StringBuilder()
            for ((key, v) in getSharedPreferences(file.name.removeSuffix(".xml"), MODE_PRIVATE).all) {
                if (key.any { it == '.' || it == '|' || it == ':' }) continue
                val name = esc(key)
                val layoutText = key == "layout" || key.startsWith("shape") || key.startsWith("merge")
                when {
                    v is Int -> rows.append("<int name=\"$name\" value=\"$v\" />\n")
                    v is Boolean -> rows.append("<boolean name=\"$name\" value=\"$v\" />\n")
                    v is Float -> rows.append("<float name=\"$name\" value=\"$v\" />\n")
                    v is String && layoutText -> rows.append("<string name=\"$name\">${esc(v)}</string>\n")
                }
            }
            if (rows.isNotEmpty()) out.append("=== ${file.name}\n<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n$rows</map>\n")
        }
        val clip = getSystemService(android.content.ClipboardManager::class.java)
        clip.setPrimaryClip(android.content.ClipData.newPlainText("layout", out.toString()))
        Toast.makeText(this, "Layout copied (${out.length} characters)", Toast.LENGTH_LONG).show()
    }

    /** The size setting of an item that sits on its own (layout key to the name shape parts use). */
    private fun looseScaleKey(key: String): String = partScaleKey(
        if (key == "maps") "w_where" else if (key in setOf("mic", "note", "clear", "edit", "gear")) "w_$key" else key)

    private fun partScaleKey(k: String): String = PanelEdit.scaleKeyOf(k) ?: k

    private fun tidyAfter(next: com.example.notiftiles.v2.Layout) {
        val h = history ?: return
        if (next != h.current) h.apply(next)
        syncLeft = 2
        TilesWidget.rebuildAll(applicationContext)
        draw()
        // The new sizes show on the home screen at once, so the new spaces and alignment are saved with them
        LayoutStore.save(this, next)
        Prefs.setFreeOn(this, true)
        TilesWidget.rebuildAll(applicationContext)
        shapePasses = 0
        sizing = true
        afterLaid { neatNow(true, true) }
        board.postDelayed({
            sizing = false
            sizedLayout = history?.current
        }, 1200)
    }

    private fun shapeNoOf(key: String): Int? = when (key) {
        "merge" -> 1
        "merge2" -> 2
        "merge3" -> 3
        "merge4" -> 4
        else -> null
    }

    private fun shapeIsHoriz(n: Int): Boolean = if (n == 1) Prefs.mergeHoriz(this) else Prefs.shapeHoriz(this, n)

    private fun shapePartCount(n: Int): Int = Prefs.shapeParts(this, n).count { TilesWidget.extraShown(this, it) }.coerceAtLeast(1)

    /** Spread (or tighten) the parts of the selected merged shape: more or less space between them. */
    private fun spreadSelected(delta: Int) {
        val n = selected?.let { shapeNoOf(it) }
            ?: return Toast.makeText(this, "Tap a merged shape first", Toast.LENGTH_SHORT).show()
        if (Prefs.shapeAbs(this, n)) {
            // Free placement: every part has its own place, so the places are stretched or squeezed
            val f = if (delta > 0) 1.1f else 1f / 1.1f
            scalePlaces(n, f, f)
            afterShapeChange("Parts spread out")
            return
        }
        val next = (Prefs.shapeTidyGap(this, n) + delta).coerceIn(0, 80)
        Prefs.setShapeTidyGap(this, n, next)
        afterShapeChange("Space between the parts: $next dp")
    }

    private fun scalePlaces(n: Int, fx: Float, fy: Float) {
        for ((i, k) in Prefs.shapeParts(this, n).withIndex()) {
            val p = Prefs.itemPos(this, k, i)
            Prefs.setItemPos(this, k, Math.round(p.first * fx), Math.round(p.second * fy))
        }
    }

    /** The shape got bigger or smaller: its box is read back from the drawn preview, then drawn again. */
    private fun afterShapeChange(message: String) {
        syncLeft = 2
        TilesWidget.rebuildAll(applicationContext)
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        draw()
    }

    /** A handle on the corner of the selected merged shape: drag it to make the shape bigger, and the parts spread out with it. */
    private fun addExpandHandle(stage: FrameLayout) {
        val key = selected ?: return
        val n = shapeNoOf(key)
        // Items whose width is a setting of its own (the home screen uses the saved width): a handle on the right edge stretches them
        if (n == null && key !in WIDTH_ITEMS) return
        val target = targets.firstOrNull { it.first == key }?.second ?: return
        stage.post {
            try {
                if (stage.parent == null || !target.isShown || target.width <= 0 || target.height <= 0) return@post
                val sl = IntArray(2)
                val tl = IntArray(2)
                stage.getLocationOnScreen(sl)
                target.getLocationOnScreen(tl)
                val size = (32 * d).toInt()
                val handle = TextView(this)
                handle.text = "\u2194"
                handle.gravity = android.view.Gravity.CENTER
                handle.textSize = 18f
                handle.setTextColor(Color.WHITE)
                handle.setBackgroundColor(Prefs.accent(this))
                val lp = FrameLayout.LayoutParams(size, size)
                lp.leftMargin = (tl[0] - sl[0] + target.width - size / 2).coerceIn(0, maxOf(0, (stageW * d).toInt() - size))
                lp.topMargin = (tl[1] - sl[1] + (if (n == null) target.height / 2 else target.height) - size / 2).coerceAtLeast(0)
                var downX = 0f
                var downY = 0f
                handle.setOnTouchListener { v, e ->
                    try {
                        when (e.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                downX = e.rawX
                                downY = e.rawY
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                            }
                            MotionEvent.ACTION_MOVE -> {
                                v.translationX = e.rawX - downX
                                v.translationY = if (n == null) 0f else e.rawY - downY
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                v.translationX = 0f
                                v.translationY = 0f
                                if (e.actionMasked == MotionEvent.ACTION_UP) {
                                    if (n != null) expandShape(n, target.width / d, target.height / d, (e.rawX - downX) / d, (e.rawY - downY) / d)
                                    else widenBy(key, (e.rawX - downX) / d / fitScale)
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        reportError(t)
                    }
                    true
                }
                stage.addView(handle, lp)
            } catch (t: Throwable) {
                reportError(t)
            }
        }
    }

    /** Items the home screen draws at their saved width (see TilesWidget sizedItems): width can be stretched without changing the height. */
    private val WIDTH_ITEMS = setOf("music", "maps", "title", "count", "bell")

    /** Stretch (or shrink) the width of an item by [dx] dp; height and content size stay. */
    private fun widenBy(key: String, dx: Float) {
        val h = history ?: return
        val me = h.current.item(key) ?: return
        if (kotlin.math.abs(dx) < 1f) return
        h.apply(h.current.withWidth(key, me.w + dx))
        draw()
        Toast.makeText(this, "Width: " + (h.current.item(key)?.w ?: me.w).toInt() + " dp. Press Save to keep it", Toast.LENGTH_SHORT).show()
    }

    /** Menu: wider / narrower by a tenth of the widget width (the selected item must be one that can stretch). */
    private fun widenSelected(sign: Int) {
        val key = selected ?: return Toast.makeText(this, "Tap an item first", Toast.LENGTH_SHORT).show()
        if (key !in WIDTH_ITEMS) return Toast.makeText(this, "This item cannot be stretched in width: use Bigger/Smaller", Toast.LENGTH_SHORT).show()
        widenBy(key, sign * stageW / 10f)
    }

    /** The handle was dragged by [dx], [dy] dp: the shape grows by that much and its parts take the extra room as space between them. */
    private fun expandShape(n: Int, w: Float, h: Float, dx: Float, dy: Float) {
        if (kotlin.math.abs(dx) < 2f && kotlin.math.abs(dy) < 2f) return
        if (Prefs.shapeAbs(this, n)) {
            scalePlaces(n, ((w + dx) / maxOf(w, 1f)).coerceIn(0.3f, 3f), ((h + dy) / maxOf(h, 1f)).coerceIn(0.3f, 3f))
            afterShapeChange("Parts spread out")
            return
        }
        // Side by side: the width is shared between the parts; one under the other: the height is
        val per = (if (shapeIsHoriz(n)) dx else dy) / shapePartCount(n)
        val now = Prefs.shapeTidyGap(this, n)
        val next = (now + Math.round(per)).coerceIn(0, 80)
        if (next == now) return
        Prefs.setShapeTidyGap(this, n, next)
        afterShapeChange("Space between the parts: $next dp")
    }

    /** Widget width in dp as the widget reads it (0 when unknown); also finds the widget id. */
    private fun widgetWidthRaw(): Float = try {
        val mgr = android.appwidget.AppWidgetManager.getInstance(this)
        widgetId = mgr.getAppWidgetIds(android.content.ComponentName(this, TilesWidget::class.java)).firstOrNull() ?: 0
        if (widgetId == 0) 0f else {
            val reported = mgr.getAppWidgetOptions(widgetId).getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
            // The launcher reports less than the widget really is (items sat 30 dp past the reported width and still showed). The real
            // width is kept as a setting: first the screen width, and Arrange > Widget width changes it.
            val real = Prefs.widgetRealW(this)
            if (real > 0f) real else maxOf(reported, resources.displayMetrics.widthPixels / d).also { Prefs.setWidgetRealW(this, it) }
        }
    } catch (e: Throwable) {
        0f
    }

    /**
     * The real widget (the same RemoteViews the home screen gets), built from [layout], or from the saved home screen
     * when [layout] is null. The preview is set only while it is built, so nothing unsaved reaches the home screen.
     */
    private fun buildPreview(stage: FrameLayout, layout: Layout?): View? = try {
        PrefsBridge.preview = layout
        // Draw every part, even those set to "only when there are messages", so each one can be placed (as the old Move did)
        TilesWidget.ignoreHideEmpty = true
        TilesWidget.moveWidthDp = if (widgetW > 0f) widgetW else 0f
        val view = TilesWidget.build(this, widgetId).apply(this, stage)
        view.isClickable = false
        view
    } catch (e: Throwable) {
        null
    } finally {
        PrefsBridge.preview = null
        TilesWidget.ignoreHideEmpty = false
        TilesWidget.moveWidthDp = 0f
    }

    private fun addPreview(stage: FrameLayout, layout: Layout?): Boolean {
        val view = buildPreview(stage, layout) ?: return false
        stage.addView(view, 0, FrameLayout.LayoutParams(-1, -1)) // under the grid and the touch layer
        previewView = view
        return true
    }

    private fun modeLabel(): String = if (editing) "Preview: edit" else "Preview: home"

    /** The widget view id of an item, as the widget draws it (merged shapes are the shape's own view). */
    private fun viewIdOf(key: String): Int? = when {
        key == "merge" -> TilesWidget.shapeViewId(1)
        key.startsWith("merge") -> key.removePrefix("merge").toIntOrNull()?.let { TilesWidget.shapeViewId(it) }
        else -> TilesWidget.FREE_VIEW[key]
    }

    /** Finds the rendered view of every item on show in the preview. */
    private fun collectTargets(current: Layout) {
        targets.clear()
        val root = previewView ?: return
        for (item in current.items) {
            val id = viewIdOf(item.key) ?: continue
            root.findViewById<View>(id)?.let { targets.add(item.key to it) }
        }
    }

    /** The smallest rendered item under the finger (so an icon inside a shape is found before the shape). */
    private fun targetAt(rawX: Float, rawY: Float): Pair<String, View>? {
        var best: Pair<String, View>? = null
        var bestArea = Long.MAX_VALUE
        val loc = IntArray(2)
        for (t in targets) {
            val v = t.second
            if (!v.isShown || v.width <= 0 || v.height <= 0) continue
            v.getLocationOnScreen(loc)
            if (rawX >= loc[0] && rawX <= loc[0] + v.width && rawY >= loc[1] && rawY <= loc[1] + v.height) {
                val area = v.width.toLong() * v.height
                if (area < bestArea) { bestArea = area; best = t }
            }
        }
        return best
    }

    /** Waits until the drawn home screen has been laid out, then reads the places from it. */
    private fun measureWhenLaid(root: View) {
        if (root.isLaidOut && root.width > 0 && root.height > 0) {
            startFromHome(root)
            return
        }
        root.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                if (root.width <= 0 || root.height <= 0) return
                root.viewTreeObserver.removeOnGlobalLayoutListener(this)
                startFromHome(root)
            }
        })
    }

    private fun startFromHome(root: View) {
        val measured = try { measureHome(root) } catch (t: Throwable) { reportError(t); null }
        startFrom(measured ?: PrefsBridge.rows(this), measured != null)
    }

    private fun startFrom(start: Layout, fromHome: Boolean) {
        if (start.items.isEmpty()) {
            Toast.makeText(this, "No widget items to edit", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        // The places read from the home screen are real dp at this widget width, so they are not stretched
        if (fromHome) Prefs.setFreeRefW(this, if (widgetW > 0f) widgetW else 0f)
        history = History(start)
        draw()
        neatSoon(true)
        if (requestedPending) {
            requestedPending = false
            runRequested()
        }
    }

    /** The place and size of every item on show, in dp from the top-left of the drawn widget (the old Move's measureAll). */
    private fun measureHome(root: View): Layout? {
        val rl = IntArray(2)
        root.getLocationOnScreen(rl)
        val loc = IntArray(2)
        val items = ArrayList<Item>()
        for (key in Prefs.FREE_KEYS) {
            val id = viewIdOf(key) ?: continue
            val v = root.findViewById<View>(id) ?: continue
            if (v.visibility == View.GONE || v.width <= 0 || v.height <= 0) continue
            v.getLocationOnScreen(loc)
            items.add(Item(key, (loc[0] - rl[0]) / d, (loc[1] - rl[1]) / d, v.width / d, v.height / d, true))
        }
        // Where the message tiles start now
        root.findViewById<View>(R.id.gridwrap)?.let { g ->
            g.getLocationOnScreen(loc)
            Prefs.setFreeGridTop(this, ((loc[1] - rl[1]) / d).coerceAtLeast(0f))
        }
        return if (items.isEmpty()) null else Layout(stageW, items)
    }

    private fun draw() {
        val current = history?.current
        layout = current
        board.removeAllViews()
        // The widget is laid out at its own width and scale, so the stage is that size and the touch layer uses the same numbers
        val curW = widgetWidthRaw()
        widgetW = curW
        stageW = if (curW > 0f) curW else 320f
        fitScale = Prefs.freeScaleFor(this, curW)
        val stage = FrameLayout(this)
        board.addView(stage, FrameLayout.LayoutParams((stageW * d).toInt(), -1))
        if (current == null) {
            // First open on the rows layout: draw the home screen as it is, then read where each item sits
            targets.clear()
            if (addPreview(stage, null)) {
                stage.addView(GridView(), FrameLayout.LayoutParams(-1, -1))
                previewView?.let { measureWhenLaid(it) }
            } else {
                startFrom(PrefsBridge.rows(this), false)
            }
            return
        }
        addPreview(stage, if (editing) current else null)
        stage.addView(GridView(), FrameLayout.LayoutParams(-1, -1))
        if (current.visibleItems.isEmpty()) {
            val empty = TextView(this)
            empty.text = "Nothing to edit yet. Open Options and choose Reset widget arrangement to pick a layout."
            empty.setTextColor(itemText())
            empty.setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), 0)
            board.addView(empty)
        }
        // In the home preview nothing can be dragged until the edit preview is back
        if (editing) {
            collectTargets(current)
            addTouchLayer(stage)
            addExpandHandle(stage)
        } else {
            targets.clear()
        }
        addMessagesBar()
        findViewById<View>(android.R.id.content)?.rootView?.findViewWithTag<TextView>("status")?.text = statusText()
        if (editing) previewView?.post { syncShapeSizes() }
    }

    /**
     * A merged shape's box in the layout must be its real drawn size: an estimate (112 x 48) made a shape block the
     * space around it (so it could not be put beside other items) and cut off the parts that did not fit. The real size
     * is read back from the preview and stored without an undo step; the preview is drawn again once if it changed.
     */
    private fun syncShapeSizes() {
        val h = history ?: return
        if (syncLeft <= 0) return
        syncLeft--
        var changed = false
        var next = h.current
        for ((key, view) in targets) {
            if (!key.startsWith("merge") || !view.isShown || view.width <= 0 || view.height <= 0) continue
            val item = next.item(key) ?: continue
            val w = view.width / d
            val ht = view.height / d
            if (kotlin.math.abs(item.w - w) > 2f || kotlin.math.abs(item.h - ht) > 2f) {
                next = next.replacing(key, item.copy(w = w, h = ht))
                changed = true
            }
        }
        // An item that is marked visible in the layout but is not drawn (switched off, empty ...) must not hold the messages down:
        // the messages start under the lowest visible item, so a hidden one far down left a wide empty band.
        val keep = setOf("refresh", "updated", "music", "count", "bell")
        val shown = targets.filter { it.second.isShown }.map { it.first }.toSet()
        val ghosts = next.items.filter { it.visible && it.key !in keep && it.key !in shown }
        if (ghosts.isNotEmpty()) {
            for (g in ghosts) next = next.replacing(g.key, g.copy(visible = false))
            h.replaceCurrent(next)
            findViewById<View>(android.R.id.content)?.rootView?.findViewWithTag<TextView>("status")?.text = statusText()
        }
        if (changed) {
            h.replaceCurrent(next)
            draw()
        }
    }

    /**
     * One transparent layer over the preview takes the touch. A touch on a rendered item drags that item: the real view
     * moves with the finger, and the layout changes when it is let go. A tap (no drag) opens the item's look.
     */
    private fun addTouchLayer(stage: FrameLayout) {
        val layer = View(this)
        var key: String? = null
        var view: View? = null
        var downX = 0f
        var downY = 0f
        var startLx = 0f
        var startLy = 0f
        var moving = false
        val slop = 8 * d
        layer.setOnTouchListener { _, e ->
            try {
                if (moveOne) return@setOnTouchListener dragPart(e)
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val hit = targetAt(e.rawX, e.rawY)
                        if (hit == null) {
                            key = null
                            view = null
                            return@setOnTouchListener false
                        }
                        key = hit.first
                        view = hit.second
                        selected = hit.first
                        downX = e.rawX
                        downY = e.rawY
                        moving = false
                        val item = history?.current?.item(hit.first)
                        // The widget draws an item at its saved place plus its Shift slider, so the drag starts from where it is drawn
                        val shift = TilesWidget.nudgeOf(this@EditorActivity, hit.first)
                        startLx = (item?.x ?: 0f) + shift.first / fitScale
                        startLy = (item?.y ?: 0f) + shift.second
                        layer.parent?.requestDisallowInterceptTouchEvent(true)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val k = key ?: return@setOnTouchListener false
                        val v = view ?: return@setOnTouchListener false
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (!moving && (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop)) {
                            moving = true
                            v.elevation = 6 * d
                            v.alpha = 0.85f
                        }
                        if (moving) {
                            v.translationX = dx
                            v.translationY = dy
                            showPos(k, startLx + dx / d / fitScale, startLy + dy / d)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val k = key
                        val v = view
                        key = null
                        view = null
                        if (k == null || v == null) return@setOnTouchListener false
                        v.elevation = 0f
                        v.alpha = 1f
                        v.translationX = 0f
                        v.translationY = 0f
                        val dx = e.rawX - downX
                        val dy = e.rawY - downY
                        if (moving && e.actionMasked == MotionEvent.ACTION_UP) {
                            // The drop changes the layout; the home screen changes only on Save or Use
                            syncLeft = 2
                            // The dropped place already includes the Shift, so it is set back to 0 (else it is added again on every draw)
                            TilesWidget.clearNudge(this@EditorActivity, k)
                            history?.let { it.apply(it.current.snappedMove(k, startLx + dx / d / fitScale, startLy + dy / d, reach = Prefs.freeGap(this@EditorActivity).toFloat())) }
                            draw()
                        } else if (!moving && e.actionMasked == MotionEvent.ACTION_UP) {
                            openLook(k)
                        } else {
                            draw()
                        }
                        true
                    }
                    else -> true
                }
            } catch (t: Throwable) {
                reportError(t)
                true
            }
        }
        stage.addView(layer, FrameLayout.LayoutParams(-1, -1))
    }

    /** The widget's own background and text colours, so the editor looks like the widget and panel. */
    private fun itemText(): Int {
        val v = Prefs.textColorEff(this)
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

    /** Shows what went wrong on screen instead of closing the editor, so the cause can be read and reported. */
    private fun reportError(t: Throwable) {
        val where = t.stackTrace.take(3).joinToString(" < ") { (it.fileName ?: "?") + ":" + it.lineNumber }
        val text = "Error: " + t.javaClass.simpleName + ": " + (t.message ?: "") + " at " + where
        findViewById<View>(android.R.id.content)?.rootView?.findViewWithTag<TextView>("status")?.text = text
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    /** Reuses the existing per-item dialog (show/hide, size, colour, emoji, animation). */
    private fun openLook(key: String) {
        val n = shapeNoOf(key) ?: return openSheet(key)
        // A merged shape: first pick the whole shape or one item in it, to change that one alone
        val parts = Prefs.shapeParts(this, n).filter { TilesWidget.extraShown(this, it) }
            .map { if (it == "w_where") "maps" else it.removePrefix("w_") }
        val names = listOf("The whole shape") + parts.map { PanelEdit.labelOf(it) }
        android.app.AlertDialog.Builder(this)
            .setTitle("Change what?")
            .setItems(names.toTypedArray()) { _, i -> openSheet(if (i == 0) key else parts[i - 1]) }
            .show()
    }

    private fun openSheet(key: String) {
        // alpha206: the count and the bell also offer their spacing here
        if (key.removePrefix("w_") != "count" && key.removePrefix("w_") != "bell") return openWidgetSheet(key)
        android.app.AlertDialog.Builder(this)
            .setItems(arrayOf("Space between count and bell", "Look")) { _, which ->
                if (which == 1) openWidgetSheet(key)
                else askSlider("Space between count and bell", 0, 20, Prefs.bellGap(this), "") { v ->
                    Prefs.setBellGap(this, v)
                    TilesWidget.rebuildAll(applicationContext)
                    draw()
                }
            }
            .show()
    }

    private fun openWidgetSheet(key: String) {
        PanelEdit.openWidget(this, key, { draw() }) {
            TilesWidget.refresh(this)
            draw()
            neatSoon(false)
        }
    }

    /** Reload the layout the widget is now using (after a saved layout is loaded or the layout is reset). */
    private fun reloadFromPrefs() {
        history = startHistory()
        draw()
        if (OptionsSheet.needFix && editing) {
            OptionsSheet.needFix = false
            afterLaid { neatNow(false, true) }
        } else neatSoon(true)
    }

    /** The layout to start from when free layout is on; null means "read the places from the home screen first". */
    private fun startHistory(): History? =
        if (Prefs.freeOn(this)) PrefsBridge.load(this).takeIf { it.items.isNotEmpty() }?.let { History(it) } else null

    /** Separate overlaps, then pack every row from one shared left edge. */
    private fun fixAll() {
        val gap = Prefs.freeGap(this).toFloat()
        onDrawnNow { it.separated().tidyRows(spaceEvenly = false, gap = gap, startX = 0f) }
    }

    /** A layout tool run on what is drawn on the preview now (saved boxes only when nothing can be measured). */
    private fun onDrawnNow(op: (com.example.notiftiles.v2.Layout) -> com.example.notiftiles.v2.Layout) {
        val h = history ?: return
        val insets = previewView?.takeIf { it.isLaidOut }
            ?.let { readInsets(it, h.current.visibleItems.map { i -> i.key }) } ?: emptyMap()
        h.apply(h.current.onDrawn(insets, op))
    }

    /** Actions asked for by other screens and the voice helper, with the extras the old Move screen took. */
    private fun runRequested() {
        val i = intent ?: return
        val h = history ?: return
        when {
            i.getIntExtra("tidy_mode", -1) >= 0 -> {
                h.apply(when (i.getIntExtra("tidy_mode", 0)) {
                    0 -> h.current.alignRows()
                    1 -> h.current.tidyRows(spaceEvenly = true, minGap = Prefs.freeGap(this).toFloat())
                    2 -> h.current.tidyRows(spaceEvenly = false, gap = Prefs.freeGap(this).toFloat())
                    else -> h.current.separated().tidyRows(spaceEvenly = true, minGap = Prefs.freeGap(this).toFloat())
                })
            }
            i.getBooleanExtra("neat_all", false) -> neatNow(true)
            i.getBooleanExtra("fix_all", false) -> fixAll()
        }
        draw()
        if (i.getBooleanExtra("auto_tidy", false)) {
            save(false)
            finish()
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
        // Where the messages really start: under the lowest visible item plus the chosen gap (or the saved line when that is off)
        fun lowest(): Float = history?.current?.visibleItems?.filter { it.key != "refresh" && it.key != "updated" }?.maxOfOrNull { it.bottom } ?: 0f
        // drawn just above the first tile (the bar is 16 dp high), so it does not cover the tile's top
        bar.y = ((if (Prefs.messagesAuto(this) && lowest() > 0f) lowest() + Prefs.freeGridGap(this) else Prefs.freeGridTop(this)) - 16f).coerceAtLeast(0f) * d
        var dy = 0f
        bar.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> dy = v.y - e.rawY
                MotionEvent.ACTION_MOVE -> v.y = (e.rawY + dy).coerceAtLeast(0f)
                MotionEvent.ACTION_UP -> {
                    Prefs.setFreeGridTop(this, v.y / d + 16f)
                    if (Prefs.messagesAuto(this) && lowest() > 0f) Prefs.setFreeGridGap(this, (v.y / d + 16f - lowest()).coerceAtLeast(0f))
                    TilesWidget.rebuildAll(applicationContext)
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
    /**
     * A shape with free placement can hold empty space on its left or top (its parts sit at their own places inside it), so
     * the shape cannot be moved to the edge. Trim moves the parts so the first one touches the shape's edge and moves the
     * shape by the same amount: nothing changes on screen, and the shape can then go all the way to the left or the top.
     * The part places are saved at once; the layout itself with Save or Use.
     */
    private fun trimShapes() {
        val h = history ?: return
        var layout = h.current
        var trimmed = 0
        for (n in 1..4) {
            if (!Prefs.shapeOn(this, n) || !Prefs.shapeAbs(this, n)) continue
            val key = if (n == 1) "merge" else "merge$n"
            val item = layout.item(key) ?: continue
            val parts = Prefs.shapeParts(this, n)
            val places = parts.withIndex().associate { (i, k) -> k to Prefs.itemPos(this, k, i) }
            val on = parts.filter { TilesWidget.extraShown(this, it) }
            if (on.isEmpty()) continue
            val mx = on.minOf { places.getValue(it).first }
            val my = on.minOf { places.getValue(it).second }
            if (mx <= 0 && my <= 0) continue
            for ((k, p) in places) Prefs.setItemPos(this, k, maxOf(0, p.first - mx), maxOf(0, p.second - my))
            layout = layout.replacing(key, item.copy(x = item.x + mx / fitScale, y = item.y + my))
            trimmed++
        }
        if (trimmed > 0) {
            h.apply(layout)
            draw()
        }
        Toast.makeText(this, if (trimmed > 0) "Trimmed $trimmed shape(s). Save or Use to keep it" else "Nothing to trim", Toast.LENGTH_SHORT).show()
    }

    // ---- Smart layouts: measure everything, draw several choices, pick one ----

    private class Choice(val name: String, val layout: com.example.notiftiles.v2.Layout, val scales: Map<String, Int>, val picture: android.graphics.Bitmap)

    /** The widget drawn off screen at its own width, so it can be measured and turned into a picture. */
    private fun drawOff(layout: com.example.notiftiles.v2.Layout): View? {
        val view = buildPreview(FrameLayout(this), layout) ?: return null
        val w = (stageW * d).toInt()
        val h = (600 * d).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        return view
    }

    /** Visible height in dp each item should have; 0 = it keeps its size. Fixed numbers, so picking twice does not grow it. */
    private fun targetHeight(key: String, icon: Float, clock: Float): Float = when {
        key == "clock" -> clock
        key in setOf("maps", "date", "weather", "clear", "count", "bell", "title") -> 0f
        key == "refresh" -> 0f
        sizeGroup(key) == 0 -> icon * 0.8f // fast-dial letters
        else -> icon
    }

    /** The order of each design: T = time and date, P = people and apps, A = tools, W = map and refresh, M = music. */
    private fun rowsFor(order: String, keys: List<String>): List<List<String>> {
        val time = listOf("clock", "date", "weather").filter { it in keys }
        val people = keys.filter { sizeGroup(it) == 0 }.sorted() + keys.filter { sizeGroup(it) == 1 }.sorted()
        val where = listOf("maps", "refresh").filter { it in keys }
        val music = keys.filter { it == "music" }
        val first = listOf("mic", "note").filter { it in keys }
        val last = listOf("gear", "edit", "clear", "count", "bell").filter { it in keys }
        val mine = sizeStore().getString("tool_order", "")!!.split(",")
        val tools = (first + (keys - time.toSet() - people.toSet() - where.toSet() - music.toSet() - first.toSet() - last.toSet()) + last)
            .sortedBy { k -> mine.indexOf(k).let { if (it < 0) mine.size else it } }
        val rows = order.split(" ").map { part ->
            part.flatMap { c ->
                when (c) {
                    'T' -> time
                    'C' -> time.filter { it == "clock" }
                    'D' -> time.filter { it != "clock" }
                    'P' -> people
                    'A' -> tools
                    'W' -> where
                    else -> music
                }
            }
        }.filter { it.isNotEmpty() }
        return if ('M' in order) rows else rows + listOfNotNull(music.takeIf { it.isNotEmpty() })
    }

    private fun makeChoice(name: String, order: String, icon: Float, clock: Float, gap: Float): Choice? {
        val start = history?.current ?: return null
        // Measured on the preview that is on the screen. An item that cannot be measured keeps its saved size; it is never left out
        val screen = previewView ?: return null
        val keys = start.visibleItems.map { it.key }.filter { it != "updated" }
        val insets = readInsets(screen, keys)
        val before = HashMap<String, Int>()
        try {
            val scales = HashMap<String, Int>()
            val ratio = HashMap<String, Float>()
            val real = start.copy(items = start.items.map { i ->
                if (i.key !in keys) return@map i
                val v = viewIdOf(i.key)?.let { screen.findViewById<View>(it) }?.takeIf { it.width > 0 && it.height > 0 }
                var w = if (v == null || i.key in WIDTH_ITEMS) i.w else v.width / d
                var h = if (v == null) i.h else v.height / d
                val n = insets[i.key]
                val want = targetHeight(i.key, icon, clock)
                val seen = h - (n?.t ?: 0f) - (n?.b ?: 0f)
                if (isLoose(i.key) && want > 0f && seen > 4f) {
                    val k = looseScaleKey(i.key)
                    val old = Prefs.itemScale(this, k)
                    val new = Math.round(old * want / seen).coerceIn(60, 180)
                    before[k] = old
                    scales[k] = new
                    ratio[i.key] = new.toFloat() / old
                    w *= new.toFloat() / old
                    h *= new.toFloat() / old
                }
                i.copy(w = w, h = h)
            })
            val scaled = insets.mapValues { (key, n) -> val r = ratio[key] ?: 1f; Inset(n.l * r, n.t * r, n.r * r, n.b * r) }
            val placed = Layout(stageW, real.items, real.messageGap).themed(rowsFor(order, keys), scaled, icon + 14f, gap, gap)
            val result = start.copy(width = stageW, items = start.items.map { o ->
                val p = placed.item(o.key)?.takeIf { it.visible } ?: return@map o
                val (nx, ny) = TilesWidget.nudgeOf(this, o.key)
                p.copy(x = p.x - nx, y = p.y - ny)
            })
            for ((k, v) in scales) Prefs.setItemScale(this, k, v)
            val view = drawOff(result) ?: return null
            val low = result.visibleItems.maxOfOrNull { it.bottom } ?: 100f
            val extra = PrefsBridge.rowGapDp(this) * 4f + 12f
            val picture = android.graphics.Bitmap.createBitmap((stageW * d).toInt(), ((low + extra) * d).toInt().coerceIn(1, view.height), android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(picture)
            canvas.drawColor(0xFF1C1A3A.toInt())
            view.draw(canvas)
            return Choice(name, result, scales, picture)
        } finally {
            for ((k, v) in before) Prefs.setItemScale(this, k, v)
        }
    }

    /** Theme name to the shape behind its icons; -1 = no background. */
    private val themeShapes = mapOf("Glass" to 1, "Mono" to -1, "Paper" to 1, "Bloom" to 0, "Music" to 1)

    private fun askMusicSpace(above: Boolean) {
        val now = if (above) Prefs.musicSpaceAbove(this) else Prefs.musicSpaceBelow(this)
        askSlider(if (above) "Space above music tile" else "Space below music tile", -20, 60, now.toInt(), " dp") { v ->
            if (above) Prefs.setMusicSpaceAbove(this, v.toFloat()) else Prefs.setMusicSpaceBelow(this, v.toFloat())
            TilesWidget.rebuildAll(applicationContext)
            draw()
        }
    }

    private fun smartLayouts() {
        if (readyToSize() == null) return
        val off = Prefs.noCircles(this) || sizeStore().getBoolean("no_bg", false)
        val menu = arrayOf("Themes", "Icon order", if (off) "Keep circles and shapes (show them again)" else "Remove circles and shapes",
            if (com.example.notiftiles.FlowerStyle.noBubbles(this)) "Keep flower circles" else "Remove flower circles",
            "Space above music tile (dp)", "Space below music tile (dp)")
        android.app.AlertDialog.Builder(this).setTitle("Smart layouts").setItems(menu) { _, n ->
            when (n) {
                0 -> themes()
                1 -> iconOrder()
                3 -> {
                    com.example.notiftiles.FlowerStyle.setNoBubbles(this, !com.example.notiftiles.FlowerStyle.noBubbles(this))
                    TilesWidget.rebuildAll(applicationContext)
                }
                4, 5 -> askMusicSpace(n == 4)
                2 -> {
                    Prefs.setNoCircles(this, !off)
                    sizeStore().edit().putBoolean("no_bg", !off).apply()
                    backgrounds(!off)
                    refit()
                }
            }
        }.show()
    }

    private fun iconOrder() {
        val keys = history?.current?.visibleItems?.map { it.key }.orEmpty().filter { sizeGroup(it) != 0 && sizeGroup(it) != 1 && it !in setOf("clock", "date", "weather", "maps", "music", "updated", "refresh") }
        val mine = sizeStore().getString("tool_order", "")!!.split(",")
        val sorted = keys.sortedBy { k -> mine.indexOf(k).let { if (it < 0) mine.size else it } }
        android.app.AlertDialog.Builder(this).setTitle("Tap an icon to move it first").setItems(sorted.toTypedArray()) { _, i ->
            sizeStore().edit().putString("tool_order", (listOf(sorted[i]) + (sorted - sorted[i])).joinToString(",")).apply()
            iconOrder()
        }.setPositiveButton("Choose a theme") { _, _ -> themes() }.show()
    }

    /** Circles, backgrounds and the widget border of everything on show: off, or back on. */
    private fun backgrounds(off: Boolean) {
        for (key in history?.current?.visibleItems?.map { it.key }.orEmpty()) {
            if (isLoose(key)) Prefs.setItemNoBg(this, looseScaleKey(key), off)
            if (sizeGroup(key) == 1) Prefs.setQuickNoBg(this, key[1] - '0', off)
        }
        val store = sizeStore()
        if (off) {
            store.edit().putInt("border", Prefs.borderWidthOf(this, "widget")).apply()
            Prefs.setBorderWidthOf(this, "widget", 0)
        } else Prefs.setBorderWidthOf(this, "widget", store.getInt("border", 0))
    }

    /** Draws again, then lines the rows up with the new drawn sizes and saves. */
    private fun refit() {
        val h = history ?: return
        TilesWidget.rebuildAll(applicationContext)
        draw()
        afterLaid {
            previewView?.let { r ->
                h.apply(h.current.relineRows(readInsets(r, h.current.visibleItems.map { it.key }), Prefs.freeGap(this).toFloat()))
                LayoutStore.save(this, h.current)
                TilesWidget.rebuildAll(applicationContext)
                draw()
            }
        }
    }

    private fun themes() {
        try {
            val gap = Prefs.freeGap(this).toFloat().coerceAtLeast(6f)
            val choices = listOfNotNull(
                makeChoice("Glass", "D P A W M", 24f, 22f, gap + 4f),
                makeChoice("Mono", "C D A P W M", 24f, 40f, gap + 4f),
                makeChoice("Paper", "W T A P M", 24f, 22f, gap + 4f),
                makeChoice("Bloom", "P T W A M", 26f, 22f, gap + 4f),
                makeChoice("Music", "M T P A W", 24f, 22f, gap + 2f),
            )
            if (choices.isEmpty()) return Toast.makeText(this, "Could not draw the choices", Toast.LENGTH_SHORT).show()
            val list = LinearLayout(this)
            list.orientation = LinearLayout.VERTICAL
            val scroll = android.widget.ScrollView(this)
            scroll.addView(list)
            val dialog = android.app.AlertDialog.Builder(this)
                .setTitle("Tap a layout to use and save it")
                .setView(scroll)
                .setNegativeButton("Cancel", null)
                .create()
            val pad = (12 * d).toInt()
            for (c in choices) {
                val label = TextView(this)
                label.text = c.name
                label.setPadding(pad, pad, pad, pad / 3)
                val image = android.widget.ImageView(this)
                image.setImageBitmap(c.picture)
                image.adjustViewBounds = true
                image.setPadding(pad / 2, 0, pad / 2, 0)
                val use = View.OnClickListener { dialog.dismiss(); useChoice(c) }
                label.setOnClickListener(use)
                image.setOnClickListener(use)
                list.addView(label)
                list.addView(image, LinearLayout.LayoutParams(-1, -2))
            }
            dialog.show()
        } catch (t: Throwable) {
            reportError(t)
        }
    }

    private fun useChoice(c: Choice) {
        val h = history ?: return
        rememberSizes() // "Undo size" puts both the sizes and the places back
        // Keep neat would line the rows up again its own way, so it is switched off
        LayoutStore.setKeepNeat(this, false)
        for ((k, v) in c.scales) Prefs.setItemScale(this, k, v)
        h.apply(c.layout)
        val shape = themeShapes[c.name] ?: 1
        val off = shape < 0 || sizeStore().getBoolean("no_bg", false)
        backgrounds(off)
        if (!off) for (key in c.layout.visibleItems.map { it.key }) {
            if (isLoose(key)) Prefs.setItemShape(this, looseScaleKey(key), shape)
            if (sizeGroup(key) == 1) Prefs.setQuickShape(this, key[1] - '0', shape)
        }
        Prefs.setFreeRefW(this, if (widgetW > 0f) widgetW else 0f)
        LayoutStore.save(this, c.layout)
        Prefs.setFreeOn(this, true)
        sizedLayout = h.current
        syncLeft = 0
        TilesWidget.rebuildAll(applicationContext)
        draw()
        refit()
        Toast.makeText(this, "Saved. Edit it like any layout", Toast.LENGTH_LONG).show()
    }

    // ---- My layout: the arrangement the owner liked, in one tap ----

    private fun askMyLayout() {
        if (!editing) return Toast.makeText(this, "Press Preview: edit first", Toast.LENGTH_SHORT).show()
        android.app.AlertDialog.Builder(this)
            .setMessage("Arrange as: clock, weather, date, Where to?, refresh / fast dial 1-4, shortcuts 1-2 / note, mic, shortcuts 3-5, clear, count / music. It takes items out of merged shapes and hides fast dial 5, Inbox title, pencil and gear. It applies to the home screen at once.")
            .setPositiveButton("Apply") { _, _ -> myLayout() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun myLayout() {
        if (history == null) return
        Prefs.savePreset(this, "Before My layout")
        LayoutStore.setKeepNeat(this, false)
        Prefs.setMerged(this, emptySet())
        Prefs.setMergeExtra(this, emptyList())
        Prefs.setShapeParts(this, 3, emptyList())
        Prefs.setShapeParts(this, 4, emptyList())
        for (k in listOf("clock", "weather", "date", "maps", "dial")) Prefs.setShow(this, k, true)
        for (k in listOf("w_note", "w_mic", "w_clear", "w_count", "w_bell", "w_music")) Prefs.setShowItem(this, k, true)
        for (k in listOf("w_title", "w_edit", "w_gear")) Prefs.setShowItem(this, k, false)
        Prefs.setQuickOn(this, true)
        Prefs.setRefreshShow(this, true)
        Prefs.setFreeOn(this, true)
        Prefs.setFreeRefW(this, if (widgetW > 0f) widgetW else 0f)
        syncLeft = 0
        // First with estimated sizes, so every item is drawn; then again with the sizes really drawn
        placeMyLayout(emptyMap())
        afterLaid {
            val drawn = previewView?.let { measureHome(it) }?.items?.associate { it.key to (it.w to it.h) } ?: emptyMap()
            placeMyLayout(drawn)
            Toast.makeText(this, "My layout applied", Toast.LENGTH_SHORT).show()
        }
    }

    private fun placeMyLayout(sizes: Map<String, Pair<Float, Float>>) {
        val h = history ?: return
        // Centre of each item across the widget, as a part of its width
        val rows = listOf(
            listOf("clock" to 0.08f, "weather" to 0.25f, "date" to 0.43f, "maps" to 0.70f, "refresh" to 0.91f),
            listOf("d0" to 0.05f, "d1" to 0.24f, "d2" to 0.42f, "d3" to 0.61f, "q0" to 0.73f, "q1" to 0.87f),
            listOf("note" to 0.06f, "mic" to 0.19f, "q2" to 0.32f, "q3" to 0.45f, "q4" to 0.57f, "clear" to 0.69f, "count" to 0.79f, "bell" to 0.85f),
            listOf("music" to 0.46f),
        )
        val width = stageW
        val placed = ArrayList<Item>()
        var top = 0f
        for (row in rows) {
            val sized = row.map { (key, at) ->
                val (w, ht) = sizes[key] ?: PrefsBridge.defaultSize(this, key)
                val wide = when (key) {
                    "music" -> width * 0.87f
                    "maps" -> width * 0.28f
                    else -> w
                }
                Item(key, (width * at - wide / 2f).coerceIn(0f, maxOf(0f, width - wide)), 0f, wide, ht, true)
            }
            val tall = sized.maxOf { it.h }
            placed += sized.map { it.copy(y = top + (tall - it.h) / 2f) }
            top += tall + 6f
        }
        val used = placed.map { it.key }.toSet()
        val others = h.current.items.filter { it.key !in used && !it.key.startsWith("merge") }.map { it.copy(visible = false) }
        val next = Layout(width, placed + others, h.current.messageGap)
        h.apply(next)
        LayoutStore.save(this, next)
        TilesWidget.rebuildAll(applicationContext)
        draw()
    }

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
        history?.let { it.apply(it.current.reflowBelow(gap = Prefs.freeGap(this).toFloat())) }
        draw()
    }

    // ---- Neat ----

    private var neatRetry = 0
    private var neating = false

    /** Runs Neat a moment after a change, once the preview has been laid out, but only while Keep neat is on. */
    private fun neatSoon(saveToo: Boolean) {
        // alpha214: nothing is rearranged by itself any more; only the buttons move things
    }

    /** The seen part of an item, from its real pixels: text or icons that do not fill their box, and padding, do not count. */
    private fun visibleBounds(v: View): android.graphics.Rect? {
        val w = v.width
        val h = v.height
        if (w <= 0 || h <= 0 || w.toLong() * h > 3_000_000L) return null
        return try {
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(bmp))
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            bmp.recycle()
            var l = w
            var tp = h
            var r = -1
            var bt = -1
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) {
                    // A nearly see-through circle or plate is not seen, so it does not count
                    if ((px[row + x] ushr 24) > 24) {
                        if (x < l) l = x
                        if (x > r) r = x
                        if (y < tp) tp = y
                        if (y > bt) bt = y
                    }
                }
            }
            if (r < 0) null else android.graphics.Rect(l, tp, r + 1, bt + 1)
        } catch (e: Throwable) {
            null
        }
    }

    /** Fallback when the pixels cannot be read: the drawn parts of the view's children (see visibleBounds). */
    private fun contentBounds(v: View, force: Boolean = false): android.graphics.Rect? {
        if (v.visibility != View.VISIBLE || v.alpha < 0.05f || v.width <= 0 || v.height <= 0) return null
        if (v is TextView && v.background == null && v.text.isNullOrEmpty()) return null
        if (v is android.widget.ImageView && v.drawable == null && v.background == null) return null
        if (v !is android.view.ViewGroup || (v.background != null && !force)) return android.graphics.Rect(0, 0, v.width, v.height)
        var out: android.graphics.Rect? = null
        for (i in 0 until v.childCount) {
            val c = v.getChildAt(i)
            val b = contentBounds(c) ?: continue
            val r = android.graphics.Rect(b.left + c.left, b.top + c.top, b.right + c.left, b.bottom + c.top)
            if (out == null) out = r else out.union(r)
        }
        return out
    }

    /** How much empty room each item's box has on every side, read from what is really drawn (nothing is a fixed number). */
    private fun readInsets(root: View, keys: Collection<String>): Map<String, Inset> {
        val insets = HashMap<String, Inset>()
        for (key in keys) {
            val v = viewIdOf(key)?.let { root.findViewById<View>(it) } ?: continue
            val b = visibleBounds(v) ?: contentBounds(v, key.startsWith("merge")) ?: continue
            insets[key] = Inset(b.left / d, b.top / d, (v.width - b.right) / d, (v.height - b.bottom) / d)
        }
        return insets
    }

    /** The Left button: every row's drawn part starts at the left edge, using the same measuring as Neat. */
    private fun leftNow() {
        val h = history ?: return
        val root = previewView
        if (!editing || root == null || !root.isLaidOut) {
            Toast.makeText(this, "Press Preview: edit first", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val insets = readInsets(root, h.current.visibleItems.map { it.key })
            h.apply(h.current.alignLeft(insets, Prefs.freeGap(this).toFloat()))
            Prefs.setFreeRefW(this, if (widgetW > 0f) widgetW else 0f)
            draw()
            // Measure what is really drawn now and close any space still left before a row (fast dial without circles)
            afterLaid {
                previewView?.let { r ->
                    val now = h.current
                    val fixed = now.flushLeft(readInsets(r, now.visibleItems.map { it.key }))
                    if (fixed != now) { h.replaceCurrent(fixed); draw() }
                }
            }
            Toast.makeText(this, "Left edge, equal spaces. Press Save to keep it", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            reportError(t)
        }
    }

    /** Runs [action] right after the next layout pass (no waiting time): the preview has then been drawn at its real size. */
    private fun afterLaid(action: () -> Unit) {
        board.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                if (board.viewTreeObserver.isAlive) board.viewTreeObserver.removeOnGlobalLayoutListener(this)
                if (!isFinishing) action()
            }
        })
        board.requestLayout()
    }

    private var shapePasses = 0

    /**
     * Neat from what is really drawn: every item's place and size is read from the preview, the rows are lined up (Layout.neat), and
     * the circles of a merged shape get the same gap as the row around them. [userAsked] false = a quiet pass after a change: it
     * does nothing unless something was added or changed size, so you can still drag freely. [saveToo] keeps the result for the home screen.
     */
    private fun neatNow(userAsked: Boolean, saveToo: Boolean = false) {
        if (neating) return
        val h = history ?: return
        if (!editing) {
            if (userAsked) Toast.makeText(this, "Press Preview: edit first", Toast.LENGTH_SHORT).show()
            return
        }
        val root = previewView ?: return
        if (!root.isLaidOut || root.width <= 0 || root.height <= 0) {
            if (neatRetry++ == 0) afterLaid { neatNow(userAsked, saveToo) }
            return
        }
        neatRetry = 0
        neating = true
        try {
            val measured = measureHome(root) ?: return
            val drawn = measured.items.associateBy { it.key }
            val base = h.current
            // A quiet pass only when something new is drawn or an item changed size (a new item, a changed look)
            val changed = measured.items.any { m ->
                val b = base.item(m.key)
                b == null || kotlin.math.abs(b.w - m.w) > 2f || kotlin.math.abs(b.h - m.h) > 2f
            }
            if (!userAsked && !changed) return
            val keep = setOf("refresh", "updated", "music", "count", "bell")
            // Drawn items: real place and size. Items that are not drawn (switched off, empty) do not take room.
            val items = base.items.map { b ->
                val m = drawn[b.key]
                when {
                    m != null -> m.copy(visible = b.visible)
                    b.key in keep -> b
                    else -> b.copy(visible = false)
                }
            } + measured.items.filter { base.item(it.key) == null }
            val insets = readInsets(root, drawn.keys)
            val gap = Prefs.freeGap(this).toFloat()
            val result = Layout(stageW, items, base.messageGap).neat(insets, gap = gap, rowGap = gap, left = 8f, right = minOf(stageW, resources.displayMetrics.widthPixels / d) - 8f - PrefsBridge.edgeDp(this))
            // The circles of a merged shape get the same gap as the row around them
            val shapeChanged = if (shapePasses < 2) alignShapeGaps(result, insets) else false
            val before = base.items.associateBy { it.key }
            val same = result.items.size == base.items.size && result.items.all { r ->
                val o = before[r.key]
                o != null && o.visible == r.visible && kotlin.math.abs(o.x - r.x) < 1f && kotlin.math.abs(o.y - r.y) < 1f && kotlin.math.abs(o.w - r.w) < 1f && kotlin.math.abs(o.h - r.h) < 1f
            }
            if (same && !shapeChanged && !saveToo && !userAsked) return
            // The places are now measured at this widget's width, so nothing is stretched any more
            Prefs.setFreeRefW(this, if (widgetW > 0f) widgetW else 0f)
            // alpha196: the measured places already include each item's Shift. Reset it, or the widget adds it a second time
            var cleared = false
            if (userAsked) for (key in drawn.keys) {
                if (TilesWidget.nudgeOf(this, key) != (0 to 0)) { TilesWidget.clearNudge(this, key); cleared = true }
            }
            if (!same) h.apply(result)
            if (cleared) draw()
            if (saveToo && !same) {
                LayoutStore.save(this, result)
                Prefs.setFreeOn(this, true)
                TilesWidget.rebuildAll(applicationContext)
            }
            if (shapeChanged) {
                // The shape is wider or narrower now: draw again, read its real size, and line the rows up once more
                shapePasses++
                syncLeft = 2
                TilesWidget.rebuildAll(applicationContext)
                draw()
                afterLaid { neatNow(true, saveToo) }
                return
            }
            shapePasses = 0
            if (!same) draw()
            if (userAsked) Toast.makeText(this, if (same) "Already neat" else if (saveToo) "Neat and saved" else "Neat. Press Save to keep it", Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            reportError(t)
        } finally {
            neating = false
        }
    }

    /**
     * For each merged shape whose parts sit in a line with normal spacing: the gap between its parts becomes the gap of the row it
     * is in (the row's free room shared over all the items, the shape's parts counted one by one). Returns true when a gap changed.
     */
    private fun alignShapeGaps(result: Layout, insets: Map<String, Inset>): Boolean {
        var any = false
        for (n in 1..4) {
            val key = if (n == 1) "merge" else "merge$n"
            val shape = result.item(key)?.takeIf { it.visible } ?: continue
            if (!Prefs.shapeOn(this, n)) continue
            val free = Prefs.shapeAbs(this, n)
            if (!free && !shapeIsHoriz(n)) continue
            val k = shapePartCount(n)
            if (k < 2) continue
            fun ins(i: Item) = insets[i.key] ?: Inset()
            fun vw(i: Item) = i.w - ins(i).l - ins(i).r
            fun mid(i: Item) = i.y + ins(i).t + (i.h - ins(i).t - ins(i).b) / 2f
            val row = result.visibleItems.filter { it.key !in setOf("refresh", "updated") && kotlin.math.abs(mid(it) - mid(shape)) <= 12f }
            val others = row.filter { it.key != key }
            // A shape alone in its row is that row: its parts spread to the whole widget width
            val alone = others.isEmpty()
            val extra = stageW - vw(shape)
            if (free) {
                if (alone && spreadFreeParts(n, extra)) any = true
                continue
            }
            val g0 = Prefs.shapeTidyGap(this, n)
            val parts = vw(shape) - (k - 1) * g0
            val g = (stageW - others.sumOf { vw(it).toDouble() }.toFloat() - parts) / (others.size + k - 1)
            // Rounded down when alone, so the row never ends past the right edge
            val next = (if (alone) g.toInt() else Math.round(g)).coerceIn(0, if (alone) 80 else 40)
            if (next != g0) {
                Prefs.setShapeTidyGap(this, n, next)
                any = true
            }
        }
        return any
    }

    /**
     * Free placement, parts on one line: equal gaps between them, with [extra] dp added to the line's length (read from the
     * drawn parts). Returns true when a part moved.
     */
    private fun spreadFreeParts(n: Int, extra: Float): Boolean {
        val root = previewView ?: return false
        class Part(val key: String, val x: Int, val y: Int, val w: Float)
        val parts = Prefs.shapeParts(this, n).mapIndexedNotNull { i, k ->
            if (!TilesWidget.extraShown(this, k)) return@mapIndexedNotNull null
            val v = TilesWidget.partId(k, n).takeIf { it != -1 }?.let { root.findViewById<View>(it) }
                ?.takeIf { it.width > 0 } ?: return false
            val p = Prefs.itemPos(this, k, i)
            Part(k, p.first, p.second, v.width / d)
        }.sortedBy { it.x }
        if (parts.size < 2 || parts.maxOf { it.y } - parts.minOf { it.y } > 12) return false
        val span = parts.maxOf { it.x + it.w } - parts.first().x
        val gap = ((span + extra - parts.sumOf { it.w.toDouble() }.toFloat()) / (parts.size - 1)).coerceAtLeast(0f)
        var x = parts.first().x.toFloat()
        var moved = false
        for (p in parts) {
            if (kotlin.math.abs(x - p.x) >= 2f) {
                Prefs.setItemPos(this, p.key, x.toInt(), p.y)
                moved = true
            }
            x += p.w + gap
        }
        return moved
    }

    /** A small space at the left of everything, so items do not touch the screen edge when the launcher's Padding is off. */
    /** Space between all rows, set once (like Left space): each row is drawn this much lower than the one above. */
    private fun askRowGap() {
        askSlider("Space between rows", 0, 60, PrefsBridge.rowGapDp(this).toInt(), " dp") { v ->
            PrefsBridge.setRowGapDp(this, v.toFloat())
            history?.let { h ->
                val insets = previewView?.let { r -> readInsets(r, h.current.visibleItems.map { it.key }) } ?: emptyMap()
                h.apply(h.current.relineRows(insets, Prefs.freeGap(this).toFloat()))
                LayoutStore.save(this, h.current)
                Prefs.setFreeOn(this, true)
            }
            TilesWidget.rebuildAll(applicationContext)
            draw()
        }
    }

    private fun askEdge() {
        askSlider("Space at the left", 0, 60, PrefsBridge.edgeDp(this).toInt(), " dp") { v ->
            PrefsBridge.setEdgeDp(this, v.toFloat())
            TilesWidget.rebuildAll(applicationContext)
            draw()
        }
    }

    private fun askWidgetWidth() {
        askSlider("Widget width on the home screen", 200, 900, widgetW.toInt(), " dp") { v ->
            Prefs.setWidgetRealW(this, v.toFloat())
            TilesWidget.rebuildAll(applicationContext)
            draw()
            afterLaid { neatNow(true) }
        }
    }

    private fun save(activate: Boolean) {
        val current = history?.current ?: return
        LayoutStore.save(this, current)
        // Saving turns on free layout: the widget draws the 2.0 store only when it is on,
        // so without this the home screen would keep the old rows layout and the saved places would not show.
        Prefs.setFreeOn(this, true)
        // A full redraw: refresh() only updates texts, so the home screen kept the places of the last full draw
        TilesWidget.rebuildAll(applicationContext)
        Toast.makeText(
            this,
            "Saved. The home screen now shows this layout",
            Toast.LENGTH_SHORT,
        ).show()
    }
}

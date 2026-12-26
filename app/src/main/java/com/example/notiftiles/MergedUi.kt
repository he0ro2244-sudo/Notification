package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.DragEvent
import android.view.MotionEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

/**
 * The "Merged widgets" panel as a BOARD (Settings > Merged widgets, and the pencil > Arrange & resize; one piece of
 * code, so both show the same thing and write the same saved values).
 *
 * The board has up to four shape cards and a tray of loose items:
 *   (1) the first shape holds clock, weather and date;
 *   (2) the second shape holds the icons (mic, pencil ...), the fast-dial circles and the shortcuts;
 *   (3) and (4) extra shapes, added with "Add merged shape" (they hold anything, like shape 2).
 *   Loose items stay where they are on the home screen.
 *
 * How you use it:
 *   - HOLD an item and DRAG it onto a shape card to merge it, back to the tray to take it out, or onto another item
 *     of a shape to put it just before that item (that is the order on the home screen).
 *   - TAP an item to send it into its shape, or out again.
 *   - TAP a shape's ⚙ Customize to change it (look, opacity, no background, position, room, side by side, row).
 *
 * The saved values are written by Prefs, so nothing else changes. Every change redraws the home-screen widget at once.
 * [rebuild] rebuilds the calling screen so every other control shows the new state.
 */
object MergedUi {

    /** Chips that wrap onto the next line when a row is full. */
    private class FlowLayout(c: Context, private val gap: Int) : ViewGroup(c) {
        override fun onMeasure(wSpec: Int, hSpec: Int) {
            val maxW = View.MeasureSpec.getSize(wSpec) - paddingLeft - paddingRight
            var x = 0
            var y = 0
            var rowH = 0
            for (i in 0 until childCount) {
                val ch = getChildAt(i)
                if (ch.visibility == View.GONE) continue
                ch.measure(
                    View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                )
                val w = ch.measuredWidth
                val h = ch.measuredHeight
                if (x > 0 && x + w > maxW) {
                    x = 0
                    y += rowH + gap
                    rowH = 0
                }
                x += w + gap
                rowH = maxOf(rowH, h)
            }
            setMeasuredDimension(View.MeasureSpec.getSize(wSpec), y + rowH + paddingTop + paddingBottom)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val maxW = (r - l) - paddingLeft - paddingRight
            var x = 0
            var y = 0
            var rowH = 0
            for (i in 0 until childCount) {
                val ch = getChildAt(i)
                if (ch.visibility == View.GONE) continue
                val w = ch.measuredWidth
                val h = ch.measuredHeight
                if (x > 0 && x + w > maxW) {
                    x = 0
                    y += rowH + gap
                    rowH = 0
                }
                ch.layout(paddingLeft + x, paddingTop + y, paddingLeft + x + w, paddingTop + y + h)
                x += w + gap
                rowH = maxOf(rowH, h)
            }
        }
    }

    private val SET1 = listOf("clock", "weather", "date")

    /** Rough corner radius (dp) to draw a shape number in the board preview; -1 = round. The real shape is drawn on the home screen. */
    private fun previewRadius(n: Int): Int = when (n) {
        1 -> 12
        2 -> 2
        3, 4 -> 14
        5, 6, 7 -> 6
        else -> 18
    }

    /** The number of a shape as the board shows it. */
    private fun shapeNumber(n: Int): String = when (n) {
        1 -> "①"
        2 -> "②"
        3 -> "③"
        else -> "④"
    }

    fun addTo(a: Activity, col: LinearLayout, afterChange: () -> Unit, rebuild: () -> Unit) {
        val d = a.resources.displayMetrics.density
        fun dp(n: Int): Int = (n * d).toInt()
        fun redraw() {
            TilesWidget.rebuildAll(a.applicationContext)
            afterChange()
        }

        val accent = 0xFF3F7CF4.toInt()

        fun title(t: String): View = TextView(a).apply {
            text = t
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(10), 0, dp(3))
        }

        fun hint(t: String): View = TextView(a).apply {
            text = t
            textSize = 11f
            alpha = 0.65f
            setPadding(0, dp(2), 0, dp(2))
        }

        fun flow(): ViewGroup = FlowLayout(a, dp(6)).apply { setPadding(0, dp(2), 0, dp(2)) }

        fun toast(t: String) = Toast.makeText(a, t, Toast.LENGTH_SHORT).show()

        /** A small rounded chip that toggles. Filled = on. */
        /** Set by the item editor: redraws the real preview. Every control in Customize calls it when it changes. */
        var livePreview: (() -> Unit)? = null

        fun chip(label: String, on: Boolean, change: (Boolean) -> Unit): View {
            val t = TextView(a)
            val normalText = t.currentTextColor
            var state = on
            fun paint() {
                val bg = GradientDrawable()
                bg.cornerRadius = dp(16).toFloat()
                if (state) {
                    bg.setColor(accent)
                    bg.setStroke(dp(1), accent)
                    t.setTextColor(0xFFFFFFFF.toInt())
                } else {
                    bg.setColor(0x00000000)
                    bg.setStroke(dp(1), 0x66808080)
                    t.setTextColor(normalText)
                }
                t.background = bg
            }
            t.text = label
            t.textSize = 12f
            t.maxLines = 1
            t.setPadding(dp(10), dp(5), dp(10), dp(5))
            paint()
            t.setOnClickListener {
                state = !state
                paint()
                change(state)
                livePreview?.invoke()
            }
            return t
        }

        fun spinner(items: List<String>, sel: Int, pick: (Int) -> Unit): Spinner {
            val sp = Spinner(a)
            sp.adapter = ArrayAdapter(a, android.R.layout.simple_spinner_dropdown_item, items)
            sp.setSelection(sel)
            sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos != sel) {
                        pick(pos)
                        livePreview?.invoke()
                    }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            return sp
        }

        /** Label on the left, bar on the right, in one line. */
        fun slider(into: LinearLayout, label: (Int) -> String, max: Int, cur: Int, save: (Int) -> Unit) {
            val row = LinearLayout(a)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val lab = TextView(a)
            lab.textSize = 11f
            lab.alpha = 0.75f
            lab.text = label(cur)
            val bar = SeekBar(a)
            bar.max = max
            bar.progress = cur
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    lab.text = label(p)
                    if (fromUser) {
                        save(p)
                        livePreview?.invoke()
                        LiveSheet.tick(a, null, null)   // v1.1.214: the widget itself follows the slider too
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { redraw() }
            })
            row.addView(lab, LinearLayout.LayoutParams(dp(120), LinearLayout.LayoutParams.WRAP_CONTENT))
            row.addView(bar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            into.addView(row)
        }

        // ---------------------------------------------------------------- Items
        fun isSlotKey(k: String, c: Char): Boolean = k.length == 2 && k[0] == c && k[1].isDigit()

        fun labelOf(k: String): String = when (k) {
            "clock" -> "🕒 Clock"
            "weather" -> "⛅ Weather"
            "date" -> "📅 Date"
            "w_mic" -> "🎤 Mic"
            "w_edit" -> "Pencil ✎"
            "w_gear" -> "⚙ Gear"
            "w_note" -> "📝 + Note"
            "w_title" -> "📥 Inbox title"
            "w_count" -> "🔢 Count"
            "w_bell" -> "🔔 Reminder bell"
            "w_clear" -> "🧹 Clear / Read all"
            "w_where" -> "📍 Where to?"
            "w_refresh" -> "🔄 Refresh"
            "w_flower" -> "🌸 Flower"
            else -> when {
                isSlotKey(k, 'd') -> "📞 Dial ${(k[1] - '0') + 1}"
                isSlotKey(k, 'q') -> "🔗 Shortcut ${(k[1] - '0') + 1}: ${Prefs.quick(a, k[1] - '0')?.name ?: ""}"
                else -> k
            }
        }

        /** Every part the extra shapes can hold, in the order they are listed. Empty shortcut slots are left out. */
        fun extraAll(): List<String> =
            SET1 + listOf("w_mic", "w_edit", "w_gear", "w_note", "w_title", "w_count", "w_bell", "w_clear", "w_where", "w_refresh", "w_flower") +
                (0 until Prefs.DIAL_SLOTS).map { "d$it" } +
                (0 until Prefs.QUICK_SLOTS).filter { Prefs.quick(a, it) != null }.map { "q$it" }

        // The board is rebuilt in place after every change.
        val board = LinearLayout(a)
        board.orientation = LinearLayout.VERTICAL

        lateinit var refreshBoard: () -> Unit

        /**
         * Moves one item. target: 0 = loose (take out), 1 = first shape (clock, weather, date only), 2 to 4 = the other
         * shapes (before = put it just before that item). Prefs takes the item out of the shape it was in.
         */
        fun place(k: String, target: Int, before: String?) {
            Prefs.putInShape(a, k, target, before)
            redraw()
            refreshBoard()
            // Other controls on the screen (for example the old "Fast-dial contacts" switch) show the new state too.
            board.post { rebuild() }
        }

        fun dropListener(highlight: (Boolean) -> Unit, onDrop: (String) -> Unit) = View.OnDragListener { _, ev ->
            when (ev.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> { highlight(true); true }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> { highlight(false); true }
                DragEvent.ACTION_DROP -> {
                    highlight(false)
                    val k = ev.clipData?.getItemAt(0)?.text?.toString()
                    // After the drag has finished, so the dragged view is not removed in the middle of it
                    if (k != null) board.post { onDrop(k) }
                    true
                }
                else -> true
            }
        }

        /** True when a part that sits in a shape is switched off (its Show switch), so the shape does not draw it. */
        fun partOff(k: String): Boolean = when {
            k.startsWith("q") || k.startsWith("d") -> false
            k == "w_edit" -> !Prefs.editBtn(a)
            k == "w_where" -> !Prefs.show(a, "maps")
            k == "clock" || k == "weather" || k == "date" -> !Prefs.show(a, k)
            else -> !Prefs.showItem(a, k)
        }

        /** Switches the part on again (the same switch as Settings > show / hide). */
        fun turnOn(k: String) {
            when {
                k.startsWith("q") || k.startsWith("d") -> {}
                k == "w_edit" -> Prefs.setEditBtn(a, true)
                k == "w_where" -> Prefs.setShow(a, "maps", true)
                k == "clock" || k == "weather" || k == "date" -> Prefs.setShow(a, k, true)
                else -> Prefs.setShowItem(a, k, true)
            }
        }

        /** One item: tap = send in or out, hold and drag = put it where you want. [shape] 0 loose, 1 to 4 = the shape it sits in. */
        fun itemChip(k: String, shape: Int): View {
            val t = TextView(a)
            val normalText = t.currentTextColor
            val bg = GradientDrawable()
            bg.cornerRadius = dp(16).toFloat()
            if (shape != 0) {
                bg.setColor(accent)
                bg.setStroke(dp(1), accent)
                t.setTextColor(0xFFFFFFFF.toInt())
            } else {
                bg.setColor(0x00000000)
                bg.setStroke(dp(1), 0x66808080)
                t.setTextColor(normalText)
            }
            t.background = bg
            val off = shape != 0 && partOff(k)
            t.text = if (off) labelOf(k) + "  ⊘ off" else labelOf(k)
            if (off) t.alpha = 0.5f
            t.textSize = 12f
            t.maxLines = 1
            t.setPadding(dp(10), dp(6), dp(10), dp(6))
            t.setOnClickListener {
                place(k, if (shape != 0) 0 else if (k in SET1) 1 else 2, null)
            }
            t.setOnLongClickListener { v ->
                v.startDragAndDrop(ClipData.newPlainText("k", k), View.DragShadowBuilder(v), null, 0)
                true
            }
            if (shape >= 1) {
                // Drop an item (or a loose one) on this chip: it goes just before it, in this shape
                t.setOnDragListener(dropListener({ on -> t.alpha = if (on) 0.5f else 1f }) { dk -> place(dk, shape, k) })
            }
            return t
        }

        // ---------------------------------------------------------------- Customize dialogs
        /** Shows a dialog with a scrollable body. Closing it redraws the board and the screen. */
        fun showDialog(titleText: String, fill: (LinearLayout) -> Unit): AlertDialog {
            val body = LinearLayout(a)
            body.orientation = LinearLayout.VERTICAL
            body.setPadding(dp(20), dp(8), dp(20), dp(8))
            fill(body)
            val sv = ScrollView(a)
            sv.addView(body)
            return AlertDialog.Builder(a)
                .setTitle(titleText)
                .setView(sv)
                .setPositiveButton("Done", null)
                .setNeutralButton("Save layout", null)
                .setOnDismissListener {
                    refreshBoard()
                    rebuild()
                }
                .show().also { dlg ->
                    // the sheet stays open: a layout is saved from here and the editing goes on
                    dlg.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener { PanelEdit.openLayouts(a) }
                }
        }

        /** The preview of extra shape n on the board: its colour (with its opacity) and its corners. */
        fun shapePreview(n: Int): GradientDrawable {
            val g = GradientDrawable()
            g.cornerRadius = dp(previewRadius(Prefs.shapeShape(a, n))).toFloat()
            val base = Prefs.shapeColor(a, n)
            if (Prefs.shapeNoBg(a, n)) {
                g.setColor(0x00000000)
            } else if (base != 0) {
                val al = (android.graphics.Color.alpha(base) * Prefs.shapeAlpha(a, n) / 100).coerceIn(0, 255)
                g.setColor((al shl 24) or (base and 0xFFFFFF))
            } else {
                g.setColor(0x22808080)
            }
            g.setStroke(dp(1), 0x66808080)
            return g
        }

        /** Opacity and "No background" of shape n. Opacity 0% is the same as No background. */
        fun opacityFields(body: LinearLayout, n: Int) {
            val fl = flow()
            fl.addView(chip("No background", Prefs.shapeNoBg(a, n)) {
                Prefs.setShapeNoBg(a, n, it)
                redraw()
            })
            body.addView(fl)
            slider(body, { p -> "Opacity $p%" }, 100, Prefs.shapeAlpha(a, n)) { Prefs.setShapeAlpha(a, n, it) }
            body.addView(hint("100% = solid colour. Lower = see-through. No background hides the shape; the parts stay where they are."))
        }

        /** The space around shape n in the rows layout: above (moves it down), below, left and right. */
        fun positionFields(body: LinearLayout, n: Int) {
            body.addView(title("Position (vertical and sides)"))
            body.addView(hint("Space above moves the shape down. Space below adds room under it. Left and right move it sideways. In the free layout, Move places the shape instead."))
            // Live preview: the grey box is the widget, the coloured shape moves while you drag a slider
            val frame = FrameLayout(a)
            frame.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(0x22808080)
                setStroke(dp(1), 0x66808080)
            }
            val piece = View(a)
            piece.background = shapePreview(n)
            frame.addView(piece, FrameLayout.LayoutParams(dp(120), dp(40)))
            fun movePiece() {
                val lp = piece.layoutParams as FrameLayout.LayoutParams
                lp.leftMargin = dp(Prefs.shapeMargin(a, n, "l"))
                lp.topMargin = dp(Prefs.shapeMargin(a, n, "t"))
                piece.layoutParams = lp
            }
            movePiece()
            body.addView(frame, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(150)).apply { topMargin = dp(6); bottomMargin = dp(6) })
            slider(body, { p -> "Space above $p dp" }, 40, Prefs.shapeMargin(a, n, "t")) { Prefs.setShapeMargin(a, n, "t", it); movePiece() }
            slider(body, { p -> "Space below $p dp" }, 40, Prefs.shapeMargin(a, n, "b")) { Prefs.setShapeMargin(a, n, "b", it); movePiece() }
            slider(body, { p -> "Space left $p dp" }, 40, Prefs.shapeMargin(a, n, "l")) { Prefs.setShapeMargin(a, n, "l", it); movePiece() }
            slider(body, { p -> "Space right $p dp" }, 40, Prefs.shapeMargin(a, n, "r")) { Prefs.setShapeMargin(a, n, "r", it); movePiece() }
            body.addView(chip("Centre this shape in the widget (own row only)", Prefs.shapeCentre(a, n)) { Prefs.setShapeCentre(a, n, it); redraw() })
        }

        /**
         * Items inside shape n. The preview is the real widget, drawn the same way as the panel. Drag an item in it to move it
         * (free placement: any direction, never on top of another item). Tap an item to choose its shape, size and background.
         */
        fun itemEditor(body: LinearLayout, n: Int) {
            body.addView(title("Items inside this shape"))
            // Shape 1 lists its parts in the top-row order (the widget draws them that way)
            fun partsOf(): List<String> {
                if (n != 1) return Prefs.shapeParts(a, n)
                val m = Prefs.merged(a)
                val top = Prefs.order(a).filter { it in m }
                return top + m.filter { it !in top }
            }
            var items = partsOf()
            if (items.isEmpty()) {
                body.addView(hint("No items in this shape yet. Drag items onto the shape on the board first."))
                return
            }
            body.addView(hint("This preview is the widget itself. Drag an item to move it. Tap an item to choose its shape, size and background. In free placement items never overlap."))
            val modeRow = flow()
            body.addView(modeRow)
            body.addView(hint("The preview shows the inside of this shape from its top-left corner. Where the shape sits in the widget is set in Move, Centre and the Space sliders above."))
            val readout = TextView(a)
            readout.textSize = 12f
            val preview = FrameLayout(a)
            body.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4); bottomMargin = dp(4) })
            body.addView(readout)
            val info = LinearLayout(a)
            info.orientation = LinearLayout.VERTICAL
            body.addView(info)
            var selected: String? = null
            val guides = mutableListOf<View>()
            var showInfoRef: () -> Unit = {}
            var renderRef: () -> Unit = {}
            var zoom = 1f   // the preview is laid out at the real widget width, then scaled down to fit the dialog
            fun widgetWidthPx(): Int {
                val mgr = android.appwidget.AppWidgetManager.getInstance(a)
                val w = mgr.getAppWidgetIds(android.content.ComponentName(a, TilesWidget::class.java))
                    .map { mgr.getAppWidgetOptions(it).getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) }
                    .maxOrNull() ?: 0
                return if (w > 0) Math.round(w * d) else a.resources.displayMetrics.widthPixels
            }

            fun clearGuides(par: ViewGroup) {
                for (g in guides) par.removeView(g)
                guides.clear()
            }
            fun showGuides(par: ViewGroup, gx: Int?, gy: Int?) {
                if (gx != null) {
                    val v = View(a)
                    v.setBackgroundColor(accent)
                    val l = ViewGroup.MarginLayoutParams(dp(1), ViewGroup.LayoutParams.MATCH_PARENT)
                    l.leftMargin = gx
                    par.addView(v, l)
                    guides.add(v)
                }
                if (gy != null) {
                    val v = View(a)
                    v.setBackgroundColor(accent)
                    val l = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
                    l.topMargin = gy
                    par.addView(v, l)
                    guides.add(v)
                }
            }
            /** True when item [self] at (x, y) inside [par] would touch another visible item (2 dp kept free). */
            fun blocked(par: ViewGroup, self: View, x: Int, y: Int): Boolean {
                val g = dp(2)
                val l = par.paddingLeft + x
                val t = par.paddingTop + y
                val r = l + self.width
                val b = t + self.height
                for (i in 0 until par.childCount) {
                    val s2 = par.getChildAt(i)
                    if (s2 === self || s2 in guides || s2.visibility != View.VISIBLE || s2.width == 0) continue
                    if (l < s2.right + g && s2.left < r + g && t < s2.bottom + g && s2.top < b + g) return true
                }
                return false
            }

            /** Makes every item of the preview draggable and tappable (the real views of the widget). */
            fun bindItems() {
                val root = preview.getChildAt(0) ?: return
                val abs = Prefs.shapeAbs(a, n)
                for (k in items) {
                    val iv = root.findViewById<View>(TilesWidget.partId(k, n)) ?: continue
                    if (iv.layoutParams !is ViewGroup.MarginLayoutParams) continue
                    val par = iv.parent as? ViewGroup ?: continue
                    var downX = 0f
                    var downY = 0f
                    var startL = 0
                    var startT = 0
                    var lastL = 0
                    var lastT = 0
                    var moved = false
                    iv.setOnTouchListener { _, ev ->
                        val lp = iv.layoutParams as ViewGroup.MarginLayoutParams
                        when (ev.action) {
                            MotionEvent.ACTION_DOWN -> {
                                // The dialog scrolls up and down: a drag on an item must not scroll it
                                iv.parent?.requestDisallowInterceptTouchEvent(true)
                                downX = ev.rawX
                                downY = ev.rawY
                                startL = lp.leftMargin
                                startT = lp.topMargin
                                lastL = startL
                                lastT = startT
                                moved = false
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                val dx = (ev.rawX - downX) / zoom
                                val dy = (ev.rawY - downY) / zoom
                                if (Math.abs(dx) > dp(4) || Math.abs(dy) > dp(4)) moved = true
                                if (abs) {
                                    var nl = (startL + dx).toInt().coerceIn(0, dp(400))
                                    var nt = (startT + dy).toInt().coerceIn(0, dp(400))
                                    var gx: Int? = null
                                    var gy: Int? = null
                                    // Lines up with another item's left or top when close
                                    for (i in 0 until par.childCount) {
                                        val s2 = par.getChildAt(i)
                                        if (s2 === iv || s2 in guides || s2.visibility != View.VISIBLE || s2.width == 0) continue
                                        if (Math.abs((par.paddingLeft + nl) - s2.left) <= dp(3)) { nl = s2.left - par.paddingLeft; gx = s2.left }
                                        if (Math.abs((par.paddingTop + nt) - s2.top) <= dp(3)) { nt = s2.top - par.paddingTop; gy = s2.top }
                                    }
                                    // Never on top of another item: stay at the last free place
                                    if (blocked(par, iv, nl, nt) && !blocked(par, iv, lastL, lastT)) {
                                        nl = lastL
                                        nt = lastT
                                        gx = null
                                        gy = null
                                    } else {
                                        lastL = nl
                                        lastT = nt
                                    }
                                    lp.leftMargin = nl
                                    lp.topMargin = nt
                                    iv.layoutParams = lp
                                    clearGuides(par)
                                    showGuides(par, gx, gy)
                                    readout.text = "${labelOf(k)}: x ${Math.round(nl / d)} dp, y ${Math.round(nt / d)} dp" +
                                        (if (gx != null || gy != null) " · lined up" else "")
                                } else {
                                    // Flow: right and down only, from the place in the list
                                    lp.leftMargin = (startL + dx).toInt().coerceIn(0, dp(40))
                                    lp.topMargin = (startT + dy).toInt().coerceIn(0, dp(40))
                                    iv.layoutParams = lp
                                    readout.text = "${labelOf(k)}: right ${Math.round(lp.leftMargin / d)} dp, down ${Math.round(lp.topMargin / d)} dp"
                                }
                                true
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                iv.parent?.requestDisallowInterceptTouchEvent(false)
                                clearGuides(par)
                                if (moved) {
                                    if (abs) Prefs.setItemPos(a, k, Math.round(lp.leftMargin / d), Math.round(lp.topMargin / d))
                                    else Prefs.setItemOff(a, k, Math.round(lp.leftMargin / d), Math.round(lp.topMargin / d))
                                    redraw()
                                    preview.post { renderRef() }
                                } else {
                                    selected = k
                                    showInfoRef()
                                }
                                true
                            }
                            else -> true
                        }
                    }
                }
            }

            /** Draws the real widget in the preview (the same drawing as the panel) and makes its items draggable. */
            fun renderPreview() {
                items = partsOf()
                guides.clear()
                preview.removeAllViews()
                val rv = TilesWidget.build(a, android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID)
                val root: View? = try { rv.apply(a, preview) } catch (e: Exception) { null }
                if (root != null) {
                    val full = widgetWidthPx()
                    preview.layoutParams = preview.layoutParams.apply { height = LinearLayout.LayoutParams.WRAP_CONTENT }
                    preview.addView(root, FrameLayout.LayoutParams(full, FrameLayout.LayoutParams.WRAP_CONTENT))
                    preview.post {
                        if (preview.width <= 0 || root.parent !== preview) return@post
                        zoom = minOf(1f, preview.width.toFloat() / full)
                        root.pivotX = 0f
                        root.pivotY = 0f
                        root.scaleX = zoom
                        root.scaleY = zoom
                        preview.layoutParams = preview.layoutParams.apply { height = Math.round(root.height * zoom) }
                    }
                    // A touch that starts anywhere in the preview (a Pencil, a shortcut, the empty space) must not scroll the dialog.
                    // Items get their own handler below; every other part of the preview only asks the dialog to hold still.
                    val holdScroll = View.OnTouchListener { _, ev ->
                        if (ev.actionMasked == MotionEvent.ACTION_DOWN) preview.parent?.requestDisallowInterceptTouchEvent(true)
                        false
                    }
                    fun lockAll(v: View) {
                        v.setOnTouchListener(holdScroll)
                        if (v is ViewGroup) for (i in 0 until v.childCount) lockAll(v.getChildAt(i))
                    }
                    lockAll(root)
                    // The preview shows only this shape: hide the rest of the panel around it
                    val shapeView = root.findViewById<View>(TilesWidget.shapeViewId(n))
                    if (shapeView != null) {
                        var cur: View = shapeView
                        while (cur !== root && cur.parent is ViewGroup) {
                            val p = cur.parent as ViewGroup
                            for (i in 0 until p.childCount) {
                                val s2 = p.getChildAt(i)
                                if (s2 !== cur) s2.visibility = View.GONE
                            }
                            // v1.1.212: the preview shows the inside of the shape from its top-left corner. The shape's place in the widget
                            // (its saved place in the free layout, its row margins, centring) is set in Move / the Alignment buttons, not here;
                            // it used to leave the left half and the top of the preview empty and push items out of view.
                            val clp = cur.layoutParams
                            if (clp is ViewGroup.MarginLayoutParams) {
                                clp.leftMargin = 0; clp.topMargin = 0; clp.rightMargin = 0; clp.bottomMargin = 0
                                clp.marginStart = 0; clp.marginEnd = 0
                            }
                            if (clp is FrameLayout.LayoutParams) clp.gravity = android.view.Gravity.TOP or android.view.Gravity.START
                            if (clp is LinearLayout.LayoutParams) clp.gravity = android.view.Gravity.TOP or android.view.Gravity.START
                            if (clp != null) cur.layoutParams = clp
                            if (p is LinearLayout) p.gravity = android.view.Gravity.TOP or android.view.Gravity.START
                            cur = p
                        }
                    }
                    bindItems()
                } else {
                    readout.text = "The preview could not be drawn. The widget still shows these items."
                }
            }
            renderRef = { renderPreview() }
            livePreview = { renderPreview() }

            fun showInfo() {
                info.removeAllViews()
                val k = selected ?: return
                info.addView(title(labelOf(k)))
                val shapeNames = listOf("Own look (as before)") + Look.SHAPES.map { it.second }
                info.addView(spinner(shapeNames, Prefs.itemShape(a, k) + 1) { pos ->
                    Prefs.setItemShape(a, k, pos - 1)
                    renderPreview()
                    redraw()
                })
                info.addView(chip("No background (only the item shows)", Prefs.itemNoBg(a, k)) {
                    Prefs.setItemNoBg(a, k, it)
                    renderPreview()
                    redraw()
                })
                slider(info, { p -> "Size ${p + 50}%" }, 200, Prefs.itemScale(a, k) - 50) { p ->
                    Prefs.setItemScale(a, k, p + 50)
                    renderPreview()
                }
                // Order: the list order is the order in the widget (rows layout)
                val order = partsOf()
                val at = order.indexOf(k)
                val mv = LinearLayout(a)
                mv.orientation = LinearLayout.HORIZONTAL
                fun moveBtn(label: String, dir: Int, on: Boolean) {
                    val b = Button(a)
                    b.isAllCaps = false
                    b.textSize = 12f
                    b.text = label
                    b.isEnabled = on
                    b.setOnClickListener {
                        Prefs.moveInShape(a, k, n, dir)
                        renderPreview()
                        redraw()
                        showInfo()
                    }
                    mv.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                }
                moveBtn("▲ Earlier", -1, at > 0)
                moveBtn("▼ Later", 1, at in 0 until order.size - 1)
                info.addView(title("Order inside this shape"))
                info.addView(mv)
            }
            showInfoRef = { showInfo() }

            modeRow.addView(chip("Free placement (any direction)", Prefs.shapeAbs(a, n)) {
                Prefs.setShapeAbs(a, n, it)
                renderPreview()
                redraw()
            })
            val reset = Button(a)
            reset.isAllCaps = false
            reset.textSize = 12f
            reset.text = "Reset places of these items"
            reset.setOnClickListener {
                for (k in items) {
                    Prefs.setItemOff(a, k, 0, 0)
                    Prefs.clearItemPos(a, k)
                }
                renderPreview()
                redraw()
            }
            body.addView(reset)
            var lastTidy: Boolean? = null   // direction of the last Tidy up in this dialog (null = none yet)
            fun tidyNow(vertical: Boolean, commit: Boolean = true) {
                if (!Prefs.shapeAbs(a, n)) {
                    toast("Turn on Free placement first")
                    return
                }
                lastTidy = vertical
                // The real size of each item in the preview, so the spaces match the panel
                val sizes = HashMap<String, Pair<Int, Int>>()
                val root = preview.getChildAt(0)
                if (root != null) {
                    for (k in items) {
                        val iv = root.findViewById<View>(TilesWidget.partId(k, n)) ?: continue
                        if (iv.width > 0) sizes[k] = Pair(Math.round(iv.width / d), Math.round(iv.height / d))
                    }
                }
                // v1.1.212: a line is as long as the preview is wide (it used to break at 260 dp whatever the width), so icons wrap only when they really do not fit
                val lineLen = if (preview.width > 0) (Math.round(widgetWidthPx() / d) - 24).coerceIn(150, 420) else 260
                for ((tk, p) in Prefs.tidyPlaces(a, n, items, sizes, vertical, lineLen)) Prefs.setItemPos(a, tk, p.first, p.second)
                renderPreview()
                if (commit) redraw()   // while a slider is dragged only the preview moves; the slider redraws the widget when released
            }
            // Space between the items when tidying. Once Tidy up has been pressed, moving the slider re-lines the items up at once.
            slider(body, { p -> "Space between items $p dp (6 = normal)" }, 80, Prefs.shapeTidyGap(a, n)) { v ->
                Prefs.setShapeTidyGap(a, n, v)
                // Free placement: line the items up again with the new gap (rows unless columns were used last). Flow: the widget redraws.
                if (Prefs.shapeAbs(a, n)) tidyNow(lastTidy ?: false, false)
            }
            val tidyRows = Button(a)
            tidyRows.isAllCaps = false
            tidyRows.textSize = 12f
            tidyRows.text = "Tidy up in rows (same space between all)"
            tidyRows.setOnClickListener { tidyNow(false) }
            body.addView(tidyRows)
            val tidyCols = Button(a)
            tidyCols.isAllCaps = false
            tidyCols.textSize = 12f
            tidyCols.text = "Tidy up in columns (stacked, same space)"
            tidyCols.setOnClickListener { tidyNow(true) }
            body.addView(tidyCols)
            renderPreview()
        }

        /** Customize of extra shape n (2, 3 or 4): row, look, opacity, room, position, icons and text. */
        fun customizeShape(n: Int) {
            lateinit var dlg: AlertDialog
            // Only the last extra shape can be removed: the numbers stay in order
            val last = n >= 3 && n == 2 + Prefs.extraShapes(a)
            dlg = showDialog("Shape ${shapeNumber(n)}: anything") { body ->
                if (n != 1) {
                body.addView(title("Where it sits"))
                val rowKeys = listOf("new", "top", "head")
                body.addView(spinner(
                    listOf("In a new row under the top row", "In the top row", "In the Inbox row"),
                    rowKeys.indexOf(Prefs.shapeRow(a, n)).coerceAtLeast(0)
                ) { pos ->
                    Prefs.setShapeRow(a, n, rowKeys[pos])
                    redraw()
                })
                }
                body.addView(title("Background shape"))
                val shapeNames = listOf("Round pill (as before)") + Look.SHAPES.map { it.second }
                body.addView(spinner(shapeNames, Prefs.shapeShape(a, n) + 1) { pos ->
                    Prefs.setShapeShape(a, n, pos - 1)
                    redraw()
                })
                val fl = flow()
                fl.addView(chip("Side by side (one line)", Prefs.shapeHoriz(a, n)) {
                    Prefs.setShapeHoriz(a, n, it)
                    redraw()
                })
                body.addView(fl)
                val colorBtn = Button(a)
                colorBtn.isAllCaps = false
                colorBtn.textSize = 12f
                fun colorText() {
                    val cur = Prefs.shapeColor(a, n)
                    colorBtn.text = "Background colour: " + (if (cur == 0) "Auto (as before)" else String.format("#%06X", cur and 0xFFFFFF))
                }
                colorText()
                colorBtn.setOnClickListener {
                    ColorPicker.show(a, "Shape background colour", Prefs.shapeColor(a, n), true) { v ->
                        Prefs.setShapeColor(a, n, v)
                        redraw()
                        colorText()
                    }
                }
                body.addView(colorBtn)
                opacityFields(body, n)
                slider(body, { p -> "Room $p dp" }, 30, Prefs.shapeRoom(a, n)) { Prefs.setShapeRoom(a, n, it) }
                positionFields(body, n)
                itemEditor(body, n)
                body.addView(title("Icons and text inside"))
                val icolBtn = Button(a)
                icolBtn.isAllCaps = false
                icolBtn.textSize = 12f
                fun icolText() {
                    val cur = Prefs.shapeIconColor(a, n)
                    icolBtn.text = "Icon and text colour: " + (if (cur == 0) "Auto (readable on the shape)" else String.format("#%06X", cur and 0xFFFFFF))
                }
                icolText()
                icolBtn.setOnClickListener {
                    ColorPicker.show(a, "Icon and text colour", Prefs.shapeIconColor(a, n), true) { v ->
                        Prefs.setShapeIconColor(a, n, v)
                        redraw()
                        icolText()
                    }
                }
                body.addView(icolBtn)
                slider(body, { p -> "Size of icons, text, shortcuts and dial ${50 + p}%" }, 150, Prefs.shapeIconSize(a, n) - 50) { Prefs.setShapeIconSize(a, n, 50 + it) }
                body.addView(hint("Auto picks a colour you can read on the shape's colour. The colour of a single part (Look & colors) still wins for that part."))
                if (last) {
                    body.addView(title("Remove this shape"))
                    body.addView(hint("Its parts go back to Loose items. Nothing is deleted."))
                    val rm = Button(a)
                    rm.isAllCaps = false
                    rm.textSize = 12f
                    rm.text = "Remove shape ${shapeNumber(n)}"
                    rm.setOnClickListener {
                        Prefs.setShapeParts(a, n, emptyList())
                        Prefs.setExtraShapes(a, n - 3)
                        toast("Shape ${shapeNumber(n)} removed")
                        redraw()
                        dlg.dismiss()
                    }
                    body.addView(rm)
                }
            }
        }

        /** Shape ① is customized exactly like shapes 2 to 4. */
        fun customizeFirst() = customizeShape(1)

        // ---------------------------------------------------------------- Board
        /** Rounded box that is also a drop place. Returns the box and the flow inside it that holds the item chips. */
        fun card(head: String, sub: String, target: Int, customize: (() -> Unit)?, preview: () -> GradientDrawable): Pair<LinearLayout, ViewGroup> {
            val box = LinearLayout(a)
            box.orientation = LinearLayout.VERTICAL
            box.setPadding(dp(10), dp(8), dp(10), dp(8))
            fun paintBox(over: Boolean) {
                val g = preview()
                if (over) g.setStroke(dp(2), accent)
                box.background = g
            }
            paintBox(false)

            val headRow = LinearLayout(a)
            headRow.orientation = LinearLayout.HORIZONTAL
            headRow.gravity = Gravity.CENTER_VERTICAL
            val h = TextView(a)
            h.text = head
            h.textSize = 13f
            h.setTypeface(h.typeface, Typeface.BOLD)
            headRow.addView(h, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (customize != null) {
                val g = TextView(a)
                g.text = "⚙ Customize"
                g.textSize = 12f
                g.setTextColor(accent)
                g.setPadding(dp(8), dp(4), dp(4), dp(4))
                g.setOnClickListener { customize() }
                headRow.addView(g)
            }
            box.addView(headRow)
            if (sub.isNotEmpty()) box.addView(hint(sub))
            val inner = flow()
            box.addView(inner)
            box.setOnDragListener(dropListener({ on -> paintBox(on) }) { k -> place(k, target, null) })
            return Pair(box, inner)
        }

        fun gap(): View = View(a).apply { minimumHeight = dp(8) }

        refreshBoard = {
            board.removeAllViews()

            val ex = extraAll()
            val m1 = Prefs.shapeParts(a, 1).filter { it in ex }
            val m2 = Prefs.shapeParts(a, 2).filter { it in ex }
            val extraNos = (3..4).filter { Prefs.shapeOn(a, it) }
            val mx = extraNos.associateWith { n -> Prefs.shapeParts(a, n).filter { it in ex } }
            val loose = ex.filter { k -> k !in m1 && k !in m2 && mx.values.none { k in it } }

            // ① clock, weather, date
            val (c1, f1) = card(
                "① Anything · first shape", "", 1, { customizeFirst() }
            ) {
                GradientDrawable().apply {
                    cornerRadius = dp(previewRadius(Prefs.mergeShape(a))).toFloat()
                    if (Prefs.shapeNoBg(a, 1)) {
                        setColor(0x00000000)
                    } else {
                        setColor(0x22808080)
                    }
                    setStroke(dp(1), 0x66808080)
                }
            }
            for (k in m1) f1.addView(itemChip(k, 1))
            if (m1.any { partOff(it) }) f1.addView(chip("Turn on the ⊘ off parts", false) {
                for (k in m1) if (partOff(k)) turnOn(k)
                TilesWidget.refresh(a)
                refreshBoard()
                rebuild()
            })
            if (m1.isEmpty()) f1.addView(hint("Drag anything here (icons, shortcuts, clock, weather, date), or tap them below."))
            board.addView(c1)
            board.addView(gap())

            // ② icons, dial, shortcuts
            val (c2, f2) = card(
                "② Anything · icons · dial · shortcuts", "", 2, { customizeShape(2) }
            ) { shapePreview(2) }
            for (k in m2) f2.addView(itemChip(k, 2))
            if (m2.any { partOff(it) }) f2.addView(chip("Turn on the ⊘ off parts", false) {
                for (k in m2) if (partOff(k)) turnOn(k)
                TilesWidget.refresh(a)
                refreshBoard()
                rebuild()
            })
            if (m2.isEmpty()) f2.addView(hint("Drag anything here (icons, dial circles, shortcuts, clock, weather, date), or tap them below."))
            board.addView(c2)
            board.addView(gap())

            // ③ and ④ the extra shapes (added with "Add merged shape")
            for (n in extraNos) {
                val parts = mx.getValue(n)
                val (cx, fx) = card(
                    "${shapeNumber(n)} Anything · extra shape", "", n, { customizeShape(n) }
                ) { shapePreview(n) }
                for (k in parts) fx.addView(itemChip(k, n))
                if (parts.any { partOff(it) }) fx.addView(chip("Turn on the ⊘ off parts", false) {
                    for (k in parts) if (partOff(k)) turnOn(k)
                    TilesWidget.refresh(a)
                    refreshBoard()
                    rebuild()
                })
                if (parts.isEmpty()) fx.addView(hint("Drag anything here, or tap an item below."))
                board.addView(cx)
                board.addView(gap())
            }

            board.addView(chip("🌸 Flower: inside, icon, opening", false) {
                FlowerMenu.show(a) { TilesWidget.rebuildAll(a.applicationContext); refreshBoard() }
            })
            board.addView(gap())

            // Loose items (also the place to drop something to take it out)
            val (c3, f3) = card("Loose items", "Drop here to take an item out of a shape.", 0, null) {
                GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(0x00000000)
                    setStroke(dp(1), 0x66808080)
                }
            }
            for (k in loose) f3.addView(itemChip(k, 0))
            if (loose.isEmpty()) f3.addView(hint("Everything is inside a shape."))
            // alpha166: every part of the box takes a drop (a chip or text under the finger would otherwise swallow it)
            val looseDrop = dropListener({ on -> c3.alpha = if (on) 0.6f else 1f }) { k -> place(k, 0, null) }
            fun wireDrop(v: View) {
                v.setOnDragListener(looseDrop)
                if (v is ViewGroup) for (i in 0 until v.childCount) wireDrop(v.getChildAt(i))
            }
            wireDrop(c3)
            board.addView(c3)

            // Quick moves for groups
            val quick = flow()
            quick.addView(chip("All dial → ②", Prefs.fastDialMerged(a)) {
                Prefs.setFastDialMerged(a, it)
                redraw()
                refreshBoard()
                board.post { rebuild() }
            })
            quick.addView(chip("All shortcuts → ②", Prefs.shortcutsMerged(a)) {
                Prefs.setShortcutsMerged(a, it)
                redraw()
                refreshBoard()
                board.post { rebuild() }
            })
            // A new merged shape (up to four shapes in all). It starts empty: drag or tap items into it.
            if (Prefs.extraShapes(a) < 2) {
                quick.addView(chip("＋ Add merged shape", false) {
                    Prefs.setExtraShapes(a, Prefs.extraShapes(a) + 1)
                    toast("Shape ${shapeNumber(Prefs.extraShapes(a) + 2)} added. Drag items onto it, or tap ⚙ Customize on it.")
                    redraw()
                    refreshBoard()
                    board.post { rebuild() }
                })
            }
            // Take everything out of every shape in one tap (nothing is deleted; drag or tap items to merge again)
            quick.addView(chip("Make all loose", false) {
                Prefs.setMerged(a, emptySet())
                Prefs.setMergeExtra(a, emptyList())
                for (n in 3..4) Prefs.setShapeParts(a, n, emptyList())
                toast("Everything is loose now")
                redraw()
                refreshBoard()
                board.post { rebuild() }
            })
            board.addView(quick)
        }

        // ---------------------------------------------------------------- Put it on the screen
        col.addView(title("Merge and combine"))
        col.addView(hint("Hold an item and drag it onto a shape. Tap an item to send it in or out. Drag onto another item to put it before that one. Tap ⚙ Customize to change a shape. Up to four shapes: use ＋ Add merged shape."))
        refreshBoard()
        col.addView(board)

        // Hiding (nothing is deleted; switch off to bring it back)
        col.addView(title("Hide"))
        val hideBox = flow()
        hideBox.addView(chip("Hide dial +", !Prefs.dialAdd(a)) {
            Prefs.setDialAdd(a, !it)
            redraw()
        })
        hideBox.addView(chip("Hide shortcuts +", !Prefs.quickAdd(a)) {
            Prefs.setQuickAdd(a, !it)
            redraw()
        })
        hideBox.addView(chip("Hide dial row", !Prefs.show(a, "dial")) {
            Prefs.setShow(a, "dial", !it)
            redraw()
        })
        col.addView(hideBox)
        col.addView(hint("Filled = hidden. Nothing is deleted; tap again to bring it back."))
    }
}

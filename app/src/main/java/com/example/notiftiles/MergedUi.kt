package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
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
 * The board has two shape cards and a tray of loose items:
 *   (1) the first shape holds clock, weather and date;
 *   (2) the second shape holds the icons (mic, pencil ...), the fast-dial circles and the shortcuts.
 *   Loose items stay where they are on the home screen.
 *
 * How you use it:
 *   - HOLD an item and DRAG it onto a shape card to merge it, back to the tray to take it out, or onto another item
 *     of shape (2) to put it just before that item (that is the order on the home screen).
 *   - TAP an item to send it into its shape, or out again.
 *   - TAP a shape's title to customize that shape (look, room, side by side, row).
 *
 * The saved values are exactly the ones the old switches wrote, so nothing else changes. Every change redraws the
 * home-screen widget at once. [rebuild] rebuilds the calling screen so every other control shows the new state.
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
            }
            return t
        }

        fun spinner(items: List<String>, sel: Int, pick: (Int) -> Unit): Spinner {
            val sp = Spinner(a)
            sp.adapter = ArrayAdapter(a, android.R.layout.simple_spinner_dropdown_item, items)
            sp.setSelection(sel)
            sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos != sel) pick(pos)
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
                    if (fromUser) save(p)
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
            "w_clear" -> "🧹 Clear / Read all"
            "w_where" -> "📍 Where to?"
            else -> when {
                isSlotKey(k, 'd') -> "📞 Dial ${(k[1] - '0') + 1}"
                isSlotKey(k, 'q') -> "🔗 Shortcut ${(k[1] - '0') + 1}: ${Prefs.quick(a, k[1] - '0')?.name ?: ""}"
                else -> k
            }
        }

        /** Every part the second shape can hold, in the order they are listed. Empty shortcut slots are left out. */
        fun extraAll(): List<String> =
            SET1 + listOf("w_mic", "w_edit", "w_gear", "w_note", "w_title", "w_count", "w_clear", "w_where") +
                (0 until Prefs.DIAL_SLOTS).map { "d$it" } +
                (0 until Prefs.QUICK_SLOTS).filter { Prefs.quick(a, it) != null }.map { "q$it" }

        // The board is rebuilt in place after every change.
        val board = LinearLayout(a)
        board.orientation = LinearLayout.VERTICAL

        lateinit var refreshBoard: () -> Unit

        /** Moves one item. target: 0 = loose (take out), 1 = first shape, 2 = second shape (before = put it just before that item). */
        fun place(k: String, target: Int, before: String?) {
            when (target) {
                0 -> {
                    // Loose: out of whichever shape it sits in
                    if (k in SET1) Prefs.setMerged(a, Prefs.merged(a) - k)
                    Prefs.setMergeExtra(a, Prefs.mergeExtra(a).filter { it != k })
                }
                1 -> if (k in SET1) {
                         // First shape (Prefs takes it out of the second shape by itself)
                         if (k !in Prefs.merged(a)) Prefs.setMerged(a, Prefs.merged(a) + k)
                     } else toast("${labelOf(k)} goes in the second shape")
                else -> {
                    // Second shape: it can hold any item, the clock, weather and date too (Prefs takes them out of the first shape)
                    val now = Prefs.mergeExtra(a).filter { it != k }
                    val i = if (before != null) now.indexOf(before) else -1
                    val out = if (i >= 0) now.toMutableList().apply { add(i, k) } else now + k
                    Prefs.setMergeExtra(a, out)
                }
            }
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

        /** One item: tap = send in or out, hold and drag = put it where you want. [shape] 0 loose, 1 or 2 = the shape it sits in. */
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
            t.text = labelOf(k)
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
            if (shape == 2) {
                // Drop an item of the second shape (or a loose one) on this chip: it goes just before it
                t.setOnDragListener(dropListener({ on -> t.alpha = if (on) 0.5f else 1f }) { dk -> place(dk, 2, k) })
            }
            return t
        }

        // ---------------------------------------------------------------- Customize dialogs
        fun showDialog(titleText: String, fill: (LinearLayout) -> Unit) {
            val body = LinearLayout(a)
            body.orientation = LinearLayout.VERTICAL
            body.setPadding(dp(20), dp(8), dp(20), dp(8))
            fill(body)
            val sv = ScrollView(a)
            sv.addView(body)
            AlertDialog.Builder(a)
                .setTitle(titleText)
                .setView(sv)
                .setPositiveButton("Done", null)
                .setOnDismissListener {
                    refreshBoard()
                    rebuild()
                }
                .show()
        }

        fun customizeFirst() {
            showDialog("First shape: clock, weather, date") { body ->
                body.addView(hint("Look of the shape that holds the clock, weather and date."))
                body.addView(title("Background shape"))
                val shapeNames = listOf("Same as the clock, weather and date boxes") + Look.SHAPES.map { it.second }
                body.addView(spinner(shapeNames, Prefs.mergeShape(a) + 1) { pos ->
                    Prefs.setMergeShape(a, pos - 1)
                    redraw()
                })
                val fl = flow()
                fl.addView(chip("Side by side (one line)", Prefs.mergeHoriz(a)) {
                    Prefs.setMergeHoriz(a, it)
                    redraw()
                })
                body.addView(fl)
                slider(body, { p -> "Room $p dp" }, 30, Prefs.mergeRoom(a)) { Prefs.setMergeRoom(a, it) }
                slider(body, { p -> "Space between parts $p dp" }, 30, Prefs.mergeGap(a)) { Prefs.setMergeGap(a, it) }
            }
        }

        fun customizeSecond() {
            showDialog("Second shape: anything") { body ->
                body.addView(title("Where it sits"))
                val rowKeys = listOf("new", "top", "head")
                body.addView(spinner(
                    listOf("In a new row under the top row", "In the top row", "In the Inbox row"),
                    rowKeys.indexOf(Prefs.merge2Row(a)).coerceAtLeast(0)
                ) { pos ->
                    Prefs.setMerge2Row(a, rowKeys[pos])
                    redraw()
                })
                body.addView(title("Background shape"))
                val shapeNames = listOf("Round pill (as before)") + Look.SHAPES.map { it.second }
                body.addView(spinner(shapeNames, Prefs.merge2Shape(a) + 1) { pos ->
                    Prefs.setMerge2Shape(a, pos - 1)
                    redraw()
                })
                val fl = flow()
                fl.addView(chip("Side by side (one line)", Prefs.merge2Horiz(a)) {
                    Prefs.setMerge2Horiz(a, it)
                    redraw()
                })
                body.addView(fl)
                val colorBtn = Button(a)
                colorBtn.isAllCaps = false
                colorBtn.textSize = 12f
                fun colorText() {
                    val cur = Prefs.merge2Color(a)
                    colorBtn.text = "Background colour: " + (if (cur == 0) "Auto (as before)" else String.format("#%06X", cur and 0xFFFFFF))
                }
                colorText()
                colorBtn.setOnClickListener {
                    ColorPicker.show(a, "Shape background colour", Prefs.merge2Color(a), true) { v ->
                        Prefs.setMerge2Color(a, v)
                        redraw()
                        colorText()
                    }
                }
                body.addView(colorBtn)
                slider(body, { p -> "Strength $p%" }, 100, Prefs.merge2Alpha(a)) { Prefs.setMerge2Alpha(a, it) }
                slider(body, { p -> "Room $p dp" }, 30, Prefs.merge2Room(a)) { Prefs.setMerge2Room(a, it) }
                body.addView(hint("Strength 0 = no background."))
                body.addView(title("Icons and text inside"))
                val icolBtn = Button(a)
                icolBtn.isAllCaps = false
                icolBtn.textSize = 12f
                fun icolText() {
                    val cur = Prefs.merge2IconColor(a)
                    icolBtn.text = "Icon and text colour: " + (if (cur == 0) "Auto (readable on the shape)" else String.format("#%06X", cur and 0xFFFFFF))
                }
                icolText()
                icolBtn.setOnClickListener {
                    ColorPicker.show(a, "Icon and text colour", Prefs.merge2IconColor(a), true) { v ->
                        Prefs.setMerge2IconColor(a, v)
                        redraw()
                        icolText()
                    }
                }
                body.addView(icolBtn)
                slider(body, { p -> "Icon and text size ${50 + p}%" }, 150, Prefs.merge2IconSize(a) - 50) { Prefs.setMerge2IconSize(a, 50 + it) }
                slider(body, { p -> "Space between the parts +$p dp" }, 30, Prefs.merge2Gap(a)) { Prefs.setMerge2Gap(a, it) }
                body.addView(hint("Auto picks a colour you can read on the shape's colour. The colour of a single part (Look & colors) still wins for that part."))
            }
        }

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

            val m1 = SET1.filter { it in Prefs.merged(a) }
            val ex = extraAll()
            val m2 = Prefs.mergeExtra(a).filter { it in ex }
            val loose = ex.filter { it !in m1 && it !in m2 }

            // ① clock, weather, date
            val (c1, f1) = card(
                "① Clock · weather · date", "", 1, { customizeFirst() }
            ) {
                GradientDrawable().apply {
                    cornerRadius = dp(previewRadius(Prefs.mergeShape(a))).toFloat()
                    setColor(0x22808080)
                    setStroke(dp(1), 0x66808080)
                }
            }
            for (k in m1) f1.addView(itemChip(k, 1))
            if (m1.isEmpty()) f1.addView(hint("Drag the clock, weather or date here, or tap them below."))
            if (m1.size == 1) f1.addView(hint("Add one more to make a merged shape."))
            board.addView(c1)
            board.addView(gap())

            // ② icons, dial, shortcuts
            val (c2, f2) = card(
                "② Anything · icons · dial · shortcuts", "", 2, { customizeSecond() }
            ) {
                val base = Prefs.merge2Color(a)
                val g = GradientDrawable()
                g.cornerRadius = dp(previewRadius(Prefs.merge2Shape(a))).toFloat()
                if (base != 0) {
                    val al = (android.graphics.Color.alpha(base) * Prefs.merge2Alpha(a) / 100).coerceIn(0, 255)
                    g.setColor((al shl 24) or (base and 0xFFFFFF))
                } else {
                    g.setColor(0x22808080)
                }
                g.setStroke(dp(1), 0x66808080)
                g
            }
            for (k in m2) f2.addView(itemChip(k, 2))
            if (m2.isEmpty()) f2.addView(hint("Drag anything here (icons, dial circles, shortcuts, clock, weather, date), or tap them below."))
            board.addView(c2)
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
            // Take everything out of both shapes in one tap (nothing is deleted; drag or tap items to merge again)
            quick.addView(chip("Make all loose", false) {
                Prefs.setMerged(a, emptySet())
                Prefs.setMergeExtra(a, emptyList())
                toast("Everything is loose now")
                redraw()
                refreshBoard()
                board.post { rebuild() }
            })
            board.addView(quick)
        }

        // ---------------------------------------------------------------- Put it on the screen
        col.addView(title("Merge and combine"))
        col.addView(hint("Hold an item and drag it onto a shape. Tap an item to send it in or out. Drag onto another item to put it before that one. Tap ⚙ Customize to change a shape."))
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

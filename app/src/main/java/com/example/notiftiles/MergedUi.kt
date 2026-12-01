package com.example.notiftiles

import android.app.Activity
import android.graphics.Typeface
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView

/**
 * The "Merged widgets" panel. One piece of code shown in two places (Settings > Merged widgets, and the pencil >
 * Arrange & resize), so both always show the same switches and write the same saved values.
 *
 *  - Fast dial: merge the circles into the one shape, hide the + circles, hide the whole row.
 *  - Clock, weather and date in one shape.
 *  - Icons, fast dial and shortcuts in one shape: which parts, side by side or stacked, which row, its own look.
 *
 * Every change redraws the home-screen widget at once. [rebuild] rebuilds the calling screen so every switch shows the new state.
 */
object MergedUi {

    fun addTo(a: Activity, col: LinearLayout, afterChange: () -> Unit, rebuild: () -> Unit) {
        val d = a.resources.displayMetrics.density
        fun dp(n: Int): Int = (n * d).toInt()
        fun redraw() {
            TilesWidget.rebuildAll(a.applicationContext)
            afterChange()
        }

        fun title(t: String): View = TextView(a).apply {
            text = t
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(16), 0, dp(4))
        }

        fun hint(t: String): View = TextView(a).apply {
            text = t
            textSize = 12f
            alpha = 0.7f
            setPadding(0, 0, 0, dp(6))
        }

        fun sw(label: String, on: Boolean, change: (Boolean) -> Unit): View {
            val s = Switch(a)
            s.text = label
            s.isChecked = on
            s.setPadding(0, dp(6), 0, dp(6))
            s.setOnCheckedChangeListener { _, v -> change(v) }
            return s
        }

        fun slider(label: (Int) -> String, max: Int, cur: Int, save: (Int) -> Unit) {
            val lab = TextView(a)
            lab.textSize = 12f
            lab.alpha = 0.7f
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
            col.addView(lab)
            col.addView(bar)
        }

        fun spinner(items: List<String>, sel: Int, pick: (Int) -> Unit) {
            val sp = Spinner(a)
            sp.adapter = ArrayAdapter(a, android.R.layout.simple_spinner_dropdown_item, items)
            sp.setSelection(sel)
            sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos != sel) pick(pos)
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            col.addView(sp)
        }

        // ---------------------------------------------------------------- Fast dial
        col.addView(title("Fast dial"))
        col.addView(sw("Merge the fast-dial circles into the icons shape", Prefs.fastDialMerged(a)) {
            Prefs.setFastDialMerged(a, it)
            redraw()
            rebuild()
        })
        col.addView(hint("The filled fast-dial circles join the icons shape (third block below), so one shape holds your fast dial and the icons. An empty place never shows a + inside the shape."))
        col.addView(sw("Merge the shortcut circles into the icons shape", Prefs.shortcutsMerged(a)) {
            Prefs.setShortcutsMerged(a, it)
            redraw()
            rebuild()
        })
        col.addView(sw("Hide the + (Add) circles in the fast-dial row", !Prefs.dialAdd(a)) {
            Prefs.setDialAdd(a, !it)
            redraw()
        })
        col.addView(sw("Hide the + (Add) circle in the shortcuts row", !Prefs.quickAdd(a)) {
            Prefs.setQuickAdd(a, !it)
            redraw()
        })
        col.addView(sw("Hide the whole fast-dial row", !Prefs.show(a, "dial")) {
            Prefs.setShow(a, "dial", !it)
            redraw()
        })
        col.addView(hint("Nothing is deleted: switch it off to bring it back. Hiding the row also hides fast-dial circles that sit in the merged shape."))

        // ---------------------------------------------------------------- Clock, weather, date
        col.addView(title("Clock, weather and date in one shape"))
        col.addView(hint("Switch on two or more to show them together in one shape."))
        val names = listOf("clock" to "Clock", "weather" to "Weather", "date" to "Date")
        for ((k, label) in names) {
            col.addView(sw(label, k in Prefs.merged(a)) { v ->
                val now = Prefs.merged(a)
                Prefs.setMerged(a, if (v) now + k else now - k)
                redraw()
            })
        }
        col.addView(sw("Side by side (one line) instead of one under the other", Prefs.mergeHoriz(a)) {
            Prefs.setMergeHoriz(a, it)
            redraw()
        })

        // ---------------------------------------------------------------- Icons, fast dial, shortcuts
        col.addView(title("Icons, fast dial and shortcuts in one shape"))
        col.addView(hint("Switch on every part you want inside this shape. It is the pill that holds the mic, pencil, notes and so on."))
        val extraItems = listOf(
            "w_mic" to "Mic",
            "w_edit" to "Pencil ✎",
            "w_gear" to "Settings gear",
            "w_note" to "+ Note",
            "w_title" to "Inbox title",
            "w_count" to "Count badge",
            "w_clear" to "Clear all / Read all",
            "w_where" to "Where to? box"
        ) + (0 until Prefs.DIAL_SLOTS).map { "d$it" to "Fast dial ${it + 1}" } +
            (0 until Prefs.QUICK_SLOTS).mapNotNull { i ->
                Prefs.quick(a, i)?.let { q -> "q$i" to "Shortcut ${i + 1}: ${q.name}" }
            }
        val extraNow = Prefs.mergeExtra(a)
        for ((k, label) in extraItems) {
            col.addView(sw(label, k in extraNow) { v ->
                val now = Prefs.mergeExtra(a)
                Prefs.setMergeExtra(a, if (v) now + k else now - k)
                redraw()
                rebuild()
            })
        }
        col.addView(sw("Side by side (one line) instead of one under the other", Prefs.merge2Horiz(a)) {
            Prefs.setMerge2Horiz(a, it)
            redraw()
        })
        col.addView(hint("Where this shape sits (normal rows layout):"))
        val rowKeys = listOf("new", "top", "head")
        spinner(
            listOf("In a new row under the top row", "In the top row", "In the Inbox row"),
            rowKeys.indexOf(Prefs.merge2Row(a)).coerceAtLeast(0)
        ) { pos ->
            Prefs.setMerge2Row(a, rowKeys[pos])
            redraw()
        }

        // ---------------------------------------------------------------- Look of that shape
        col.addView(title("Look of the icons and fast dial shape"))
        col.addView(hint("Shape of its background:"))
        val shapeNames = listOf("As before (round pill)") + Look.SHAPES.map { it.second }
        spinner(shapeNames, Prefs.merge2Shape(a) + 1) { pos ->
            Prefs.setMerge2Shape(a, pos - 1)
            redraw()
        }
        val cur = Prefs.merge2Color(a)
        val colorBtn = Button(a)
        colorBtn.text = "Background colour: " + (if (cur == 0) "Auto (as before)" else String.format("#%06X", cur and 0xFFFFFF))
        colorBtn.setOnClickListener {
            ColorPicker.show(a, "Shape background colour", Prefs.merge2Color(a), true) { v ->
                Prefs.setMerge2Color(a, v)
                redraw()
                rebuild()
            }
        }
        col.addView(colorBtn)
        slider({ p -> "Background strength: $p% (0 = no background)" }, 100, Prefs.merge2Alpha(a)) { Prefs.setMerge2Alpha(a, it) }
        slider({ p -> "Room inside the shape: $p dp (between its edge and the parts)" }, 30, Prefs.merge2Room(a)) { Prefs.setMerge2Room(a, it) }
        col.addView(hint("Space between the parts (side by side) is the \"Space between the parts\" slider in Arrange & resize."))
    }
}

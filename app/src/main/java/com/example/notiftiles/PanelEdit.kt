package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/**
 * Panel edit mode: tap a part of the panel (title, count, + Note, Clear all, mic, pencil, refresh, gear)
 * and a small sheet opens with just that part's options: show / hide, size, colour, emoji, animation, reset.
 * Everything here uses the same saved settings as Settings, so both always agree.
 */
object PanelEdit {
    class Part(val key: String, val label: String, val show: String, val grp: String, val emoji: String?, val anim: String?, val emojiE: String? = null)

    val PARTS = listOf(
        Part("title", "Inbox title", "p_title", "head", "inbox", null, "inbox_e"),
        Part("back", "‹ Back button", "p_back", "head", null, null),
        Part("badge", "Count", "p_badge", "small", null, null),
        Part("note", "+ Note", "p_note", "hdr", "note", "note", "note_e"),
        Part("clear", "Clear all", "p_clear", "clear", "clear", "clear", "clear_e"),
        Part("mic", "Mic", "p_mic", "hdr", "mic", "mic", "mic_e"),
        Part("edit", "Pencil", "p_edit", "hdr", "edit", "edit"),
        Part("refresh", "Refresh", "p_refresh", "hdr", "reset", "refresh"),
        Part("gear", "Settings gear", "p_gear", "gear", "gear", "gear")
    )

    /** Opens the sheet for the part called [key]. [changed] runs after every change (the panel redraws itself). */
    fun open(act: Activity, key: String, changed: () -> Unit) {
        val p = PARTS.firstOrNull { it.key == key } ?: return
        val d = act.resources.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(12), dp(20), dp(4))
        var dlg: AlertDialog? = null
        fun done() { dlg?.dismiss(); changed() }

        // Show / hide
        val sw = Switch(act)
        sw.text = "Show " + p.label
        sw.textSize = 16f
        sw.isChecked = Prefs.showItem(act, p.show)
        sw.setOnCheckedChangeListener { _, on ->
            Prefs.setShowItem(act, p.show, on)
            TilesWidget.rebuildAll(act.applicationContext)
            done()
        }
        box.addView(sw)

        // Size
        val sizeRow = LinearLayout(act)
        sizeRow.orientation = LinearLayout.HORIZONTAL
        sizeRow.gravity = Gravity.CENTER_VERTICAL
        sizeRow.setPadding(0, dp(12), 0, 0)
        val sizeLabel = TextView(act)
        sizeLabel.text = "Size  " + Prefs.grpSize(act, p.grp) + "%"
        sizeLabel.textSize = 16f
        sizeRow.addView(sizeLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        fun step(txt: String, delta: Int) {
            val b = Button(act)
            b.text = txt
            b.isAllCaps = false
            b.setOnClickListener {
                val v = (Prefs.grpSize(act, p.grp) + delta).coerceIn(60, 220)
                Prefs.setGrpSize(act, p.grp, v)
                done()
            }
            sizeRow.addView(b)
        }
        step("−", -10)
        step("+", 10)
        box.addView(sizeRow)

        fun action(label: String, run: () -> Unit) {
            val b = Button(act)
            b.text = label
            b.isAllCaps = false
            b.setOnClickListener { run() }
            box.addView(b)
        }

        // Colour
        action("Colour…") {
            dlg?.dismiss()
            ColorPicker.show(act, p.label + " colour", Prefs.grpColor(act, p.grp), true) { c ->
                Prefs.setGrpColor(act, p.grp, c)
                changed()
            }
        }

        // Emoji
        val slot = p.emoji?.let { k -> EmojiPicker.SLOTS.firstOrNull { it.key == k } }
        if (slot != null) action("Emoji…") {
            dlg?.dismiss()
            EmojiPicker.pick(act, slot) { changed() }
        }

        val slotE = p.emojiE?.let { k -> EmojiPicker.SLOTS.firstOrNull { it.key == k } }
        if (slotE != null) action("Emoji when the inbox is empty…") {
            dlg?.dismiss()
            EmojiPicker.pick(act, slotE) { changed() }
        }

        // Animation
        val el = p.anim?.let { k -> Alive.ELEMENTS.firstOrNull { it.key == k } }
        if (el != null) action("Animation…") {
            dlg?.dismiss()
            val styles = el.styles + ("off" to "Off")
            AlertDialog.Builder(act)
                .setTitle(p.label + " animation")
                .setItems(styles.map { it.second }.toTypedArray()) { _, i ->
                    Prefs.setAnimStyle(act, el.key, styles[i].first)
                    changed()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // Reset this part only
        action("Reset this part") {
            Prefs.setGrpSize(act, p.grp, 100)
            Prefs.setGrpColor(act, p.grp, 0)
            if (p.emoji != null) Prefs.setEmojiOf(act, p.emoji, "")
            if (p.emojiE != null) Prefs.setEmojiOf(act, p.emojiE, "")
            if (p.anim != null) Prefs.setAnimStyle(act, p.anim, "")
            Prefs.setShowItem(act, p.show, p.show !in setOf("p_mic", "p_edit", "p_refresh"))
            TilesWidget.rebuildAll(act.applicationContext)
            done()
        }

        val note = TextView(act)
        note.text = "Size and colour are shared by the parts of the same kind (for example + Note, mic, pencil and refresh)."
        note.textSize = 12f
        note.alpha = 0.7f
        note.setPadding(0, dp(8), 0, 0)
        box.addView(note)

        val built = AlertDialog.Builder(act)
            .setTitle(p.label)
            .setView(box)
            .setNegativeButton("Close", null)
            .create()
        dlg = built
        built.show()
    }

    // ------------------------------------------------------------------ The widget's own items (opened by a tap in Move)

    /** What one widget item can change. [scale] = key of its size (50-250%), [color] = key of its colour, [emoji] / [anim] as in the panel. */
    class WPart(
        val label: String, val scale: String, val color: String?, val emoji: String?, val anim: String?,
        val on: ((Activity) -> Boolean)?, val setOn: ((Activity, Boolean) -> Unit)?,
        val emojiE: String? = null
    )

    private fun topShow(k: String): Pair<(Activity) -> Boolean, (Activity, Boolean) -> Unit> =
        Pair({ a: Activity -> Prefs.show(a, k) }, { a: Activity, v: Boolean -> Prefs.setShow(a, k, v) })

    private fun hdrShow(k: String): Pair<(Activity) -> Boolean, (Activity, Boolean) -> Unit> =
        Pair({ a: Activity -> Prefs.showItem(a, k) }, { a: Activity, v: Boolean -> Prefs.setShowItem(a, k, v) })

    private fun wpart(key: String): WPart? {
        val clock = topShow("clock"); val weather = topShow("weather"); val date = topShow("date"); val maps = topShow("maps")
        val title = hdrShow("w_title"); val count = hdrShow("w_count"); val mic = hdrShow("w_mic")
        val note = hdrShow("w_note"); val clear = hdrShow("w_clear"); val gear = hdrShow("w_gear")
        return when (key) {
            "clock" -> WPart("Clock", "w_clock", "clock", null, null, clock.first, clock.second)
            "weather" -> WPart("Weather", "w_weather", "weather", null, null, weather.first, weather.second)
            "date" -> WPart("Date", "w_date", "date", null, null, date.first, date.second)
            "maps" -> WPart("Where to? box", "w_where", "where", "pin", null, maps.first, maps.second)
            "title" -> WPart("Inbox title", "w_title", "title", "inbox", null, title.first, title.second, "inbox_e")
            "count" -> WPart("Count badge", "w_count", null, null, null, count.first, count.second)
            "mic" -> WPart("Mic", "w_mic", "mic", "mic", "mic", mic.first, mic.second, "mic_e")
            "note" -> WPart("+ Note", "w_note", "note", "note", "note", note.first, note.second, "note_e")
            "clear" -> WPart("Clear all", "w_clear", "clear", "clear", "clear", clear.first, clear.second, "clear_e")
            "gear" -> WPart("Settings gear", "w_gear", "gear", "gear", "gear", gear.first, gear.second)
            // the pencil stays on: it is the way back to this screen and to Reset
            "edit" -> WPart("Pencil", "w_edit", "edit", "edit", "edit", null, null)
            "refresh" -> WPart("Refresh icon", "w_refresh", "refresh", "reset", "refresh", { a -> Prefs.refreshShow(a) }, { a, v -> Prefs.setRefreshShow(a, v) })
            "merge", "merge2", "merge3", "merge4" -> WPart("Merged shape", "w_" + key, "merge", null, null, null, null)
            else -> when {
                key.startsWith("d") && key.length <= 3 -> WPart("Fast-dial circle " + ((key.drop(1).toIntOrNull() ?: 0) + 1), key, null, null, null, null, null)
                key.startsWith("q") && key.length <= 3 -> WPart("Shortcut circle " + ((key.drop(1).toIntOrNull() ?: 0) + 1), key, null, null, null, null, null)
                else -> null
            }
        }
    }

    /** Opens the small sheet of one widget item: show / hide, size, colour, emoji, animation. [changed] runs after each change. */
    fun openWidget(act: Activity, key: String, changed: () -> Unit) {
        val p = wpart(key) ?: return
        val d = act.resources.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(12), dp(20), dp(4))
        var dlg: AlertDialog? = null
        fun done() { dlg?.dismiss(); changed() }

        if (p.on != null && p.setOn != null) {
            val sw = Switch(act)
            sw.text = "Show " + p.label
            sw.textSize = 16f
            sw.isChecked = p.on.invoke(act)
            sw.setOnCheckedChangeListener { _, v ->
                p.setOn.invoke(act, v)
                done()
            }
            box.addView(sw)
        }

        val sizeRow = LinearLayout(act)
        sizeRow.orientation = LinearLayout.HORIZONTAL
        sizeRow.gravity = Gravity.CENTER_VERTICAL
        sizeRow.setPadding(0, dp(12), 0, 0)
        val sizeLabel = TextView(act)
        sizeLabel.text = "Size  " + Prefs.itemScale(act, p.scale) + "%"
        sizeLabel.textSize = 16f
        sizeRow.addView(sizeLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        fun step(txt: String, delta: Int) {
            val b = Button(act)
            b.text = txt
            b.isAllCaps = false
            b.setOnClickListener {
                Prefs.setItemScale(act, p.scale, Prefs.itemScale(act, p.scale) + delta)
                done()
            }
            sizeRow.addView(b)
        }
        step("−", -10)
        step("+", 10)
        box.addView(sizeRow)

        fun action(label: String, run: () -> Unit) {
            val b = Button(act)
            b.text = label
            b.isAllCaps = false
            b.setOnClickListener { run() }
            box.addView(b)
        }

        if (p.color != null) action("Colour…") {
            dlg?.dismiss()
            ColorPicker.show(act, p.label + " colour", Prefs.partColor(act, p.color), true) { c ->
                Prefs.setPartColor(act, p.color, c)
                changed()
            }
        }
        val slot = p.emoji?.let { k -> EmojiPicker.SLOTS.firstOrNull { it.key == k } }
        if (slot != null) action("Emoji…") {
            dlg?.dismiss()
            EmojiPicker.pick(act, slot) { changed() }
        }
        val slotE = p.emojiE?.let { k -> EmojiPicker.SLOTS.firstOrNull { it.key == k } }
        if (slotE != null) action("Emoji when the inbox is empty…") {
            dlg?.dismiss()
            EmojiPicker.pick(act, slotE) { changed() }
        }
        val el = p.anim?.let { k -> Alive.ELEMENTS.firstOrNull { it.key == k } }
        if (el != null) action("Animation…") {
            dlg?.dismiss()
            val styles = el.styles + ("off" to "Off")
            AlertDialog.Builder(act)
                .setTitle(p.label + " animation")
                .setItems(styles.map { it.second }.toTypedArray()) { _, i ->
                    Prefs.setAnimStyle(act, el.key, styles[i].first)
                    changed()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        // The "Updated 1:18 AM" line sits under the refresh icon
        if (key == "refresh") {
            val sw2 = Switch(act)
            sw2.text = "Show the Updated line"
            sw2.textSize = 16f
            sw2.isChecked = Weather.showUpdated(act)
            sw2.setOnCheckedChangeListener { _, v ->
                Weather.setShowUpdated(act, v)
                TilesWidget.rebuildAll(act.applicationContext)
                done()
            }
            box.addView(sw2)
            action("Updated line colour…") {
                dlg?.dismiss()
                ColorPicker.show(act, "Updated line colour", Prefs.partColor(act, "updated"), true) { c ->
                    Prefs.setPartColor(act, "updated", c)
                    changed()
                }
            }
        }
        action("Reset this item") {
            Prefs.setItemScale(act, p.scale, 100)
            if (p.color != null) Prefs.setPartColor(act, p.color, 0)
            if (p.emoji != null) Prefs.setEmojiOf(act, p.emoji, "")
            if (p.emojiE != null) Prefs.setEmojiOf(act, p.emojiE, "")
            if (p.anim != null) Prefs.setAnimStyle(act, p.anim, "")
            TilesWidget.rebuildAll(act.applicationContext)
            done()
        }
        val note = TextView(act)
        note.text = "Drag to move it. Size is only for this item."
        note.textSize = 12f
        note.alpha = 0.7f
        note.setPadding(0, dp(8), 0, 0)
        box.addView(note)

        val built = AlertDialog.Builder(act).setTitle(p.label).setView(box).setNegativeButton("Close", null).create()
        dlg = built
        built.show()
    }

    // ------------------------------------------------------------------ Message tiles (panel and widget)

    /** What shows on a message tile, and the size of its texts. [changed] runs after each change. */
    fun openTiles(act: Activity, changed: () -> Unit) {
        val d = act.resources.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(12), dp(20), dp(4))
        var dlg: AlertDialog? = null
        fun done() { dlg?.dismiss(); changed() }

        fun head(t: String) {
            val h = TextView(act)
            h.text = t
            h.textSize = 15f
            h.setTypeface(h.typeface, Typeface.BOLD)
            h.setPadding(0, dp(10), 0, dp(2))
            box.addView(h)
        }
        fun sw(label: String, key: String) {
            val s = Switch(act)
            s.text = label
            s.textSize = 15f
            s.isChecked = Prefs.showItem(act, key)
            s.setOnCheckedChangeListener { _, v ->
                Prefs.setShowItem(act, key, v)
                TilesWidget.rebuildAll(act.applicationContext)
                done()
            }
            box.addView(s)
        }
        fun size(label: String, grp: String) {
            val row = LinearLayout(act)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val t = TextView(act)
            t.text = label + "  " + Prefs.grpSize(act, grp) + "%"
            t.textSize = 15f
            row.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            for ((txt, delta) in listOf("−" to -10, "+" to 10)) {
                val b = Button(act)
                b.text = txt
                b.isAllCaps = false
                b.setOnClickListener {
                    Prefs.setGrpSize(act, grp, (Prefs.grpSize(act, grp) + delta).coerceIn(60, 220))
                    done()
                }
                row.addView(b)
            }
            box.addView(row)
        }

        head("Panel tiles")
        sw("App icon", "p_icon")
        sw("Count badge", "p_cnt")
        sw("Message title", "p_title_t")
        sw("Message text", "p_text")
        head("Widget tiles")
        sw("App name", "t_app")
        sw("Count badge", "t_cnt")
        sw("Message title", "t_title")
        sw("Message text", "t_text")
        head("Wording")
        val wb = Button(act)
        wb.text = "Empty-inbox wording…"
        wb.isAllCaps = false
        wb.setOnClickListener {
            dlg?.dismiss()
            val et = android.widget.EditText(act)
            et.setText(Prefs.emptyText(act))
            AlertDialog.Builder(act)
                .setTitle("Empty-inbox wording")
                .setView(et)
                .setPositiveButton("Save") { _, _ ->
                    Prefs.setEmptyText(act, et.text.toString())
                    TilesWidget.rebuildAll(act.applicationContext)
                    changed()
                }
                .setNeutralButton("Default") { _, _ ->
                    Prefs.setEmptyText(act, "")
                    TilesWidget.rebuildAll(act.applicationContext)
                    changed()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        box.addView(wb)
        head("Text size")
        size("Titles", "title")
        size("Message text", "text")
        size("Small text (app names)", "small")

        val built = AlertDialog.Builder(act).setTitle("Message tiles").setView(box).setNegativeButton("Close", null).create()
        dlg = built
        built.show()
    }

    /** Panel edit mode: one list of every home-screen widget part; tapping one opens its own sheet (same as tapping it in Move). */
    fun openWidgetList(act: Activity, changed: () -> Unit) {
        val d = act.resources.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(12), dp(20), dp(4))
        var dlg: AlertDialog? = null
        fun item(label: String, key: String) {
            val b = Button(act)
            b.text = label
            b.isAllCaps = false
            b.setOnClickListener {
                dlg?.dismiss()
                openWidget(act, key) { TilesWidget.rebuildAll(act.applicationContext); changed() }
            }
            box.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        fun head(t: String) {
            val h = TextView(act)
            h.text = t
            h.textSize = 15f
            h.setTypeface(h.typeface, Typeface.BOLD)
            h.setPadding(0, dp(10), 0, dp(2))
            box.addView(h)
        }
        head("Top row")
        item("Clock", "clock"); item("Weather", "weather"); item("Date", "date"); item("Where to? box", "maps")
        head("Inbox row")
        item("Inbox title", "title"); item("Count badge", "count"); item("Mic", "mic"); item("+ Note", "note")
        item("Clear all", "clear"); item("Pencil", "edit"); item("Settings gear", "gear"); item("Refresh icon", "refresh")
        head("Circles")
        for (i in 0 until Prefs.DIAL_SLOTS) item("Fast-dial circle " + (i + 1), "d$i")
        for (i in 0 until Prefs.QUICK_SLOTS) item("Shortcut circle " + (i + 1), "q$i")
        head("Merged shapes")
        item("Merged shape \u2460", "merge"); item("Merged shape \u2461", "merge2")
        for (n in 3..(2 + Prefs.extraShapes(act))) item("Merged shape " + (if (n == 3) "\u2462" else "\u2463"), "merge$n")
        val more = Button(act)
        more.text = "Merged widgets board (what goes in each shape, look, position)\u2026"
        more.isAllCaps = false
        more.setOnClickListener {
            dlg?.dismiss()
            act.startActivity(android.content.Intent(act, ArrangeActivity::class.java))
        }
        box.addView(more, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        val sv = android.widget.ScrollView(act)
        sv.addView(box)
        val built = AlertDialog.Builder(act).setTitle("Widget parts").setView(sv).setNegativeButton("Close", null).create()
        dlg = built
        built.show()
    }

    /** The banner shown at the top of the panel in edit mode. */
    fun banner(act: Activity, onTiles: () -> Unit, onDone: () -> Unit, onWidget: (() -> Unit)? = null): View {
        val d = act.resources.displayMetrics.density
        val row = LinearLayout(act)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
        row.setBackgroundColor(0x33FFB300)
        val t = TextView(act)
        t.text = "Edit mode: tap a part to change it"
        t.textSize = 14f
        t.setTypeface(t.typeface, Typeface.BOLD)
        row.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val tiles = Button(act)
        tiles.text = "Tiles"
        tiles.isAllCaps = false
        tiles.setOnClickListener { onTiles() }
        row.addView(tiles)
        if (onWidget != null) {
            val wd = Button(act)
            wd.text = "Widget"
            wd.isAllCaps = false
            wd.setOnClickListener { onWidget() }
            row.addView(wd)
        }
        val done = Button(act)
        done.text = "Done"
        done.isAllCaps = false
        done.setOnClickListener { onDone() }
        row.addView(done)
        return row
    }
}

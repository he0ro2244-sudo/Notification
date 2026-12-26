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

    /** The size key (width / height / size sliders) of a part as a merged shape lists it (w_mic, w_where, q0 ...); null if unknown. */
    fun scaleKeyOf(shapeKey: String): String? {
        val k = when {
            shapeKey == "w_where" -> "maps"
            shapeKey.startsWith("w_") -> shapeKey.drop(2)
            else -> shapeKey
        }
        return wpart(k)?.scale
    }

    private fun wpart(key: String): WPart? {
        val clock = topShow("clock"); val weather = topShow("weather"); val date = topShow("date"); val maps = topShow("maps")
        val title = hdrShow("w_title"); val count = hdrShow("w_count"); val bell = hdrShow("w_bell"); val mic = hdrShow("w_mic")
        val note = hdrShow("w_note"); val clear = hdrShow("w_clear"); val gear = hdrShow("w_gear")
        return when (key) {
            "clock" -> WPart("Clock", "w_clock", "clock", null, null, clock.first, clock.second)
            "weather" -> WPart("Weather", "w_weather", "weather", null, null, weather.first, weather.second)
            "date" -> WPart("Date", "w_date", "date", null, null, date.first, date.second)
            "maps" -> WPart("Where to? box", "w_where", "where", "pin", null, maps.first, maps.second)
            "title" -> WPart("Inbox title", "w_title", "title", "inbox", null, title.first, title.second, "inbox_e")
            "count" -> WPart("Count badge", "w_count", "count", null, null, count.first, count.second)
            "bell" -> WPart("Reminder bell", "w_bell", "bell", null, null, bell.first, bell.second)
            "mic" -> WPart("Mic", "w_mic", "mic", "mic", "mic", mic.first, mic.second, "mic_e")
            "note" -> WPart("+ Note", "w_note", "note", "note", "note", note.first, note.second, "note_e")
            "clear" -> WPart("Clear all", "w_clear", "clear", "clear", "clear", clear.first, clear.second, "clear_e")
            "gear" -> WPart("Settings gear", "w_gear", "gear", "gear", "gear", gear.first, gear.second)
            // the pencil stays on: it is the way back to this screen and to Reset
            "edit" -> WPart("Pencil", "w_edit", "edit", "edit", "edit", null, null)
            "refresh" -> WPart("Refresh icon", "w_refresh", "refresh", "reset", "refresh", { a -> Prefs.refreshShow(a) }, { a, v -> Prefs.setRefreshShow(a, v) })
            "updated" -> WPart("Updated line", "w_updated", "updated", null, null, null, null)
            "merge", "merge2", "merge3", "merge4" -> WPart("Merged shape", "w_" + key, "merge", null, null, null, null)
            else -> when {
                key.startsWith("d") && key.length <= 3 -> WPart("Fast-dial circle " + ((key.drop(1).toIntOrNull() ?: 0) + 1), key, null, null, null, null, null)
                key.startsWith("q") && key.length <= 3 -> WPart("Shortcut circle " + ((key.drop(1).toIntOrNull() ?: 0) + 1), key, null, null, null, null, null)
                else -> null
            }
        }
    }

    /** The name of a part, for the list shown when a merged shape is tapped. */
    fun labelOf(key: String): String = wpart(key)?.label ?: key

    private val ALL_WKEYS = listOf("clock", "weather", "date", "maps", "title", "count", "bell", "mic", "note", "clear", "gear", "refresh")

    /** The widget parts that are switched off right now, as (key, label): the pencil's Add offers to switch them back on. */
    fun hiddenWidgetParts(act: Activity): List<Pair<String, String>> = ALL_WKEYS.mapNotNull { k ->
        val p = wpart(k)
        if (p != null && p.on != null && !p.on.invoke(act)) Pair(k, p.label) else null
    }

    /** Switches one hidden widget part back on. */
    fun showWidgetPart(act: Activity, key: String) {
        val p = wpart(key) ?: return
        p.setOn?.invoke(act, true)
        TilesWidget.rebuildAll(act.applicationContext)
    }

    /** Opens the small sheet of one widget item: show / hide, size, colour, emoji, animation. [changed] runs after each change. */
    fun openWidget(act: Activity, key: String, liveCb: (() -> Unit)? = null, startDirty: Boolean = false, changed: () -> Unit) {
        val p = wpart(key) ?: return
        // v1.1.210: from Move the widget is already on screen (it is redrawn through [liveCb]); from the panel a small live copy rides on the sheet
        val strip = if (liveCb == null) LiveSheet.Strip(act) else null
        val d = act.resources.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(12), dp(20), dp(4))
        var dlg: AlertDialog? = null
        var dirty = startDirty
        fun done() { dirty = false; dlg?.dismiss(); changed() }
        fun live() { dirty = true; LiveSheet.tick(act, strip, liveCb, 40) }

        if (p.on != null && p.setOn != null) {
            val sw = Switch(act)
            sw.text = "Show " + p.label
            sw.textSize = 16f
            sw.isChecked = p.on.invoke(act)
            sw.setOnCheckedChangeListener { _, v ->
                p.setOn.invoke(act, v)
                live()   // v1.1.214: the sheet stays open and the widget follows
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
                sizeLabel.text = "Size  " + Prefs.itemScale(act, p.scale) + "%"
                dirty = true
                LiveSheet.tick(act, strip, liveCb, 40)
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


        // ---- Space and alignment (v1.1.205): live sliders; the panel / Move screen redraws when this sheet closes
        fun head(t: String) {
            val h = TextView(act)
            h.text = t
            h.textSize = 15f
            h.setTypeface(h.typeface, Typeface.BOLD)
            h.setPadding(0, dp(14), 0, dp(2))
            box.addView(h)
        }
        fun slider(label: (Int) -> String, min: Int, max: Int, cur: Int, save: (Int) -> Unit) {
            val tv = TextView(act)
            tv.text = label(cur)
            tv.textSize = 14f
            tv.setPadding(0, dp(6), 0, 0)
            val sb = android.widget.SeekBar(act)
            sb.max = max - min
            sb.progress = (cur - min).coerceIn(0, max - min)
            sb.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: android.widget.SeekBar, pr: Int, fromUser: Boolean) {
                    tv.text = label(pr + min)
                    // v1.1.210: the widget follows the finger, a moment behind it
                    if (fromUser) { save(pr + min); dirty = true; LiveSheet.tick(act, strip, liveCb) }
                }
                override fun onStartTrackingTouch(s: android.widget.SeekBar) {}
                override fun onStopTrackingTouch(s: android.widget.SeekBar) { save(s.progress + min); live() }
            })
            box.addView(tv)
            box.addView(sb)
        }
        fun toggle(label: String, on: Boolean, set: (Boolean) -> Unit) {
            val t = Switch(act)
            t.text = label
            t.textSize = 15f
            t.isChecked = on
            t.setOnCheckedChangeListener { _, v -> set(v); live() }
            box.addView(t)
        }
        fun pickColor(title: String, cur: Int, set: (Int) -> Unit) = action(title) {
            dlg?.dismiss()
            // v1.1.214: after the colour the sheet comes back, so the editing goes on and the result stays in view
            ColorPicker.show(act, title, cur, true) { c -> set(c); TilesWidget.rebuildAll(act.applicationContext); openWidget(act, key, liveCb, true, changed) }
        }
        fun choose(title: String, label: String, names: List<String>, set: (Int) -> Unit) = action(label) {
            dlg?.dismiss()
            AlertDialog.Builder(act).setTitle(title).setItems(names.toTypedArray()) { _, i -> set(i); TilesWidget.rebuildAll(act.applicationContext); openWidget(act, key, liveCb, true, changed) }
                .setNegativeButton("Cancel", null).setOnCancelListener { openWidget(act, key, liveCb, startDirty, changed) }.show()
        }

        val shapeNo = when (key) { "merge" -> 1; "merge2" -> 2; "merge3" -> 3; "merge4" -> 4; else -> 0 }
        if (shapeNo > 0) {
            val n = shapeNo
            head("Space around the shape")
            slider({ "Above $it dp (minus = the other way)" }, -20, 40, Prefs.shapeMargin(act, n, "t")) { Prefs.setShapeMargin(act, n, "t", it) }
            slider({ "Below $it dp (minus = the other way)" }, -20, 40, Prefs.shapeMargin(act, n, "b")) { Prefs.setShapeMargin(act, n, "b", it) }
            slider({ "Left $it dp (minus = the other way)" }, -20, 40, Prefs.shapeMargin(act, n, "l")) { Prefs.setShapeMargin(act, n, "l", it) }
            slider({ "Right $it dp (minus = the other way)" }, -20, 40, Prefs.shapeMargin(act, n, "r")) { Prefs.setShapeMargin(act, n, "r", it) }
            action("Shift all items in this shape together…") {
                dlg?.dismiss()
                openGroupShift(act, "Shape " + n, Prefs.shapeParts(act, n), liveCb) { TilesWidget.rebuildAll(act.applicationContext); changed() }
            }
            head("Inside the shape")
            slider({ "Room between the edge and the items $it dp" }, 0, 30, Prefs.shapeRoom(act, n)) { Prefs.setShapeRoom(act, n, it) }
            slider({ "Space between items $it dp (6 = normal)" }, 0, 40, Prefs.shapeTidyGap(act, n)) { Prefs.setShapeTidyGap(act, n, it) }
            toggle("Items side by side (horizontal)", Prefs.shapeHoriz(act, n)) { Prefs.setShapeHoriz(act, n, it) }
            slider({ "Icon size $it%" }, 50, 200, Prefs.shapeIconSize(act, n)) { Prefs.setShapeIconSize(act, n, it) }
            head("Look")
            toggle("No background (parts stay where they are)", Prefs.shapeNoBg(act, n)) { Prefs.setShapeNoBg(act, n, it) }
            slider({ "Background opacity $it%" }, 0, 100, Prefs.shapeAlpha(act, n)) { Prefs.setShapeAlpha(act, n, it) }
            pickColor("Shape colour…", Prefs.shapeColor(act, n)) { Prefs.setShapeColor(act, n, it) }
            pickColor("Colour of the items in it…", Prefs.shapeIconColor(act, n)) { Prefs.setShapeIconColor(act, n, it) }
            choose("Background shape", "Background shape…", listOf("Round pill (as before)") + Look.SHAPES.map { it.second }) { Prefs.setShapeShape(act, n, it - 1) }
            head("Alignment")
            if (n >= 2) {
                choose("Where it sits", "Row: where the shape sits…", listOf("In a new row under the top row", "In the top row", "In the Inbox row")) {
                    Prefs.setShapeRow(act, n, listOf("new", "top", "head")[it])
                }
                choose("Align with the panel sides", "Align in its row: left / centre / right…", listOf("Left side", "Centre", "Right side")) {
                    Prefs.setShapeCentre(act, n, it == 1)
                    Prefs.setShapeRight(act, n, it == 2)
                }
            }
            slider({ "Space between the widget rows $it dp" }, 0, 30, Prefs.rowGap(act)) { Prefs.setRowGap(act, it) }
            action("Align all (same left edge, equal gaps)…") {
                dlg?.dismiss()
                act.startActivity(android.content.Intent(act, com.example.notiftiles.v2.EditorActivity::class.java).putExtra("auto_tidy", true).putExtra("fix_all", true))
            }
        } else {
            // Any other part: its own width and height, and, inside a merged shape, its space and background
            head("Size of this item")
            slider({ "Width $it%" }, 50, 250, Prefs.itemW(act, p.scale)) { Prefs.setItemW(act, p.scale, it) }
            slider({ "Height $it%" }, 50, 250, Prefs.itemH(act, p.scale)) { Prefs.setItemH(act, p.scale, it) }
            if (key == "maps") {
                head("Icon and words")
                slider({ "Space between the icon and the words $it dp (5 = normal)" }, 0, 40, Prefs.whereGap(act).let { if (it < 0) 5 else it }) { Prefs.setWhereGap(act, it) }
            }
            val sk = when (key) { "clock", "weather", "date" -> key; "maps" -> "w_where"; else -> if (key.length <= 3 && (key[0] == 'd' || key[0] == 'q')) key else "w_$key" }
            if (key != "refresh" && key != "updated") {
                head("Shift this item")
                slider({ "Left (−) / right (+): $it dp" }, -30, 40, Prefs.itemOffX(act, sk)) { Prefs.setItemOff(act, sk, it, Prefs.itemOffY(act, sk)) }
                slider({ "Up (−) / down (+): $it dp" }, -30, 40, Prefs.itemOffY(act, sk)) { Prefs.setItemOff(act, sk, Prefs.itemOffX(act, sk), it) }
                val hint = TextView(act)
                hint.text = "Tip: a fast-dial circle sits 7 dp inside its box. To line it up with the icons above, shift it left by 7."
                hint.textSize = 12f
                hint.alpha = 0.7f
                box.addView(hint)
            }
            val inShape = (1..4).firstOrNull { Prefs.shapeOn(act, it) && sk in Prefs.shapeParts(act, it) }
            if (inShape != null) {
                head("Look inside its merged shape")
                toggle("No background for this item", Prefs.itemNoBg(act, sk)) { Prefs.setItemNoBg(act, sk, it) }
                choose("Shape of this item", "Shape of this item…", listOf("As the others") + Look.SHAPES.map { it.second }) { Prefs.setItemShape(act, sk, it - 1) }
            }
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
                live()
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
        note.text = "Drag to move it in Move. Sliders show on the widget while you drag."
        note.textSize = 12f
        note.alpha = 0.7f
        note.setPadding(0, dp(8), 0, 0)
        box.addView(note)

        val built = AlertDialog.Builder(act).setTitle(p.label).setView(LiveSheet.body(act, box, strip)).setNegativeButton("Close", null).create()
        built.setOnDismissListener { if (dirty) { dirty = false; changed() } }
        dlg = built
        LiveSheet.showBottom(act, built)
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

    /** One sheet that shifts several items together (all fast-dial circles, all shortcut circles, or every item of a shape). */
    fun openGroupShift(act: Activity, title: String, keys: List<String>, liveCb: (() -> Unit)? = null, changed: () -> Unit) {
        val strip = if (liveCb == null) LiveSheet.Strip(act) else null
        val d = act.resources.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(12), dp(20), dp(4))
        var dirty = false
        fun row(label: (Int) -> String, cur: Int, save: (Int) -> Unit) {
            val tv = TextView(act)
            tv.text = label(cur)
            tv.textSize = 14f
            tv.setPadding(0, dp(8), 0, 0)
            val sb = android.widget.SeekBar(act)
            sb.max = 70
            sb.progress = (cur + 30).coerceIn(0, 70)
            sb.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sk: android.widget.SeekBar, pr: Int, fromUser: Boolean) {
                    tv.text = label(pr - 30)
                    if (fromUser) { save(pr - 30); dirty = true; LiveSheet.tick(act, strip, liveCb) }
                }
                override fun onStartTrackingTouch(sk: android.widget.SeekBar) {}
                override fun onStopTrackingTouch(sk: android.widget.SeekBar) {
                    save(sk.progress - 30)
                    dirty = true
                    LiveSheet.tick(act, strip, liveCb, 40)
                }
            })
            box.addView(tv)
            box.addView(sb)
        }
        row({ "Left (−) / right (+): $it dp" }, keys.firstOrNull()?.let { Prefs.itemOffX(act, it) } ?: 0) { v ->
            for (k in keys) Prefs.setItemOff(act, k, v, Prefs.itemOffY(act, k))
        }
        row({ "Up (−) / down (+): $it dp" }, keys.firstOrNull()?.let { Prefs.itemOffY(act, it) } ?: 0) { v ->
            for (k in keys) Prefs.setItemOff(act, k, Prefs.itemOffX(act, k), v)
        }
        val note = TextView(act)
        note.text = "Moves all of them by the same amount. Each one can still be changed on its own."
        note.textSize = 12f
        note.alpha = 0.7f
        note.setPadding(0, dp(8), 0, 0)
        box.addView(note)
        val built = AlertDialog.Builder(act).setTitle(title).setView(LiveSheet.body(act, box, strip)).setNegativeButton("Close", null).create()
        built.setOnDismissListener { if (dirty) { dirty = false; changed() } }
        LiveSheet.showBottom(act, built, 0.7f)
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
        val alignBtn = Button(act)
        alignBtn.text = "Align every row to the same left edge\u2026"
        alignBtn.isAllCaps = false
        alignBtn.setOnClickListener {
            dlg?.dismiss()
            alignAllRows(act, changed)
        }
        box.addView(alignBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val saveBtn = Button(act)
        saveBtn.text = "Save layout\u2026 (save / load my layouts)"
        saveBtn.isAllCaps = false
        saveBtn.setOnClickListener { dlg?.dismiss(); openLayouts(act, changed) }
        box.addView(saveBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        head("Top row")
        item("Clock", "clock"); item("Weather", "weather"); item("Date", "date"); item("Where to? box", "maps")
        head("Inbox row")
        item("Inbox title", "title"); item("Count badge", "count"); item("Reminder bell", "bell"); item("Mic", "mic"); item("+ Note", "note")
        item("Clear all", "clear"); item("Pencil", "edit"); item("Settings gear", "gear"); item("Refresh icon", "refresh")
        head("Circles")
        fun group(label: String, keys: List<String>) {
            val b = Button(act)
            b.text = label
            b.isAllCaps = false
            b.setOnClickListener {
                dlg?.dismiss()
                openGroupShift(act, label, keys) { TilesWidget.rebuildAll(act.applicationContext); changed() }
            }
            box.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        group("All fast-dial circles together (shift)", (0 until Prefs.DIAL_SLOTS).map { "d$it" })
        group("All shortcut circles together (shift)", (0 until Prefs.QUICK_SLOTS).map { "q$it" })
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
            act.startActivity(android.content.Intent(act, com.example.notiftiles.v2.EditorActivity::class.java))
        }
        box.addView(more, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        val sv = android.widget.ScrollView(act)
        sv.addView(box)
        val built = AlertDialog.Builder(act).setTitle("Widget parts").setView(sv).setNegativeButton("Close", null).create()
        dlg = built
        built.show()
    }


    /**
     * v1.1.212: Save layout. One place to save the widget as it is now under a name and to load or delete a saved one.
     * Saves every look and layout setting (shapes, places, shifts, gaps, sizes, colours). Same list as Pencil menu > Saved layouts.
     */
    fun openLayouts(act: Activity, changed: () -> Unit = {}) {
        val names = Prefs.presetNames(act)
        val items = arrayOf("+ Save the widget as it is now\u2026") + names.toTypedArray()
        AlertDialog.Builder(act)
            .setTitle("Saved layouts")
            .setItems(items) { _, i ->
                if (i == 0) askSaveLayout(act, names) else askLoadLayout(act, names[i - 1], changed)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun askSaveLayout(act: Activity, existing: List<String>) {
        val input = android.widget.EditText(act)
        input.hint = "Name, for example Aligned"
        input.setSingleLine()
        AlertDialog.Builder(act)
            .setTitle("Save this layout")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim().take(30)
                if (name.isEmpty()) {
                    android.widget.Toast.makeText(act, "Type a name first", android.widget.Toast.LENGTH_SHORT).show()
                } else if (existing.any { it.equals(name, ignoreCase = true) }) {
                    AlertDialog.Builder(act)
                        .setTitle("Replace \"$name\"?")
                        .setMessage("A saved layout with this name exists. Replace it with the widget as it is now?")
                        .setPositiveButton("Replace") { _, _ ->
                            Prefs.savePreset(act, existing.first { it.equals(name, ignoreCase = true) })
                            android.widget.Toast.makeText(act, "Saved", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                } else {
                    Prefs.savePreset(act, name)
                    android.widget.Toast.makeText(act, "Saved as $name", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun askLoadLayout(act: Activity, name: String, changed: () -> Unit) {
        AlertDialog.Builder(act)
            .setTitle(name)
            .setItems(arrayOf("Load it", "Replace it with the widget as it is now", "Rename", "Delete")) { _, i ->
                when (i) {
                    0 -> AlertDialog.Builder(act)
                        .setTitle("Load \"$name\"?")
                        .setMessage("It replaces the current look and places. Undo (pencil / Move) takes it back.")
                        .setPositiveButton("Load") { _, _ ->
                            val ok = Prefs.loadPreset(act, name, Prefs.SCOPE_PENCIL)
                            TilesWidget.rebuildAll(act.applicationContext)
                            android.widget.Toast.makeText(act, if (ok) "Loaded" else "Could not load it", android.widget.Toast.LENGTH_SHORT).show()
                            changed()
                        }
                        .setNegativeButton("Cancel", null).show()
                    1 -> { Prefs.savePreset(act, name); android.widget.Toast.makeText(act, "Saved", android.widget.Toast.LENGTH_SHORT).show() }
                    2 -> {
                        val input = android.widget.EditText(act)
                        input.setText(name)
                        input.setSingleLine()
                        AlertDialog.Builder(act).setTitle("Rename").setView(input)
                            .setPositiveButton("Rename") { _, _ ->
                                val nn = input.text.toString().trim().take(30)
                                val json = Prefs.store(act).getString("preset_$name", "") ?: ""
                                if (nn.isNotEmpty() && json.isNotEmpty() && Prefs.presetNames(act).none { it.equals(nn, true) && !it.equals(name, true) }) {
                                    Prefs.store(act).edit().remove("preset_$name").putString("preset_$nn", json).apply()
                                    android.widget.Toast.makeText(act, "Renamed", android.widget.Toast.LENGTH_SHORT).show()
                                } else android.widget.Toast.makeText(act, "That name is empty or already used", android.widget.Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("Cancel", null).show()
                    }
                    else -> AlertDialog.Builder(act).setTitle("Delete \"$name\"?")
                        .setPositiveButton("Delete") { _, _ -> Prefs.deletePreset(act, name); android.widget.Toast.makeText(act, "Deleted", android.widget.Toast.LENGTH_SHORT).show() }
                        .setNegativeButton("Cancel", null).show()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    /**
     * v1.1.210: one tap to line every row up like the first row. Free layout: the existing Align all (same left edge, equal gaps).
     * Rows layout: the left space and shifts of the merged shapes and loose items go back to 0, every shape starts at the left side,
     * the fast-dial circles move 7 dp left (they sit 7 dp inside their box) so their left edge meets the icons above, and the rows get the same gap.
     */
    fun alignAllRows(act: Activity, changed: () -> Unit) {
        AlertDialog.Builder(act)
            .setTitle("Align every row")
            .setMessage("Every row starts at the same left edge and the gaps between rows become equal. Your own shifts and left space are reset first (sizes, colours and what is in each shape stay).")
            .setPositiveButton("Align") { _, _ ->
                if (Prefs.freeOn(act)) {
                    act.startActivity(android.content.Intent(act, com.example.notiftiles.v2.EditorActivity::class.java).putExtra("auto_tidy", true).putExtra("neat_all", true))
                } else {
                    val keys = Prefs.MERGE_EXTRA_KEYS
                    for (k in keys) Prefs.setItemOff(act, k, 0, 0)
                    for (i in 0 until Prefs.DIAL_SLOTS) if ((1..4).none { Prefs.shapeOn(act, it) && "d$i" in Prefs.shapeParts(act, it) }) Prefs.setItemOff(act, "d$i", -7, 0)
                    for (n in 1..4) {
                        Prefs.setShapeMargin(act, n, "l", 0)
                        Prefs.setShapeMargin(act, n, "r", 0)
                        if (n >= 2) { Prefs.setShapeCentre(act, n, false); Prefs.setShapeRight(act, n, false) }
                    }
                    Prefs.setRowGap(act, 6)
                    // a shape in Free placement: its items line up from the same left edge with the same gap
                    for (n in 1..4) if (Prefs.shapeOn(act, n) && Prefs.shapeAbs(act, n)) {
                        for ((tk, pl) in Prefs.tidyPlaces(act, n, Prefs.shapeParts(act, n))) Prefs.setItemPos(act, tk, pl.first, pl.second)
                    }
                    TilesWidget.rebuildAll(act.applicationContext)
                    changed()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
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

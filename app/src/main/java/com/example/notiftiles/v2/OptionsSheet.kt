package com.example.notiftiles.v2

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.example.notiftiles.ColorPicker
import com.example.notiftiles.Music
import com.example.notiftiles.Prefs
import com.example.notiftiles.SettingsActivity
import com.example.notiftiles.TilesWidget

/**
 * The options the old Move and Arrange screens had, in one sheet opened from the editor.
 * Each control saves to the same keys the old screens used, so nothing a person set is lost.
 */
object OptionsSheet {
    /** Set when icon sizes changed: the editor then runs Neat (it measures the real items) even when Keep neat is off, so nothing overlaps. */
    @JvmField @Volatile var needFix = false

    private val BLOCK_NAMES = mapOf(
        "top" to "Top row (clock, weather, date, Where to?)",
        "dial" to "Fast-dial circles",
        "quick" to "Shortcuts row",
        "head" to "Inbox row (title, mic, + Note, Clear all, gear)",
    )

    /** Reset goes back to one of your saved layouts (Save layout), or to the default. */
    private fun pickResetTarget(act: Activity, changed: () -> Unit) {
        val names = Prefs.presetNames(act)
        val labels = names.map { "Saved: $it" } + listOf("Default (how it was at first)")
        AlertDialog.Builder(act).setTitle("Reset to")
            .setItems(labels.toTypedArray<CharSequence>()) { _, which ->
                if (which < names.size) {
                    if (Prefs.loadPreset(act, names[which], Prefs.SCOPE_PENCIL)) {
                        LayoutStore.clear(act)
                        Toast.makeText(act, "Back to: ${names[which]}", Toast.LENGTH_SHORT).show()
                        changed()
                    } else {
                        Toast.makeText(act, "Could not load that layout", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Prefs.resetArrange(act)
                    changed()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun show(act: Activity, afterChange: () -> Unit) {
        val d = act.resources.displayMetrics.density
        fun dp(n: Int) = (n * d).toInt()
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(16), dp(8), dp(16), dp(8))

        fun changed() {
            TilesWidget.rebuildAll(act.applicationContext)
            afterChange()
        }
        fun head(t: String) {
            val h = TextView(act)
            h.text = t
            h.textSize = 15f
            h.setTypeface(h.typeface, Typeface.BOLD)
            h.setPadding(0, dp(12), 0, dp(2))
            box.addView(h)
        }
        fun sw(label: String, value: Boolean, set: (Boolean) -> Unit) {
            val s = Switch(act)
            s.text = label
            s.textSize = 14f
            s.isChecked = value
            s.setOnCheckedChangeListener { _, v -> set(v); changed() }
            box.addView(s)
        }
        fun slider(label: String, min: Int, max: Int, value: Int, set: (Int) -> Unit) {
            val t = TextView(act)
            t.textSize = 14f
            val sb = SeekBar(act)
            sb.max = max - min
            sb.progress = (value - min).coerceIn(0, max - min)
            t.text = "$label: ${sb.progress + min}"
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    t.text = "$label: ${p + min}"
                    if (fromUser) {
                        set(p + min)
                        changed()
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
            box.addView(t)
            box.addView(sb)
        }
        fun button(label: String, action: () -> Unit) {
            val b = Button(act)
            b.text = label
            b.isAllCaps = false
            b.setOnClickListener { action() }
            box.addView(b, LinearLayout.LayoutParams(-1, -2))
        }
        fun confirm(message: String, action: () -> Unit) {
            AlertDialog.Builder(act).setMessage(message)
                .setPositiveButton("OK") { _, _ -> action() }
                .setNegativeButton("Cancel", null)
                .show()
        }

        head("Items")
        slider("Gap between items", 0, 40, Prefs.freeGap(act)) { Prefs.setFreeGap(act, it) }
        sw("Centre each packed row in the widget", Prefs.freePackCenter(act)) { Prefs.setFreePackCenter(act, it) }
        sw("Snap to a small grid while moving", Prefs.freeSnap(act)) { Prefs.setFreeSnap(act, it) }
        sw("Auto-fix after every move (separate overlaps)", Prefs.freeAuto(act)) { Prefs.setFreeAuto(act, it) }

        head("Merged shape (clock, weather and date together)")
        slider("Space between the parts (dp)", 0, 30, Prefs.mergeGap(act)) { Prefs.setMergeGap(act, it) }
        slider("Room inside the merged shape (dp)", 0, 30, Prefs.mergeRoom(act)) { Prefs.setMergeRoom(act, it) }
        sw("Icons and shortcuts shape: side by side (one line)", Prefs.mergeHoriz(act)) { Prefs.setMergeHoriz(act, it) }

        head("Boxes")
        slider("Map box width (dp)", 80, 320, (Prefs.freePos(act)["maps"]?.w ?: 160f).toInt()) {
            Prefs.setFreeWidth(act, "maps", it.toFloat())
        }
        slider("Where to? box width (dp)", 0, 400, Prefs.whereWidth(act)) { Prefs.setWhereWidth(act, it) }
        sw("Clock: text starts at the left edge of its box (off = centred)", Prefs.clockLeft(act)) { Prefs.setClockLeft(act, it) }

        head("Icon size")
        box.addView(TextView(act).apply { textSize = 12f; alpha = 0.7f; text = "Makes the small icons (mic, gear, + Note, pencil, refresh and the shortcut icons) all the same size. Text, fast-dial circles and the music tile keep their own sizes. Items that would touch are lined up again by themselves (open Preview: edit first). Not what you wanted? Use the button below, or Settings > Restore." })
        slider("Same size for icons (dp)", 12, 40, Prefs.sameIconDp(act)) { Prefs.sameIconSize(act, it); needFix = true }
        button("Put the icon sizes back as they were") {
            if (Prefs.sameIconUndo(act)) {
                needFix = true
                changed()
                Toast.makeText(act, "Icon sizes put back. Close and reopen Options to see the slider reset.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(act, "Nothing to put back: Same size for icons was not used.", Toast.LENGTH_SHORT).show()
            }
        }

        head("Music tile")
        sw("Background behind the music tile", Prefs.musicBg(act)) { Prefs.setMusicBg(act, it) }
        sw("Song and buttons to the left (off = centred)", Prefs.musicLeft(act)) { Prefs.setMusicLeft(act, it) }
        sw("Spread the buttons over the whole tile (off = packed at the left)", Prefs.musicSpread(act)) { Prefs.setMusicSpread(act, it) }
        sw("Hide the tile when nothing is playing", Prefs.musicHideIdle(act)) { Prefs.setMusicHideIdle(act, it) }
        sw("Hide it while the song is paused too", Prefs.musicHidePaused(act)) { Prefs.setMusicHidePaused(act, it) }
        sw("Small icon of the playing app before the song", Prefs.musicAppIcon(act)) { Prefs.setMusicAppIcon(act, it) }
        sw("Show the search icon", Prefs.musicSearchIcon(act)) { Prefs.setMusicSearchIcon(act, it) }
        sw("Search icon: type in a box here first (off = open the playing app's search)", Prefs.musicSearchBox(act)) {
            Prefs.setMusicSearchBox(act, it)
        }
        slider("Button icons look (0 to 3)", 0, 3, Prefs.musicIconStyle(act)) { Prefs.setMusicIconStyle(act, it) }
        slider("Size of the song and buttons (%)", 50, 250, Prefs.itemScale(act, "w_music")) { Prefs.setItemScale(act, "w_music", it) }
        button("Music tile background colour...") {
            ColorPicker.show(act, "Music tile background", Prefs.musicBgColor(act), false) {
                Prefs.setMusicBgColor(act, it)
                changed()
            }
        }
        button("Save search log to Downloads") {
            val ok = Music.saveLog(act)
            Toast.makeText(act, if (ok) "Saved: Downloads/notiftiles_search_log.txt" else "Could not save the log", Toast.LENGTH_LONG).show()
        }
        button("Clear search log") {
            Music.clearLog(act)
            Toast.makeText(act, "Cleared. Tap the search icon, then save the log.", Toast.LENGTH_LONG).show()
        }

        head("Sections order (rows layout, top to bottom)")
        val order = Prefs.blockOrder(act).toMutableList()
        val labels = ArrayList<TextView>()
        fun renderOrder() {
            for ((i, l) in labels.withIndex()) l.text = "${i + 1}. ${BLOCK_NAMES[order[i]] ?: order[i]}"
        }
        var selected = 0
        fun highlight() {
            for ((i, l) in labels.withIndex()) l.setTypeface(l.typeface, if (i == selected) Typeface.BOLD else Typeface.NORMAL)
        }
        for ((idx, key) in order.withIndex()) {
            val l = TextView(act)
            l.textSize = 14f
            l.setPadding(0, dp(4), 0, dp(4))
            l.setOnClickListener { selected = idx; highlight() }
            labels.add(l)
            box.addView(l)
        }
        fun swapAt(i: Int, j: Int) {
            if (j < 0 || j >= order.size) return
            val t = order[i]; order[i] = order[j]; order[j] = t
            Prefs.setBlockOrder(act, order)
            renderOrder()
            changed()
        }
        val moveRow = LinearLayout(act)
        moveRow.orientation = LinearLayout.HORIZONTAL
        for ((label, step) in listOf("Move up" to -1, "Move down" to 1)) {
            val b = Button(act)
            b.text = label
            b.isAllCaps = false
            b.setOnClickListener {
                val j = selected + step
                if (j in order.indices) { swapAt(selected, j); selected = j }
                highlight()
            }
            moveRow.addView(b)
        }
        box.addView(moveRow)
        renderOrder()
        highlight()

        head("Start over")
        button("Save layout...") {
            val input = EditText(act)
            input.hint = "Name"
            AlertDialog.Builder(act).setTitle("Save layout").setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val name = input.text.toString().trim().ifEmpty { "Layout" }
                    if (Prefs.savePreset(act, name)) Toast.makeText(act, "Saved: $name", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        button("Back to the old rows layout") {
            confirm("Forget the places of all items and use the rows and sections again?") {
                Prefs.resetFree(act)
                LayoutStore.clear(act)
                changed()
            }
        }
        button("Reset widget arrangement...") { pickResetTarget(act) { changed() } }
        button("Message tiles (what shows, text size)...") {
            act.startActivity(Intent(act, SettingsActivity::class.java))
        }

        val scroll = ScrollView(act)
        scroll.addView(box)
        AlertDialog.Builder(act).setTitle("Layout options").setView(scroll)
            .setPositiveButton("Done", null)
            .show()
    }
}

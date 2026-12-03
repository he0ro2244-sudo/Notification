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
    class Part(val key: String, val label: String, val show: String, val grp: String, val emoji: String?, val anim: String?)

    val PARTS = listOf(
        Part("title", "Inbox title", "p_title", "head", null, null),
        Part("badge", "Count", "p_badge", "small", null, null),
        Part("note", "+ Note", "p_note", "hdr", "note", "note"),
        Part("clear", "Clear all", "p_clear", "clear", "clear", "clear"),
        Part("mic", "Mic", "p_mic", "hdr", "mic", "mic"),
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

    /** The banner shown at the top of the panel in edit mode. */
    fun banner(act: Activity, onDone: () -> Unit): View {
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
        val done = Button(act)
        done.text = "Done"
        done.isAllCaps = false
        done.setOnClickListener { onDone() }
        row.addView(done)
        return row
    }
}

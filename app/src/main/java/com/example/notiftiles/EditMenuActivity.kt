package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** What the pencil on the widget does: Move (drag items to another place), Arrange & resize (sections, sizes, colours) Saved layouts, or Reset (everything back to default). */
class EditMenuActivity : Activity() {

    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Alive.go(this, "edit", 1300)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(24), dp(16), dp(24))

        val title = TextView(this)
        title.text = "Pencil " + Prefs.emojiOf(this, "edit").ifEmpty { "✎" }
        title.textSize = 20f
        title.setTypeface(title.typeface, Typeface.BOLD)
        col.addView(title)

        val hint = TextView(this)
        hint.text = "What do you want to do with the widget?"
        hint.textSize = 13f
        hint.alpha = 0.7f
        hint.setPadding(0, dp(2), 0, dp(4))
        col.addView(hint)

        col.addView(choice("Quick looks", "One tap: Minimal (fewer buttons), Large text, Calm animations, Everything shown, or normal sizes. Undo is at the bottom of this menu.") {
            showQuickLooks()
        })
        col.addView(choice("Edit the panel (tap a part)", "Opens the panel in edit mode. Tap the title, + Note, Clear all, mic, pencil, refresh or gear and change just that part: show or hide, size, colour, emoji, animation, reset.") {
            startActivity(Intent(this, PanelActivity::class.java).putExtra("edit_mode", true))
            finish()
        })
        col.addView(choice("Add something", "Add anything to the widget and panel from here, without the + circles: an app, activity, shortcut or link circle, a fast-dial contact, a pinned pic, a voice assistant, a merged shape, or a part you hid.") {
            showAdd()
        })
        col.addView(choice("Move", "Press any item of the widget (clock, date, weather, Where to?, each fast-dial circle, each shortcut circle, title, count, mic, + Note, Clear all, pencil, gear) and drag it to any place. No rows.") {
            startActivity(Intent(this, com.example.notiftiles.v2.EditorActivity::class.java))
        })
        col.addView(choice("New editor (3.0)", "The rebuilt editor: one model for everything. Drag any item; tap a merged shape and drag its corner (or Spread +/-) to put room between its parts; Space, Pack, Align rows and Neat all never touch what is inside a shape; Undo and Redo; Save shows it on the home screen.") {
            startActivity(Intent(this, com.example.notiftiles.v3.EditorV3Activity::class.java))
        })
        col.addView(choice("Align all", "One tap: every row starts at the same left edge, equal gaps, gaps closed. One tap after you delete or add items: closes the gaps: circles and buttons in rows at the top, Inbox and Clear all on the last line just above the messages, and the refresh icon right under them. Undo is in Move.") {
            startActivity(Intent(this, com.example.notiftiles.v2.EditorActivity::class.java).putExtra("auto_tidy", true).putExtra("fix_all", true))
        })
        col.addView(choice("Arrange & resize", "Order of the sections, sizes, colours and what is shown.") {
            startActivity(Intent(this, com.example.notiftiles.v2.EditorActivity::class.java))
        })
        col.addView(choice("Saved layouts", "Save the widget as it looks now under a name, and load it again later.") {
            showLayouts()
        })
        col.addView(choice(if (Prefs.noCircles(this)) "Circles and shapes: OFF" else "Circles and shapes: ON",
            "Tap to remove every circle and shape, or bring them back. A theme does not change this.") {
            Prefs.setNoCircles(this, !Prefs.noCircles(this))
            TilesWidget.rebuildAll(applicationContext)
            recreate()
        })
        col.addView(choice("Themes", "Circle shape and colour, font, letter colour and flower pictures. Undo is below.") {
            showThemes()
        })
        col.addView(choice("Emoji icons", "Put an emoji on the Notes, Mic, Reset, Clear all and Pencil buttons.") {
            EmojiPicker.show(this) { recreate() }
        })
        col.addView(choice(Look.withEmoji(Prefs.emojiOf(this, "reset"), "Reset"), "Back to the standard widget: top row, fast-dial circles, shortcuts row and Inbox row in their normal places, no changes to colours, fonts, sizes or shapes. Your apps, contacts, shortcuts and notes are kept.") {
            AlertDialog.Builder(this)
                .setMessage("Reset the widget to the standard layout (top row, fast-dial, shortcuts row, Inbox row) and remove ALL themes, colours, fonts, sizes and moved places? Your apps, contacts, shortcuts and notes are kept. You can undo this from this menu.")
                .setPositiveButton("Reset all") { _, _ ->
                    Prefs.resetAllLook(this, Prefs.SCOPE_PENCIL)
                    // Full redraw, the same as Settings does. refresh() only updates the texts, so the old moved places stayed on screen and piled up.
                    TilesWidget.rebuildAll(applicationContext)
                    android.widget.Toast.makeText(this, "Everything is back to default", android.widget.Toast.LENGTH_SHORT).show()
                    recreate()
                }
                .setNegativeButton("Cancel", null)
                .show()
        })
        // Undo / Redo / History for what is done with the pencil (Settings keeps its own separate list)
        val bar = UndoBar(this, Prefs.SCOPE_PENCIL, ChangeTracker(this, Prefs.SCOPE_PENCIL)) { recreate() }
        col.addView(bar.view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // The list scrolls (Emoji icons, Reset and Undo were cut off below the screen); Fix layout stays pinned at the bottom
        val scroll = android.widget.ScrollView(this)
        scroll.addView(col)
        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val pinned = android.widget.Button(this)
        pinned.text = "Align all"
        pinned.isAllCaps = false
        pinned.setOnClickListener {
            startActivity(Intent(this, com.example.notiftiles.v2.EditorActivity::class.java).putExtra("auto_tidy", true).putExtra("fix_all", true))
        }
        val barLp = LinearLayout.LayoutParams(MATCH, WRAP)
        barLp.setMargins(dp(16), dp(6), dp(16), dp(10))
        page.addView(pinned, barLp)
        setContentView(page)
    }

    private fun showQuickLooks() {
        val groups = listOf("head", "small", "hdr", "clear", "gear", "text", "title", "buttons")
        val names = arrayOf("Minimal (title, Clear all and gear only)", "Large text and buttons", "Calm animations", "Everything shown", "Normal sizes")
        AlertDialog.Builder(this)
            .setTitle("Quick looks")
            .setItems(names) { _, i ->
                when (i) {
                    0 -> {
                        for (k in listOf("p_note", "p_badge", "p_mic", "p_edit", "p_refresh")) Prefs.setShowItem(this, k, false)
                        for (k in listOf("p_title", "p_clear", "p_gear")) Prefs.setShowItem(this, k, true)
                    }
                    1 -> for (g in groups) Prefs.setGrpSize(this, g, 130)
                    2 -> Prefs.setAnimCalm(this, true)
                    3 -> for (k in listOf("p_title", "p_badge", "p_note", "p_clear", "p_mic", "p_edit", "p_refresh", "p_gear")) Prefs.setShowItem(this, k, true)
                    else -> {
                        for (g in groups) Prefs.setGrpSize(this, g, 100)
                        Prefs.setAnimCalm(this, false)
                    }
                }
                TilesWidget.rebuildAll(applicationContext)
                android.widget.Toast.makeText(this, names[i], android.widget.Toast.LENGTH_SHORT).show()
                recreate()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showThemes() {
        val names = Themes.LIST.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Themes")
            .setItems(names) { _, i ->
                Themes.apply(this, Themes.LIST[i])
                TilesWidget.rebuildAll(applicationContext)
                android.widget.Toast.makeText(this, names[i], android.widget.Toast.LENGTH_SHORT).show()
                recreate()
            }
            .setNeutralButton("Random") { _, _ ->
                val t = Themes.LIST.drop(1).random()
                Themes.apply(this, t)
                TilesWidget.rebuildAll(applicationContext)
                android.widget.Toast.makeText(this, t.name, android.widget.Toast.LENGTH_SHORT).show()
                recreate()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showLayouts() {
        val names = Prefs.presetNames(this)
        val items = arrayOf("+ Save the widget as it is now...") + names.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Saved layouts")
            .setItems(items) { _, i ->
                if (i == 0) askName() else openLayout(names[i - 1])
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun askName() {
        val input = android.widget.EditText(this)
        input.hint = "Name, for example Work"
        input.setSingleLine()
        AlertDialog.Builder(this)
            .setTitle("Save this layout")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val ok = Prefs.savePreset(this, input.text.toString())
                android.widget.Toast.makeText(this, if (ok) "Saved" else "Type a name first", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openLayout(name: String) {
        AlertDialog.Builder(this)
            .setTitle(name)
            .setMessage("Load this layout? It replaces the current look and places (you can undo it from this menu).")
            .setPositiveButton("Load") { _, _ ->
                val ok = Prefs.loadPreset(this, name, Prefs.SCOPE_PENCIL)
                TilesWidget.rebuildAll(applicationContext)
                android.widget.Toast.makeText(this, if (ok) "Loaded" else "Could not load it", android.widget.Toast.LENGTH_SHORT).show()
                recreate()
            }
            .setNeutralButton("Delete") { _, _ ->
                Prefs.deletePreset(this, name)
                android.widget.Toast.makeText(this, "Deleted", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** The pencil's Add: one list for everything that can be added, so the + circles can stay hidden. */
    private fun showAdd() {
        val labels = ArrayList<String>()
        val runs = ArrayList<() -> Unit>()
        fun toast(m: String) = android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_LONG).show()
        labels.add("Shortcut circle: app, activity, shortcut, link, voice assistant or pinned pic")
        runs.add {
            val free = (0 until Prefs.QUICK_SLOTS).firstOrNull { Prefs.quick(this, it) == null }
            if (free == null) toast("All ${Prefs.QUICK_SLOTS} shortcut circles are used. Tap one in Move to change it, or remove one first.")
            else { startActivity(Intent(this, QuickActivity::class.java).putExtra("slot", free).putExtra("pick", true)); finish() }
        }
        labels.add("Fast-dial contact")
        runs.add {
            val free = (0 until Prefs.DIAL_SLOTS).firstOrNull { Prefs.dialNumber(this, it).isEmpty() }
            if (free == null) toast("All ${Prefs.DIAL_SLOTS} fast-dial circles are used. Tap one to change the contact, or remove one first.")
            else { startActivity(Intent(this, DialActivity::class.java).putExtra("slot", free).putExtra("pick", true)); finish() }
        }
        labels.add("Merged shape (new, empty)")
        runs.add {
            if (Prefs.extraShapes(this) < 2) {
                Prefs.setExtraShapes(this, Prefs.extraShapes(this) + 1)
                TilesWidget.rebuildAll(applicationContext)
                toast("New shape added. Drag items into it on the board.")
            }
            startActivity(Intent(this, com.example.notiftiles.v2.EditorActivity::class.java)); finish()
        }
        val hidden = PanelEdit.hiddenWidgetParts(this)
        if (hidden.isNotEmpty()) {
            labels.add("A part you hid (" + hidden.joinToString(", ") { it.second } + ")")
            runs.add {
                AlertDialog.Builder(this).setTitle("Show again")
                    .setItems(hidden.map { it.second }.toTypedArray()) { _, i ->
                        PanelEdit.showWidgetPart(this, hidden[i].first)
                        toast(hidden[i].second + " is back")
                    }
                    .setNegativeButton("Cancel", null).show()
            }
        }
        AlertDialog.Builder(this).setTitle("Add something")
            .setItems(labels.toTypedArray()) { _, i -> runs[i]() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun choice(name: String, sub: String, onTap: () -> Unit): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(14), dp(12), dp(14), dp(12))
        val bg = GradientDrawable()
        bg.cornerRadius = dp(12).toFloat()
        bg.setColor(0x22888888)
        box.background = bg
        val t = TextView(this)
        t.text = name
        t.textSize = 16f
        t.setTypeface(t.typeface, Typeface.BOLD)
        box.addView(t)
        val s = TextView(this)
        s.text = sub
        s.textSize = 13f
        s.alpha = 0.7f
        box.addView(s)
        box.setOnClickListener { onTap() }
        box.layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(12) }
        return box
    }
}

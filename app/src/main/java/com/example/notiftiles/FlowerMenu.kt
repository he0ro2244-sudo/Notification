package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.widget.Toast
import android.widget.EditText

// The Flower choices, used by the Merged widgets panel and by holding the centre of the open flower.
object FlowerMenu {
    fun show(a: Activity, changed: () -> Unit) {
        val rows = arrayOf(
            "What is inside",
            "Change the pictures inside",
            "Flower icon: " + FlowerStyle.ICONS[FlowerStyle.iconNo(a)],
            "Opens as: " + FlowerStyle.OPENS[FlowerStyle.openNo(a)],
            "Bubble shape",
            "Colours: " + if (FlowerStyle.follows(a)) "Match widget theme" else FlowerStyle.theme(a).name,
            "Flower circles (separate from the widget): " + if (FlowerStyle.noBubbles(a)) "Off" else "On"
        )
        AlertDialog.Builder(a)
            .setTitle("Flower")
            .setItems(rows) { _, row ->
                if (row == 0) { inside(a, changed); return@setItems }
                if (row == 1) { pictures(a, changed); return@setItems }
                if (row == 6) {
                    FlowerStyle.setNoBubbles(a, !FlowerStyle.noBubbles(a))
                    changed()
                    return@setItems
                }
                val w = row - 2
                val names = when (w) {
                    0 -> FlowerStyle.ICONS
                    1 -> FlowerStyle.OPENS
                    2 -> Look.SHAPES.map { it.second }
                    else -> FlowerStyle.THEMES.map { it.name } + "Match widget theme"
                }
                val now = when (w) {
                    0 -> FlowerStyle.iconNo(a)
                    1 -> FlowerStyle.openNo(a)
                    2 -> FlowerStyle.shape(a)
                    else -> if (FlowerStyle.follows(a)) FlowerStyle.THEMES.size else FlowerStyle.themeNo(a)
                }
                AlertDialog.Builder(a)
                    .setTitle(rows[row].substringBefore(":"))
                    .setSingleChoiceItems(names.toTypedArray(), now) { d, n ->
                        when (w) {
                            0 -> FlowerStyle.setIcon(a, n)
                            1 -> FlowerStyle.setOpen(a, n)
                            2 -> FlowerStyle.setShape(a, n)
                            else -> if (n == FlowerStyle.THEMES.size) FlowerStyle.setFollow(a, true) else FlowerStyle.setTheme(a, n)
                        }
                        d.dismiss()
                        changed()
                    }
                    .show()
            }
            .show()
    }

    private fun items(a: Activity): List<Pair<String, String>> {
        val items = mutableListOf(
            "w_mic" to "🎤 Record", "w_note" to "📝 Note", "w_title" to "📥 Inbox", "w_where" to "📍 Where to?",
            "w_edit" to "✎ Edit", "w_gear" to "⚙ Settings", "w_clear" to "🧹 Clear all", "w_refresh" to "🔄 Refresh"
        )
        for (i in 0 until Prefs.QUICK_SLOTS) Prefs.quick(a, i)?.let { items.add("q$i" to "🔗 " + it.name) }
        for (i in 0 until Prefs.DIAL_SLOTS) if (Prefs.dialNumber(a, i).isNotEmpty())
            items.add("d$i" to "📞 " + Prefs.dialName(a, i).ifBlank { "Call" })
        return items
    }

    private fun pictures(a: Activity, changed: () -> Unit) {
        val items = items(a)
        val rows = items.map { (k, name) -> name + FlowerStyle.ownGlyph(a, k).let { if (it.isEmpty()) "" else "  →  $it" } }
        AlertDialog.Builder(a)
            .setTitle("Which picture to change?")
            .setItems(rows.toTypedArray()) { _, i ->
                val key = items[i].first
                val box = EditText(a)
                box.setText(FlowerStyle.ownGlyph(a, key))
                box.hint = "Type an emoji or 1-2 letters"
                AlertDialog.Builder(a)
                    .setTitle(items[i].second)
                    .setView(box)
                    .setPositiveButton("Save") { _, _ ->
                        FlowerStyle.setOwnGlyph(a, key, box.text.toString().trim())
                        changed()
                    }
                    .setNeutralButton("Theme or usual") { _, _ ->
                        FlowerStyle.setOwnGlyph(a, key, "")
                        changed()
                    }
                    .show()
            }
            .show()
    }

    // Ticked = in the flower and off the widget. Not ticked = stays on the widget.
    private fun inside(a: Activity, changed: () -> Unit) {
        val items = items(a)
        val ticks = BooleanArray(items.size) { FlowerStyle.isInside(a, items[it].first) }
        AlertDialog.Builder(a)
            .setTitle("Inside the flower")
            .setMultiChoiceItems(items.map { it.second }.toTypedArray(), ticks) { _, i, on -> ticks[i] = on }
            .setPositiveButton("Save") { _, _ ->
                FlowerStyle.setInside(a, items.filterIndexed { i, _ -> ticks[i] }.map { it.first })
                changed()
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("+ Add") { _, _ ->
                FlowerStyle.setInside(a, items.filterIndexed { i, _ -> ticks[i] }.map { it.first })
                changed()
                add(a)
            }
            .show()
    }

    private fun add(a: Activity) {
        AlertDialog.Builder(a)
            .setTitle("Add to the flower")
            .setItems(arrayOf("App, activity or shortcut", "Widget")) { _, w ->
                val free = (0 until Prefs.QUICK_SLOTS).firstOrNull { Prefs.quick(a, it) == null }
                if (w == 1) a.startActivity(Intent(a, FlowerWidgetActivity::class.java))
                else if (free == null) Toast.makeText(a, "All ${Prefs.QUICK_SLOTS} shortcut places are full", Toast.LENGTH_LONG).show()
                else a.startActivity(Intent(a, QuickActivity::class.java).putExtra("slot", free).putExtra("pick", true).putExtra("flower", true))
            }
            .show()
    }
}

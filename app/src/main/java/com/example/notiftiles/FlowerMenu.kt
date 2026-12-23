package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog

// The Flower choices, used by the Merged widgets panel and by holding the centre of the open flower.
object FlowerMenu {
    fun show(a: Activity, changed: () -> Unit) {
        val rows = arrayOf(
            "What is inside",
            "Flower icon: " + FlowerStyle.ICONS[FlowerStyle.iconNo(a)],
            "Opens as: " + FlowerStyle.OPENS[FlowerStyle.openNo(a)],
            "Bubble shape",
            "Colours: " + FlowerStyle.theme(a).name
        )
        AlertDialog.Builder(a)
            .setTitle("Flower")
            .setItems(rows) { _, row ->
                if (row == 0) { inside(a, changed); return@setItems }
                val w = row - 1
                val names = when (w) {
                    0 -> FlowerStyle.ICONS
                    1 -> FlowerStyle.OPENS
                    2 -> Look.SHAPES.map { it.second }
                    else -> FlowerStyle.THEMES.map { it.name }
                }
                val now = when (w) {
                    0 -> FlowerStyle.iconNo(a)
                    1 -> FlowerStyle.openNo(a)
                    2 -> FlowerStyle.shape(a)
                    else -> FlowerStyle.themeNo(a)
                }
                AlertDialog.Builder(a)
                    .setTitle(rows[row].substringBefore(":"))
                    .setSingleChoiceItems(names.toTypedArray(), now) { d, n ->
                        when (w) {
                            0 -> FlowerStyle.setIcon(a, n)
                            1 -> FlowerStyle.setOpen(a, n)
                            2 -> FlowerStyle.setShape(a, n)
                            else -> FlowerStyle.setTheme(a, n)
                        }
                        d.dismiss()
                        changed()
                    }
                    .show()
            }
            .show()
    }

    // Ticked = in the flower and off the widget. Not ticked = stays on the widget.
    private fun inside(a: Activity, changed: () -> Unit) {
        val items = mutableListOf(
            "w_mic" to "🎤 Record", "w_note" to "📝 Note", "w_title" to "📥 Inbox", "w_where" to "📍 Where to?",
            "w_edit" to "✎ Edit", "w_gear" to "⚙ Settings", "w_clear" to "🧹 Clear all", "w_refresh" to "🔄 Refresh"
        )
        for (i in 0 until Prefs.QUICK_SLOTS) Prefs.quick(a, i)?.let { items.add("q$i" to "🔗 " + it.name) }
        for (i in 0 until Prefs.DIAL_SLOTS) if (Prefs.dialNumber(a, i).isNotEmpty())
            items.add("d$i" to "📞 " + Prefs.dialName(a, i).ifBlank { "Call" })
        val ticks = BooleanArray(items.size) { FlowerStyle.isInside(a, items[it].first) }
        AlertDialog.Builder(a)
            .setTitle("Inside the flower")
            .setMultiChoiceItems(items.map { it.second }.toTypedArray(), ticks) { _, i, on -> ticks[i] = on }
            .setPositiveButton("Save") { _, _ ->
                FlowerStyle.setInside(a, items.filterIndexed { i, _ -> ticks[i] }.map { it.first })
                changed()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

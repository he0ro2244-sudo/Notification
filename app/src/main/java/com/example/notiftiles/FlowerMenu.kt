package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog

// The Flower choices, used by the Merged widgets panel and by holding the centre of the open flower.
object FlowerMenu {
    fun show(a: Activity, changed: () -> Unit) {
        val rows = arrayOf(
            "Flower icon: " + FlowerStyle.ICONS[FlowerStyle.iconNo(a)],
            "Opens as: " + FlowerStyle.OPENS[FlowerStyle.openNo(a)],
            "Bubble shape",
            "Colours: " + FlowerStyle.theme(a).name
        )
        AlertDialog.Builder(a)
            .setTitle("Flower")
            .setItems(rows) { _, w ->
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
                    .setTitle(rows[w].substringBefore(":"))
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
}

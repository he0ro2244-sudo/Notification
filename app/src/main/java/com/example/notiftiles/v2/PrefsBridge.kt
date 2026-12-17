package com.example.notiftiles.v2

import android.content.Context
import com.example.notiftiles.Prefs

/** Reads current settings into a 2.0 Layout. Old 1.x settings stay read-only; a v2 layout wins if present. */
object PrefsBridge {
    fun load(c: Context): Layout =
        LayoutStore.load(c) ?: legacyFree(c) ?: rows(c)

    fun legacyFree(c: Context): Layout? {
        if (!Prefs.freeOn(c)) return null
        val heights = Prefs.freeHeights(c)
        val places = Prefs.freePos(c)
        if (places.isEmpty()) return null
        val width = Prefs.freeRefW(c).takeIf { it > 0f } ?: 360f
        val items = places.map { (key, p) ->
            val size = defaultSize(c, key)
            Item(
                key, p.x, p.y,
                if (p.w > 0f) p.w else size.first,
                heights[key] ?: size.second,
                Visibility.isVisible(key, { Prefs.show(c, it) }, { Prefs.showItem(c, it) }, Prefs.quickOn(c)),
            )
        }
        val parts = (1..4).filter { Prefs.shapeOn(c, it) }.flatMap { Prefs.shapeParts(c, it) }
        return Layout(width, Parts.withoutMerged(items, parts))
    }

    /** The old rows layout as a first editable 2.0 layout. This is a view of the settings, not a migration. */
    fun rows(c: Context): Layout {
        val rows = Prefs.rows(c)
        // The width of this screen (minus a margin), so the rows fit and can be reached by dragging
        val width = (c.resources.displayMetrics.widthPixels / c.resources.displayMetrics.density) - 24f
        val parts = (1..4).filter { Prefs.shapeOn(c, it) }.flatMap { Prefs.shapeParts(c, it) }
        fun item(key: String): Item {
            val (w, h) = defaultSize(c, key)
            return Item(
                key, 0f, 0f, w, h,
                Visibility.isVisible(key, { Prefs.show(c, it) }, { Prefs.showItem(c, it) }, Prefs.quickOn(c)),
            )
        }
        // Every section, in the order the widget uses (Sections order in Options)
        val arranged = Rows.arrange(
            Prefs.blockOrder(c).map { key -> (rows[key] ?: emptyList()).map(::item) },
            width,
        )
        val base = arranged.copy(items = Parts.withoutMerged(arranged.items, parts))
        val present = base.items.map { it.key }.toSet()
        return placeAll(base.copy(items = base.items + missing(c, present)), present)
    }

    /** Items the rows do not hold (the fast-dial and shortcut circles). Merged shapes are not shown yet. */
    private fun missing(c: Context, present: Set<String>): List<Item> =
        Prefs.FREE_KEYS
            .filter { it !in present && it != "refresh" && it != "updated" && !it.startsWith("merge") }
            .map { key ->
                val (w, h) = defaultSize(c, key)
                Item(key, 0f, 0f, w, h, Visibility.isVisible(key, { Prefs.show(c, it) }, { Prefs.showItem(c, it) }, Prefs.quickOn(c)))
            }

    /** Places the items without a place below the rows, in reading order. Hidden items get a place too (drawn faded). */
    private fun placeAll(layout: Layout, present: Set<String>): Layout {
        val forced = layout.copy(items = layout.items.map { it.copy(visible = true) })
        val placed = forced.reflowBelow(topKeys = present)
        return placed.copy(items = placed.items.map { p -> p.copy(visible = layout.item(p.key)?.visible ?: true) })
    }

    /** Approximate natural item size, scaled by the user's item-size setting. Used until real view measurements exist. */
    fun defaultSize(c: Context, key: String): Pair<Float, Float> {
        val scale = Prefs.itemScale(c, key) / 100f
        val base = when (key) {
            "clock" -> 92f to 44f
            "weather" -> 104f to 44f
            "date" -> 92f to 32f
            "maps" -> (if (Prefs.whereWidth(c) > 0) Prefs.whereWidth(c).toFloat() else 210f) to 44f
            "title" -> 88f to 32f
            "count" -> 40f to 26f
            "music" -> 270f to 64f
            "merge" -> 150f to 52f
            "merge2", "merge3", "merge4" -> 112f to 48f
            "d0", "d1", "d2", "d3", "d4" -> 52f to 68f
            "q0", "q1", "q2", "q3", "q4" -> 52f to 68f
            else -> 48f to 48f
        }
        return base.first * scale to base.second * scale
    }
}

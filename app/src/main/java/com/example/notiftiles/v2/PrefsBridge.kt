package com.example.notiftiles.v2

import android.content.Context
import com.example.notiftiles.Prefs

/** Reads current settings into a 2.0 Layout. Old 1.x settings stay read-only; a v2 layout wins if present. */
object PrefsBridge {
    /**
     * Set only while the editor builds its widget preview: the widget then draws this unsaved layout. It is cleared
     * straight after, so the home screen never shows an edit that has not been saved.
     */
    @Volatile var preview: Layout? = null

    /** Space (dp) added at the left of every item on the home screen; 0 = none. Own file, so no other setting is touched. */
    fun edgeDp(c: Context): Float = c.getSharedPreferences("nt_edge", Context.MODE_PRIVATE).getFloat("left", 0f).coerceAtLeast(0f)

    /** Space (dp) between rows on the home screen: each row sits this much lower than the one above; 0 = none. */
    fun rowGapDp(c: Context): Float = c.getSharedPreferences("nt_edge", Context.MODE_PRIVATE).getFloat("rows", 0f).coerceAtLeast(0f)

    fun setRowGapDp(c: Context, dp: Float) {
        c.getSharedPreferences("nt_edge", Context.MODE_PRIVATE).edit().putFloat("rows", dp.coerceAtLeast(0f)).apply()
    }

    fun setEdgeDp(c: Context, dp: Float) {
        c.getSharedPreferences("nt_edge", Context.MODE_PRIVATE).edit().putFloat("left", dp.coerceAtLeast(0f)).apply()
    }

    /** A shortcut that was not on the widget before: find it room in its row, or give it a new row, and save. */
    fun fitShortcut(c: Context, slot: Int) {
        if (!Prefs.freeOn(c)) return
        val saved = LayoutStore.load(c) ?: return
        val key = "q$slot"
        val (w, h) = defaultSize(c, key)
        val twin = saved.items.firstOrNull { it.key != key && it.key.startsWith("q") && it.visible }
        val item = Item(key, 0f, 0f, twin?.w ?: w, twin?.h ?: h, true)
        val base = if (saved.item(key) == null) saved.copy(items = saved.items + item) else saved.replacing(key, item)
        val room = Prefs.freeRefW(c).takeIf { it > 0f } ?: saved.width
        LayoutStore.save(c, base.fitNew(key, { it.startsWith("q") || it.startsWith("d") }, Prefs.freeGap(c).toFloat(), room))
    }

    fun load(c: Context): Layout =
        LayoutStore.load(c)?.let { withDials(c, withRefresh(c, tidy(c, withMusic(c, it)))) } ?: legacyFree(c) ?: rows(c)

    /** Fast dials 1-4 that have a contact and are not placed in a merged shape or the flower: these must be on the widget. */
    fun wantedDials(c: Context): List<String> {
        if (!Prefs.show(c, "dial")) return emptyList()
        val inShape = (1..4).filter { Prefs.shapeOn(c, it) }.flatMap { Prefs.shapeParts(c, it) }.toSet()
        return (0..3).filter { Prefs.dialNumber(c, it).isNotEmpty() }.map { "d$it" }
            .filter { it !in inShape && !com.example.notiftiles.FlowerStyle.takes(c, it) }
    }

    /**
     * alpha202: a fast dial with a contact could stay saved as hidden (or outside the widget) and there was no way to
     * bring it back. It returns to the start of its row, and that row is spaced evenly so nothing overlaps.
     */
    private fun withDials(c: Context, saved: Layout): Layout {
        var out = saved
        for (key in wantedDials(c)) {
            val old = out.item(key)
            if (old != null && old.visible && old.x > -old.w / 2f && old.x < out.width - old.w / 2f) continue
            val (dw, dh) = defaultSize(c, key)
            val circles = out.visibleItems.filter { it.key != key && (it.key.startsWith("d") || it.key.startsWith("q")) && it.key != "date" }
            val top = circles.minOfOrNull { it.y }
            val row = if (top == null) emptyList() else circles.filter { it.y - top < it.h / 2f }.sortedBy { it.x }
            val twin = row.firstOrNull()
            val back = Item(key, 0f, twin?.y ?: old?.y ?: 0f, twin?.w ?: dw, twin?.h ?: dh, true)
            val all = listOf(back) + row
            val free = out.width - all.sumOf { it.w.toDouble() }.toFloat()
            val gap = if (all.size > 1) maxOf(0f, free / (all.size - 1)) else 0f
            var x = 0f
            for (i in all) {
                val moved = i.copy(x = x)
                out = if (out.item(i.key) == null) out.copy(items = out.items + moved) else out.replacing(i.key, moved)
                x += i.w + gap
            }
        }
        return out
    }

    /**
     * A layout saved before the music tile existed has no music entry, so it could never be moved in Move.
     * Give it a place below the others; its visibility still follows its switch.
     */
    private fun withMusic(c: Context, saved: Layout): Layout {
        if (saved.items.any { it.key == "music" }) return saved
        val present = saved.items.map { it.key }.toSet()
        val (mw, mh) = defaultSize(c, "music")
        val music = Item(
            "music", 0f, 0f, mw, mh,
            Visibility.isVisible("music", { Prefs.show(c, it) }, { Prefs.showItem(c, it) }, Prefs.quickOn(c)),
        )
        return placeAll(c, saved.copy(items = saved.items + music), present)
    }

    /**
     * A saved 2.0 layout made safe to edit and draw: an item with no width or height gets its default size (it could
     * not be grabbed), every shape that is on gets a place (merged shape 4 was missing), and overlaps are separated.
     */
    private fun tidy(c: Context, saved: Layout): Layout {
        val sized = saved.copy(items = saved.items.map { i ->
            if (i.w > 0f && i.h > 0f) i else {
                val (w, h) = defaultSize(c, i.key)
                i.copy(w = if (i.w > 0f) i.w else w, h = if (i.h > 0f) i.h else h)
            }
        })
        // A saved layout is never rearranged: the places the user chose stay (a push-down on every load put merged
        // shapes back under the other items). Only a shape with no place yet is added, in the first free spot at the top.
        return addShapes(c, sized)
    }

    /** The refresh icon is an item of its own, so it can be dragged and saved like the others (it had no place in a saved layout). */
    private fun withRefresh(c: Context, base: Layout): Layout {
        if (base.item("refresh") != null) return base
        val (w, h) = defaultSize(c, "refresh")
        val item = Item("refresh", maxOf(0f, (base.width - w) / 2f), Prefs.freeGridTop(c) + 8f, w, h, Prefs.refreshShow(c))
        return base.copy(items = base.items + item)
    }

    /** Adds each merged shape that is on but has no place yet, one by one, in the first free spot near the top. */
    private fun addShapes(c: Context, base: Layout): Layout {
        var out = base
        val present = base.items.map { it.key }.toSet()
        for (shape in shapeItems(c).filter { it.key !in present }) {
            out = out.copy(items = out.items + shape).withFreeSpot(shape.key)
        }
        return out
    }

    /** What the widget draws: the editor's unsaved layout while the editor builds its preview, otherwise the saved one. */
    fun forWidget(c: Context): Layout = preview ?: load(c)

    /** Each merged shape that is on and holds items is an item of its own ("merge" = shape 1, then "merge2" to "merge4"). */
    private fun shapeItems(c: Context): List<Item> = (1..4)
        .filter { Prefs.shapeOn(c, it) && Prefs.shapeParts(c, it).isNotEmpty() }
        .map { n ->
            val key = if (n == 1) "merge" else "merge$n"
            val (w, h) = defaultSize(c, key)
            Item(key, 0f, 0f, w, h, true)
        }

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
        // The music tile has no saved place until it is first moved, so it was missing from Move. Give it a place below the
        // saved items, the same way the home screen shows it (its visibility still follows its switch and whether music plays).
        val present = items.map { it.key }.toSet()
        val withMusic = if ("music" in present) Layout(width, items) else {
            val (mw, mh) = defaultSize(c, "music")
            val music = Item(
                "music", 0f, 0f, mw, mh,
                Visibility.isVisible("music", { Prefs.show(c, it) }, { Prefs.showItem(c, it) }, Prefs.quickOn(c)),
            )
            placeAll(c, Layout(width, items + music), present)
        }
        // A shape with no saved place yet goes under the saved items (the saved places never change)
        return addShapes(c, withMusic.copy(items = Parts.withoutMerged(withMusic.items, parts)))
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
        return placeAll(c, base.copy(items = base.items + missing(c, present)), present)
    }

    /** Items the rows do not hold (the fast-dial and shortcut circles, and the merged shapes that are on). */
    private fun missing(c: Context, present: Set<String>): List<Item> =
        Prefs.FREE_KEYS
            .filter { it !in present && it != "refresh" && it != "updated" && !it.startsWith("merge") }
            .map { key ->
                val (w, h) = defaultSize(c, key)
                Item(key, 0f, 0f, w, h, Visibility.isVisible(key, { Prefs.show(c, it) }, { Prefs.showItem(c, it) }, Prefs.quickOn(c)))
            } + shapeItems(c).filter { it.key !in present }

    /** Places the items without a place below the rows, in reading order. Hidden items get a place too (drawn faded). */
    private fun placeAll(c: Context, layout: Layout, present: Set<String>): Layout {
        val forced = layout.copy(items = layout.items.map { it.copy(visible = true) })
        val placed = forced.reflowBelow(topKeys = present, gap = Prefs.freeGap(c).toFloat())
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
            "bell" -> 26f to 26f
            "bell" -> 26f to 26f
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

package com.example.notiftiles.v2

import android.content.Context
import com.example.notiftiles.Prefs

/** Reads the current 1.x settings into a 2.0 Layout. Read only. Returns null for the old rows layout. */
object PrefsBridge {
    fun load(c: Context): Layout? {
        if (!Prefs.freeOn(c)) return null
        val heights = Prefs.freeHeights(c)
        val places = Prefs.freePos(c)
        val width = Prefs.freeRefW(c).takeIf { it > 0f } ?: 360f
        val items = places.map { (key, p) ->
            Item(
                key, p.x, p.y,
                if (p.w > 0f) p.w else 44f,
                heights[key] ?: 44f,
                Visibility.isVisible(key, { Prefs.show(c, it) }, { Prefs.showItem(c, it) }, Prefs.quickOn(c)),
            )
        }
        val parts = (1..4).filter { Prefs.shapeOn(c, it) }.flatMap { Prefs.shapeParts(c, it) }
        return Layout(width, Parts.withoutMerged(items, parts))
    }
}

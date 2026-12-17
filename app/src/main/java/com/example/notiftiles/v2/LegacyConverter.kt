package com.example.notiftiles.v2

import com.example.notiftiles.FreeCodec

/** Turns a 1.x free layout ("key=x,y,w;...") into a 2.0 Layout. The old settings are only read, never changed. */
object LegacyConverter {
    fun convert(
        freePos: String,
        validKeys: Collection<String>,
        refWidth: Float,
        sizeOf: (String) -> Pair<Float, Float>,
        visible: (String) -> Boolean,
    ): Layout {
        val width = if (refWidth > 0f) refWidth else 360f
        val items = FreeCodec.parse(freePos, validKeys).map { (key, spot) ->
            val (w, h) = sizeOf(key)
            Item(key, spot.x, spot.y, if (spot.w > 0f) spot.w else w, h, visible(key))
        }
        return Layout(width, items)
    }
}

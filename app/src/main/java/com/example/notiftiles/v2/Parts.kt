package com.example.notiftiles.v2

/** Parts inside a merged shape are drawn by the shape, not as separate items. */
object Parts {
    fun freeKey(part: String): String = when (part) {
        "w_where" -> "maps"
        else -> part.removePrefix("w_")
    }

    fun withoutMerged(items: List<Item>, parts: Collection<String>): List<Item> {
        val inside = parts.map(::freeKey).toSet()
        return items.filter { it.key !in inside }
    }
}

/** A first 2.0 layout for people on the old rows layout: each row centred, one under the other. */
object Rows {
    fun arrange(rows: List<List<Item>>, width: Float, gap: Float = 6f): Layout {
        var y = 0f
        val out = mutableListOf<Item>()
        for (row in rows) {
            val shown = row.filter { it.visible }
            if (shown.isEmpty()) continue
            val used = shown.sumOf { it.w.toDouble() }.toFloat()
            val space = if (shown.size > 1) minOf(gap, maxOf(0f, (width - used) / (shown.size - 1))) else 0f
            var x = maxOf(0f, (width - used - space * (shown.size - 1)) / 2f)
            for (item in shown) {
                out += item.copy(x = x, y = y)
                x += item.w + space
            }
            y += shown.maxOf { it.h } + gap
        }
        return Layout(width, out)
    }
}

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
    /** Each row is placed centred, one under the other. A row wider than [width] wraps onto more lines. */
    fun arrange(rows: List<List<Item>>, width: Float, gap: Float = 6f): Layout {
        var y = 0f
        val out = mutableListOf<Item>()
        for (row in rows) {
            val lines = mutableListOf<MutableList<Item>>()
            var cur = mutableListOf<Item>()
            var curW = 0f
            for (item in row.filter { it.visible }) {
                val need = if (cur.isEmpty()) item.w else curW + gap + item.w
                if (cur.isNotEmpty() && need > width) {
                    lines.add(cur)
                    cur = mutableListOf()
                    curW = 0f
                }
                curW = if (cur.isEmpty()) item.w else curW + gap + item.w
                cur.add(item)
            }
            if (cur.isNotEmpty()) lines.add(cur)
            for (shown in lines) {
                val used = shown.sumOf { it.w.toDouble() }.toFloat()
                val space = if (shown.size > 1) minOf(gap, maxOf(0f, (width - used) / (shown.size - 1))) else 0f
                var x = maxOf(0f, (width - used - space * (shown.size - 1)) / 2f)
                for (item in shown) {
                    out += item.copy(x = x, y = y)
                    x += item.w + space
                }
                y += shown.maxOf { it.h } + gap
            }
        }
        return Layout(width, out)
    }
}

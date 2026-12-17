package com.example.notiftiles.v2

import kotlin.math.abs

/** What the single editor can do to a Layout. Plain Kotlin, so every action is testable. */
fun Layout.snappedMove(key: String, x: Float, y: Float, reach: Float = 8f): Layout {
    val me = items.firstOrNull { it.key == key } ?: return this
    val others = items.filter { it.key != key && it.visible }
    fun snap(v: Float, lines: List<Float>) =
        lines.filter { abs(it - v) <= reach }.minByOrNull { abs(it - v) } ?: v
    val sx = snap(x, others.map { it.x } + 0f + (width - me.w) + (width - me.w) / 2f)
    val sy = snap(y, others.map { it.y } + 0f)
    return move(key, sx, sy)
}

/** Make one item bigger or smaller; neighbours give way. */
fun Layout.resize(key: String, percent: Int): Layout {
    val me = items.firstOrNull { it.key == key } ?: return this
    val s = percent.coerceIn(50, 250) / 100f
    val w = minOf(me.w * s, width)
    val grown = copy(items = items.map { if (it.key == key) it.copy(w = w, h = me.h * s) else it })
    return grown.move(key, me.x, me.y)
}

/** Items that start at about the same height get one shared top line. */
fun Layout.alignRows(reach: Float = 12f): Layout {
    var line = -1000f
    val tops = items.filter { it.visible }.sortedBy { it.y }.associate {
        if (it.y - line > reach) line = it.y
        it.key to line
    }
    return copy(items = items.map { i -> tops[i.key]?.let { i.copy(y = it) } ?: i })
}

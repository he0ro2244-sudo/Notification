package com.example.notiftiles.v2

/**
 * Brings a saved layout inside the widget using only the saved numbers (what the home screen is drawn from).
 * A merged row wider than the screen gets less space between its parts; then anything sticking out moves in.
 */
object Fit {
    /** A merged row: [parts] in it, the space setting [gap], its lowest value [floor], and how many spaces count. */
    class Shape(val key: String, val parts: Int, val gap: Int, val floor: Int)

    class Result(val items: List<Item>, val gaps: Map<String, Int>, val stillWide: List<String>)

    private const val SIDE = 8f

    fun fit(items: List<Item>, shapes: List<Shape>, width: Float): Result {
        val gaps = HashMap<String, Int>()
        val wide = ArrayList<String>()
        val room = width - 2 * SIDE
        val out = items.map { item ->
            // the music tile is sized by the widget itself; hidden or parked loose items are left alone
            if (item.key == "music" || !item.visible) return@map item
            var w = item.w
            var x = item.x
            val s = shapes.firstOrNull { it.key == item.key }
            if (s != null && w > room && s.parts > 0) {
                val need = kotlin.math.ceil((w - room) / s.parts).toInt()
                val gap = maxOf(s.floor, s.gap - need)
                if (gap < s.gap) {
                    gaps[s.key] = gap
                    w -= (s.gap - gap) * s.parts
                }
                x = (width - w) / 2f
            }
            if (w > room) wide.add(item.key)
            else x = x.coerceIn(SIDE, width - SIDE - w)
            item.copy(x = x, w = w)
        }
        return Result(out, gaps, wide)
    }
}

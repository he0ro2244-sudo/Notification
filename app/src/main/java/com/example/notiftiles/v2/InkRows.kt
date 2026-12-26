package com.example.notiftiles.v2

/**
 * Lines up rows from what was measured on screen (the visible edges of letters and icons, in dp).
 * A [Unit] is one merged shape or one loose item. Nothing here reads saved widths.
 */
object InkRows {
    /** [parts] and [gap] matter only for merged shapes: [parts] spaces change with the gap, never below [floor]. */
    class Unit(val key: String, val left: Float, val right: Float, val middle: Float, val parts: Int = 1, val gap: Int = 0, val floor: Int = 0, val inner: List<Part> = emptyList(), val top: Float = middle, val bottom: Float = middle) {
        val span: Float get() = right - left
        /** How many dp the visible span changes when the gap changes by 1. */
        val spaces: Int get() = (parts - 1).coerceAtLeast(0)
    }

    /** One visible letter or icon inside a merged shape, and the shift it has now. */
    class Part(val key: String, val left: Float, val right: Float, val shift: Int = 0)

    /** The new gap, and where the visible left edge of the unit should end up. */
    class Move(val key: String, val gap: Int, val left: Float, val shifts: Map<String, Int> = emptyMap(), val down: Float = 0f)

    enum class Mode { LEFT, FIT, NEAT }

    fun rows(units: List<Unit>): List<List<Unit>> {
        val out = ArrayList<ArrayList<Unit>>()
        for (u in units.sortedBy { it.middle }) {
            // one line: the middles are close
            if (out.isNotEmpty() && u.middle <= out.last().first().bottom) out.last().add(u) else out.add(arrayListOf(u))
        }
        return out.map { row -> row.sortedBy { it.left } }
    }

    /** The side space as it is now: the top line's own left edge, kept on screen. The same is used on the right. */
    fun side(units: List<Unit>, width: Float): Float =
        (rows(units).firstOrNull()?.minOf { it.left } ?: 0f).coerceAtLeast(0f)

    /** How far each line moves down (or up) so the space between lines is the same: the middle one of the spaces there now. */
    fun rowShifts(units: List<Unit>): Map<String, Float> {
        val all = rows(units)
        val spaces = (1 until all.size).map { i -> all[i].minOf { it.top } - all[i - 1].maxOf { it.bottom } }
        if (spaces.isEmpty()) return emptyMap()
        val space = spaces.sorted()[(spaces.size - 1) / 2].coerceAtLeast(0f)
        val out = HashMap<String, Float>()
        var end = all[0].maxOf { it.bottom }
        for (row in all.drop(1)) {
            val down = end + space - row.minOf { it.top }
            for (u in row) out[u.key] = down
            end = row.maxOf { it.bottom } + down
        }
        return out
    }

    fun arrange(units: List<Unit>, width: Float, margin: Float, mode: Mode): List<Move> {
        val all = rows(units)
        val room = width - 2 * margin
        val moves = ArrayList<Move>()
        for (row in all) {
            if (mode == Mode.LEFT) {
                // only the line's start moves; the spaces stay as they are
                val shift = margin - row.first().left
                for (u in row) moves.add(Move(u.key, u.gap, u.left + shift))
                continue
            }
            // every line fills side to side, with the same visible space between all its letters, icons and words
            fun widths(u: Unit) = if (u.inner.size > 1) u.inner.sumOf { (it.right - it.left).toDouble() }.toFloat() else u.span
            fun count(u: Unit) = if (u.inner.size > 1) u.inner.size else 1
            val items = row.sumOf { count(it) }
            val between = if (items > 1) maxOf(0f, (room - row.sumOf { widths(it).toDouble() }.toFloat()) / (items - 1)) else 0f
            var x = margin
            for (u in row) {
                val span = widths(u) + between * (count(u) - 1)
                moves.add(if (u.inner.size > 1) even(u, span, x) else Move(u.key, u.gap, x))
                x += span + between
            }
        }
        if (mode == Mode.LEFT) return moves
        val down = rowShifts(units)
        return moves.map { Move(it.key, it.gap, it.left, it.shifts, down[it.key] ?: 0f) }
    }

    private fun even(u: Unit, want: Float, margin: Float): Move {
        val parts = u.inner.sortedBy { it.left }
        val between = (want - parts.sumOf { (it.right - it.left).toDouble() }.toFloat()) / (parts.size - 1)
        // how far each part has to move from where it is now, counted from the first one
        var x = 0f
        val moved = parts.map { p ->
            val d = x - (p.left - parts[0].left)
            x += p.right - p.left + between
            Math.round(d)
        }
        // each shift also pushes the parts after it, so a part only needs the change of the space before it
        val steps = (1 until parts.size).map { moved[it] - moved[it - 1] }
        // the shape's own spacing takes the common share, the shifts only the differences (they are limited to -30..40)
        val gap = (u.gap + Math.round(steps.average().toFloat())).coerceAtLeast(u.floor)
        val shifts = (1 until parts.size).associate { parts[it].key to (parts[it].shift + steps[it - 1] - (gap - u.gap)) }
        return Move(u.key, gap, margin, shifts)
    }
}

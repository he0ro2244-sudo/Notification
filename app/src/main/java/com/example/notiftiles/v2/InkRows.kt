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

    private const val MIN_BETWEEN = 0f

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
        fun between(row: List<Unit>) = (1 until row.size).map { row[it].left - row[it - 1].right }
        fun total(row: List<Unit>) = row.sumOf { it.span.toDouble() }.toFloat() + between(row).sum()
        // Neat: every row with something to stretch ends where the widest row ends
        val target = minOf(room, all.maxOfOrNull { total(it) } ?: room)
        val moves = ArrayList<Move>()
        for (row in all) {
            // a line that is one merged shape: make the visible space between its parts equal, whatever their widths
            val only = row.singleOrNull()
            if (mode != Mode.LEFT && only != null && only.inner.size > 1) {
                moves.add(even(only, if (mode == Mode.NEAT) target else minOf(only.span, room), margin))
                continue
            }
            val gaps = row.associate { it.key to it.gap }.toMutableMap()
            var space = between(row)
            val spaces = row.sumOf { it.spaces }
            // too wide: the room between two units on the line goes first, the parts' own spacing only after that
            var over = total(row) - room
            if (mode != Mode.LEFT && over > 0f) space = space.map { gap ->
                val cut = minOf(over, maxOf(0f, gap - MIN_BETWEEN)).coerceAtLeast(0f)
                over -= cut
                gap - cut
            }
            val now = row.sumOf { it.span.toDouble() }.toFloat() + space.sum()
            val want = when {
                mode == Mode.LEFT -> now
                mode == Mode.NEAT -> target
                else -> minOf(now, room)
            }
            if (spaces > 0 && kotlin.math.abs(now - want) > 1f) {
                // shrink rounds up (it must fit), stretch rounds down (it must not stick out)
                val step = kotlin.math.floor((want - now) / spaces).toInt()
                for (u in row) if (u.spaces > 0) gaps[u.key] = (u.gap + step).coerceAtLeast(u.floor)
            }
            val spans = row.map { it.span + (gaps.getValue(it.key) - it.gap) * it.spaces }
            // Neat: what the whole steps left over goes between the units, so the line still ends where the others do
            if (mode == Mode.NEAT && space.isNotEmpty()) {
                val left = target - spans.sum() - space.sum()
                if (left > 0f) space = space.map { it + left / space.size }
            }
            var x = margin
            row.forEachIndexed { i, u ->
                moves.add(Move(u.key, gaps.getValue(u.key), x))
                x += spans[i] + space.getOrElse(i) { 0f }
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

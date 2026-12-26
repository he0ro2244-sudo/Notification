package com.example.notiftiles.v2

/**
 * Lines up rows from what was measured on screen (the visible edges of letters and icons, in dp).
 * A [Unit] is one merged shape or one loose item. Nothing here reads saved widths.
 */
object InkRows {
    /** [parts] and [gap] matter only for merged shapes: [parts] spaces change with the gap, never below [floor]. */
    class Unit(val key: String, val left: Float, val right: Float, val middle: Float, val parts: Int = 1, val gap: Int = 0, val floor: Int = 0) {
        val span: Float get() = right - left
        /** How many dp the visible span changes when the gap changes by 1. */
        val spaces: Int get() = (parts - 1).coerceAtLeast(0)
    }

    /** The new gap, and where the visible left edge of the unit should end up. */
    class Move(val key: String, val gap: Int, val left: Float)

    enum class Mode { LEFT, FIT, NEAT }

    private const val MIN_BETWEEN = 6f

    fun rows(units: List<Unit>): List<List<Unit>> {
        val out = ArrayList<ArrayList<Unit>>()
        for (u in units.sortedBy { it.middle }) {
            // one line: the middles are close
            if (out.isNotEmpty() && u.middle - out.last().first().middle < 24f) out.last().add(u) else out.add(arrayListOf(u))
        }
        return out.map { row -> row.sortedBy { it.left } }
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
            if (spaces > 0 && kotlin.math.abs(now - want) > 3f) {
                // shrink rounds up (it must fit), stretch rounds down (it must not stick out)
                val step = kotlin.math.floor((want - now) / spaces).toInt()
                for (u in row) if (u.spaces > 0) gaps[u.key] = (u.gap + step).coerceIn(u.floor, 80)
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
        return moves
    }
}

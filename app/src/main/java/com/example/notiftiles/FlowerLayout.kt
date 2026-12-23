package com.example.notiftiles

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

// Where each bubble goes, measured from the centre (the close button). Plain maths, no Android.
object FlowerLayout {
    class Spot(val x: Float, val y: Float)

    /** [n] places for bubbles of width [s], for the opening style [open] (see FlowerStyle.OPENS). */
    fun spots(open: Int, n: Int, s: Float): List<Spot> = when (open) {
        1 -> rings(n, s * 1.6f, s * 1.25f, 2 * PI, -PI / 2, 8)
        2 -> rings(n, s * 1.6f, s * 1.2f, PI, PI, Int.MAX_VALUE)
        3 -> square(n, s * 1.15f)
        4 -> heart(n, s)
        5 -> grid(n, s * 1.15f)
        else -> rings(n, s * 1.3f, s * 1.1f, 2 * PI, -PI / 2, Int.MAX_VALUE)
    }

    // Circles (or arcs) one outside the other, each holding as many bubbles as fit
    private fun rings(n: Int, first: Float, step: Float, sweep: Double, start: Double, firstMax: Int): List<Spot> {
        val out = mutableListOf<Spot>()
        val full = sweep > PI * 1.5
        var r = first
        var ring = 0
        while (out.size < n) {
            val arc = (sweep * r / (first / 1.3f * 1.08f)).toInt()
            var room = max(1, if (full) arc else arc + 1)
            if (ring == 0) room = minOf(room, firstMax)
            val count = minOf(room, n - out.size)
            for (i in 0 until count) {
                val part = if (full) i.toDouble() / count else if (count == 1) 0.5 else i.toDouble() / (count - 1)
                val a = start + sweep * part + (if (full && ring % 2 == 1) PI / count else 0.0)
                out.add(Spot(r * cos(a).toFloat(), r * sin(a).toFloat()))
            }
            r += step
            ring++
        }
        return out
    }

    // The cells round the edge of a 3x3 square, then of a 5x5 one, and so on
    private fun square(n: Int, cell: Float): List<Spot> {
        val out = mutableListOf<Spot>()
        var k = 1
        while (out.size < n) {
            val edge = mutableListOf<Spot>()
            for (i in -k until k) edge.add(Spot(i * cell, -k * cell))
            for (i in -k until k) edge.add(Spot(k * cell, i * cell))
            for (i in k downTo -k + 1) edge.add(Spot(i * cell, k * cell))
            for (i in k downTo -k + 1) edge.add(Spot(-k * cell, i * cell))
            val count = minOf(edge.size, n - out.size)
            // A part-filled edge is spread evenly instead of bunched on one side
            for (i in 0 until count) out.add(edge[i * edge.size / count])
            k++
        }
        return out
    }

    // Equal steps along a heart outline around the close button
    private fun heart(n: Int, s: Float): List<Spot> {
        if (n == 0) return emptyList()
        val pts = (0..360).map { i ->
            val t = 2 * PI * i / 360
            val x = 16 * sin(t) * sin(t) * sin(t)
            val y = -(13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t))
            Pair(x.toFloat(), y.toFloat())
        }
        val len = FloatArray(pts.size)
        for (i in 1 until pts.size)
            len[i] = len[i - 1] + hypot(pts[i].first - pts[i - 1].first, pts[i].second - pts[i - 1].second)
        val total = len[len.size - 1]
        // Big enough that neighbours do not touch, and never smaller than a heart that clears the centre
        val scale = max(n * s * 1.12f / total, s * 2.4f / 16f)
        return (0 until n).map { i ->
            val want = total * i / n
            val j = len.indexOfFirst { it >= want }.coerceAtLeast(0)
            Spot(pts[j].first * scale, pts[j].second * scale)
        }
    }

    // Rows of four above the close button
    private fun grid(n: Int, cell: Float): List<Spot> {
        val rows = (n + 3) / 4
        return (0 until n).map { i ->
            val inRow = minOf(4, n - i / 4 * 4)
            Spot((i % 4 - (inRow - 1) / 2f) * cell, -(rows - i / 4) * cell)
        }
    }
}

package com.example.notiftiles.v3

/**
 * Every editing action, as plain functions from one Board to the next. No Android here, so each action is tested.
 * One rule runs through all of them: only [neat], [pack] and [alignRows] may move many nodes; [move], [space] and [spread]
 * touch only what they must, and nothing here ever changes what is inside a shape except [spread] and [resize].
 */
object Engine {
    private const val EPS = 0.01f

    /** Moves one node. It stays where it is dropped (inside the widget); anything it lands on is pushed down. */
    fun move(b: Board, id: String, x: Float, y: Float): Board {
        val target = b.node(id) ?: return b
        val dropped = b.inside(target.copy(x = x, y = y))
        return settle(b.replacing(id, dropped), keep = id)
    }

    /** Pushes nodes down until no two visible nodes overlap. The node [keep] never moves. */
    fun settle(b: Board, keep: String? = null): Board {
        val placed = mutableListOf<Node>()
        val order = b.visibleNodes.sortedWith(compareBy({ if (it.id == keep) 0 else 1 }, { it.y }, { it.x }))
        for (n in order) {
            var next = n
            if (n.id != keep) {
                while (true) {
                    val hit = placed.firstOrNull { it.overlaps(next) } ?: break
                    next = next.copy(y = hit.bottom)
                }
            }
            placed += next
        }
        val byId = placed.associateBy { it.id }
        return b.copy(nodes = b.nodes.map { byId[it.id] ?: it })
    }

    /**
     * Resizes a node. A plain tile just changes size. A merged shape keeps its parts' own sizes and moves them apart or together,
     * so making a shape wider puts room between its parts. It never makes parts overlap: the smallest size is where they touch.
     */
    fun resize(b: Board, id: String, w: Float, h: Float): Board {
        val n = b.node(id) ?: return b
        if (!n.isShape) {
            val r = b.inside(n.copy(w = maxOf(8f, w), h = maxOf(8f, h)))
            return settle(b.replacing(id, r), keep = id)
        }
        val wide = scaleAxis(n.parts, n.w, w, horizontal = true)
        val both = scaleAxis(wide.second, n.h, h, horizontal = false)
        val r = b.inside(Node.shape(n.id, n.x, n.y, both.second, n.visible))
        return settle(b.replacing(id, r), keep = id)
    }

    /** Grows (or, with a negative [delta], shrinks) a merged shape sideways by [delta] dp: the room between its parts changes. */
    fun spread(b: Board, id: String, delta: Float): Board {
        val n = b.node(id) ?: return b
        if (!n.isShape) return b
        return resize(b, id, n.w + delta, n.h)
    }

    /** Sets the gap between the parts of a row-shaped merged shape to exactly [gap] dp (parts keep their order and height). */
    fun setGap(b: Board, id: String, gap: Float): Board {
        val n = b.node(id) ?: return b
        if (!n.isShape) return b
        var cx = 0f
        val parts = n.parts.sortedBy { it.dx }.map { p -> p.copy(dx = cx).also { cx += p.w + maxOf(0f, gap) } }
        val r = b.inside(Node.shape(n.id, n.x, n.y, parts, n.visible))
        return settle(b.replacing(id, r), keep = id)
    }

    /**
     * Space: in each row, nodes closer than [gap] are pushed apart (left to right). Nodes already further apart stay exactly where
     * they are. If the row would stick out on the right it slides left. Nothing inside a shape changes.
     */
    fun space(b: Board, gap: Float): Board {
        val g = maxOf(0f, gap)
        var cur = b
        for (row in b.rows()) {
            val moved = mutableListOf<Node>()
            var edge = Float.NEGATIVE_INFINITY
            for (n in row) {
                val x = if (moved.isEmpty()) n.x else maxOf(n.x, edge + g)
                moved += n.copy(x = x)
                edge = x + n.w
            }
            val over = moved.last().right - b.width
            val shift = if (over > EPS) minOf(over, moved.first().x) else 0f
            for (m in moved) cur = cur.replacing(m.id, m.copy(x = m.x - shift))
        }
        return settle(cur)
    }

    /** Pack: every row starts at the left edge and its nodes follow each other [gap] dp apart. */
    fun pack(b: Board, gap: Float): Board {
        val g = maxOf(0f, gap)
        var cur = b
        for (row in b.rows()) {
            var x = 0f
            for (n in row) {
                cur = cur.replacing(n.id, n.copy(x = x))
                x += n.w + g
            }
        }
        return settle(cur)
    }

    /** Align rows: nodes of one row share the row's top edge. */
    fun alignRows(b: Board): Board {
        var cur = b
        for (row in b.rows()) {
            val top = row.minOf { it.y }
            for (n in row) cur = cur.replacing(n.id, n.copy(y = top))
        }
        return settle(cur)
    }

    /**
     * Neat all: separate overlaps, line each row up, then keep at least [gap] between neighbours. It only moves nodes;
     * it never touches a shape's insides, and far-apart nodes stay far apart.
     */
    fun neat(b: Board, gap: Float): Board = space(alignRows(settle(b)), gap)

    /**
     * Stretch to width: every node's left edge is multiplied by one factor so the rightmost node ends [margin] dp from the right
     * edge. Sizes and what is inside shapes do not change, and the spacing proportions between groups stay. Already wide = unchanged.
     */
    fun stretch(b: Board, margin: Float = 8f): Board {
        val anchor = b.visibleNodes.maxByOrNull { it.right } ?: return b
        if (anchor.x <= 0f) return b
        val k = (b.width - margin - anchor.w) / anchor.x
        if (k <= 1.001f) return b
        return settle(b.copy(nodes = b.nodes.map { it.copy(x = minOf(it.x * k, maxOf(0f, b.width - it.w))) }))
    }

    /** Shows or hides a node; messages start under the lowest *visible* node. */
    fun setVisible(b: Board, id: String, visible: Boolean): Board {
        val n = b.node(id) ?: return b
        return b.replacing(id, n.copy(visible = visible))
    }

    // Scales the parts' places along one axis so the node gets [newSize]; returns (size actually reached, new parts).
    private fun scaleAxis(parts: List<Part>, size: Float, newSize: Float, horizontal: Boolean): Pair<Float, List<Part>> {
        fun pos(p: Part) = if (horizontal) p.dx else p.dy
        fun len(p: Part) = if (horizontal) p.w else p.h
        fun cross(p: Part) = if (horizontal) p.dy else p.dx
        fun crossLen(p: Part) = if (horizontal) p.h else p.w
        val anchor = parts.maxByOrNull { pos(it) + len(it) } ?: return size to parts
        val span = size - len(anchor)
        if (span <= EPS) return size to parts
        var r = (newSize - len(anchor)) / span
        // Smallest allowed ratio: neighbours that share a row (or column) must not overlap.
        val sorted = parts.sortedBy { pos(it) }
        var rMin = 0f
        for (i in sorted.indices) for (j in i + 1 until sorted.size) {
            val a = sorted[i]; val c = sorted[j]
            val sharesLine = cross(a) < cross(c) + crossLen(c) && cross(c) < cross(a) + crossLen(a)
            val d = pos(c) - pos(a)
            if (sharesLine && d > EPS) rMin = maxOf(rMin, len(a) / d)
        }
        if (r < rMin) r = rMin
        val scaled = parts.map { p ->
            val v = pos(p) * r
            if (horizontal) p.copy(dx = v) else p.copy(dy = v)
        }
        return (len(anchor) + span * r) to scaled
    }
}

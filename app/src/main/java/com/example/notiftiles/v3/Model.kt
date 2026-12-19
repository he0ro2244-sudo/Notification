package com.example.notiftiles.v3

/** One piece inside a merged shape. Its place (dx, dy) is relative to the shape's top-left corner. All sizes are in dp. */
data class Part(val id: String, val dx: Float, val dy: Float, val w: Float, val h: Float) {
    val right: Float get() = dx + w
    val bottom: Float get() = dy + h
}

/**
 * Everything on the widget is a Node. A plain tile has no parts. A merged shape is a Node whose [parts] are placed inside it.
 * The shape's box is always exactly as big as its parts need ([Node.shape] makes it so), so a shape has no hidden empty
 * margin: x = 0 really is the left edge. This is the one model for the editor, the widget and the saved layout.
 */
data class Node(
    val id: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val visible: Boolean = true,
    val parts: List<Part> = emptyList(),
) {
    val isShape: Boolean get() = parts.isNotEmpty()
    val right: Float get() = x + w
    val bottom: Float get() = y + h
    fun overlaps(o: Node) = x < o.right && o.x < right && y < o.bottom && o.y < bottom

    companion object {
        /** Builds a merged shape from parts; the box is fitted around them and the parts are moved so the box starts at 0,0. */
        fun shape(id: String, x: Float, y: Float, parts: List<Part>, visible: Boolean = true): Node {
            require(parts.isNotEmpty()) { "A shape needs at least one part" }
            val left = parts.minOf { it.dx }
            val top = parts.minOf { it.dy }
            val moved = parts.map { it.copy(dx = it.dx - left, dy = it.dy - top) }
            return Node(id, x, y, moved.maxOf { it.right }, moved.maxOf { it.bottom }, visible, moved)
        }

        /** A shape whose parts sit in one row, [gap] dp apart. */
        fun row(id: String, x: Float, y: Float, sizes: List<Triple<String, Float, Float>>, gap: Float): Node {
            var cx = 0f
            val parts = sizes.map { (pid, w, h) -> Part(pid, cx, 0f, w, h).also { cx += w + gap } }
            return shape(id, x, y, parts)
        }
    }
}

/** The whole home-screen layout. [width] is the widget's width; messages start [messageGap] under the lowest visible node. */
data class Board(val width: Float, val nodes: List<Node>, val messageGap: Float = 10f) {
    val visibleNodes: List<Node> get() = nodes.filter { it.visible }

    val messagesTop: Float
        get() = visibleNodes.maxOfOrNull { it.bottom }?.plus(messageGap) ?: 0f

    fun node(id: String): Node? = nodes.firstOrNull { it.id == id }

    fun replacing(id: String, n: Node): Board = copy(nodes = nodes.map { if (it.id == id) n else it })

    fun without(ids: Collection<String>): Board = copy(nodes = nodes.filter { it.id !in ids })

    /** Keeps a node inside the widget. */
    internal fun inside(n: Node): Node =
        n.copy(x = n.x.coerceIn(0f, maxOf(0f, width - n.w)), y = maxOf(0f, n.y))

    /** Rows: visible nodes grouped by height, each row ordered from left to right. A node joins a row when its middle is inside the row's span. */
    fun rows(): List<List<Node>> {
        val out = mutableListOf<MutableList<Node>>()
        var top = 0f
        var bottom = -1f
        for (n in visibleNodes.sortedWith(compareBy({ it.y }, { it.x }))) {
            val mid = n.y + n.h / 2f
            if (out.isEmpty() || mid > bottom) {
                out += mutableListOf(n); top = n.y; bottom = n.bottom
            } else {
                out.last() += n
                bottom = maxOf(bottom, n.bottom)
                top = minOf(top, n.y)
            }
        }
        return out.map { r -> r.sortedBy { it.x } }
    }
}

package com.example.notiftiles.v2

/** One thing on the widget. All sizes are in dp. */
data class Item(val key: String, val x: Float, val y: Float, val w: Float, val h: Float, val visible: Boolean = true) {
    val right: Float get() = x + w
    val bottom: Float get() = y + h
    fun overlaps(o: Item) = x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h
}

/** The single source of truth for where everything is. Plain Kotlin, no Android, so it can be tested. */
data class Layout(val width: Float, val items: List<Item>, val messageGap: Float = 0f) {
    val visibleItems: List<Item> get() = items.filter { it.visible }

    /** Messages always start under the lowest visible item. */
    val messagesTop: Float
        get() = visibleItems.maxOfOrNull { it.bottom }?.plus(messageGap) ?: 0f

    /**
     * Keeps an item inside the widget. A merged shape may go a little past the left edge (down to -60 dp): it has empty space of
     * its own on the left (padding), so at x = 0 its first part still sat about 40 dp from the edge and could not go further.
     */
    private fun inside(i: Item): Item {
        // A box may start left of 0 (its empty padding sticks out) but is never entirely outside
        val minX = -i.w
        return i.copy(x = i.x.coerceIn(minX, maxOf(0f, width - i.w)), y = maxOf(0f, i.y))
    }

    /** Changes only the width of one item (any size above 0); its place is kept inside the widget. */
    fun withWidth(key: String, w: Float): Layout {
        val me = item(key) ?: return this
        return replacing(key, me.copy(w = w.coerceAtLeast(1f))).place(key, me.x, me.y)
    }

    fun item(key: String): Item? = items.firstOrNull { it.key == key }

    fun without(keys: Collection<String>): Layout = copy(items = items.filter { it.key !in keys })

    fun replacing(key: String, item: Item): Layout =
        copy(items = items.map { if (it.key == key) item else it })

    /** Puts one item at a place (kept inside the widget) and moves nothing else. */
    fun place(key: String, x: Float, y: Float): Layout {
        val target = item(key) ?: return this
        return replacing(key, inside(target.copy(x = x, y = y)))
    }

    /** The dropped item stays where it was put; anything under it moves down. */
    fun move(key: String, x: Float, y: Float): Layout {
        val target = item(key) ?: return this
        val dropped = inside(target.copy(x = x, y = y))
        val placed = mutableListOf(dropped)
        for (item in items.filter { it.key != key && it.visible }.sortedBy { it.y }) {
            var next = item
            while (true) {
                val hit = placed.firstOrNull { it.overlaps(next) } ?: break
                next = next.copy(y = hit.bottom)
            }
            placed += next
        }
        val byKey = placed.associateBy { it.key }
        return copy(items = items.map { byKey[it.key] ?: it })
    }

    /** Move everything at or below [top] up/down, leaving [except] in place. Used when the music tile appears or disappears. */
    fun shiftBelow(top: Float, delta: Float, except: String? = null): Layout {
        if (delta == 0f) return this
        return copy(items = items.map {
            if (it.key != except && it.visible && it.y >= top) it.copy(y = maxOf(0f, it.y + delta)) else it
        })
    }

    /** Stretch positions sideways when the widget is resized. */
    fun resized(newWidth: Float): Layout {
        if (width <= 0f || newWidth <= 0f) return this
        val s = newWidth / width
        val next = copy(width = newWidth)
        return next.copy(items = items.map { if (it.x < 0f) it.copy(x = it.x * s) else next.inside(it.copy(x = it.x * s)) })
    }
}

/** Step-by-step undo/redo for the editor. */
class History(first: Layout, private val limit: Int = Int.MAX_VALUE) {
    private val past = ArrayDeque<Layout>()
    private val future = ArrayDeque<Layout>()
    var current = first
        private set
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    /** Replaces the current layout without an undo step (sizes read back from the drawn preview). */
    fun replaceCurrent(next: Layout) { current = next }

    fun apply(next: Layout) {
        if (next == current) return
        past.addLast(current)
        if (past.size > limit) past.removeFirst()
        future.clear()
        current = next
    }

    fun undo() {
        val previous = past.removeLastOrNull() ?: return
        future.addLast(current)
        current = previous
    }

    fun redo() {
        val next = future.removeLastOrNull() ?: return
        past.addLast(current)
        current = next
    }
}

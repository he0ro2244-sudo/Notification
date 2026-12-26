package com.example.notiftiles.v2

import kotlin.math.abs

/**
 * What the single editor can do to a Layout. Plain Kotlin, so every action is testable.
 * [reach] is how close (dp) an edge must be to snap; callers pass the person's Spacing setting. */
fun Layout.snappedMove(key: String, x: Float, y: Float, reach: Float): Layout {
    val me = items.firstOrNull { it.key == key } ?: return this
    val others = items.filter { it.key != key && it.visible }
    fun snap(v: Float, lines: List<Float>) =
        lines.filter { abs(it - v) <= reach }.minByOrNull { abs(it - v) } ?: v
    val sx = snap(x, others.map { it.x } + 0f + (width - me.w) + (width - me.w) / 2f)
    val sy = snap(y, others.map { it.y } + 0f)
    // Free placement: the item stays exactly where it is dropped and nothing else is pushed away (boxes can touch or overlap)
    return place(key, sx, sy)
}

/** Make one item bigger or smaller; neighbours give way. */
fun Layout.resize(key: String, percent: Int): Layout {
    val me = items.firstOrNull { it.key == key } ?: return this
    val s = percent.coerceAtLeast(1) / 100f
    val w = minOf(me.w * s, width)
    val grown = copy(items = items.map { if (it.key == key) it.copy(w = w, h = me.h * s) else it })
    return grown.move(key, me.x, me.y)
}

/** Items of one row (see [rowsOf]) share the row's top line: the highest drawn top. */
fun Layout.alignRows(insets: Map<String, Inset> = emptyMap()): Layout {
    val placed = HashMap<String, Item>()
    for (row in rowsOf(insets, emptySet())) {
        val rowTop = row.minOf { it.y + (insets[it.key]?.t ?: 0f) }
        for (i in row) placed[i.key] = i.copy(y = rowTop - (insets[i.key]?.t ?: 0f))
    }
    return copy(items = items.map { placed[it.key] ?: it })
}

/**
 * The old "Tidy up" rules on the 2.0 layout: items whose middles are about on one line form a row, and the row is
 * lined up on the average middle. [spaceEvenly] spreads a row of three or more across its own width; otherwise the
 * items are packed with [gap] between them, starting from the leftmost item.
 */
fun Layout.tidyRows(spaceEvenly: Boolean, gap: Float = 0f, startX: Float? = null, minGap: Float = 0f): Layout {
    fun mid(i: Item) = i.y + i.h / 2f
    val rows = rowsOf(emptyMap(), emptySet())
    val placed = HashMap<String, Item>()
    for (row in rows) {
        if (row.size < 2) continue
        val line = row.map { mid(it) }.average().toFloat()
        val byX = row.sortedBy { it.x }
        val first = byX.first().x
        val total = byX.sumOf { it.w.toDouble() }.toFloat()
        // Space: spread the row over its own width, but never leave less than [minGap] between two items
        // (a row that was packed edge to edge used to stay edge to edge, and a row of two did not change at all)
        val sep = if (spaceEvenly) {
            val own = if (byX.size >= 3) (byX.last().right - first - total) / (byX.size - 1) else byX[1].x - byX[0].right
            maxOf(own, minGap)
        } else gap
        val rowW = total + sep * (byX.size - 1)
        // The row must stay inside the widget: slide it left if it would stick out on the right
        var x = minOf(startX ?: first, maxOf(0f, width - rowW))
        for (i in byX) {
            placed[i.key] = i.copy(x = x, y = maxOf(0f, line - i.h / 2f))
            x += i.w + sep
        }
    }
    return copy(items = items.map { placed[it.key] ?: it })
}

/** Push items down so that no two visible items overlap: the higher item keeps its place. */
fun Layout.separated(): Layout {
    val placed = ArrayList<Item>()
    val out = HashMap<String, Item>()
    for (i in items.filter { it.visible }.sortedBy { it.y }) {
        var next = i
        while (true) {
            val hit = placed.firstOrNull { it.overlaps(next) } ?: break
            next = next.copy(y = hit.bottom)
        }
        placed += next
        out[i.key] = next
    }
    return copy(items = items.map { out[it.key] ?: it })
}

/**
 * Rows, from what is drawn: an item joins a row when the middle of its DRAWN part is inside the row's drawn height (top of the
 * highest to bottom of the lowest). No tolerance number: it is plain overlap. Reading order is top to bottom.
 */
internal fun Layout.rowsOf(insets: Map<String, Inset>, skip: Set<String> = setOf("refresh", "updated")): List<List<Item>> {
    fun top(i: Item) = i.y + (insets[i.key]?.t ?: 0f)
    fun bottom(i: Item) = i.y + i.h - (insets[i.key]?.b ?: 0f)
    fun mid(i: Item) = (top(i) + bottom(i)) / 2f
    val rows = ArrayList<MutableList<Item>>()
    for (i in items.filter { it.visible && it.key !in skip }.sortedBy { mid(it) }) {
        val row = rows.lastOrNull()
        if (row != null && mid(i) <= row.maxOf { bottom(it) } && mid(i) >= row.minOf { top(it) }) row.add(i) else rows.add(mutableListOf(i))
    }
    return rows
}

/**
 * One shared left edge and one gap: every row starts at x = 0 and its DRAWN parts sit [gap] apart. A row that is too wide
 * gets a smaller gap, so nothing leaves the widget. [insets] is the measured empty room inside each box (see neat).
 */
fun Layout.alignLeft(insets: Map<String, Inset> = emptyMap(), gap: Float = 0f): Layout {
    val placed = HashMap<String, Item>()
    for (row in rowsOf(insets)) {
        val line = row.sortedBy { it.x + (insets[it.key]?.l ?: 0f) }
        fun drawn(i: Item) = i.w - (insets[i.key]?.l ?: 0f) - (insets[i.key]?.r ?: 0f)
        val total = line.map { drawn(it) }.sum()
        val g = if (line.size > 1) minOf(gap, (width - total) / (line.size - 1)).coerceAtLeast(0f) else 0f
        var px = 0f
        for (i in line) {
            placed[i.key] = i.copy(x = px - (insets[i.key]?.l ?: 0f))
            px += drawn(i) + g
        }
    }
    return copy(items = items.map { placed[it.key] ?: it })
}

/** The items that stay at the top when the layout is fixed (clock, weather, date, map box, dial circles, music). */
val FIX_TOP_KEYS: Set<String> = setOf("clock", "weather", "date", "merge", "maps", "music", "d0", "d1", "d2", "d3", "d4")

/**
 * Fix layout on the 2.0 layout: everything that is not a top item is laid out again in reading order, rows of [gap]
 * with one shared left edge; shortcut circles first, then + Note, mic, pencil, gear; Inbox title, Clear all and the
 * count go last, just above the messages. Items are lined up on their middle (labels under circles are not measured).
 */
fun Layout.reflowBelow(topKeys: Set<String> = FIX_TOP_KEYS, gap: Float = 0f): Layout {
    val vgap = gap
    val group = visibleItems.filter { it.key !in topKeys && it.key != "refresh" && it.key != "updated" }
    if (group.isEmpty()) return this
    val topBottom = visibleItems.filter { it.key in topKeys }.maxOfOrNull { it.bottom } ?: 0f
    var y = maxOf(group.minOf { it.y }, topBottom + gap)
    val left = 0f
    val bottomKeys = listOf("title", "clear", "count", "bell")
    val buttonKeys = listOf("note", "mic", "edit", "gear")
    val bottom = bottomKeys.mapNotNull { k -> group.firstOrNull { it.key == k } }
    val buttons = buttonKeys.mapNotNull { k -> group.firstOrNull { it.key == k } }
    val circles = group.filter { it.key.startsWith("q") }.sortedBy { it.x }
    val rest = group.filter { g -> bottom.none { it.key == g.key } && buttons.none { it.key == g.key } && circles.none { it.key == g.key } }
    val main = circles + buttons + rest

    val out = HashMap<String, Item>()
    fun flow(order: List<Item>) {
        var i = 0
        while (i < order.size) {
            val line = ArrayList<Item>()
            var x = left
            while (i < order.size) {
                if (line.isNotEmpty() && x + order[i].w > width) break
                line.add(order[i])
                x += order[i].w + gap
                i++
            }
            val half = line.maxOf { it.h / 2f }
            var px = left
            for (item in line) {
                out[item.key] = item.copy(x = px, y = y + half - item.h / 2f)
                px += item.w + gap
            }
            y += half * 2f + vgap
        }
    }
    flow(main)
    flow(bottom)
    return copy(items = items.map { out[it.key] ?: it })
}

/**
 * A new item (a merged shape with no saved place) goes to the first free spot near the top: the first place, scanning
 * down in steps and then across, where it touches no visible item. Hidden items are ignored, so one far down the
 * widget can no longer send a new item to the bottom. Items that already have a place never move.
 */
fun Layout.withFreeSpot(key: String): Layout {
    val me = item(key) ?: return this
    val others = items.filter { it.key != key && it.visible }
    val maxX = maxOf(0f, width - me.w)
    // A free spot always starts at the top-left or touches another item, so only those edges need trying
    val ys = (listOf(0f) + others.map { it.bottom }).distinct().sorted()
    val xs = (listOf(0f) + others.map { it.right }).filter { it <= maxX }.distinct().sorted()
    for (y in ys) for (x in xs) {
        val spot = me.copy(x = x, y = y)
        if (others.none { it.overlaps(spot) }) return replacing(key, spot)
    }
    return replacing(key, me.copy(x = 0f, y = others.maxOfOrNull { it.bottom } ?: 0f))
}


/**
 * Stretch to width: every item's left edge is multiplied by the same factor, so the rightmost item ends [margin] dp from the
 * right edge. Item sizes are not changed, and the proportions between groups stay (circles and shortcuts keep their
 * relative spacing; nothing is spread evenly). A layout that already reaches the right edge is returned as it is.
 * [target] is the width the saved places are measured in (the widget stretches them by its real width / that width).
 */
fun Layout.stretchToWidth(margin: Float = 0f, target: Float = width): Layout {
    val skip = setOf("refresh", "updated")
    val shown = items.filter { it.visible && it.key !in skip }
    val anchor = shown.maxByOrNull { it.right } ?: return this
    if (anchor.x <= 0f) return this
    val k = (target - margin - anchor.w) / anchor.x
    if (k <= 1f) return this
    return copy(items = items.map {
        if (it.key in skip) it else it.copy(x = minOf(it.x * k, maxOf(0f, target - it.w)))
    })
}

/** How far the drawn part of an item is from each side of its box, in dp (a box can hold empty padding). */
data class Inset(val l: Float = 0f, val t: Float = 0f, val r: Float = 0f, val b: Float = 0f)

/**
 * Neat: the one-button tidy. Everything is worked out from what is drawn: the real size of each item and the real empty room
 * inside its box ([insets]). There are no fixed numbers: rows are items that overlap in height ([rowsOf]), and the space is
 * [gap] (the person's Spacing setting) between items and [rowGap] between rows; when they are not given they are the smallest
 * space the items and the rows already have.
 *  1. Items that overlap in drawn height form a row.
 *  2. Every row starts at [left] and ends at [right]: the free room is shared equally between its items. A row that cannot
 *     hold its items with [gap] between them wraps its last items to a new row.
 *  3. The rows keep their order from the top, [rowGap] apart; each item sits on the middle line of its row.
 * The refresh icon and the Updated line are free-floating and stay where they are, and hidden items are not touched.
 * Running it twice gives the same result.
 */
fun Layout.neat(
    insets: Map<String, Inset> = emptyMap(),
    gap: Float? = null,
    rowGap: Float? = null,
    left: Float = 0f,
    right: Float = width,
    skip: Set<String> = setOf("refresh", "updated"),
): Layout {
    fun ins(i: Item) = insets[i.key] ?: Inset()
    fun vl(i: Item) = i.x + ins(i).l
    fun vw(i: Item) = (i.w - ins(i).l - ins(i).r).coerceAtLeast(0f)
    fun vh(i: Item) = (i.h - ins(i).t - ins(i).b).coerceAtLeast(0f)
    fun vTop(i: Item) = i.y + ins(i).t
    val rows = rowsOf(insets, skip)
    if (rows.isEmpty()) return this
    // The space: given, else the smallest gap the items already have (0 when nothing is apart)
    val own = rows.flatMap { r -> r.sortedBy { vl(it) }.zipWithNext { a, b -> vl(b) - (vl(a) + vw(a)) } }.filter { it > 0f }.minOrNull() ?: 0f
    val g = gap ?: own
    // The space between rows: given, else the smallest space the rows already have (so running Neat again changes nothing)
    val spans = rows.map { r -> r.minOf { vTop(it) } to r.maxOf { vTop(it) + vh(it) } }.sortedBy { it.first }
    val ownRow = spans.zipWithNext { a, b -> b.first - a.second }.filter { it > 0f }.minOrNull() ?: g
    val rg = rowGap ?: ownRow
    // 2. a row that is too wide wraps
    val room = (right - left).coerceAtLeast(0f)
    val lines = ArrayList<List<Item>>()
    for (row in rows) {
        var cur = ArrayList<Item>()
        var used = 0f
        for (i in row.sortedBy { vl(it) }) {
            if (cur.isNotEmpty() && used + g + vw(i) > room + room * Math.ulp(1f) * 4f) { // only float rounding is forgiven
                lines.add(cur)
                cur = ArrayList()
                used = 0f
            }
            used += if (cur.isEmpty()) vw(i) else g + vw(i)
            cur.add(i)
        }
        if (cur.isNotEmpty()) lines.add(cur)
    }
    // 3. place the rows
    val placed = HashMap<String, Item>()
    var top = maxOf(0f, lines.first().minOf { vTop(it) })
    for (line in lines) {
        val rowH = line.maxOf { vh(it) }
        val free = room - line.sumOf { vw(it).toDouble() }.toFloat()
        val between = if (line.size > 1) free / (line.size - 1) else 0f
        var x = left
        for (i in line) {
            placed[i.key] = i.copy(x = x - ins(i).l, y = top + (rowH - vh(i)) / 2f - ins(i).t)
            x += vw(i) + between
        }
        top += rowH + rg
    }
    return copy(items = items.map { placed[it.key] ?: it })
}

/**
 * Fit: makes the layout safe whether the launcher's Padding is on or off. The launcher's padding moves the whole widget in
 * by [margin] / 2 on each side and leaves [margin] less width, so anything that reaches the right edge is cut. Only items that
 * overflow the room are touched: a width-stretched item (music, Where to?, title, count) gets narrower, any other item moves
 * left just enough. Nothing is moved right or down, no row changes, so a good layout stays exactly as it is.
 */
fun Layout.fitInside(margin: Float): Layout {
    val room = (width - margin).coerceAtLeast(1f)
    val stretchy = setOf("music", "maps", "title", "count", "bell")
    return copy(items = items.map { i ->
        if (!i.visible || i.right <= room) i
        else if (i.key in stretchy) i.copy(w = maxOf(1f, room - maxOf(0f, i.x)))
        else i.copy(x = minOf(i.x, maxOf(0f, room - i.w)))
    })
}

/**
 * Row space (like pressing Enter in a document): everything in the rows under the row of [key] moves down by [dy] dp
 * (a negative [dy] moves it back up, but never into the row above). The row is every visible item that overlaps [key] in height.
 * The messages start under the lowest item, so they follow.
 */
fun Layout.rowSpace(key: String, dy: Float): Layout {
    val me = item(key) ?: return this
    val row = items.filter { it.visible && it.y < me.bottom && me.y < it.bottom }
    val rowBottom = row.maxOfOrNull { it.bottom } ?: me.bottom
    val below = items.filter { it.visible && it.key !in row.map { r -> r.key } && it.y >= rowBottom - 0.5f }
    if (below.isEmpty()) return this
    val move = if (dy >= 0f) dy else -minOf(-dy, maxOf(0f, below.minOf { it.y } - rowBottom))
    if (move == 0f) return this
    val keys = below.map { it.key }.toSet()
    return copy(items = items.map { if (it.key in keys) it.copy(y = it.y + move) else it })
}

/**
 * Row space, pressed again after a wrong move: puts every item back on a row and stacks the rows [gap] apart. An item belongs
 * to a row when its drawn middle is within 0.6 of the smaller height of the row's middle, so one dragged a little up or down
 * comes back. Items keep their x; only one that now sits on top of its neighbour is moved right.
 */
fun Layout.relineRows(insets: Map<String, Inset> = emptyMap(), gap: Float = 0f): Layout {
    fun ins(i: Item) = insets[i.key] ?: Inset()
    fun h(i: Item) = i.h - ins(i).t - ins(i).b
    fun w(i: Item) = i.w - ins(i).l - ins(i).r
    fun mid(i: Item) = i.y + ins(i).t + h(i) / 2f
    val rows = ArrayList<MutableList<Item>>()
    for (i in visibleItems.filter { it.key != "refresh" && it.key != "updated" }.sortedBy { mid(it) }) {
        val row = rows.lastOrNull()
        if (row != null && mid(i) - row.map { mid(it) }.average() < 0.6 * minOf(h(i), row.maxOf { h(it) })) row.add(i)
        else rows.add(mutableListOf(i))
    }
    if (rows.isEmpty()) return this
    val placed = HashMap<String, Item>()
    var top = maxOf(0f, rows.first().minOf { it.y + ins(it).t })
    for (row in rows) {
        val rowH = row.maxOf { h(it) }
        var end = Float.NEGATIVE_INFINITY
        for (i in row.sortedBy { it.x + ins(it).l }) {
            val left = maxOf(i.x + ins(i).l, end)
            val fits = minOf(left, maxOf(0f, width - w(i)))
            placed[i.key] = i.copy(x = fits - ins(i).l, y = top + (rowH - h(i)) / 2f - ins(i).t)
            end = fits + w(i)
        }
        top += rowH + gap
    }
    return copy(items = items.map { placed[it.key] ?: it })
}

/** Left, second pass: moves each whole row so its first drawn part is exactly at the left edge. */
fun Layout.flushLeft(insets: Map<String, Inset>): Layout {
    val placed = HashMap<String, Item>()
    for (row in rowsOf(insets)) {
        val off = row.minOf { it.x + (insets[it.key]?.l ?: 0f) }
        if (kotlin.math.abs(off) >= 0.5f) for (i in row) placed[i.key] = i.copy(x = i.x - off)
    }
    return copy(items = items.map { placed[it.key] ?: it })
}

/**
 * A newly added item: it goes at the end of the last row holding items of its kind ([like]) when it fits the width;
 * otherwise a new row is made under that row and everything below moves down. Other items keep their places.
 */
fun Layout.fitNew(key: String, like: (String) -> Boolean, gap: Float, room: Float = width): Layout {
    val me = item(key) ?: return this
    val others = copy(items = items.filter { it.key != key })
    val rows = others.rowsOf(emptyMap())
    val row = rows.lastOrNull { r -> r.any { like(it.key) } } ?: rows.lastOrNull()
        ?: return replacing(key, me.copy(x = 0f, y = 0f, visible = true))
    val end = row.maxOf { it.right }
    val bottom = row.maxOf { it.bottom }
    if (end + gap + me.w <= room) {
        val middle = row.map { it.y + it.h / 2f }.average().toFloat()
        return replacing(key, me.copy(x = end + gap, y = maxOf(0f, middle - me.h / 2f), visible = true))
    }
    val inRow = row.map { it.key }.toSet()
    val moved = items.map {
        if (it.key != key && it.key !in inRow && it.visible && it.y >= bottom - 0.5f) it.copy(y = it.y + me.h + gap) else it
    }
    return copy(items = moved).replacing(key, me.copy(x = 0f, y = bottom + gap, visible = true))
}

/**
 * A themed design: [rows] lists the keys of each row from left to right. Every row starts at the left edge, items are
 * centred on one middle line, and small items (icons) sit in cells [cell] wide so they line up under each other.
 * A row too wide wraps. Keys not listed keep their places.
 */
fun Layout.themed(rows: List<List<String>>, insets: Map<String, Inset>, cell: Float, gap: Float, rowGap: Float): Layout {
    fun l(i: Item) = insets[i.key]?.l ?: 0f
    fun t(i: Item) = insets[i.key]?.t ?: 0f
    fun w(i: Item) = i.w - l(i) - (insets[i.key]?.r ?: 0f)
    fun h(i: Item) = i.h - t(i) - (insets[i.key]?.b ?: 0f)
    val placed = HashMap<String, Item>()
    var top = 0f
    for (keys in rows) {
        val lines = ArrayList<MutableList<Pair<Item, Float>>>()
        var x = 0f
        for (i in keys.mapNotNull { item(it) }.filter { it.visible }) {
            val icon = w(i) <= cell
            val room = if (icon) cell else w(i)
            if (lines.isEmpty() || x + room > width + 0.5f) { lines.add(mutableListOf()); x = 0f }
            // An icon is centred in its cell; the first one starts flush with the edge
            val at = if (icon && x > 0f) x + (cell - w(i)) / 2f else x
            lines.last().add(i to at)
            x = if (icon) x + cell + gap else x + w(i) + gap * 2
        }
        for (line in lines) {
            val tall = line.maxOf { h(it.first) }
            // Fill the width: three or more spread from edge to edge, two take a half each, one stays on the left
            val free = width - line.sumOf { w(it.first).toDouble() }.toFloat()
            var next = 0f
            line.forEachIndexed { n, (i, at) ->
                val spread = when {
                    line.size >= 3 && free > 0f -> next
                    line.size == 2 && n == 1 -> maxOf(at, minOf(width / 2f, width - w(i)))
                    else -> at
                }
                next += w(i) + free / maxOf(1, line.size - 1)
                placed[i.key] = i.copy(x = spread - l(i), y = top + (tall - h(i)) / 2f - t(i))
            }
            top += tall + rowGap
        }
    }
    return copy(items = items.map { placed[it.key] ?: it })
}

/**
 * Runs [op] on what is really drawn (each box without its empty padding, [insets]), then puts the padding back.
 * The layout tools work from this, so invisible padding does not change the spaces.
 */
fun Layout.onDrawn(insets: Map<String, Inset>, op: (Layout) -> Layout): Layout {
    val drawn = copy(items = items.map { i ->
        val n = insets[i.key] ?: return@map i
        i.copy(x = i.x + n.l, y = i.y + n.t, w = (i.w - n.l - n.r).coerceAtLeast(1f), h = (i.h - n.t - n.b).coerceAtLeast(1f))
    })
    val from = items.associateBy { it.key }
    val mid = drawn.items.associateBy { it.key }
    val out = op(drawn)
    return out.copy(items = out.items.map { o ->
        val n = insets[o.key] ?: return@map o
        val a = from[o.key] ?: return@map o
        val b = mid[o.key] ?: return@map o
        o.copy(x = o.x - n.l, y = o.y - n.t, w = a.w + (o.w - b.w), h = a.h + (o.h - b.h))
    })
}

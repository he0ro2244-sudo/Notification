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
    // Free placement: the item stays exactly where it is dropped and nothing else is pushed away (boxes can touch or overlap)
    return place(key, sx, sy)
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

/**
 * The old "Tidy up" rules on the 2.0 layout: items whose middles are about on one line form a row, and the row is
 * lined up on the average middle. [spaceEvenly] spreads a row of three or more across its own width; otherwise the
 * items are packed with [gap] between them, starting from the leftmost item.
 */
fun Layout.tidyRows(spaceEvenly: Boolean, gap: Float = 8f, reach: Float = 14f, startX: Float? = null, minGap: Float = 0f): Layout {
    fun mid(i: Item) = i.y + i.h / 2f
    val rows = ArrayList<MutableList<Item>>()
    for (i in items.filter { it.visible }.sortedBy { mid(it) }) {
        val row = rows.lastOrNull()
        if (row != null && abs(mid(i) - row.map { mid(it) }.average().toFloat()) <= reach) row.add(i)
        else rows.add(mutableListOf(i))
    }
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
 * One shared left edge: items on about one line form a row, and each row is moved left so that its first item starts
 * at x = 0. The gaps inside a row stay as they are (use Space or Pack to change them).
 */
fun Layout.alignLeft(reach: Float = 14f): Layout {
    fun mid(i: Item) = i.y + i.h / 2f
    val rows = ArrayList<MutableList<Item>>()
    for (i in items.filter { it.visible }.sortedBy { mid(it) }) {
        val row = rows.lastOrNull()
        if (row != null && abs(mid(i) - row.map { mid(it) }.average().toFloat()) <= reach) row.add(i)
        else rows.add(mutableListOf(i))
    }
    val placed = HashMap<String, Item>()
    for (row in rows) {
        val shift = row.minOf { it.x }
        if (shift <= 0f) continue
        for (i in row) placed[i.key] = i.copy(x = maxOf(0f, i.x - shift))
    }
    return copy(items = items.map { placed[it.key] ?: it })
}

/** The left edge the rows share: the leftmost visible item, but never more than 16 dp in. */
fun Layout.commonLeft(): Float = visibleItems.minOfOrNull { it.x }?.coerceIn(0f, 16f) ?: 0f

/** The items that stay at the top when the layout is fixed (clock, weather, date, map box, dial circles, music). */
val FIX_TOP_KEYS: Set<String> = setOf("clock", "weather", "date", "merge", "maps", "music", "d0", "d1", "d2", "d3", "d4")

/**
 * Fix layout on the 2.0 layout: everything that is not a top item is laid out again in reading order, rows of [gap]
 * with one shared left edge; shortcut circles first, then + Note, mic, pencil, gear; Inbox title, Clear all and the
 * count go last, just above the messages. Items are lined up on their middle (labels under circles are not measured).
 */
fun Layout.reflowBelow(topKeys: Set<String> = FIX_TOP_KEYS, gap: Float = 8f): Layout {
    val vgap = 4f
    val group = visibleItems.filter { it.key !in topKeys && it.key != "refresh" && it.key != "updated" }
    if (group.isEmpty()) return this
    val topBottom = visibleItems.filter { it.key in topKeys }.maxOfOrNull { it.bottom } ?: 0f
    var y = maxOf(group.minOf { it.y }, topBottom + 4f)
    val left = group.minOf { it.x }.coerceIn(0f, 16f)
    val bottomKeys = listOf("title", "clear", "count")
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
fun Layout.withFreeSpot(key: String, step: Float = 4f): Layout {
    val me = item(key) ?: return this
    val others = items.filter { it.key != key && it.visible }
    val maxX = maxOf(0f, width - me.w)
    var y = 0f
    val lowest = (others.maxOfOrNull { it.bottom } ?: 0f) + 4f
    while (y <= lowest) {
        var x = 0f
        while (x <= maxX) {
            val spot = me.copy(x = x, y = y)
            if (others.none { it.overlaps(spot) }) return replacing(key, spot)
            x += step * 2f
        }
        y += step
    }
    return replacing(key, me.copy(x = 0f, y = lowest))
}


/**
 * Stretch to width: every item's left edge is multiplied by the same factor, so the rightmost item ends [margin] dp from the
 * right edge. Item sizes are not changed, and the proportions between groups stay (circles and shortcuts keep their
 * relative spacing; nothing is spread evenly). A layout that already reaches the right edge is returned as it is.
 * [target] is the width the saved places are measured in (the widget stretches them by its real width / that width).
 */
fun Layout.stretchToWidth(margin: Float = 8f, target: Float = width): Layout {
    val skip = setOf("refresh", "updated")
    val shown = items.filter { it.visible && it.key !in skip }
    val anchor = shown.maxByOrNull { it.right } ?: return this
    if (anchor.x <= 0f) return this
    val k = (target - margin - anchor.w) / anchor.x
    if (k <= 1.001f) return this
    return copy(items = items.map {
        if (it.key in skip) it else it.copy(x = minOf(it.x * k, maxOf(0f, target - it.w)))
    })
}

/** How far the drawn part of an item is from each side of its box, in dp (a box can hold empty padding). */
data class Inset(val l: Float = 0f, val t: Float = 0f, val r: Float = 0f, val b: Float = 0f)

/**
 * Neat: the one-button tidy. Everything is worked out from the real sizes of the items (and the real room inside their
 * boxes, [insets]), so nothing here is a fixed number that a change of look could break.
 *  1. Items whose middles are about on one line form a row; an item dropped between rows joins the nearer one.
 *  2. Every row starts at [left] and ends at [right]: the free room is shared equally between its items. A row of one
 *     starts at [left]. A row that cannot hold its items with at least [gap] between them wraps its last items to a new row.
 *  3. The rows keep their order from the top. The same [rowGap] separates every pair of rows, and each item sits on the
 *     middle line of its row.
 * The refresh icon and the Updated line are free-floating and stay where they are, and hidden items are not touched.
 * Running it twice gives the same result.
 */
fun Layout.neat(
    insets: Map<String, Inset> = emptyMap(),
    gap: Float = 8f,
    rowGap: Float = 12f,
    left: Float = 0f,
    right: Float = width,
    skip: Set<String> = setOf("refresh", "updated"),
): Layout {
    fun ins(i: Item) = insets[i.key] ?: Inset()
    fun vl(i: Item) = i.x + ins(i).l
    fun vw(i: Item) = (i.w - ins(i).l - ins(i).r).coerceAtLeast(1f)
    fun vh(i: Item) = (i.h - ins(i).t - ins(i).b).coerceAtLeast(1f)
    fun vTop(i: Item) = i.y + ins(i).t
    fun vMid(i: Item) = vTop(i) + vh(i) / 2f
    val movable = items.filter { it.visible && it.key !in skip }
    if (movable.isEmpty()) return this
    // 1. rows
    val rows = ArrayList<MutableList<Item>>()
    for (i in movable.sortedBy { vMid(it) }) {
        val row = rows.lastOrNull()
        if (row != null) {
            val mid = row.map { vMid(it) }.average().toFloat()
            val tall = maxOf(row.maxOf { vh(it) }, vh(i))
            if (abs(vMid(i) - mid) <= tall * 0.5f) { row.add(i); continue }
        }
        rows.add(mutableListOf(i))
    }
    // 2. a row that is too wide wraps
    val room = (right - left).coerceAtLeast(1f)
    val lines = ArrayList<List<Item>>()
    for (row in rows) {
        var cur = ArrayList<Item>()
        var used = 0f
        for (i in row.sortedBy { vl(it) }) {
            if (cur.isNotEmpty() && used + gap + vw(i) > room) {
                lines.add(cur)
                cur = ArrayList()
                used = 0f
            }
            used += if (cur.isEmpty()) vw(i) else gap + vw(i)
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
            val ny = top + (rowH - vh(i)) / 2f - ins(i).t
            placed[i.key] = i.copy(x = x - ins(i).l, y = ny)
            x += vw(i) + between
        }
        top += rowH + rowGap
    }
    return copy(items = items.map { placed[it.key] ?: it })
}

package com.example.notiftiles

import android.content.Context

/**
 * Layout sentences for the widget and panel: gaps, item sizes, which row an item sits in, merging the top items,
 * and showing or hiding items. Each one saves a value the app already uses. Free drag positions are not handled here.
 */
object LayoutHelper {
    private val ITEM_WORDS = mapOf(
        "clock" to "clock", "time" to "clock",
        "weather" to "weather", "temperature" to "weather",
        "date" to "date", "day" to "date", "calendar" to "date",
        "maps" to "maps", "map" to "maps", "location" to "maps",
        "title" to "title", "inbox" to "title",
        "count" to "count", "badge" to "count",
        "mic" to "mic", "microphone" to "mic", "recorder" to "mic",
        "note" to "note", "notes" to "note",
        "clear" to "clear",
        "edit" to "edit", "pencil" to "edit",
        "gear" to "gear", "settings" to "gear", "setting" to "gear", "cog" to "gear"
    )
    /** The item a word names, also for its plural ("clocks" -> clock). */
    private fun itemWord(w: String): String? = ITEM_WORDS[w] ?: ITEM_WORDS[w.removeSuffix("s")]
        ?: ITEM_WORDS.keys.firstOrNull { k -> k.length >= 4 && Helper.near(w, k) }?.let { ITEM_WORDS[it] }

    private val MERGEABLE = setOf("clock", "weather", "date")
    private val TOP_ITEMS = setOf("clock", "weather", "date", "maps")
    private val UP = setOf("bigger", "larger", "more", "increase", "wider", "taller", "raise", "up")
    private val DOWN = setOf("smaller", "less", "decrease", "narrower", "shorter", "lower", "down")

    /** Every setting item named in the sentence, in the order said (clock, mic, ...). */
    fun itemsIn(input: String): List<String> {
        val seen = LinkedHashSet<String>()
        for (w in input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }) {
            itemWord(Helper.canon(w))?.let { seen.add(it) }
        }
        return seen.toList()
    }

    /** The setting item named in the sentence (clock, weather, ...), or null. */
    fun itemOf(input: String): String? = input.lowercase().split(Regex("[^a-z]+")).firstNotNullOfOrNull { itemWord(it) }

    private fun cap(s: String): String = s.replaceFirstChar { it.uppercase() }

    /** The key the widget and Arrange & resize use for an item (the Where to? box is w_where). */
    private fun widgetKey(item: String): String = if (item == "maps") "w_where" else "w_$item"

    /** The value to save: the number said, or the current value moved one step up or down, kept inside the range. */
    private fun pick(n: Int?, current: Int, up: Boolean, down: Boolean, min: Int, max: Int, small: Int): Int = when {
        n != null -> n.coerceIn(min, max)
        up -> (current + small).coerceIn(min, max)
        down -> (current - small).coerceIn(min, max)
        else -> current
    }

    private fun redraw(c: Context) = TilesWidget.rebuildAll(c.applicationContext)

    /** Handles a layout sentence. Returns null when the sentence is not about the layout. */
    fun handle(c: Context, input: String): Helper.Result? {
        val words = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.map { Helper.canon(it) }
        val n = Helper.numberIn(input)
        val item = words.firstNotNullOfOrNull { itemWord(it) }
        val up = words.any { it in UP }
        val down = words.any { it in DOWN }

        // Un-merge the top items
        if (words.contains("unmerge") || words.contains("split")) {
            Prefs.setMerged(c, emptySet())
            redraw(c)
            return Helper.Result("The top items are separate again.", true, "")
        }

        // "increase merged widget size horizontally": "merged" here names the merged shape (the spell-corrector would
        // turn it into the command "merge"), so a size / width / height sentence changes the shape instead of merging.
        val rawWords = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (rawWords.contains("merged") || rawWords.contains("mergedshape")) {
            val wide = rawWords.any { it == "width" || it == "wide" || it == "wider" || it == "narrower" || it.startsWith("horiz") }
            val tall = rawWords.any { it == "height" || it == "tall" || it == "taller" || it == "shorter" || it.startsWith("vert") }
            val upM = up || rawWords.any { it in setOf("increase", "bigger", "larger", "wider", "taller", "grow", "enlarge", "more") }
            val downM = down || rawWords.any { it in setOf("decrease", "reduce", "smaller", "narrower", "shorter", "shrink", "less") }
            val sizeTalk = wide || tall || upM || downM || rawWords.contains("size") || n != null
            if (sizeTalk) {
                val k = "w_merge"
                if (n == null && !upM && !downM) {
                    return Helper.Result("How much? For example: \"merged width 150\" or \"make the merged shape wider\" (50 to 250, 100 = as designed).", false, "")
                }
                val parts = ArrayList<String>()
                if (wide) {
                    val v = pick(n, Prefs.itemW(c, k), upM, downM, 50, 250, 20)
                    Prefs.setItemW(c, k, v)
                    parts.add("shape width $v%")
                }
                if (tall) {
                    val v = pick(n, Prefs.itemH(c, k), upM, downM, 50, 250, 20)
                    Prefs.setItemH(c, k, v)
                    parts.add("shape height $v%")
                }
                if (!wide && !tall) {
                    val v = pick(n, Prefs.itemScale(c, k), upM, downM, 50, 250, 20)
                    Prefs.setItemScale(c, k, v)
                    parts.add("size $v%")
                }
                redraw(c)
                return Helper.Result("Merged shape: ${parts.joinToString(", ")}.", true, "")
            }
        }

        // Merge two or more of clock, weather and date
        if (words.contains("merge") || words.contains("combine")) {
            val parts = words.mapNotNull { itemWord(it) }.filter { it in MERGEABLE }.distinct()
            if (parts.size < 2) return Helper.Result("Name two of clock, weather or date to merge, for example: merge the clock and the date.", false, "")
            Prefs.setMerged(c, parts.toSet())
            redraw(c)
            return Helper.Result("Merged: ${parts.joinToString(" and ")}.", true, "")
        }

        // Gaps between the rows and the free-layout items
        if (words.contains("gap") || words.contains("spacing") || (words.contains("space") && words.contains("between"))) {
            if (words.contains("free")) {
                val v = pick(n, Prefs.freeGap(c), up, down, 0, 40, 2)
                Prefs.setFreeGap(c, v)
                redraw(c)
                return Helper.Result("Free layout gap is now $v.", true, "")
            }
            val v = pick(n, Prefs.rowGap(c), up, down, 0, 30, 2)
            Prefs.setRowGap(c, v)
            redraw(c)
            return Helper.Result("Row gap is now $v.", true, "")
        }

        if (item == null) return null

        // Order inside a row: "move the clock before the weather", "after", "left of", "right of"
        val pair = words.mapNotNull { itemWord(it) }.distinct()
        if (pair.size >= 2 && !words.contains("top") && (words.contains("before") || words.contains("after") || words.contains("left") || words.contains("right"))) {
            val x = pair[0]
            val y = pair[1]
            val before = words.contains("before") || words.contains("left")
            // Free layout ignores the rows: each item sits at its own saved place, so the place is changed instead
            if (Prefs.freeOn(c)) {
                val pos = Prefs.freePos(c).toMutableMap()
                val py = pos[y] ?: return Helper.Result("${cap(y)} has no free place yet. Drag it once in Move, then say this again.", false, "")
                val step = 34f
                val nx = if (before) (py.x - step).coerceAtLeast(0f) else py.x + step
                pos[x] = Prefs.FreePos(nx, py.y, pos[x]?.w ?: 0f)
                Prefs.setFreePos(c, pos)
                redraw(c)
                return Helper.Result("${cap(x)} placed ${if (before) "before" else "after"} ${cap(y)} in the free layout. Drag it to fine-tune.", true, "")
            }
            val rows = Prefs.rows(c)
            val top = (rows["top"] ?: emptyList()).filter { it != x }.toMutableList()
            val head = (rows["head"] ?: emptyList()).filter { it != x }.toMutableList()
            val list = if (top.contains(y)) top else head
            val yAt = list.indexOf(y)
            if (yAt < 0) return Helper.Result("Could not find ${cap(y)} in the widget rows.", false, "")
            list.add(yAt + (if (before) 0 else 1), x)
            Prefs.setRows(c, top, head)
            redraw(c)
            return Helper.Result("${cap(x)} moved ${if (before) "before" else "after"} ${cap(y)}.", true, "")
        }

        // Free layout: "move the clock left / right / up / down" nudges the saved place (by 10, or the number said)
        val dir = words.firstOrNull { it == "left" || it == "right" || it == "up" || it == "down" }
        if (dir != null && (words.contains("move") || words.contains("put")) && !words.contains("of") &&
            !words.contains("top") && !words.contains("bottom") && !words.contains("below") && !words.contains("under")) {
            val step = n ?: 10
            val pos = Prefs.freePos(c).toMutableMap()
            val cur = pos[item] ?: return Helper.Result("${cap(item)} has no free place yet. Drag it once in Move, then say this again.", false, "")
            val dx = when (dir) { "left" -> -step; "right" -> step; else -> 0 }
            val dy = when (dir) { "up" -> -step; "down" -> step; else -> 0 }
            pos[item] = Prefs.FreePos(cur.x + dx.toFloat(), cur.y + dy.toFloat(), cur.w)
            Prefs.setFreePos(c, pos)
            redraw(c)
            return Helper.Result("${cap(item)} moved $dir.", true, "")
        }

        // Move an item to the top row or the bottom (Inbox) row
        if (words.contains("move") || words.contains("put")) {
            val toTop = words.contains("top")
            val toBottom = words.any { it == "bottom" || it == "under" || it == "below" || it == "inbox" }
            if (toTop || toBottom) {
                val rows = Prefs.rows(c)
                val top = (rows["top"] ?: emptyList()).filter { it != item }.toMutableList()
                val head = (rows["head"] ?: emptyList()).filter { it != item }.toMutableList()
                val dest = if (toTop) top else head
                if (words.contains("first") || words.contains("start")) dest.add(0, item) else dest.add(item)
                Prefs.setRows(c, top, head)
                redraw(c)
                return Helper.Result("${cap(item)} moved to the ${if (toTop) "top" else "bottom"} row.", true, "")
            }
            return null
        }

        // Show or hide an item
        if (words.contains("hide") || words.contains("show")) {
            val on = words.contains("show")
            Prefs.setItemOn(c, item, on)   // the same switch Arrange & resize uses (top items, Inbox-row items and the pencil)
            redraw(c)
            return Helper.Result("${cap(item)} is now ${if (on) "shown" else "hidden"}.", true, "")
        }

        // Size of one item (a percentage, 50 to 250). Saved under the keys the widget reads (w_clock, w_mic ...).
        if (up || down || words.any { it in setOf("width", "wider", "narrower", "height", "taller", "shorter", "wide", "tall", "bigger", "smaller") }) {
            val k = widgetKey(item)
            val wide = words.any { it == "width" || it == "wider" || it == "narrower" || it == "wide" }
            val tall = words.any { it == "height" || it == "taller" || it == "shorter" || it == "tall" }
            val hasShape = item == "clock" || item == "weather" || item == "date"
            if ((wide && !hasShape) || (tall && !hasShape && item != "maps")) {
                return Helper.Result("${cap(item)} has no shape of its own, so only its size can change. Say \"make the $item bigger\".", false, "")
            }
            val parts = ArrayList<String>()
            if (wide) {
                val v = pick(n, Prefs.itemW(c, k), up, down, 50, 250, 10)
                Prefs.setItemW(c, k, v)
                parts.add("shape width $v%")
            }
            if (tall) {
                val v = pick(n, Prefs.itemH(c, k), up, down, 50, 250, 10)
                Prefs.setItemH(c, k, v)
                parts.add("shape height $v%")
            }
            if (!wide && !tall) {
                val v = pick(n, Prefs.itemScale(c, k), up, down, 50, 250, 10)
                Prefs.setItemScale(c, k, v)
                parts.add("size $v%")
            }
            redraw(c)
            return Helper.Result("${cap(item)}: ${parts.joinToString(", ")}.", true, "")
        }
        return null
    }
}

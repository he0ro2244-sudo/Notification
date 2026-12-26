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
        "count" to "count", "badge" to "count", "bell" to "bell",
        "mic" to "mic", "microphone" to "mic", "recorder" to "mic",
        "music" to "music", "song" to "music", "player" to "music",
        "note" to "note", "notes" to "note",
        "clear" to "clear",
        "edit" to "edit", "pencil" to "edit",
        "gear" to "gear", "settings" to "gear", "setting" to "gear", "cog" to "gear"
    )
    /** The item a word names, also for its plural ("clocks" -> clock). */
    private fun itemWord(w: String): String? = ITEM_WORDS[w] ?: ITEM_WORDS[w.removeSuffix("s")]
        ?: ITEM_WORDS.keys.firstOrNull { k -> k.length >= 4 && Helper.near(w, k) }?.let { ITEM_WORDS[it] }

    private val MERGEABLE = setOf("clock", "weather", "date")
    private val TOP_ITEMS = setOf("clock", "weather", "date", "maps", "music")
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
    private fun widgetKey(item: String): String = when (item) { "maps" -> "w_where"; "merged" -> "w_merge"; else -> "w_$item" }

    /** Size / width / height of one item, by the rules in [ItemCommand] (the same for every item). */
    private fun sizeChange(c: Context, item: String, words: List<String>, rawWords: List<String>, n: Int?, pct: Int? = null): Helper.Result? {
        val k = widgetKey(item)
        val out = ItemCommand.parseWith(pct, words, rawWords, item, n) { kind ->
            when (kind) {
                ItemCommand.Kind.WIDTH -> Prefs.itemW(c, k)
                ItemCommand.Kind.HEIGHT -> Prefs.itemH(c, k)
                ItemCommand.Kind.SIZE -> Prefs.itemScale(c, k)
            }
        } ?: return null
        return when (out) {
            is ItemCommand.Outcome.Say -> Helper.Result(out.message, false, "")
            is ItemCommand.Outcome.Set -> {
                for ((kind, v) in out.changes) when (kind) {
                    ItemCommand.Kind.WIDTH -> Prefs.setItemW(c, k, v)
                    ItemCommand.Kind.HEIGHT -> Prefs.setItemH(c, k, v)
                    ItemCommand.Kind.SIZE -> Prefs.setItemScale(c, k, v)
                }
                redraw(c)
                Helper.Result("${ItemCommand.label(item)}: ${out.changes.joinToString(", ") { ItemCommand.describe(it.first, it.second) }}.", true, "")
            }
        }
    }

    /**
     * The background shape and the room inside the merged shape: "make the merged shape a hexagon", "merged shape round",
     * "room inside the merged shape 10", "merged shape padding 10", "reset the merged shape shape".
     * Size sentences ("increase the merged shape 10%") are left to sizeChange.
     */
    private fun mergedLook(c: Context, words: List<String>, rawWords: List<String>, n: Int?): Helper.Result? {
        if (!rawWords.contains("merged") && !rawWords.contains("mergedshape")) return null
        val roomWord = rawWords.any { it == "room" || it == "padding" || it == "inside" || it == "pad" }
        val shapeWord = rawWords.any { it == "shape" || it == "shapes" || it == "background" }
        if (!roomWord && !shapeWord) return null
        if (roomWord) {
            if (n == null) return Helper.Result("How much room? For example: \"merged shape room inside 10\" (0 to 30 dp).", false, "")
            val v = n.coerceIn(0, 30)
            Prefs.setMergeRoom(c, v)
            redraw(c)
            return Helper.Result("Room inside the merged shape is $v dp.", true, "")
        }
        if (rawWords.any { it == "reset" || it == "default" || it == "normal" || it == "same" }) {
            Prefs.setMergeShape(c, -1)
            redraw(c)
            return Helper.Result("The merged shape has the same background shape as the clock, weather and date again.", true, "")
        }
        val named = if (rawWords.contains("circle") || rawWords.contains("circles")) listOf("0" to "Round")
            else Look.SHAPES.filter { (_, name) -> rawWords.contains(name.lowercase()) }.ifEmpty {
                Look.SHAPES.filter { (_, name) -> name.lowercase().split(" ").any { it in rawWords } } }
        if (named.isEmpty()) {
            if (ItemCommand.isSizeTalk(words, rawWords, n)) return null
            return Helper.Result("Which shape? Round, Rounded square, Square, Teardrop, Leaf, Diamond, Hexagon or Octagon. For example: \"make the merged shape a hexagon\".", false, "")
        }
        val (key, name) = named.first()
        Prefs.setMergeShape(c, key.toInt())
        redraw(c)
        return Helper.Result("The merged shape background is now $name. Say \"reset the merged shape\" to go back to the clock's shape.", true, "")
    }

    /** The value to save: the number said, or the current value moved one step up or down, kept inside the range. */
    private fun pick(n: Int?, current: Int, up: Boolean, down: Boolean, min: Int, max: Int, small: Int): Int = when {
        n != null -> n.coerceIn(min, max)
        up -> (current + small).coerceIn(min, max)
        down -> (current - small).coerceIn(min, max)
        else -> current
    }

    private fun redraw(c: Context) = TilesWidget.rebuildAll(c.applicationContext)

    /**
     * "merge the inbox title", "merge clear all", "merge where to", "merge dial 2", "merge the mic and pencil".
     * Checked FIRST by Helper.handle, so no other sentence (clear, where, title ...) takes it. Size, colour and shape sentences are left alone.
     */
    fun mergeExtraSentence(c: Context, input: String): Helper.Result? {
        val lower = input.lowercase()
        val w = lower.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        val mergeWords = setOf("merge", "merged", "merges", "merging", "combine", "combined", "combines", "combining", "join", "joined", "joins", "joining")
        if (w.none { it in mergeWords }) return null
        val skip = setOf("unmerge", "unmerged", "split", "separate", "separated", "gap", "colour", "color",
            "size", "text", "pill", "bigger", "smaller", "wider", "taller", "background", "padding", "room")
        if (w.any { it in skip }) return null
        // "horizontally" / "side by side" / "vertically" and a row ("in the top row", "in the inbox row", "in a new row") now come with the
        // icons: "make mic and pencil and notes and pic one merged widget horizontally in the top row"
        val wantH = w.any { it in setOf("horizontal", "horizontally", "sideways") } || Regex("\\bside\\s+by\\s+side\\b").containsMatchIn(lower)
        val wantV = w.any { it in setOf("vertical", "vertically", "stacked") }
        val topRow = Regex("\\btop\\s+(row|line)\\b")
        val headRow = Regex("\\b(inbox|header|head)\\s+(row|line)\\b")
        val newRow = Regex("\\b(new|own|second|extra|another)\\s+(row|line)\\b")
        val row = when {
            topRow.containsMatchIn(lower) -> "top"
            headRow.containsMatchIn(lower) -> "head"
            newRow.containsMatchIn(lower) -> "new"
            else -> null
        }
        // the row's own words ("inbox row") must not be read as the Inbox title
        val cleaned = lower.replace(topRow, " ").replace(headRow, " ").replace(newRow, " ")
        val extra = extrasIn(c, cleaned)
        if (extra.isEmpty()) return null
        Prefs.setMergeExtra(c, Prefs.mergeExtra(c) + extra)
        if (wantH) Prefs.setMerge2Horiz(c, true) else if (wantV) Prefs.setMerge2Horiz(c, false)
        if (row != null) Prefs.setMerge2Row(c, row)
        val items = w.filter { it == "clock" || it == "weather" || it == "date" }.distinct()
        if (items.size >= 2) {
            Prefs.setMerged(c, items.toSet())
            if (wantH) Prefs.setMergeHoriz(c, true) else if (wantV) Prefs.setMergeHoriz(c, false)
        }
        redraw(c)
        val how = if (Prefs.merge2Horiz(c)) "side by side" else "one under the other"
        val where = if (Prefs.freeOn(c)) "as one item you can drag in Move" else when (Prefs.merge2Row(c)) {
            "top" -> "in the top row"
            "head" -> "in the Inbox row"
            else -> "in a new row under the top row"
        }
        return Helper.Result("Merged into one shape, $how, $where: ${extra.joinToString(", ") { extraName(c, it) }}" +
            (if (items.size >= 2) " with ${items.joinToString(" and ")}" else "") +
            ". Say \"unmerge\" to split them, or \"in the top row\" / \"in the inbox row\" / \"in a new row\" to move it.", true, "")
    }

    /** Icons and shortcuts the sentence names for the merged shape: mic, pencil, gear, notes, "shortcut 1" to "shortcut 5", "pic". */
    fun extrasIn(c: Context, input: String): List<String> {
        val out = LinkedHashSet<String>()
        val w = input.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        for (x in w) {
            when (x) {
                "mic", "microphone", "recorder" -> out.add("w_mic")
                "pencil", "pen", "edit" -> out.add("w_edit")
                "gear", "settings", "cog" -> out.add("w_gear")
                "note", "notes" -> out.add("w_note")
                "title", "inbox" -> out.add("w_title")
                "count" -> out.add("w_count")
                "bell" -> out.add("w_bell")
                "clear" -> out.add("w_clear")
                "where", "maps" -> out.add("w_where")
            }
        }
        Regex("shortcut\\s*#?\\s*([1-5])(?![0-9])").findAll(input.lowercase()).forEach { out.add("q" + (it.groupValues[1].toInt() - 1)) }
        Regex("dial\\s*#?\\s*([1-5])(?![0-9])").findAll(input.lowercase()).forEach { out.add("d" + (it.groupValues[1].toInt() - 1)) }
        // "shortcuts" with no number = every shortcut that is set; "icons" = mic, pencil, notes, gear
        if (w.any { it == "shortcuts" || it == "shortcut" } && !Regex("shortcut\\s*#?\\s*[1-5]").containsMatchIn(input.lowercase()) && w.none { it == "pic" || it == "picture" } &&
            !Regex("dials?\\s+shortcuts?").containsMatchIn(input.lowercase())) {
            // ("fast dial shortcuts" names the fast-dial circles, not the shortcut row)
            for (i in 0 until Prefs.QUICK_SLOTS) if (Prefs.quick(c, i) != null) out.add("q$i")
        }
        if (w.any { it == "icons" || it == "icon" }) { out.add("w_mic"); out.add("w_edit"); out.add("w_gear"); out.add("w_note") }
        if ((w.contains("dial") || w.contains("dials")) && !Regex("dial\\s*#?\\s*[1-5]").containsMatchIn(input.lowercase())) for (i in 0 until Prefs.DIAL_SLOTS) out.add("d$i")
        if (w.any { it == "pic" || it == "picture" || it == "pinned" }) {
            for (i in 0 until Prefs.QUICK_SLOTS) if (Prefs.quick(c, i)?.type == "pic") out.add("q$i")
        }
        return out.toList()
    }

    fun extraName(c: Context, k: String): String = when (k) {
        "w_mic" -> "mic"
        "w_edit" -> "pencil"
        "w_gear" -> "gear"
        "w_note" -> "notes"
        "w_title" -> "Inbox title"
        "w_count" -> "count"
        "w_bell" -> "bell"
        "w_clear" -> "Clear all"
        "w_where" -> "Where to?"
        else -> if (k.startsWith("d")) "fast dial ${(k.drop(1).toIntOrNull() ?: 0) + 1}" else Prefs.quick(c, k.drop(1).toIntOrNull() ?: 0)?.name ?: "shortcut"
    }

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
            Prefs.setMergeExtra(c, emptyList())
            redraw(c)
            return Helper.Result("The top items are separate again.", true, "")
        }

        // "increase merged widget size horizontally": "merged" here names the merged shape (the spell-corrector would
        // turn it into the command "merge"), so a size / width / height sentence changes the shape instead of merging.
        val rawWords = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        mergedLook(c, words, rawWords, n)?.let { return it }
        if ((rawWords.contains("merged") || rawWords.contains("mergedshape")) && ItemCommand.isSizeTalk(words, rawWords, n)) {
            sizeChange(c, "merged", words, rawWords, n, ItemCommand.percentOf(input))?.let { return it }
        }

        // Merge two or more of clock, weather and date; icons and shortcuts can join the merged shape too
        if (words.contains("merge") || words.contains("combine")) {
            val extra = extrasIn(c, input)
            if (extra.isNotEmpty()) Prefs.setMergeExtra(c, Prefs.mergeExtra(c) + extra)
            val parts = words.mapNotNull { itemWord(it) }.filter { it in MERGEABLE }.distinct()
            if (extra.isNotEmpty() && parts.size < 2) {
                redraw(c)
                return Helper.Result("Merged in: ${extra.joinToString(", ") { extraName(c, it) }}. They sit in the merged shape.", true, "")
            }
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
        sizeChange(c, item, words, rawWords, n, ItemCommand.percentOf(input))?.let { return it }
        return null
    }
}

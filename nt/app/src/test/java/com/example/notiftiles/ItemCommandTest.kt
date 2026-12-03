package com.example.notiftiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemCommandTest {
    private val ITEMS = listOf("clock", "weather", "date", "maps", "mic", "note", "gear", "title", "clear", "edit", "count", "merged")
    private val SHAPED = setOf("clock", "weather", "date", "merged")

    private fun toks(s: String) = s.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
    private fun num(s: String): Int? = Regex("\\d+").find(s)?.value?.toIntOrNull()

    /** The size branch of LayoutHelper before 1.1.99, copied as it was (outcome: null = not a size sentence). */
    private fun legacy(sentence: String, item: String, cur: (ItemCommand.Kind) -> Int): ItemCommand.Outcome? {
        val words = toks(sentence)
        val n = num(sentence)
        val up = words.any { it in setOf("bigger", "larger", "more", "increase", "wider", "taller", "raise", "up") }
        val down = words.any { it in setOf("smaller", "less", "decrease", "narrower", "shorter", "lower", "down") }
        if (!(up || down || words.any { it in setOf("width", "wider", "narrower", "height", "taller", "shorter", "wide", "tall", "bigger", "smaller") })) return null
        val wide = words.any { it == "width" || it == "wider" || it == "narrower" || it == "wide" }
        val tall = words.any { it == "height" || it == "taller" || it == "shorter" || it == "tall" }
        val hasShape = item == "clock" || item == "weather" || item == "date"
        if ((wide && !hasShape) || (tall && !hasShape && item != "maps")) {
            return ItemCommand.Outcome.Say("${ItemCommand.label(item)} has no shape of its own, so only its size can change. Say \"make the $item bigger\".")
        }
        fun pick(c: Int) = when { n != null -> n.coerceIn(50, 250); up -> (c + 10).coerceIn(50, 250); down -> (c - 10).coerceIn(50, 250); else -> c }
        val out = ArrayList<Pair<ItemCommand.Kind, Int>>()
        if (wide) out.add(ItemCommand.Kind.WIDTH to pick(cur(ItemCommand.Kind.WIDTH)))
        if (tall) out.add(ItemCommand.Kind.HEIGHT to pick(cur(ItemCommand.Kind.HEIGHT)))
        if (!wide && !tall) out.add(ItemCommand.Kind.SIZE to pick(cur(ItemCommand.Kind.SIZE)))
        return ItemCommand.Outcome.Set(out)
    }

    private fun now(sentence: String, item: String, cur: (ItemCommand.Kind) -> Int): ItemCommand.Outcome? {
        val w = toks(sentence)
        return ItemCommand.parse(w, w, item, num(sentence), cur)
    }

    private val TEMPLATES = listOf(
        "make the {i} bigger", "{i} bigger", "make {i} smaller", "increase the {i}", "decrease {i}", "make the {i} wider",
        "make the {i} narrower", "make the {i} taller", "make the {i} shorter", "{i} width 150", "{i} height 80", "{i} size 120",
        "set {i} width to 130", "{i} wider 150", "{i} bigger 20", "make the {i} wide", "{i} width", "{i} height",
        "reduce {i} size by 10", "{i} width 30", "increase {i} 10%", "{i} smaller 70", "make the {i} wider 120",
        "{i} size 10", "{i} size 300", "make the {i} tall", "please make the {i} a little bigger", "{i} more", "{i} less",
        "make the {i} bigger to 130", "{i} taller 150", "{i} shorter 60"
    )

    @Test
    fun nothingThatWorkedChanges() {
        val unexplained = ArrayList<String>()
        var compared = 0
        for (cur0 in listOf(50, 80, 100, 140, 250)) for (item in ITEMS) for (t in TEMPLATES) {
            if (item == "merged") continue   // the merged shape had no working size sentence before (it was read as "merge")
            val s = t.replace("{i}", item)
            val cur = { _: ItemCommand.Kind -> cur0 }
            val old = legacy(s, item, cur)
            val new = now(s, item, cur)
            compared++
            if (old == new) continue
            val words = toks(s)
            val n = num(s)
            val up = words.any { it in ItemCommand.UP }
            val down = words.any { it in ItemCommand.DOWN }
            val noValue = n == null && !up && !down
            val relativeCase = n != null && (up != down) && !words.contains("to") &&
                (n < 50 || (if (up) n <= cur0 else n >= cur0) || words.contains("by"))
            val allowed = (noValue && new is ItemCommand.Outcome.Say) || relativeCase
            if (!allowed) unexplained.add("[$cur0] $s : old=$old new=$new")
        }
        assertTrue("Sentences that changed by accident (of $compared):\n" + unexplained.joinToString("\n"), unexplained.isEmpty())
    }

    @Test
    fun relativeNumbers() {
        val c = { _: ItemCommand.Kind -> 100 }
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.WIDTH to 110)), now("increase merged widget 10% horizontally", "merged", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.WIDTH to 110)), now("increase merged widget size horizontally", "merged", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.WIDTH to 130)), now("make the clock wider by 30", "clock", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.WIDTH to 150)), now("clock width 150", "clock", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.SIZE to 150)), now("increase clock 150", "clock", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.SIZE to 90)), now("make the clock smaller by 10", "clock", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.HEIGHT to 110)), now("make merged shape taller", "merged", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.HEIGHT to 120)), now("increase the weather vertically 20%", "weather", c))
    }

    @Test
    fun mergedShapeSteps() {
        val c = { _: ItemCommand.Kind -> 50 }
        // the screen the person was on: width 50 -> "increase 10%" gives 60, not 50 again
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.WIDTH to 60)), now("increase merged widget 10% horizontally", "merged", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.WIDTH to 50)), now("decrease merged width", "merged", c))
    }

    @Test
    fun notSizeSentences() {
        val c = { _: ItemCommand.Kind -> 100 }
        assertEquals(null, now("merge the clock and the date", "clock", c))
        assertEquals(null, now("hide the weather", "weather", c))
        assertEquals(null, now("row gap 10", "clock", c))
    }

    private fun pct(sentence: String, item: String, cur: (ItemCommand.Kind) -> Int) =
        ItemCommand.parseWith(ItemCommand.percentOf(sentence), toks(sentence), toks(sentence), item, num(sentence), cur)

    @Test
    fun percentageIsOfTheCurrentSize() {
        val c = { _: ItemCommand.Kind -> 100 }
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.SIZE to 120)), pct("increase the clock by 20 percent", "clock", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.SIZE to 120)), pct("make the clock 20% bigger", "clock", c))
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.SIZE to 80)), pct("make the clock 20% smaller", "clock", c))
        val c150 = { _: ItemCommand.Kind -> 150 }
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.SIZE to 180)), pct("make the mic 20% bigger", "mic", c150))
    }

    @Test
    fun plainNumbersStillWork() {
        val c = { _: ItemCommand.Kind -> 100 }
        // "to 130%" is a value, not a step
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.SIZE to 130)), pct("make the clock bigger to 130%", "clock", c))
        // no percent sign: "by 30" is still 30 steps
        assertEquals(ItemCommand.Outcome.Set(listOf(ItemCommand.Kind.SIZE to 130)), pct("increase the clock by 30", "clock", c))
    }
}

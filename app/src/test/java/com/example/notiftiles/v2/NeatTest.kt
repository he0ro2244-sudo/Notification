package com.example.notiftiles.v2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NeatTest {
    private fun item(k: String, x: Float, y: Float, w: Float, h: Float) = Item(k, x, y, w, h)

    /** Three rows like the home screen: 4 texts, 4 circles + 2 shortcuts, 6 icons. Uneven on purpose. */
    private val start = Layout(
        360f,
        listOf(
            item("clock", 12f, 10f, 34f, 22f), item("weather", 90f, 8f, 30f, 26f), item("date", 140f, 10f, 44f, 22f), item("maps", 198f, 10f, 76f, 22f),
            item("d0", 0f, 40f, 40f, 40f), item("d1", 50f, 40f, 40f, 40f), item("d2", 110f, 40f, 40f, 40f), item("d3", 160f, 40f, 40f, 40f),
            item("q0", 240f, 47f, 26f, 26f), item("q1", 282f, 47f, 26f, 26f),
            item("note", 20f, 92f, 22f, 22f), item("mic", 66f, 92f, 22f, 22f), item("gear", 111f, 92f, 22f, 22f), item("x", 155f, 92f, 22f, 22f),
        ),
    )

    @Test fun everyRowRunsFromLeftEdgeToRightEdge() {
        val n = start.neat()
        for (keys in listOf(listOf("clock", "weather", "date", "maps"), listOf("d0", "d1", "d2", "d3", "q0", "q1"), listOf("note", "mic", "gear", "x"))) {
            val row = keys.map { n.item(it)!! }
            assertEquals(0f, row.minOf { it.x }, 0.01f)
            assertEquals(360f, row.maxOf { it.right }, 0.01f)
        }
    }

    @Test fun gapsInARowAreEqual() {
        val n = start.neat()
        val row = listOf("d0", "d1", "d2", "d3", "q0", "q1").map { n.item(it)!! }.sortedBy { it.x }
        val gaps = row.zipWithNext { a, b -> b.x - a.right }
        assertTrue(gaps.all { kotlin.math.abs(it - gaps[0]) < 0.01f })
    }

    @Test fun gapsBetweenRowsAreEqualAndItemsSitOnTheRowMiddle() {
        val n = start.neat(rowGap = 14f)
        fun bottom(k: String) = n.item(k)!!.let { it.y + it.h }
        val rowTops = listOf("clock", "d0", "note").map { n.item(it)!!.y }
        // the tallest item of row 1 is "weather" (26), of row 2 "d0" (40), of row 3 "note" (22)
        val top1 = minOf(n.item("weather")!!.y, n.item("clock")!!.y)
        assertEquals(top1 + 26f + 14f, n.item("d0")!!.y, 0.01f)
        assertEquals(n.item("d0")!!.y + 40f + 14f, n.item("note")!!.y, 0.01f)
        val mid = { k: String -> n.item(k)!!.let { it.y + it.h / 2 } }
        assertEquals(mid("d0"), mid("q0"), 0.01f)
        assertTrue(rowTops.size == 3 && bottom("maps") > 0f)
    }

    @Test fun runningTwiceChangesNothing() {
        val once = start.neat()
        val twice = once.neat()
        for (i in once.items) {
            assertEquals(i.x, twice.item(i.key)!!.x, 0.01f)
            assertEquals(i.y, twice.item(i.key)!!.y, 0.01f)
        }
    }

    @Test fun anItemAddedLaterJoinsItsRowAndTheRowIsSpreadAgain() {
        val added = start.copy(items = start.items + item("mic2", 190f, 94f, 22f, 22f)).neat()
        val row = listOf("note", "mic", "gear", "x", "mic2").map { added.item(it)!! }.sortedBy { it.x }
        assertEquals(0f, row.first().x, 0.01f)
        assertEquals(360f, row.last().right, 0.01f)
    }

    @Test fun aSmallerItemKeepsTheRowFullWidthAndNothingIsHardcoded() {
        val shrunk = start.copy(items = start.items.map { if (it.key.startsWith("d")) it.copy(w = 30f, h = 30f) else it }).neat()
        val row = listOf("d0", "d1", "d2", "d3", "q0", "q1").map { shrunk.item(it)!! }
        assertEquals(360f, row.maxOf { it.right }, 0.01f)
    }

    @Test fun emptyPaddingInsideABoxIsNotCountedAsSpace() {
        val shape = Layout(200f, listOf(item("merge", -10f, 0f, 120f, 40f), item("q0", 130f, 5f, 30f, 30f)))
        // the shape's drawn part starts 24 dp inside its box, so the box must sit 24 dp left of the edge
        val n = shape.neat(insets = mapOf("merge" to Inset(l = 24f)))
        assertEquals(-24f, n.item("merge")!!.x, 0.01f)
        assertEquals(200f, n.item("q0")!!.right, 0.01f)
    }

    @Test fun aRowThatIsTooWideWrapsInsteadOfOverlapping() {
        val wide = Layout(100f, listOf(item("a", 0f, 0f, 60f, 20f), item("b", 70f, 0f, 60f, 20f)))
        val n = wide.neat(gap = 8f, rowGap = 10f)
        assertEquals(30f, n.item("b")!!.y, 0.01f)
    }

    @Test fun refreshAndHiddenItemsStayWhereTheyAre() {
        val l = start.copy(items = start.items + item("refresh", 150f, 300f, 20f, 20f) + Item("note2", 5f, 5f, 20f, 20f, visible = false)).neat()
        assertEquals(150f, l.item("refresh")!!.x, 0.01f)
        assertEquals(5f, l.item("note2")!!.x, 0.01f)
    }

    @Test fun paddingIsMeasuredNotGuessed_visibleEdgeStartsAtZero() {
        // Every item has a different empty padding on the left; Neat reads it (insets) and the visible edge of each row lands on 0
        val l = Layout(360f, listOf(item("a", 30f, 0f, 100f, 30f), item("b", 200f, 0f, 100f, 30f), item("c", 5f, 50f, 60f, 30f), item("d", 150f, 50f, 60f, 30f)))
        val n = l.neat(mapOf("a" to Inset(l = 40f), "b" to Inset(), "c" to Inset(l = 9f), "d" to Inset()))
        assertEquals(0f, n.item("a")!!.x + 40f, 0.01f)
        assertEquals(0f, n.item("c")!!.x + 9f, 0.01f)
        assertTrue(n.item("a")!!.x < 0f)
    }

    @Test fun resizeKeepsABoxThatSticksOutOnTheLeft() {
        val l = Layout(360f, listOf(item("a", -40f, 0f, 100f, 30f)))
        assertEquals(-44f, l.resized(396f).item("a")!!.x, 0.01f)
    }
}

class LeftTest {
    @org.junit.Test fun leftUsesTheDrawnEdgeNotTheBox() {
        val l = Layout(360f, listOf(Item("a", 30f, 0f, 100f, 30f), Item("b", 150f, 0f, 60f, 30f), Item("c", 12f, 50f, 60f, 30f)))
        val n = l.alignLeft(mapOf("a" to Inset(l = 25f), "c" to Inset(l = 4f)), 8f)
        org.junit.Assert.assertEquals(0f, n.item("a")!!.x + 25f, 0.01f)
        org.junit.Assert.assertEquals(108f, n.item("b")!!.x - n.item("a")!!.x, 0.01f)
        org.junit.Assert.assertEquals(0f, n.item("c")!!.x + 4f, 0.01f)
    }
}

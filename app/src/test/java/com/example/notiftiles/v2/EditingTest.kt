package com.example.notiftiles.v2

import org.junit.Assert.assertEquals
import org.junit.Test

class EditingTest {
    private val base = Layout(300f, listOf(Item("a", 10f, 0f, 50f, 40f), Item("b", 100f, 5f, 50f, 40f)))

    @Test fun snapsToNeighbour() {
        assertEquals(10f, base.snappedMove("b", 13f, 100f, reach = 8f).items[1].x, 0.01f)
    }

    @Test fun biggerItemPushesNeighbourDown() {
        val l = base.resize("a", 200)
        assertEquals(100f, l.items[0].w, 0.01f)
        assertEquals(80f, l.items[1].y, 0.01f)
    }

    @Test fun rowsShareOneTop() {
        assertEquals(0f, base.alignRows().items[1].y, 0.01f)
    }

    @Test fun newShapeGoesToFirstFreeSpotAtTheTop() {
        val l = Layout(300f, listOf(Item("a", 0f, 0f, 150f, 40f), Item("merge4", 0f, 600f, 100f, 40f)))
        val placed = l.withFreeSpot("merge4").item("merge4")!!
        assertEquals(0f, placed.y, 0.01f)
        assertEquals(150f, placed.x, 0.01f)
    }

    @Test fun hiddenItemsDoNotCountForANewShape() {
        val l = Layout(300f, listOf(Item("a", 0f, 0f, 300f, 40f), Item("title", 0f, 500f, 300f, 40f, false), Item("merge4", 0f, 0f, 100f, 40f)))
        assertEquals(40f, l.withFreeSpot("merge4").item("merge4")!!.y, 0.01f)
    }

    @Test fun dropBesideAnotherItemPushesNothing() {
        val l = Layout(300f, listOf(Item("a", 0f, 0f, 150f, 40f), Item("b", 200f, 0f, 60f, 40f)))
        val moved = l.snappedMove("b", 140f, 10f, reach = 8f)
        assertEquals(0f, moved.item("a")!!.y, 0.01f)
    }

    @Test fun spaceSeparatesItemsThatTouch() {
        val l = Layout(300f, listOf(Item("a", 0f, 0f, 50f, 40f), Item("b", 50f, 0f, 50f, 40f), Item("c", 100f, 0f, 50f, 40f)))
        val s = l.tidyRows(spaceEvenly = true, minGap = 8f)
        assertEquals(58f, s.item("b")!!.x, 0.01f)
        assertEquals(116f, s.item("c")!!.x, 0.01f)
    }

    @Test fun spaceWorksForARowOfTwo() {
        val l = Layout(300f, listOf(Item("a", 0f, 0f, 50f, 40f), Item("b", 50f, 0f, 50f, 40f)))
        assertEquals(58f, l.tidyRows(spaceEvenly = true, minGap = 8f).item("b")!!.x, 0.01f)
    }

    @Test fun spacedRowStaysInsideTheWidget() {
        // three 50 dp items starting at 20 need 166 dp with 8 dp gaps: the row slides left so it ends at the right edge (170)
        val l = Layout(170f, listOf(Item("a", 20f, 0f, 50f, 40f), Item("b", 70f, 0f, 50f, 40f), Item("c", 120f, 0f, 50f, 40f)))
        val s = l.tidyRows(spaceEvenly = true, minGap = 8f)
        assertEquals(4f, s.item("a")!!.x, 0.01f)
        assertEquals(170f, s.item("c")!!.right, 0.01f)
    }

    @Test fun stretchReachesTheRightEdgeAndKeepsProportions() {
        val l = Layout(300f, listOf(Item("a", 0f, 0f, 50f, 40f), Item("b", 50f, 0f, 50f, 40f), Item("c", 100f, 50f, 50f, 40f)))
        val s = l.stretchToWidth(8f)
        assertEquals(242f, s.items[2].x, 0.05f)       // 300 - 8 margin - 50 wide
        assertEquals(0f, s.items[0].x, 0.05f)
        assertEquals(121f, s.items[1].x, 0.05f)        // same factor (2.42) as the rest
        assertEquals(50f, s.items[1].w, 0.05f)        // sizes unchanged
    }

    @Test fun stretchDoesNothingWhenAlreadyWide() {
        val l = Layout(300f, listOf(Item("a", 0f, 0f, 50f, 40f), Item("b", 245f, 0f, 50f, 40f)))
        assertEquals(l, l.stretchToWidth(8f))
    }

    @Test fun stretchAimsAtTheWidthThePlacesAreMeasuredIn() {
        val l = Layout(360f, listOf(Item("a", 0f, 0f, 50f, 40f), Item("b", 100f, 0f, 50f, 40f)))
        val s = l.stretchToWidth(8f, target = 400f)
        assertEquals(342f, s.items[1].x, 0.05f)  // 400 - 8 - 50
    }
}

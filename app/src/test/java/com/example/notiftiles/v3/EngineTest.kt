package com.example.notiftiles.v3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val eps = 0.05f

    private fun circles(x: Float = 0f, y: Float = 0f, gap: Float = 0f) =
        Node.row("merge", x, y, listOf(Triple("m", 30f, 30f), Triple("b", 30f, 30f), Triple("s", 30f, 30f), Triple("q", 30f, 30f)), gap)

    private fun tile(id: String, x: Float, y: Float, w: Float = 20f, h: Float = 20f) = Node(id, x, y, w, h)

    @Test fun shapeBoxIsFittedAroundItsParts() {
        val n = Node.shape("s", 5f, 5f, listOf(Part("a", 40f, 12f, 10f, 10f), Part("b", 60f, 12f, 10f, 10f)))
        assertEquals(0f, n.parts.minOf { it.dx }, eps)
        assertEquals(0f, n.parts.minOf { it.dy }, eps)
        assertEquals(30f, n.w, eps)
        assertEquals(10f, n.h, eps)
    }

    @Test fun spreadPutsRoomBetweenTouchingParts() {
        val b = Board(300f, listOf(circles()))
        assertEquals(120f, b.node("merge")!!.w, eps)
        val s = Engine.spread(b, "merge", 30f)
        val n = s.node("merge")!!
        assertEquals(150f, n.w, eps)
        val sorted = n.parts.sortedBy { it.dx }
        for (i in 0 until sorted.size - 1) assertEquals(10f, sorted[i + 1].dx - sorted[i].right, eps)
        assertTrue(n.parts.all { it.w == 30f && it.h == 30f })
    }

    @Test fun spreadCanNeverMakePartsOverlap() {
        val b = Board(300f, listOf(circles(gap = 6f)))
        val s = Engine.spread(b, "merge", -500f)
        val sorted = s.node("merge")!!.parts.sortedBy { it.dx }
        for (i in 0 until sorted.size - 1) assertTrue(sorted[i + 1].dx >= sorted[i].right - eps)
        assertEquals(120f, s.node("merge")!!.w, eps)
    }

    @Test fun spreadKeepsTheShapeInsideTheWidget() {
        val b = Board(200f, listOf(circles(x = 60f)))
        val s = Engine.spread(b, "merge", 60f)
        val n = s.node("merge")!!
        assertTrue(n.right <= 200f + eps)
        assertTrue(n.x >= 0f)
    }

    @Test fun setGapGivesExactGap() {
        val b = Board(300f, listOf(circles(gap = 0f)))
        val s = Engine.setGap(b, "merge", 8f)
        val sorted = s.node("merge")!!.parts.sortedBy { it.dx }
        for (i in 0 until sorted.size - 1) assertEquals(8f, sorted[i + 1].dx - sorted[i].right, eps)
    }

    @Test fun shapeCanGoToTheLeftEdge() {
        val b = Board(300f, listOf(circles(x = 50f)))
        val s = Engine.move(b, "merge", -40f, 0f)
        assertEquals(0f, s.node("merge")!!.x, eps)
        assertEquals(0f, s.node("merge")!!.parts.minOf { it.dx }, eps)
    }

    @Test fun moveKeepsDroppedNodeAndPushesOthersDown() {
        val b = Board(300f, listOf(tile("a", 0f, 0f), tile("b", 100f, 0f)))
        val s = Engine.move(b, "b", 5f, 5f)
        assertEquals(5f, s.node("b")!!.x, eps)
        assertEquals(5f, s.node("b")!!.y, eps)
        assertFalse(s.node("a")!!.overlaps(s.node("b")!!))
    }

    @Test fun spaceSeparatesTouchingNodes() {
        val b = Board(300f, listOf(tile("a", 0f, 0f), tile("b", 20f, 0f), tile("c", 40f, 0f)))
        val s = Engine.space(b, 6f)
        assertEquals(0f, s.node("a")!!.x, eps)
        assertEquals(26f, s.node("b")!!.x, eps)
        assertEquals(52f, s.node("c")!!.x, eps)
    }

    @Test fun spaceWorksForARowOfTwo() {
        val b = Board(300f, listOf(tile("a", 0f, 0f), tile("b", 20f, 0f)))
        val s = Engine.space(b, 8f)
        assertEquals(28f, s.node("b")!!.x, eps)
    }

    @Test fun spaceLeavesFarApartGroupsWhereTheyAre() {
        val shape = circles(x = 0f, y = 0f, gap = 8f)
        val shortcuts = tile("wa", 200f, 0f, 24f, 24f)
        val b = Board(300f, listOf(shape, shortcuts))
        val s = Engine.space(b, 6f)
        assertEquals(200f, s.node("wa")!!.x, eps)
        assertEquals(0f, s.node("merge")!!.x, eps)
    }

    @Test fun spaceSlidesTheRowLeftWhenItWouldStickOut() {
        val b = Board(130f, listOf(tile("a", 0f, 0f, 30f), tile("b", 30f, 0f, 30f), tile("c", 60f, 0f, 30f)))
        val s = Engine.space(b, 10f)
        assertTrue(s.node("c")!!.right <= 130f + eps)
        assertTrue(s.node("b")!!.x - s.node("a")!!.right >= 10f - eps)
    }

    @Test fun spaceNeverChangesAShapesInsides() {
        val shape = circles(gap = 3f)
        val b = Board(400f, listOf(shape, tile("x", 122f, 0f)))
        val s = Engine.space(b, 6f)
        assertEquals(shape.parts, s.node("merge")!!.parts)
    }

    @Test fun packStartsEveryRowAtTheLeftEdge() {
        val b = Board(300f, listOf(tile("a", 40f, 0f), tile("b", 100f, 0f), tile("c", 30f, 40f)))
        val s = Engine.pack(b, 8f)
        assertEquals(0f, s.node("a")!!.x, eps)
        assertEquals(28f, s.node("b")!!.x, eps)
        assertEquals(0f, s.node("c")!!.x, eps)
    }

    @Test fun alignRowsGivesOneTopEdge() {
        val b = Board(300f, listOf(tile("a", 0f, 0f, h = 30f), tile("b", 40f, 6f, h = 20f)))
        val s = Engine.alignRows(b)
        assertEquals(s.node("a")!!.y, s.node("b")!!.y, eps)
    }

    @Test fun neatSeparatesOverlapsAndNeverTouchesShapes() {
        val shape = circles(gap = 6f)
        val b = Board(300f, listOf(shape, tile("x", 10f, 5f), tile("y", 200f, 0f)))
        val s = Engine.neat(b, 6f)
        val vis = s.visibleNodes
        for (i in vis.indices) for (j in i + 1 until vis.size) assertFalse(vis[i].overlaps(vis[j]))
        assertEquals(shape.parts, s.node("merge")!!.parts)
    }

    @Test fun neatKeepsFarApartNodesFarApart() {
        val b = Board(300f, listOf(circles(gap = 6f), tile("wa", 220f, 0f, 24f, 24f)))
        val s = Engine.neat(b, 6f)
        assertEquals(220f, s.node("wa")!!.x, eps)
    }

    @Test fun messagesStartUnderLowestVisibleNode() {
        val b = Board(300f, listOf(tile("a", 0f, 0f, h = 30f), tile("b", 0f, 60f, h = 20f)), messageGap = 10f)
        assertEquals(90f, b.messagesTop, eps)
        assertEquals(40f, Engine.setVisible(b, "b", false).messagesTop, eps)
    }

    @Test fun rowsGroupNodesByHeight() {
        val b = Board(300f, listOf(tile("a", 0f, 0f), tile("b", 40f, 4f), tile("c", 0f, 50f)))
        val rows = b.rows()
        assertEquals(2, rows.size)
        assertEquals(listOf("a", "b"), rows[0].map { it.id })
    }

    @Test fun stretchFillsTheWidthAndKeepsSizes() {
        val b = Board(300f, listOf(tile("a", 0f, 0f, 50f), tile("b", 50f, 0f, 50f), tile("c", 100f, 40f, 50f)))
        val s = Engine.stretch(b, 8f)
        assertEquals(242f, s.node("c")!!.x, 0.5f)
        assertEquals(121f, s.node("b")!!.x, 0.5f)
        assertEquals(50f, s.node("b")!!.w, eps)
        assertEquals(s, Engine.stretch(s, 8f))
    }

    @Test fun codecRoundTrips() {
        val b = Board(300f, listOf(circles(x = 4f, y = 2f, gap = 6f), tile("wa", 200f, 0f).copy(visible = false)), 12f)
        val back = Codec.decode(Codec.encode(b))
        assertNotNull(back)
        assertEquals(b, back)
    }

    @Test fun codecRejectsGarbage() {
        assertNull(Codec.decode(""))
        assertNull(Codec.decode("2|300|10;a,0,0,10,10,true"))
        assertNull(Codec.decode("3|300|10;a,0,0,10,10,maybe"))
        assertNull(Codec.decode("3|300|10;a,0,0,NaN,10,true"))
        assertNull(Codec.decode("3|300|10;a,0,0,10,10,true;a,5,5,10,10,true"))
        assertNull(Codec.decode("3|0|10"))
    }

    @Test fun historyUndoAndRedo() {
        val h = History<Int>()
        h.push(1); h.push(2)
        assertEquals(2, h.undo(3))
        assertEquals(1, h.undo(2))
        assertNull(h.undo(1))
        assertEquals(2, h.redo(1))
        assertTrue(h.canUndo)
        h.push(9)
        assertFalse(h.canRedo)
    }
}

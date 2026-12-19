package com.example.notiftiles.v2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTest {
    private val base = Layout(360f, listOf(Item("clock", 0f, 0f, 100f, 50f), Item("count", 0f, 60f, 40f, 20f)), messageGap = 10f)

    @Test fun messagesStartUnderLowestVisible() {
        assertEquals(90f, base.messagesTop, 0.01f)
        val hidden = base.copy(items = base.items.map { it.copy(visible = it.key != "count") })
        assertEquals(60f, hidden.messagesTop, 0.01f)
    }

    @Test fun droppedItemStaysAndOtherGivesWay() {
        val moved = base.move("count", 0f, 0f)
        assertEquals(0f, moved.items.first { it.key == "count" }.y, 0.01f)
        assertEquals(20f, moved.items.first { it.key == "clock" }.y, 0.01f)
    }

    @Test fun itemCanReachRightEdge() {
        assertEquals(320f, base.move("count", 999f, 60f).items[1].x, 0.01f)
    }

    @Test fun resizeKeepsItemsInsideWidth() {
        val wide = base.copy(items = listOf(Item("a", 0f, 0f, 400f, 40f)))
        assertEquals(0f, wide.move("a", 999f, 0f).items[0].x, 0.01f)
    }

    @Test fun shiftBelowMovesOnlyLowerItems() {
        val l = Layout(300f, listOf(Item("top", 0f, 0f, 40f, 20f), Item("music", 0f, 30f, 40f, 20f), Item("below", 0f, 60f, 40f, 20f)))
        val moved = l.shiftBelow(50f, -20f, except = "music")
        assertEquals(0f, moved.item("top")!!.y, 0.01f)
        assertEquals(30f, moved.item("music")!!.y, 0.01f)
        assertEquals(40f, moved.item("below")!!.y, 0.01f)
    }

    @Test fun undoRedoRestoresBothDirections() {
        val history = History(base)
        val moved = base.move("count", 200f, 100f)
        history.apply(moved)
        assertTrue(history.canUndo)
        history.undo()
        assertEquals(base, history.current)
        assertTrue(history.canRedo)
        history.redo()
        assertEquals(moved, history.current)
    }

    @Test fun convertsOldPlaces() {
        val l = LegacyConverter.convert("clock=5.0,6.0,0.0;junk=1,1", listOf("clock"), 0f, { 100f to 50f }, { true })
        assertEquals(listOf(Item("clock", 5f, 6f, 100f, 50f)), l.items)
    }

    @Test fun anyItemMayGoPastTheLeftEdgeButNeverCompletelyOutside() {
        val l = Layout(300f, listOf(Item("merge", 20f, 0f, 200f, 40f), Item("a", 20f, 60f, 50f, 40f)))
        assertEquals(-34f, l.place("merge", -34f, 0f).item("merge")!!.x, 0.01f)
        assertEquals(-34f, l.place("a", -34f, 60f).item("a")!!.x, 0.01f)
        assertEquals(-50f, l.place("a", -300f, 60f).item("a")!!.x, 0.01f)
    }

    @Test fun widthChangesOnlyTheWidth() {
        val l = Layout(300f, listOf(Item("music", 10f, 20f, 100f, 40f)))
        val w = l.withWidth("music", 220f).item("music")!!
        assertEquals(220f, w.w, 0.01f)
        assertEquals(40f, w.h, 0.01f)
        assertEquals(10f, w.x, 0.01f)
    }
}

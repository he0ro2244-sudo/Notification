package com.example.notiftiles.v2

import org.junit.Assert.assertEquals
import org.junit.Test

class LayoutTest {
    private val base = Layout(360f, listOf(Item("clock", 0f, 0f, 100f, 50f), Item("count", 0f, 60f, 40f, 20f)))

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

    @Test fun undoRestores() {
        val history = History(base)
        history.apply(base.move("count", 200f, 100f))
        history.undo()
        assertEquals(base, history.current)
    }

    @Test fun convertsOldPlaces() {
        val l = LegacyConverter.convert("clock=5.0,6.0,0.0;junk=1,1", listOf("clock"), 0f, { 100f to 50f }, { true })
        assertEquals(listOf(Item("clock", 5f, 6f, 100f, 50f)), l.items)
    }
}

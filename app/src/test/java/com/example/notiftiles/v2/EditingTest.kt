package com.example.notiftiles.v2

import org.junit.Assert.assertEquals
import org.junit.Test

class EditingTest {
    private val base = Layout(300f, listOf(Item("a", 10f, 0f, 50f, 40f), Item("b", 100f, 5f, 50f, 40f)))

    @Test fun snapsToNeighbour() {
        assertEquals(10f, base.snappedMove("b", 13f, 100f).items[1].x, 0.01f)
    }

    @Test fun biggerItemPushesNeighbourDown() {
        val l = base.resize("a", 200)
        assertEquals(100f, l.items[0].w, 0.01f)
        assertEquals(80f, l.items[1].y, 0.01f)
    }

    @Test fun rowsShareOneTop() {
        assertEquals(0f, base.alignRows().items[1].y, 0.01f)
    }
}

package com.example.notiftiles.v2

import org.junit.Assert.assertEquals
import org.junit.Test

class PartsTest {
    private fun item(key: String) = Item(key, 0f, 0f, 40f, 20f)

    @Test fun mergedPartsLeaveTheList() {
        val left = Parts.withoutMerged(listOf(item("mic"), item("maps"), item("merge")), listOf("w_mic", "w_where"))
        assertEquals(listOf(item("merge")), left)
    }

    @Test fun rowsStackAndCentre() {
        val l = Rows.arrange(listOf(listOf(item("a")), listOf(item("b"))), 100f)
        assertEquals(30f, l.items[1].x, 0.01f)
        assertEquals(26f, l.items[1].y, 0.01f)
    }
}

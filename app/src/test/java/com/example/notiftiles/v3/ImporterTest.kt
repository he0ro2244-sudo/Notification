package com.example.notiftiles.v3

import com.example.notiftiles.v2.Item
import com.example.notiftiles.v2.Layout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImporterTest {
    @Test fun shapeGetsItsPartsAndAFittedBox() {
        val l = Layout(360f, listOf(Item("merge", 10f, 4f, 200f, 90f), Item("clock", 0f, 50f, 72f, 30f)))
        val shapes = mapOf("merge" to listOf(Part("a", 30f, 8f, 30f, 30f), Part("b", 70f, 8f, 30f, 30f)))
        val b = Importer.fromV2(l, shapes)
        val s = b.node("merge")!!
        assertTrue(s.isShape)
        assertEquals(70f, s.w, 0.05f)
        assertEquals(30f, s.h, 0.05f)
        assertEquals(10f, s.x, 0.05f)
        assertTrue(!b.node("clock")!!.isShape)
    }

    @Test fun backToV2KeepsBoxesAndGap() {
        val b = Board(300f, listOf(Node("a", 1f, 2f, 3f, 4f, false)), 12f)
        val l = Importer.toV2(b)
        assertEquals(12f, l.messageGap, 0.05f)
        assertEquals("a", l.items[0].key)
        assertEquals(false, l.items[0].visible)
    }
}

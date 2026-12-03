package com.example.notiftiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PartCommandTest {
    @Test
    fun splitsTwoRequestsAndFillsIn_its() {
        val c = PartCommand.clauses("change the pic shortcut to an emoji and remove its shape background")
        assertEquals(2, c.size)
        assertEquals("remove the pic shortcut shape background", c[1])
    }

    @Test
    fun mergeSentenceIsNotSplit() {
        assertEquals(1, PartCommand.clauses("merge the clock and weather").size)
        assertEquals(1, PartCommand.clauses("make mic and pencil and notes bigger").size)
    }

    @Test
    fun partAndNothingElseAsksWhatToChange() {
        val r = PartCommand.askProperty("change the pic shortcut")
        assertNotNull(r)
        assertEquals("What do you want to change about the pic shortcut?", r!!.message)
        assertNull(PartCommand.askProperty("change the date format"))
        assertNull(PartCommand.askProperty("change the pic shortcut to an emoji"))
    }
}

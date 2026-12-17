package com.example.notiftiles.v2

import org.junit.Assert.assertEquals
import org.junit.Test

class NamesTest {
    @Test fun readableNames() {
        assertEquals("Contact 1", Names.of("d0", false))
        assertEquals("Group 2", Names.of("merge2", false))
        assertEquals("الساعة", Names.of("clock", true))
        assertEquals("Redo", Names.of("redo", false))
        assertEquals("استخدام", Names.of("use", true))
        assertEquals("other", Names.of("other", false))
    }
}

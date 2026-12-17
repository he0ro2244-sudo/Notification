package com.example.notiftiles.v2

import org.junit.Assert.assertEquals
import org.junit.Test

class VisibilityTest {
    @Test fun usesTheRightSwitch() {
        val show = { k: String -> k != "dial" }
        val item = { k: String -> k != "w_mic" }
        assertEquals(false, Visibility.isVisible("mic", show, item))
        assertEquals(false, Visibility.isVisible("d0", show, item))
        assertEquals(true, Visibility.isVisible("clock", show, item))
    }
}

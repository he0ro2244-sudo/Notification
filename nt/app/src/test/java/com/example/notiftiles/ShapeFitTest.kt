package com.example.notiftiles

import org.junit.Assert.assertTrue
import org.junit.Test

class ShapeFitTest {
    @Test
    fun everyShapeLeavesRoomForText() {
        for (n in 0..7) {
            val i = ShapeFit.inset(n)
            assertTrue(i.x > 0f && i.x < 0.5f)
            assertTrue(i.y > 0f && i.y < 0.5f)
        }
    }

    @Test
    fun hexagonAndDiamondNeedMoreThanSquare() {
        assertTrue(ShapeFit.inset(6).x > ShapeFit.inset(2).x)
        assertTrue(ShapeFit.inset(5).x > ShapeFit.inset(2).x)
    }

    @Test
    fun badDatePatternDoesNotCrash() {
        assertTrue(ShapeFit.dateText("EEE\nd MMM").isNotEmpty())
        assertTrue(ShapeFit.dateText("qqq{").isNotEmpty())
    }
}

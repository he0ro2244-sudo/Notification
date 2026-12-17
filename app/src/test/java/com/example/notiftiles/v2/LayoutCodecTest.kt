package com.example.notiftiles.v2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LayoutCodecTest {
    @Test fun roundTripsLayout() {
        val layout = Layout(
            320f,
            listOf(
                Item("clock", 1f, 2f, 100f, 50f),
                Item("music", 20f, 70f, 200f, 60f, visible = false),
            ),
            messageGap = 12f,
        )
        assertEquals(layout, LayoutCodec.decode(LayoutCodec.encode(layout)))
    }

    @Test fun badTextIsNull() {
        assertNull(LayoutCodec.decode("not-a-layout"))
        assertNull(LayoutCodec.decode(""))
    }
}

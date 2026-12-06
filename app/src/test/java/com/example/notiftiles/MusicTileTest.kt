package com.example.notiftiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTileTest {
    @Test fun widerMusicTileChangesTheWidth() {
        val words = listOf("make", "the", "music", "tile", "wider")
        val out = ItemCommand.parse(words, words, "music", null) { 100 }
        assertTrue(out is ItemCommand.Outcome.Set)
        val set = out as ItemCommand.Outcome.Set
        assertEquals(ItemCommand.Kind.WIDTH, set.changes.first().first)
        assertTrue(set.changes.first().second > 100)
    }
}

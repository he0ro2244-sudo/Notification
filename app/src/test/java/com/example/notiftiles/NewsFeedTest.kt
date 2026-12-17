package com.example.notiftiles

import org.junit.Assert.assertEquals
import org.junit.Test

class NewsFeedTest {
    private val rss = """<?xml version="1.0"?>
        <rss version="2.0"><channel><title>Test News</title>
        <item><title>First</title><link>https://a.example/1</link><pubDate>Mon, 01 Jan 2026 10:00:00 GMT</pubDate></item>
        <item><title>Second</title><link>https://a.example/2</link></item>
        </channel></rss>"""

    @Test
    fun parsesRss() {
        val items = NewsFeed.parse(rss, "fallback")
        assertEquals(2, items.size)
        assertEquals("First", items[0].title)
        assertEquals("https://a.example/1", items[0].link)
        assertEquals("Test News", items[0].source)
        assertEquals("", items[1].date)
    }

    @Test
    fun parsesAtom() {
        val atom = """<feed><title>Atom Feed</title><entry><title>Hello</title><link href="https://b.example/x"/><updated>2026-01-02</updated></entry></feed>"""
        val items = NewsFeed.parse(atom, "fallback")
        assertEquals(1, items.size)
        assertEquals("https://b.example/x", items[0].link)
        assertEquals("2026-01-02", items[0].date)
    }
}

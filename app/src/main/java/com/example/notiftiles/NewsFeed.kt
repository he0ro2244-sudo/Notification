package com.example.notiftiles

import android.content.Context
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.File
import java.io.IOException
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory

/** Free news from RSS or Atom web feeds. No accounts. Sources are web addresses the person chooses. */
object NewsFeed {
    const val DEFAULT_SOURCES = "https://feeds.bbci.co.uk/news/rss.xml\nhttps://www.theverge.com/rss/index.xml"
    private const val PREFS = "nt"
    private const val KEY_SOURCES = "news_sources"
    private const val CACHE = "news_cache.txt"

    data class Item(val title: String, val link: String, val date: String, val source: String)

    class Result(val items: List<Item>, val errors: List<String>)

    fun sources(c: Context): List<String> {
        val raw = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SOURCES, DEFAULT_SOURCES) ?: DEFAULT_SOURCES
        return raw.lines().map { it.trim() }.filter { it.startsWith("http") }
    }

    fun saveSources(c: Context, urls: List<String>) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SOURCES, urls.joinToString("\n")).apply()
    }

    /** Reads RSS 2.0 (item) or Atom (entry) text. [fallbackSource] names the feed when it has no title. */
    fun parse(xml: String, fallbackSource: String): List<Item> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val root = doc.documentElement
        val source = firstText(root, "title").ifEmpty { fallbackSource }
        val rssItems = root.getElementsByTagName("item")
        val entries = if (rssItems.length > 0) rssItems else root.getElementsByTagName("entry")
        val out = ArrayList<Item>()
        for (i in 0 until entries.length) {
            val e = entries.item(i) as Element
            val title = firstText(e, "title")
            val link = firstText(e, "link").ifEmpty { atomLink(e) }
            val date = firstText(e, "pubDate").ifEmpty { firstText(e, "updated") }
            if (title.isNotEmpty()) out.add(Item(title, link, date, source))
        }
        return out
    }

    private fun firstText(e: Element, tag: String): String {
        val n = e.getElementsByTagName(tag)
        return if (n.length == 0) "" else n.item(0).textContent?.trim().orEmpty()
    }

    private fun atomLink(e: Element): String {
        val n = e.getElementsByTagName("link")
        for (i in 0 until n.length) {
            val h = (n.item(i) as Element).getAttribute("href")
            if (h.isNotEmpty()) return h
        }
        return ""
    }

    fun fetch(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("User-Agent", "NotifTiles")
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText().take(2_000_000) }
        } finally {
            conn.disconnect()
        }
    }

    /** Fetches every source. If none works, the saved news is shown instead. */
    fun refreshAll(c: Context): Result {
        val items = ArrayList<Item>()
        val errors = ArrayList<String>()
        for (url in sources(c)) {
            try {
                items.addAll(parse(fetch(url), URL(url).host ?: url))
            } catch (e: Exception) {
                errors.add("$url: ${e.message ?: "failed"}")
            }
        }
        if (items.isNotEmpty()) writeCache(c, items)
        return Result(if (items.isNotEmpty()) items else cached(c), errors)
    }

    private fun esc(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    private fun writeCache(c: Context, items: List<Item>) {
        try {
            File(c.filesDir, CACHE).writeText(items.joinToString("\n") { item ->
                listOf(item.title, item.link, item.date, item.source).joinToString("\t") { esc(it) }
            })
        } catch (e: Exception) {
            // The cache is only a convenience; the page still works without it
        }
    }

    fun cached(c: Context): List<Item> = try {
        val f = File(c.filesDir, CACHE)
        if (!f.exists()) emptyList() else f.readLines().mapNotNull { line ->
            val p = line.split("\t")
            if (p.size >= 4) Item(p[0], p[1], p[2], p[3]) else null
        }
    } catch (e: Exception) {
        emptyList()
    }
}

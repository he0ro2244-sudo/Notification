package com.example.notiftiles

import android.content.Context
import java.io.File

/**
 * Keeps the last sentences the helper could not understand, on this phone only (app private storage, never sent anywhere).
 * Read them from Settings > Helper > help > "Sentences it missed". They show which words people really use.
 */
object HelperLog {
    private const val NAME = "helper_misses.txt"
    private const val MAX = 200

    fun add(c: Context, sentence: String) {
        try {
            val f = File(c.filesDir, NAME)
            val lines = if (f.exists()) lines(f.readText()) else emptyList()
            f.writeText(format(lines, sentence))
        } catch (e: Exception) {
            // Logging must never stop the helper from answering
        }
    }

    /** Pure read path: the same rules as the file, callable from JUnit without a phone. */
    fun lines(raw: String): List<String> =
        raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList().takeLast(MAX)

    /** Pure write path: a missed sentence is appended, newest last, and the list never grows past [MAX]. */
    fun format(lines: List<String>, sentence: String = ""): String {
        val clean = sentence.trim().replace("\n", " ").replace("\r", " ")
        val all = (lines + clean).filter { it.isNotEmpty() }.takeLast(MAX)
        return if (all.isEmpty()) "" else all.joinToString("\n") + "\n"
    }

    fun recent(c: Context, n: Int = 30): List<String> = try {
        val f = File(c.filesDir, NAME)
        if (f.exists()) lines(f.readText()).takeLast(n) else emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    fun clear(c: Context) {
        try { File(c.filesDir, NAME).delete() } catch (e: Exception) { }
    }
}

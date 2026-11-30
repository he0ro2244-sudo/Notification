package com.example.notiftiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Runs the computer-checkable rows of tests/helper/sentences.tsv through the same pure
 * decision seam the Android helper uses. No phone, no network, no model download.
 */
class HelperSentenceTest {
    private data class Row(val line: Int, val sentence: String, val expected: String)

    private val checklist: File = run {
        val fromParent = File("../tests/helper/sentences.tsv")
        if (fromParent.isFile) fromParent else File("tests/helper/sentences.tsv")
    }

    /** A small, fixed phone state so page and shortcut rows are checked without Android or a launcher query. */
    private val deviceState = ModelExec.State(
        pages = listOf(CPage("Work", listOf("com.google.android.gm"), emptyList())),
        launcherApps = mapOf("whatsapp" to "com.whatsapp"),
        scrollMode = 2
    )

    private fun rows(): List<Row> {
        assertTrue("Missing helper checklist: ${checklist.absolutePath}", checklist.isFile)
        return checklist.readLines().mapIndexed { i, line ->
            val n = i + 1
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@mapIndexed null
            val cols = line.split('\t')
            assertEquals("Line $n must have exactly two tab-separated columns", 2, cols.size)
            Row(n, cols[0].trim(), cols[1].trim())
        }.filterNotNull()
    }

    @Test fun checklistIsTwoColumnsAndNotEmpty() {
        val list = rows()
        assertTrue(list.isNotEmpty())
        assertTrue(list.any { it.expected.startsWith("PLAN:") })
        assertTrue(list.any { it.expected.startsWith("REJECT") })
    }

    @Test fun planRowsMatchThePureDecision() {
        rows().filter { it.expected.startsWith("PLAN:") }.forEach { row ->
            val expected = row.expected.removePrefix("PLAN:").substringBefore("(").trim()
            assertEquals("Line ${row.line}: ${row.sentence}", expected,
                ModelExec.decide(row.sentence, deviceState)?.signature)
        }
    }

    @Test fun prefixRowsMatchTheRealPreferenceKey() {
        rows().filter { it.expected.startsWith("PLAN_PREFIX:") }.forEach { row ->
            val expected = row.expected.removePrefix("PLAN_PREFIX:").substringBefore("(").trim()
            val signature = ModelExec.decide(row.sentence, deviceState)?.signature
            assertNotNull("Line ${row.line}: ${row.sentence}", signature)
            assertTrue("Line ${row.line}: $signature", signature!!.startsWith(expected))
        }
    }

    @Test fun rejectRowsAreNotClaimedByThePureSeam() {
        rows().filter { it.expected.startsWith("REJECT") }.forEach { row ->
            assertNull("Line ${row.line}: ${row.sentence}", ModelExec.decide(row.sentence, deviceState))
        }
    }

    @Test fun aMissedSentenceIsLoggedAndCanBecomeANewRow() {
        val missed = rows().first { it.expected.startsWith("Not understood") }.sentence
        val logged = HelperLog.lines(HelperLog.format(emptyList(), missed))
        assertTrue(logged.contains(missed))
        // The same sentence is already in the checklist source, so the correction can be added as a row.
        assertTrue(checklist.readText().contains(missed))
    }
}

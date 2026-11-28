package com.example.notiftiles

import org.junit.Assert.assertTrue
import org.junit.Test

class RequestPromptTest {
    @Test fun saysWhatWasAskedAndWhatToDo() {
        val p = RequestPrompt.build("make the note button   glow", listOf("Text size", "Accent colour"), "1.1.105")
        assertTrue(p.contains("\"make the note button glow\""))
        assertTrue(p.contains("version 1.1.105"))
        assertTrue(p.contains("Text size; Accent colour"))
        assertTrue(p.contains("SettingsActivity.kt") && p.contains("Prefs.kt") && p.contains("gen_settings.py"))
    }

    @Test fun worksWithoutNeighboursOrVersion() {
        val p = RequestPrompt.build("x", emptyList(), "")
        assertTrue(!p.contains("closest settings"))
        assertTrue(!p.contains("(version "))
    }
}

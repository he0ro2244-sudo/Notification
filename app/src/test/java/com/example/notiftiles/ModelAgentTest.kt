package com.example.notiftiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAgentTest {
    private val ids = setOf("widgetBg", "panelBg", "micSize")
    private val resolve: (String) -> String? = { t -> ids.firstOrNull { it.equals(t, ignoreCase = true) } }

    @Test fun setLineIsParsed() {
        val a = ModelAgent.parse("SET widgetBg red", resolve)
        assertEquals(1, a.size)
        val s = a[0] as ModelAgent.Action.Set
        assertEquals("widgetBg", s.id)
        assertEquals("red", s.value)
    }

    @Test fun idsAreCheckedAndCaseDoesNotMatter() {
        assertTrue(ModelAgent.parse("SET nothing red", resolve).isEmpty())
        assertEquals("panelBg", (ModelAgent.parse("set PANELBG blue", resolve)[0] as ModelAgent.Action.Set).id)
    }

    @Test fun askNeedsTwoRealIds() {
        val a = ModelAgent.parse("ASK widgetBg,panelBg red", resolve)
        assertEquals(1, a.size)
        assertEquals(listOf("widgetBg", "panelBg"), (a[0] as ModelAgent.Action.Ask).ids)
        assertTrue(ModelAgent.parse("ASK widgetBg,nothing red", resolve).isEmpty())
    }

    @Test fun doSentenceGoesToTheRules() {
        val a = ModelAgent.parse("DO merge the mic and pencil horizontally in the top row.", resolve)
        assertEquals("merge the mic and pencil horizontally in the top row", (a[0] as ModelAgent.Action.Do).sentence)
    }

    @Test fun noneBlockedAndMixes() {
        assertTrue(ModelAgent.parse("NONE", resolve).isEmpty())
        assertTrue(ModelAgent.parse(null, resolve).isEmpty())
        assertTrue(ModelAgent.parse("DO reset everything", resolve).isEmpty())
        // SET lines together are kept; a DO next to them is dropped
        assertEquals(2, ModelAgent.parse("SET widgetBg red\nSET micSize 50", resolve).size)
        val mixed = ModelAgent.parse("SET widgetBg red\nDO make the clock bigger", resolve)
        assertEquals(1, mixed.size)
        assertTrue(mixed[0] is ModelAgent.Action.Set)
    }

    @Test fun promptHasTheMenuAndTheSentence() {
        val p = ModelAgent.build("widgets background red", listOf(ModelAgent.Line("widgetBg", "Widget background colour", "colour, now auto")), emptyList())
        assertTrue(p.contains("widgetBg: Widget background colour (colour, now auto)"))
        assertTrue(p.trimEnd().endsWith("<|im_start|>assistant"))
        assertTrue(p.contains("widgets background red"))
    }

    @Test fun mergeLineIsParsedIntoParts() {
        val a = ModelAgent.parse("MERGE mic,pencil,notes,pic horizontal top", resolve)
        val m = a[0] as ModelAgent.Action.Merge
        assertEquals(listOf("mic", "pencil", "notes", "pic"), m.parts)
        assertEquals(true, m.horiz)
        assertEquals("top", m.row)
        val v = ModelAgent.parse("MERGE gear, shortcut 2 vertical inbox", resolve)[0] as ModelAgent.Action.Merge
        assertEquals(listOf("gear", "shortcut2"), v.parts)
        assertEquals(false, v.horiz)
        assertEquals("head", v.row)
    }

    @Test fun mergeWithNoRealPartIsNothing() {
        assertTrue(ModelAgent.parse("MERGE the widget horizontally", resolve).isEmpty())
    }

    @Test fun unmergeIsAnAction() {
        assertTrue(ModelAgent.parse("UNMERGE", resolve)[0] is ModelAgent.Action.Unmerge)
    }

    @Test fun animationAndPictureActionsAreParsedAndChecked() {
        val anim = ModelAgent.parse("ANIM mic pulse", resolve)[0] as ModelAgent.Action.Anim
        assertEquals("mic", anim.part)
        assertEquals("pulse", anim.style)
        assertTrue(ModelAgent.parse("PICK_PHOTO pin", resolve)[0] is ModelAgent.Action.PickPhoto)
        // A bad part, a bad style and a bad target are all rejected before any write is planned.
        assertTrue(ModelAgent.parse("ANIM unicorn spin", resolve).isEmpty())
        assertTrue(ModelAgent.parse("ANIM mic flying", resolve).isEmpty())
        assertTrue(ModelAgent.parse("PICK_PHOTO unicorn", resolve).isEmpty())
        assertTrue(ModelAgent.parse("ANIM mic delete", resolve).isEmpty())
    }

    @Test fun pageActionsAreParsedAndChecked() {
        val add = ModelAgent.parse("PAGE_SHORTCUT Work|WhatsApp", resolve)[0] as ModelAgent.Action.PageShortcut
        assertEquals("Work", add.page)
        assertEquals("WhatsApp", add.app)
        assertTrue(ModelAgent.parse("OPEN_PAGE Work", resolve)[0] is ModelAgent.Action.OpenPage)
        assertTrue(ModelAgent.parse("SHORTCUT 2 pic", resolve)[0] is ModelAgent.Action.Shortcut)
        assertTrue(ModelAgent.parse("PAGE_SHORTCUT |WhatsApp", resolve).isEmpty())
        assertTrue(ModelAgent.parse("PAGE_SHORTCUT Work|", resolve).isEmpty())
        assertTrue(ModelAgent.parse("PAGE_SHORTCUT Work|delete WhatsApp", resolve).isEmpty())
        assertTrue(ModelAgent.parse("OPEN_PAGE reset", resolve).isEmpty())
        assertTrue(ModelAgent.parse("PICK_PHOTO shortcut2", resolve).isEmpty())
    }
}

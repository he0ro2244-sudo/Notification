package com.example.notiftiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The helper's typed actions, checked without Android, a network or a model file.
 * Every answer below is either accepted with its real preference writes, or rejected
 * before a single setting could be touched.
 */
class ModelExecTest {
    private val resolve: (String) -> String? = { t ->
        HelperSettings.ENTRIES.firstOrNull { it.id.equals(t.trim(), ignoreCase = true) }?.id
    }

    private fun one(answer: String): ModelAgent.Action? = ModelAgent.parse(answer, resolve).firstOrNull()

    @Test fun knownMergeBugIsAMergeAndNeverABackgroundQuestion() {
        val a = one("MERGE mic,pencil,notes,pic horizontal") as? ModelAgent.Action.Merge
        assertNotNull(a)
        assertTrue(ModelExec.valid(a!!))
        val plan = ModelExec.plan(a)!!
        assertEquals("MERGE mic,pencil,notes,pic horizontal", plan.signature)
        val extras = plan.writes.first { it.key == "lay_merge_extra" }.value
        assertTrue(extras.contains("w_mic"))
        assertTrue(extras.contains("w_edit"))
        assertTrue(extras.contains("w_note"))
        assertFalse(plan.message.contains("background", ignoreCase = true))

        val decided = ModelExec.decide("make mic and pencil and notes and pic one merged widget horizontally")
        assertEquals("MERGE mic,pencil,notes,pic horizontal", decided?.signature)
        assertNull(ModelExec.decide("change the pic background"))
    }

    @Test fun everyTypedModelAnswerBecomesACheckedPlan() {
        val expected = listOf(
            "MOVE clock TO 40,72" to "MOVE clock TO 40,72",
            "LAYOUT ROW mic inbox" to "LAYOUT ROW mic head",
            "LAYOUT VISIBLE weather off" to "LAYOUT VISIBLE weather off",
            "LAYOUT FREE on" to "LAYOUT FREE on",
            "LAYOUT GAP merge 8" to "LAYOUT GAP merge 8",
            "LAYOUT DIRECTION vertical" to "LAYOUT DIRECTION vertical",
            "LAYOUT MERGEROW top" to "LAYOUT MERGEROW top",
            "SHORTCUT 2 pic" to "SHORTCUT 2 pic",
            "SHORTCUT 2 emoji 🌙" to "SHORTCUT 2 emoji 🌙",
            "SHORTCUT 3 name Work" to "SHORTCUT 3 name Work",
            "SIZE mic 130" to "SIZE mic 130",
            "ADD_NOTE buy milk" to "ADD_NOTE buy milk",
            "THEME day Light" to "THEME day Light",
            "THEME night Midnight" to "THEME night Midnight",
            "ANIM mic pulse" to "ANIM mic pulse",
            "ANIM gear off" to "ANIM gear off",
            "PICK_PHOTO pin" to "PICK_PHOTO pin",
            "UNMERGE" to "UNMERGE"
        )
        for ((answer, signature) in expected) {
            val a = one(answer)
            assertNotNull("Not parsed: $answer", a)
            assertTrue("Not valid: $answer", ModelExec.valid(a!!))
            assertEquals(answer, signature, ModelExec.plan(a)?.signature)
        }
    }

    @Test fun wrongAnswersAndDestructiveWordsChangeNothing() {
        assertNull(one("MERGE clock,banana"))
        assertNull(one("SHORTCUT 9 pic"))
        assertNull(one("THEME day Unicorn"))
        assertNull(one("MOVE clock TO -5,10"))
        assertNull(one("LAYOUT GAP merge 99"))
        assertNull(one("SIZE mic 400"))
        assertNull(one("SET nothing red"))
        assertTrue(ModelAgent.parse("please reset the widget", resolve).isEmpty())
        assertTrue(ModelAgent.parse("MERGE mic,pencil and erase notes", resolve).isEmpty())
        assertTrue(ModelAgent.parse("DO confirm everything", resolve).isEmpty())
        assertTrue(ModelExec.blocked("do not confirm the reset"))
    }

    @Test fun previewsNameTheRealPreferenceKeysAndValues() {
        assertTrue(ModelExec.preview(ModelAgent.Action.Layout("gap", "merge", "8"))!!.writes
            .any { it.key == "lay_merge_gap" && it.value == "8" })
        assertTrue(ModelExec.preview(ModelAgent.Action.Move("clock", 40, 72))!!.writes
            .any { it.key == "free_pos" && it.value.contains("clock=40.0,72.0") })
        val emoji = ModelExec.preview(ModelAgent.Action.Shortcut(2, "emoji", "🌙"))!!.writes
        assertTrue(emoji.any { it.key == "look_emoji_qpic1" && it.value == "🌙" })
        assertTrue(emoji.any { it.key == "quick_nobg_1" && it.value == "true" })
        assertTrue(emoji.any { it.key == "quick_noname_1" && it.value == "true" })
        val theme = ModelExec.preview(ModelAgent.Action.Theme("day", "Light"))!!.writes
        assertTrue(theme.any { it.key == "look_auto_day" && it.value == "6" })
        assertTrue(theme.any { it.key == "look_auto" && it.value == "true" })
        assertTrue(ModelExec.preview(ModelAgent.Action.Size("mic", 130))!!.writes
            .any { it.key == "lay_iscale_w_mic" && it.value == "130" })
        assertTrue(ModelExec.preview(ModelAgent.Action.AddNote("buy milk"))!!.writes
            .any { it.key == "notes" && it.value.contains("buy milk") })
        assertTrue(ModelExec.preview(ModelAgent.Action.Set("fontScale", "160"))!!.writes
            .any { it.key == "look_fscale" && it.value == "160" })
        assertTrue(ModelExec.preview(ModelAgent.Action.Layout("visible", "weather", "off"))!!.writes
            .any { it.key == "lay_show_weather" && it.value == "false" })
    }

    @Test fun lightDarkAllShapesFontScaleAndFreeLayoutAreDecided() {
        assertEquals("THEME day Light", ModelExec.decide("use the Light theme by day")?.signature)
        assertEquals("THEME night Midnight", ModelExec.decide("use the Midnight theme at night")?.signature)
        Look.SHAPES.forEachIndexed { index, shape ->
            assertEquals("SET auto.shape $index", ModelExec.decide("shape ${shape.second.lowercase()}")?.signature)
        }
        for (n in listOf(70, 80, 90, 100, 110, 120, 130, 140, 150, 160)) {
            assertEquals("SET fontScale $n", ModelExec.decide("text size $n")?.signature)
        }
        assertEquals("SET fontScale 160", ModelExec.decide("text size 200")?.signature)
        assertEquals("LAYOUT FREE on", ModelExec.decide("turn free layout on")?.signature)
        assertEquals("LAYOUT FREE off", ModelExec.decide("turn free layout off")?.signature)
    }

    @Test fun circleColourCanBeSetAndUnset() {
        val set = ModelExec.decide("make the circle color red")
        assertEquals("look_circle", set?.writes?.firstOrNull()?.key)
        assertTrue(set!!.writes.first().value.toInt() != 0)
        val unset = ModelExec.decide("make the circle color automatic")
        assertEquals("look_circle", unset?.writes?.firstOrNull()?.key)
        assertEquals("0", unset?.writes?.firstOrNull()?.value)
    }

    @Test fun arabicRightToLeftShortcutsUseTheSamePureDecision() {
        assertEquals("SHORTCUT 2 pic", ModelExec.decide("اجعل الاختصار ٢ صورة")?.signature)
        assertEquals("SHORTCUT 2 emoji 🌙", ModelExec.decide("استخدم 🌙 للاختصار 2")?.signature)
    }

    @Test fun allDestructiveWordsAreBlockedEvenInsideASentence() {
        for (word in listOf("confirm", "reset", "delete", "erase", "forget", "wipe", "logout", "import", "export", "restore")) {
            val sentence = "please $word the widget"
            assertTrue(word, ModelExec.blocked(sentence))
            assertTrue(word, ModelAgent.parse("DO $sentence", resolve).isEmpty())
            assertNull(word, ModelExec.decide(sentence))
        }
    }

    @Test fun promptTeachesTypedActionsAndFiltersBadCorrections() {
        val prompt = ModelAgent.build("move the clock", emptyList(),
            listOf("make it bigger" to "DO reset everything"))
        assertTrue(prompt.contains("MOVE part TO x,y"))
        assertTrue(prompt.contains("SHORTCUT slot pic"))
        assertTrue(prompt.contains("MERGE mic,pencil,notes,pic horizontal"))
        // A learned correction that says "reset" is replaced with NONE before it reaches the model.
        assertTrue(prompt.contains("assistant\nNONE"))
    }

    @Test fun androidRulePathAndJUnitShareTheSameCheckedPlan() {
        for (sentence in listOf("hide the weather", "turn free layout on", "move the clock to 40,72")) {
            val action = ModelExec.decideAction(sentence)
            assertNotNull("No typed action for $sentence", action)
            assertEquals("Plans differ for $sentence", ModelExec.decide(sentence), ModelExec.plan(action!!))
        }
    }

    @Test fun uiActionsAskForThePickerOrClearTheSentence() {
        val pic = ModelExec.plan(ModelAgent.Action.Shortcut(2, "pic", ""))!!
        assertEquals(ModelExec.Ui.OpenSlot("shortcutpic:1"), pic.ui)
        assertEquals("quick_on", pic.writes.first().key)
        assertEquals("true", pic.writes.first().value)
        val emoji = ModelExec.plan(ModelAgent.Action.Shortcut(2, "emoji", "🌙"))!!
        assertEquals(ModelExec.Ui.ClearMessage, emoji.ui)
        val notes = ModelExec.plan(ModelAgent.Action.AddNote("buy milk"))!!
        assertEquals(ModelExec.Ui.ClearMessage, notes.ui)
        val pin = ModelExec.plan(ModelAgent.Action.PickPhoto("pin"))!!
        assertEquals(ModelExec.Ui.OpenSlot("pic:pin"), pin.ui)
    }

    @Test fun animationWritesTheRealStyleKeyAndPicturesOnlyOpenAPicker() {
        val anim = ModelExec.plan(ModelAgent.Action.Anim("mic", "pulse"))!!
        assertEquals("anim_mic", anim.writes.first().key)
        assertEquals("pulse", anim.writes.first().value)
        assertEquals("ANIM mic pulse", anim.signature)
        val off = ModelExec.plan(ModelAgent.Action.Anim("gear", "off"))!!
        assertEquals("off", off.writes.first().value)
        assertEquals("ANIM gear off", off.signature)
        // The picture action writes nothing: the gallery handles the file, so Undo has nothing to reverse yet.
        val photo = ModelExec.plan(ModelAgent.Action.PickPhoto("widget"))!!
        assertTrue(photo.writes.isEmpty())
        assertEquals("PICK_PHOTO widget", photo.signature)
        assertFalse(ModelExec.valid(ModelAgent.Action.Anim("unicorn", "spin")))
        assertFalse(ModelExec.valid(ModelAgent.Action.Anim("mic", "flying")))
        assertFalse(ModelExec.valid(ModelAgent.Action.PickPhoto("unicorn")))
        assertEquals("ANIM mic pulse", ModelExec.decide("make the mic pulse")?.signature)
        assertEquals("ANIM gear off", ModelExec.decide("turn off the gear animation")?.signature)
        assertEquals("PICK_PHOTO pin", ModelExec.decide("change the Where to? picture")?.signature)
        assertNull(ModelExec.decide("make the mic spin"))
    }

    @Test fun pinnedCirclePicturesClaimTheSlotBeforeBackgroundPictures() {
        assertEquals("SHORTCUT 2 pic", ModelExec.decide("change the picture in shortcut 2")?.signature)
        assertEquals("SHORTCUT 4 pic", ModelExec.decide("replace the photo on shortcut 4")?.signature)
        assertEquals("SHORTCUT 2 pic", ModelExec.decide("الصورة للاختصار ٢")?.signature)
        assertNull(ModelExec.decide("change the background picture in shortcut 2"))
        assertNull(ModelExec.decide("PICK_PHOTO shortcut2"))
    }

    @Test fun pageShortcutsChangeOnlyOnePageAndKeepTheSavedShape() {
        val state = ModelExec.State(
            pages = listOf(
                CPage("Work", listOf("com.google.android.gm"), listOf("com.instagram.android")),
                CPage("Home", emptyList(), emptyList())
            ),
            launcherApps = mapOf("whatsapp" to "com.whatsapp", "gmail" to "com.google.android.gm"),
            scrollMode = 2
        )
        val plan = ModelExec.decide("add shortcut WhatsApp to page Work", state)!!
        assertEquals("PAGE_SHORTCUT Work com.whatsapp", plan.signature)
        assertEquals(1, plan.writes.size)
        assertEquals("pg_custom", plan.writes.first().key)
        val pages = ModelExec.parsePages(plan.writes.first().value)
        assertEquals(2, pages.size)
        assertEquals("Work", pages[0].name)
        assertEquals(listOf("com.google.android.gm"), pages[0].apps)
        assertEquals(listOf("com.instagram.android", "com.whatsapp"), pages[0].shortcuts)
        assertEquals("Home", pages[1].name)
        assertTrue(pages[1].shortcuts.isEmpty())
        assertEquals(plan.writes.first().key, "pg_custom")
        assertEquals("work", (one("PAGE_SHORTCUT work|WhatsApp") as ModelAgent.Action.PageShortcut).page)

        val twice = state.copy(pages = pages)
        val noChange = ModelExec.plan(ModelAgent.Action.PageShortcut("Work", "WhatsApp"), twice)!!
        assertTrue(noChange.writes.isEmpty())
        assertTrue(noChange.message.contains("already"))

        assertNull(ModelExec.plan(ModelAgent.Action.PageShortcut("Nowhere", "WhatsApp"), state))
        assertNull(ModelExec.plan(ModelAgent.Action.PageShortcut("Work", "Netflix"), state))
        assertNull(ModelExec.plan(ModelAgent.Action.PageShortcut("Work", "delete WhatsApp"), state))
        assertNull(ModelExec.decide("add Gmail to page Work", state)) // the old messages-on-a-page rule is untouched
    }

    @Test fun openPageOpensTheExistingPickerWithoutWritingAnything() {
        val state = ModelExec.State(
            pages = listOf(CPage("Work", emptyList(), emptyList())), scrollMode = 2
        )
        val plan = ModelExec.decide("put shortcut 1 on page Work", state)!!
        assertEquals("OPEN_PAGE Work", plan.signature)
        assertTrue(plan.writes.isEmpty())
        assertEquals(ModelExec.Ui.OpenPages("Work"), plan.ui)
        val off = ModelExec.plan(ModelAgent.Action.OpenPage("Work"), state.copy(scrollMode = 0))!!
        assertTrue(off.writes.isEmpty())
        assertEquals(ModelExec.Ui.Search("My pages"), off.ui)
        val missing = ModelExec.plan(ModelAgent.Action.OpenPage("Nowhere"), state)!!
        assertTrue(missing.writes.isEmpty())
        assertEquals(ModelExec.Ui.Search("My pages"), missing.ui)
    }
}

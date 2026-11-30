package com.example.notiftiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Offline checks for the pencil wording that is handled by rules, not by the typed model seam. */
class PencilVoiceRuleTest {

    @Test fun tidyModesKeepTheOldVagueRequest() {
        assertEquals(HelperActions.TidyIntent.ALIGN, HelperActions.tidyIntent("align items in each row"))
        assertEquals(HelperActions.TidyIntent.EVEN, HelperActions.tidyIntent("align and space items evenly"))
        assertEquals(HelperActions.TidyIntent.PACK, HelperActions.tidyIntent("pack items closer"))
        assertEquals(HelperActions.TidyIntent.FIX_ALL, HelperActions.tidyIntent("tidy the spaces between rows"))
        assertEquals(HelperActions.TidyIntent.FIX_ALL, HelperActions.tidyIntent("fix the layout"))
        assertEquals(HelperActions.TidyIntent.PACK, HelperActions.tidyIntent("pack items closer and fix overlaps"))
    }

    @Test fun autoThemeNowDoesNotStealTheDayNightSetting() {
        assertTrue(HelperActions.themeNow("use the Auto theme now"))
        assertTrue(HelperActions.themeNow("Please apply the auto theme now."))
        assertTrue(HelperActions.themeNow("theme Auto now"))
        assertFalse(HelperActions.themeNow("turn auto theme on"))
        assertFalse(HelperActions.themeNow("theme Midnight"))
    }

    @Test fun oldRowsWordingMeansFreeResetButSaysNothingUntilConfirmed() {
        assertTrue(HelperActions.wantsOldRows("back to the old rows layout"))
        assertTrue(HelperActions.wantsOldRows("Take me back to the old rows layout."))
        assertFalse(HelperActions.wantsOldRows("reset everything"))
        assertFalse(HelperActions.wantsOldRows("back to the default look"))

        // The typed seam must leave these three to the pencil rules; they never become write plans here.
        assertNullDecided("align items in each row")
        assertNullDecided("use the Auto theme now")
        assertNullDecided("back to the old rows layout")
    }

    private fun assertNullDecided(sentence: String) {
        org.junit.Assert.assertNull("Typed seam claimed: $sentence", ModelExec.decide(sentence))
    }
}

package com.example.notiftiles

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * On-device checks of the widget the person actually sees. The screenshots are pulled by the
 * emulator job in .github/workflows/build.yml, so a visual regression can be inspected too.
 * No network is used: the model is never started here.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class WidgetRenderTest {
    @get:Rule
    val activity = ActivityScenarioRule(WidgetRenderTestActivity::class.java)

    private val ctx: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private data class Case(
        val name: String,
        val free: Boolean = false,
        val horiz: Boolean = false,
        val row: String = "new",
        val shape: Int = 0,
        val fontScale: Int = 100,
        val circle: Int = 0,
        val gap: Int = 0,
        val rtl: Boolean = false
    )

    private fun cases(): List<Case> {
        val out = ArrayList<Case>()
        for (free in listOf(false, true)) for (horiz in listOf(false, true)) for (row in listOf("new", "top", "head"))
            out.add(Case("layout_${if (free) "free" else "rows"}_${if (horiz) "h" else "v"}_$row", free, horiz, row))
        for (shape in 0..7) out.add(Case("shape_$shape", shape = shape))
        for (scale in listOf(70, 100, 160)) out.add(Case("font_$scale", fontScale = scale, horiz = true))
        out.add(Case("circle_custom", circle = 0xFF336699.toInt(), shape = 5))
        out.add(Case("circle_auto_day"))
        out.add(Case("rtl_arabic", rtl = true, horiz = true, circle = 0xFF6B4E9E.toInt()))
        out.add(Case("tight_gap", gap = 0, horiz = true))
        out.add(Case("wide_gap", gap = 30, horiz = true))
        return out
    }

    private fun seed(c: Case) {
        ctx.getSharedPreferences("nt", Context.MODE_PRIVATE).edit().clear().commit()
        Prefs.setFreeOn(ctx, c.free)
        Prefs.setRows(ctx, listOf("clock", "date", "title", "mic", "note"), listOf("count"))
        Prefs.setMerged(ctx, emptySet())
        Prefs.setShow(ctx, "clock", true)
        Prefs.setShow(ctx, "date", true)
        Prefs.setQuick(ctx, 0, Quick("pic", if (c.rtl) "صورة" else "Pic", "", ""))
        Prefs.setMergeExtra(ctx, listOf("w_mic", "w_edit", "w_note", "q0"))
        Prefs.setShowItem(ctx, "w_mic", true)
        Prefs.setShowItem(ctx, "w_edit", true)
        Prefs.setShowItem(ctx, "w_note", true)
        Prefs.setMerge2Horiz(ctx, c.horiz)
        Prefs.setMerge2Row(ctx, c.row)
        Prefs.setMergeGap(ctx, c.gap)
        Prefs.setShape(ctx, c.shape)
        Prefs.setCircleColor(ctx, c.circle)
        Prefs.setTextColor(ctx, 0)
        Prefs.setFontScale(ctx, c.fontScale)
        Prefs.setItemScale(ctx, "w_mic", 50)
        Prefs.setPartSize(ctx, "note", 50)
    }

    private fun apply(c: Case): View {
        var applied: View? = null
        seed(c)
        activity.scenario.onActivity { a ->
            a.host.layoutDirection = if (c.rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            val rv = TilesWidget.build(a.applicationContext, 77)
            assertTrue("Widget build failed: ${TilesWidget.diag(ctx)}", TilesWidget.diag(ctx).contains("Last widget build: OK"))
            assertTrue("Render checks failed: ${TilesWidget.diag(ctx)}", TilesWidget.diag(ctx).contains("Render checks: OK"))
            val v = rv.apply(a, a.host)
            a.host.removeAllViews()
            a.host.addView(v)
            applied = v
        }
        return applied!!
    }

    private fun screenshot(c: Case) {
        val dir = ctx.getExternalFilesDir("widget-render-tests") ?: return
        dir.mkdirs()
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).waitForIdle()
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).takeScreenshot(File(dir, "${c.name}.png"))
    }

    private fun tint(v: View): Int = v.backgroundTintList?.defaultColor ?: Int.MIN_VALUE

    private fun contrast(background: Int, foreground: Int): Double {
        val a = Color.luminance(background).toDouble()
        val b = Color.luminance(foreground).toDouble()
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    private fun checkShapeAndReadability(v: View, c: Case) {
        val clock = v.findViewById<View>(R.id.wclock) ?: return
        val merge2 = v.findViewById<View>(R.id.wmerge2) ?: return
        val expected = if (c.circle != 0) c.circle else ctx.getColor(R.color.nt_circle)
        assertEquals("${c.name}: second shape tint", tint(clock), tint(merge2))
        assertEquals("${c.name}: tint value", expected, tint(merge2))
        assertEquals("${c.name}: shape form", clock.background?.javaClass, merge2.background?.javaClass)
        if (merge2.background is GradientDrawable) {
            assertEquals("${c.name}: oval form", GradientDrawable.OVAL, (merge2.background as GradientDrawable).shape)
        }
        assertEquals("${c.name}: second shape visible", View.VISIBLE, merge2.visibility)

        val d = ctx.resources.displayMetrics.density
        val minTextPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TilesWidget.MIN_MERGED_TEXT_SP, ctx.resources.displayMetrics)
        for (id in intArrayOf(R.id.wmx_mic, R.id.wmx_edit, R.id.wmx_note, R.id.wmx_q0, R.id.wmx_wpin)) {
            val part = v.findViewById<View>(id) ?: continue
            assertTrue("${c.name}: $id hidden", part.visibility != View.GONE)
            val lp = part.layoutParams
            assertTrue("${c.name}: $id width ${lp.width}px", lp.width >= 12f * d - 1f)
            assertTrue("${c.name}: $id height ${lp.height}px", lp.height >= 12f * d - 1f)
        }
        for (id in intArrayOf(R.id.wmx_title, R.id.wmx_count, R.id.wmx_clear, R.id.wmx_wtext)) {
            val text = v.findViewById<TextView>(id) ?: continue
            assertTrue("${c.name}: $text hidden", text.visibility != View.GONE)
            assertTrue("${c.name}: ${id} is ${text.textSize}px", text.textSize >= minTextPx - 1f)
            val bg = if (id == R.id.wmx_count) tint(text) else tint(merge2)
            assertTrue("${c.name}: ${id} contrast", contrast(bg, text.currentTextColor) >= 2.5)
        }
        val pin = v.findViewById<ImageView>(R.id.wmx_wpin)
        assertTrue("${c.name}: pin drawn", pin != null && (pin.drawable != null || pin.imageAlpha > 0))
    }

    @Test fun mergedShapeMatchesClockAcrossEveryScenario() {
        for (c in cases()) {
            val v = apply(c)
            checkShapeAndReadability(v, c)
            screenshot(c)
        }
    }

    @Test fun sideBySideSpacingAddsRoomInsteadOfSqueezingThePicture() {
        val before = apply(Case("spacing_before", horiz = true, gap = 0))
        val after = apply(Case("spacing_after", horiz = true, gap = 20))
        val beforeIcon = before.findViewById<View>(R.id.wmx_q0)
        val afterIcon = after.findViewById<View>(R.id.wmx_q0)
        val d = ctx.resources.displayMetrics.density
        assertEquals("picture size changed with spacing", beforeIcon.layoutParams.width, afterIcon.layoutParams.width)
        assertTrue("left margin not added", (afterIcon.layoutParams as ViewGroup.MarginLayoutParams).leftMargin >=
            (beforeIcon.layoutParams as ViewGroup.MarginLayoutParams).leftMargin + 18f * d)
        assertTrue("right margin not added", (afterIcon.layoutParams as ViewGroup.MarginLayoutParams).rightMargin >=
            (beforeIcon.layoutParams as ViewGroup.MarginLayoutParams).rightMargin + 18f * d)
        val b = before.findViewById<View>(R.id.wmerge2)
        val a = after.findViewById<View>(R.id.wmerge2)
        b.measure(View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        a.measure(View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        assertTrue("shape did not grow", a.measuredWidth >= b.measuredWidth)
        assertFalse("negative padding", a.paddingStart < 0 || a.paddingEnd < 0)
    }
}

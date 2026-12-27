package com.example.notiftiles

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.example.notiftiles.v2.Item
import com.example.notiftiles.v2.LayoutStore
import com.example.notiftiles.v2.PrefsBridge

/**
 * alpha204: one button that spaces the two rows evenly. It measures what is really drawn, so nothing is guessed.
 * It runs only when pressed, changes no size, keeps room for the count and the bell, and can be undone.
 */
object Spacer {
    private const val BACKUP = "nt_spacer"
    private val TOP = listOf("clock", "weather", "date", "maps", "refresh")

    /** Left edge, right edge and vertical middle (dp) of what is visible, measured from the item view's own corner. */
    private class Ink(val l: Float, val r: Float, val mid: Float)

    private fun ink(v: View, d: Float): Ink? {
        var l = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        fun add(a: Float, c: Float, e: Float, f: Float) {
            l = minOf(l, a); r = maxOf(r, c); t = minOf(t, e); b = maxOf(b, f)
        }
        fun walk(x: View, left: Float, top: Float) {
            if (x.visibility != View.VISIBLE || x.alpha == 0f) return
            if (x is ViewGroup) {
                for (i in 0 until x.childCount) {
                    val ch = x.getChildAt(i)
                    walk(ch, left + ch.left, top + ch.top)
                }
            } else if (x is TextView) {
                val lay = x.layout ?: return
                for (n in 0 until lay.lineCount) {
                    if (lay.getLineWidth(n) <= 0f) continue
                    add(left + x.totalPaddingLeft + lay.getLineLeft(n), left + x.totalPaddingLeft + lay.getLineRight(n),
                        top + x.totalPaddingTop + lay.getLineTop(n), top + x.totalPaddingTop + lay.getLineBottom(n))
                }
            } else if (x is ImageView && x.drawable != null) {
                add(left, left + x.width, top, top + x.height)
            }
        }
        walk(v, 0f, 0f)
        return if (r <= l) null else Ink(l / d, r / d, (t + b) / 2f / d)
    }

    fun space(c: Context): String {
        if (!Prefs.freeOn(c)) return "This works only with free layout on."
        val mgr = AppWidgetManager.getInstance(c)
        val id = mgr.getAppWidgetIds(ComponentName(c, TilesWidget::class.java)).firstOrNull() ?: return "No widget on the home screen."
        val d = c.resources.displayMetrics.density
        val wide = Prefs.widgetRealW(c).takeIf { it > 0f } ?: (c.resources.displayMetrics.widthPixels / d)
        val before = PrefsBridge.load(c)
        val scale = Prefs.freeScaleFor(c, wide)
        val edge = PrefsBridge.edgeDp(c)

        val root = TilesWidget.build(c, id).apply(c.applicationContext, FrameLayout(c.applicationContext))
        root.measure(View.MeasureSpec.makeMeasureSpec((wide * d).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((1000 * d).toInt(), View.MeasureSpec.EXACTLY))
        root.layout(0, 0, (wide * d).toInt(), (1000 * d).toInt())
        val drawn = HashMap<String, Ink>()
        for ((key, viewId) in TilesWidget.FREE_VIEW) {
            val v = root.findViewById<View>(viewId) ?: continue
            if (v.visibility != View.VISIBLE) continue
            ink(v, d)?.let { drawn[key] = it }
        }

        var layout = before
        fun itemOf(k: String): Item = layout.item(k) ?: PrefsBridge.defaultSize(c, k).let { Item(k, 0f, 0f, it.first, it.second, true) }
        val music = before.item("music")?.takeIf { it.visible }
        val skip = TOP + listOf("music", "count", "bell", "updated")
        val second = drawn.keys.filter { k -> k !in skip && (music == null || itemOf(k).y < music.y) }
            .sortedWith(compareBy<String> { if (it == "d0") 0 else 1 }.thenBy { itemOf(it).x })
        val top = TOP.filter { it in drawn }

        // The count and the bell keep their room at the right, also while they are hidden
        val block = 84f + edge
        fun plan(keys: List<String>, room: Float): Map<String, Float>? {
            if (keys.isEmpty()) return emptyMap()
            val used = keys.sumOf { (drawn.getValue(it).r - drawn.getValue(it).l).toDouble() }.toFloat()
            val gap = if (keys.size > 1) (room - 16f - used) / (keys.size - 1) else 0f
            if (gap < 4f && keys.size > 1) return null
            var x = 8f
            val out = HashMap<String, Float>()
            for (k in keys) {
                out[k] = x
                x += drawn.getValue(k).r - drawn.getValue(k).l + gap
            }
            return out
        }
        val topPlan = plan(top, wide - block) ?: return "The top row does not fit. Nothing was changed."
        val secondPlan = plan(second, wide) ?: return "The second row does not fit. Nothing was changed."

        fun middle(keys: List<String>): Float? =
            keys.map { itemOf(it).y + drawn.getValue(it).mid }.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
        fun put(k: String, left: Float, mid: Float?) {
            val old = itemOf(k)
            val ik = drawn.getValue(k)
            val shift = TilesWidget.nudgeOf(c, k)
            val x = (left - ik.l - shift.first - edge) / scale
            val y = if (mid == null) old.y else maxOf(0f, mid - ik.mid)
            val moved = old.copy(x = x, y = y, visible = true)
            layout = if (layout.item(k) == null) layout.copy(items = layout.items + moved) else layout.replacing(k, moved)
        }
        val topMid = middle(top.filter { it != "weather" })
        val secondMid = middle(second.filter { it.startsWith("d") || it.startsWith("q") })
        for (k in top) put(k, topPlan.getValue(k), topMid)
        for (k in second) put(k, secondPlan.getValue(k), secondMid)
        for ((k, at) in listOf("count" to wide - 85f - edge, "bell" to wide - 45f - edge)) {
            val old = itemOf(k)
            val moved = old.copy(x = at / scale, y = topMid?.let { maxOf(0f, it - 13f) } ?: old.y, visible = true)
            layout = if (layout.item(k) == null) layout.copy(items = layout.items + moved) else layout.replacing(k, moved)
        }

        c.getSharedPreferences(BACKUP, Context.MODE_PRIVATE).edit()
            .putString("layout", com.example.notiftiles.v2.LayoutCodec.encode(before))
            .putInt("gap", Prefs.bellGap(c)).apply()
        Prefs.setBellGap(c, 8)
        LayoutStore.save(c, layout)
        TilesWidget.rebuildAll(c.applicationContext)
        return "Rows spaced."
    }

    fun undo(c: Context): String {
        val p = c.getSharedPreferences(BACKUP, Context.MODE_PRIVATE)
        val old = p.getString("layout", null) ?: return "Nothing to undo."
        c.getSharedPreferences("v2_layout", Context.MODE_PRIVATE).edit().putString("layout", old).apply()
        Prefs.setBellGap(c, p.getInt("gap", 2))
        TilesWidget.rebuildAll(c.applicationContext)
        return "Spacing undone."
    }
}

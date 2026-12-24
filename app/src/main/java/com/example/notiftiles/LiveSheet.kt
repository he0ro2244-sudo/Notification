package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * v1.1.210: edit sheets that show the result while you edit. The sheet sits at the bottom without dimming the screen,
 * and (in the panel, where the widget is not on screen) carries a small live copy of the widget on top of it.
 * [tick] redraws the widget a moment after each change, so a slider is followed while it is dragged, not only when let go.
 */
object LiveSheet {
    private val handler = Handler(Looper.getMainLooper())

    /** A small live copy of the real widget, drawn the same way the home screen gets it. */
    class Strip(private val act: Activity) {
        val view = FrameLayout(act)
        private val dm = act.resources.displayMetrics
        private fun dp(v: Float) = Math.round(v * dm.density)
        init {
            view.layoutDirection = View.LAYOUT_DIRECTION_LTR
            view.clipChildren = true
            view.setBackgroundColor(0x14808080)
        }
        fun refresh() {
            view.removeAllViews()
            val mgr = AppWidgetManager.getInstance(act)
            val ids = mgr.getAppWidgetIds(ComponentName(act, TilesWidget::class.java))
            // no widget on the home screen yet: the same drawing without an id, as the Merged board preview does
            val wid = if (ids.isEmpty()) AppWidgetManager.INVALID_APPWIDGET_ID else ids[0]
            try {
                val v = TilesWidget.build(act.applicationContext, wid).apply(act, view)
                val opt = if (ids.isEmpty()) android.os.Bundle() else mgr.getAppWidgetOptions(wid)
                val screenW = Math.round(dm.widthPixels / dm.density)
                val wOpt = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                val widthDp = (if (wOpt > 0) wOpt else 320).coerceIn(120, screenW)
                val hMax = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
                val hMin = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
                val heightDp = (if (hMax > 0) hMax else hMin).coerceAtLeast(260)
                val s = 0.6f
                v.findViewById<View>(R.id.grid)?.visibility = View.INVISIBLE
                v.findViewById<View>(R.id.onecol)?.visibility = View.INVISIBLE
                v.pivotX = dp(widthDp.toFloat()) / 2f
                v.pivotY = 0f
                v.scaleX = s; v.scaleY = s
                view.addView(v, FrameLayout.LayoutParams(dp(widthDp.toFloat()), dp(heightDp.toFloat()), Gravity.CENTER_HORIZONTAL))
                // only a slim top part of the widget: the settings below must keep most of the room
                val h = minOf(dp(heightDp * s), Math.round(dm.heightPixels * 0.13f))
                view.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h)
                view.isClickable = true   // the copy is only to look at
            } catch (e: Throwable) {
                android.util.Log.e("NotifTilesSheet", "Could not draw the sheet preview", e)
                view.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0)
            }
        }
    }

    /** Puts [content] (the sheet's rows) in a scroller, with the live strip above it when [strip] is given. */
    fun body(act: Activity, content: View, strip: Strip?): View {
        val sv = ScrollView(act)
        sv.addView(content)
        // v1.1.216: the settings always keep at least 40% of the screen, whatever the preview takes
        sv.minimumHeight = Math.round(act.resources.displayMetrics.heightPixels * 0.40f)
        if (strip == null) return sv
        val outer = LinearLayout(act)
        outer.orientation = LinearLayout.VERTICAL
        outer.addView(strip.view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
        outer.addView(sv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        strip.refresh()
        return outer
    }

    /** Shows [d] at the bottom of the screen without dimming what is behind it, so the change stays in view. */
    fun showBottom(act: Activity, d: AlertDialog, heightFrac: Float = 0.8f) {
        d.show()
        val w = d.window ?: return
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.setGravity(Gravity.BOTTOM)
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(act.resources.displayMetrics.heightPixels * heightFrac))
    }

    /** Redraws the widget (and the strip / Move screen via [after]) a moment after the last change; changes arriving faster are joined. */
    fun tick(act: Activity, strip: Strip?, after: (() -> Unit)?, delayMs: Long = 90) {
        val key = act.hashCode()
        handler.removeCallbacksAndMessages(key)
        handler.postAtTime({
            TilesWidget.rebuildAll(act.applicationContext)
            strip?.refresh()
            after?.invoke()
        }, key, android.os.SystemClock.uptimeMillis() + delayMs)
    }
}

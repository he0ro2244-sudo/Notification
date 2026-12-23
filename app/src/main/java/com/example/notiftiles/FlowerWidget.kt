package com.example.notiftiles

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.widget.RemoteViews
import kotlin.math.cos
import kotlin.math.sin

// The one-icon "Flower" widget: pressing it opens all the actions in a circle (FlowerActivity).
class FlowerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) draw(context, mgr, id)
    }

    companion object {
        fun draw(ctx: Context, mgr: AppWidgetManager, id: Int) {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_flower)
            rv.setImageViewBitmap(R.id.flower_icon, icon(FlowerStyle.theme(ctx)))
            val open = Intent(ctx, FlowerActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            // Mutable, so the launcher can add where the icon sits (the circle opens around it)
            rv.setOnClickPendingIntent(R.id.flower_icon, PendingIntent.getActivity(
                ctx, 900, open, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            mgr.updateAppWidget(id, rv)
        }

        private fun icon(t: FlowerStyle.Look): Bitmap {
            val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = t.petal
            for (i in 0 until 6) {
                val a = Math.PI / 3 * i
                cv.drawCircle(96f + 54f * cos(a).toFloat(), 96f + 54f * sin(a).toFloat(), 38f, p)
            }
            p.color = t.centre
            cv.drawCircle(96f, 96f, 38f, p)
            p.color = Color.WHITE
            cv.drawCircle(96f, 96f, 13f, p)
            return b
        }
    }
}

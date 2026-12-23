package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// The open flower: a centre button with the actions as petals around it.
// Tap a petal = do it. Tap the centre or outside = close. Hold the centre = shape and theme.
class FlowerActivity : Activity() {

    private class Petal(val glyph: String, val name: String, val run: () -> Unit)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        build()
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private fun open(i: Intent) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
        finish()
    }

    private fun to(cls: Class<*>) = Intent(this, cls)

    private fun petals(): List<Petal> {
        val list = mutableListOf(
            Petal("🎤", "Record") { open(to(RecordActivity::class.java)) },
            Petal("📝", "Note") { open(to(PanelActivity::class.java).putExtra("key", "note:new")) },
            Petal("📥", "Inbox") { open(to(PanelActivity::class.java)) },
            Petal("📍", "Where to?") { open(to(DestinationActivity::class.java).putExtra("exit_if_nav", true)) },
            Petal("✎", "Edit") { open(to(EditMenuActivity::class.java)) },
            Petal("⚙", "Settings") { open(to(SettingsActivity::class.java).putExtra("from_widget", true)) },
            Petal("🧹", "Clear all") {
                sendBroadcast(to(TilesWidget::class.java).setAction(TilesWidget.ACTION_CLEAR))
                finish()
            }
        )
        // Only the filled slots: empty ones are added in the main widget
        for (i in 0 until Prefs.QUICK_SLOTS) {
            val q = Prefs.quick(this, i) ?: continue
            list += Petal(q.name.take(2), q.name) { open(to(QuickActivity::class.java).putExtra("slot", i)) }
        }
        for (i in 0 until Prefs.DIAL_SLOTS) {
            if (Prefs.dialNumber(this, i).isEmpty()) continue
            val n = Prefs.dialName(this, i).ifBlank { "Call" }
            list += Petal(n.take(1), n) { open(to(DialActivity::class.java).putExtra("slot", i)) }
        }
        return list
    }

    private fun build() {
        val style = FlowerStyle.theme(this)
        val shape = Look.shapeResFor(FlowerStyle.shape(this))
        val all = petals()
        val inner = all.take(8)
        val outer = all.drop(8)

        val sw = resources.displayMetrics.widthPixels.toFloat()
        val sh = resources.displayMetrics.heightPixels.toFloat()
        val size = min(dp(56f), sw / 7f)
        val r1 = size * 1.6f
        val r2 = min(size * 2.85f, sw / 2f - size / 2f - dp(4f))
        val reach = (if (outer.isEmpty()) r1 else r2) + size / 2f + dp(4f)
        // Open around the icon that was pressed, pushed inwards so no petal leaves the screen
        val src = intent.sourceBounds
        fun fit(v: Float, max: Float) = if (max < 2 * reach) max / 2f else v.coerceIn(reach, max - reach)
        val cx = fit(src?.exactCenterX() ?: (sw / 2f), sw)
        val cy = fit(src?.exactCenterY() ?: (sh / 2f), sh - dp(48f))

        val root = FrameLayout(this)
        root.setBackgroundColor(0x99000000.toInt())
        root.setOnClickListener { finish() }

        fun bubble(text: String, colour: Int, textColour: Int): TextView {
            val v = TextView(this)
            v.text = text
            v.gravity = Gravity.CENTER
            v.textSize = 20f
            v.setTextColor(textColour)
            v.setBackgroundResource(shape)
            v.backgroundTintList = ColorStateList.valueOf(colour)
            v.layoutParams = FrameLayout.LayoutParams(size.toInt(), size.toInt())
            v.x = cx - size / 2f
            v.y = cy - size / 2f
            root.addView(v)
            return v
        }

        fun ring(items: List<Petal>, radius: Float, offset: Double, delay: Long) {
            items.forEachIndexed { i, p ->
                val a = 2 * Math.PI * i / items.size - Math.PI / 2 + offset
                val v: View = bubble(p.glyph, style.petal, style.glyph)
                v.contentDescription = p.name
                v.setOnClickListener { p.run() }
                v.alpha = 0f
                v.scaleX = 0.2f
                v.scaleY = 0.2f
                v.rotation = -90f
                v.animate()
                    .translationX(cx - size / 2f + radius * cos(a).toFloat())
                    .translationY(cy - size / 2f + radius * sin(a).toFloat())
                    .alpha(1f).scaleX(1f).scaleY(1f).rotation(0f)
                    .setStartDelay(delay + i * 30L).setDuration(320L)
                    .setInterpolator(OvershootInterpolator()).start()
            }
        }
        ring(inner, r1, 0.0, 0L)
        if (outer.isNotEmpty()) ring(outer, r2, Math.PI / outer.size, 150L)

        val centre = bubble("✕", style.centre, -1)
        centre.contentDescription = "Close. Hold for shape and theme"
        centre.setOnClickListener { finish() }
        centre.setOnLongClickListener { customise(); true }
        setContentView(root)
    }

    private fun customise() {
        AlertDialog.Builder(this)
            .setItems(arrayOf("Petal shape", "Flower theme")) { _, w ->
                val names = if (w == 0) Look.SHAPES.map { it.second } else FlowerStyle.THEMES.map { it.name }
                val now = if (w == 0) FlowerStyle.shape(this) else FlowerStyle.themeNo(this)
                AlertDialog.Builder(this)
                    .setSingleChoiceItems(names.toTypedArray(), now) { d, n ->
                        if (w == 0) FlowerStyle.setShape(this, n) else FlowerStyle.setTheme(this, n)
                        val mgr = AppWidgetManager.getInstance(this)
                        for (id in mgr.getAppWidgetIds(ComponentName(this, FlowerWidget::class.java)))
                            FlowerWidget.draw(this, mgr, id)
                        d.dismiss()
                        build()
                    }
                    .show()
            }
            .show()
    }
}

package com.example.notiftiles

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// The open flower: a centre button with the actions as petals around it.
// Tap a petal = do it. Tap the centre or outside = close. Hold the centre = icon, opening, shape and colours.
class FlowerActivity : Activity() {

    private class Petal(val glyph: String, val name: String, val run: () -> Unit)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        build()
    }

    override fun onRestart() {
        super.onRestart()
        build()
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private fun open(i: Intent) {
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
        finish()
    }

    private fun to(cls: Class<*>) = Intent(this, cls)

    private fun petals(): List<Petal> {
        val list = mutableListOf<Petal>()
        fun add(key: String, glyph: String, name: String, run: () -> Unit) {
            if (FlowerStyle.isInside(this, key)) list += Petal(FlowerStyle.glyph(this, key, glyph), name, run)
        }
        add("w_mic", "🎤", "Record") { open(to(RecordActivity::class.java)) }
        add("w_note", "📝", "Note") { open(to(PanelActivity::class.java).putExtra("key", "note:new")) }
        add("w_title", "📥", "Inbox") { open(to(PanelActivity::class.java)) }
        add("w_where", "📍", "Where to?") { open(to(DestinationActivity::class.java).putExtra("exit_if_nav", true)) }
        add("w_edit", "✎", "Edit") { open(to(EditMenuActivity::class.java)) }
        add("w_gear", "⚙", "Settings") { open(to(SettingsActivity::class.java).putExtra("from_widget", true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)) }
        add("w_clear", "🧹", "Clear all") {
            sendBroadcast(to(TilesWidget::class.java).setAction(TilesWidget.ACTION_CLEAR))
            finish()
        }
        add("w_refresh", "🔄", "Refresh") { open(to(RefreshActivity::class.java)) }
        // Only the filled slots: empty ones are added in the main widget
        for (i in 0 until Prefs.QUICK_SLOTS) {
            val q = Prefs.quick(this, i) ?: continue
            val face = Prefs.quickPicEmoji(this, i).ifEmpty { if (q.type == "pic") "🖼️" else q.name.take(2) }
            add("q$i", face, q.name) { open(to(QuickActivity::class.java).putExtra("slot", i)) }
        }
        for (i in 0 until Prefs.DIAL_SLOTS) {
            if (Prefs.dialNumber(this, i).isEmpty()) continue
            val n = Prefs.dialName(this, i).ifBlank { "Call" }
            add("d$i", n.take(1), n) { open(to(DialActivity::class.java).putExtra("slot", i)) }
        }
        for (id in FlowerWidgetActivity.ids(this)) {
            val name = FlowerWidgetActivity.label(this, id) ?: continue
            list += Petal("▦", name) { open(to(FlowerWidgetActivity::class.java).putExtra("id", id)) }
        }
        return list
    }

    private fun build() {
        val style = FlowerStyle.theme(this)
        val shape = Look.shapeResFor(FlowerStyle.shape(this))
        val all = petals()
        val open = FlowerStyle.openNo(this)

        val sw = resources.displayMetrics.widthPixels.toFloat()
        val sh = resources.displayMetrics.heightPixels.toFloat() - dp(48f)
        val base = min(dp(if (open == 0) 46f else 56f), sw / 7f)
        val raw = FlowerLayout.spots(open, all.size, base)

        // The box round the centre and every bubble; shrink everything if it is larger than the screen
        val xs = raw.map { it.x } + 0f
        val ys = raw.map { it.y } + 0f
        val left = xs.min() - base / 2f
        val right = xs.max() + base / 2f
        val top = ys.min() - base / 2f
        val bottom = ys.max() + base / 2f
        val edge = dp(4f)
        val k = min(1f, min((sw - 2 * edge) / (right - left), (sh - 2 * edge) / (bottom - top)))
        val size = base * k
        val spots = raw.map { FlowerLayout.Spot(it.x * k, it.y * k) }

        // Open around the icon that was pressed, pushed inwards so no bubble leaves the screen
        val src = intent.sourceBounds
        fun fit(v: Float, low: Float, high: Float) = if (high < low) (low + high) / 2f else v.coerceIn(low, high)
        val cx = fit(src?.exactCenterX() ?: (sw / 2f), edge - left * k, sw - edge - right * k)
        val cy = fit(src?.exactCenterY() ?: (sh / 2f), edge - top * k, sh - edge - bottom * k)

        val root = FrameLayout(this)
        root.setBackgroundColor(0x99000000.toInt())
        root.setOnClickListener { finish() }

        fun bubble(text: String, colour: Int, textColour: Int): TextView {
            val v = TextView(this)
            v.text = text
            v.gravity = Gravity.CENTER
            v.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * 0.36f)
            v.setTextColor(textColour)
            v.setBackgroundResource(shape)
            v.backgroundTintList = ColorStateList.valueOf(colour)
            v.layoutParams = FrameLayout.LayoutParams(size.toInt(), size.toInt())
            v.x = cx - size / 2f
            v.y = cy - size / 2f
            root.addView(v)
            return v
        }

        all.forEachIndexed { i, p ->
            val bare = FlowerStyle.noBubbles(this)
            val v: TextView = bubble(p.glyph, style.petal, if (bare) -1 else style.glyph)
            if (bare) {
                v.background = null
                v.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * 0.55f)
            }
            // The icon or letters with the theme's touch; a hidden circle stays hidden
            val family = ThemeArt.family(this)
            if (family.isNotEmpty()) {
                v.text = ""
                v.foreground = android.graphics.drawable.BitmapDrawable(resources,
                    ThemeArt.art(this, p.glyph, if (bare) -1 else style.glyph, !bare))
            }
            v.contentDescription = p.name
            // alpha169: the mic petal plays the mic animation before Record opens
            v.setOnClickListener {
                if (p.name == "Record") { PanelFx.attach(this, root); PanelFx.mic(this, root, v) { p.run() } }
                else if (p.name == "Note") p.run() // alpha187: the pen writes only while you type, not on the way there
                else p.run()
            }
            v.alpha = 0f
            v.scaleX = 0.2f
            v.scaleY = 0.2f
            v.rotation = -90f
            // Each theme opens in its own way
            var time = 320L
            var motion: android.view.animation.Interpolator = OvershootInterpolator()
            when (family) {
                "coffee" -> { v.rotation = -180f; time = 520L; motion = android.view.animation.DecelerateInterpolator(2f) } // milk swirl
                "ocean" -> { v.rotation = 0f; v.translationY = cy + dp(120f); time = 560L } // bubbles rise
                "forest" -> { v.rotation = -35f; time = 500L; motion = OvershootInterpolator(4f) } // leaves sway
                "night" -> { v.rotation = 0f; v.scaleX = 1.8f; v.scaleY = 1.8f; time = 600L; motion = android.view.animation.DecelerateInterpolator() } // stars appear
                "neon" -> { v.rotation = 0f; time = 160L; motion = android.view.animation.LinearInterpolator() } // quick switch on
                "gold" -> { v.rotation = 0f; v.rotationY = -180f; time = 480L } // coin flip
                "candy" -> { time = 650L; motion = android.view.animation.BounceInterpolator() }
            }
            v.animate().rotationY(0f)
                .translationX(cx - size / 2f + spots[i].x)
                .translationY(cy - size / 2f + spots[i].y)
                .alpha(1f).scaleX(1f).scaleY(1f).rotation(0f)
                .setStartDelay(i * 25L).setDuration(time)
                .setInterpolator(motion).start()
        }

        val centre = bubble("✕", style.centre, -1)
        if (FlowerStyle.noBubbles(this)) centre.background = null
        centre.contentDescription = "Close. Hold for flower options"
        centre.setOnClickListener { finish() }
        centre.setOnLongClickListener { customise(); true }
        setContentView(root)
    }

    private fun customise() {
        FlowerMenu.show(this) {
            TilesWidget.rebuildAll(applicationContext)
            build()
        }
    }
}

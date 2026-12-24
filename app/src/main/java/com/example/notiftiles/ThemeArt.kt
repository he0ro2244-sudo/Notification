package com.example.notiftiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

// The theme's touch on an icon or text (steam, bubbles, leaves ...). It never draws a background.
object ThemeArt {
    fun family(c: Context): String {
        val n = FlowerStyle.pictures(c).ifEmpty { FlowerStyle.theme(c).name }
        return when (n) {
            "Coffee", "Peach", "Olive", "Plum", "Cherry" -> "coffee"
            "Ocean", "Teal", "Sky", "Sand" -> "ocean"
            "Forest", "Mint", "Rose", "Lavender", "Sakura", "Lotus" -> "forest"
            "Midnight", "AMOLED", "Galaxy", "Aurora" -> "night"
            "Neon", "Cyber", "Synthwave", "Slate", "Graphite" -> "neon"
            "Gold", "Royal", "Crimson", "Ember", "Valentine", "Sunset" -> "gold"
            "Candy" -> "candy"
            else -> ""
        }
    }

    /** [glyph] (emoji or letters, the person's own picks too) with the theme's touch. [ring] only when the bubble shape shows. */
    fun art(c: Context, glyph: String, colour: Int, ring: Boolean): Bitmap {
        val b = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = colour
        p.textAlign = Paint.Align.CENTER
        p.textSize = 82f
        val w = p.measureText(glyph)
        if (w > 118f) p.textSize = 82f * 118f / w
        if (family(c) == "neon") p.setShadowLayer(12f, 0f, 0f, 0xFF22D3EE.toInt())
        val fm = p.fontMetrics
        cv.drawText(glyph, 80f, 86f - (fm.ascent + fm.descent) / 2f, p)
        accent(c, cv, ring)
        return b
    }

    /** Draws the theme's touch on a 160 x 160 canvas. */
    fun accent(c: Context, cv: Canvas, ring: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 5f
        fun line() { p.style = Paint.Style.STROKE }
        fun fill() { p.style = Paint.Style.FILL }
        fun col(v: Long) { p.color = v.toInt() }
        when (family(c)) {
            "coffee" -> {
                line(); col(0xFFF3E0C7)
                for (x in listOf(62f, 82f, 102f)) {
                    val s = Path()
                    s.moveTo(x, 38f); s.cubicTo(x - 11f, 28f, x + 11f, 20f, x, 9f)
                    cv.drawPath(s, p)
                }
                if (ring) { col(0xFF8D5A3B); cv.drawArc(16f, 16f, 144f, 144f, 20f, 140f, false, p) }
            }
            "ocean" -> {
                line(); col(0xFF7DD3FC)
                cv.drawCircle(128f, 40f, 11f, p); cv.drawCircle(140f, 18f, 6f, p); cv.drawCircle(30f, 30f, 7f, p)
                val s = Path()
                s.moveTo(34f, 140f)
                for (i in 0 until 4) s.rQuadTo(11.5f, if (i % 2 == 0) -13f else 13f, 23f, 0f)
                cv.drawPath(s, p)
            }
            "forest" -> {
                fill(); col(0xFF4ADE80)
                for ((x, a) in listOf(42f to 35f, 118f to -35f)) {
                    cv.save(); cv.rotate(a, x, 132f); cv.drawOval(x - 18f, 124f, x + 18f, 140f, p); cv.restore()
                }
            }
            "night", "gold" -> {
                val gold = family(c) == "gold"
                fill(); col(if (gold) 0xFFFFD700 else 0xFFE0E7FF)
                fun star(x: Float, y: Float, r: Float) {
                    val s = Path()
                    s.moveTo(x, y - r); s.quadTo(x, y, x + r, y); s.quadTo(x, y, x, y + r)
                    s.quadTo(x, y, x - r, y); s.quadTo(x, y, x, y - r)
                    cv.drawPath(s, p)
                }
                star(132f, 28f, 17f); star(28f, 130f, 11f)
                if (!gold) star(34f, 26f, 8f)
            }
            "neon" -> { line(); col(0xFFF472B6); cv.drawLine(46f, 142f, 114f, 142f, p) }
            "candy" -> {
                line()
                val s = listOf(Triple(24f, 34f, 0xFFF472B6), Triple(132f, 30f, 0xFF60A5FA), Triple(30f, 128f, 0xFFFACC15), Triple(130f, 130f, 0xFF4ADE80))
                for ((x, y, v) in s) { col(v); cv.drawLine(x - 6f, y - 4f, x + 6f, y + 4f, p) }
            }
        }
    }
}

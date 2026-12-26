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
        if (family(c) == "coffee" && coffee(cv, glyph)) return b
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
        if (family(c) == "coffee") { bean(cv, 134f, 134f, 17f) }
        return b
    }

    private fun bean(cv: Canvas, x: Float, y: Float, r: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF8A5A3B.toInt()
        cv.drawOval(x - r * 0.72f, y - r, x + r * 0.72f, y + r, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.2f
        p.color = 0xFFF3E0C7.toInt()
        val s = Path()
        s.moveTo(x, y - r * 0.75f)
        s.cubicTo(x + r * 0.5f, y - r * 0.2f, x - r * 0.5f, y + r * 0.2f, x, y + r * 0.75f)
        cv.drawPath(s, p)
    }

    /** The theme's shade for the fast-dial letter in place [i]. */
    fun shade(c: Context, i: Int): Int {
        val skin = ThemeSkin.of(c) ?: return 0
        return intArrayOf(skin.mid, skin.deep, skin.light)[i.mod(3)]
    }

    /** An emoji repainted in the theme's colours: dark parts take the deep shade, light parts near white. */
    fun roast(c: Context, src: Bitmap): Bitmap {
        val skin = ThemeSkin.of(c) ?: return src
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        fun row(shift: Int): FloatArray {
            val dark = ((skin.deep shr shift) and 255) * 0.75f
            val light = 128f + ((skin.light shr shift) and 255) / 2f
            val d = light - dark
            return floatArrayOf(0.30f * d / 255f, 0.59f * d / 255f, 0.11f * d / 255f, 0f, dark + 0.25f * d)
        }
        p.colorFilter = android.graphics.ColorMatrixColorFilter(row(16) + row(8) + row(0) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
        Canvas(out).drawBitmap(src, 0f, 0f, p)
        return out
    }

    /** A shortcut's picture with the theme's mark in its corner. */
    fun touch(c: Context, src: Bitmap): Bitmap {
        val skin = ThemeSkin.of(c) ?: return src
        val size = maxOf(src.width, src.height).coerceAtLeast(96)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val k = size * 0.9f / maxOf(src.width, src.height)
        cv.drawBitmap(src, null, android.graphics.RectF(0f, 0f, src.width * k, src.height * k), Paint(Paint.FILTER_BITMAP_FLAG))
        ThemeSkin.draw(cv, skin.motif, size * 0.83f, size * 0.83f, size * 0.15f, skin.mid)
        return out
    }

    /** Coffee's own drawings in place of the emoji. False for anything else (letters, the person's picks). */
    private fun coffee(cv: Canvas, glyph: String): Boolean {
        val cream = 0xFFF3E0C7.toInt()
        val caramel = 0xFFD6A77A.toInt()
        val roast = 0xFF6F4330.toInt()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        fun fill(v: Int) { p.style = Paint.Style.FILL; p.color = v }
        fun line(v: Int, w: Float = 9f) { p.style = Paint.Style.STROKE; p.color = v; p.strokeWidth = w }
        fun shape(vararg xy: Float) {
            val s = Path()
            s.moveTo(xy[0], xy[1])
            for (i in 2 until xy.size step 2) s.lineTo(xy[i], xy[i + 1])
            s.close()
            cv.drawPath(s, p)
        }
        fun bean(x: Float, y: Float, r: Float) {
            fill(roast); cv.drawOval(x - r * 0.72f, y - r, x + r * 0.72f, y + r, p)
            line(cream, r * 0.18f)
            val s = Path()
            s.moveTo(x, y - r * 0.75f)
            s.cubicTo(x + r * 0.5f, y - r * 0.2f, x - r * 0.5f, y + r * 0.2f, x, y + r * 0.75f)
            cv.drawPath(s, p)
        }
        when (glyph) {
            "🎙️" -> { // microphone with a coffee bean for its head
                bean(80f, 62f, 46f)
                line(cream); cv.drawArc(34f, 30f, 126f, 122f, 15f, 150f, false, p)
                cv.drawLine(80f, 124f, 80f, 144f, p); cv.drawLine(56f, 146f, 104f, 146f, p)
            }
            "🧾" -> { // note paper with a cup ring on it
                fill(cream); shape(34f, 14f, 104f, 14f, 130f, 40f, 130f, 146f, 34f, 146f)
                fill(caramel); shape(104f, 14f, 130f, 40f, 104f, 40f)
                line(roast, 7f)
                cv.drawLine(50f, 52f, 100f, 52f, p); cv.drawLine(50f, 74f, 114f, 74f, p)
                line(caramel, 7f); cv.drawArc(62f, 88f, 112f, 138f, 40f, 300f, false, p)
            }
            "🛎️" -> { // inbox: an envelope sealed with a bean
                fill(cream); cv.drawRoundRect(14f, 36f, 146f, 128f, 12f, 12f, p)
                line(roast, 7f); cv.drawLine(20f, 44f, 80f, 90f, p); cv.drawLine(140f, 44f, 80f, 90f, p)
                bean(80f, 96f, 24f)
            }
            "📍" -> { // map pin holding a bean
                fill(caramel); cv.drawCircle(80f, 62f, 48f, p); shape(38f, 85f, 122f, 85f, 80f, 150f)
                fill(cream); cv.drawCircle(80f, 62f, 32f, p)
                bean(80f, 62f, 25f)
            }
            "✏️" -> { // wooden pencil with a roasted tip
                cv.save(); cv.rotate(45f, 80f, 80f)
                fill(caramel); cv.drawRect(62f, 34f, 98f, 116f, p)
                fill(roast); cv.drawRoundRect(62f, 10f, 98f, 36f, 8f, 8f, p)
                fill(cream); shape(62f, 116f, 98f, 116f, 80f, 150f)
                fill(roast); shape(73f, 137f, 87f, 137f, 80f, 150f)
                cv.restore()
            }
            "⚙️" -> { // settings gear with a bean in the middle
                line(caramel, 20f)
                for (i in 0 until 8) { cv.save(); cv.rotate(i * 45f, 80f, 80f); cv.drawLine(80f, 18f, 80f, 34f, p); cv.restore() }
                line(caramel, 18f); cv.drawCircle(80f, 80f, 42f, p)
                bean(80f, 80f, 28f)
            }
            "🧽" -> { // clear all: a broom sweeping beans away
                line(cream, 11f); cv.drawLine(136f, 16f, 86f, 74f, p)
                fill(caramel); shape(70f, 60f, 104f, 90f, 70f, 140f, 24f, 100f)
                line(roast, 5f); cv.drawLine(76f, 80f, 48f, 118f, p); cv.drawLine(88f, 90f, 62f, 130f, p)
                bean(112f, 132f, 17f); bean(140f, 110f, 12f)
            }
            "🫖" -> { // refresh: the arrow goes round a bean
                line(caramel, 13f); cv.drawArc(28f, 28f, 132f, 132f, 30f, 290f, false, p)
                fill(caramel); shape(102f, 48f, 142f, 56f, 136f, 18f)
                bean(80f, 80f, 26f)
            }
            "🖼️" -> { // a picture shortcut: framed hills with a bean for the sun, as big as the other drawings
                fill(caramel); cv.drawRoundRect(16f, 24f, 144f, 136f, 14f, 14f, p)
                fill(cream); cv.drawRect(30f, 38f, 130f, 122f, p)
                fill(roast); shape(30f, 122f, 66f, 74f, 96f, 122f)
                fill(caramel); shape(68f, 122f, 100f, 88f, 130f, 122f)
                bean(106f, 62f, 17f)
            }
            else -> return false
        }
        return true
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
                line()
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

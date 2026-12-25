package com.example.notiftiles

import android.graphics.*
import android.graphics.drawable.Drawable

/** A few faint marks of the theme along the edges of a panel, clear of the text. */
class BeanDrawable(private val density: Float, private val skin: Skin) : Drawable() {
    override fun draw(canvas: Canvas) {
        val b = bounds
        // x and y as fractions of the panel, then the tilt in degrees
        val spots = arrayOf(
            floatArrayOf(0.09f, 0.03f, -30f), floatArrayOf(0.92f, 0.035f, 40f), floatArrayOf(0.025f, 0.52f, 15f),
            floatArrayOf(0.975f, 0.46f, -20f), floatArrayOf(0.14f, 0.97f, 55f), floatArrayOf(0.86f, 0.965f, -45f)
        )
        for ((fx, fy, deg) in spots) {
            canvas.save()
            canvas.translate(b.left + b.width() * fx, b.top + b.height() * fy)
            canvas.rotate(deg)
            ThemeSkin.draw(canvas, skin.motif, 0f, 0f, 7.5f * density, (skin.mid and 0xFFFFFF) or 0x66000000)
            canvas.restore()
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

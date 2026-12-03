package com.example.notiftiles

import android.content.Context
import android.graphics.Paint
import android.util.TypedValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Keeps text inside a shape. A drawn shape does not fill its whole box (the hexagon starts 8% in from each side,
 * a circle or a diamond cuts the corners), so text that is padded only by a fixed amount can stick out, most of all
 * after merging or after the Width / Height sliders make the shape smaller.
 */
object ShapeFit {
    /** The space, as a share of the box, that a centred block of text cannot use: x at each side, y at the top and bottom. */
    class Inset(val x: Float, val y: Float)

    /** Shape numbers are the ones in Look.SHAPES (0 round ... 7 octagon). */
    fun inset(shape: Int): Inset = when (shape) {
        1 -> Inset(0.10f, 0.10f)   // rounded square
        2 -> Inset(0.03f, 0.03f)   // square
        3, 4 -> Inset(0.07f, 0.07f) // teardrop, leaf
        5 -> Inset(0.26f, 0.26f)   // diamond
        6 -> Inset(0.10f, 0.25f)   // hexagon: 8% empty at each side, its slanted corners leave half the height at the edges
        7 -> Inset(0.15f, 0.15f)   // octagon
        else -> Inset(0.16f, 0.16f) // round
    }

    /** What a merged shape needs, in pixels: padding at each side and at the top and bottom. */
    class Need(val sidePx: Int, val vertPx: Int)

    /**
     * @param parts the text of every part in the shape (a line break starts a new line) and its size in sp
     * @param gapPx the space around each part (left and right when side by side, above and below when stacked)
     */
    fun need(ctx: Context, shape: Int, horiz: Boolean, gapPx: Int, parts: List<Pair<String, Float>>): Need {
        val dm = ctx.resources.displayMetrics
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var w = 0f
        var h = 0f
        for ((text, sp) in parts) {
            paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, dm)
            val lines = text.split('\n')
            var lw = 0f
            for (l in lines) lw = maxOf(lw, paint.measureText(l))
            lw *= 1.12f // bold or another font is a little wider than the plain one measured here
            val fm = paint.fontMetrics
            val lh = (fm.descent - fm.ascent) * lines.size
            if (horiz) {
                w += lw + 2 * gapPx
                h = maxOf(h, lh)
            } else {
                w = maxOf(w, lw)
                h += lh + 2 * gapPx
            }
        }
        val ins = inset(shape)
        val margin = 2f * dm.density
        val side = ins.x * w / (1f - 2f * ins.x) + margin
        val vert = ins.y * h / (1f - 2f * ins.y)
        return Need(Math.ceil(side.toDouble()).toInt(), Math.ceil(vert.toDouble()).toInt())
    }

    /** Today's date in a clock / date pattern of the app, as shown (the pattern may hold a line break). */
    fun dateText(pattern: String): String =
        try { SimpleDateFormat(pattern, Locale.getDefault()).format(Date()) } catch (e: Exception) { "Mon\n30 Nov" }
}

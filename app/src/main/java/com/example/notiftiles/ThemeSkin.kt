package com.example.notiftiles

import android.content.Context
import android.graphics.*

enum class Motif { BEAN, DROP, LEAF, STAR, SPARK, FLAME, PETAL, SNOW, DIAMOND, BOLT, HEART, DOT }

/** Each theme's letter shades (light to deep) and the small mark that says what it is. Auto and Light have none. */
class Skin(val light: Int, val mid: Int, val deep: Int, val motif: Motif)

object ThemeSkin {
    private val SKINS = mapOf(
        "Coffee" to Skin(0xFFF3D2A8.toInt(), 0xFFDFA574.toInt(), 0xFFC67F4B.toInt(), Motif.BEAN),
        "Midnight" to Skin(0xFFDCE4FF.toInt(), 0xFFA9B8F5.toInt(), 0xFF7C8CF0.toInt(), Motif.STAR),
        "Ocean" to Skin(0xFFD5F6FF.toInt(), 0xFF7DD3FC.toInt(), 0xFF38A8E8.toInt(), Motif.DROP),
        "Forest" to Skin(0xFFE3F8D0.toInt(), 0xFF9FD88A.toInt(), 0xFF5DB85D.toInt(), Motif.LEAF),
        "Sunset" to Skin(0xFFFFE3B0.toInt(), 0xFFFF9E6B.toInt(), 0xFFF2637E.toInt(), Motif.SPARK),
        "Rose" to Skin(0xFFFFE0E8.toInt(), 0xFFFF9BB5.toInt(), 0xFFF0607F.toInt(), Motif.PETAL),
        "AMOLED" to Skin(0xFFFFFFFF.toInt(), 0xFFCFCFCF.toInt(), 0xFF9A9A9A.toInt(), Motif.DOT),
        "Lavender" to Skin(0xFFEFE4FF.toInt(), 0xFFC9B0FF.toInt(), 0xFFA584F0.toInt(), Motif.PETAL),
        "Mint" to Skin(0xFFE0FFF1.toInt(), 0xFF98EDC4.toInt(), 0xFF4FD1A0.toInt(), Motif.LEAF),
        "Neon" to Skin(0xFF7DFFF0.toInt(), 0xFFC68CFF.toInt(), 0xFFFF5CD6.toInt(), Motif.BOLT),
        "Candy" to Skin(0xFFFFD6F0.toInt(), 0xFFFF8FD0.toInt(), 0xFF8FD8FF.toInt(), Motif.DOT),
        "Slate" to Skin(0xFFE2E8F0.toInt(), 0xFFB4C2D6.toInt(), 0xFF8598B3.toInt(), Motif.DIAMOND),
        "Crimson" to Skin(0xFFFFD0CC.toInt(), 0xFFFF7A72.toInt(), 0xFFE5404A.toInt(), Motif.FLAME),
        "Gold" to Skin(0xFFFFF2B8.toInt(), 0xFFF5CF52.toInt(), 0xFFD9A520.toInt(), Motif.SPARK),
        "Sky" to Skin(0xFFE6F6FF.toInt(), 0xFFA8DCFF.toInt(), 0xFF6CB8F5.toInt(), Motif.DOT),
        "Sand" to Skin(0xFFFFF0D4.toInt(), 0xFFEBCB95.toInt(), 0xFFC9A066.toInt(), Motif.DOT),
        "Cyber" to Skin(0xFFC8FF6A.toInt(), 0xFF3DFFC8.toInt(), 0xFF22C8F0.toInt(), Motif.BOLT),
        "Aurora" to Skin(0xFFB8FFD9.toInt(), 0xFF7FD8FF.toInt(), 0xFFB79CFF.toInt(), Motif.STAR),
        "Cherry" to Skin(0xFFFFD9E2.toInt(), 0xFFFF8AA8.toInt(), 0xFFE8456F.toInt(), Motif.PETAL),
        "Graphite" to Skin(0xFFEDEDED.toInt(), 0xFFBDBDC4.toInt(), 0xFF8E8E99.toInt(), Motif.DIAMOND),
        "Ember" to Skin(0xFFFFD9A0.toInt(), 0xFFFF9142.toInt(), 0xFFF0522D.toInt(), Motif.FLAME),
        "Plum" to Skin(0xFFF2D9F5.toInt(), 0xFFD08BD8.toInt(), 0xFFA95FB8.toInt(), Motif.DOT),
        "Olive" to Skin(0xFFEEF2C2.toInt(), 0xFFC4CF78.toInt(), 0xFF97A645.toInt(), Motif.LEAF),
        "Teal" to Skin(0xFFCFFAF2.toInt(), 0xFF5EE0CE.toInt(), 0xFF22B5A8.toInt(), Motif.DROP),
        "Peach" to Skin(0xFFFFE8D8.toInt(), 0xFFFFBD95.toInt(), 0xFFFA8F6A.toInt(), Motif.DOT),
        "Paper" to Skin(0xFFFFF8E8.toInt(), 0xFFE9DCBC.toInt(), 0xFFC7B48C.toInt(), Motif.DIAMOND),
        "Ink" to Skin(0xFFDDE3FF.toInt(), 0xFF98A6E8.toInt(), 0xFF6A78C8.toInt(), Motif.DROP),
        "Synthwave" to Skin(0xFFFF9CF0.toInt(), 0xFFC084FF.toInt(), 0xFF5CE1FF.toInt(), Motif.BOLT),
        "Sakura" to Skin(0xFFFFE6F0.toInt(), 0xFFFFB3D0.toInt(), 0xFFF580AC.toInt(), Motif.PETAL),
        "Galaxy" to Skin(0xFFE8DCFF.toInt(), 0xFFB79CFF.toInt(), 0xFF6FA8FF.toInt(), Motif.STAR),
        "Valentine" to Skin(0xFFFFDCE3.toInt(), 0xFFFF7A93.toInt(), 0xFFF0405F.toInt(), Motif.HEART),
        "Royal" to Skin(0xFFFFEFB0.toInt(), 0xFFF5C542.toInt(), 0xFFA88BFA.toInt(), Motif.DIAMOND),
        "Lotus" to Skin(0xFFFFE3F2.toInt(), 0xFFF9A8D4.toInt(), 0xFF7FD6B8.toInt(), Motif.PETAL),
        "Berry" to Skin(0xFFF8D6FF.toInt(), 0xFFE879F9.toInt(), 0xFFB94FD0.toInt(), Motif.DOT),
        "Lemon" to Skin(0xFFFFFBC2.toInt(), 0xFFFDE047.toInt(), 0xFFEAB308.toInt(), Motif.SPARK),
        "Ice" to Skin(0xFFF0FCFF.toInt(), 0xFFBAE9FF.toInt(), 0xFF7DD3FC.toInt(), Motif.SNOW),
        "Autumn" to Skin(0xFFFFDCA8.toInt(), 0xFFEA8A3C.toInt(), 0xFFC4572A.toInt(), Motif.LEAF),
        "Space" to Skin(0xFFE0E3FF.toInt(), 0xFFA5B0FC.toInt(), 0xFF818CF8.toInt(), Motif.STAR),
        "Melon" to Skin(0xFFD9FFD9.toInt(), 0xFFFF9AA8.toInt(), 0xFFFB7185.toInt(), Motif.DROP)
    )

    fun of(c: Context): Skin? = SKINS[FlowerStyle.pictures(c).ifEmpty { FlowerStyle.theme(c).name }]

    /** Draws [m] centred on (x, y), about 2r tall. */
    fun draw(cv: Canvas, m: Motif, x: Float, y: Float, r: Float, colour: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = colour
        p.strokeCap = Paint.Cap.ROUND
        val s = Path()
        fun star(points: Int, inner: Float) {
            for (i in 0 until points * 2) {
                val a = Math.PI * i / points - Math.PI / 2
                val d = if (i % 2 == 0) r else r * inner
                val px = x + (d * Math.cos(a)).toFloat()
                val py = y + (d * Math.sin(a)).toFloat()
                if (i == 0) s.moveTo(px, py) else s.lineTo(px, py)
            }
            s.close()
            cv.drawPath(s, p)
        }
        fun shape(vararg xy: Float) {
            s.moveTo(x + xy[0] * r, y + xy[1] * r)
            for (i in 2 until xy.size step 2) s.lineTo(x + xy[i] * r, y + xy[i + 1] * r)
            s.close()
            cv.drawPath(s, p)
        }
        when (m) {
            Motif.BEAN -> {
                cv.drawOval(x - r * 0.72f, y - r, x + r * 0.72f, y + r, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.2f; p.color = 0xB31A0F0A.toInt()
                s.moveTo(x, y - r * 0.75f)
                s.cubicTo(x + r * 0.5f, y - r * 0.2f, x - r * 0.5f, y + r * 0.2f, x, y + r * 0.75f)
                cv.drawPath(s, p)
            }
            Motif.DROP, Motif.FLAME -> {
                val lean = if (m == Motif.FLAME) r * 0.4f else 0f
                s.moveTo(x + lean, y - r)
                s.cubicTo(x + r * 0.2f, y - r * 0.3f, x + r * 0.75f, y, x + r * 0.7f, y + r * 0.4f)
                s.cubicTo(x + r * 0.6f, y + r * 1.15f, x - r * 0.6f, y + r * 1.15f, x - r * 0.7f, y + r * 0.4f)
                s.cubicTo(x - r * 0.75f, y, x - r * 0.1f, y - r * 0.4f, x + lean, y - r)
                cv.drawPath(s, p)
            }
            Motif.LEAF, Motif.PETAL -> {
                val w = if (m == Motif.PETAL) r * 1.1f else r * 0.85f
                s.moveTo(x, y - r)
                s.quadTo(x + w, y - r * 0.1f, x, y + r)
                s.quadTo(x - w, y - r * 0.1f, x, y - r)
                cv.drawPath(s, p)
            }
            Motif.STAR -> star(5, 0.45f)
            Motif.SPARK -> star(4, 0.28f)
            Motif.SNOW -> {
                p.strokeWidth = r * 0.22f
                for (i in 0 until 3) {
                    val a = Math.PI * i / 3
                    val dx = (r * Math.cos(a)).toFloat()
                    val dy = (r * Math.sin(a)).toFloat()
                    cv.drawLine(x - dx, y - dy, x + dx, y + dy, p)
                }
            }
            Motif.DIAMOND -> shape(0f, -1f, 0.7f, 0f, 0f, 1f, -0.7f, 0f)
            Motif.BOLT -> shape(0.25f, -1f, -0.6f, 0.15f, -0.05f, 0.15f, -0.25f, 1f, 0.6f, -0.2f, 0.05f, -0.2f)
            Motif.HEART -> {
                s.moveTo(x, y + r * 0.9f)
                s.cubicTo(x - r * 1.6f, y - r * 0.2f, x - r * 0.6f, y - r * 1.3f, x, y - r * 0.35f)
                s.cubicTo(x + r * 0.6f, y - r * 1.3f, x + r * 1.6f, y - r * 0.2f, x, y + r * 0.9f)
                cv.drawPath(s, p)
            }
            Motif.DOT -> cv.drawCircle(x, y, r * 0.7f, p)
        }
    }
}

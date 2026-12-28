package com.example.notiftiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.sin

// The Flower button and its menu: icon, colours, bubble shape and how it opens.
object FlowerStyle {
    class Look(val name: String, val petal: Int, val centre: Int, val glyph: Int)

    private fun c(v: Long) = v.toInt()

    val THEMES = listOf(
        Look("Sakura", c(0xFFFFC2D6), c(0xFFD6457A), c(0xFF4A0E25)),
        Look("Ocean", c(0xFF14566A), c(0xFF22D3EE), c(0xFFFFFFFF)),
        Look("Sunset", c(0xFFFB923C), c(0xFFBE185D), c(0xFFFFFFFF)),
        Look("Galaxy", c(0xFF2E2470), c(0xFF8B9CFF), c(0xFFFFFFFF)),
        Look("Forest", c(0xFF1E4A2E), c(0xFF4ADE80), c(0xFFFFFFFF)),
        Look("Gold", c(0xFF2A2412), c(0xFFD4A017), c(0xFFFFD700)),
        Look("Snow", c(0xFFFFFFFF), c(0xFF3B82F6), c(0xFF111827))
    )

    val ICONS = listOf("Flower", "Flower (8 petals)", "Dot", "Star", "Heart", "Grid of dots", "Plus", "Theme picture")
    const val THEME_ICON = 7
    val OPENS = listOf("Small circle", "Big circle", "Half circle", "Square", "Heart", "Grid")

    // Kept with the other settings, so backup and restore include them
    private fun sp(c: Context) = c.getSharedPreferences("nt", Context.MODE_PRIVATE)
    fun themeNo(c: Context) = sp(c).getInt("flower_theme", 0).coerceIn(0, THEMES.size - 1)
    fun follows(c: Context) = sp(c).getBoolean("flower_follow", false)
    fun setFollow(c: Context, v: Boolean) = sp(c).edit().putBoolean("flower_follow", v).apply()
    fun setCentre(c: Context, v: Int) = sp(c).edit().putInt("flower_centre", v).apply()
    // "Match widget theme": bubbles in the widget's circle colour, the centre in its accent
    fun theme(c: Context): Look {
        if (!follows(c)) return THEMES[themeNo(c)]
        val accent = sp(c).getInt("flower_centre", Prefs.accent(c)) or 0xFF000000.toInt()
        val circle = Prefs.storedCircle(c)
        val petal = if ((circle ushr 24) < 0x10) accent else circle
        val light = Color.red(petal) * 299 + Color.green(petal) * 587 + Color.blue(petal) * 114 > 150000
        return Look("Widget theme", petal, accent, if (light) Color.BLACK else Color.WHITE)
    }
    fun setTheme(c: Context, v: Int) = sp(c).edit().putInt("flower_theme", v).putBoolean("flower_follow", false).apply()

    // The picture on one bubble: the person's own, else the widget's emoji for that item, else the usual one
    fun ownGlyph(c: Context, k: String): String = sp(c).getString("flower_glyph_$k", "") ?: ""
    fun setOwnGlyph(c: Context, k: String, v: String) = sp(c).edit().putString("flower_glyph_$k", v).apply()
    // Pictures that belong to the theme: the flower button, and the bubbles for
    // record, note, inbox, where to, edit, settings, clear all, refresh
    private val BUTTON = mapOf("Auto" to "🌸", "Midnight" to "🌙", "Ocean" to "🐚", "Forest" to "🌲", "Sunset" to "🌅",
        "Rose" to "🌹", "Light" to "💡", "AMOLED" to "🌑", "Lavender" to "🪻", "Mint" to "🌿", "Coffee" to "☕",
        "Neon" to "⚡", "Candy" to "🍭", "Slate" to "🪨", "Crimson" to "🔥", "Gold" to "👑", "Sky" to "☁️",
        "Sand Ice" to "🏖️", "Cyber" to "🤖", "Aurora Space" to "🌌", "Cherry Berry Lemon Melon" to "🍒", "Graphite" to "✏️", "Ember" to "🌋",
        "Plum" to "🍇", "Olive" to "🫒", "Teal" to "🐬", "Peach" to "🍑", "Paper" to "📜", "Ink" to "🖋️",
        "Synthwave" to "🕹️", "Sakura" to "🌸", "Galaxy" to "🪐", "Valentine" to "💝", "Royal" to "⚜️", "Lotus Autumn" to "🪷",
        "Berry" to "🫐", "Lemon" to "🍋", "Ice" to "❄️", "Autumn" to "🍁", "Space" to "🚀", "Melon" to "🍉")
    private val ORDER = listOf("w_mic", "w_note", "w_title", "w_where", "w_edit", "w_gear", "w_clear", "w_refresh")
    private val SETS = listOf(
        "Coffee Peach Olive Plum Cherry" to "🎙️ 🧾 🛎️ 📍 ✏️ ⚙️ 🧽 🫖",
        "Ocean Teal Sky Sand" to "🎙️ 📝 📬 🧭 ✏️ ⚙️ 🌊 🌀",
        "Forest Mint Rose Lavender Sakura Lotus" to "🎙️ 📝 📬 🗺️ ✏️ ⚙️ 🍂 🔄",
        "Midnight AMOLED Galaxy Aurora" to "🎙️ 📝 📬 🔭 ✏️ ⚙️ ☄️ 🌀",
        "Neon Cyber Synthwave Slate Graphite" to "🎤 💾 📥 📍 ⌨️ ⚙️ ⚡ 🔁",
        "Gold Royal Crimson Ember Valentine" to "🎙️ 📜 💌 📍 🪶 ⚙️ 🧹 ♻️",
        "Candy" to "🎤 📝 📬 📍 🖍️ ⚙️ ✨ 🔄")
    fun pictures(c: Context): String = sp(c).getString("flower_pics", "") ?: ""
    fun setPictures(c: Context, theme: String) = sp(c).edit().putString("flower_pics", theme).apply()
    private fun themePicture(c: Context, k: String): String {
        val name = pictures(c)
        val set = SETS.firstOrNull { name in it.first.split(" ") } ?: return ""
        return set.second.split(" ").getOrElse(ORDER.indexOf(k)) { "" }
    }
    fun noBubbles(c: Context) = sp(c).getBoolean("flower_nobubbles", false)
    fun setNoBubbles(c: Context, v: Boolean) = sp(c).edit().putBoolean("flower_nobubbles", v).apply()

    fun glyph(c: Context, k: String, usual: String): String {
        val widgetKey = mapOf("w_mic" to "mic", "w_note" to "note", "w_clear" to "clear", "w_edit" to "edit",
            "w_gear" to "gear", "w_where" to "pin")[k]
        return ownGlyph(c, k).ifEmpty { themePicture(c, k) }.ifEmpty { widgetKey?.let { Prefs.emojiOf(c, it) }.orEmpty().ifEmpty { usual } }
    }
    fun shape(c: Context) = sp(c).getInt("flower_shape", 0)
    fun setShape(c: Context, v: Int) = sp(c).edit().putInt("flower_shape", v).apply()
    fun iconNo(c: Context) = sp(c).getInt("flower_icon", 0).coerceIn(0, ICONS.size - 1)
    fun setIcon(c: Context, v: Int) = sp(c).edit().putInt("flower_icon", v).apply()
    fun openNo(c: Context) = sp(c).getInt("flower_open", 0).coerceIn(0, OPENS.size - 1)
    fun setOpen(c: Context, v: Int) = sp(c).edit().putInt("flower_open", v).apply()

    // What the person ticked to be inside the flower (null = never chosen: the flower shows everything, the widget keeps it all)
    private fun chosen(c: Context): Set<String>? = sp(c).getString("flower_inside", null)?.split(",")?.filter { it.isNotEmpty() }?.toSet()
    fun isInside(c: Context, k: String): Boolean = chosen(c)?.contains(k) ?: (k != "w_refresh")
    /** alpha244: ticks one new item, keeping what was ticked (or the usual set). */
    fun addInside(c: Context, k: String) {
        val cur = chosen(c) ?: (listOf("mic", "note", "title", "where", "edit", "gear", "clear").map { "w_$it" } +
            (0 until Prefs.QUICK_SLOTS).map { "q$it" } + (0 until Prefs.DIAL_SLOTS).map { "d$it" }).toSet()
        setInside(c, (cur + k).toList())
    }
    fun setInside(c: Context, v: List<String>) = sp(c).edit().putString("flower_inside", v.joinToString(",")).apply()

    /** True when [k] was ticked into a flower that is on the widget: the widget then does not draw it a second time. */
    fun takes(c: Context, k: String): Boolean = chosen(c)?.contains(k) == true && Prefs.showItem(c, "w_flower") &&
        (1..4).any { Prefs.shapeOn(c, it) && "w_flower" in Prefs.shapeParts(c, it) }

    /** The picture of the flower button, in the chosen style and theme colours. */
    fun icon(c: Context): Bitmap {
        val t = theme(c)
        val b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = t.petal
        fun dot(x: Float, y: Float, r: Float) = cv.drawCircle(x, y, r, p)
        fun petals(n: Int, dist: Float, r: Float) {
            for (i in 0 until n) {
                val a = 2 * Math.PI * i / n
                dot(96f + dist * cos(a).toFloat(), 96f + dist * sin(a).toFloat(), r)
            }
        }
        fun middle() {
            p.color = t.centre
            dot(96f, 96f, 38f)
            p.color = Color.WHITE
            dot(96f, 96f, 13f)
        }
        when (iconNo(c)) {
            0 -> { petals(6, 54f, 38f); middle() }
            1 -> { petals(8, 60f, 30f); middle() }
            2 -> { dot(96f, 96f, 80f); middle() }
            3 -> {
                val path = Path()
                for (i in 0 until 10) {
                    val a = Math.PI / 5 * i - Math.PI / 2
                    val r = if (i % 2 == 0) 92f else 44f
                    val x = 96f + r * cos(a).toFloat()
                    val y = 100f + r * sin(a).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                cv.drawPath(path, p)
            }
            4 -> {
                val path = Path()
                path.moveTo(96f, 172f)
                path.cubicTo(-40f, 80f, 40f, -10f, 96f, 52f)
                path.cubicTo(152f, -10f, 232f, 80f, 96f, 172f)
                cv.drawPath(path, p)
            }
            5 -> for (x in 0 until 3) for (y in 0 until 3) {
                p.color = if (x == 1 && y == 1) t.centre else t.petal
                dot(36f + 60f * x, 36f + 60f * y, 24f)
            }
            THEME_ICON -> {
                val e = BUTTON[pictures(c)] ?: "🌸"
                p.textSize = 150f
                p.textAlign = Paint.Align.CENTER
                p.color = t.petal
                val fm = p.fontMetrics
                cv.drawText(e, 96f, 96f - (fm.ascent + fm.descent) / 2f, p)
            }
            else -> {
                dot(96f, 96f, 88f)
                p.color = t.centre
                cv.drawRoundRect(82f, 44f, 110f, 148f, 14f, 14f, p)
                cv.drawRoundRect(44f, 82f, 148f, 110f, 14f, 14f, p)
            }
        }
        // The theme's touch on the flower button too
        cv.save(); cv.scale(1.2f, 1.2f); ThemeArt.accent(c, cv, false); cv.restore()
        return b
    }
}

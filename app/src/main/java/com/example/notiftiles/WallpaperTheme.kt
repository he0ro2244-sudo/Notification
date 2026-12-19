package com.example.notiftiles

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Color

/**
 * Colours taken from the phone's wallpaper, always kept readable: the widget background is a dark tint of the wallpaper colour that is
 * pushed away from the wallpaper until it stands out from it (a black wallpaper never gives a black widget), the text is light on it, and the
 * accent / icon colour is moved lighter or darker until it reads well on that background. Shape and font are left as the person set them.
 */
object WallpaperTheme {
    private const val MIN_BG_VS_WALLPAPER = 1.8   // the widget background must differ from the wallpaper by at least this contrast ratio
    private const val MIN_ACCENT_ON_BG = 4.5      // accent / icons on the widget background (readable text level)

    private fun lum(c: Int): Double {
        fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch(Color.red(c)) + 0.7152 * ch(Color.green(c)) + 0.0722 * ch(Color.blue(c))
    }

    fun ratio(a: Int, b: Int): Double {
        val la = lum(a); val lb = lum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Moves [fg] lighter (or darker when [lighter] is false) in small steps until it reaches [min] contrast against [bg]. */
    fun ensure(fg: Int, bg: Int, min: Double, lighter: Boolean): Int {
        if (ratio(fg, bg) >= min) return fg
        val hsv = FloatArray(3)
        Color.colorToHSV(fg, hsv)
        for (i in 1..60) {
            if (lighter) { hsv[2] = minOf(1f, hsv[2] + 0.015f); hsv[1] = maxOf(0f, hsv[1] - 0.008f) }
            else hsv[2] = maxOf(0f, hsv[2] - 0.015f)
            val c = Color.HSVToColor(hsv)
            if (ratio(c, bg) >= min) return c
        }
        return if (lighter) Color.WHITE else Color.BLACK
    }

    /** The wallpaper's main colours (primary, secondary, tertiary), or null when the phone does not give them. */
    private fun colors(c: Context): IntArray? = try {
        val wc = WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        if (wc == null) null else intArrayOf(
            wc.primaryColor.toArgb(),
            wc.secondaryColor?.toArgb() ?: wc.primaryColor.toArgb(),
            wc.tertiaryColor?.toArgb() ?: wc.primaryColor.toArgb()
        )
    } catch (e: Exception) { null }

    /** True when the wallpaper is dark, false when it is light, null when the phone does not tell. Used for text that sits straight on the wallpaper. */
    fun isDark(c: Context): Boolean? {
        val cs = colors(c) ?: return null
        var l = 0.0
        for (x in cs) l += Color.luminance(x)
        return l / cs.size < 0.45
    }

    private const val INK_LIGHT = 0xFFF2F2F5.toInt()
    private const val INK_DARK = 0xFF1B1B1F.toInt()

    /** Average of the wallpaper's colours, or null when the phone does not give them. */
    private fun wallAvg(c: Context): Int? {
        val cs = colors(c) ?: return null
        var r = 0; var g = 0; var b = 0
        for (x in cs) { r += Color.red(x); g += Color.green(x); b += Color.blue(x) }
        return Color.rgb(r / cs.size, g / cs.size, b / cs.size)
    }

    /**
     * Auto text colour. The phone only tells the wallpaper's three main colours, not what is behind the widget, so Auto picks the ink
     * (light or dark) that reads best on the WORST of them: a wallpaper that is dark in one place and bright in another gets light text
     * rather than text that vanishes on the dark part. A solid widget uses its own colour. Mode 1 / 2 in Settings force light / dark.
     */
    /** What the text can sit on: the widget colour mixed with each of the wallpaper's main colours (just the widget colour when it is solid). */
    /**
     * The system's own verdict on the whole wallpaper: true = a dark wallpaper (light text reads), false = a light one, null = it does not say.
     * The three main colours are the vivid ones (orange, pink, purple) and leave out a big dark area, so they can make a dark wallpaper look bright.
     */
    private fun systemSaysDark(c: Context): Boolean? {
        try {
            val wc = WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return null
            val h = wc.colorHints
            if (h and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0) return false
            if (h and WallpaperColors.HINT_SUPPORTS_DARK_THEME != 0) return true
        } catch (e: Throwable) { }
        return null
    }

    /** The translucent dark plate drawn behind the clock / weather / date shapes while Auto is unsure: light text on it reads on any wallpaper. */
    const val BACKING = 0x80000000.toInt()

    /**
     * True when Auto cannot trust its own guess about a see-through widget: the system does not say the wallpaper is dark, and the wallpaper's
     * main colours are not all clearly bright (so it is not clearly light either), or the two disagree. The shapes then get a translucent dark plate
     * and light text, which reads on a dark and on a bright wallpaper alike. Never in Always light / Always dark, nor when Auto is off.
     */
    fun unsure(c: Context): Boolean {
        if (!Prefs.textAuto(c) || Prefs.textAutoMode(c) != 0) return false
        if (Color.alpha(Prefs.widgetBgArgb(c)) / 255.0 >= 0.5) return false
        if (systemSaysDark(c) == true) return false
        val main = colors(c)
        val bright = main != null && main.all { lum(it) > 0.5 }
        return !bright
    }

    private fun backdrops(c: Context): List<Int> {
        // Always light / Always dark: the text sits on something dark / light by your choice, so a colour that would not read on it is swapped
        when (Prefs.textAutoMode(c)) { 1 -> return listOf(0xFF101014.toInt()); 2 -> return listOf(0xFFF2F2F5.toInt()) }
        val wb = Prefs.widgetBgArgb(c)
        val a = Color.alpha(wb) / 255.0
        fun mix(f: Int, w: Int) = (f * a + w * (1 - a)).toInt().coerceIn(0, 255)
        // Unsure: the shapes get a dark plate, so the text sits on something dark
        if (unsure(c)) return listOf(0xFF101014.toInt())
        // A see-through widget on a wallpaper the system calls dark: the text sits on something dark
        if (a < 0.5) {
            val says = systemSaysDark(c)
            if (says == true) return listOf(0xFF101014.toInt())
            if (says == null) {
                // The system does not say. A see-through widget gets light text unless every main wallpaper colour is clearly bright
                // (the vivid colours alone say little about a wallpaper with big dark areas). "Always dark" is for a light wallpaper.
                val main = colors(c)
                if (main == null || !main.all { lum(it) > 0.5 }) return listOf(0xFF101014.toInt())
            }
        }
        val cs = if (a < 0.98) colors(c) else null
        if (cs == null) return listOf(wb or 0xFF000000.toInt())
        return cs.map { w -> Color.rgb(mix(Color.red(wb), Color.red(w)), mix(Color.green(wb), Color.green(w)), mix(Color.blue(wb), Color.blue(w))) }
    }

    /** What Auto sees right now, in words, for Settings > Text colours: so a wrong colour can be traced instead of guessed. */
    fun describe(c: Context): String {
        val cs = try { colors(c) } catch (e: Throwable) { null }
        val wb = Prefs.widgetBgArgb(c)
        fun hex(v: Int) = String.format("#%06X", v and 0xFFFFFF)
        val sb = StringBuilder()
        sb.append("Auto is ").append(if (Prefs.textAuto(c)) "ON" else "OFF").append(", mode: ")
            .append(when (Prefs.textAutoMode(c)) { 1 -> "always light"; 2 -> "always dark"; else -> "by wallpaper" }).append(".\n")
        sb.append("The system calls the wallpaper: ").append(when (systemSaysDark(c)) { true -> "dark"; false -> "light"; null -> "not said" }).append(".\n")
        sb.append("Auto unsure (light text): ").append(if (unsure(c)) "yes" else "no").append(", dark plate switch: ").append(if (Prefs.autoPlate(c)) "on" else "off").append(".\n")
        sb.append("Wallpaper colours from the phone: ").append(if (cs == null) "NONE (Auto cannot see the wallpaper)" else cs.joinToString(", ") { hex(it) }).append(".\n")
        sb.append("Widget colour ").append(hex(wb)).append(" at ").append(Color.alpha(wb) * 100 / 255).append("%.\n")
        sb.append("Colours set for clock / weather / date / merged shape: ")
            .append(listOf("clock", "weather", "date", "merge").joinToString(" / ") { k -> Prefs.partColor(c, k).let { if (it == 0) "none" else hex(it) } }).append(".\n")
        sb.append("Picked text colour: ").append(Prefs.textColor(c).let { if (it == 0) "none" else hex(it) }).append(". Auto text colour now: ")
            .append(if (autoInk(c) == INK_LIGHT) "light" else "dark").append(".")
        return sb.toString()
    }

    fun autoInk(c: Context): Int {
        when (Prefs.textAutoMode(c)) { 1 -> return INK_LIGHT; 2 -> return INK_DARK }
        val backs = backdrops(c)
        val light = backs.minOf { ratio(INK_LIGHT, it) }
        val dark = backs.minOf { ratio(INK_DARK, it) }
        return if (light >= dark) INK_LIGHT else INK_DARK
    }

    /**
     * Safety net for text that sits straight on a see-through widget: a colour (even one picked for a single part, or left over from a
     * theme) that would be hard to read on the wallpaper (contrast under 3) is replaced by the automatic light / dark ink, keeping its
     * transparency. Works for a see-through widget (the wallpaper behind) and for a solid one (its own colour). Only while Auto is on; a readable colour is never touched.
     */
    fun readable(c: Context, color: Int): Int {
        if (color == 0 || !Prefs.textAuto(c)) return color
        val opaque = color or 0xFF000000.toInt()
        if (backdrops(c).minOf { ratio(opaque, it) } >= 3.0) return color
        return (autoInk(c) and 0xFFFFFF) or (color and 0xFF000000.toInt())
    }

    private var inkListener: WallpaperManager.OnColorsChangedListener? = null

    /** Called from the always-running notification service: redraws the widget the moment the wallpaper changes (Android 8.1+). */
    fun watch(c: Context) {
        if (inkListener != null) return
        try {
            val app = c.applicationContext
            val l = WallpaperManager.OnColorsChangedListener { _, _ ->
                try { refreshIfChanged(app) } catch (e: Throwable) { }
            }
            WallpaperManager.getInstance(app).addOnColorsChangedListener(l, android.os.Handler(android.os.Looper.getMainLooper()))
            inkListener = l
        } catch (e: Throwable) { }
    }

    private fun signature(cs: IntArray): String = cs.joinToString(",") { Integer.toHexString(it) }

    /** Builds the readable theme for these wallpaper colours. */
    fun build(c: Context, cs: IntArray): Themes.Theme {
        val wall = cs[0]
        val hsv = FloatArray(3)
        Color.colorToHSV(wall, hsv)
        // A dark tint of the wallpaper colour (not too grey when the wallpaper is colourful, never pure black)
        val base = Color.HSVToColor(floatArrayOf(hsv[0], minOf(hsv[1], 0.55f), 0.26f))
        val wallDarker = lum(wall) > lum(base)
        // Stand out from the wallpaper: lighter when the wallpaper is dark (black wallpaper), darker when it is bright
        val bg = ensure(base, wall, MIN_BG_VS_WALLPAPER, !wallDarker)
        val bgLum = lum(bg)
        val lightText = bgLum < 0.4
        // Accent: the wallpaper's secondary colour, made readable on the background
        val accent = ensure(cs[1], bg, MIN_ACCENT_ON_BG, lightText)
        // Circles: the background moved a little away from itself, so they show on it
        val circle = FloatArray(3).let { h ->
            Color.colorToHSV(bg, h)
            h[2] = if (lightText) minOf(1f, h[2] + 0.12f) else maxOf(0f, h[2] - 0.12f)
            Color.HSVToColor(h)
        }
        val full = 0xFF000000.toInt()
        return Themes.Theme(
            "Wallpaper", bg or full, full, 50, bg or full, 90, accent or full,
            icon = accent or full, font = Prefs.fontFamily(c), shape = Prefs.shape(c),
            circle = circle or full, bw = Prefs.borderWidth(c), bc = accent or full
        )
    }

    /** Applies the wallpaper colours now. False when the phone gave no wallpaper colours. */
    fun apply(c: Context): Boolean {
        val cs = colors(c) ?: return false
        val t = build(c, cs)
        Themes.apply(c, t)
        // Text is light or dark on the new background, never the colour of the wallpaper
        Prefs.setTextColor(c, if (lum(t.widget) < 0.4) 0xFFF5F5F5.toInt() else 0xFF1A1A1A.toInt())
        Prefs.setWallpaperSig(c, signature(cs))
        return true
    }

    /** With "Follow the wallpaper" on: applies the colours again when the wallpaper changed. Cheap when nothing changed. */
    fun refreshIfChanged(c: Context) {
        val cs = colors(c) ?: return
        val sig = signature(cs)
        // Auto text colour: a new wallpaper means the text may need to flip light / dark
        if (Prefs.textAuto(c) && sig != Prefs.textAutoSig(c)) {
            Prefs.setTextAutoSig(c, sig)
            TilesWidget.rebuildAll(c)
        }
        if (!Prefs.wallpaperMatch(c)) return
        if (sig == Prefs.wallpaperSig(c)) return
        apply(c)
        TilesWidget.rebuildAll(c)
    }
}

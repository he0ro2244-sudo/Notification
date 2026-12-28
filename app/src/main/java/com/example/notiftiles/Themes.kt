package com.example.notiftiles

import android.content.Context

// The built-in themes (colours, icons, font, shape, circles, borders) and the automatic day / night switch.
object Themes {
    private fun c(v: Long) = v.toInt()

    class Theme(
        val name: String, val panel: Int, val scrim: Int, val scrimA: Int,
        val widget: Int, val widgetA: Int, val accent: Int,
        // extras: icon colour, font, shape (index in Look.SHAPES), circle colour, border thickness + colour
        val icon: Int = 0, val font: String = "sans-serif", val shape: Int = 0,
        val circle: Int = 0, val bw: Int = 0, val bc: Int = 0,
        // optional emoji icons: note, mic, reset, clear all, pencil (null = leave the emoji as they are)
        val emoji: List<String>? = null
    )

    val LIST = listOf(
        Theme("Auto", 0, c(0xFF000000), 40, 0, 93, c(0xFF3B82F6)),
        Theme("Midnight", c(0xFF0B1020), c(0xFF000000), 55, c(0xFF0B1020), 90, c(0xFF60A5FA),
            icon = c(0xFF60A5FA), font = "sans-serif-medium", shape = 14, circle = c(0xFF16203A), bw = 1, bc = c(0xFF60A5FA)),
        Theme("Ocean", c(0xFF0F3D4C), c(0xFF04202A), 50, c(0xFF0F3D4C), 90, c(0xFF22D3EE),
            icon = c(0xFF22D3EE), font = "sans-serif-light", shape = 20, circle = c(0xFF14566A), bw = 1, bc = c(0xFF22D3EE)),
        Theme("Forest", c(0xFF14301F), c(0xFF05140A), 50, c(0xFF14301F), 90, c(0xFF4ADE80),
            icon = c(0xFF4ADE80), font = "serif", shape = 4, circle = c(0xFF1E4A2E), bw = 1, bc = c(0xFF4ADE80)),
        Theme("Sunset", c(0xFF3B1D2A), c(0xFF1A0A12), 50, c(0xFF3B1D2A), 90, c(0xFFFB923C),
            icon = c(0xFFFB923C), font = "casual", shape = 18, circle = c(0xFF5A2D40)),
        Theme("Rose", c(0xFFFCE7F3), c(0xFF000000), 30, c(0xFFFCE7F3), 92, c(0xFFDB2777),
            icon = c(0xFFDB2777), font = "sans-serif", shape = 10, circle = c(0xFFF9C9E1), bw = 1, bc = c(0xFFDB2777)),
        Theme("Light", c(0xFFFFFFFF), c(0xFF000000), 30, c(0xFFFFFFFF), 92, c(0xFF3B82F6),
            icon = c(0xFF3B82F6), font = "sans-serif", shape = 15, circle = c(0xFFEEF2F7), bw = 1, bc = c(0xFFD0D5DD)),
        Theme("AMOLED", c(0xFF000000), c(0xFF000000), 60, c(0xFF000000), 100, c(0xFFA78BFA),
            icon = c(0xFFA78BFA), font = "sans-serif-condensed", shape = 21, circle = c(0xFF121212), bw = 1, bc = c(0xFFA78BFA)),
        Theme("Lavender", c(0xFFEDE9FE), c(0xFF000000), 30, c(0xFFEDE9FE), 92, c(0xFF7C3AED),
            icon = c(0xFF7C3AED), font = "sans-serif", shape = 10, circle = c(0xFFDDD6FE), bw = 1, bc = c(0xFF7C3AED)),
        Theme("Mint", c(0xFFD1FAE5), c(0xFF000000), 30, c(0xFFD1FAE5), 92, c(0xFF059669),
            icon = c(0xFF059669), font = "sans-serif-light", shape = 4, circle = c(0xFFA7F3D0), bw = 1, bc = c(0xFF059669)),
        Theme("Coffee", c(0xFF2B1D16), c(0xFF120B08), 55, c(0xFF2B1D16), 92, c(0xFFD6A77A),
            icon = c(0xFFD6A77A), font = "cursive", shape = 12, circle = c(0xFF40291E), bw = 1, bc = c(0xFFD6A77A)),
        Theme("Neon", c(0xFF05010F), c(0xFF000000), 60, c(0xFF05010F), 96, c(0xFFFF2BD6),
            icon = c(0xFF00F5D4), font = "sans-serif-black", shape = 23, circle = c(0xFF1A0B2E), bw = 2, bc = c(0xFF00F5D4)),
        Theme("Candy", c(0xFFFFF1F2), c(0xFF000000), 25, c(0xFFFFF1F2), 94, c(0xFFFF5C8A),
            icon = c(0xFFFF5C8A), font = "casual", shape = 9, circle = c(0xFFFFD6E0), bw = 2, bc = c(0xFFFF5C8A),
            emoji = listOf("🍬", "🎤", "✨", "🧁", "🖍️")),
        Theme("Slate", c(0xFF1E293B), c(0xFF0B1220), 50, c(0xFF1E293B), 92, c(0xFF94A3B8),
            icon = c(0xFF94A3B8), font = "sans-serif-condensed", shape = 1, circle = c(0xFF334155), bw = 1, bc = c(0xFF94A3B8)),
        Theme("Crimson", c(0xFF1A0507), c(0xFF000000), 55, c(0xFF1A0507), 94, c(0xFFEF4444),
            icon = c(0xFFEF4444), font = "sans-serif-medium", shape = 17, circle = c(0xFF3B0D12), bw = 1, bc = c(0xFFEF4444)),
        Theme("Gold", c(0xFF14110A), c(0xFF000000), 55, c(0xFF14110A), 95, c(0xFFFFD700),
            icon = c(0xFFFFD700), font = "serif", shape = 19, circle = c(0xFF2A2412), bw = 2, bc = c(0xFFFFD700),
            emoji = listOf("⭐", "🎙️", "💫", "🧹", "🪄")),
        Theme("Sky", c(0xFFE0F2FE), c(0xFF000000), 30, c(0xFFE0F2FE), 92, c(0xFF0284C7),
            icon = c(0xFF0284C7), font = "sans-serif", shape = 15, circle = c(0xFFBAE6FD), bw = 1, bc = c(0xFF0284C7)),
        Theme("Sand", c(0xFFF5EBDD), c(0xFF000000), 30, c(0xFFF5EBDD), 93, c(0xFFB45309),
            icon = c(0xFFB45309), font = "serif", shape = 18, circle = c(0xFFE8D5B7), bw = 1, bc = c(0xFFB45309)),
        Theme("Cyber", c(0xFF0A0F1F), c(0xFF000000), 60, c(0xFF0A0F1F), 95, c(0xFF22D3EE),
            icon = c(0xFFA3E635), font = "monospace", shape = 23, circle = c(0xFF111B33), bw = 1, bc = c(0xFFA3E635)),
        Theme("Aurora", c(0xFF0B1B2B), c(0xFF04101B), 55, c(0xFF0B1B2B), 92, c(0xFF4ADE80),
            icon = c(0xFFA78BFA), font = "sans-serif-light", shape = 20, circle = c(0xFF12304A), bw = 1, bc = c(0xFFA78BFA)),
        Theme("Cherry", c(0xFF2A0A18), c(0xFF14040C), 55, c(0xFF2A0A18), 92, c(0xFFF472B6),
            icon = c(0xFFF472B6), font = "cursive", shape = 9, circle = c(0xFF4A1230), bw = 1, bc = c(0xFFF472B6),
            emoji = listOf("📝", "🎤", "🔄", "🗑️", "✏️")),
        Theme("Graphite", c(0xFF18181B), c(0xFF000000), 55, c(0xFF18181B), 93, c(0xFFFB923C),
            icon = c(0xFFFB923C), font = "sans-serif-medium", shape = 22, circle = c(0xFF27272A), bw = 1, bc = c(0xFFFB923C)),
        // New themes go at the end, so the saved day / night choices above keep pointing to the same themes
        Theme("Ember", c(0xFF2A1208), c(0xFF000000), 55, c(0xFF2A1208), 93, c(0xFFF97316),
            icon = c(0xFFFDBA74), font = "sans-serif-medium", shape = 17, circle = c(0xFF3F1C0E), bw = 1, bc = c(0xFFF97316)),
        Theme("Plum", c(0xFF1F1030), c(0xFF0A0415), 55, c(0xFF1F1030), 92, c(0xFFC084FC),
            icon = c(0xFFC084FC), font = "serif", shape = 13, circle = c(0xFF2E1846), bw = 1, bc = c(0xFFC084FC)),
        Theme("Olive", c(0xFF1F2414), c(0xFF0B0D06), 50, c(0xFF1F2414), 92, c(0xFFA3B18A),
            icon = c(0xFFA3B18A), font = "sans-serif-condensed", shape = 13, circle = c(0xFF2C331D), bw = 1, bc = c(0xFFA3B18A)),
        Theme("Teal", c(0xFF0D2F2F), c(0xFF031414), 50, c(0xFF0D2F2F), 92, c(0xFF2DD4BF),
            icon = c(0xFF5EEAD4), font = "sans-serif", shape = 16, circle = c(0xFF154848), bw = 1, bc = c(0xFF2DD4BF)),
        Theme("Peach", c(0xFFFFF4EC), c(0xFF000000), 30, c(0xFFFFF4EC), 93, c(0xFFF08A5D),
            icon = c(0xFFF08A5D), font = "sans-serif-light", shape = 0, circle = c(0xFFFFE3D1), bw = 1, bc = c(0xFFF08A5D)),
        Theme("Paper", c(0xFFFAF7F0), c(0xFF000000), 30, c(0xFFFAF7F0), 94, c(0xFF8B5E34),
            icon = c(0xFF8B5E34), font = "serif", shape = 22, circle = c(0xFFEFE8DA), bw = 1, bc = c(0xFF8B5E34)),
        Theme("Ink", c(0xFFFFFFFF), c(0xFF000000), 30, c(0xFFFFFFFF), 95, c(0xFF111111),
            icon = c(0xFF111111), font = "sans-serif-medium", shape = 16, circle = c(0xFFEDEDED), bw = 1, bc = c(0xFF111111)),
        Theme("Synthwave", c(0xFF1B0B2E), c(0xFF0A0214), 55, c(0xFF1B0B2E), 94, c(0xFFFFE066),
            icon = c(0xFFFF6AD5), font = "sans-serif-black", shape = 21, circle = c(0xFF2A1248), bw = 2, bc = c(0xFFFF6AD5)),
        Theme("Sakura", c(0xFFFFF0F5), c(0xFF000000), 30, c(0xFFFFF0F5), 93, c(0xFFD6457A),
            icon = c(0xFFD6457A), font = "sans-serif-medium", shape = 10, circle = c(0xFFFFDCE8), bw = 1, bc = c(0xFFD6457A)),
        Theme("Galaxy", c(0xFF100A2A), c(0xFF000000), 55, c(0xFF100A2A), 93, c(0xFF8B9CFF),
            icon = c(0xFF8B9CFF), font = "sans-serif-medium", shape = 8, circle = c(0xFF1D1548), bw = 1, bc = c(0xFF8B9CFF)),
        Theme("Valentine", c(0xFF2B0810), c(0xFF000000), 55, c(0xFF2B0810), 93, c(0xFFFF5C7A),
            icon = c(0xFFFF5C7A), font = "sans-serif-medium", shape = 9, circle = c(0xFF4A101F), bw = 1, bc = c(0xFFFF5C7A)),
        Theme("Royal", c(0xFF0A1440), c(0xFF000000), 55, c(0xFF0A1440), 93, c(0xFFF5C542),
            icon = c(0xFFF5C542), font = "serif", shape = 11, circle = c(0xFF152260), bw = 1, bc = c(0xFFF5C542)),
        Theme("Lotus", c(0xFF0E2A26), c(0xFF000000), 55, c(0xFF0E2A26), 93, c(0xFFF9A8D4),
            icon = c(0xFFF9A8D4), font = "sans-serif-medium", shape = 16, circle = c(0xFF17423C), bw = 1, bc = c(0xFFF9A8D4)),
        Theme("Berry", c(0xFF2B0A2E), c(0xFF000000), 55, c(0xFF2B0A2E), 93, c(0xFFE879F9),
            icon = c(0xFFE879F9), font = "sans-serif-medium", shape = 13, circle = c(0xFF2B0A2E), bw = 1, bc = c(0xFFE879F9)),
        Theme("Lemon", c(0xFF2A2606), c(0xFF000000), 55, c(0xFF2A2606), 93, c(0xFFFACC15),
            icon = c(0xFFFACC15), font = "sans-serif-medium", shape = 18, circle = c(0xFF2A2606), bw = 1, bc = c(0xFFFACC15)),
        Theme("Ice", c(0xFF082433), c(0xFF000000), 55, c(0xFF082433), 93, c(0xFF7DD3FC),
            icon = c(0xFF7DD3FC), font = "sans-serif-medium", shape = 21, circle = c(0xFF082433), bw = 1, bc = c(0xFF7DD3FC)),
        Theme("Autumn", c(0xFF2E1A0B), c(0xFF000000), 55, c(0xFF2E1A0B), 93, c(0xFFEA8A3C),
            icon = c(0xFFEA8A3C), font = "sans-serif-medium", shape = 4, circle = c(0xFF2E1A0B), bw = 1, bc = c(0xFFEA8A3C)),
        Theme("Space", c(0xFF060818), c(0xFF000000), 55, c(0xFF060818), 93, c(0xFF818CF8),
            icon = c(0xFF818CF8), font = "sans-serif-medium", shape = 8, circle = c(0xFF060818), bw = 1, bc = c(0xFF818CF8)),
        Theme("Melon", c(0xFF0F2A1B), c(0xFF000000), 55, c(0xFF0F2A1B), 93, c(0xFFFB7185),
            icon = c(0xFFFB7185), font = "sans-serif-medium", shape = 16, circle = c(0xFF0F2A1B), bw = 1, bc = c(0xFFFB7185))
    )

    /**
     * A theme changes the shape and colour of all circles, the font, the letter colour and the flower's
     * pictures. Borders, backgrounds and positions stay, and a removed circle is not brought back.
     */
    /** Once: gives a theme picked earlier its panel colour and border. A see-through panel stays see-through. */
    fun syncPanel(c: Context) {
        val sp = c.getSharedPreferences("theme_sync", Context.MODE_PRIVATE)
        if (sp.getBoolean("panel", false)) return
        sp.edit().putBoolean("panel", true).apply()
        if (ThemeArt.family(c) != "coffee") return
        val name = FlowerStyle.pictures(c).ifEmpty { FlowerStyle.theme(c).name }
        val t = LIST.firstOrNull { it.name == name } ?: return
        if (t.panel != 0 && Prefs.panelBg(c).let { it == 0 || (it ushr 24) >= 0x10 }) {
            Prefs.setPanelBg(c, t.panel)
            Prefs.setBorderColor(c, t.bc)
        }
    }

    fun apply(c: Context, t: Theme) {
        // Read what is stored, not what the "circles off" switch reports
        val wasOff = Prefs.noCircles(c)
        if (wasOff) Prefs.setNoCircles(c, false)
        fun removed(v: Int) = v != 0 && (v ushr 24) < 0x10
        // A good share of the theme's accent, so the change can be seen also with its darker or paler circles
        fun mix(a: Int, b: Int): Int {
            fun part(s: Int) = (((a ushr s) and 255) * 6 + ((b ushr s) and 255) * 4) / 10
            return (255 shl 24) or (part(16) shl 16) or (part(8) shl 8) or part(0)
        }
        val circle = if (t.circle == 0) 0 else mix(t.circle, t.accent)
        Prefs.setShape(c, t.shape)
        Prefs.setMergeShape(c, -1)
        for (n in 1..4) Prefs.setShapeShape(c, n, t.shape)
        if (!removed(Prefs.circleColor(c))) Prefs.setCircleColor(c, circle)
        if (!removed(Prefs.dialCircle(c))) Prefs.setDialCircle(c, circle)
        // Circles that had their own shape or colour follow the theme too
        for (i in 0 until Prefs.DIAL_SLOTS) {
            if (!removed(Prefs.dialCircleOf(c, i))) Prefs.setDialCircleOf(c, i, 0)
            Prefs.setItemShape(c, "d$i", -1)
        }
        for (i in 0 until Prefs.QUICK_SLOTS) {
            Prefs.setQuickShape(c, i, -1)
            Prefs.setItemShape(c, "q$i", -1)
        }
        // The flower: same shape, and colours that match
        FlowerStyle.setShape(c, t.shape)
        FlowerStyle.setIcon(c, FlowerStyle.THEME_ICON)
        FlowerStyle.setFollow(c, true)
        FlowerStyle.setCentre(c, t.accent)
        FlowerStyle.setPictures(c, t.name)
        // Letters: the theme's own font, and a tint of its colour that stays readable on the circle
        Prefs.setFontFamily(c, t.font)
        val dark = circle == 0 || (((circle ushr 16) and 255) * 299 + ((circle ushr 8) and 255) * 587 + (circle and 255) * 114) < 140000
        val ink = if (t.circle == 0) 0 else mix(if (dark || removed(Prefs.dialCircle(c)) || wasOff) -1 else 0xFF000000.toInt(), t.accent)
        Prefs.setPartColor(c, "dialletter", ink)
        for (i in 0 until Prefs.DIAL_SLOTS) Prefs.setDialTextOf(c, i, 0)
        Prefs.setAccent(c, t.accent) // the count badge and buttons
        // Widget text: light on a see-through widget (wallpaper behind), else readable on the widget colour
        val onDark = Prefs.widgetAlpha(c) < 50 || Look.contrast(Prefs.widgetBgArgb(c)) == -1
        val text = if (t.circle == 0) 0 else mix(if (onDark) -1 else 0xFF000000.toInt(), t.accent)
        for (k in listOf("clock", "date", "weather", "where", "title", "clear", "note", "dialnames", "quicknames",
                "mic", "gear", "edit", "refresh", "updated", "bell")) Prefs.setPartColor(c, k, text)
        Prefs.setPartColor(c, "count", text) // alpha245: the count follows the theme, like the bell
        // Message cards and the music tile in the theme's colours (Coffee: cream cards on dark roast)
        val lightTheme = Look.contrast(t.widget or 0xFF000000.toInt()) != -1
        val card = when { t.circle == 0 -> 0; t.name == "Coffee" -> 0xFFF3E5D0.toInt(); lightTheme -> t.circle; else -> mix(t.widget, t.accent) }
        val cardInk = when { t.circle == 0 -> 0; t.name == "Coffee" -> 0xFF4A2C1A.toInt(); else -> Look.contrast(card) }
        Prefs.setCards(c, card, cardInk)
        Prefs.setMusicBgColor(c, when { t.circle == 0 -> 0; t.name == "Coffee" -> 0xFF4A2C1A.toInt(); else -> t.circle })
        Feed.useTheme(c)
        // The whole panel takes the theme's colour and border (a see-through panel stays see-through)
        if (Prefs.panelBg(c).let { it == 0 || (it ushr 24) >= 0x10 }) Prefs.setPanelBg(c, t.panel)
        Prefs.setBorderColor(c, t.bc)
        // No icons beside Inbox, Clear all and Note, and none left over from an earlier theme
        for (k in listOf("inbox", "clear", "note", "mic", "edit", "reset")) for (key in listOf(k, k + "_e")) Prefs.setEmojiOf(c, key, "")
        if (wasOff) Prefs.setNoCircles(c, true)
    }

    /** Switches to the day or night theme when the time of day calls for it (only when the change is due). */
    fun applyAuto(c: Context) {
        if (!Prefs.autoTheme(c)) return
        val day = Extras.inWindow(Extras.minutesNow(), Prefs.autoDayStart(c), Prefs.autoNightStart(c))
        val phase = if (day) 1 else 0
        if (Prefs.autoLast(c) == phase) return
        val idx = (if (day) Prefs.autoDayTheme(c) else Prefs.autoNightTheme(c)).coerceIn(0, LIST.size - 1)
        apply(c, LIST[idx])
        Prefs.setAutoLast(c, phase)
    }
}

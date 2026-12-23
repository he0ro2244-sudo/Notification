package com.example.notiftiles

import android.content.Context

// Colours and petal shape of the Flower menu (kept apart from the main widget's look).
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

    private fun sp(c: Context) = c.getSharedPreferences("flower", Context.MODE_PRIVATE)
    fun themeNo(c: Context) = sp(c).getInt("theme", 0).coerceIn(0, THEMES.size - 1)
    fun theme(c: Context) = THEMES[themeNo(c)]
    fun setTheme(c: Context, v: Int) = sp(c).edit().putInt("theme", v).apply()
    fun shape(c: Context) = sp(c).getInt("shape", 0)
    fun setShape(c: Context, v: Int) = sp(c).edit().putInt("shape", v).apply()
}

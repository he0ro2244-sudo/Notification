package com.example.notiftiles.v2

import android.content.Context

/**
 * Separate 2.0 layout storage. It never rewrites the old 1.x rows/free settings:
 * a saved v2 layout overrides them for the widget and editor until it is cleared.
 */
object LayoutStore {
    private const val PREFS = "v2_layout"
    private const val KEY_LAYOUT = "layout"

    fun load(c: Context): Layout? = try {
        LayoutCodec.decode(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LAYOUT, "") ?: "")
    } catch (e: Throwable) {
        null
    }

    fun save(c: Context, layout: Layout) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LAYOUT, LayoutCodec.encode(layout)).apply()
    }

    /** Keep neat: on by default. While on, the editor lines everything up by itself whenever it opens or something changes. */
    fun keepNeat(c: Context): Boolean = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("keep_neat", true)

    fun setKeepNeat(c: Context, on: Boolean) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("keep_neat", on).apply()
    }

    fun clear(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_LAYOUT).apply()
    }
}

package com.example.notiftiles.v3

import android.content.Context

/** Where the v3 layout is saved. Separate from the 1.x settings and the v2 store: nothing old is overwritten. */
object BoardStore {
    private const val PREFS = "v3_board"
    private const val KEY = "board"

    fun load(c: Context): Board? = try {
        Codec.decode(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "") ?: "")
    } catch (e: Throwable) {
        null
    }

    fun save(c: Context, b: Board) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, Codec.encode(b)).apply()
    }

    fun clear(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}

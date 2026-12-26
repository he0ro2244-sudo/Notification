package com.example.notiftiles.v2

/** Which saved switch of 1.x shows or hides an item (same rules as the 1.x widget). */
object Visibility {
    private val head = setOf("title", "count", "bell", "mic", "note", "clear", "edit", "gear", "music")

    fun isVisible(key: String, show: (String) -> Boolean, showItem: (String) -> Boolean, quickOn: Boolean = true): Boolean = when {
        key in setOf("clock", "weather", "date", "maps") -> show(key)
        key in head -> showItem("w_$key")
        key.matches(Regex("d\\d+")) -> show("dial")
        key.matches(Regex("q\\d+")) -> quickOn
        else -> true
    }
}

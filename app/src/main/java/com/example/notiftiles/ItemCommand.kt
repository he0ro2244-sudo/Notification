package com.example.notiftiles

/**
 * One place that understands "make <item> bigger / wider / taller / 150 / 10%" for every item (clock, weather, date,
 * merged shape, mic, notes ...). It has no Android code, so it can be tested on a computer (see ItemCommandTest).
 *
 * Rules (the same for every item):
 *  - A number alone SETS the value: "clock width 150", "set the clock to 120".   (50 to 250, 100 = as designed)
 *  - A number with an up / down word is a STEP from the current value when that is what it can only mean:
 *    "increase merged widget 10%", "make the clock bigger by 20", "wider 30". A number of 50 or more that agrees
 *    with the direction ("increase clock width 150" when it is 100) still sets, as before.
 *  - "to" / "at" always means set: "make the clock bigger to 130".
 *  - No number: one step (10) up or down.
 */
object ItemCommand {
    enum class Kind { SIZE, WIDTH, HEIGHT }

    sealed class Outcome {
        /** Values to save, one per kind. */
        data class Set(val changes: List<Pair<Kind, Int>>) : Outcome()
        /** Something to tell the person; nothing is saved. */
        data class Say(val message: String) : Outcome()
    }

    val UP = setOf("bigger", "larger", "more", "increase", "wider", "taller", "raise", "up")
    val DOWN = setOf("smaller", "less", "decrease", "narrower", "shorter", "lower", "down")
    private val WIDE = setOf("width", "wider", "narrower", "wide")
    private val TALL = setOf("height", "taller", "shorter", "tall")
    private val TRIGGER = setOf("width", "wider", "narrower", "height", "taller", "shorter", "wide", "tall", "bigger", "smaller")
    private val SHAPED = setOf("clock", "weather", "date", "merged", "music")
    const val STEP = 10
    const val MIN = 50
    const val MAX = 250

    private fun horizontal(raw: List<String>) = raw.any { it.startsWith("horiz") || it == "sideways" }
    private fun vertical(raw: List<String>) = raw.any { it.startsWith("vert") }

    /** True when the sentence is asking for a size / width / height change. [words] are spelling-corrected, [raw] are as typed. */
    fun isSizeTalk(words: List<String>, raw: List<String>, n: Int?): Boolean {
        val up = words.any { it in UP }
        val down = words.any { it in DOWN }
        if (up || down || words.any { it in TRIGGER }) return true
        return (horizontal(raw) || vertical(raw)) && n != null
    }

    /**
     * The value to save for one kind. [cur] is the value now.
     * [by] = the sentence has "by", [to] = it has "to" / "at" / "=", [step] = how far one step goes.
     */
    fun value(n: Int?, cur: Int, up: Boolean, down: Boolean, by: Boolean, to: Boolean, step: Int = STEP): Int {
        if (n == null) {
            return when {
                up -> cur + step
                down -> cur - step
                else -> cur
            }.coerceIn(MIN, MAX)
        }
        if (up == down || to) return n.coerceIn(MIN, MAX)          // no direction (or both): the number is the value
        val agrees = if (up) n > cur else n < cur                   // "bigger 150" when it is 100 means 150
        val relative = by || n < MIN || !agrees
        return when {
            !relative -> n
            up -> cur + n
            else -> cur - n
        }.coerceIn(MIN, MAX)
    }

    /** The percentage said in a sentence: "20%", "20 percent", "20 per cent". Null when there is none. */
    fun percentOf(input: String): Int? =
        Regex("(?<![0-9])([0-9]{1,3})\\s*(?:%|percent\\b|per\\s?cent\\b)").find(input.lowercase())?.groupValues?.get(1)?.toIntOrNull()

    /** [cur] moved up or down by [pct] percent of itself: 100 up 20 percent is 120, 150 down 10 percent is 135. */
    fun pctValue(cur: Int, up: Boolean, pct: Int): Int =
        Math.round(cur * (if (up) 1f + pct / 100f else 1f - pct / 100f)).coerceIn(MIN, MAX)

    /** Label for messages. */
    fun label(item: String): String = if (item == "merged") "Merged shape" else item.replaceFirstChar { it.uppercase() }

    /**
     * Decides what a size sentence does to [item] ("clock", "mic", "merged" ...). Returns null when the sentence is not a size
     * sentence. [current] gives the value now for a kind.
     */
    fun parse(words: List<String>, raw: List<String>, item: String, n: Int?, current: (Kind) -> Int): Outcome? =
        parseWith(null, words, raw, item, n, current)

    /** [pct] = the percentage said ("20%", "20 percent"), or null. With an up or down word it moves the value by that share of itself. */
    fun parseWith(pct: Int?, words: List<String>, raw: List<String>, item: String, n: Int?, current: (Kind) -> Int): Outcome? {
        if (!isSizeTalk(words, raw, n)) return null
        val up = words.any { it in UP }
        val down = words.any { it in DOWN }
        val wide = words.any { it in WIDE } || horizontal(raw)
        val tall = words.any { it in TALL } || vertical(raw)
        val hasShape = item in SHAPED
        val name = label(item)
        if ((wide && !hasShape) || (tall && !hasShape && item != "maps")) {
            return Outcome.Say("$name has no shape of its own, so only its size can change. Say \"make the $item bigger\".")
        }
        if (n == null && !up && !down) {
            return Outcome.Say("How much? For example: \"$item width 150\" or \"make the $item wider\" (50 to 250, 100 = as designed).")
        }
        val by = raw.contains("by")
        val to = raw.any { it == "to" || it == "at" }
        val out = ArrayList<Pair<Kind, Int>>()
        val percent = pct != null && up != down && !to
        fun v(k: Kind): Int = if (percent) pctValue(current(k), up, pct ?: 0) else value(n, current(k), up, down, by, to)
        if (wide) out.add(Kind.WIDTH to v(Kind.WIDTH))
        if (tall) out.add(Kind.HEIGHT to v(Kind.HEIGHT))
        if (!wide && !tall) out.add(Kind.SIZE to v(Kind.SIZE))
        return Outcome.Set(out)
    }

    fun describe(k: Kind, v: Int): String = when (k) {
        Kind.WIDTH -> "shape width $v%"
        Kind.HEIGHT -> "shape height $v%"
        Kind.SIZE -> "size $v%"
    }
}

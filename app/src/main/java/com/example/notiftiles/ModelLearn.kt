package com.example.notiftiles

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the model learns from this person. A sentence whose answer stood (the person did not press Undo) is remembered as it was
 * answered; a sentence whose answer was undone is remembered with the answer that came next (the correction), and a choice made
 * on an "which one do you mean?" question is remembered too. The three most similar remembered sentences go into the next prompt
 * as examples, so the model gets better at this person's own words. Kept on the phone, 40 at most.
 */
object ModelLearn {
    private const val MAX = 40
    private const val WINDOW_MS = 180_000L

    private class Pending(val sentence: String, val action: String, val at: Long)

    @Volatile private var pending: Pending? = null
    @Volatile private var undoneSentence: String? = null
    @Volatile private var undoneAt = 0L
    @Volatile private var askSentence: String? = null

    private fun sp(c: Context) = c.getSharedPreferences("model_learn", Context.MODE_PRIVATE)

    fun load(c: Context): List<Pair<String, String>> = try {
        val a = JSONArray(sp(c).getString("pairs", "[]") ?: "[]")
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("s") to o.getString("a") } }
    } catch (_: Throwable) { emptyList() }

    private fun add(c: Context, sentence: String, action: String) {
        val s = sentence.trim()
        if (s.isEmpty() || action.isBlank()) return
        val list = load(c).filter { !it.first.equals(s, ignoreCase = true) } + (s to action)
        val a = JSONArray()
        for ((q, r) in list.takeLast(MAX)) a.put(JSONObject().put("s", q).put("a", r))
        try { sp(c).edit().putString("pairs", a.toString()).apply() } catch (_: Throwable) { }
    }

    private fun words(s: String): Set<String> = Regex("[a-z0-9]+").findAll(s.lowercase()).map { it.value }.filter { it.length > 2 }.toSet()

    /** The remembered sentences that look most like [sentence] (shared words), best first, with the answer they got. */
    fun similar(c: Context, sentence: String, n: Int = 3): List<Pair<String, String>> {
        val w = words(sentence)
        if (w.isEmpty()) return emptyList()
        return load(c).map { p ->
            val o = words(p.first)
            val inter = w.intersect(o).size.toDouble()
            val union = w.union(o).size.toDouble().coerceAtLeast(1.0)
            p to inter / union
        }.filter { it.second >= 0.34 }.sortedByDescending { it.second }.take(n).map { it.first }
    }

    /** The model's answer to [sentence] was just applied. */
    fun done(c: Context, sentence: String, action: String) {
        val now = System.currentTimeMillis()
        val prev = pending
        if (prev != null && !prev.sentence.equals(sentence, ignoreCase = true)) add(c, prev.sentence, prev.action) // it stood
        val bad = undoneSentence
        if (bad != null && now - undoneAt < WINDOW_MS && !bad.equals(sentence, ignoreCase = true)) {
            // the previous answer was undone and this one came next: the correction
            add(c, bad, action)
            undoneSentence = null
            pending = null
            return
        }
        pending = Pending(sentence, action, now)
    }

    /** Undo was pressed: the answer just applied was not what was wanted. */
    fun onUndo() {
        val p = pending ?: return
        if (System.currentTimeMillis() - p.at < WINDOW_MS) {
            undoneSentence = p.sentence
            undoneAt = System.currentTimeMillis()
            pending = null
        }
    }

    /** The model asked "which one?" for this sentence: the button the person taps is the answer. */
    fun asked(sentence: String) { askSentence = sentence }

    /** A button of that question ran "~id|value": remember sentence -> SET id value. */
    fun chose(c: Context, command: String) {
        val s = askSentence ?: return
        askSentence = null
        val body = command.removePrefix("~")
        val id = body.substringBefore("|")
        val value = body.substringAfter("|", "")
        // the value is the sentence itself when the model gave none: keep only a value word it ends with (a colour, a number, on / off ...)
        val v = if (value.equals(s, ignoreCase = true)) valueWords(s) else value
        if (v.isBlank()) return
        add(c, s, "SET $id $v")
    }

    private fun valueWords(s: String): String {
        val last = s.trim().split(Regex("\\s+")).lastOrNull()?.lowercase()?.trim('.', '!', '?') ?: return ""
        val ok = Helper.colourOf(last) != null || last.toIntOrNull() != null || last in setOf("on", "off", "auto", "bigger", "smaller", "wider", "taller", "maximum", "minimum")
        return if (ok) last else ""
    }
}

package com.example.notiftiles

/**
 * The model as the helper's brain. Instead of rewriting a sentence for the keyword rules, it is shown a short menu of the real
 * settings (exact id, name, kind, current value) and answers with actions: SET a listed setting, ASK which of two listed settings
 * was meant, or DO a sentence for the rules to run (merging, moving, layouts, shortcuts, notes ...).
 * Nothing it says is trusted: ids must exist, a value is read by the same rules as a typed one, and reset / delete / restore are blocked.
 * Plain Kotlin, so ModelAgentTest runs it on a computer.
 */
object ModelAgent {
    /** One line of the menu: the id the model must copy, the app's own name for the setting, and what kind it is and its value now. */
    class Line(val id: String, val label: String, val note: String)

    sealed class Action {
        class Set(val id: String, val value: String) : Action()
        class Ask(val ids: List<String>, val value: String) : Action()
        class Do(val sentence: String) : Action()
    }

    private const val MAX_INPUT = 200
    private const val MAX_LINES = 3

    private val BLOCKED = setOf("confirm", "reset", "delete", "erase", "forget", "wipe", "logout", "import", "export", "restore")

    private const val SYSTEM = "You run a phone home-screen widget app. Read the request and answer with action lines only, nothing else. " +
        "SET id value: change one listed setting (value: on, off, bigger, smaller, a number, or a colour). " +
        "ASK id1,id2 value: two listed settings could be meant. " +
        "DO sentence: anything not listed (merge parts, move, layout, shortcuts, notes, themes), as one short plain sentence. " +
        "NONE: the request is not about the widget. Copy ids exactly as listed. " +
        "Parts: clock, weather, date, merged shape, mic, pencil, notes, gear, title, count, clear all, shortcut 1 to 5, pic, fast dial 1 to 5. " +
        "A DO sentence can merge parts (merge the mic and pencil horizontally in the top row), unmerge, or make a part bigger."

    private val EXAMPLES = listOf(
        "make the widget background red" to "SET widgetBg red",
        "make mic and pencil and notes one merged widget side by side" to "DO merge the mic and pencil and notes horizontally",
        "the words are too small" to "DO make the text bigger",
        "what is the capital of France" to "NONE"
    )

    private fun safe(s: String): String =
        s.replace("<|", " ").replace("|>", " ").replace(Regex("[\\r\\n]+"), " ").replace(Regex("\\s+"), " ").trim().take(MAX_INPUT)

    /** The full prompt in Qwen's chat format: the menu, the fixed examples, the corrections learned from this person, then the request. */
    fun build(sentence: String, menu: List<Line>, learned: List<Pair<String, String>>): String {
        val sb = StringBuilder()
        sb.append("<|im_start|>system\n").append(SYSTEM)
        if (menu.isNotEmpty()) {
            sb.append("\nListed settings:")
            for (l in menu.take(8)) sb.append("\n").append(safe(l.id)).append(": ").append(safe(l.label)).append(" (").append(safe(l.note)).append(")")
        }
        sb.append("<|im_end|>\n")
        for ((q, a) in EXAMPLES + learned.take(3)) {
            sb.append("<|im_start|>user\n").append(safe(q)).append("<|im_end|>\n")
            sb.append("<|im_start|>assistant\n").append(a.replace("<|", " ").replace("|>", " ").trim()).append("<|im_end|>\n")
        }
        sb.append("<|im_start|>user\n").append(safe(sentence)).append("<|im_end|>\n")
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }

    /**
     * The actions in the model's answer, checked. [resolve] turns a word into a real setting id (or null).
     * The result is only SET lines, or one ASK, or one DO: never a mix. Empty = the model had nothing usable.
     */
    fun parse(raw: String?, resolve: (String) -> String?): List<Action> {
        val text = raw?.substringBefore("<|im_end|>") ?: return emptyList()
        val all = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (all.any { it in BLOCKED }) return emptyList()
        val out = ArrayList<Action>()
        val head = Regex("^(SET|ASK|DO|NONE)\\b[:\\s]*(.*)$", RegexOption.IGNORE_CASE)
        for (line0 in text.lines()) {
            val line = line0.trim().trimStart('-', '*', '•', ' ').trim('`', '"', '\'', ' ')
            if (line.isEmpty()) continue
            val m = head.find(line) ?: continue
            val kind = m.groupValues[1].uppercase()
            val rest = m.groupValues[2].trim().trimEnd('.', '!').trim('"', '\'', '`', ' ')
            when (kind) {
                "NONE" -> return emptyList()
                "DO" -> if (rest.length in 2..120 && rest.any { it.isLetter() }) out.add(Action.Do(rest))
                "SET" -> {
                    val id = resolve(rest.substringBefore(' ').trim('`', ',', ':', '=', '"')) ?: continue
                    out.add(Action.Set(id, rest.substringAfter(' ', "").trim().take(40)))
                }
                "ASK" -> {
                    val ids = rest.substringBefore(' ').split(',', '|').mapNotNull { resolve(it.trim('`', ':', '"', ' ')) }.distinct()
                    if (ids.size >= 2) out.add(Action.Ask(ids, rest.substringAfter(' ', "").trim().take(40)))
                }
            }
            if (out.size >= MAX_LINES) break
        }
        out.firstOrNull { it is Action.Ask }?.let { return listOf(it) }
        val sets = out.filterIsInstance<Action.Set>()
        if (sets.isNotEmpty()) return sets // exact settings win over a sentence
        return listOfNotNull(out.firstOrNull { it is Action.Do })
    }
}

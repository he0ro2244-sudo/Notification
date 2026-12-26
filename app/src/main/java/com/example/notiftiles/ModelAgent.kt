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
        /** Merge parts into one shape. [parts] are names from [PARTS] (shortcut2, dial3 ...); [horiz] null = leave as is; [row] top / head / new or null. */
        class Merge(val parts: List<String>, val horiz: Boolean?, val row: String?) : Action()
        object Unmerge : Action()
        /** Read a listed setting's value back to the person (\"what is my text size?\"). Changes nothing. */
        class Query(val id: String) : Action()
    }

    /** The only part names a MERGE line may use. The model turns the person's words (\"pic\", \"notes\", \"the microphone\") into these. */
    val PARTS = setOf("clock", "weather", "date", "mic", "pencil", "notes", "gear", "title", "count", "bell", "clear", "where", "pic", "dials", "shortcuts", "icons",
        "shortcut1", "shortcut2", "shortcut3", "shortcut4", "shortcut5", "dial1", "dial2", "dial3", "dial4", "dial5")
    // A numbered one first ("fast dial 3", "shortcut 2"), then the plain words: "fast dial" / "dials" = all five circles, "shortcuts" = all the shortcuts, "icons" = mic, pencil, notes, gear
    private val PART_RE = Regex("\\b(clock|weather|date|mic|pencil|notes|gear|title|count|clear|where|pic|(?:fast\\s*)?(?:shortcut|dial)s?\\s*[1-5]|(?:fast\\s*)?dials?|shortcuts?|icons?)\\b")

    /** One part name as the model wrote it ("Fast dial 3", "dials", "shortcuts") turned into the exact name in [PARTS]. */
    fun normPart(raw: String): String {
        var s = raw.lowercase().replace(Regex("\\s+"), "").removePrefix("fast")
        s = s.replace("dials", "dial").replace("shortcuts", "shortcut").replace("icons", "icon")
        return when (s) { "dial" -> "dials"; "shortcut" -> "shortcuts"; "icon" -> "icons"; else -> s }
    }

    private const val MAX_INPUT = 300
    private const val MAX_LINES = 6

    private val BLOCKED = setOf("confirm", "reset", "delete", "erase", "forget", "wipe", "logout", "import", "export", "restore")

    private const val SYSTEM = "You run a phone home-screen widget app. Read the request and answer with action lines only, nothing else. " +
        "SET id value: change one listed setting (value: on, off, bigger, smaller, a number, or a colour). " +
        "ASK id1,id2 value: two listed settings could be meant. " +
        "MERGE parts direction row: put parts in one merged shape. direction is horizontal or vertical, row is top, inbox or new (both optional). " +
        "UNMERGE: take everything out of the merged shape. " +
        "QUERY id: the person asks what a listed setting is now. " +
        "DO sentence: anything not listed (move, layout, sizes, shortcuts, notes, themes), as one short plain sentence. " +
        "NONE: the request is not about the widget. Copy ids exactly as listed. " +
        "Parts: clock, weather, date, merged shape, mic, pencil, notes, gear, title, count, clear all, shortcut 1 to 5, pic, fast dial 1 to 5. " +
        "In MERGE write dials for all five fast-dial circles, shortcuts for all the shortcuts, icons for mic, pencil, notes and gear. " +
        "A DO sentence can make a part bigger or move it. Pic means the pic shortcut, not a background picture, unless the request says background."

    private val EXAMPLES = listOf(
        "make the widget background red" to "SET widgetBg red",
        "make mic and pencil and notes and pic one merged widget horizontally" to "MERGE mic,pencil,notes,pic horizontal",
        "put the gear and notes together in the top row" to "MERGE gear,notes top",
        "merge the fast dial shortcuts into one shape" to "MERGE dials",
        "put all my shortcuts together" to "MERGE shortcuts",
        "separate them again" to "UNMERGE",
        "how big is my text" to "QUERY fontScale",
        "change the background" to "ASK widgetBg,panelBg",
        "change the pic shortcut to an emoji and remove its shape" to "DO make the pic shortcut an emoji and remove its shape background",
        "the words are too small" to "DO make the text bigger",
        "what is the capital of France" to "NONE"
    )

    private fun safe(s: String): String =
        s.replace("<|", " ").replace("|>", " ").replace(Regex("[\\r\\n]+"), " ").replace(Regex("\\s+"), " ").trim().take(MAX_INPUT)

    /** The full prompt in Qwen's chat format: the menu, the fixed examples, the corrections learned from this person, then the request. */
    fun build(sentence: String, menu: List<Line>, learned: List<Pair<String, String>>, mistakes: List<String> = emptyList()): String {
        val sb = StringBuilder()
        sb.append("<|im_start|>system\n").append(SYSTEM)
        if (mistakes.isNotEmpty()) {
            sb.append("\nMistakes the person already reported (do not repeat them):")
            for (m in mistakes.take(2)) sb.append("\n- ").append(safe(m))
        }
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
        val head = Regex("^(SET|ASK|DO|MERGE|UNMERGE|QUERY|NONE)\\b[:\\s]*(.*)$", RegexOption.IGNORE_CASE)
        for (line0 in text.lines()) {
            val line = line0.trim().trimStart('-', '*', '•', ' ').trim('`', '"', '\'', ' ')
            if (line.isEmpty()) continue
            val m = head.find(line) ?: continue
            val kind = m.groupValues[1].uppercase()
            val rest = m.groupValues[2].trim().trimEnd('.', '!').trim('"', '\'', '`', ' ')
            when (kind) {
                "NONE" -> return emptyList()
                "UNMERGE" -> out.add(Action.Unmerge)
                "MERGE" -> {
                    val low = rest.lowercase()
                    val parts = PART_RE.findAll(low).map { normPart(it.value) }.distinct().filter { it in PARTS }.toList()
                    if (parts.isNotEmpty()) {
                        val horiz = when { Regex("\\bhorizontal").containsMatchIn(low) -> true; Regex("\\bvertical").containsMatchIn(low) -> false; else -> null }
                        val row = when { Regex("\\btop\\b").containsMatchIn(low) -> "top"; Regex("\\b(inbox|head|header)\\b").containsMatchIn(low) -> "head"
                            Regex("\\bnew\\b").containsMatchIn(low) -> "new"; else -> null }
                        out.add(Action.Merge(parts, horiz, row))
                    }
                }
                "QUERY" -> {
                    val id = resolve(rest.substringBefore(' ').trim('`', ',', ':', '=', '"')) ?: continue
                    out.add(Action.Query(id))
                }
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
        return listOfNotNull(out.firstOrNull { it is Action.Merge || it is Action.Unmerge || it is Action.Query || it is Action.Do })
    }
}

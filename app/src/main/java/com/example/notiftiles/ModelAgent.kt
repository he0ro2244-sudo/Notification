package com.example.notiftiles

/**
 * The model as the helper's brain. Instead of rewriting a sentence for the keyword rules, it is shown a short menu of the real
 * settings (exact id, name, kind, current value) and answers with actions. The DO groups (move, layout, shortcut, size, note,
 * theme) are typed: the model must name a real part / slot / value, and [ModelExec] checks every write before it happens.
 * Nothing it says is trusted: ids must exist, values must be ones the app itself can store, and reset / delete / restore are
 * blocked even when they are buried in a longer sentence. Plain Kotlin, so ModelAgentTest runs it on a computer.
 */
object ModelAgent {
    /** One line of the menu: the id the model must copy, the app's own name for the setting, and what kind it is and its value now. */
    class Line(val id: String, val label: String, val note: String)

    sealed class Action {
        class Set(val id: String, val value: String) : Action()
        class Ask(val ids: List<String>, val value: String) : Action()
        /** A short plain sentence for the old keyword rules. Only allow-listed safe rewrites get this far. */
        class Do(val sentence: String) : Action()
        /** Merge parts into one shape. [parts] are names from [PARTS]; [horiz] null = leave as is; [row] top / head / new or null. */
        class Merge(val parts: List<String>, val horiz: Boolean?, val row: String?) : Action()
        object Unmerge : Action()

        // ---- Typed DO groups. Every field is checked by ModelExec before a Prefs write is planned or made. ----

        /** Move one free-layout part to a place in dp from the widget's top-left corner. */
        data class Move(val part: String, val x: Int, val y: Int) : Action()
        /** [what] is row / visible / free / gap / direction / mergeRow; [part] is a real item or "merge"; [value] is a checked value. */
        data class Layout(val what: String, val part: String, val value: String) : Action()
        /** Shortcut slot 1..5: target is pic / emoji / name. [value] is empty for pic, an emoji, or the new name. */
        data class Shortcut(val slot: Int, val target: String, val value: String) : Action()
        /** One part's own scale, 50..250 percent. */
        data class Size(val part: String, val percent: Int) : Action()
        /** A note's text, kept exactly as typed. */
        data class AddNote(val text: String) : Action()
        /** A built-in theme for day or night. [choice] must be one of HelperSettings' real theme choices. */
        data class Theme(val phase: String, val choice: String) : Action()
        /** One panel part's animation style. [style] is a real style id from Alive.ELEMENTS, or "off". */
        data class Anim(val part: String, val style: String) : Action()
        /** Open the gallery for a real picture target: widget/dial/panel background, or the Where to? pin. */
        data class PickPhoto(val target: String) : Action()
        /** Add one installed launcher app as a shortcut tile on an existing My pages page. */
        data class PageShortcut(val page: String, val app: String) : Action()
        /** Open the existing page's shortcut picker. Used for circle shortcuts, which keep their own saved type. */
        data class OpenPage(val page: String) : Action()
    }

    /** The only part names a MERGE line may use. The model turns the person's words ("pic", "notes", "the microphone") into these. */
    val PARTS = setOf("clock", "weather", "date", "mic", "pencil", "notes", "gear", "title", "count", "clear", "where", "pic", "dials",
        "shortcut1", "shortcut2", "shortcut3", "shortcut4", "shortcut5", "dial1", "dial2", "dial3", "dial4", "dial5")
    private val PART_RE = Regex("\\b(clock|weather|date|mic|pencil|notes|gear|title|count|clear|where|pic|dials|(?:shortcut|dial)\\s*[1-5])\\b")

    private const val MAX_INPUT = 200
    private const val MAX_LINES = 3

    private val BLOCKED = setOf("confirm", "reset", "delete", "erase", "forget", "wipe", "logout", "import", "export", "restore")

    private const val SYSTEM = "You run a phone home-screen widget app. Read the request and answer with action lines only, nothing else. " +
        "SET id value: change one listed setting (value: on, off, bigger, smaller, a number, a colour, or a listed choice). " +
        "ASK id1,id2 value: two listed settings could be meant. " +
        "MERGE parts direction row: put parts in one merged shape. direction is horizontal or vertical, row is top, inbox or new (both optional). " +
        "UNMERGE: take everything out of the merged shape. " +
        "MOVE part TO x,y: put one free-layout part at x,y in dp (for example MOVE clock TO 40,72). " +
        "LAYOUT ROW item top|inbox|new, LAYOUT VISIBLE item on|off, LAYOUT FREE on|off, LAYOUT GAP merge 0-30, " +
        "LAYOUT DIRECTION horizontal|vertical, LAYOUT MERGEROW top|inbox|new. " +
        "SHORTCUT slot pic, SHORTCUT slot emoji EMOJI, SHORTCUT slot name WORDS (slot is 1-5). " +
        "SIZE part 50-250, ADD_NOTE text, THEME day|night CHOICE (a choice from the theme list). " +
        "ANIM part style: set one panel part's animation (part is open, close, note, clear, gear, refresh, mic, edit, " +
        "title, badge, row, press or list; style is off or one of that part's real styles such as spin, fade, bounce). " +
        "PICK_PHOTO target: open the gallery for widget, dial, panel or pin (the Where to? icon). " +
        "A picture in shortcut 1-5 is SHORTCUT slot pic: that opens the slot's own picker, never a background picture. " +
        "PAGE_SHORTCUT page|app: add one installed app as a shortcut tile on a listed My pages page. " +
        "OPEN_PAGE page: open that page's shortcut picker (for a circle shortcut; never change the circle itself). " +
        "DO sentence: only a short safe rewrite the rules already know, such as 'make the text bigger'. " +
        "NONE: the request is not about the widget. Copy ids, parts and choices exactly. " +
        "Parts: clock, weather, date, merged, mic, pencil, notes, gear, title, count, clear, where, pic, dials, shortcut 1 to 5, dial 1 to 5. " +
        "Pic means the pic shortcut, never a background picture, unless the request says background. " +
        "Never answer with reset, delete, erase, forget, wipe, logout, import, export, restore or confirm."

    private val EXAMPLES = listOf(
        "make the widget background red" to "SET widgetBg red",
        "make mic and pencil and notes and pic one merged widget horizontally" to "MERGE mic,pencil,notes,pic horizontal",
        "put the gear and notes together in the top row" to "MERGE gear,notes top",
        "separate them again" to "UNMERGE",
        "change the pic background" to "ASK widgetBg,panelBg",
        "move the clock to 40,72" to "MOVE clock TO 40,72",
        "put the mic in the inbox row" to "LAYOUT ROW mic inbox",
        "hide the weather" to "LAYOUT VISIBLE weather off",
        "turn free layout on" to "LAYOUT FREE on",
        "make the merged gap 8" to "LAYOUT GAP merge 8",
        "stack the merged shape" to "LAYOUT DIRECTION vertical",
        "make shortcut 2 the pic" to "SHORTCUT 2 pic",
        "use a moon emoji on shortcut 2" to "SHORTCUT 2 emoji 🌙",
        "call shortcut 3 Work" to "SHORTCUT 3 name Work",
        "make the mic 130 percent" to "SIZE mic 130",
        "note: buy milk" to "ADD_NOTE buy milk",
        "use the Light theme by day" to "THEME day Light",
        "make the mic pulse" to "ANIM mic pulse",
        "turn off the gear animation" to "ANIM gear off",
        "change the Where to? picture" to "PICK_PHOTO pin",
        "change the picture in shortcut 2" to "SHORTCUT 2 pic",
        "add shortcut WhatsApp to page Work" to "PAGE_SHORTCUT Work|WhatsApp",
        "put shortcut 1 on page Work" to "OPEN_PAGE Work",
        "the words are too small" to "DO make the text bigger",
        "what is the capital of France" to "NONE"
    )

    private fun safe(s: String): String =
        s.replace("<|", " ").replace("|> ", " ").replace("|>", " ").replace(Regex("[\\r\\n]+"), " ").replace(Regex("\\s+"), " ").trim().take(MAX_INPUT)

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
            // A learned answer is checked here too: a bad correction can teach only an action the app can really do.
            val checked = if (parse(a) { t -> HelperSettings.ENTRIES.firstOrNull { it.id.equals(t, ignoreCase = true) }?.id }.isNotEmpty()) a else "NONE"
            sb.append("<|im_start|>assistant\n").append(checked.replace("<|", " ").replace("|>", " ").trim()).append("<|im_end|>\n")
        }
        sb.append("<|im_start|>user\n").append(safe(sentence)).append("<|im_end|>\n")
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }

    /** True when a destructive word appears anywhere in the model's answer, even inside a longer sentence. */
    private fun blocked(text: String): Boolean {
        val lower = text.lowercase()
        if (lower.split(Regex("[^a-z]+")).any { it in BLOCKED }) return true
        return Regex("\\b(${BLOCKED.joinToString("|")})\\b").containsMatchIn(lower)
    }

    /** The actions in the model's answer, checked. [resolve] turns a word into a real setting id (or null). */
    fun parse(raw: String?, resolve: (String) -> String?): List<Action> {
        val text = raw?.substringBefore("<|im_end|>") ?: return emptyList()
        if (blocked(text)) return emptyList()
        val out = ArrayList<Action>()
        val head = Regex("^(SET|ASK|DO|MERGE|UNMERGE|MOVE|LAYOUT|SHORTCUT|SIZE|ADD_NOTE|THEME|ANIM|PICK_PHOTO|PAGE_SHORTCUT|OPEN_PAGE|NONE)\\b[:\\s]*(.*)$", RegexOption.IGNORE_CASE)
        for (line0 in text.lines()) {
            val line = line0.trim().trimStart('-', '*', '•', ' ').trim('`', '"', '\'', ' ')
            if (line.isEmpty()) continue
            val m = head.find(line) ?: continue
            val kind = m.groupValues[1].uppercase()
            val rest = m.groupValues[2].trim().trimEnd('.', '!').trim('"', '\'', '`', ' ')
            val action: Action? = when (kind) {
                "NONE" -> return emptyList()
                "UNMERGE" -> if (rest.isEmpty()) Action.Unmerge else null
                "MERGE" -> {
                    val low = rest.lowercase()
                    val parts = PART_RE.findAll(low).map { it.value.replace(Regex("\\s+"), "") }.distinct().filter { it in PARTS }.toList()
                    if (parts.size >= 2 && parts.all { it in PARTS }) {
                        val horiz = when { Regex("\\bhorizontal(ly)?\\b").containsMatchIn(low) -> true; Regex("\\bvertical(ly)?\\b").containsMatchIn(low) -> false; else -> null }
                        val row = when { Regex("\\btop\\b").containsMatchIn(low) -> "top"; Regex("\\b(inbox|head|header)\\b").containsMatchIn(low) -> "head"
                            Regex("\\bnew\\b").containsMatchIn(low) -> "new"; else -> null }
                        // A background picture question is never a merge, and a merge never mentions a picture to change.
                        if (!Regex("\\bbackground\\b").containsMatchIn(low)) Action.Merge(parts, horiz, row) else null
                    } else null
                }
                "MOVE" -> {
                    val r = Regex("^(.+?)\\s+(?:to\\s+)?(-?\\d+)\\s*[, ]\\s*(-?\\d+)$", RegexOption.IGNORE_CASE).find(rest)
                    val part = r?.groupValues?.get(1)?.trim()?.lowercase()?.replace(Regex("\\s+"), "")
                    val x = r?.groupValues?.get(2)?.toIntOrNull()
                    val y = r?.groupValues?.get(3)?.toIntOrNull()
                    if (part != null && x != null && y != null) Action.Move(part, x, y) else null
                }
                "LAYOUT" -> parseLayout(rest)
                "SHORTCUT" -> {
                    val r = Regex("^(\\d+)\\s+(pic|emoji|name)\\b[\\s:]*(.*)$", RegexOption.IGNORE_CASE).find(rest)
                    val slot = r?.groupValues?.get(1)?.toIntOrNull()
                    val target = r?.groupValues?.get(2)?.lowercase() ?: ""
                    val value = r?.groupValues?.get(3)?.trim().orEmpty()
                    if (slot != null) Action.Shortcut(slot, target, value) else null
                }
                "SIZE" -> {
                    val r = Regex("^(.+?)\\s+(\\d+)\\s*(?:%|percent)?$", RegexOption.IGNORE_CASE).find(rest)
                    val part = r?.groupValues?.get(1)?.trim()?.lowercase()?.replace(Regex("\\s+"), "")
                    val pct = r?.groupValues?.get(2)?.toIntOrNull()
                    if (part != null && pct != null) Action.Size(part, pct) else null
                }
                "ADD_NOTE" -> if (rest.length in 1..120 && rest.any { it.isLetterOrDigit() }) Action.AddNote(rest) else null
                "THEME" -> {
                    val r = Regex("^(day|night)?\\s*(.+)$", RegexOption.IGNORE_CASE).find(rest)
                    val phase = r?.groupValues?.get(1)?.lowercase().orEmpty().ifEmpty { "day" }
                    val choice = r?.groupValues?.get(2)?.trim().orEmpty()
                    if (choice.isNotEmpty()) Action.Theme(phase, choice) else null
                }
                "ANIM" -> {
                    val bits = rest.split(Regex("\\s+")).filter { it.isNotEmpty() }
                    if (bits.size == 2) Action.Anim(bits[0].lowercase(), bits[1].lowercase()) else null
                }
                "PICK_PHOTO" -> {
                    val target = rest.trim().lowercase()
                    if (target.isEmpty()) null else Action.PickPhoto(target)
                }
                "PAGE_SHORTCUT" -> {
                    val bits = rest.split('|', limit = 2)
                    if (bits.size == 2 && bits[0].isNotBlank() && bits[1].isNotBlank())
                        Action.PageShortcut(bits[0].trim(), bits[1].trim()) else null
                }
                "OPEN_PAGE" -> if (rest.isNotBlank()) Action.OpenPage(rest.trim()) else null
                "DO" -> if (rest.length in 2..120 && rest.any { it.isLetter() }) Action.Do(rest) else null
                "SET" -> {
                    val id = resolve(rest.substringBefore(' ').trim('`', ',', ':', '=', '"')) ?: continue
                    Action.Set(id, rest.substringAfter(' ', "").trim().take(40))
                }
                "ASK" -> {
                    val ids = rest.substringBefore(' ').split(',', '|').mapNotNull { resolve(it.trim('`', ':', '"', ' ')) }.distinct()
                    if (ids.size >= 2) Action.Ask(ids, rest.substringAfter(' ', "").trim().take(40)) else null
                }
                else -> null
            }
            if (action != null && ModelExec.valid(action)) out.add(action)
            if (out.size >= MAX_LINES) break
        }
        out.firstOrNull { it is Action.Ask }?.let { return listOf(it) }
        val sets = out.filterIsInstance<Action.Set>()
        if (sets.isNotEmpty()) return sets // exact settings win over a sentence
        return listOfNotNull(out.firstOrNull { it !is Action.Do } ?: out.firstOrNull())
    }

    private fun parseLayout(rest: String): Action? {
        val r = Regex("^(row|visible|free|gap|direction|mergerow)\\s+(.+)$", RegexOption.IGNORE_CASE).find(rest) ?: return null
        val what = r.groupValues[1].lowercase()
        val body = r.groupValues[2].trim()
        return when (what) {
            "free" -> if (body.equals("on", true) || body.equals("off", true)) Action.Layout("free", "free", body.lowercase()) else null
            "gap" -> {
                val g = Regex("^merge\\s+(\\d+)$", RegexOption.IGNORE_CASE).find(body) ?: return null
                Action.Layout("gap", "merge", g.groupValues[1])
            }
            "direction" -> if (body.equals("horizontal", true) || body.equals("vertical", true)) Action.Layout("direction", "merge", body.lowercase()) else null
            "mergerow" -> if (body in setOf("top", "inbox", "new")) Action.Layout("mergeRow", "merge", if (body == "inbox") "head" else body.lowercase()) else null
            "row" -> {
                val p = Regex("^(.+?)\\s+(top|inbox|head|new)$", RegexOption.IGNORE_CASE).find(body) ?: return null
                Action.Layout("row", p.groupValues[1].trim().lowercase(), if (p.groupValues[2].lowercase() == "inbox") "head" else p.groupValues[2].lowercase())
            }
            "visible" -> {
                val p = Regex("^(.+?)\\s+(on|off)$", RegexOption.IGNORE_CASE).find(body) ?: return null
                Action.Layout("visible", p.groupValues[1].trim().lowercase(), p.groupValues[2].lowercase())
            }
            else -> null
        }
    }
}

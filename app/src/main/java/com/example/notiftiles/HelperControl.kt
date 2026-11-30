package com.example.notiftiles

import android.content.Context

/**
 * Lets the helper change any setting in the list [HelperSettings.ENTRIES] by its name:
 *   "set the dial size to 50", "make the text size bigger", "turn the panel border off", "make the accent red",
 *   "panel background colour black", "make the widget more transparent".
 * It finds the setting whose name words are all in the sentence (small spelling mistakes are forgiven), then reads what to do:
 * a number, a bigger / smaller word, on / off, or a colour. When it is not sure it says nothing and the other helper rules go on.
 */
object HelperControl {
    private val UP = setOf("bigger", "larger", "more", "increase", "up", "wider", "taller", "raise", "higher", "grow", "enlarge", "longer", "greater",
        "boost", "stronger", "thicker", "heavier", "huge", "large", "extra", "expand", "fatter", "deeper")
    private val DOWN = setOf("smaller", "less", "decrease", "down", "lower", "shrink", "reduce", "narrower", "shorter", "tiny", "fewer", "thinner",
        "slimmer", "tighter", "little", "cut", "weaker", "lighter", "thin", "compact", "squeeze", "fainter")
    private val TOP = setOf("maximum", "biggest", "largest", "highest", "max", "full")
    private val BOTTOM = setOf("minimum", "smallest", "lowest", "min")
    private val AUTO = setOf("auto", "automatic", "default", "normal", "standard", "original", "reset")

    private fun norm(w: String): String {
        var s = w.lowercase()
        s = when (s) {
            "colour", "colours", "colors" -> "color"
            "centre" -> "center"
            "microphone" -> "mic"
            "transparency" -> "transparent"
            // Other words people use for the same thing
            "letter", "letters", "writing" -> "text"
            "fahrenheit" -> "f"
            "celsius", "centigrade" -> "c"
            "hr", "hrs", "hour", "hours" -> "hour"
            "spacing", "space", "spaces", "margin", "margins", "padding", "distance", "gaps" -> "gap"
            "scale", "dimension", "dimensions", "magnitude" -> "size"
            "card", "cards", "bubble", "bubbles" -> "tile"
            "msg", "msgs", "notification", "notifications", "notif", "notifs", "alert", "alerts", "sms", "chat", "chats" -> "message"
            "typeface", "fonts", "lettering" -> "font"
            "visible", "appear", "display", "reveal", "unhide" -> "show"
            "vanish", "conceal", "invisible", "disappear" -> "hide"
            "opaque", "opacity" -> "opacity"
            "clear", "blank" -> "clear"
            "dial", "dials", "speeddial" -> "dial"
            "shortcuts", "launcher" -> "shortcut"
            "bar", "strip", "row" -> "strip"
            "theme", "themes", "skin", "skins" -> "theme"
            "dark", "night", "evening" -> "night"
            "bright", "sunny", "morning" -> "day"
            "temp", "temperature", "degrees", "degree" -> "temperature"
            "forecast" -> "weather"
            "rounder", "roundest", "roundish", "roundness" -> "round"
            "tap", "touch", "press", "click" -> "tap"
            "swipe" -> "swipe"
            "animation", "animations", "animate", "motion", "movement", "transition", "transitions" -> "animation"
            "shade", "shading" -> "shadow"
            "bg", "backdrop", "backdrops" -> "background"
            "cog" -> "gear"
            else -> s
        }
        if (s.length > 3 && s.endsWith("s") && !s.endsWith("ss")) s = s.dropLast(1)
        return s
    }

    private fun tokens(text: String): List<String> =
        Regex("[a-z0-9]+").findAll(text.lowercase()).map { norm(it.value) }.toList()

    private fun phraseIn(sentence: List<String>, phrase: String): Boolean =
        tokens(phrase).all { p -> has(sentence, p) }

    private class Hit(val entry: HelperSettings.Entry, val inverse: Boolean, val score: Int)

    // ---- The offline ranking model: used when no setting's name appears word for word in the sentence ----
    private val NOISE = setOf("the", "a", "an", "of", "to", "and", "or", "in", "my", "me", "i", "it", "is", "for", "with", "this", "that",
        "set", "make", "change", "turn", "please", "on", "off", "can", "you", "want", "should", "be", "at", "when", "so", "now", "from", "will",
        "adjust", "modify", "switch", "put", "get", "give", "let", "need", "would", "could", "like", "kindly", "about", "how", "what", "do", "does",
        "use", "using", "wish", "prefer", "rather", "go", "edit", "alter", "update", "fix", "tweak", "have", "has", "make", "lets", "im", "ive", "id", "are", "was", "there", "also")

    /** Each way of naming a setting (its label, each phrase, section + label) as a set of meaningful words. */
    private fun names(e: HelperSettings.Entry): List<Set<String>> =
        (listOf(e.label) + e.phrases + (if (e.section.isNotEmpty()) listOf(e.section + " " + e.label) else emptyList()))
            .map { p -> tokens(p).filter { it.length > 1 && it !in NOISE }.toSet() }.filter { it.isNotEmpty() }.distinct()

    private val NAMES: Map<String, List<Set<String>>> by lazy { HelperSettings.ENTRIES.associate { it.id to names(it) } }

    private fun choiceTokens(e: HelperSettings.Entry): Set<String> =
        e.choices.flatMap { tokens(it) }.filter { it.isNotEmpty() && it !in NOISE }.toSet()

    /** How rare each name word is across all settings: a rare word ("fahrenheit", "recorder") says more than "size". */
    private val IDF: Map<String, Double> by lazy {
        val df = HashMap<String, Int>()
        for (e in HelperSettings.ENTRIES) for (t in (NAMES[e.id] ?: emptyList()).flatten().toSet() + choiceTokens(e)) df[t] = (df[t] ?: 0) + 1
        val n = HelperSettings.ENTRIES.size.toDouble()
        df.mapValues { Math.log(1.0 + n / it.value) }
    }

    private class Ranked(val entry: HelperSettings.Entry, val score: Double, val coverage: Double)

    private fun swapped(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        val d = a.indices.filter { a[it] != b[it] }
        return d.size == 2 && d[1] == d[0] + 1 && a[d[0]] == b[d[1]] && a[d[1]] == b[d[0]]
    }

    private fun collapse(w: String): String = w.replace(Regex("(.)\\1+"), "$1")

    /** Every word the settings' names and options use. A typed word that is one of these is a real word, never a slip. */
    private val VOCAB: Set<String> by lazy { IDF.keys }

    /**
     * A typed word matches a name word when it is the same, or a slip of it: one letter wrong, missing, extra or swapped
     * ("clok", "dail", "bakground", "wiget"). A word that is itself a real setting word ("side") is never taken for another ("size").
     * Four-letter words must also start with the same letter; longer words may be two slips off.
     */
    private fun has(sentence: List<String>, t: String): Boolean =
        sentence.any { s ->
            s == t || (s !in VOCAB && s.length >= 4 && t.length >= 4 && s[0] == t[0] && Helper.near(s, t)) ||
                (s.length >= 5 && t.length >= 5 && s !in VOCAB && Helper.near(s, t)) || (t.length == 4 && swapped(s, t)) ||
                (s.length >= 9 && t.length >= 9 && s !in VOCAB && s.take(7) == t.take(7)) ||
                // a shortened word ("notif", "backgr") or doubled / missing letters ("sizee", "colorr", "widgt")
                (s.length >= 4 && t.length >= 6 && s !in VOCAB && t.startsWith(s)) ||
                (s.length >= 4 && s !in VOCAB && collapse(s) == collapse(t))
        }

    /** Every setting, best match first. Score = weight of the setting's name words found in the sentence, scaled by the share of its name found. */
    private fun rank(sentence: List<String>): List<Ranked> {
        // "bigger" / "smaller" talk about a size even when the word "size" is missing: "make the text bigger"
        val words = sentence.filter { it !in NOISE }.let { w -> if (w.any { it in UP || it in DOWN }) w + "size" else w }
        if (words.isEmpty()) return emptyList()
        val hasValue = words.any { it.toIntOrNull() != null || it in UP || it in DOWN || it in TOP || it in BOTTOM || it in AUTO ||
            it == "yes" || it == "no" || it == "enable" || it == "disable" || Helper.colourOf(it) != null }
        val out = ArrayList<Ranked>()
        for (e in HelperSettings.ENTRIES) {
            // For a choice, an option's own word ("fahrenheit", "bold") also points at it
            val via = if (e.kind == HelperSettings.CHOICE) choiceTokens(e).filter { has(words, it) }.sumOf { (IDF[it] ?: 1.0) * 0.6 } else 0.0
            var best: Ranked? = null
            for (nm in NAMES[e.id] ?: emptyList()) {
                val total = nm.sumOf { IDF[it] ?: 1.0 }
                val got = nm.filter { has(words, it) }.sumOf { IDF[it] ?: 1.0 }
                if (got + via <= 0.0) continue
                // Most of the name's words must be there: one rare word alone ("capital") does not make a setting
                if (via == 0.0 && nm.count { has(words, it) } < 0.6 * nm.size) continue
                // A one-word name ("font", "capital") is only trusted when the sentence also gives a value or names an option
                if (nm.size == 1 && via == 0.0 && !hasValue) continue
                val cov = Math.min(1.0, (got + via) / total)
                val sc = (got + via) * (0.4 + cov)
                if (best == null || sc > best.score) best = Ranked(e, sc, cov)
            }
            if (best != null) out.add(best)
        }
        return out.sortedByDescending { it.score }
    }

    private val HAS_TIME = Regex("\\b\\d{1,2}(:\\d{2})?\\s*(am|pm)\\b|\\b\\d{1,2}:\\d{2}\\b", RegexOption.IGNORE_CASE)

    private fun find(sentence: List<String>, wantTime: Boolean = false): Hit? {
        var best: Hit? = null
        for (e in HelperSettings.ENTRIES) {
            for (p in e.phrases) {
                val n = tokens(p).distinct().size
                if (phraseIn(sentence, p) && (best == null || n > best.score ||
                        (wantTime && n == best.score && e.kind == HelperSettings.TIME && best.entry.kind != HelperSettings.TIME))) best = Hit(e, false, n)
            }
            for (p in e.inverse) {
                val n = tokens(p).distinct().size
                if (phraseIn(sentence, p) && (best == null || n > best.score)) best = Hit(e, true, n)
            }
        }
        return best
    }

    private fun parseHex(input: String): Int? {
        val m = Regex("#([0-9a-fA-F]{6})\\b").find(input) ?: return null
        return (0xFF000000L or m.groupValues[1].toLong(16)).toInt()
    }

    private fun colourName(argb: Int, input: String): String {
        val w = input.lowercase().split(Regex("[^a-z]+")).firstOrNull { Helper.colourOf(it) == argb }
        return w ?: String.format("#%06X", argb and 0xFFFFFF)
    }

    /** Shown as a short toast when the person types "help" in a sentence the helper cannot use otherwise. */
    const val HELP = "I can change any setting, the pencil menu and layouts by name. Type \"help\" for the full list of examples."

    /** The full list, shown in a dialog so nothing is cut off. */
    val FULL_HELP: String = """
Settings by name
  "dial size 50", "text size bigger", "turn the panel border off", "accent red"
  "make the inbox title colour blue", "clock size 120", "hide the weather circle"
  "shape rounded square", "temperature adjust 2", "sort order oldest first"
  "widget picture strength 60", "scroll mode pages"

Words on the widget and in messages
  "empty message wording to Nothing new today", "update word to Updated"

Layouts and themes
  "save this layout as Work", "load layout Work", "delete layout Work", "list layouts"
  "theme Midnight", "random theme", "reset everything" (then "confirm reset")

Fast dials and shortcuts
  "add fast dial Mom 0501234567", "add shortcut WhatsApp", "tidy the spaces between rows"

Apps
  "pin WhatsApp", "unpin WhatsApp", "mute Gmail", "unmute Gmail"

Quiet hours
  "quiet hours from 11pm to 7am"

Buttons under messages
  "hide the snooze button", "show the mute button", "move mute to the top"

My pages
  "add page Work with WhatsApp and Gmail", "add Gmail to page Work", "delete page Work"

Pictures
  "remove the widget picture", "change the panel picture" (opens the picker)
  "change the Where to? picture", "change the picture in shortcut 2" (opens that picker)
  "add shortcut WhatsApp to page Work", "put shortcut 1 on page Work" (opens the page picker)

Pencil buttons by voice
  "align items in each row", "align and space items evenly", "pack items closer"
  "use the Auto theme now", "back to the old rows layout" (then "confirm reset free layout")

More (v1.1.94)
  Per item: "dial 2 size 150", "make shortcut 3 wider", "make the clock taller", "mic size 120 item only"
  Per app: "make WhatsApp tiles red", "Gmail tile colour #224466", "WhatsApp tiles colour auto"
  One chat: "mute chat Ali", "unmute chat Ali"
  Order: "move WhatsApp to the top", "move Gmail after WhatsApp", "put the date first",
  "put the shortcuts above the fast dial", "make the fast dial section bigger"
  Snooze: "snooze for 2 hours", "snooze until 8pm", "cancel snooze"
  Looks: "tile border dashed", "merge the clock and weather", "unmerge", "remove the pic shortcut background"
  Rows (which item sits where): "move the mic to the top row", "put the mic and + note in the top row",
  "move the clock to the inbox row first", "put the mic in the top row after the date", "put the mic back in its row",
  "what is in the top row", "reset the rows"
  Resets: "clear recent places", "reset button counts", "reset arrangement" (then "confirm reset arrangement"),
  "reset free layout" (then "confirm reset free layout")
  Shortcuts: "add a pinned pic", "add an activity shortcut", "add a link shortcut" (opens the choice list)
  Backup: "back up my settings" (saves a file; restoring stays in Settings > Backup & restore)

Animations
  "close animation fade", "turn off the mic animation"

Notes, undo and words you taught me
  "add a note buy milk", "undo", "redo", "learn make it pop means make the widget more solid"

I also understand everyday wishes: "the text is too small", "it is too bright", "too crowded",
and several changes in one sentence: "make the text bigger and turn animations off".
Small spelling mistakes are fine, and "make" and "change" mean the same.
""".trimIndent()

    /** The labels on the screen that share the most words with the sentence: offered when nothing was understood. */
    fun suggestions(input: String, labels: List<String>, count: Int = 3): List<String> {
        val words = tokens(input)
        if (words.isEmpty()) return emptyList()
        return labels.filter { it.length >= 3 }
            .map { l -> l to tokens(l).count { lw -> words.any { Helper.near(it, lw) } } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinct()
            .take(count)
    }

    /** True when the person is asking what the helper can do. */
    fun isHelp(input: String): Boolean {
        val raw = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        return raw.isNotEmpty() && raw.size <= 4 && (raw.any { it == "help" || Helper.near(it, "help") } || (raw.contains("what") && raw.contains("do")))
    }

    // ---- Memory: the setting the person changed last, so "a bit more", "bigger", "again", "red" can follow on ----
    private var lastId: String? = null

    private fun remember(c: Context, id: String?) {
        lastId = id
        try { c.getSharedPreferences("helper_mem", Context.MODE_PRIVATE).edit().putString("last", id).apply() } catch (_: Exception) {}
    }

    private fun recall(c: Context): HelperSettings.Entry? {
        val id = lastId ?: try { c.getSharedPreferences("helper_mem", Context.MODE_PRIVATE).getString("last", null) } catch (_: Exception) { null }
        return HelperSettings.ENTRIES.firstOrNull { it.id == id }
    }

    private val FILLER = setOf("bit", "little", "lot", "again", "still", "slightly", "even", "some", "much", "just", "one", "that", "this", "them",
        "too", "step", "notch", "tad", "way", "yes", "no", "enable", "disable", "back", "same", "also", "as", "well", "then", "okay", "ok")

    /** A sentence that only says what to do and not to which setting: "bigger", "a bit more", "again", "red", "50". */
    private fun valueOnly(sentence: List<String>): Boolean {
        val words = sentence.filter { it !in NOISE }
        return words.isNotEmpty() && words.all { w ->
            w in FILLER || w in UP || w in DOWN || w in TOP || w in BOTTOM || w in AUTO || w.toIntOrNull() != null || Helper.colourOf(w) != null ||
                w == "on" || w == "off" || w == "am" || w == "pm"
        }
    }

    fun handle(c: Context, input: String): Helper.Result? {
        val r = handleInner(c, input)
        if (r != null && r.changed) lastHit?.let { remember(c, it) }
        return r
    }

    private var lastHit: String? = null

    private val COLOUR_BUTTONS = listOf("Red", "Orange", "Yellow", "Green", "Blue", "Purple", "Pink", "Black", "White", "Grey", "Automatic")

    /** The question asked when a setting is known but what to do with it is not. Each button is a full sentence that names the setting by its id. */
    private fun ask(e: HelperSettings.Entry): Helper.Result = when (e.kind) {
        HelperSettings.BOOL -> Helper.Result("${e.label}: on or off?", false, "", null, null, listOf("On" to "~${e.id}|on", "Off" to "~${e.id}|off"))
        HelperSettings.INT -> Helper.Result("${e.label}: which way?", false, "", null, null,
            listOf("More / bigger" to "~${e.id}|bigger", "Less / smaller" to "~${e.id}|smaller", "As much as possible" to "~${e.id}|maximum", "As little as possible" to "~${e.id}|minimum"))
        else -> Helper.Result("${e.label}: which colour?", false, "", null, null,
            COLOUR_BUTTONS.map { it to "~${e.id}|${if (it == "Automatic") "auto" else it.lowercase()}" })
    }

    private val TOPICS = listOf(
        "Sizes and numbers" to "INT", "Colours" to "COLOUR", "Show or hide something (on / off)" to "BOOL",
        "Choices (shape, font, clock, weather, sorting...)" to "CHOICE", "Words I type (wording, names, addresses)" to "TEXT")

    /**
     * Used only when nothing else understood the sentence. First the closest settings ("did you mean"), and when nothing is close,
     * the kinds of setting ("which kind?"), then the settings of that kind. Whatever the person taps, the setting is known for sure.
     */
    fun fallback(input: String): Helper.Result? {
        val sentence = tokens(input)
        if (sentence.isEmpty() || isHelp(input)) return null
        val close = rank(sentence).filter { it.score >= 1.0 }.distinctBy { it.entry.id }.take(5)
        if (close.isNotEmpty()) {
            return Helper.Result("I am not sure. Did you mean one of these?", false, "", null, null,
                close.map { it.entry.label to "~${it.entry.id}|$input" } + requestChoice(input))
        }
        return Helper.Result("I did not understand. What kind of change is it?", false, "", null, null,
            TOPICS.map { it.first to "@topic ${it.second}|$input" } + requestChoice(input))
    }

    /** The last button of every follow-up question: this setting does not exist, so write a request that says what to add. */
    private fun requestChoice(input: String): Pair<String, String> = "It is not here: write a request for Claude" to "@request|$input"

    /** The labels of the settings that look most like [input], best first. Given to the language model so it can use the app's own names. */
    fun candidateLabels(input: String, count: Int = 8): List<String> =
        rank(tokens(input)).filter { it.score > 0.0 }.distinctBy { it.entry.id }.take(count).map { it.entry.label }

    /**
     * The settings the model is shown as its menu: the closest ones first, then their look-alikes ("Widget background colour" and
     * "Panel background colour" always come together), so the model is the one that tells them apart.
     */
    fun candidates(input: String, count: Int = 8): List<HelperSettings.Entry> {
        val top = rank(tokens(input)).filter { it.score > 0.0 }.distinctBy { it.entry.id }.take(5).map { it.entry }
        val out = LinkedHashMap<String, HelperSettings.Entry>()
        for (e in top) out[e.id] = e
        for (e in top) {
            val tail = e.label.substringAfter(' ', "")
            if (tail.length < 6) continue
            for (o in HelperSettings.ENTRIES) if (o.id != e.id && o.label.substringAfter(' ', "") == tail) out[o.id] = o
        }
        return out.values.take(count)
    }

    /** What kind of value a setting takes, in a few words for the model's menu. */
    fun kindNote(e: HelperSettings.Entry): String = when (e.kind) {
        HelperSettings.BOOL -> "on or off"
        HelperSettings.INT -> "number ${e.min} to ${e.max}"
        HelperSettings.COLOUR -> "colour"
        HelperSettings.CHOICE -> "one of: " + e.choices.take(6).joinToString(", ")
        HelperSettings.TIME -> "time"
        else -> "text"
    }

    /** The value a setting has now, in words, for the model's menu. */
    fun currentText(c: Context, e: HelperSettings.Entry): String = try {
        when (e.kind) {
            HelperSettings.BOOL -> if (HelperSettings.getBool(c, e.id)) "now on" else "now off"
            HelperSettings.INT -> "now " + HelperSettings.getInt(c, e.id)
            HelperSettings.COLOUR -> HelperSettings.getInt(c, e.id).let { if (it == 0) "now auto" else "now " + String.format("#%06X", it and 0xFFFFFF) }
            HelperSettings.CHOICE -> e.choices.getOrNull(HelperSettings.getInt(c, e.id))?.let { "now $it" } ?: ""
            HelperSettings.TEXT -> "now " + HelperSettings.getText(c, e.id).take(20)
            else -> ""
        }
    } catch (_: Throwable) { "" }

    private fun topicList(body: String): Helper.Result {
        val kind = body.substringBefore("|")
        val said = body.substringAfter("|", "")
        val kinds = when (kind) {
            "INT" -> listOf(HelperSettings.INT)
            "COLOUR" -> listOf(HelperSettings.COLOUR)
            "BOOL" -> listOf(HelperSettings.BOOL)
            "TEXT" -> listOf(HelperSettings.TEXT)
            else -> listOf(HelperSettings.CHOICE, HelperSettings.TIME)
        }
        val list = HelperSettings.ENTRIES.filter { it.kind in kinds }.sortedBy { it.label.lowercase() }
        return Helper.Result("Which setting?", false, "", null, null, listOf(requestChoice(said)) + list.map { it.label to "~${it.id}|$said" })
    }

    private fun handleInner(c: Context, original: String): Helper.Result? {
        lastHit = null
        if (original.startsWith("@topic ")) return topicList(original.removePrefix("@topic "))
        // A button from a follow-up question: the setting is named by its id, so nothing has to be guessed again
        var forced: HelperSettings.Entry? = null
        var input = original
        if (original.startsWith("~")) {
            val body = original.removePrefix("~")
            forced = HelperSettings.ENTRIES.firstOrNull { it.id == body.substringBefore("|") }
            if (forced != null) input = body.substringAfter("|", "")
        }
        val asked = forced != null
        if (isHelp(input)) return Helper.Result(HELP, false, "")
        val raw = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        // "make X like Y" is handled by the copy command, not here
        if (!asked && Helper.parseSentence(input)?.first == "copy") return null
        val sentence = tokens(input)
        var hit = if (forced != null) Hit(forced, false, 0) else find(sentence, HAS_TIME.containsMatchIn(input))
        if (hit == null && valueOnly(sentence)) {
            // No setting named: carry on with the one changed last ("a bit more", "bigger", "red", "again")
            val prev = recall(c) ?: return null
            val again = sentence.any { it == "again" || it == "same" }
            val sameWords = if (again && Regex("\\d").containsMatchIn(input).not() && raw.none { it in UP || it in DOWN }) null else 1
            if (sameWords == null) return Helper.Result("Tell me what to change on ${prev.label}, for example \"bigger\" or a number.", false, "")
            hit = Hit(prev, false, 0)
        }
        if (hit == null) {
            // No setting is named exactly: let the ranking model pick the most likely one, or ask which one was meant
            val ranked = rank(sentence)
            val top = ranked.firstOrNull() ?: return null
            if (top.coverage < 0.6 || top.score < 2.2) return null
            val close = ranked.filter { it.score >= top.score * 0.8 && it.coverage >= 0.6 }.distinctBy { it.entry.id }.take(4)
            if (close.size > 1) {
                return Helper.Result("Which one do you mean?", false, "", null, null,
                    close.map { it.entry.label to ((it.entry.phrases.firstOrNull() ?: it.entry.label) + " " + input) })
            }
            hit = Hit(top.entry, false, 0)
        }
        val e = hit.entry
        val label = e.label
        lastHit = e.id

        when (e.kind) {
            HelperSettings.BOOL -> {
                val on = Helper.onOffIn(input) ?: return if (asked) ask(e) else null
                HelperSettings.setBool(c, e.id, on)
                TilesWidget.rebuildAll(c.applicationContext)
                return Helper.Result("$label is now ${if (on) "on" else "off"}.", true, "")
            }
            HelperSettings.INT -> {
                val cur = HelperSettings.getInt(c, e.id)
                val n = Regex("(?<![a-zA-Z0-9#])\\d+").find(input)?.value?.toIntOrNull()
                var up = raw.any { it in UP }
                var down = raw.any { it in DOWN }
                if (hit.inverse) { val t = up; up = down; down = t }
                val v = when {
                    n != null -> n
                    raw.any { it in TOP } -> if (hit.inverse) e.min else e.max
                    raw.any { it in BOTTOM } -> if (hit.inverse) e.max else e.min
                    up && !down -> cur + e.step
                    down && !up -> cur - e.step
                    else -> return if (asked) ask(e) else null
                }.coerceIn(e.min, e.max)
                HelperSettings.setInt(c, e.id, v)
                TilesWidget.rebuildAll(c.applicationContext)
                return Helper.Result("$label is now $v.", true, "")
            }
            HelperSettings.TEXT -> {
                // The words after "to", or in quotes: "empty message wording to Nothing new today"
                val quoted = Regex("\"([^\"]+)\"").find(input)?.groupValues?.get(1)
                val after = Regex("\\bto\\s+(.+)$", RegexOption.IGNORE_CASE).find(input)?.groupValues?.get(1)
                    ?.trim()?.trimEnd('.', '!', '?')
                val value = (quoted ?: after)?.trim()
                if (value.isNullOrEmpty()) {
                    // Nothing to type yet: open that row so the person can write it
                    return Helper.Result("", false, label, null, label)
                }
                HelperSettings.setText(c, e.id, value)
                TilesWidget.rebuildAll(c.applicationContext)
                return Helper.Result("$label is now \"$value\".", true, "")
            }
            HelperSettings.CHOICE -> {
                // The option whose words all appear in the sentence; the longest name wins ("rounded square" over "square")
                val sentenceWords = tokens(input)
                val pick = e.choices.indices
                    .filter { i -> phraseIn(sentenceWords, e.choices[i]) }
                    .maxByOrNull { i -> tokens(e.choices[i]).size }
                val negate = raw.any { it in setOf("remove", "delete", "not", "no", "without", "stop", "dont", "don", "hate", "drop", "ditch", "cancel", "away", "nomore") }
                if (pick != null && negate) {
                    // "remove the hexagon shape": the person wants to get away from that option; ask which one instead
                    val key = e.phrases.firstOrNull() ?: e.label
                    val others = e.choices.indices.filter { it != pick }
                    return Helper.Result("${e.choices[pick]} is part of \"$label\", which applies to every circle and box (shortcuts, fast dials, clock...). Use which instead?",
                        false, "", null, null, others.map { e.choices[it] to "$key ${e.choices[it]}" })
                }
                if (pick == null) {
                    // No option named: ask which one, each button is a full sentence
                    val key = e.phrases.firstOrNull() ?: e.label
                    return Helper.Result("$label: which one?", false, "", null, null, e.choices.map { it to "$key $it" })
                }
                HelperSettings.setInt(c, e.id, pick)
                TilesWidget.rebuildAll(c.applicationContext)
                return Helper.Result("$label is now ${e.choices[pick]}.", true, "")
            }
            HelperSettings.TIME -> {
                val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?", RegexOption.IGNORE_CASE).find(input)
                    ?: return Helper.Result("", false, label, null, label)
                val h = m.groupValues[1].toInt()
                val mi = m.groupValues[2].ifEmpty { "0" }.toInt()
                val ap = m.groupValues[3].lowercase()
                var hh = h
                if (ap == "pm" && hh < 12) hh += 12
                if (ap == "am" && hh == 12) hh = 0
                if (hh > 23 || mi > 59) return null
                HelperSettings.setInt(c, e.id, hh * 60 + mi)
                TilesWidget.rebuildAll(c.applicationContext)
                return Helper.Result("$label is now ${String.format("%02d:%02d", hh, mi)}.", true, "")
            }
            else -> {
                val argb = parseHex(input) ?: raw.firstNotNullOfOrNull { Helper.colourOf(it) }
                if (argb != null) {
                    HelperSettings.setInt(c, e.id, argb)
                    TilesWidget.rebuildAll(c.applicationContext)
                    return Helper.Result("$label is now ${colourName(argb, input)}.", true, "")
                }
                if (raw.any { it in AUTO }) {
                    // The accent has no automatic setting: its normal blue is put back
                    val back = if (e.id == "accent") 0xFF3B82F6.toInt() else 0
                    HelperSettings.setInt(c, e.id, back)
                    TilesWidget.rebuildAll(c.applicationContext)
                    return Helper.Result("$label is back to ${if (back == 0) "automatic" else "the normal colour"}.", true, "")
                }
                return if (asked) ask(e) else null
            }
        }
    }
}

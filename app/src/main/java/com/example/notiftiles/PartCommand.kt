package com.example.notiftiles

/**
 * Reads a sentence as "which part + what to change + the new value", the same for every part of the widget, so a new kind
 * of sentence does not need a new rule:
 *  - [clauses] splits "do X and then do Y" into separate sentences and puts the part into "its" / "it" ("remove its shape").
 *  - [askProperty] answers "change the pic shortcut" (a part and no property) with buttons for what can be changed,
 *    each button a full sentence the helper already understands, instead of a vague "which widget?".
 * Pure text in, text out: nothing here touches settings.
 */
object PartCommand {
    private class Part(val regex: Regex, val phrase: String, val emoji: String?, val shape: Boolean, val size: Boolean)

    private val PARTS = listOf(
        Part(Regex("\\b(?:pinned pic|pic shortcut|pic|pics)\\b"), "the pic shortcut", "change the pic shortcut to an emoji", true, false),
        Part(Regex("\\bshortcut\\s*#?\\s*([1-5])\\b"), "shortcut \$1", null, true, false),
        Part(Regex("\\b(?:fast\\s*)?dial\\s*#?\\s*([1-5])\\b"), "dial \$1", null, false, true),
        Part(Regex("\\b(?:mic|microphone|recorder)\\b"), "the mic", "change the mic icon", false, true),
        Part(Regex("\\bpencil\\b"), "the pencil", "change the pencil icon", false, true),
        Part(Regex("\\bnotes?\\b"), "the notes", "change the notes icon", false, true),
        Part(Regex("\\bgear\\b"), "the gear", "change the gear icon", false, true),
        Part(Regex("\\bclear all\\b"), "clear all", "change the clear all icon", false, true),
        Part(Regex("\\b(?:inbox|title)\\b"), "the inbox title", "change the inbox icon", false, true),
        Part(Regex("\\bwhere to\\b"), "where to", "change the where to icon", false, true),
        Part(Regex("\\bclock\\b"), "the clock", null, false, true),
        Part(Regex("\\bweather\\b"), "the weather", null, false, true),
        Part(Regex("\\bdate\\b"), "the date", null, false, true)
    )

    private val VERBS = "change|make|set|remove|hide|show|bring|use|put|add|delete|turn|replace|swap|move|reset"
    private val SPLIT = Regex("\\s*(?:,|;|\\band\\b|\\bthen\\b|\\balso\\b)\\s+(?=(?:and\\s+|then\\s+)?(?:$VERBS)\\b)", RegexOption.IGNORE_CASE)
    private val PRONOUN = Regex("\\b(?:its|it|their|them)\\b", RegexOption.IGNORE_CASE)

    /** The first part the sentence names, as a phrase the helper understands ("the pic shortcut", "shortcut 2", "the mic"), or null. */
    fun partIn(text: String): String? = partOf(text)?.phrase

    private class Found(val part: Part, val phrase: String, val matched: String, val at: Int)

    private fun partOf(text: String): Found? {
        val low = text.lowercase()
        var best: Found? = null
        for (p in PARTS) {
            val m = p.regex.find(low) ?: continue
            val cur = best
            if (cur == null || m.range.first < cur.at) best = Found(p, m.value.replace(p.regex, p.phrase), m.value, m.range.first)
        }
        return best
    }

    /** The sentence as separate clauses ("remove its shape" gets the part of the clause before it). One clause = nothing to split. */
    fun clauses(input: String): List<String> {
        val parts = input.trim().split(SPLIT).map { it.trim().trim('.', '!', '?', ',') }.filter { it.isNotEmpty() }
        if (parts.size < 2) return listOf(input)
        var phrase: String? = null
        val out = ArrayList<String>()
        for (cl in parts) {
            val own = partIn(cl)
            if (own != null) phrase = own
            out.add(if (own == null && phrase != null) cl.replace(PRONOUN, phrase) else cl)
        }
        return out
    }

    private val PROPERTY_WORDS = setOf(
        "emoji", "emojis", "icon", "icons", "shape", "shapes", "background", "backgrounds", "bg", "hexagon", "size", "bigger", "smaller", "larger",
        "colour", "color", "name", "names", "label", "word", "words", "hide", "show", "remove", "merge", "merged", "move", "text", "font", "bold",
        "wider", "taller", "narrower", "shorter", "width", "height", "opacity", "transparent", "delete", "unmerge", "bring", "back", "picture", "photo", "image"
    )
    private val FILLER = setOf("the", "my", "a", "an", "please", "can", "you", "i", "want", "to", "would", "like", "need", "it", "widget", "button", "shortcut", "shortcuts", "fast")
    private val CHANGE_VERBS = setOf("change", "edit", "modify", "adjust", "fix", "customize", "customise", "update", "tweak", "alter", "improve", "redo")

    /** "change the pic shortcut": a part and no property. Asks what to change, with buttons that are full sentences. Null when the sentence is more than that. */
    fun askProperty(input: String): Helper.Result? {
        val w = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (w.size > 8 || w.none { it in CHANGE_VERBS } || w.any { it in PROPERTY_WORDS }) return null
        if (Helper.firstEmoji(input) != null) return null
        val found = partOf(input) ?: return null
        val part = found.part
        val phrase = found.phrase
        // only "change <part>": anything else in the sentence ("the date format") is not this question
        val matchedWords = found.matched.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
        if (w.any { it !in CHANGE_VERBS && it !in FILLER && it !in matchedWords }) return null
        val choices = ArrayList<Pair<String, String>>()
        if (part.emoji != null) choices.add("Emoji icon" to part.emoji)
        if (part.shape) choices.add("Remove the shape behind it" to "remove $phrase shape background")
        if (part.size || part.shape) {
            choices.add("Bigger" to "make $phrase bigger")
            choices.add("Smaller" to "make $phrase smaller")
        }
        choices.add("Colour" to "change $phrase colour")
        choices.add("Hide it" to "hide $phrase")
        choices.add("Something else: write a request for Claude" to "@request|$input")
        return Helper.Result("What do you want to change about $phrase?", false, "", null, null, choices)
    }
}

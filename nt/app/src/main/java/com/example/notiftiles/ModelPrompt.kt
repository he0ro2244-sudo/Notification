package com.example.notiftiles

/**
 * What the on-device language model is asked, and how its answer is checked. No Android code, so it runs in
 * ModelPromptTest on a computer.
 *
 * The model never changes a setting. It only rewrites what you said into ONE short sentence in the helper's own
 * words ("make the date wider", "clock width 150", "accent red"). That sentence then goes through the same rules as
 * anything you type, so a wrong guess can only be "not understood" or an ordinary change that Undo reverses.
 *
 * The model file has a 1280-token memory (prompt + answer), so the prompt is kept small: a few examples and only the
 * settings that look like the sentence.
 */
object ModelPrompt {
    private const val MAX_INPUT = 200
    private const val MAX_REPLY = 100

    private const val SYSTEM = "You turn a request about a phone home-screen widget into ONE short command in simple words. " +
        "Reply with the command only, nothing else. If the request is not about changing the widget or its settings, reply NONE. " +
        "Parts you can name: clock, weather, date, merged shape, mic, pencil, note, gear, title, count, maps, clear all, shortcut 1 to 5, pic, fast dial 1 to 5, text, widget, panel, accent. " +
        "To group parts: merge X and Y into their own shape, or unmerge. " +
        "Ways to change a part: bigger, smaller, wider, taller, by a number, to a number, hide, show, on, off, a colour, undo."

    private val EXAMPLES = listOf(
        "make the date fatter" to "make the date wider",
        "I can barely read the words" to "make the text bigger",
        "get rid of the mic" to "hide the mic",
        "put the clock 20 percent bigger" to "make the clock bigger by 20",
        "make everything see through" to "make the widget more transparent",
        "paint the highlights blue" to "accent blue",
        "what is the capital of France" to "NONE"
    )

    /** Words that must never come out of the model: the model can ask for changes, never confirm or erase anything. */
    private val BLOCKED = setOf("confirm", "reset", "delete", "erase", "forget", "wipe", "logout", "import", "export", "restore")

    /** Removes anything that could be mistaken for the chat format's own markers. */
    private fun safe(s: String): String =
        s.replace("<|", " ").replace("|>", " ").replace(Regex("[\\r\\n]+"), " ").replace(Regex("\\s+"), " ").trim().take(MAX_INPUT)

    /** The full prompt in Qwen's chat format. [settingNames] are the few settings that look most like [sentence]. */
    fun build(sentence: String, settingNames: List<String>): String {
        val sb = StringBuilder()
        sb.append("<|im_start|>system\n").append(SYSTEM)
        val names = settingNames.map { safe(it) }.filter { it.isNotEmpty() }.take(8)
        if (names.isNotEmpty()) sb.append(" Settings that may matter: ").append(names.joinToString(", ")).append('.')
        sb.append("<|im_end|>\n")
        for ((q, a) in EXAMPLES) {
            sb.append("<|im_start|>user\n").append(q).append("<|im_end|>\n")
            sb.append("<|im_start|>assistant\n").append(a).append("<|im_end|>\n")
        }
        sb.append("<|im_start|>user\n").append(safe(sentence)).append("<|im_end|>\n")
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }

    /** The command in the model's answer, or null when the answer is empty, NONE, too long, a refusal or something blocked. */
    fun cleanReply(raw: String?): String? {
        var s = raw ?: return null
        s = s.substringBefore("<|im_end|>").trim()
        s = s.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: return null
        s = s.replace(Regex("^(command|answer)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
        s = s.trim().trim('"', '\'', '`', ' ').trimEnd('.', '!', ' ')
        if (s.isEmpty() || s.length > MAX_REPLY) return null
        if (!s.any { it.isLetter() }) return null
        if (s.equals("none", ignoreCase = true)) return null
        if (Regex("^(sorry|i can.?t|i cannot|as an ai|i am|i'm)\\b", RegexOption.IGNORE_CASE).containsMatchIn(s)) return null
        val words = s.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (words.any { it in BLOCKED }) return null
        return s
    }
}

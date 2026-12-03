package com.example.notiftiles

import android.content.Context

/**
 * The pic (pinned picture) shortcut: swap its picture for an emoji and remove or bring back the shape behind it, in one
 * sentence such as "change the pic shortcut to an emoji icon and remove its shape background".
 * It runs before the language model, because these sentences name exactly what to do and nothing has to be guessed.
 * When the sentence has no emoji in it, it asks with buttons that show the emoji to choose from.
 */
object PicShortcut {
    private val REMOVE = setOf("remove", "delete", "without", "no", "off", "hide", "drop", "clear", "disable", "lose")
    private val BACK = setOf("bring", "restore", "again", "back", "show", "add", "with", "enable")
    private val SHAPE = setOf("shape", "shapes", "background", "backgrounds", "bg", "hexagon", "backdrop", "hex")
    private val EMOJI = setOf("emoji", "emojis", "emoticon", "emoticons")
    private val CHANGE = setOf("change", "set", "replace", "use", "swap", "instead", "switch")
    private val NORMAL = setOf("normal", "default", "original", "itself")
    private val MERGE = setOf("merge", "merged", "merges", "merging", "combine", "combined", "join", "joined", "unmerge")
    private val OTHER_PARTS = setOf("widget", "panel", "dial", "dials", "window", "colour", "color", "size", "opacity", "transparent")

    fun handle(c: Context, input: String): Helper.Result? {
        val w = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (w.none { it == "pic" || it == "pics" || it == "pinned" }) return null
        if (w.any { it in MERGE }) return null
        val emoji = Helper.firstEmoji(input)
        val wantsEmoji = emoji != null || w.any { it in EMOJI } ||
            (w.contains("icon") && w.any { it in CHANGE } && w.none { it == "like" || it == "look" || it == "looks" })
        val shapeWord = w.any { it in SHAPE }
        val removeShape = shapeWord && w.any { it in REMOVE }
        val backShape = shapeWord && !removeShape && w.any { it in BACK }
        val backToPicture = !wantsEmoji && w.any { it in NORMAL } && (w.contains("picture") || w.contains("icon") || w.contains("emoji"))
        if (!wantsEmoji && !removeShape && !backShape && !backToPicture) return null
        // "the pic background of the widget" is a background picture: leave it to the other rules
        if (w.any { it in OTHER_PARTS } && !w.contains("shortcut") && !w.contains("shortcuts")) return null

        val max = Prefs.QUICK_SLOTS
        val number = Regex("shortcut\\s*#?\\s*([1-5])").find(input.lowercase())?.groupValues?.get(1)?.toIntOrNull()
        val pics = (0 until max).filter { Prefs.quick(c, it)?.type == "pic" }
        val targets = if (number != null && number - 1 in 0 until max && Prefs.quick(c, number - 1) != null) listOf(number - 1) else pics
        if (targets.isEmpty()) {
            return Helper.Result("There is no pic shortcut on the widget yet. Say \"add a pinned pic\" to make one, then ask again.", false, "")
        }
        val picTargets = targets.filter { Prefs.quick(c, it)?.type == "pic" }
        if ((wantsEmoji || backToPicture) && picTargets.isEmpty()) {
            return Helper.Result("Shortcut ${targets.first() + 1} is not a pic shortcut, so it has no picture to swap. Only a pic shortcut can show an emoji.", false, "")
        }

        val done = ArrayList<String>()
        var changed = false
        if (removeShape || backShape) {
            for (i in targets) Prefs.setQuickNoBg(c, i, removeShape)
            changed = true
            done.add(if (removeShape) "no background shape" else "its background shape back")
        }
        if (backToPicture) {
            for (i in picTargets) Prefs.setEmojiOf(c, "qpic$i", "")
            changed = true
            done.add("its own picture again")
        } else if (wantsEmoji) {
            if (emoji == null) {
                // Nothing to guess: show the emoji to pick from. What was already done (the shape) is kept.
                if (changed) TilesWidget.rebuildAll(c.applicationContext)
                val head = if (changed) "Done: ${done.joinToString(", ")}. Which emoji for the pic shortcut?" else "Which emoji for the pic shortcut?"
                return Helper.Result(head, changed, "", null, null,
                    EmojiPicker.PIC_CHOICES.map { it to "make the pic shortcut emoji $it" })
            }
            for (i in picTargets) Prefs.setEmojiOf(c, "qpic$i", emoji)
            changed = true
            done.add("shows $emoji")
        }
        TilesWidget.rebuildAll(c.applicationContext)
        val names = targets.joinToString(", ") { (it + 1).toString() }
        return Helper.Result("Shortcut $names: ${done.joinToString(" and ")}. Undo brings it back.", true, "")
    }
}

package com.example.notiftiles

import android.app.Activity
import android.content.Context
import android.content.Intent

/**
 * Things the helper DOES besides changing one setting (those are in Helper, LayoutHelper and HelperSettings):
 *  - tidy the spaces between rows, the same as the pencil's "Fix layout" and "Tidy up" buttons;
 *  - add, change and remove fast-dial circles, and show or hide the fast-dial row;
 *  - add and remove shortcut circles (an app), and show or hide the shortcuts row;
 *  - add a quick note.
 * Everything here can still be done by hand on the normal screens. The helper only presses the same buttons.
 */
object HelperActions {
    /** Words that are never part of a name or an app. */
    private val NAME_STOP = setOf(
        "add", "new", "set", "change", "make", "put", "create", "please", "can", "you", "i", "want", "to", "a", "an", "the", "my",
        "for", "as", "with", "named", "called", "name", "fast", "dial", "dials", "dialer", "contact", "number", "phone", "slot",
        "circle", "circles", "in", "on", "at", "of", "and", "call", "remove", "delete", "clear", "empty", "erase", "rename",
        "update", "shortcut", "shortcuts", "quick", "icon", "button", "row", "show", "hide", "turn", "off", "first", "second",
        "third", "fourth", "fifth", "last", "one", "two", "three", "four", "five", "it", "that", "this", "me", "no", "use", "pls",
        "hey", "could", "would", "from", "link", "app", "application", "drop", "rid", "get", "also", "now", "is", "be", "should"
    )
    private val ADD_WORDS = setOf("add", "new", "set", "change", "make", "put", "create", "rename", "update", "use", "replace", "assign")
    private val REMOVE_WORDS = setOf("remove", "delete", "clear", "empty", "erase", "drop", "rid")
    private val HIDE_WORDS = setOf("hide", "off", "disable", "without", "stop")
    private val SHOW_WORDS = setOf("show", "on", "enable", "display", "start")
    private val ORDINALS = mapOf("first" to 1, "second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5, "last" to -1,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5)

    /** Words that show the sentence changes a look or a size (\"make dial 2 bigger\"), which the settings handle, not a dial or shortcut to add. */
    private val SETTING_WORDS = setOf("names", "size", "bigger", "smaller", "larger", "wider", "taller", "shorter", "colour", "color", "text",
        "border", "background", "opacity", "transparent", "bold", "font", "shape", "round", "square", "increase", "decrease", "gap", "spacing")

    private fun redraw(c: Context) = TilesWidget.rebuildAll(c.applicationContext)

    private fun words(input: String): List<String> =
        input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.map { Helper.canon(it) }

    private fun cap(s: String): String = s.split(" ").filter { it.isNotEmpty() }.joinToString(" ") { it.replaceFirstChar { ch -> ch.uppercase() } }

    /** Hours and minutes from a time such as 23, 23:30, 11pm or 7 am. -1 when it is not a time. */
    private fun toMinutes(h0: Int, m: Int, ampm: String): Int {
        if (h0 > 24 || m > 59) return -1
        var h = h0
        if (ampm == "pm" && h < 12) h += 12
        if (ampm == "am" && h == 12) h = 0
        if (h == 24) h = 0
        return h * 60 + m
    }

    private fun hhmm(min: Int): String = String.format("%02d:%02d", min / 60, min % 60)

    /** The card buttons under each message, by the words people use for them. */
    private val CARD_BUTTONS = listOf(
        Triple("app", listOf("app"), "The app's own buttons"),
        Triple("read", listOf("read"), "Mark as read"),
        Triple("snooze", listOf("snooze"), "Snooze"),
        Triple("mute", listOf("mute"), "Mute chat"),
        Triple("open", listOf("open"), "Open"),
        Triple("clear", listOf("clear"), "Clear all of the app")
    )

    /** The animation parts and the words that name them. */
    private val ANIM_WORDS = mapOf(
        "open" to listOf("open", "opens", "opening"), "close" to listOf("close", "closes", "closing"),
        "note" to listOf("note", "pen"), "clear" to listOf("clear"), "gear" to listOf("gear", "settings"),
        "refresh" to listOf("refresh", "reset"), "mic" to listOf("mic", "recorder"), "edit" to listOf("pencil", "edit"),
        "title" to listOf("title"), "badge" to listOf("badge", "count"), "row" to listOf("arrives", "arriving", "row"),
        "press" to listOf("touch", "press", "tap", "feedback"), "list" to listOf("appear", "appears", "list")
    )

    /**
     * Settings that are not a single number or switch: quiet hours with times, pinned and muted apps,
     * card buttons (hide, show, move), My pages, pictures of the backgrounds, and the animation style of each part.
     */
    private fun extras(c: Context, input: String): Helper.Result? {
        val raw = input.trim().trimEnd('.', '!', '?')
        val low = raw.lowercase()
        val w = low.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        val widgetWords = setOf("widget", "pencil", "panel", "dial", "shortcut", "where")

        // Background pictures: "remove the widget picture", "remove the pic background", "change the panel photo".
        // When the part is not clear, ask with buttons instead of guessing (removing a picture cannot be undone).
        val pictureWords = setOf("picture", "pictures", "pic", "pics", "photo", "photos", "image", "images", "wallpaper", "wallpapers")
        val isPicture = w.any { it in pictureWords } || (w.contains("background") && w.any { it in setOf("remove", "clear", "delete") })
        val notPicture = w.any { it in setOf("strength", "opacity", "colour", "color", "size", "border", "gap", "sort", "transparent", "shadow",
            "shape", "shapes", "hexagon", "diamond", "octagon", "teardrop", "leaf", "square", "round", "rounded", "circle", "circles", "corner", "corners") }
        // a merge sentence names the pic shortcut, not a background picture ("merge the mic and pic horizontally")
        val mergeSentence = w.any { it in setOf("merge", "merged", "merges", "merging", "combine", "combined", "join", "joined") } && !w.contains("background")
        if (isPicture && !notPicture && !mergeSentence) {
            val remove = w.any { it in setOf("remove", "clear", "delete", "without", "no", "take", "off", "stop") }
            val verb = if (remove) "remove" else "change"
            val kind = when {
                w.contains("widget") -> "widget"
                w.any { it == "dial" || it == "dials" || it == "strip" } -> "dial"
                w.contains("panel") -> "panel"
                else -> null
            }
            if (kind == null) {
                return Helper.Result(if (remove) "Which background picture should I remove? (For the word under a shortcut circle, say: hide the name of the pic shortcut.)" else "Which background picture should I change?", false, "",
                    choices = listOf(
                        "Widget background picture" to "$verb the widget picture",
                        "Panel background picture" to "$verb the panel picture",
                        "Fast-dial background picture" to "$verb the dial picture"
                    ))
            }
            if (remove) {
                if (!Look.hasImage(c, kind)) {
                    return Helper.Result("There is no $kind background picture set, so nothing was removed.", false, "")
                }
                Look.clearImage(c, kind)
                redraw(c)
                return Helper.Result("The $kind picture is removed.", true, "")
            }
            // Choosing a photo needs the photo picker, which the Settings screen opens
            return Helper.Result("Pick the new $kind picture.", false, "", "pic:$kind")
        }

        // Pin to the top, or mute, one app by name: "pin WhatsApp", "unmute Gmail"
        val pinMatch = Regex("^(?:please )?(un)?(pin|mute)\\s+(?:the\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(raw)
        if (pinMatch != null && w.none { it in setOf("icon", "picture", "photo", "image", "emoji", "chat", "message", "where", "button", "tile", "dial", "shortcut", "pencil", "note", "buttons") }) {
            val off = pinMatch.groupValues[1].isNotEmpty()
            val kind = pinMatch.groupValues[2].lowercase()
            val appName = pinMatch.groupValues[3].trim().replace(Regex("\\s+(?:to the )?(?:top|first)$", RegexOption.IGNORE_CASE), "")
            val app = findApp(c, appName) ?: return Helper.Result("I did not find an app called \"$appName\".", false, "")
            if (kind == "pin") Prefs.setPinned(c, app.first, !off) else Prefs.setMuted(c, app.first, !off)
            redraw(c)
            val what = when {
                kind == "pin" && off -> "no longer pinned to the top"
                kind == "pin" -> "pinned to the top"
                off -> "no longer muted"
                else -> "muted"
            }
            return Helper.Result("${app.second} is $what.", true, "")
        }

        // Quiet hours with times: "quiet hours from 11pm to 7am"
        if (w.contains("quiet") && (w.contains("hours") || w.contains("time") || w.contains("from") || w.contains("between"))) {
            val times = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?", RegexOption.IGNORE_CASE).findAll(low)
                .map { m -> toMinutes(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { "0" }.toInt(), m.groupValues[3].lowercase()) }
                .filter { it >= 0 }.toList()
            if (times.size >= 2) {
                Prefs.setQuietStart(c, times[0])
                Prefs.setQuietEnd(c, times[1])
                Prefs.setQuietOn(c, true)
                redraw(c)
                return Helper.Result("Quiet hours are on from ${hhmm(times[0])} to ${hhmm(times[1])}.", true, "")
            }
        }

        // Card buttons under a message: hide, show, or move to the top, the bottom or a place
        val onCard = (w.contains("button") || w.contains("buttons") || w.contains("card")) && w.none { it in widgetWords }
        val key = CARD_BUTTONS.firstOrNull { (_, words, _) -> words.any { it in w } }
        if (onCard && key != null) {
            val (k, _, title) = key
            val moving = w.any { it in setOf("move", "put", "place") }
            if (!moving && (w.any { it in setOf("hide", "remove", "without", "off", "stop") } || w.any { it in setOf("show", "bring", "back", "on") })) {
                val hide = w.any { it in setOf("hide", "remove", "without", "off", "stop") }
                val set = Prefs.cardBtnHidden(c).toMutableSet()
                if (hide) set.add(k) else set.remove(k)
                Prefs.setCardBtnHidden(c, set)
                redraw(c)
                return Helper.Result("$title is ${if (hide) "hidden" else "shown"} under messages.", true, "")
            }
            if (moving) {
                val order = Prefs.cardBtnOrder(c).toMutableList()
                order.remove(k)
                val target = when {
                    w.any { it in setOf("top", "first", "start", "beginning") } -> 0
                    w.any { it in setOf("bottom", "last", "end") } -> order.size
                    else -> Regex("(\\d+)").find(low)?.groupValues?.get(1)?.toIntOrNull()?.minus(1)
                }
                if (target != null) {
                    order.add(target.coerceIn(0, order.size), k)
                    Prefs.setCardBtnOrder(c, order)
                    redraw(c)
                    return Helper.Result("$title is now at place ${order.indexOf(k) + 1} under messages.", true, "")
                }
            }
        }

        // My pages: "add page Work with WhatsApp and Gmail", "delete page Work", "add Gmail to page Work"
        Regex("^(?:please )?(?:add|make|create|new)\\s+(?:a |my )?(?:new )?page\\s+(?:called |named )?(.+?)(?:\\s+with\\s+(.+))?$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val name = m.groupValues[1].trim().trim('"').take(30)
            val names = m.groupValues[2].split(Regex("\\s*(?:,| and )\\s*")).map { it.trim() }.filter { it.isNotEmpty() }
            val found = names.map { n -> findApp(c, n) ?: return Helper.Result("I did not find an app called \"$n\".", false, "") }
            val pkgs = found.map { it.first }
            val notOn = found.filter { it.first !in Prefs.enabled(c) }
            if (notOn.isNotEmpty()) {
                return Helper.Result("Choose ${notOn.joinToString(", ") { it.second }} on the main screen first, then add them to a page.", false, "")
            }
            val pages = Prefs.customPages(c)
            val idx = pages.indexOfFirst { it.name.equals(name, ignoreCase = true) }
            val base = pages.map { p -> p.copy(apps = p.apps.filter { it !in pkgs }) }.toMutableList()
            if (idx >= 0) base[idx] = base[idx].copy(apps = base[idx].apps + pkgs) else base.add(CPage(name, pkgs, emptyList()))
            Prefs.setCustomPages(c, base)
            Prefs.setScrollMode(c, 2)
            redraw(c)
            return Helper.Result("Page \"$name\" is ready${if (pkgs.isEmpty()) "" else " with ${found.joinToString(", ") { it.second }}"}. My pages is on.", true, "")
        }
        Regex("^(?:please )?(?:delete|remove)\\s+(?:the )?page\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val name = m.groupValues[1].trim()
            val pages = Prefs.customPages(c)
            if (pages.none { it.name.equals(name, ignoreCase = true) }) return Helper.Result("There is no page called \"$name\".", false, "")
            Prefs.setCustomPages(c, pages.filter { !it.name.equals(name, ignoreCase = true) })
            redraw(c)
            return Helper.Result("Deleted the page \"$name\".", true, "")
        }
        Regex("^(?:please )?(?:add|put|move)\\s+(.+?)\\s+(?:to|on)\\s+(?:the )?page\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val appName = m.groupValues[1].trim()
            val name = m.groupValues[2].trim()
            val pages = Prefs.customPages(c)
            val idx = pages.indexOfFirst { it.name.equals(name, ignoreCase = true) }
            if (idx >= 0) {
                val app = findApp(c, appName) ?: return Helper.Result("I did not find an app called \"$appName\".", false, "")
                val base = pages.map { p -> p.copy(apps = p.apps.filter { it != app.first }) }.toMutableList()
                base[idx] = base[idx].copy(apps = base[idx].apps + app.first)
                Prefs.setCustomPages(c, base)
                redraw(c)
                return Helper.Result("${app.second} is on the page \"${base[idx].name}\".", true, "")
            }
        }

        // Animation of one part: "animation for the panel open fade", "turn off the mic animation".
        // Also: a part with no style asks which style (buttons), a style with no part asks which part (buttons),
        // "all animations fade" sets every part that has that style, "what animations can the mic have" lists them.
        if (w.contains("animation") || w.contains("animations")) {
            val el = Alive.ELEMENTS.firstOrNull { e -> ANIM_WORDS[e.key].orEmpty().any { it in w } }
            val allWords = w.any { it in setOf("all", "every", "everything", "each") }
            val off = w.any { it == "off" || it == "none" }
            val asksList = w.any { it in setOf("what", "which", "options", "styles", "list", "choices", "available", "kinds") }
            val aboutSpeed = w.any { it in setOf("faster", "slower", "quicker", "speed", "slow", "fast", "normal", "quick") }
            if (el != null) {
                val name = el.label.substringBefore(" (")
                val partWord = ANIM_WORDS[el.key]?.firstOrNull() ?: el.key
                if (asksList) {
                    return Helper.Result("$name can use: " + el.styles.joinToString(", ") { it.second } + ", or Off.", false, "")
                }
                val style = el.styles.firstOrNull { st ->
                    w.contains(st.first) || st.second.lowercase().split(Regex("[^a-z]+")).any { it.length >= 4 && it in w }
                }
                val pick = when {
                    style != null -> style.first
                    off -> "off"
                    else -> null
                }
                if (pick != null) {
                    Prefs.setAnimStyle(c, el.key, pick)
                    redraw(c)
                    return Helper.Result(if (pick == "off") "$name has no animation." else "$name now uses ${style!!.second}.", true, "")
                }
                if (!aboutSpeed) {
                    return Helper.Result("Which animation for $name?", false, "",
                        choices = (el.styles.map { it.second to "$partWord animation ${it.first}" } + listOf("Off" to "$partWord animation off")).take(8))
                }
            } else if (!(allWords && off)) {
                val styleKey = Alive.ELEMENTS.flatMap { it.styles }.firstOrNull { st -> w.contains(st.first) }?.first
                if (styleKey != null) {
                    val parts = Alive.ELEMENTS.filter { e -> e.styles.any { it.first == styleKey } }
                    if (allWords) {
                        for (e in parts) Prefs.setAnimStyle(c, e.key, styleKey)
                        redraw(c)
                        return Helper.Result("${parts.size} animations now use $styleKey.", true, "")
                    }
                    return Helper.Result("Which part should use $styleKey?", false, "",
                        choices = (parts.take(6).map { e -> e.label.substringBefore(" (") to "${ANIM_WORDS[e.key]?.firstOrNull() ?: e.key} animation $styleKey" } +
                            listOf("All of them" to "all animations $styleKey")).take(8))
                }
            }
        }
        return null
    }

    /** When a reset was asked for: the time it was asked, so "confirm" only works for a short while. */
    private var resetAskedAt = 0L

    /**
     * The pencil menu's own actions by name: saved layouts (save, load, delete, list) and reset everything.
     * Reset asks first; the next "confirm" within two minutes does it.
     */
    private fun pencil(c: Context, input: String): Helper.Result? {
        val raw = input.trim().trimEnd('.', '!', '?')
        val lower = raw.lowercase().replace(Regex("\\s+"), " ")

        Regex("^(?:please )?(?:save|store|keep)\\s+(?:this |the |my |current )?(?:layout|look|widget|arrangement)(?:\\s+(?:as|called|named))?\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(raw)?.let {
            val name = it.groupValues[1].trim().trim('"').take(30)
            val ok = Prefs.savePreset(c, name)
            return Helper.Result(if (ok) "Saved the layout as \"$name\". Load it with \"load layout $name\"." else "Type a name for the layout first.", false, "")
        }
        Regex("^(?:please )?(?:load|open|use|apply|restore)\\s+(?:the |my |saved )?layout\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            val wanted = it.groupValues[1].trim()
            val name = Prefs.presetNames(c).firstOrNull { n -> n.equals(wanted, ignoreCase = true) } ?: wanted
            if (name !in Prefs.presetNames(c)) {
                val have = Prefs.presetNames(c)
                return Helper.Result(if (have.isEmpty()) "You have no saved layouts yet. Save one with \"save this layout as Work\"."
                    else "There is no layout called \"$wanted\". Saved layouts: ${have.joinToString(", ")}.", false, "")
            }
            val ok = Prefs.loadPreset(c, name, Prefs.SCOPE_PENCIL)
            redraw(c)
            return Helper.Result(if (ok) "Loaded the layout \"$name\"." else "Could not load \"$name\".", ok, "")
        }
        Regex("^(?:please )?(?:delete|remove|forget)\\s+(?:the |my )?layout\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            val wanted = it.groupValues[1].trim()
            val name = Prefs.presetNames(c).firstOrNull { n -> n.equals(wanted, ignoreCase = true) }
                ?: return Helper.Result("There is no layout called \"$wanted\".", false, "")
            Prefs.deletePreset(c, name)
            return Helper.Result("Deleted the layout \"$name\".", false, "")
        }
        if (Regex("^(?:please )?(?:list|show|which|what are my|what)\\s+(?:my |the |saved )?layouts?\\??$").matches(lower)) {
            val have = Prefs.presetNames(c)
            return Helper.Result(if (have.isEmpty()) "You have no saved layouts yet." else "Saved layouts: ${have.joinToString(", ")}.", false, "")
        }
        val wantsReset = Regex("\\b(reset|start over|back to normal|back to default)\\b").containsMatchIn(lower) &&
            Regex("\\b(everything|all|the widget|the look|the whole|default|standard)\\b").containsMatchIn(lower)
        if (wantsReset && !Regex("\\b(icon|text|colour|color|size)\\b").containsMatchIn(lower)) {
            resetAskedAt = System.currentTimeMillis()
            return Helper.Result("This puts the widget back to the standard layout and removes ALL themes, colours, sizes and moved places. " +
                "Your apps, contacts, shortcuts and notes are kept. Say \"confirm reset\" within two minutes to do it.", false, "")
        }
        if (Regex("\\b(confirm|yes)\\b").containsMatchIn(lower) && System.currentTimeMillis() - resetAskedAt < 120_000L) {
            resetAskedAt = 0L
            Prefs.resetAllLook(c, Prefs.SCOPE_PENCIL)
            redraw(c)
            return Helper.Result("Everything is back to the default look. You can undo this from the pencil menu.", true, "")
        }
        return null
    }


    /**
     * The shape (hexagon, circle...) behind a shortcut: "remove the pic shortcut background", "no background on shortcut 2",
     * "remove the hexagon from the shortcuts", "bring back the pic shortcut background". Only when the sentence names the
     * shortcuts (or the pic) so the widget / panel / dial background commands work as before.
     */
    private fun shortcutBackground(c: Context, input: String): Helper.Result? {
        val raw = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
        val bgWord = raw.any { it in setOf("background", "backgrounds", "bg", "hexagon", "backdrop", "shape") }
        val aboutShortcut = raw.any { it in setOf("shortcut", "shortcuts", "pic", "pinned") }
        if (!bgWord || !aboutShortcut) return null
        if (raw.any { it in setOf("widget", "panel", "dial", "dials", "window", "picture", "colour", "color", "size", "opacity", "transparent") } && !raw.contains("shortcut") && !raw.contains("shortcuts")) return null
        val backOn = raw.any { it in setOf("bring", "restore", "show", "add", "enable", "with", "again", "back") } && !raw.any { it in REMOVE_WORDS || it in setOf("hide", "no", "without", "off", "disable") }
        val max = Prefs.QUICK_SLOTS
        val (slot, _) = slotOf(input, words(input), max)
        val targets: List<Int> = when {
            slot != null -> listOf(slot - 1)
            raw.contains("pic") || raw.contains("pinned") -> (0 until max).filter { Prefs.quick(c, it)?.type == "pic" }
            else -> (0 until max).filter { Prefs.quick(c, it) != null }
        }
        if (targets.isEmpty() || targets.any { Prefs.quick(c, it) == null }) {
            return Helper.Result("I did not find that shortcut. Say its number, for example: remove the background of shortcut 2.", false, "")
        }
        for (i in targets) Prefs.setQuickNoBg(c, i, !backOn)
        redraw(c)
        val names = targets.joinToString(", ") { "${it + 1} (${Prefs.quick(c, it)?.name})" }
        return Helper.Result(if (backOn) "Shortcut $names has its background shape again." else "Shortcut $names now has no background shape. Say \"bring back the background of shortcut ${targets.first() + 1}\" to undo.", true, "")
    }

    /**
     * The word under a shortcut circle: "remove the word pic from the picture icon", "hide the name of shortcut 2",
     * "show the name of the pic again". Only for the pinned pic or a numbered shortcut, so the sentences about the
     * names under all circles (size, colour, on / off) work as before.
     */
    private fun shortcutName(c: Context, input: String): Helper.Result? {
        val raw = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
        if (raw.none { it in setOf("word", "words", "name", "names", "label", "labels", "caption") }) return null
        if (raw.any { it in setOf("size", "bigger", "smaller", "colour", "color", "dial", "dials", "fast", "background", "bg") }) return null
        val max = Prefs.QUICK_SLOTS
        val (slot, _) = slotOf(input, words(input), max)
        val aboutPic = raw.any { it in setOf("pic", "pics", "pinned", "picture") }
        if (!aboutPic && slot == null) return null
        val backOn = raw.any { it in setOf("bring", "restore", "show", "add", "enable", "with", "again", "back") } && !raw.any { it in REMOVE_WORDS || it in setOf("hide", "no", "without", "off", "disable") }
        val targets: List<Int> = if (slot != null) listOf(slot - 1) else (0 until max).filter { Prefs.quick(c, it)?.type == "pic" }
        if (targets.isEmpty() || targets.any { Prefs.quick(c, it) == null }) {
            return Helper.Result("I did not find that shortcut. Say its number, for example: hide the name of shortcut 2.", false, "")
        }
        for (i in targets) Prefs.setQuickNoName(c, i, !backOn)
        redraw(c)
        val names = targets.joinToString(", ") { "${it + 1} (${Prefs.quick(c, it)?.name})" }
        return Helper.Result(if (backOn) "Shortcut $names shows its name again." else "The name under shortcut $names is hidden. Say \"show the name of shortcut ${targets.first() + 1}\" to bring it back.", true, "")
    }

    // ======================================================================================================
    // v1.1.94: more of Settings and the pencil menu by sentence (per-item size, per-app colour, mute one chat,
    // order of apps / top row / widget sections, snooze, tile border style, resets, merge, backup file, + dialog)
    // ======================================================================================================

    private var pendingKind = ""
    private var pendingAt = 0L

    private val ITEM_NAMES = mapOf(
        "clock" to "w_clock", "weather" to "w_weather", "date" to "w_date", "merged" to "w_merge", "where" to "w_where",
        "title" to "w_title", "inbox" to "w_title", "count" to "w_count", "badge" to "w_count", "bell" to "w_bell", "mic" to "w_mic",
        "note" to "w_note", "notes" to "w_note", "clear" to "w_clear", "gear" to "w_gear", "pencil" to "w_edit", "refresh" to "w_refresh",
        "music" to "w_music", "song" to "w_music", "player" to "w_music"
    )
    private val ITEM_GROUPS = listOf(
        "Top_row" to listOf("w_clock", "w_weather", "w_date", "w_merge", "w_where"),
        "Fast_dial_circles" to (0 until Prefs.DIAL_SLOTS).map { "d$it" },
        "Shortcuts_row_circles" to (0 until Prefs.QUICK_SLOTS).map { "q$it" },
        "Inbox_row" to listOf("w_title", "w_count", "w_bell", "w_mic", "w_note", "w_clear", "w_gear", "w_edit", "w_refresh")
    )
    private val UP_WORDS = setOf("bigger", "larger", "wider", "taller", "increase", "enlarge", "grow", "more", "longer")
    private val DOWN_WORDS = setOf("smaller", "narrower", "shorter", "decrease", "reduce", "shrink", "less", "tinier")

    private fun more(c: Context, input: String): Helper.Result? {
        val raw = input.trim().trimEnd('.', '!', '?')
        val lower = raw.lowercase().replace(Regex("\\s+"), " ")
        val t = lower.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (t.isEmpty()) return null
        return gapActions(c, raw, lower, t) ?: looksLikeIcon(c, t) ?: sameSize(c, lower, t) ?: confirmPending(c, lower, t) ?: rowControl(c, lower, t) ?: itemSize(c, lower, t) ?: appColour(c, raw, lower) ?: muteChat(c, raw, lower) ?: settingsExtras(c, raw, lower)
            ?: appOrder(c, raw, lower, t) ?: topRowOrder(c, lower, t) ?: blocks(c, lower, t) ?: snooze(c, lower, t)
            ?: tileBorder(c, t) ?: resets(c, lower, t) ?: mergeItems(c, lower, t) ?: backupFile(c, t) ?: plusDialog(c, t) ?: dragHint(t)
    }

    private val SAME_FILLER = setOf("make", "the", "and", "all", "same", "size", "sizes", "sized", "equal", "equally", "icon", "icons", "them", "these", "those",
        "every", "each", "set", "please", "to", "of", "for", "a", "an", "should", "be", "let", "lets", "button", "buttons", "item", "items", "widget", "one", "like", "then",
        "match", "matches", "matching", "matched", "identical", "uniform", "uniformly", "alike", "consistent", "shortcut", "shortcuts", "in", "as", "with")
    private val PIC_WORDS = setOf("pic", "picture", "photo", "image")

    private val SAME_ALIKE = setOf("same", "equal", "equally", "match", "matches", "matching", "matched", "identical", "uniform", "uniformly", "alike", "consistent")
    private val MATCH_WORDS = setOf("match", "matches", "matching", "matched")
    private val COLOUR_WORDS = setOf("colour", "colours", "color", "colors", "theme", "font", "background", "style", "shape", "border", "borders")
    private val FIXED_ICON = mapOf("mic" to "w_mic", "microphone" to "w_mic", "recorder" to "w_mic", "pencil" to "w_edit", "pen" to "w_edit", "edit" to "w_edit",
        "note" to "w_note", "notes" to "w_note", "gear" to "w_gear", "cog" to "w_gear", "settings" to "w_gear")
    private val FIXED_NAME = mapOf("w_mic" to "Mic", "w_edit" to "Pencil", "w_note" to "Notes", "w_gear" to "Gear")

    /** The icons the words name: mic, pencil, notes, gear, and shortcuts by their name ("pic"). */
    private fun iconKeys(c: Context, words: List<String>): LinkedHashSet<String> {
        val keys = LinkedHashSet<String>()
        for (w in words) FIXED_ICON[w]?.let { keys.add(it) }
        for (w in words) {
            if (w in FIXED_ICON || w.length < 3 || w in SAME_FILLER) continue
            val alts = if (w in PIC_WORDS) PIC_WORDS else setOf(w)
            var found = false
            for (i in 0 until Prefs.QUICK_SLOTS) {
                val q = Prefs.quick(c, i) ?: continue
                val n = q.name.lowercase().trim()
                if (alts.any { a -> n == a || (a.length >= 3 && n.startsWith(a)) }) { keys.add("q$i"); found = true }
            }
            if (!found && w in PIC_WORDS) for (i in 0 until Prefs.QUICK_SLOTS) if (Prefs.quick(c, i)?.type == "pic") keys.add("q$i")
        }
        return keys
    }

    /** "all the icons": the four fixed icons and every shortcut. "all the shortcuts": every shortcut only. */
    private fun allIcons(c: Context, t: List<String>): List<String> {
        val all = t.any { it == "all" || it == "every" || it == "each" }
        val iconWord = t.any { it == "icon" || it == "icons" }
        val shortcutWord = t.any { it == "shortcut" || it == "shortcuts" }
        val out = ArrayList<String>()
        if (all && iconWord) out.addAll(listOf("w_mic", "w_edit", "w_note", "w_gear"))
        if (all && (iconWord || shortcutWord)) for (i in 0 until Prefs.QUICK_SLOTS) if (Prefs.quick(c, i) != null) out.add("q$i")
        return out
    }

    private fun iconName(c: Context, k: String): String = FIXED_NAME[k]
        ?: (Prefs.quick(c, k.drop(1).toIntOrNull() ?: 0)?.name?.let { "$it shortcut" } ?: k)

    /**
     * The visible size of an icon at 100%. What the eye sees is the drawn emoji, not its box: a key, a note and a crayon
     * fill very different parts of the same box. An emoji picture (mic, gear, shortcut) is drawn at 78% of its box;
     * a text emoji (notes, pencil) at its text size.
     */
    private fun iconSize100(c: Context, k: String): Float {
        val head = Prefs.blockScale(c, "head") / 100f
        return when (k) {
            "w_mic" -> Prefs.micSize(c) * head * Look.inkFraction(Prefs.emojiOf(c, "mic")) * (if (Prefs.emojiOf(c, "mic").isEmpty()) 1f else 0.78f)
            "w_gear" -> Prefs.gearSize(c) * head * Look.inkFraction(Prefs.emojiOf(c, "gear")) * (if (Prefs.emojiOf(c, "gear").isEmpty()) 1f else 0.78f)
            "w_edit" -> 16f * head * Look.inkFraction(Prefs.emojiOf(c, "edit").ifEmpty { "✎" })
            "w_note" -> 13f * head * Prefs.partSize(c, "note") / 100f * Look.scale(c) * Look.inkFraction(Prefs.emojiOf(c, "note").ifEmpty { "N" })
            else -> {
                val i = k.drop(1).toIntOrNull() ?: 0
                val pe = Prefs.quickPicEmoji(c, i)
                val pic = Prefs.quick(c, i)?.type == "pic" && pe.isEmpty()
                val f = if (pic) (if (Prefs.picInside(c)) 0.72f else 0.94f) else 0.62f
                val box = Prefs.dialSize(c) * (Prefs.blockScale(c, "quick") / 100f) * minOf(Prefs.itemW(c, k), Prefs.itemH(c, k)) / 100f * f
                if (pe.isNotEmpty()) box * 0.78f * Look.inkFraction(pe) else box
            }
        }
    }

    /** Sets each icon so it looks [target] big. Returns the words for the reply, and whether one hit the 50 to 250% limit. */
    private fun setIconsTo(c: Context, keys: List<String>, target: Float): Pair<List<String>, Boolean> {
        val parts = ArrayList<String>()
        var clamped = false
        for (k in keys) {
            val raw = Math.round(target / iconSize100(c, k) * 100f)
            val v = raw.coerceIn(50, 250)
            if (v != raw) clamped = true
            Prefs.setItemScale(c, k, v)
            parts.add("${iconName(c, k)} $v%")
        }
        return parts to clamped
    }

    /** The reply after icons were set, plus the free-layout line-up (which joins the same Undo step as the sizes). */
    private fun finishSameSize(c: Context, keys: List<String>, parts: List<String>, clamped: Boolean, lead: String): Helper.Result {
        val lined = Prefs.freeOn(c) && alignRows(c, keys.map { it.removePrefix("w_") }).also { if (it) Prefs.joinNextStep() }
        return Helper.Result(lead + parts.joinToString(", ") + "." +
            (if (lined) " The rows are also fixed: nothing overlaps, they sit on one line and are spaced evenly." else "") +
            (if (clamped) " One of them could not go all the way (the limit is 50 to 250%), so it is as close as it can get." else "") +
            " Say \"undo\" to go back.", true, "")
    }

    /**
     * Icons of the same size, three ways to say it:
     *  - "make the mic, pencil, pic and notes icons the same size": every icon named gets the biggest one's visible size.
     *  - "make the notes match the mic": the icon after "match" is the reference and does not move; the others copy its size.
     *  - "make all the icons the same size": the mic, pencil, notes and gear plus every shortcut ("all the shortcuts": every shortcut).
     * Each icon has its own starting size, so the same percentage would not look the same. One Undo takes back the sizes and the line-up.
     */
    private fun sameSize(c: Context, lower: String, t: List<String>): Helper.Result? {
        val sizeTalk = t.any { it in SAME_ALIKE } && t.any { it == "size" || it == "sized" || it == "sizes" }
        val mi = t.indexOfFirst { it in MATCH_WORDS }
        if (!sizeTalk && mi < 0) return null
        val iconWord = t.any { it == "icon" || it == "icons" }

        // "make the notes match the mic": the reference is the icon named after "match"
        if (mi >= 0 && t.none { it in COLOUR_WORDS }) {
            val ref = iconKeys(c, t.subList(mi + 1, t.size)).firstOrNull { iconSize100(c, it) > 0f }
            if (ref != null) {
                val others = LinkedHashSet<String>(iconKeys(c, t.subList(0, mi)))
                others.addAll(allIcons(c, t))
                others.remove(ref)
                val list = others.filter { iconSize100(c, it) > 0f }
                if (list.isEmpty()) return null
                val before = Prefs.fullJson(c)
                val target = iconSize100(c, ref) * Prefs.itemScale(c, ref) / 100f
                val (parts, clamped) = setIconsTo(c, list, target)
                redraw(c)
                ChangeTracker.recordHelperStep(c, before, "Same size as ${iconName(c, ref)}")
                return finishSameSize(c, list + ref, parts, clamped, "Same size as ${iconName(c, ref)} now: ")
            }
        }

        val keys = LinkedHashSet<String>(iconKeys(c, t))
        keys.addAll(allIcons(c, t))
        if (keys.size < 2) {
            return if (iconWord) Helper.Result("Which icons? Name at least two, for example: \"make the mic, pencil and notes icons the same size\".", false, "") else null
        }
        val list = keys.toList().filter { iconSize100(c, it) > 0f }
        if (list.size < 2) return null
        val before = Prefs.fullJson(c)
        val target = list.maxOf { iconSize100(c, it) * Prefs.itemScale(c, it) / 100f }
        val (parts, clamped) = setIconsTo(c, list, target)
        redraw(c)
        ChangeTracker.recordHelperStep(c, before, "Same size icons")
        return finishSameSize(c, list, parts, clamped, "Same size now: ")
    }

    /**
     * "make the pic shortcut look like an icon": removes its background shape and its name, and gives it the size of the mic
     * (or of the icon named after "like", as in "look like the notes"). One step for Undo.
     */
    private fun looksLikeIcon(c: Context, t: List<String>): Helper.Result? {
        val li = t.indexOfFirst { it == "look" || it == "looks" || it == "looking" }
        if (li < 1 || t.getOrNull(li + 1) != "like") return null
        val subject = iconKeys(c, t.subList(0, li)).filter { it.startsWith("q") && iconSize100(c, it) > 0f }
        if (subject.isEmpty()) return null
        val ref = iconKeys(c, t.subList(li + 2, t.size)).firstOrNull { it !in subject && iconSize100(c, it) > 0f } ?: "w_mic"
        val before = Prefs.fullJson(c)
        for (k in subject) {
            val i = k.drop(1).toInt()
            Prefs.setQuickNoBg(c, i, true)
            Prefs.setQuickNoName(c, i, true)
        }
        val target = iconSize100(c, ref) * Prefs.itemScale(c, ref) / 100f
        val (parts, clamped) = setIconsTo(c, subject, target)
        redraw(c)
        ChangeTracker.recordHelperStep(c, before, "Icon look")
        return Helper.Result(parts.joinToString(", ") + " now looks like ${iconName(c, ref)}: no background shape, no name, the same size." +
            (if (clamped) " It could not go all the way (the limit is 50 to 250%), so it is as close as it can get." else "") +
            " Say \"undo\" to go back.", true, "")
    }

    /** Free layout: opens Move for a moment to fix overlaps, put the rows of these items on one line and space them evenly. */
    private fun alignRows(c: Context, keys: List<String>): Boolean = try {
        // mode 3: fix overlaps, line up, space evenly; only the rows that hold these items
        val i = Intent(c, com.example.notiftiles.v2.EditorActivity::class.java).putExtra("auto_tidy", true).putExtra("tidy_mode", 3)
            .putExtra("tidy_keys", keys.toTypedArray())
        if (c !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
        true
    } catch (e: Exception) {
        false
    }

    private fun number(s: String): Int? = Regex("(?<![0-9.])([0-9]{1,3})(?![0-9])").find(s)?.groupValues?.get(1)?.toIntOrNull()

    private fun confirmPending(c: Context, lower: String, t: List<String>): Helper.Result? {
        if (!t.contains("confirm")) return null
        val kind = when {
            t.contains("arrangement") || t.contains("arrange") -> "arrange"
            t.contains("free") -> "free"
            t.contains("model") -> "model"
            else -> return null
        }
        if (pendingKind != kind || System.currentTimeMillis() - pendingAt > 120_000L) {
            return Helper.Result(if (kind == "model") "Say \"remove the language model\" first, then confirm within two minutes."
                else "Say \"reset the ${if (kind == "free") "free layout" else "arrangement"}\" first, then confirm within two minutes.", false, "")
        }
        pendingKind = ""
        if (kind == "model") {
            LocalModel.remove(c)
            return Helper.Result("The language model is removed. Say \"download the language model\" to get it again.", true, "")
        }
        if (kind == "arrange") Prefs.resetArrange(c) else Prefs.resetFree(c)
        redraw(c)
        return Helper.Result(if (kind == "arrange") "The arrangement (row order, section order and sizes) is back to the default." else "The free layout is switched off and all moved places are forgotten.", true, "")
    }


    private val ROW_LABEL = mapOf("clock" to "Clock", "weather" to "Weather", "date" to "Date", "maps" to "Where to?", "title" to "Inbox title",
        "count" to "Count", "bell" to "Bell", "mic" to "Mic", "note" to "+ Note", "clear" to "Clear all", "edit" to "Pencil", "gear" to "Gear", "music" to "Music tile")
    private val ROW_VERBS = setOf("move", "put", "send", "place", "bring", "shift", "add", "take", "keep")

    private fun rowText(c: Context): String {
        val r = Prefs.rows(c)
        fun f(l: List<String>?) = (l ?: emptyList()).joinToString(", ") { ROW_LABEL[it] ?: it }
        return "Top row: ${f(r["top"])}.  Inbox row: ${f(r["head"])}."
    }

    /**
     * Which items sit in which row (the top row with the clock, or the Inbox row with the title and Clear all):
     * "move the mic to the top row", "put the mic and + note in the top row", "move the clock to the inbox row first",
     * "put the mic in the top row after the date", "put the mic back", "what is in the top row", "reset the rows".
     */
    private fun rowControl(c: Context, lower: String, t: List<String>): Helper.Result? {
        val rowRx = Regex("\\b(?:(?:to|in|into|onto|on|at)\\s+)?(?:the\\s+)?(top|upper|first|inbox|header|head|title|bottom|lower|second)\\s+(?:row|line)\\b")
        val rm = rowRx.find(lower)
        val inboxWord = Regex("\\b(?:to|in|into|onto|on)\\s+(?:the\\s+)?(inbox|header)\\b(?!\\s+(?:title|row|line))").find(lower)
        val rowsWord = t.contains("rows")

        // What is where
        val asks = (t.firstOrNull() ?: "") in setOf("what", "which", "list", "show", "tell", "where") && (rm != null || rowsWord) && t.none { it in ROW_VERBS }
        if (asks && t.none { it in setOf("shortcut", "shortcuts", "dial", "gap", "gaps", "space", "spaces") }) return Helper.Result(rowText(c), false, "")

        // Put every item back in its usual row
        if (rowsWord && t.any { it in setOf("reset", "restore", "default", "normal", "usual", "original") } && t.none { it in setOf("arrangement", "arrange", "free", "layout", "gap", "gaps") }) {
            Prefs.setRows(c, Prefs.TOP_ITEMS, Prefs.HEAD_ITEMS)
            redraw(c)
            return Helper.Result("Every item is back in its usual row. " + rowText(c), true, "")
        }

        if (t.none { it in ROW_VERBS }) return null
        // Shortcuts, dials and whole sections are not row items (the section commands handle them)
        if (t.any { it in setOf("shortcut", "shortcuts", "dial", "dials", "section", "block", "page", "pages") }) return null
        // The items that are named (the row words are cut out first, so "inbox row" does not count as the Inbox title)
        var text = lower
        if (rm != null) text = text.replaceRange(rm.range, " ")
        inboxWord?.let { text = text.replace(it.value, " ") }
        val rel = Regex("\\b(before|after)\\b(.*)$").find(text)
        val moverText = if (rel != null) text.substring(0, rel.range.first) else text
        val movers = LayoutHelper.itemsIn(moverText)
        if (movers.isEmpty()) return null
        val anchor = if (rel != null) LayoutHelper.itemsIn(rel.groupValues[2]).firstOrNull { it !in movers } else null

        val back = (rm == null && inboxWord == null) && t.contains("back") && t.any { it in setOf("row", "rows", "usual", "normal", "original", "old", "own", "default", "place", "spot") }
        if (rm == null && inboxWord == null && !back) return null
        if (Prefs.freeOn(c)) {
            return Helper.Result("The free layout is on, so items are not in rows. Say \"turn the free layout off\" first, or drag the item in Pencil > Move.", false, "")
        }
        val r = Prefs.rows(c)
        val top = (r["top"] ?: emptyList()).toMutableList()
        val head = (r["head"] ?: emptyList()).toMutableList()
        for (m in movers) { top.remove(m); head.remove(m) }
        val toTop = if (back) null else when (rm?.groupValues?.get(1) ?: inboxWord?.groupValues?.get(1)) {
            "top", "upper", "first" -> true
            else -> false
        }
        if (back) {
            for (m in movers) {
                val dest = if (m in Prefs.TOP_ITEMS) top else head
                val mine = Prefs.ALL_ITEMS.indexOf(m)
                val at = dest.indexOfFirst { Prefs.ALL_ITEMS.indexOf(it) > mine }
                if (at < 0) dest.add(m) else dest.add(at, m)
            }
            Prefs.setRows(c, top, head)
            redraw(c)
            return Helper.Result("${movers.joinToString(" and ") { ROW_LABEL[it] ?: it }} back in the usual row. " + rowText(c), true, "")
        }
        val dest = if (toTop == true) top else head
        var at = when {
            anchor != null -> {
                val i = dest.indexOf(anchor)
                if (i < 0) return Helper.Result("${ROW_LABEL[anchor] ?: anchor} is not in that row, so I cannot put anything ${rel?.groupValues?.get(1)} it.", false, "")
                if (rel?.groupValues?.get(1) == "after") i + 1 else i
            }
            t.any { it in setOf("first", "start", "beginning", "left") } && !(rm?.groupValues?.get(1) == "first") -> 0
            t.any { it in setOf("last", "end", "right") } -> dest.size
            else -> dest.size
        }
        // "the first row" means the top row, not "at the start"
        for (m in movers) { dest.add(at.coerceAtMost(dest.size), m); at++ }
        Prefs.setRows(c, top, head)
        redraw(c)
        return Helper.Result("${movers.joinToString(" and ") { ROW_LABEL[it] ?: it }} ${if (movers.size > 1) "are" else "is"} now in the ${if (toTop == true) "top" else "Inbox"} row. " + rowText(c), true, "")
    }

    /** "dial 2 size 150", "make shortcut 3 wider", "make the clock taller", "mic size 120 item only". Per item, like Arrange & resize. */
    private fun itemSize(c: Context, lower: String, t: List<String>): Helper.Result? {
        val kind = when {
            t.any { it in setOf("width", "wider", "narrower", "wide", "narrow") } -> 1
            t.any { it in setOf("height", "taller", "shorter", "tall", "short") } -> 2
            t.any { it in setOf("size", "bigger", "smaller", "larger", "enlarge", "shrink", "increase", "decrease", "reduce", "grow") } -> 0
            else -> return null
        }
        var rest = lower
        var key: String? = null
        var label = ""
        val dm = Regex("dial\\s*#?\\s*([1-5])(?![0-9])").find(lower)
        val sm = Regex("shortcut\\s*#?\\s*([1-5])(?![0-9])").find(lower)
        if (dm != null && sm == null) { key = "d" + (dm.groupValues[1].toInt() - 1); label = "Fast dial ${dm.groupValues[1]}"; rest = lower.removeRange(dm.range) }
        else if (sm != null && dm == null) { key = "q" + (sm.groupValues[1].toInt() - 1); label = "Shortcut ${sm.groupValues[1]}"; rest = lower.removeRange(sm.range) }
        else if (dm == null && sm == null) {
            return null   // a named item (clock, mic ...) is handled by the layout helper, which uses the same keys
        } else return null
        val k = key ?: return null
        val isBox = k in setOf("w_clock", "w_weather", "w_date", "w_merge") || k.startsWith("d") || k.startsWith("q")
        if (kind == 1 && !isBox) return Helper.Result("$label has no shape of its own, so only its size can change. Say \"make the $label bigger, item only\".", false, "")
        if (kind == 2 && !isBox && k != "w_where") return Helper.Result("$label has no shape of its own, so only its size can change.", false, "")
        val what = when (kind) { 1 -> "shape width"; 2 -> "shape height"; else -> "size" }
        val cur = when (kind) { 1 -> Prefs.itemW(c, k); 2 -> Prefs.itemH(c, k); else -> Prefs.itemScale(c, k) }
        val num = number(rest)
        val big = t.any { it in setOf("much", "lot", "way", "far") }
        val upW = t.any { it in UP_WORDS }
        val downW = t.any { it in DOWN_WORDS }
        val pct = ItemCommand.percentOf(lower)
        val v = when {
            t.any { it in setOf("reset", "normal", "default", "original") } -> 100
            pct != null && (upW != downW) && t.none { it == "to" || it == "at" } -> ItemCommand.pctValue(cur, upW, pct)
            num == null && !upW && !downW ->
                return Helper.Result("How big? For example: \"$label $what 150\" (50 to 250, 100 = as designed) or \"make $label bigger\".", false, "")
            // the same rules as every other item (see ItemCommand): "bigger 10%" is a step, "150" alone is the value
            else -> ItemCommand.value(num, cur, upW, downW, t.contains("by"), t.contains("to") || t.contains("at"), if (big) 40 else 20)
        }.coerceIn(50, 250)
        val group = ITEM_GROUPS.firstOrNull { k in it.second }
        val targets = if (group != null && group.second.size > 1 && Prefs.matchRow(c, group.first)) group.second else listOf(k)
        for (x in targets) {
            val box = x in setOf("w_clock", "w_weather", "w_date", "w_merge") || x.startsWith("d") || x.startsWith("q")
            when (kind) {
                0 -> Prefs.setItemScale(c, x, v)
                1 -> if (box) Prefs.setItemW(c, x, v)
                else -> if (box || x == "w_where") Prefs.setItemH(c, x, v)
            }
        }
        redraw(c)
        return Helper.Result("$label $what is now $v%." + (if (targets.size > 1) " The whole row follows because \"Same size for every item\" is on." else ""), true, "")
    }

    private fun colourFrom(text: String): Int? {
        val hex = Regex("#([0-9a-fA-F]{6})").find(text)
        if (hex != null) return (0xFF000000.toInt()) or hex.groupValues[1].toInt(16)
        return text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.reversed().firstNotNullOfOrNull { Helper.colourOf(it) }
    }

    private fun strongApp(c: Context, name: String): Pair<String, String>? {
        val q = name.lowercase().replace(Regex("^(?:the|my)\\s+"), "").trim()
        if (q.length < 3 || q in setOf("all", "app", "tile", "tiles", "the", "message", "messages")) return null
        val flat = q.replace(" ", "")
        val a = findApp(c, q) ?: return null
        val l = a.second.lowercase().replace(" ", "")
        return if (l.contains(flat) || flat.contains(l)) a else null
    }

    /** "make WhatsApp tiles red", "Gmail tile colour #224466", "set the colour of Gmail tiles to green", "WhatsApp tiles colour auto". */
    private fun appColour(c: Context, raw: String, lower: String): Helper.Result? {
        val m1 = Regex("^(?:please\\s+)?(?:make|set|change|colou?r|paint|turn)?\\s*(?:the\\s+)?(.+?)\\s+(?:tiles?|cards?)(?:\\s+colou?r)?\\s*(?:to|=|:)?\\s*(.+)$", RegexOption.IGNORE_CASE).find(raw)
        val m2 = Regex("^(?:please\\s+)?(?:set|change|make)\\s+(?:the\\s+)?colou?r\\s+of\\s+(?:the\\s+)?(.+?)\\s+(?:tiles?|cards?)\\s*(?:to|=|:)\\s*(.+)$", RegexOption.IGNORE_CASE).find(raw)
        // "colour for WhatsApp tiles", "change the Gmail tiles colour": the app and no colour yet
        val m0 = Regex("^(?:please\\s+)?(?:make|set|change|colou?r|paint)?\\s*(?:the\\s+)?(?:colou?r\\s+(?:of|for)\\s+)?(.+?)\\s+(?:tiles?|cards?)(?:\\s+colou?r)?$", RegexOption.IGNORE_CASE).find(raw)
        // "make WhatsApp green", "Gmail colour red": no word "tiles", so only for an app that has tiles and a sentence that names no other part
        val partWords = setOf("clock", "weather", "date", "text", "widget", "panel", "background", "accent", "icon", "icons", "border", "circle", "circles",
            "dial", "mic", "gear", "note", "title", "pill", "shadow", "settings", "font", "button", "buttons", "shortcut", "shortcuts", "pic", "page")
        val words = lower.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        val m3 = if (words.none { it in partWords }) Regex("^(?:please\\s+)?(?:make|set|change|colou?r|paint)\\s+(?:the\\s+)?(.+?)\\s+(?:colou?r\\s+)?(?:to\\s+)?(auto|automatic|default|reset|#[0-9a-fA-F]{6}|[a-z]+)$", RegexOption.IGNORE_CASE).find(raw) else null
        val m = m2 ?: m1 ?: m3 ?: m0 ?: return null
        val app = strongApp(c, m.groupValues[1]) ?: return null
        if (m === m3 && app.first !in Prefs.enabled(c)) return null
        val asks = listOf("Red" to "red", "Orange" to "orange", "Yellow" to "yellow", "Green" to "green", "Blue" to "blue", "Purple" to "purple", "Pink" to "pink", "Automatic" to "auto")
        val ask = Helper.Result("Which colour for ${app.second} tiles? (Or say a hex code like #224466.)", false, "",
            choices = asks.take(8).map { it.first to "make ${app.second} tiles ${it.second}" })
        if (m === m0) return ask
        val tail = m.groupValues[2].trim()
        val tailWords = tail.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        val reset = tailWords.any { it in setOf("auto", "automatic", "default", "normal", "reset", "none") }
        val col = if (reset) 0 else colourFrom(tail)
        if (col == null) {
            // only a question when the person is asking for a colour; "WhatsApp tiles bigger" belongs to another handler
            val wantsColour = tail.lowercase().contains("colo") || tailWords.all { it in setOf("a", "another", "different", "new", "own", "other", "nice", "pretty", "better", "to") }
            return if (wantsColour) ask else null
        }
        Prefs.setAppColor(c, app.first, col)
        redraw(c)
        return Helper.Result(if (reset) "${app.second} tiles use the automatic colour again." else "${app.second} tiles now have their own colour.", true, "")
    }

    /**
     * v1.1.141: the last gaps found by reading the screens. Weather city by name, where the language model is saved, same size for a whole row,
     * rename a page, the model's size / remove / download, message tiles back to as designed, and the Widget check.
     */
    private fun gapActions(c: Context, raw: String, lower: String, t: List<String>): Helper.Result? {
        // ---- weather city by name: "set the weather city to Cairo"
        val wc = Regex("^(?:please\\s+)?(?:set|change|make|use|switch)\\s+(?:the\\s+)?weather\\s+(?:city|place|location|town)\\s+(?:to|as|=)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)
            ?: Regex("^(?:please\\s+)?(?:show|get|use)\\s+(?:the\\s+)?weather\\s+(?:for|in|of)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)
        if (wc != null) {
            val full = wc.groupValues[1].trim()
            val q = full.substringBefore(",").trim()
            if (q.length < 2) return null
            var hits: List<Weather.CityHit> = emptyList()
            // Weather.search is blocking and needs the internet, so it runs on its own thread (waits at most 8 seconds)
            val th = Thread { hits = Weather.search(q) }
            th.start(); th.join(8000)
            val found = hits
            if (found.isEmpty()) return Helper.Result("I could not find a place called $q. The search needs the internet.", false, "")
            val pick = found.firstOrNull { it.label.equals(full, ignoreCase = true) } ?: if (found.size == 1) found[0] else null
            if (pick == null) {
                return Helper.Result("Which place?", false, "", choices = found.take(6).map { it.label to "set the weather city to ${it.label}" })
            }
            Weather.setPlace(c, pick)
            redraw(c)
            return Helper.Result("The weather now uses ${pick.label}.", true, "")
        }

        // ---- where the language model is saved: "save the model on the phone", "save the model to the app folder", "save the model to /sdcard/models"
        Regex("^(?:please\\s+)?(?:save|store|keep|put)\\s+(?:the\\s+)?(?:language\\s+)?model\\s+(?:on|in|to|at)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val where = m.groupValues[1].trim()
            val wl = where.lowercase()
            return when {
                where.startsWith("/") -> { LocalModel.setLocation(c, "custom", where); Helper.Result("The model will be saved in $where.", true, "") }
                wl.contains("app folder") || wl.contains("shared") || wl.contains("visible") -> { LocalModel.setLocation(c, "app"); Helper.Result("The model will be saved in the app folder on shared storage.", true, "") }
                wl.contains("phone") || wl.contains("private") || wl.contains("hidden") -> { LocalModel.setLocation(c, "private"); Helper.Result("The model will be saved on the phone, private to the app.", true, "") }
                else -> Helper.Result("Say where: \"save the model on the phone\", \"save the model to the app folder\", or \"save the model to /your/folder\".", false, "")
            }
        }

        // ---- same size for every item in one row: "same size for every item in the top row (off)"
        if (lower.contains("same size") && Regex("\\b(?:every|all|each|whole)\\b").containsMatchIn(lower) && Regex("\\b(?:item|items|circle|circles|row)\\b").containsMatchIn(lower)) {
            val key = when {
                t.contains("top") -> "Top_row"
                t.contains("inbox") -> "Inbox_row"
                t.contains("dial") || t.contains("fast") -> "Fast_dial_circles"
                t.contains("shortcut") || t.contains("shortcuts") || t.contains("quick") -> "Shortcuts_row_circles"
                else -> return null
            }
            val on = t.none { it in setOf("off", "stop", "disable", "not", "dont") } && !lower.contains("don't")
            val list = ITEM_GROUPS.firstOrNull { it.first == key }?.second ?: return null
            Prefs.setMatchRow(c, key, on)
            if (on) {
                val first = list[0]
                fun box(x: String) = x in setOf("w_clock", "w_weather", "w_date", "w_merge") || x.startsWith("d") || x.startsWith("q")
                for (x in list) {
                    Prefs.setItemScale(c, x, Prefs.itemScale(c, first))
                    if (box(first) && box(x)) { Prefs.setItemW(c, x, Prefs.itemW(c, first)); Prefs.setItemH(c, x, Prefs.itemH(c, first)) }
                }
            }
            redraw(c)
            val rowName = key.replace('_', ' ').lowercase()
            return Helper.Result(if (on) "Every item in the $rowName now has the size of the first one, and changes follow the whole row." else "The $rowName items can have their own sizes again.", true, "")
        }

        // ---- rename a page: "rename page Work to Office"
        Regex("^(?:please\\s+)?rename\\s+(?:the\\s+)?page\\s+(.+?)\\s+to\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val oldName = m.groupValues[1].trim()
            val newName = m.groupValues[2].trim()
            val pages = Prefs.customPages(c)
            val idx = pages.indexOfFirst { it.name.equals(oldName, ignoreCase = true) }
            if (idx < 0) return Helper.Result(if (pages.isEmpty()) "You have no pages yet. Say \"add page Work with WhatsApp\" first." else "There is no page called $oldName. Your pages: ${pages.joinToString(", ") { it.name }}.", false, "")
            if (newName.isEmpty() || pages.withIndex().any { (j, q) -> j != idx && q.name.equals(newName, ignoreCase = true) }) return Helper.Result("Another page already has that name.", false, "")
            Prefs.setCustomPages(c, pages.mapIndexed { j, q -> if (j == idx) q.copy(name = newName) else q })
            redraw(c)
            return Helper.Result("Page \"$oldName\" is now called \"$newName\".", true, "")
        }

        // ---- the language model's buttons
        Regex("^(?:please\\s+)?(?:use|switch\\s+to|choose|pick|select)\\s+(?:the\\s+)?(big|bigger|large|larger|smart|smarter|small|smaller|light|lighter)\\s+(?:language\\s+)?model$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val big = m.groupValues[1].lowercase() in setOf("big", "bigger", "large", "larger", "smart", "smarter")
            LocalModel.setSize(c, if (big) LocalModel.Size.BIG else LocalModel.Size.SMALL)
            return Helper.Result("The language model is now the ${LocalModel.size(c).label.lowercase()} one (${LocalModel.mb(c)} MB). Say \"download the language model\" if it is not on the phone yet.", true, "")
        }
        if (Regex("^(?:please\\s+)?(?:remove|delete|uninstall)\\s+(?:the\\s+)?(?:language\\s+)?model$", RegexOption.IGNORE_CASE).matches(raw)) {
            if (!LocalModel.isReady(c)) return Helper.Result("There is no language model on the phone to remove.", false, "")
            pendingKind = "model"; pendingAt = System.currentTimeMillis(); resetAskedAt = 0L
            return Helper.Result("This deletes the downloaded language model. Say \"confirm remove the language model\" within two minutes to remove it.", false, "")
        }
        if (Regex("^(?:please\\s+)?(?:download|get|install)\\s+(?:the\\s+)?(?:language\\s+)?model$", RegexOption.IGNORE_CASE).matches(raw)) {
            return Helper.Result("", false, "", "download_model")
        }

        // ---- message tiles back to as designed
        if (Regex("^(?:please\\s+)?(?:reset|restore|put)\\s+(?:the\\s+)?(?:message\\s+)?tiles?\\s+(?:back\\s+)?(?:to\\s+)?(?:as\\s+designed|default|normal|original)?$", RegexOption.IGNORE_CASE).matches(raw) ||
            Regex("^(?:please\\s+)?(?:message\\s+)?tiles?\\s+back\\s+to\\s+(?:as\\s+)?(?:designed|default|normal|original)$", RegexOption.IGNORE_CASE).matches(raw)) {
            Prefs.setTileRadius(c, -1); Prefs.setTileFill(c, 0); Prefs.setTileFillAlpha(c, 100); Prefs.setTileBorderStyle(c, 0)
            redraw(c)
            return Helper.Result("The message tiles are back to as designed: corner roundness, fill colour, fill solidity and border style.", true, "")
        }

        // ---- the Widget check report
        if (Regex("^(?:please\\s+)?(?:show|open|run|give me|tell me)\\s+(?:the\\s+)?widget\\s+check$", RegexOption.IGNORE_CASE).matches(raw) ||
            Regex("^(?:what|how)\\s+(?:did|has)\\s+(?:the\\s+)?widget\\s+(?:do|done|did)\\s*(?:last|lately)?$", RegexOption.IGNORE_CASE).matches(raw)) {
            return Helper.Result("", false, "", "widget_check")
        }
        return null
    }

    /**
     * v1.1.140: three things the Settings screen has that no setting covers. "reset the settings screen look", "clear the missed sentences",
     * and show or stop showing one app's messages ("hide WhatsApp messages", "show Gmail messages", "stop showing messages from Gmail").
     */
    private fun settingsExtras(c: Context, raw: String, lower: String): Helper.Result? {
        if (Regex("^(?:please\\s+)?(?:reset|restore|undo)\\s+(?:the\\s+)?settings\\s+(?:screen\\s+)?(?:look|colou?rs?|theme|style)$").matches(lower)) {
            SettingsTheme.reset(c)
            return Helper.Result("The Settings screen look is back to the default. Open Settings again to see it.", true, "")
        }
        if (Regex("^(?:please\\s+)?(?:clear|delete|empty|forget)\\s+(?:the\\s+)?(?:missed\\s+sentences|sentences\\s+(?:it|you)\\s+missed)$").matches(lower)) {
            HelperLog.clear(c)
            return Helper.Result("The list of missed sentences is empty.", false, "")
        }
        val a = Regex("^(?:please\\s+)?(show|hide|enable|disable|stop showing|start showing)\\s+(?:the\\s+)?(.+?)\\s+(?:messages|notifications)$", RegexOption.IGNORE_CASE).find(raw)
        val b = Regex("^(?:please\\s+)?(show|hide|enable|disable|stop showing|start showing)\\s+(?:the\\s+)?(?:messages|notifications)\\s+(?:from|of)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)
        val m = a ?: b ?: return null
        val verb = m.groupValues[1].lowercase()
        val name = m.groupValues[2].trim()
        if (name.length < 4) return null
        val app = strongApp(c, name) ?: return null
        val on = verb == "show" || verb == "enable" || verb == "start showing"
        if (!on && app.first !in Prefs.enabled(c)) return Helper.Result("${app.second} is not on the list of apps whose messages are shown.", false, "")
        Prefs.setEnabled(c, app.first, on)
        redraw(c)
        return Helper.Result(if (on) "${app.second} messages are shown." else "${app.second} messages are hidden.", true, "")
    }

    /** "mute chat Ali", "unmute chat Ali". Only chats that have a message now (or are muted already) are known. */
    private fun muteChat(c: Context, raw: String, lower: String): Helper.Result? {
        val m = Regex("^(?:please\\s+)?(un)?mute\\s+(?:the\\s+)?chat\\s+(?:with\\s+|from\\s+|called\\s+|named\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(raw) ?: return null
        val off = m.groupValues[1].isNotEmpty()
        val want = m.groupValues[2].trim().trim('"').lowercase()
        if (want.isEmpty()) return null
        val keys: List<String> = if (off) Prefs.mutedChats(c).filter { it.substringAfter('|').lowercase().contains(want) }
            else Feed.items(c, true).mapNotNull { Feed.chatKey(it) }.distinct().filter { it.substringAfter('|').lowercase().contains(want) }
        if (keys.isEmpty()) {
            return Helper.Result(if (off) "I found no muted chat with \"$want\" in its name." else "I only know chats that have a message right now, and none has \"$want\" in its name.", false, "")
        }
        val titles = keys.map { it.substringAfter('|') }.distinct()
        if (titles.size > 1) {
            val verb = if (off) "unmute chat" else "mute chat"
            return Helper.Result("Which chat?", false, "", choices = titles.take(4).map { it to "$verb $it" })
        }
        for (k in keys) Prefs.setChatMuted(c, k, !off)
        redraw(c)
        return Helper.Result("Chat \"${titles[0]}\" is ${if (off) "no longer muted" else "muted"}.", true, "")
    }

    /** "move WhatsApp to the top", "put Gmail last", "move Gmail before WhatsApp", "move Gmail after WhatsApp". */
    private fun appOrder(c: Context, raw: String, lower: String, t: List<String>): Helper.Result? {
        if (t.any { it in setOf("clock", "weather", "date", "mute", "snooze", "reply", "read", "open", "dismiss", "pin", "later", "call", "dial", "shortcut", "shortcuts", "page", "section", "row", "block") }) return null
        val a = Regex("^(?:please\\s+)?(?:move|put|send|place)\\s+(?:the\\s+)?(.+?)\\s+(?:tiles?\\s+)?(?:to\\s+the\\s+|to\\s+|at\\s+the\\s+|at\\s+)?(top|first|start|bottom|last|end)$", RegexOption.IGNORE_CASE).find(raw)
        val b = Regex("^(?:please\\s+)?(?:move|put|send|place)\\s+(?:the\\s+)?(.+?)\\s+(?:tiles?\\s+)?(before|above|after|below|under)\\s+(?:the\\s+)?(.+?)(?:\\s+tiles?)?$", RegexOption.IGNORE_CASE).find(raw)
        val enabled = Prefs.enabled(c).toList()
        val first = (a?.groupValues?.get(1) ?: b?.groupValues?.get(1)) ?: return null
        val app = strongApp(c, first) ?: return null
        if (app.first !in enabled) return null
        val saved = Prefs.appOrder(c).filter { it in enabled }
        val cur = (saved + enabled.filter { it !in saved }.sortedBy { Feed.label(c, it).lowercase() }).toMutableList()
        cur.remove(app.first)
        if (a != null) {
            val up = a.groupValues[2].lowercase() in setOf("top", "first", "start")
            if (up) cur.add(0, app.first) else cur.add(app.first)
        } else {
            val other = strongApp(c, b!!.groupValues[3]) ?: return null
            val at = cur.indexOf(other.first)
            if (at < 0) return null
            val after = b.groupValues[2].lowercase() in setOf("after", "below", "under")
            cur.add(if (after) at + 1 else at, app.first)
        }
        Prefs.setAppOrder(c, cur)
        Prefs.setSortMode(c, 2)
        redraw(c)
        return Helper.Result("${app.second} moved. The tile order is now \"My own order\" (pinned apps still come first).", true, "")
    }

    /** The order of the clock, weather and date circles: "put the date first", "move the weather after the date". */
    private fun topRowOrder(c: Context, lower: String, t: List<String>): Helper.Result? {
        if (t.any { it in setOf("app", "tile", "tiles", "dial", "shortcut", "shortcuts", "section", "page") }) return null
        val m = Regex("^(?:please\\s+)?(?:move|put|send|place)\\s+(?:the\\s+)?(clock|weather|date)\\s+(?:to\\s+the\\s+|to\\s+)?(first|last|start|end|before|after)(?:\\s+(?:the\\s+)?(clock|weather|date))?$").find(lower) ?: return null
        val item = m.groupValues[1]
        val pos = m.groupValues[2]
        val other = m.groupValues[3]
        val cur = Prefs.order(c).toMutableList()
        if (item !in cur) return Helper.Result("The $item is not in the top row now, so I cannot reorder it.", false, "")
        cur.remove(item)
        when (pos) {
            "first", "start" -> cur.add(0, item)
            "last", "end" -> cur.add(item)
            else -> {
                val at = cur.indexOf(other)
                if (other.isEmpty() || at < 0) return Helper.Result("Before or after which one? For example: \"move the $item before the clock\".", false, "")
                cur.add(if (pos == "after") at + 1 else at, item)
            }
        }
        Prefs.setOrder(c, cur)
        redraw(c)
        return Helper.Result("Top row order: ${cur.joinToString(", ")}.", true, "")
    }

    private fun blockOf(s: String): String? {
        if (Regex("[0-9]").containsMatchIn(s)) return null
        return when {
            s.contains("top row") -> "top"
            s.contains("fast dial") || s.contains("fast-dial") || s.contains("dials") || s.trim().removePrefix("the ").trim() == "dial" -> "dial"
            s.contains("shortcut") -> "quick"
            s.contains("inbox row") || s.contains("inbox line") || s.contains("buttons row") -> "head"
            else -> null
        }
    }

    private val BLOCK_LABEL = mapOf("top" to "top row", "dial" to "fast dial", "quick" to "shortcuts row", "head" to "inbox row")

    /** The sections of the widget: "put the shortcuts above the fast dial", "make the fast dial section bigger", "fast dial section 120". */
    private fun blocks(c: Context, lower: String, t: List<String>): Helper.Result? {
        val mv = Regex("^(?:please\\s+)?(?:put|move|place|set)\\s+(?:the\\s+)?(.+?)\\s+(above|before|over|below|under|after|beneath)\\s+(?:the\\s+)?(.+)$").find(lower)
        if (mv != null) {
            val a = blockOf(mv.groupValues[1].replace(" row", " row")) ?: return null
            val b = blockOf(mv.groupValues[3]) ?: return null
            if (a == b) return null
            val cur = Prefs.blockOrder(c).toMutableList()
            cur.remove(a)
            val at = cur.indexOf(b)
            val after = mv.groupValues[2] in setOf("below", "under", "after", "beneath")
            cur.add(if (after) at + 1 else at, a)
            Prefs.setBlockOrder(c, cur)
            redraw(c)
            return Helper.Result("Widget sections: ${cur.joinToString(", ") { BLOCK_LABEL[it] ?: it }}.", true, "")
        }
        if (t.none { it in setOf("section", "block", "whole") }) return null
        val key = blockOf(lower) ?: return null
        val cur = Prefs.blockScale(c, key)
        val num = number(lower)
        val v = when {
            t.any { it in setOf("reset", "normal", "default") } -> 100
            num != null -> num
            t.any { it in UP_WORDS } -> cur + 20
            t.any { it in DOWN_WORDS } -> cur - 20
            else -> return null
        }.coerceIn(50, 200)
        Prefs.setBlockScale(c, key, v)
        redraw(c)
        return Helper.Result("The ${BLOCK_LABEL[key]} section is now $v% (50 to 200).", true, "")
    }

    /** "snooze for 2 hours", "snooze 30 minutes", "snooze until 8pm", "cancel the snooze". */
    private fun snooze(c: Context, lower: String, t: List<String>): Helper.Result? {
        if (!t.contains("snooze") && !t.contains("snoozed")) return null
        if (t.any { it in setOf("button", "buttons", "chat", "message", "mute", "move", "hide", "show", "top") }) return null
        if (t.any { it in setOf("cancel", "stop", "end", "wake", "off", "unsnooze", "disable") }) {
            Prefs.setSnoozeUntil(c, 0L); Extras.tick(c); redraw(c)
            return Helper.Result("Snooze is off. The widget shows your messages again.", true, "")
        }
        val until: Long
        val text: String
        val untilM = Regex("until\\s+(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(lower)
        val durM = Regex("(\\d+(?:\\.\\d+)?)\\s*(min|mins|minute|minutes|m|h|hr|hrs|hour|hours)\\b").find(lower)
        when {
            untilM != null -> {
                var h = untilM.groupValues[1].toInt()
                val mi = untilM.groupValues[2].ifEmpty { "0" }.toInt()
                val ap = untilM.groupValues[3]
                if (ap == "pm" && h < 12) h += 12
                if (ap == "am" && h == 12) h = 0
                if (h > 23 || mi > 59) return Helper.Result("I did not understand that time. Try \"snooze until 8pm\".", false, "")
                until = Extras.nextAt(h * 60 + mi)
                text = "until " + Extras.fmtTime(until)
            }
            durM != null -> {
                val n = durM.groupValues[1].toDouble()
                val mins = if (durM.groupValues[2].startsWith("h")) n * 60 else n
                if (mins <= 0 || mins > 24 * 60) return Helper.Result("Snooze can be 1 minute to 24 hours.", false, "")
                until = System.currentTimeMillis() + (mins * 60000).toLong()
                text = "for " + (if (mins >= 60) "%.1f hours".format(mins / 60).replace(".0 ", " ") else "${mins.toInt()} minutes")
            }
            lower.contains("half an hour") || lower.contains("half hour") -> { until = System.currentTimeMillis() + 30 * 60000L; text = "for 30 minutes" }
            lower.contains("an hour") || lower.contains("one hour") -> { until = System.currentTimeMillis() + 60 * 60000L; text = "for 1 hour" }
            lower.contains("tomorrow") -> { until = Extras.nextAt(7 * 60); text = "until " + Extras.fmtTime(until) }
            else -> return Helper.Result("For how long? For example: \"snooze for 2 hours\", \"snooze 30 minutes\", \"snooze until 8pm\".", false, "")
        }
        Prefs.setSnoozeUntil(c, until); Extras.tick(c); redraw(c)
        return Helper.Result("The widget is snoozed $text. Your messages stay in the panel. Say \"cancel snooze\" to stop it.", true, "")
    }

    /** "tile border dashed", "message borders dotted", "border style solid". */
    private fun tileBorder(c: Context, t: List<String>): Helper.Result? {
        if (t.none { it == "border" || it == "borders" }) return null
        val style = when {
            t.contains("solid") -> 0
            t.contains("dashed") || t.contains("dash") -> 1
            t.contains("dotted") || t.contains("dots") || t.contains("dot") -> 2
            else -> return null
        }
        if (t.any { it in setOf("panel", "widget") }) return null
        Prefs.setTileBorderStyle(c, style)
        redraw(c)
        return Helper.Result("Tile border style: ${listOf("solid", "dashed", "dotted")[style]}. It shows when the tile borders are on.", true, "")
    }

    /** Resets that are safe to say (clear recent places, button counts) and the two that need a confirm (arrangement, free layout). */
    private fun resets(c: Context, lower: String, t: List<String>): Helper.Result? {
        val clearWord = t.any { it in setOf("clear", "remove", "forget", "delete", "erase", "empty", "reset") }
        if (!clearWord) return null
        if (t.any { it == "recent" || it == "recents" } && t.any { it in setOf("places", "place", "destinations", "searches", "history") }) {
            Prefs.clearRecents(c)
            return Helper.Result("Recent places in Where to? are cleared.", true, "")
        }
        if (t.contains("reset") && (t.contains("counts") || t.contains("uses") || t.contains("usage")) && (t.contains("button") || t.contains("buttons"))) {
            Prefs.resetBtnUses(c)
            redraw(c)
            return Helper.Result("The button use counts are reset (\"Sort card buttons by use\" starts again).", true, "")
        }
        if (t.contains("reset") && (t.contains("arrangement") || (t.contains("arrange") && !t.contains("free")))) {
            pendingKind = "arrange"; pendingAt = System.currentTimeMillis(); resetAskedAt = 0L
            return Helper.Result("This puts the row order, section order and item sizes back to the default. Say \"confirm reset arrangement\" within two minutes to do it.", false, "")
        }
        if (t.contains("reset") && t.contains("free") && (t.contains("layout") || t.contains("placement") || t.contains("places"))) {
            pendingKind = "free"; pendingAt = System.currentTimeMillis(); resetAskedAt = 0L
            return Helper.Result("This switches the free layout off and forgets every moved place. Say \"confirm reset free layout\" within two minutes to do it.", false, "")
        }
        return null
    }

    /** "merge the clock and weather", "merge clock weather and date", "unmerge", "stop merging". */
    private fun mergeItems(c: Context, lower: String, t: List<String>): Helper.Result? {
        if (t.any { it in setOf("side", "horizontal", "horizontally", "gap", "colour", "color", "size", "text", "pill", "vertical", "stacked") }) return null
        val mentions = t.any { it.startsWith("merg") || it == "unmerge" || it == "unmerged" }
        val unWord = t.any { it in setOf("unmerge", "unmerged", "split", "separate", "separated") } || (t.contains("stop") && mentions)
        if (unWord && (mentions || t.any { it in setOf("clock", "weather", "date") })) {
            Prefs.setMerged(c, emptySet())
            Prefs.setMergeExtra(c, emptyList())
            redraw(c)
            return Helper.Result("The merged shape is split up again: every part is a separate circle.", true, "")
        }
        if (t.none { it == "merge" || it == "combine" || it == "join" }) return null
        val items = t.filter { it in setOf("clock", "weather", "date") }.distinct()
        // Icons and shortcuts that join the merged shape: mic, pencil, gear, notes, shortcut 1 to 5, pic
        val extra = LayoutHelper.extrasIn(c, lower)
        if (extra.isNotEmpty()) Prefs.setMergeExtra(c, Prefs.mergeExtra(c) + extra)
        if (items.size < 2 && extra.isNotEmpty()) {
            if (items.size == 1) Prefs.setMerged(c, items.toSet())
            redraw(c)
            return Helper.Result("Merged into their own shape: ${extra.joinToString(", ") { LayoutHelper.extraName(c, it) }}" +
                (if (items.size == 1) " and ${items[0]}" else "") + ". Say \"unmerge\" to split them.", true, "")
        }
        if (items.size < 2) return Helper.Result("Which ones? For example: \"merge the clock and weather\" or \"merge the mic and pencil\".", false, "")
        Prefs.setMerged(c, items.toSet())
        redraw(c)
        return Helper.Result("${items.joinToString(" and ")} are now one merged shape. Say \"unmerge\" to split them.", true, "")
    }

    /** "back up my settings": a file you can copy off the phone. Restoring replaces everything, so it stays in Settings > Backup & restore. */
    private fun backupFile(c: Context, t: List<String>): Helper.Result? {
        val about = t.any { it in setOf("settings", "widget", "everything", "setup", "look", "layout") } || t.contains("backup")
        val back = t.contains("backup") || (t.contains("back") && t.contains("up")) || t.contains("export")
        if (back && about && !t.any { it in setOf("restore", "import", "load") }) {
            return try {
                val dir = c.getExternalFilesDir(null) ?: c.filesDir
                val f = java.io.File(dir, "NotifTiles-backup.json")
                f.writeText(Backup.export(c))
                Helper.Result("Backup saved: ${f.absolutePath}. Copy it somewhere safe. It is replaced each time.", false, "")
            } catch (e: Exception) {
                Helper.Result("I could not write the backup file here. Use Settings > Backup & restore.", false, "backup")
            }
        }
        if (t.any { it in setOf("restore", "import") } && (t.contains("backup") || t.contains("settings"))) {
            return Helper.Result("Restoring replaces every setting, so it is done by hand: Settings > Backup & restore.", false, "backup")
        }
        return null
    }

    /** "add a pinned pic", "add an activity shortcut", "add a link shortcut": opens the same choice list as the + circle. */
    private fun plusDialog(c: Context, t: List<String>): Helper.Result? {
        if (t.none { it in setOf("add", "new", "create", "make") }) return null
        if (t.any { it in setOf("background", "bg", "hexagon", "dial", "dials", "note", "page", "size", "colour", "color") }) return null
        val kind = when {
            t.contains("pinned") || (t.contains("pic") && t.none { it == "picture" }) -> "a pinned pic"
            t.contains("activity") || t.contains("screen") -> "an activity (a screen inside an app)"
            t.contains("link") -> "your own link"
            else -> return null
        }
        val max = Prefs.QUICK_SLOTS
        val i = (0 until max).firstOrNull { Prefs.quick(c, it) == null }
            ?: return Helper.Result("All $max shortcut slots are full. Remove one first, for example: remove shortcut 3.", false, "")
        if (!Prefs.quickOn(c)) Prefs.setQuickOn(c, true)
        redraw(c)
        return Helper.Result("Opening the shortcut list for slot ${i + 1}. Choose ${kind} there.", false, "", openSlot = "quick:$i")
    }

    /** Dragging needs a finger. Say so instead of doing nothing. */
    private fun dragHint(t: List<String>): Helper.Result? {
        val place = t.any { it in setOf("drag", "corner", "centre", "center", "middle", "pixels", "pixel") }   // left / right / up / down nudges belong to the layout helper
        val move = t.any { it in setOf("drag", "move", "place", "put") }
        val item = t.any { it in ITEM_NAMES || it in setOf("dial", "shortcut", "shortcuts", "circle", "item", "tile") }
        if (!place || !move || !item) return null
        return Helper.Result("Exact places need your finger: Pencil > Move, then drag. By sentence I can: \"put the date first\" (top row), \"put the shortcuts above the fast dial\" (sections), \"tidy the spaces between rows\".", false, "")
    }

    /** Handles a sentence that adds, changes, removes or tidies. Returns null when the sentence is not one of those. */
    fun handle(c: Context, input: String, intent: String? = null): Helper.Result? {
        val w = words(input)
        if (w.isEmpty()) return null
        shortcutName(c, input)?.let { return it }
        shortcutBackground(c, input)?.let { return it }
        more(c, input)?.let { return it }
        pencil(c, input)?.let { return it }
        extras(c, input)?.let { return it }
        val isNote = w.contains("note") || w.contains("notes")
        val isDial = w.contains("dial") || w.contains("dials") || w.contains("dialer") || intent?.startsWith("dial_") == true
        val isShort = w.contains("shortcut") || w.contains("shortcuts") || intent?.startsWith("shortcut_") == true
        val hasAdd = w.any { it in ADD_WORDS }

        // A quick note: "add a note buy milk", "note: call the bank"
        if (isNote && (w.contains("add") || w.contains("new") || w.contains("create") || w.contains("write") || w.contains("save")) &&
            !isDial && !isShort) {
            val body = input.replace(Regex("^\\s*(?:please\\s+)?(?:can you\\s+)?(?:add|new|create|write|save)\\s+(?:a\\s+|new\\s+)?(?:quick\\s+)?notes?\\s*(?:saying|that says|:|-|to say)?\\s*", RegexOption.IGNORE_CASE), "").trim()
            if (body.isEmpty() || body.equals(input.trim(), true)) return null
            val sent = Notes.send(c, body)
            return Helper.Result(if (sent) "Sent to your notes app" else "No notes app found, nothing saved", sent, "")
        }

        if (isDial) return dialCommand(c, input, w, hasAdd)
        if (isShort) return shortcutCommand(c, input, w, hasAdd)
        val raw = input.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        return tidyCommand(c, input, (w + raw).distinct(), intent)
    }

    // ---------------------------------------------------------------- tidy

    private val TIDY_WORDS = setOf("tidy", "neat", "neaten", "even", "evenly", "equal", "equally", "same", "uniform", "align", "straighten",
        "organize", "organise", "fix", "arrange", "pack", "packed", "overlap", "overlapping", "clean")
    private val TIDY_OBJECTS = setOf("space", "spaces", "gap", "gaps", "spacing", "row", "rows", "layout", "overlap", "overlapping")

    private fun tidyCommand(c: Context, input: String, w: List<String>, intent: String?): Helper.Result? {
        val asked = intent == "tidy" || intent == "tidy_even" || intent == "tidy_pack" || intent == "fix_layout"
        val moreLess = w.any { it in setOf("bigger", "larger", "more", "less", "smaller", "increase", "decrease", "reduce", "wider", "narrower") }
        val sentenceOk = w.any { it in TIDY_WORDS } && w.any { it in TIDY_OBJECTS || it.startsWith("space") || it.startsWith("gap") }
        if (!asked && (!sentenceOk || moreLess)) return null
        val pack = intent == "tidy_pack" || w.any { it == "pack" || it == "packed" || it == "closer" || it == "tight" }
        val even = intent == "tidy_even" || w.any { it == "even" || it == "evenly" || it == "equal" || it == "equally" }
        if (!Prefs.freeOn(c)) {
            // Rows layout: one gap value is shared by every row, so the spaces are already equal. Back to the designed 6.
            Prefs.setRowGap(c, 6)
            redraw(c)
            return Helper.Result("The rows now share one equal gap (6, as designed). To tidy items you placed by hand, use Move first.", true, "")
        }
        val i = Intent(c, com.example.notiftiles.v2.EditorActivity::class.java).putExtra("auto_tidy", true)
        if (pack) i.putExtra("tidy_mode", 2) else if (even && !w.contains("fix")) i.putExtra("tidy_mode", 1) else i.putExtra("fix_all", true)
        if (c !is Activity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            c.startActivity(i)
            val what = if (pack) "packed closer" else if (even && !w.contains("fix")) "lined up with equal spaces" else "laid out again with the same space between every two rows"
            Helper.Result("Tidying: the items are $what, like the pencil's Fix layout. It closes by itself.", true, "")
        } catch (e: Exception) {
            Helper.Result("I could not open Move to tidy. Open the pencil and press Fix layout.", false, "")
        }
    }

    // ---------------------------------------------------------------- slots

    /** The slot number (1..max) the sentence names ("dial 2", "slot 3", "the second dial"), or null. The text with that part cut out is returned too. */
    private fun slotOf(input: String, w: List<String>, max: Int): Pair<Int?, String> {
        val rx = Regex("(?:dial|dials|slot|circle|shortcut|shortcuts|number|no|#)\\s*#?\\s*([1-9])(?!\\d)", RegexOption.IGNORE_CASE)
        val m = rx.find(input)
        if (m != null) {
            val n = m.groupValues[1].toInt()
            if (n in 1..max) return Pair(n, input.removeRange(m.range))
        }
        for (x in w) {
            val v = ORDINALS[x] ?: continue
            if (v == -1) return Pair(max, input)
            if (v in 1..max) return Pair(v, input)
        }
        return Pair(null, input)
    }

    private fun phoneIn(text: String): Pair<String, String> {
        val m = Regex("\\+?\\d[\\d ()\\-]{4,}\\d").find(text) ?: return Pair("", text)
        return Pair(m.value.replace(Regex("[ ()\\-]"), ""), text.removeRange(m.range))
    }

    /** The name left in the sentence once command words, slot and number are removed. */
    private fun nameIn(text: String): String {
        val toks = Regex("[\\p{L}][\\p{L}'\u2019]*").findAll(text).map { it.value }.filter { it.lowercase() !in NAME_STOP }.toList()
        return cap(toks.joinToString(" "))
    }

    // ---------------------------------------------------------------- fast dial

    private fun dialCommand(c: Context, input: String, w: List<String>, hasAdd: Boolean): Helper.Result? {
        val max = Prefs.DIAL_SLOTS
        val remove = w.any { it in REMOVE_WORDS }
        val (slot, afterSlot) = slotOf(input, w, max)
        val (number, afterNumber) = phoneIn(afterSlot)
        val name = nameIn(afterNumber)
        // "remove the circle from fast dial (4)": take away the circle behind the letter. It must never delete the contact
        // (it did: the slot number matched the delete below and "circle" was ignored).
        val circleWord = remove && number.isEmpty() && w.any { it in setOf("circle", "circles") } && w.none { it in setOf("picture", "photo", "image", "strip") }
        if (!circleWord && number.isEmpty() && w.any { it in SETTING_WORDS }) return null

        if (circleWord) {
            if (slot != null) {
                val i = slot - 1
                if (Prefs.dialName(c, i).isEmpty() && Prefs.dialNumber(c, i).isEmpty())
                    return Helper.Result("Fast dial $slot is empty, so it has no circle to remove.", false, "")
                Prefs.setDialCircleOf(c, i, Prefs.DIAL_NO_CIRCLE)
                redraw(c)
                return Helper.Result("Fast dial $slot: the circle is gone, its letter stays. To bring it back, pick a colour in Settings > Fast dial.", true, "")
            }
            Prefs.setDialCircle(c, Prefs.DIAL_NO_CIRCLE)
            for (i in 0 until max) Prefs.setDialCircleOf(c, i, 0)
            redraw(c)
            return Helper.Result("Removed the circles behind the fast dial, the letters stay. To bring them back, pick a colour in Settings > Look & colors > Fast-dial circle colour.", true, "")
        }

        if (remove && (slot != null || name.isNotEmpty())) {
            val i = if (slot != null) slot - 1 else (0 until max).firstOrNull { Prefs.dialName(c, it).equals(name, true) }
            if (i == null || (Prefs.dialName(c, i).isEmpty() && Prefs.dialNumber(c, i).isEmpty()))
                return Helper.Result("I did not find that fast dial. Say its number, for example: remove dial 2.", false, "")
            val old = Prefs.dialName(c, i).ifEmpty { "dial ${i + 1}" }
            Prefs.clearDial(c, i)
            redraw(c)
            return Helper.Result("Fast dial ${i + 1} ($old) removed.", true, "")
        }
        // "remove circle from fast dial", "remove the fast dial": no number and no name, so there is nothing to delete.
        // Do not hide the whole row by mistake (a bare "remove" used to do that); ask instead, unless the sentence asks for the row.
        if (remove && slot == null && number.isEmpty() && name.isEmpty()) {
            val wholeRow = w.any { it in setOf("row", "section", "strip", "whole", "all", "everything", "hide", "off", "disable", "without", "stop") }
            if (!wholeRow) {
                val shapeWord = w.any { it in setOf("circle", "circles", "background", "bg", "shape", "hexagon", "backdrop", "border") }
                return Helper.Result(
                    if (shapeWord) "Fast-dial circles have no background shape to remove. To remove a contact, say: remove dial 2. To hide the whole fast-dial row, say: hide the fast dial row."
                    else "Which fast dial should I remove? Say its number, for example: remove dial 2. To hide the whole fast-dial row, say: hide the fast dial row.",
                    false, "")
            }
        }
        val oldNumber = if (slot != null) Prefs.dialNumber(c, slot - 1) else ""
        val rename = slot != null && name.isNotEmpty() && oldNumber.isNotEmpty() && Helper.colourOf(name.lowercase()) == null
        val plainAdd = w.contains("add") || w.contains("new") || w.contains("create")
        if (hasAdd && (number.isNotEmpty() || rename || (plainAdd && name.isNotEmpty()))) {
            // Which slot: the one named, a dial with the same name, or the first empty one
            val i = slot?.minus(1)
                ?: (if (name.isNotEmpty()) (0 until max).firstOrNull { Prefs.dialName(c, it).equals(name, true) } else null)
                ?: (0 until max).firstOrNull { Prefs.dialName(c, it).isEmpty() && Prefs.dialNumber(c, it).isEmpty() }
                ?: return Helper.Result("All $max fast-dial slots are full. Say which one to replace, for example: set dial 2 to Ali 0551234567.", false, "")
            val newName = name.ifEmpty { Prefs.dialName(c, i) }
            val newNumber = number.ifEmpty { Prefs.dialNumber(c, i) }
            if (newNumber.isEmpty()) return Helper.Result("Add the phone number too, for example: add fast dial $newName 0501234567.", false, "")
            Prefs.setDial(c, i, newName.ifEmpty { newNumber }, newNumber)
            if (!Prefs.show(c, "dial")) Prefs.setShow(c, "dial", true)
            redraw(c)
            if (Prefs.freeOn(c)) Prefs.markTidy(c, true)
            return Helper.Result("Fast dial ${i + 1}: ${newName.ifEmpty { newNumber }} $newNumber.", true, "")
        }
        // The whole row on or off
        val hide = w.any { it in HIDE_WORDS || it in REMOVE_WORDS }
        val show = w.any { it in SHOW_WORDS }
        if (hide != show) {
            Prefs.setShow(c, "dial", show)
            redraw(c)
            return Helper.Result("The fast-dial row is now ${if (show) "shown" else "hidden"}.", true, "")
        }
        return null
    }

    // ---------------------------------------------------------------- shortcuts

    private fun launcherApps(c: Context): List<Pair<String, String>> {
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return c.packageManager.queryIntentActivities(launch, 0).map { it.activityInfo.packageName }.distinct()
            .filter { it != c.packageName }.map { Pair(it, Feed.label(c, it)) }
    }

    /** The app whose name best matches [name]: the exact name, then a name that contains it, then a close spelling. */
    private fun findApp(c: Context, name: String): Pair<String, String>? {
        val q = name.lowercase().trim()
        if (q.isEmpty()) return null
        val apps = launcherApps(c)
        apps.firstOrNull { it.second.lowercase() == q }?.let { return it }
        val flat = q.replace(" ", "")
        apps.firstOrNull { it.second.lowercase().replace(" ", "") == flat }?.let { return it }
        apps.filter { it.second.lowercase().contains(q) || q.contains(it.second.lowercase()) && it.second.length >= 3 }
            .minByOrNull { it.second.length }?.let { return it }
        var best: Pair<String, String>? = null
        var bestD = Int.MAX_VALUE
        for (a in apps) {
            val l = a.second.lowercase()
            if (Helper.near(l, q) || q.split(" ").any { t -> t.length >= 4 && l.split(" ").any { lw -> Helper.near(lw, t) } }) {
                if (l.length < bestD) { bestD = l.length; best = a }
            }
        }
        return best
    }

    private fun shortcutCommand(c: Context, input: String, w: List<String>, hasAdd: Boolean): Helper.Result? {
        val max = Prefs.QUICK_SLOTS
        val remove = w.any { it in REMOVE_WORDS }
        val (slot, afterSlot) = slotOf(input, w, max)
        val name = nameIn(afterSlot)
        if (w.any { it in SETTING_WORDS }) return null

        if (remove && (slot != null || name.isNotEmpty())) {
            val i = if (slot != null) slot - 1 else (0 until max).firstOrNull { Prefs.quick(c, it)?.name.equals(name, true) }
            val q = i?.let { Prefs.quick(c, it) }
            if (i == null || q == null) return Helper.Result("I did not find that shortcut. Say its number, for example: remove shortcut 2.", false, "")
            Prefs.clearQuick(c, i)
            redraw(c)
            return Helper.Result("Shortcut ${i + 1} (${q.name}) removed.", true, "")
        }
        if (hasAdd && name.isNotEmpty()) {
            val app = findApp(c, name) ?: return Helper.Result("I could not find an app called \"$name\" on this phone. For a screen inside an app, use the + in the shortcuts row.", false, "")
            val i = slot?.minus(1) ?: (0 until max).firstOrNull { Prefs.quick(c, it) == null }
                ?: return Helper.Result("All $max shortcut slots are full. Say which one to replace, for example: set shortcut 2 to ${app.second}.", false, "")
            val wasEmpty = Prefs.quick(c, i) == null
            Prefs.setQuick(c, i, Quick("app", app.second, app.first, ""))
            if (wasEmpty) com.example.notiftiles.v2.PrefsBridge.fitShortcut(c, i)
            val wasOff = !Prefs.quickOn(c)
            if (wasOff) Prefs.setQuickOn(c, true)
            redraw(c)
            if (Prefs.freeOn(c)) Prefs.markTidy(c, true)
            return Helper.Result("Shortcut ${i + 1}: ${app.second}.${if (wasOff) " The shortcuts row is now on." else ""}", true, "")
        }
        val hide = w.any { it in HIDE_WORDS || it in REMOVE_WORDS }
        val show = w.any { it in SHOW_WORDS }
        if (hide != show) {
            Prefs.setQuickOn(c, show)
            redraw(c)
            return Helper.Result("The shortcuts row is now ${if (show) "shown" else "hidden"}.", true, "")
        }
        return null
    }
}

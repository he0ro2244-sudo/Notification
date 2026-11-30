package com.example.notiftiles

import android.content.Context
import android.content.Intent

/**
 * Carries out the actions the model chose (see ModelAgent), and holds the pure planning seam used by both the app and
 * the computer tests. The model decides WHAT was meant; this file checks every field, makes a preview with the real
 * preference keys and values, and only then writes through Prefs. No model word is ever a file, a setting id, a part
 * or a value until it has been checked here.
 *
 * Nothing is deleted: rows, free places and shortcut slots are copied and the one named value is replaced. Undo
 * keeps one step per helper sentence via ChangeTracker.recordHelperStep.
 */
object ModelExec {
    /** A free-layout place, in dp from the widget's top-left corner. [w] is the box width already chosen by the person. */
    data class Point(val x: Float, val y: Float, val w: Float = 0f)

    /** The fields of one shortcut slot that a preview needs to keep unchanged. */
    data class QuickState(
        val type: String = "", val name: String = "", val pkg: String = "", val target: String = "",
        val emoji: String = "", val noBg: Boolean = false, val noName: Boolean = false
    )

    /**
     * A small picture of the state a decision needs. Plain Kotlin with no Context, so JUnit can call [decide],
     * [valid], [plan] and [preview] offline. The Android side fills it from Prefs; tests pass their own values.
     */
    data class State(
        val freeOn: Boolean = false,
        val rows: Map<String, List<String>> = defaultRows(),
        val free: Map<String, Point> = emptyMap(),
        val quick: Map<Int, QuickState> = emptyMap(),
        val notes: List<String> = emptyList(),
        val values: Map<String, Int> = emptyMap(),
        /** My pages as saved in pg_custom. Empty means the page is not there yet. */
        val pages: List<CPage> = emptyList(),
        /** Lowercase launcher label to package, from the same query as the Settings page editor. */
        val launcherApps: Map<String, String> = emptyMap(),
        val scrollMode: Int = 0
    )

    /** One real SharedPreferences write in a preview. [key] is exactly the key Prefs uses; [value] is its saved text form. */
    data class Write(val key: String, val value: String, val note: String = "")

    /** What the Settings screen must do after a preview (a picker, a search, or clearing the typed sentence). */
    sealed class Ui {
        object None : Ui()
        data class OpenSlot(val slot: String) : Ui()
        data class Search(val text: String) : Ui()
        /** Open the existing My pages editor and the shortcut picker for one named page. */
        data class OpenPages(val page: String) : Ui()
        object ClearMessage : Ui()
    }

    data class Plan(
        /** A short machine-readable form used by the tests and the report: "MERGE mic,pencil,notes,pic horizontal". */
        val signature: String,
        val writes: List<Write>,
        val message: String,
        val ui: Ui = Ui.None,
        val label: String = "Helper change"
    )

    data class Applied(val result: Helper.Result, val plan: Plan, val before: String)

    private const val MAX_TEXT = 120
    private val BLOCKED = setOf("confirm", "reset", "delete", "erase", "forget", "wipe", "logout", "import", "export", "restore")
    private val ROWS = setOf("top", "head", "new")
    private val ROW_WORDS = mapOf("top" to "top", "inbox" to "head", "head" to "head", "new" to "new")

    /** The animation parts and style ids Alive.ELEMENTS really accepts. Absent keys and bad styles are rejected, never guessed. */
    val ANIM_STYLES: Map<String, Set<String>> = mapOf(
        "open" to setOf("spring", "slide", "circle", "zoom", "flip", "drop", "unfold", "swing", "tiltup", "burst"),
        "note" to setOf("ink", "ripple"),
        "clear" to setOf("bin", "sweep", "sparkle"),
        "gear" to setOf("spin", "turn", "wobble", "bounce", "tada", "jelly"),
        "refresh" to setOf("arc", "spin", "pulse", "flip", "spiral", "swirl"),
        "mic" to setOf("bars", "rings", "blink", "pulse", "jump"),
        "edit" to setOf("trail", "tilt"),
        "title" to setOf("envelope", "bounce", "shake", "flip", "heart", "tada"),
        "badge" to setOf("roll", "pop", "shake", "flip", "heart", "tada"),
        "row" to setOf("slide", "fade", "pop", "drop", "spin", "swing"),
        "press" to setOf("squish", "dim", "pulse", "tilt", "jelly", "lift"),
        "list" to setOf("cascade", "fade", "slide", "zoom", "wave", "flipin", "bounce"),
        "close" to setOf("drop", "fade")
    ).mapValues { it.value + "off" }
    private val ANIM_ALIASES = mapOf(
        "open" to "open", "close" to "close", "note" to "note", "clear" to "clear", "gear" to "gear",
        "refresh" to "refresh", "mic" to "mic", "pencil" to "edit", "edit" to "edit", "title" to "title",
        "inbox" to "title", "badge" to "badge", "count" to "badge", "row" to "row", "message" to "row",
        "press" to "press", "touch" to "press", "list" to "list", "tiles" to "list"
    )
    private val PHOTO_TARGETS = setOf("widget", "dial", "panel", "pin")

    private fun defaultRows(): Map<String, List<String>> = mapOf(
        "top" to Prefs.TOP_ITEMS,
        "head" to Prefs.HEAD_ITEMS
    )

    /** Block destructive words even when they are buried in a longer sentence (the model tries this sometimes). */
    fun blocked(text: String): Boolean {
        val words = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        return words.any { it in BLOCKED }
    }

    private fun entry(id: String): HelperSettings.Entry? = HelperSettings.ENTRIES.firstOrNull { it.id == id }

    // The part names the app really draws. Aliases are only words for the same part, never new parts.
    private val PART_KEY = LinkedHashMap<String, String>().apply {
        for (k in Prefs.ALL_ITEMS) put(k, k)
        put("maps", "maps"); put("where", "maps"); put("merged", "merge"); put("merge2", "merge2")
        put("pencil", "edit"); put("notes", "note"); put("phone", "dial")
        for (i in 1..Prefs.QUICK_SLOTS) put("shortcut$i", "q${i - 1}")
        for (i in 1..Prefs.DIAL_SLOTS) put("dial$i", "d${i - 1}")
    }

    private val SIZE_KEY = LinkedHashMap<String, String>().apply {
        for (k in Prefs.ALL_ITEMS) put(k, "w_$k")
        put("merged", "w_merge"); put("merge", "w_merge"); put("where", "w_where"); put("maps", "w_where")
        put("pencil", "w_edit"); put("notes", "w_note"); put("edit", "w_edit"); put("note", "w_note")
        put("gear", "w_gear"); put("mic", "w_mic"); put("title", "w_title"); put("count", "w_count"); put("clear", "w_clear")
        for (i in 1..Prefs.QUICK_SLOTS) put("shortcut$i", "q${i - 1}")
        for (i in 1..Prefs.DIAL_SLOTS) put("dial$i", "d${i - 1}")
    }

    private fun partKey(part: String): String? = PART_KEY[part.trim().lowercase().replace(Regex("\\s+"), "")]

    private fun allQuickParts(): Set<String> = (1..Prefs.QUICK_SLOTS).map { "shortcut$it" }.toSet() + "pic"

    /** True only when every field names something the app can really store. Used before planning and before parsing. */
    fun valid(a: ModelAgent.Action): Boolean = when (a) {
        is ModelAgent.Action.Set -> {
            val e = entry(a.id)
            e != null && prefKey(a.id) != null && a.value.isNotBlank() && a.value.length <= MAX_TEXT &&
                !blocked(a.value) && valueFor(e, a.value, State()) != null
        }
        is ModelAgent.Action.Ask -> a.ids.size in 2..4 && a.ids.all { entry(it) != null } && a.value.length <= MAX_TEXT && !blocked(a.value)
        is ModelAgent.Action.Do -> a.sentence.length in 2..MAX_TEXT && a.sentence.any { it.isLetter() } && !blocked(a.sentence)
        is ModelAgent.Action.Merge -> a.parts.size >= 2 && a.parts.size <= 8 && a.parts.all { it in ModelAgent.PARTS } &&
            a.row in setOf(null, "top", "head", "new")
        ModelAgent.Action.Unmerge -> true
        is ModelAgent.Action.Move -> partKey(a.part) != null && a.x in 0..2000 && a.y in 0..2000
        is ModelAgent.Action.Layout -> when (a.what) {
            "row" -> a.part in Prefs.ALL_ITEMS && a.value in ROWS
            "visible" -> a.part in Prefs.ALL_ITEMS && a.value in setOf("on", "off")
            "free" -> a.part == "free" && a.value in setOf("on", "off")
            "gap" -> a.part == "merge" && a.value.toIntOrNull() in 0..30
            "direction" -> a.part == "merge" && a.value in setOf("horizontal", "vertical")
            "mergeRow" -> a.part == "merge" && a.value in ROWS
            else -> false
        }
        is ModelAgent.Action.Shortcut -> a.slot in 1..Prefs.QUICK_SLOTS && when (a.target) {
            "pic" -> true
            "emoji" -> a.value.isNotEmpty() && a.value.length <= 32 && firstEmoji(a.value) != null
            "name" -> a.value.isNotBlank() && a.value.length <= 40 && !blocked(a.value)
            else -> false
        }
        is ModelAgent.Action.Size -> SIZE_KEY[a.part] != null && a.percent in 50..250
        is ModelAgent.Action.AddNote -> a.text.length in 1..MAX_TEXT && a.text.any { it.isLetterOrDigit() } && !blocked(a.text)
        is ModelAgent.Action.Theme -> a.phase in setOf("day", "night") && {
            val id = if (a.phase == "day") "auto.autoDayTheme" else "auto.autoNightTheme"
            entry(id)?.choices?.any { it.equals(a.choice, ignoreCase = true) } == true
        }()
        is ModelAgent.Action.Anim -> ANIM_STYLES[a.part]?.contains(a.style) == true
        is ModelAgent.Action.PickPhoto -> a.target in PHOTO_TARGETS
        // Format-only here: ModelAgent.parse calls valid with no state. Existence is checked in plan().
        is ModelAgent.Action.PageShortcut -> a.page.isNotBlank() && a.page.length <= 30 && !blocked(a.page) &&
            a.app.isNotBlank() && a.app.length <= 150 && !blocked(a.app)
        is ModelAgent.Action.OpenPage -> a.page.isNotBlank() && a.page.length <= 30 && !blocked(a.page)
        else -> false
    }

    private fun firstEmoji(s: String): String? {
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            if (Character.getType(cp) == Character.OTHER_SYMBOL.toInt()) {
                var end = i + Character.charCount(cp)
                if (end < s.length && s.codePointAt(end) == 0xFE0F) end++
                return s.substring(i, end)
            }
            i += Character.charCount(cp)
        }
        return null
    }

    private fun colour(text: String): Int? {
        val v = text.trim().lowercase()
        if (v == "auto" || v == "automatic") return 0
        if (v.startsWith("#")) {
            val n = v.removePrefix("#").toIntOrNull(16) ?: return null
            return (0xFF000000L or (n and 0xFFFFFF).toLong()).toInt()
        }
        val named = Helper.colourOf(v) ?: return null
        return named
    }

    /** Turns a checked model value into the same kind of value the Settings screen would have stored. */
    private fun valueFor(e: HelperSettings.Entry, raw: String, state: State): String? {
        val v = raw.trim()
        return when (e.kind) {
            HelperSettings.BOOL -> when (v.lowercase()) { "on", "true", "yes" -> "true"; "off", "false", "no" -> "false"; else -> null }
            HelperSettings.INT -> {
                val n = v.toIntOrNull() ?: when (v.lowercase()) {
                    "bigger", "more", "up", "increase", "wider", "taller" -> (state.values[e.id] ?: e.min) + e.step
                    "smaller", "less", "down", "decrease", "narrower", "shorter" -> (state.values[e.id] ?: e.min) - e.step
                    "maximum", "max" -> e.max
                    "minimum", "min" -> e.min
                    else -> null
                } ?: return null
                n.coerceIn(e.min, e.max).toString()
            }
            HelperSettings.COLOUR -> colour(v)?.toString()
            HelperSettings.CHOICE -> {
                val i = e.choices.indexOfFirst { it.equals(v, true) }
                if (i >= 0) i.toString() else v.toIntOrNull()?.takeIf { it in e.choices.indices }?.toString()
            }
            HelperSettings.TIME -> {
                val m = Regex("^(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?$", RegexOption.IGNORE_CASE).find(v) ?: return null
                var h = m.groupValues[1].toInt()
                val min = m.groupValues[2].ifEmpty { "0" }.toInt()
                val ap = m.groupValues[3].lowercase()
                if (ap == "pm" && h < 12) h += 12
                if (ap == "am" && h == 12) h = 0
                if (h > 23 || min > 59) null else (h * 60 + min).toString()
            }
            else -> v.take(MAX_TEXT)
        }
    }

    /** The real SharedPreferences key behind a HelperSettings id. Only ids used by the helper's actions are needed. */
    private fun prefKey(id: String): String? = when (id) {
        "scrimAlpha" -> "look_scrim_alpha"; "widgetAlpha" -> "look_widget_alpha"; "dialBgAlpha" -> "look_dialalpha"
        "fontScale" -> "look_fscale"; "updSize" -> "look_upd_size"; "topSize" -> "look_sztop"; "gearSize" -> "look_szgear"
        "refreshSize" -> "look_szrefresh"; "micSize" -> "look_szmic"; "dialSize" -> "look_szdial"
        "tileRadius" -> "look_tile_radius"; "tileFillAlpha" -> "look_tile_falpha"; "rowGap" -> "lay_row_gap"
        "freeGap" -> "free_gap"; "mergeGap" -> "lay_merge_gap"; "whereWidth" -> "lay_where_w"
        "maxTiles" -> "flt_max"; "maxAgeHours" -> "flt_age"; "pageSize" -> "scr_size"; "animSpeed" -> "anim_speed"
        "borderWidth" -> "look_bw"; "accent" -> "look_accent"; "widgetBg" -> "look_widget_bg"; "panelBg" -> "look_panel_bg"
        "scrimColor" -> "look_scrim_color"; "borderColor" -> "look_bc"; "textColor" -> "look_text"
        "circleColor" -> "look_circle"; "dialCircle" -> "look_dialcircle"; "iconColor" -> "look_icon"; "dialBg" -> "look_dialbg"
        "tileFill" -> "look_tile_fill"; "quickOn" -> "quick_on"; "mergeHoriz" -> "lay_merge_h"; "freeOn" -> "free_on"
        "editBtn" -> "lay_editbtn"; "borderPanel" -> "look_bpanel"; "borderTiles" -> "look_btiles"; "borderWidget" -> "look_bwidget"
        "italic" -> "look_italic"; "icons3d" -> "look_3d"; "aliveOn" -> "look_alive"; "autoTheme" -> "look_auto"
        "weatherOffset" -> "wx_offset"
        "auto.autoDayTheme" -> "look_auto_day"; "auto.autoNightTheme" -> "look_auto_night"
        "auto.autoDayStart" -> "look_auto_ds"; "auto.autoNightStart" -> "look_auto_ns"
        "auto.shape" -> "look_shape"; "auto.scrollMode" -> "scr_mode"; "auto.sortMode" -> "scr_sort"
        "auto.clearMode" -> "look_clearmode"; "auto.textCase" -> "look_case"; "auto.stampStyle" -> "msg_stamp"
        "auto.groupMode" -> "scr_group"; "auto.boldMode" -> "look_bold"; "auto.fontFamily" -> "look_font"
        "auto.clockFmt" -> "look_24h"; "auto.travelMode" -> "nav_mode"
        else -> when {
            id.startsWith("partSize.") -> "look_ps_${id.removePrefix("partSize.")}"
            id.startsWith("grpSize.") -> "look_grp_${id.removePrefix("grpSize.")}"
            id.startsWith("partColor.") -> "look_pc_${id.removePrefix("partColor.")}"
            id.startsWith("grpColor.") -> "look_gc_${id.removePrefix("grpColor.")}"
            id.startsWith("borderWidth.") -> "look_bw_${id.removePrefix("borderWidth.")}"
            id.startsWith("borderColor.") -> "look_bc_${id.removePrefix("borderColor.")}"
            id.startsWith("imgAlpha.") -> "look_imgalpha_${id.removePrefix("imgAlpha.")}"
            id.startsWith("showItem.") -> "lay_item_${id.removePrefix("showItem.").removePrefix("w_").removePrefix("p_")}"
            id.startsWith("dialCircle.") -> "look_dialcircle_${id.removePrefix("dialCircle.")}"
            id.startsWith("dialText.") -> "look_dialtext_${id.removePrefix("dialText.")}"
            id.startsWith("auto.") -> "set_${id.removePrefix("auto.").replace('.', '_')}"
            else -> null
        }
    }

    private fun esc(s: String): String = buildString {
        for (ch in s) when (ch) {
            '\\' -> append("\\\\"); '"' -> append("\\\""); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
            '\b' -> append("\\b"); '\u000C' -> append("\\f")
            else -> if (ch.code < 0x20) append("\\u").append(ch.code.toString(16).padStart(4, '0')) else append(ch)
        }
    }

    private fun quickJson(q: QuickState): String =
        "{\"t\":\"${esc(q.type)}\",\"n\":\"${esc(q.name)}\",\"p\":\"${esc(q.pkg)}\",\"g\":\"${esc(q.target)}\"}"

    private fun rowWrites(rows: Map<String, List<String>>): List<Write> = listOf(
        Write("lay_row_top", rows["top"].orEmpty().distinct().joinToString(","), "Top row"),
        Write("lay_row_head", rows["head"].orEmpty().distinct().joinToString(","), "Inbox row")
    )

    private fun freeWrites(free: Map<String, Point>): List<Write> = listOf(
        Write("free_pos", FreeCodec.encode(free.mapValues { FreeCodec.Spot(it.value.x, it.value.y, it.value.w) }, Prefs.FREE_KEYS), "Free places")
    )

    private fun notesJson(notes: List<String>): String =
        notes.joinToString(prefix = "[", postfix = "]") { "{\"id\":\"new\",\"text\":\"${esc(it)}\"}" }

    private fun List<String>.jsonArray(): String = joinToString(prefix = "[", postfix = "]") { "\"${esc(it)}\"" }

    /** The exact n/a/s JSON shape Prefs.customPages writes for pg_custom. Pure Kotlin, so tests can read it. */
    fun pagesJson(pages: List<CPage>): String = pages.joinToString(prefix = "[", postfix = "]") { p ->
        "{\"n\":\"${esc(p.name)}\",\"a\":${p.apps.jsonArray()},\"s\":${p.shortcuts.jsonArray()}}"
    }

    /** Reads only that shape back, without Android's org.json (which is a stub in unit tests). */
    fun parsePages(value: String): List<CPage> {
        val s = value.trim()
        if (s.length < 2 || s[0] != '[' || s[s.lastIndex] != ']') return emptyList()
        var i = 1
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun str(): String? {
            ws()
            if (i >= s.length || s[i] != '"') return null
            i++
            val b = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                if (c == '"') return b.toString()
                if (c != '\\') { b.append(c); continue }
                if (i >= s.length) return null
                when (val e = s[i++]) {
                    '"', '\\', '/' -> b.append(e)
                    'n' -> b.append('\n')
                    'r' -> b.append('\r')
                    't' -> b.append('\t')
                    'b' -> b.append('\b')
                    'f' -> b.append('\u000C')
                    'u' -> {
                        if (i + 4 > s.length) return null
                        val code = s.substring(i, i + 4).toIntOrNull(16) ?: return null
                        b.append(code.toChar()); i += 4
                    }
                    else -> return null
                }
            }
            return null
        }
        fun strings(): List<String>? {
            ws()
            if (i >= s.length || s[i] != '[') return null
            i++
            val list = ArrayList<String>()
            while (i < s.length) {
                ws()
                if (s[i] == ']') { i++; return list }
                if (s[i] == ',') { i++; continue }
                list.add(str() ?: return null)
            }
            return null
        }
        val out = ArrayList<CPage>()
        while (i < s.lastIndex) {
            ws()
            if (i >= s.lastIndex) break
            if (s[i] == ',') { i++; continue }
            if (s[i++] != '{') return emptyList()
            var name: String? = null
            var apps = emptyList<String>()
            var shortcuts = emptyList<String>()
            while (i < s.length) {
                ws()
                if (s[i] == '}') { i++; break }
                if (s[i] == ',') { i++; continue }
                val key = str() ?: return emptyList()
                ws()
                if (i >= s.length || s[i] != ':') return emptyList()
                i++
                when (key) {
                    "n" -> name = str() ?: return emptyList()
                    "a" -> apps = strings() ?: return emptyList()
                    "s" -> shortcuts = strings() ?: return emptyList()
                    else -> return emptyList()
                }
            }
            out.add(CPage(name ?: "Page", apps, shortcuts))
        }
        return out
    }

    private fun onePage(state: State, name: String): CPage? {
        val matches = state.pages.filter { it.name.equals(name.trim(), ignoreCase = true) }
        return if (matches.size == 1) matches[0] else null
    }

    private fun appPackage(state: State, app: String): String? {
        val q = app.trim().lowercase()
        if (q.isEmpty() || q == "com.example.notiftiles") return null
        if (state.launcherApps.values.any { it.equals(q, ignoreCase = true) }) return q
        state.launcherApps[q]?.let { return it }
        return state.launcherApps.entries.firstOrNull { it.key.contains(q) }?.value
    }

    /**
     * The pure plan for one checked action. Returns null (nothing planned, nothing written) when a field does not name
     * something real or the saved state does not have the part. Callers must use [valid] too; [plan] checks again.
     */
    fun plan(a: ModelAgent.Action, state: State = State()): Plan? {
        if (!valid(a)) return null
        return when (a) {
            is ModelAgent.Action.Set -> {
                val e = entry(a.id) ?: return null
                val key = prefKey(a.id) ?: return null
                val value = valueFor(e, a.value, state) ?: return null
                val label = "${e.label}: ${if (e.kind == HelperSettings.COLOUR && value == "0") "automatic" else a.value}"
                Plan("SET ${e.id} $value", listOf(Write(key, value, e.label)), label, label = e.label)
            }
            is ModelAgent.Action.Ask -> {
                val entries = a.ids.mapNotNull(::entry)
                if (entries.size < 2) return null
                Plan("ASK ${a.ids.joinToString(",")} ${a.value}", emptyList(), "Which one do you mean?", label = "Ask which setting")
            }
            is ModelAgent.Action.Do -> Plan("DO ${a.sentence}", emptyList(), "I read that as: \"${a.sentence}\"", label = "Sentence rewrite")
            is ModelAgent.Action.Merge -> {
                val keys = LinkedHashSet<String>()
                val items = LinkedHashSet<String>()
                var picMissing = false
                for (p in a.parts) when (p) {
                    "clock", "weather", "date" -> items.add(p)
                    "mic" -> keys.add("w_mic"); "pencil" -> keys.add("w_edit"); "gear" -> keys.add("w_gear")
                    "notes" -> keys.add("w_note"); "title" -> keys.add("w_title"); "count" -> keys.add("w_count")
                    "clear" -> keys.add("w_clear"); "where" -> keys.add("w_where"); "dials" ->
                        for (i in 0 until Prefs.DIAL_SLOTS) keys.add("d$i")
                    "pic" -> {
                        val pics = state.quick.filter { it.value.type == "pic" }.keys.map { "q$it" }
                        if (pics.isEmpty()) picMissing = true else keys.addAll(pics)
                    }
                    else -> {
                        val k = partKey(p) ?: return null
                        if (k.startsWith("q") || k.startsWith("d")) keys.add(k) else items.add(k)
                    }
                }
                if (keys.isEmpty() && items.size < 2) return null
                val writes = ArrayList<Write>()
                if (keys.isNotEmpty()) writes.add(Write("lay_merge_extra", keys.joinToString(","), "Merged icons"))
                a.horiz?.let {
                    writes.add(Write("lay_merge2_h", it.toString(), "Merged direction"))
                    if (items.isNotEmpty()) writes.add(Write("lay_merge_h", it.toString(), "Clock merge direction"))
                }
                a.row?.let { writes.add(Write("lay_merge2_row", it, "Merged row")) }
                if (items.size >= 2) writes.add(Write("lay_merge", items.joinToString(","), "Merged clock parts"))
                val how = if (a.horiz == true || state.freeOn) "side by side" else "one under the other"
                val sig = "MERGE ${a.parts.joinToString(",")}" + (a.horiz?.let { if (it) " horizontal" else " vertical" } ?: "") +
                    (a.row?.let { " $it" } ?: "")
                Plan(sig, writes, "Merged into one shape, $how." + if (picMissing) " (No pic shortcut yet.)" else "", label = "Merge parts")
            }
            ModelAgent.Action.Unmerge -> Plan("UNMERGE", listOf(Write("lay_merge", "", "Clock parts"), Write("lay_merge_extra", "", "Merged icons")),
                "The merged parts are separate again.", label = "Unmerge")
            is ModelAgent.Action.Move -> {
                val k = partKey(a.part) ?: return null
                val free = LinkedHashMap(state.free)
                val old = free[k] ?: Point(0f, 0f)
                free[k] = Point(a.x.toFloat(), a.y.toFloat(), old.w)
                Plan("MOVE ${a.part} TO ${a.x},${a.y}", freeWrites(free), "${a.part} is now placed at ${a.x},${a.y} in the free layout.", label = "Move ${a.part}")
            }
            is ModelAgent.Action.Layout -> when (a.what) {
                "free" -> Plan("LAYOUT FREE ${a.value}", listOf(Write("free_on", a.value, "Free layout")),
                    "Free layout is now ${a.value}.", label = "Free layout")
                "gap" -> Plan("LAYOUT GAP merge ${a.value}", listOf(Write("lay_merge_gap", a.value, "Merged gap")),
                    "Merged items gap is now ${a.value}.", label = "Merged gap")
                "direction" -> {
                    val h = a.value == "horizontal"
                    Plan("LAYOUT DIRECTION ${a.value}", listOf(Write("lay_merge2_h", h.toString(), "Merged direction")),
                        "The merged shape is now ${if (h) "side by side" else "one under the other"}.", label = "Merged direction")
                }
                "visible" -> {
                    val key = when (a.part) {
                        "title", "count", "mic", "note", "clear", "gear" -> "lay_item_w_${a.part}"
                        "edit" -> "lay_editbtn"
                        else -> "lay_show_${a.part}"
                    }
                    Plan("LAYOUT VISIBLE ${a.part} ${a.value}", listOf(Write(key, (a.value == "on").toString(), "${a.part} visible")),
                        "${a.part} is now ${if (a.value == "on") "shown" else "hidden"}.", label = "Show or hide ${a.part}")
                }
                "row" -> {
                    val rows = HashMap<String, List<String>>()
                    for ((k, v) in state.rows) rows[k] = v.filter { it != a.part }
                    rows[a.value] = (rows[a.value].orEmpty() + a.part).distinct()
                    Plan("LAYOUT ROW ${a.part} ${a.value}", rowWrites(rows), "${a.part} moved to the ${a.value} row.", label = "Move ${a.part} row")
                }
                "mergeRow" -> Plan("LAYOUT MERGEROW ${a.value}", listOf(Write("lay_merge2_row", a.value, "Merged row")),
                    "The merged shape is now in the ${a.value} row.", label = "Merged row")
                else -> null
            }
            is ModelAgent.Action.Shortcut -> {
                val i = a.slot - 1
                when (a.target) {
                    "pic" -> Plan("SHORTCUT ${a.slot} pic", listOf(Write("quick_on", "true", "Shortcuts row")),
                        "Choose the picture for shortcut ${a.slot}.", Ui.OpenSlot("shortcutpic:$i"), "Shortcut picture")
                    "emoji" -> {
                        val e = firstEmoji(a.value) ?: return null
                        Plan("SHORTCUT ${a.slot} emoji $e", listOf(
                            Write("look_emoji_qpic$i", e, "Shortcut emoji"), Write("quick_nobg_$i", "true", "No background shape"),
                            Write("quick_noname_$i", "true", "No name under it")),
                            "Shortcut ${a.slot} now shows $e.", Ui.ClearMessage, "Shortcut emoji")
                    }
                    "name" -> {
                        val old = state.quick[i] ?: return Plan("SHORTCUT ${a.slot} name ${a.value}",
                            listOf(Write("quick_on", "true", "Shortcuts row")), "Choose what shortcut ${a.slot} opens, then you can name it.",
                            Ui.OpenSlot("quick:$i"), "Shortcut name")
                        val q = old.copy(name = a.value)
                        Plan("SHORTCUT ${a.slot} name ${a.value}", listOf(Write("quick_$i", quickJson(q), "Shortcut ${a.slot}")),
                            "Shortcut ${a.slot} is now called ${a.value}.", Ui.ClearMessage, "Shortcut name")
                    }
                    else -> null
                }
            }
            is ModelAgent.Action.Size -> {
                val k = SIZE_KEY[a.part] ?: return null
                Plan("SIZE ${a.part} ${a.percent}", listOf(Write("lay_iscale_$k", a.percent.toString(), "${a.part} size")),
                    "${a.part} size is now ${a.percent}%.", label = "Size ${a.part}")
            }
            is ModelAgent.Action.AddNote -> Plan("ADD_NOTE ${a.text}", listOf(Write("notes", notesJson(state.notes + a.text), "Notes")),
                "Note added: ${a.text}", Ui.ClearMessage, "Add note")
            is ModelAgent.Action.Theme -> {
                val e = entry(if (a.phase == "day") "auto.autoDayTheme" else "auto.autoNightTheme") ?: return null
                val i = e.choices.indexOfFirst { it.equals(a.choice, true) }
                if (i < 0) return null
                val key = if (a.phase == "day") "look_auto_day" else "look_auto_night"
                Plan("THEME ${a.phase} ${e.choices[i]}", listOf(Write(key, i.toString(), "${a.phase} theme"), Write("look_auto", "true", "Automatic day / night themes")),
                    "${a.phase.replaceFirstChar { it.uppercase() }} theme is now ${e.choices[i]}.", label = "Theme")
            }
            is ModelAgent.Action.Anim -> {
                val style = if (a.style == "off") "off" else a.style
                Plan("ANIM ${a.part} $style", listOf(Write("anim_${a.part}", style, "${a.part} animation")),
                    if (style == "off") "${a.part} animation is off." else "${a.part} animation is now $style.", label = "Animation")
            }
            is ModelAgent.Action.PickPhoto -> Plan("PICK_PHOTO ${a.target}", emptyList(),
                "Choose the picture now.", Ui.OpenSlot("pic:${a.target}"), "Choose picture")
            is ModelAgent.Action.PageShortcut -> {
                val page = onePage(state, a.page) ?: return null
                val pkg = appPackage(state, a.app) ?: return null
                val sig = "PAGE_SHORTCUT ${page.name} $pkg"
                if (pkg in page.shortcuts) Plan(sig, emptyList(),
                    "${a.app} is already a shortcut on \"${page.name}\".", Ui.ClearMessage, "Add shortcut to page")
                else {
                    val updated = state.pages.map { p ->
                        if (p.name == page.name) p.copy(shortcuts = p.shortcuts + pkg) else p
                    }
                    Plan(sig, listOf(Write("pg_custom", pagesJson(updated), "My pages")),
                        "${a.app} is now a shortcut on \"${page.name}\".", Ui.ClearMessage, "Add shortcut to page")
                }
            }
            is ModelAgent.Action.OpenPage -> {
                val page = onePage(state, a.page)
                if (state.scrollMode != 2 || page == null) Plan("OPEN_PAGE ${a.page}", emptyList(),
                    "Turn on My pages and add \"${a.page}\" first.", Ui.Search("My pages"), "Open page")
                else Plan("OPEN_PAGE ${page.name}", emptyList(), "Choose the shortcut for \"${page.name}\".",
                    Ui.OpenPages(page.name), "Open page")
            }
        }
    }

    /** Same as [plan], with a name that reads well at the call sites in tests and reports. */
    fun preview(a: ModelAgent.Action, state: State = State()): Plan? = plan(a, state)

    /** The saved state behind the preview, filled from Prefs on the phone. */
    fun snapshot(c: Context): State {
        val rows = Prefs.rows(c)
        val free = LinkedHashMap<String, Point>()
        for ((k, p) in Prefs.freePos(c)) free[k] = Point(p.x, p.y, p.w)
        val quick = LinkedHashMap<Int, QuickState>()
        for (i in 0 until Prefs.QUICK_SLOTS) Prefs.quick(c, i)?.let { q ->
            quick[i] = QuickState(q.type, q.name, q.pkg, q.target, Prefs.quickPicEmoji(c, i), Prefs.quickNoBg(c, i), Prefs.quickNoName(c, i))
        }
        val values = HashMap<String, Int>()
        for (e in HelperSettings.ENTRIES) if (e.kind == HelperSettings.INT) values[e.id] = HelperSettings.getInt(c, e.id)
        val launcher = LinkedHashMap<String, String>()
        val apps = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        for (ri in c.packageManager.queryIntentActivities(apps, 0)) {
            val pkg = ri.activityInfo.packageName
            if (pkg != c.packageName && !launcher.values.contains(pkg)) launcher[Feed.label(c, pkg).lowercase()] = pkg
        }
        return State(
            freeOn = Prefs.freeOn(c), rows = rows, free = free, quick = quick,
            notes = Prefs.notes(c).map { it.text }, values = values,
            pages = Prefs.customPages(c), launcherApps = launcher, scrollMode = Prefs.scrollMode(c)
        )
    }

    /** Writes one planned value through Prefs. The switch is exact: an unknown key is never written. */
    private fun write(c: Context, w: Write, a: ModelAgent.Action) {
        val i = Regex("^(?:quick|look_emoji_qpic|quick_nobg|quick_noname)(\\d+)$").find(w.key)?.groupValues?.get(1)?.toIntOrNull()
        when {
            w.key == "free_pos" -> Prefs.setFreePos(c, FreeCodec.parse(w.value, Prefs.FREE_KEYS).mapValues { Prefs.FreePos(it.value.x, it.value.y, it.value.w) })
            w.key == "lay_row_top" || w.key == "lay_row_head" -> {
                val rows = Prefs.rows(c).toMutableMap()
                rows[if (w.key == "lay_row_top") "top" else "head"] = w.value.split(',').filter { it in Prefs.ALL_ITEMS }
                Prefs.setRows(c, rows["top"].orEmpty(), rows["head"].orEmpty())
            }
            w.key == "lay_merge" -> Prefs.setMerged(c, w.value.split(',').filter { it in Prefs.ITEMS }.toSet())
            w.key == "lay_merge_extra" -> Prefs.setMergeExtra(c, w.value.split(',').filter { it in Prefs.MERGE_EXTRA_KEYS })
            w.key == "lay_merge_h" -> Prefs.setMergeHoriz(c, w.value.toBoolean())
            w.key == "lay_merge2_h" -> Prefs.setMerge2Horiz(c, w.value.toBoolean())
            w.key == "lay_merge2_row" -> Prefs.setMerge2Row(c, w.value)
            w.key == "lay_merge_gap" -> Prefs.setMergeGap(c, w.value.toIntOrNull() ?: 0)
            w.key == "free_on" -> Prefs.setFreeOn(c, w.value.toBoolean())
            w.key == "quick_on" -> Prefs.setQuickOn(c, w.value.toBoolean())
            w.key == "pg_custom" -> Prefs.setCustomPages(c, parsePages(w.value))
            w.key.startsWith("anim_") -> Prefs.setAnimStyle(c, w.key.removePrefix("anim_"), w.value)
            w.key == "look_auto" -> Prefs.setAutoTheme(c, w.value.toBoolean())
            w.key == "look_auto_day" -> Prefs.setAutoDayTheme(c, w.value.toIntOrNull() ?: 6)
            w.key == "look_auto_night" -> Prefs.setAutoNightTheme(c, w.value.toIntOrNull() ?: 1)
            w.key == "notes" -> if (a is ModelAgent.Action.AddNote) Prefs.addNote(c, a.text)
            w.key.startsWith("look_emoji_qpic") && i != null -> Prefs.setEmojiOf(c, "qpic$i", w.value)
            w.key.startsWith("quick_nobg") && i != null -> Prefs.setQuickNoBg(c, i, w.value.toBoolean())
            w.key.startsWith("quick_noname") && i != null -> Prefs.setQuickNoName(c, i, w.value.toBoolean())
            w.key.startsWith("quick_") && i != null -> {
                val parts = Regex("\\{\\\"t\\\":\\\"(.*?)\\\",\\\"n\\\":\\\"(.*?)\\\",\\\"p\\\":\\\"(.*?)\\\",\\\"g\\\":\\\"(.*?)\\\"\\}").find(w.value)
                if (parts != null) Prefs.setQuick(c, i, Quick("app", parts.groupValues[2], parts.groupValues[3], parts.groupValues[4]))
            }
            w.key.startsWith("lay_iscale_") -> Prefs.setItemScale(c, w.key.removePrefix("lay_iscale_"), w.value.toIntOrNull() ?: 100)
            w.key.startsWith("lay_item_") -> Prefs.setShowItem(c, w.key.removePrefix("lay_item_"), w.value.toBoolean())
            w.key.startsWith("lay_show_") -> Prefs.setShow(c, w.key.removePrefix("lay_show_"), w.value.toBoolean())
            w.key == "lay_editbtn" -> Prefs.setEditBtn(c, w.value.toBoolean())
            // SET lines go through HelperControl, which already writes with the same Prefs setter as the Settings screen.
        }
    }

    /** Validate, preview, then write, tracking the whole answer as one undo step. */
    fun apply(c: Context, a: ModelAgent.Action): Applied? {
        val plan = plan(a, snapshot(c)) ?: return null
        val before = Prefs.fullJson(c)
        if (a is ModelAgent.Action.Set) {
            val r = HelperControl.handle(c, "~${a.id}|${a.value}") ?: return null
            if (r.changed) ChangeTracker.recordHelperStep(c, before, plan.label)
            return Applied(r, plan, before)
        }
        for (w in plan.writes) write(c, w, a)
        if (plan.writes.isNotEmpty()) ChangeTracker.recordHelperStep(c, before, plan.label)
        if (a !is ModelAgent.Action.Ask && a !is ModelAgent.Action.Do) TilesWidget.rebuildAll(c.applicationContext)
        return Applied(Helper.Result(plan.message, plan.writes.isNotEmpty(), "", plan.ui.slot(), plan.ui.search()), plan, before)
    }

    private fun Ui.slot(): String? = (this as? Ui.OpenSlot)?.slot
    private fun Ui.search(): String = when (this) { is Ui.Search -> text; is Ui.ClearMessage -> ""; else -> "" }

    /** Arabic words and digits are the same request as their English form, so the same pure rules serve both directions. */
    private fun normalise(raw: String): String {
        val digits = mapOf('٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
            '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9')
        var s = raw.lowercase().map { digits[it] ?: it }.joinToString("")
        // Longest first: "للاختصار" must become one word before the shorter aliases are tried.
        // "للاختصار" already carries the preposition: keep it so "picture for shortcut 2" matches the English rule.
        for ((from, to) in listOf("للاختصار" to "for shortcut", "الاختصار" to "shortcut", "اختصار" to "shortcut",
            "استخدم" to "use", "الصورة" to "pic", "صورة" to "pic", "الرمز" to "emoji", "رمز" to "emoji",
            "الاسم" to "name", "اسم" to "name", "اجعل" to "make", "ضع" to "set", "غير" to "change")) {
            s = s.replace(from, to)
        }
        return s.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * A pure decision from a sentence people actually type: the typed action only, with no Context and no writes.
     * This is the seam shared by the Android rule path and JUnit. It only claims a sentence when the meaning is
     * unambiguous; everything else returns null so the existing keyword rules keep doing exactly what they did before.
     */
    fun decideAction(sentence: String, state: State = State()): ModelAgent.Action? {
        val raw = sentence.trim()
        if (raw.isEmpty() || blocked(raw)) return null
        val t = normalise(raw)
        val words = t.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

        // The known bug: "pic" here is the pic shortcut, not a background picture. Claim it before any picture rule.
        if (words.any { it in setOf("merge", "merged", "merges", "merging", "combine", "combined", "join", "joined") } &&
            !words.contains("background")) {
            val parts = LinkedHashSet<String>()
            val re = Regex("\\b(clock|weather|date|mic|pencil|notes|note|gear|title|count|clear|where|maps|pic|dials|(?:shortcut|dial)\\s*[1-5])\\b")
            for (m in re.findAll(t)) {
                val p = m.value.replace(Regex("\\s+"), "")
                parts.add(if (p == "maps") "where" else if (p == "note") "notes" else p)
            }
            if (parts.size >= 2) {
                val horiz = words.any { it in setOf("horizontal", "horizontally", "sideways") } ||
                    Regex("\\bside\\s+by\\s+side\\b").containsMatchIn(t)
                val vert = words.any { it in setOf("vertical", "vertically", "stacked") }
                val row = when {
                    Regex("\\btop\\s+row\\b").containsMatchIn(t) -> "top"
                    Regex("\\b(inbox|head|header)\\s+row\\b").containsMatchIn(t) -> "head"
                    Regex("\\b(new|own|extra|another)\\s+row\\b").containsMatchIn(t) -> "new"
                    else -> null
                }
                return ModelAgent.Action.Merge(parts.toList(), if (horiz) true else if (vert) false else null, row)
            }
        }
        // A picture in a numbered shortcut circle is a per-slot pinned picture, not a background picture.
        // It needs the word "in/for/on shortcut N", so "change the widget picture" stays a background request.
        if (!t.contains("background")) {
            Regex("(?:(?:change|replace|use|set|pick|choose)\\s+)?(?:the\\s+)?(?:picture|photo|image|pic)\\s+(?:in|for|on|of)\\s+(?:the\\s+)?(?:shortcut|circle)\\s*#?([1-5])\\b").find(t)?.let {
                return ModelAgent.Action.Shortcut(it.groupValues[1].toInt(), "pic", "")
            }
        }
        // Voice for My pages. Claim it before HelperActions reads the words as an app named "shortcut WhatsApp".
        Regex("(?:add|put)\\s+(?:a\\s+)?shortcut\\s+(.+?)\\s+(?:to|on)\\s+(?:the\\s+)?page\\s+(.+)", RegexOption.IGNORE_CASE)
            .find(raw)?.let { m ->
                val what = m.groupValues[1].trim().trim('"', '\'')
                val page = m.groupValues[2].trim().trimEnd('.', '!')
                if (what.isNotEmpty() && page.isNotEmpty()) {
                    // A numbered or circle shortcut cannot be saved as a page tile without changing quick_i;
                    // open the existing picker instead, where the person chooses the app.
                    return if (Regex("\\b(?:circle\\s+shortcut|shortcut\\s*[1-5])\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw))
                        ModelAgent.Action.OpenPage(page) else ModelAgent.Action.PageShortcut(page, what)
                }
            }
        // The Where to? icon has its own picker; keep it out of the background-picture rules below.
        if (words.any { it in setOf("where", "pin") } && words.any { it in setOf("picture", "photo", "image", "icon") }) {
            return ModelAgent.Action.PickPhoto("pin")
        }
        // Animation needs both a real part and a real style (or an explicit off), so a vague complaint stays with the old rules.
        val animPart = ANIM_ALIASES.entries.firstOrNull { words.contains(it.key) }?.value
        if (animPart != null) {
            val styles = ANIM_STYLES.getValue(animPart)
            val style = when {
                words.any { it in setOf("off", "none", "disable") } -> "off"
                else -> words.firstOrNull { it in styles }
            }
            if (style != null) return ModelAgent.Action.Anim(animPart, style)
        }
        Regex("(?:move|put)\\s+(?:the\\s+)?(.+?)\\s+(?:to|at)\\s+(-?\\d+)\\s*[, ]\\s*(-?\\d+)").find(t)?.let { m ->
            val p = partKey(m.groupValues[1].trim()) ?: return@let
            val part = PART_KEY.entries.firstOrNull { it.value == p }?.key ?: return@let
            return ModelAgent.Action.Move(part, m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        Regex("(?:move|put)\\s+(?:the\\s+)?(.+?)\\s+(?:in|to|into)\\s+(?:the\\s+)?(top|inbox|head|new)\\s+row").find(t)?.let { m ->
            val part = partKey(m.groupValues[1].trim()) ?: return@let
            return ModelAgent.Action.Layout("row", part, ROW_WORDS.getValue(m.groupValues[2]))
        }
        Regex("^(?:make|set)\\s+(?:the\\s+)?(.+?)\\s+(?:to\\s+)?(\\d+)\\s*(?:%|percent)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val part = partKey(m.groupValues[1].trim()) ?: return@let
            return ModelAgent.Action.Size(part, m.groupValues[2].toInt())
        }
        val onOff = when { Regex("\\b(hide|turn off|switch off)\\b").containsMatchIn(t) -> "off"; Regex("\\b(show|turn on|switch on)\\b").containsMatchIn(t) -> "on"; else -> null }
        if (onOff != null) {
            val item = partKey(words.firstOrNull { it in Prefs.ALL_ITEMS || it in setOf("pencil", "notes", "where") } ?: "")
            if (item != null) return ModelAgent.Action.Layout("visible", item, onOff)
        }
        Regex("(?:turn\\s+)?free\\s+layout\\s+(on|off)").find(t)?.let {
            return ModelAgent.Action.Layout("free", "free", it.groupValues[1])
        }
        Regex("(?:make|set)?\\s*(?:the\\s+)?(?:merged|merge)\\s+(?:items\\s+)?gap\\s+(?:to\\s+)?(\\d+)").find(t)?.let {
            return ModelAgent.Action.Layout("gap", "merge", it.groupValues[1])
        }
        if (words.contains("merged") && words.any { it in setOf("horizontal", "horizontally", "vertical", "vertically", "stack", "stacked") }) {
            val v = if (words.any { it in setOf("vertical", "vertically", "stack", "stacked") }) "vertical" else "horizontal"
            return ModelAgent.Action.Layout("direction", "merge", v)
        }
        Regex("(?:make|put)\\s+(?:the\\s+)?merged\\s+(?:shape\\s+)?in\\s+(?:the\\s+)?(top|inbox|head|new)\\s+row").find(t)?.let {
            return ModelAgent.Action.Layout("mergeRow", "merge", ROW_WORDS.getValue(it.groupValues[1]))
        }
        // "pic" is a target, not a name: claim it first so "make shortcut 2 the pic" never becomes a name.
        Regex("(?:make|use|set)\\s+shortcut\\s*#?([1-5])\\s+(?:the\\s+|to\\s+)?pic").find(t)?.let {
            return ModelAgent.Action.Shortcut(it.groupValues[1].toInt(), "pic", "")
        }
        // The name is taken from what the person typed, so capital letters are kept.
        Regex("(?:make|call|name)\\s+shortcut\\s*#?([1-5])\\s+(?:to\\s+|as\\s+|name\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
            val name = m.groupValues[2].trim().trim('"', '\'').takeIf {
                it.isNotEmpty() && !Regex("^(?:(?:the|to|as|name)\\s+)?(pic|emoji)$", RegexOption.IGNORE_CASE).containsMatchIn(it)
            }
            if (name != null) return ModelAgent.Action.Shortcut(m.groupValues[1].toInt(), "name", name)
        }
        // The word "emoji" is optional: Arabic sentences often put the emoji itself straight before "shortcut".
        Regex("^(?:use|put|set)\\s+(?:the\\s+|an?\\s+)?(\\S+)\\s+(?:emoji\\s+)?(?:on|for|in)?\\s*shortcut\\s*#?([1-5])").find(t)?.let { m ->
            return ModelAgent.Action.Shortcut(m.groupValues[2].toInt(), "emoji", m.groupValues[1])
        }
        // A bare "note: ..." is as common as "add a note ..."; keep the text exactly as typed.
        Regex("^(?:(?:add|new|create|write|save)\\s+)?(?:a\\s+|new\\s+)?(?:quick\\s+)?note\\s*(?:saying|that says|:|-|to say)?\\s*(.+)$", RegexOption.IGNORE_CASE).find(raw)?.let {
            return ModelAgent.Action.AddNote(it.groupValues[1].trim())
        }
        val shape = entry("auto.shape")
        if (shape != null && words.contains("shape")) {
            shape.choices.sortedByDescending { it.length }.firstOrNull { choice ->
                choice.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.all { it in words }
            }?.let { return ModelAgent.Action.Set("auto.shape", it) }
        }
        if (words.any { it in setOf("circle", "circles") } && words.any { it in setOf("colour", "color") }) {
            val colour = words.firstOrNull { Helper.colourOf(it) != null }?.let { Helper.colourOf(it) }
            val value = if (colour != null) String.format("#%06X", colour and 0xFFFFFF)
                else if (words.any { it in setOf("auto", "automatic", "default", "normal") }) "auto" else null
            if (value != null) return ModelAgent.Action.Set("circleColor", value)
        }
        val sizeEntry = entry("fontScale")
        if (sizeEntry != null && words.any { it in setOf("text", "font", "letters", "words") } && words.any { it in setOf("size", "scale") }) {
            val n = Regex("\\d+").find(t)?.value
            if (n != null) return ModelAgent.Action.Set("fontScale", n)
        }
        if (words.contains("dark") || words.contains("night")) return ModelAgent.Action.Theme("night", "Midnight")
        if (words.contains("light") && words.any { it in setOf("look", "theme", "day") }) return ModelAgent.Action.Theme("day", "Light")
        return null
    }

    /** The checked, write-free preview of the action [decideAction] found. */
    fun decide(sentence: String, state: State = State()): Plan? = decideAction(sentence, state)?.let { plan(it, state) }
}

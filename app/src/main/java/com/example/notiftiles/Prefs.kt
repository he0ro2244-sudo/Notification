package com.example.notiftiles

import android.content.Context

class Note(val id: String, val text: String)

object Prefs {
    val USUAL = listOf(
        // WhatsApp
        "com.whatsapp", "com.whatsapp.w4b",
        // Facebook
        "com.facebook.katana", "com.facebook.orca", "com.facebook.lite",
        // Phone / calls
        "com.google.android.dialer", "com.samsung.android.dialer", "com.samsung.android.incallui",
        "com.android.server.telecom", "com.android.dialer", "com.android.incallui",
        "com.android.phone", "com.android.contacts",
        // Messages / SMS
        "com.google.android.apps.messaging", "com.samsung.android.messaging",
        "com.android.mms", "com.android.messaging",
        // Mail and work
        "com.google.android.gm", "com.microsoft.office.outlook", "com.microsoft.teams",
        // Social
        "com.instagram.android", "com.snapchat.android"
    )

    private fun sp(c: Context) = c.getSharedPreferences("nt", Context.MODE_PRIVATE)
    /** The settings file itself, for listeners (see ChangeTracker). */
    fun store(c: Context) = sp(c)

    fun enabled(c: Context): Set<String> =
        HashSet(sp(c).getStringSet("enabled", emptySet()) ?: emptySet())

    fun setEnabled(c: Context, pkg: String, on: Boolean) {
        val s = HashSet(enabled(c))
        if (on) s.add(pkg) else s.remove(pkg)
        sp(c).edit().putStringSet("enabled", s).apply()
    }

    fun enableAll(c: Context, pkgs: Collection<String>) {
        val s = HashSet(enabled(c))
        s.addAll(pkgs)
        sp(c).edit().putStringSet("enabled", s).apply()
    }

    fun seen(c: Context): Set<String> =
        HashSet(sp(c).getStringSet("seen", emptySet()) ?: emptySet())

    fun addSeen(c: Context, pkg: String) {
        val s = HashSet(seen(c))
        if (s.add(pkg)) sp(c).edit().putStringSet("seen", s).apply()
    }

    fun notes(c: Context): List<Note> {
        val raw = sp(c).getString("notes", "[]") ?: "[]"
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Note(o.getString("id"), o.getString("text"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveNotes(c: Context, list: List<Note>) {
        val arr = org.json.JSONArray()
        for (n in list) {
            val o = org.json.JSONObject()
            o.put("id", n.id)
            o.put("text", n.text)
            arr.put(o)
        }
        sp(c).edit().putString("notes", arr.toString()).apply()
    }

    fun addNote(c: Context, text: String) {
        saveNotes(c, listOf(Note(System.currentTimeMillis().toString(), text)) + notes(c))
    }

    fun updateNote(c: Context, id: String, text: String) {
        saveNotes(c, notes(c).map { if (it.id == id) Note(id, text) else it })
    }

    fun deleteNote(c: Context, id: String) {
        saveNotes(c, notes(c).filter { it.id != id })
    }

    // ---- Shortcuts row under the fast dial (5 slots): an app, an activity of an app, or a Nova-style shortcut ----
    const val QUICK_SLOTS = 5
    fun quickOn(c: Context): Boolean = sp(c).getBoolean("quick_on", false)
    fun setQuickOn(c: Context, v: Boolean) { sp(c).edit().putBoolean("quick_on", v).apply(); markTidy(c, v) }
    fun quick(c: Context, i: Int): Quick? {
        val t = sp(c).getString("quick_$i", null) ?: return null
        return try {
            val o = org.json.JSONObject(t)
            Quick(o.optString("t"), o.optString("n"), o.optString("p"), o.optString("g"))
        } catch (e: Exception) {
            null
        }
    }
    fun setQuick(c: Context, i: Int, q: Quick) = sp(c).edit().putString(
        "quick_$i", org.json.JSONObject().put("t", q.type).put("n", q.name).put("p", q.pkg).put("g", q.target).toString()
    ).apply()
    // ---- Shortcuts that belong to one app (shown on that app's opened card in the panel) ----
    fun appShortcuts(c: Context, pkg: String): List<Quick> {
        val t = sp(c).getString("appsc_$pkg", null) ?: return emptyList()
        return try {
            val a = org.json.JSONArray(t)
            (0 until a.length()).map { val o = a.getJSONObject(it); Quick(o.optString("t"), o.optString("n"), o.optString("p"), o.optString("g")) }
        } catch (e: Exception) {
            emptyList()
        }
    }
    private fun putAppShortcuts(c: Context, pkg: String, l: List<Quick>) {
        val a = org.json.JSONArray()
        for (q in l) a.put(org.json.JSONObject().put("t", q.type).put("n", q.name).put("p", q.pkg).put("g", q.target))
        if (l.isEmpty()) sp(c).edit().remove("appsc_$pkg").apply() else sp(c).edit().putString("appsc_$pkg", a.toString()).apply()
    }
    fun addAppShortcut(c: Context, pkg: String, q: Quick) = putAppShortcuts(c, pkg, appShortcuts(c, pkg) + q)
    fun removeAppShortcut(c: Context, pkg: String, i: Int) =
        putAppShortcuts(c, pkg, appShortcuts(c, pkg).filterIndexed { k, _ -> k != i })

    fun clearQuick(c: Context, i: Int) = sp(c).edit().remove("quick_$i").remove("look_emoji_qpic$i").remove("quick_nobg_$i").remove("quick_icon_$i").remove("quick_shape_$i").apply()
    /** A shortcut circle with no shape behind it (just the icon / picture / emoji). Off = the shape is drawn as before. */
    fun quickNoBg(c: Context, i: Int): Boolean = if (noCircles(c)) true else sp(c).getBoolean("quick_nobg_$i", false)
    fun setQuickNoBg(c: Context, i: Int, v: Boolean) { sp(c).edit().putBoolean("quick_nobg_$i", v).apply() }
    /** Own picture for one shortcut circle (a stored picture id; empty = none). */
    fun quickIcon(c: Context, i: Int): String = sp(c).getString("quick_icon_$i", "") ?: ""
    fun setQuickIcon(c: Context, i: Int, id: String) { sp(c).edit().putString("quick_icon_$i", id).apply() }
    /** Own shape for one shortcut circle; -1 = the same shape as the others. */
    fun quickShape(c: Context, i: Int): Int = sp(c).getInt("quick_shape_$i", -1)
    fun setQuickShape(c: Context, i: Int, v: Int) { sp(c).edit().putInt("quick_shape_$i", v).apply() }
    /** Hide the name (for example the word "Pic") under one shortcut circle; the other circles keep theirs. */
    fun quickNoName(c: Context, i: Int): Boolean = sp(c).getBoolean("quick_noname_$i", false)
    fun setQuickNoName(c: Context, i: Int, v: Boolean) { sp(c).edit().putBoolean("quick_noname_$i", v).apply() }
    /** Emoji shown in the circle of a pinned-picture shortcut (empty = show the picture itself). Tapping still opens the picture. */
    fun quickPicEmoji(c: Context, i: Int): String = emojiOf(c, "qpic$i")

    // ---- Fast dial (5 slots) ----
    const val DIAL_SLOTS = 5

    fun dialName(c: Context, i: Int): String = sp(c).getString("dial_name_$i", "") ?: ""
    fun dialNumber(c: Context, i: Int): String = sp(c).getString("dial_num_$i", "") ?: ""

    fun setDial(c: Context, i: Int, name: String, number: String) {
        sp(c).edit().putString("dial_name_$i", name).putString("dial_num_$i", number).apply()
    }

    fun clearDial(c: Context, i: Int) {
        sp(c).edit().remove("dial_name_$i").remove("dial_num_$i").apply()
    }

    // ---- Look & colors (0 = automatic / follow the phone's light or dark mode) ----
    fun panelBg(c: Context): Int = sp(c).getInt("look_panel_bg", 0)
    fun scrimColor(c: Context): Int = sp(c).getInt("look_scrim_color", 0xFF000000.toInt())
    fun scrimAlpha(c: Context): Int = sp(c).getInt("look_scrim_alpha", 40)
    fun widgetBg(c: Context): Int = sp(c).getInt("look_widget_bg", 0)
    fun widgetAlpha(c: Context): Int = sp(c).getInt("look_widget_alpha", 93)

    fun setPanelBg(c: Context, v: Int) = sp(c).edit().putInt("look_panel_bg", v).apply()
    fun setScrimColor(c: Context, v: Int) = sp(c).edit().putInt("look_scrim_color", v).apply()
    fun setScrimAlpha(c: Context, v: Int) = sp(c).edit().putInt("look_scrim_alpha", v).apply()
    fun setWidgetBg(c: Context, v: Int) = sp(c).edit().putInt("look_widget_bg", v).apply()
    fun setWidgetAlpha(c: Context, v: Int) = sp(c).edit().putInt("look_widget_alpha", v).apply()

    fun resetLook(c: Context) {
        val e = sp(c).edit()
        for (k in sp(c).all.keys) if (k.startsWith("look_") || k.startsWith("lay_")) e.remove(k)
        e.apply()
        Look.clearAllImages(c)
    }

    /** Everything that changes how the widget looks and where things sit goes back to the standard widget: themes, colours, fonts, shapes, sizes (Size / Width / Height),
     *  switches, order, merge, free places. Your apps, contacts, shortcuts, notes, weather place and Where to? favourites are kept.
     *  [scope] says whose undo history gets the "before" copy: the pencil's or Settings' (each has its own). */
    fun resetAllLook(c: Context, scope: String) {
        val before = fullJson(c)
        resetLook(c)
        val e = sp(c).edit()
        e.remove("free_on").remove("free_pos").remove("free_ref_w").remove("free_grid_top").remove("free_snap")
        e.remove("free_prev_has").remove("free_prev_on").remove("free_prev_pos").remove("free_prev_ref")
        // The standard widget: top row (clock, weather, date, Where to?), fast-dial circles, shortcuts row, Inbox row
        // (title, mic, + Note, Clear all, pencil, gear), refresh icon and weather line. Pencil stays on so Reset can be reached.
        e.putBoolean("quick_on", true).putBoolean("lay_editbtn", true)
        e.apply()
        // A reset that changed nothing (already standard) is not a step, so it can never push the real "before" out of the history
        if (fullJson(c) != before) pushSnapshot(c, scope, before, "Reset everything to standard")
    }

    // ---- Undo and saved layouts: a copy of every look / layout setting (custom background pictures are not part of it) ----
    const val SCOPE_PENCIL = "pencil"
    const val SCOPE_SETTINGS = "settings"
    private const val HIST_MAX = 25

    /** Keys that make up "the look": tracked for undo, copied into saved layouts. The one-step Move undo copy is not part of it. */
    fun isLookKey(k: String) = (k.startsWith("look_") || k.startsWith("lay_") || k.startsWith("free_") || k.startsWith("flower_") || k == "quick_on") && !k.startsWith("free_prev_") && !k.startsWith("card_btn_use_")

    /** The same settings always give the same text (keys sorted), so two copies can be compared. */
    fun snapshotJson(c: Context): String {
        val o = org.json.JSONObject()
        for (ent in sp(c).all.entries.sortedBy { it.key }) {
            val k = ent.key
            if (!isLookKey(k)) continue
            val v = ent.value
            val e = org.json.JSONObject()
            when (v) {
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is String -> e.put("t", "s").put("v", v)
                else -> continue
            }
            o.put(k, e)
        }
        return o.toString()
    }

    private fun restoreJson(c: Context, json: String): Boolean = try {
        val o = org.json.JSONObject(json)
        val e = sp(c).edit()
        for (k in sp(c).all.keys) if (isLookKey(k)) e.remove(k)
        e.remove("free_prev_has") // the one-step Move undo would point at places that no longer exist
        val iter = o.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            if (!isLookKey(k)) continue
            val x = o.getJSONObject(k)
            when (x.getString("t")) {
                "b" -> e.putBoolean(k, x.getBoolean("v"))
                "i" -> e.putInt(k, x.getInt("v"))
                "l" -> e.putLong(k, x.getLong("v"))
                "f" -> e.putFloat(k, x.getDouble("v").toFloat())
                "s" -> e.putString(k, x.getString("v"))
            }
        }
        e.apply()
        true
    } catch (ex: Exception) {
        false
    }

    // ---- Full copy for undo: every setting the person can change (look, layout, contacts, shortcuts, notes, filters, weather place, ...).
    // Left out: what the app fills in by itself (weather readings, page counters, snooze timers, recent searches), the undo lists and saved layouts.
    private val NOT_TRACKED = setOf(
        "w_try", "w_has", "w_temp", "w_code", "w_day", "w_time", "w_appcode", "w_apptemp", "w_apptime", "w_upd_note", "w_upd_src", "w_upd_time",
        "w_gaptime", "weather_code", "handled", "chat_snz", "sn_until", "seen", "battery_asked", "undo_look", "loc_seen", "loc_since",
        "dest_recent", "ui_preview", "log", "read_sigs", "swipe_defaults_118"
    )

    fun isTrackedKey(k: String): Boolean =
        k !in NOT_TRACKED && !k.startsWith("hist_") && !k.startsWith("h2_") && !k.startsWith("r2_") && !k.startsWith("preset_") && !k.startsWith("scr_page_") && !k.startsWith("free_prev_")

    fun fullJson(c: Context): String {
        val o = org.json.JSONObject()
        for (ent in sp(c).all.entries.sortedBy { it.key }) {
            val k = ent.key
            if (!isTrackedKey(k)) continue
            val v = ent.value
            val e = org.json.JSONObject()
            when (v) {
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is String -> e.put("t", "s").put("v", v)
                is Set<*> -> e.put("t", "ss").put("v", org.json.JSONArray(v.map { it.toString() }.sorted()))
                else -> continue
            }
            o.put(k, e)
        }
        return o.toString()
    }

    private fun restoreFull(c: Context, json: String): Boolean = try {
        val o = org.json.JSONObject(json)
        val e = sp(c).edit()
        for (k in sp(c).all.keys) if (isTrackedKey(k)) e.remove(k)
        e.remove("free_prev_has")
        val iter = o.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            if (!isTrackedKey(k)) continue
            val x = o.getJSONObject(k)
            when (x.getString("t")) {
                "b" -> e.putBoolean(k, x.getBoolean("v"))
                "i" -> e.putInt(k, x.getInt("v"))
                "l" -> e.putLong(k, x.getLong("v"))
                "f" -> e.putFloat(k, x.getDouble("v").toFloat())
                "s" -> e.putString(k, x.getString("v"))
                "ss" -> {
                    val a = x.getJSONArray("v")
                    val set = HashSet<String>()
                    for (i in 0 until a.length()) set.add(a.getString(i))
                    e.putStringSet(k, set)
                }
            }
        }
        e.apply()
        true
    } catch (ex: Exception) {
        false
    }

    /** Puts the widget back to a copy taken earlier (a Move that was cancelled). Not a new undo step. */
    fun restoreFullJson(c: Context, json: String): Boolean = restoreFull(c, json)

    /** The undo and redo lists of [scope] as they are now, so a cancelled Move can put them back. */
    fun historyRaw(c: Context, scope: String): Pair<String, String> =
        Pair(sp(c).getString(uKey(scope), "") ?: "", sp(c).getString(rKey(scope), "") ?: "")

    fun setHistoryRaw(c: Context, scope: String, h: Pair<String, String>) {
        val e = sp(c).edit()
        if (h.first.isEmpty()) e.remove(uKey(scope)) else e.putString(uKey(scope), h.first)
        if (h.second.isEmpty()) e.remove(rKey(scope)) else e.putString(rKey(scope), h.second)
        e.apply()
    }

    // ---- Undo / redo history. One list per scope (the pencil screens and Settings each keep their own), newest last.
    // Every step keeps: when, a short description of what changed, and a full copy of the settings (s).
    // In the undo list s = how things were BEFORE the step. In the redo list s = how things were AFTER the step.
    class HistEntry(val t: Long, val l: String, val s: String)

    private fun listGet(c: Context, key: String): MutableList<HistEntry> {
        val raw = sp(c).getString(key, "") ?: ""
        if (raw.isEmpty()) return ArrayList()
        return try {
            val a = org.json.JSONArray(raw)
            val l = ArrayList<HistEntry>()
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                l.add(HistEntry(o.getLong("t"), o.getString("l"), o.getString("s")))
            }
            l
        } catch (e: Exception) {
            ArrayList()
        }
    }

    private fun listPut(c: Context, key: String, l: List<HistEntry>) {
        if (l.isEmpty()) {
            sp(c).edit().remove(key).apply()
        } else {
            val a = org.json.JSONArray()
            for (x in l) a.put(org.json.JSONObject().put("t", x.t).put("l", x.l).put("s", x.s))
            sp(c).edit().putString(key, a.toString()).apply()
        }
    }

    private fun uKey(scope: String) = "h2_$scope"
    private fun rKey(scope: String) = "r2_$scope"

    @Volatile private var joinUntil = 0L

    /** Helper: the next step saved in the next few seconds (the Move tidy after "same size") is part of the step just taken. */
    fun joinNextStep(ms: Long = 15_000L) { joinUntil = System.currentTimeMillis() + ms }

    /** Adds a step (a new change always clears the redo list). [before] is the copy from just before the change. */
    fun pushSnapshot(c: Context, scope: String, before: String, label: String) {
        val l = listGet(c, uKey(scope))
        val join = System.currentTimeMillis() < joinUntil
        joinUntil = 0L
        if (join && l.isNotEmpty()) { listPut(c, rKey(scope), emptyList()); return }
        if (l.isNotEmpty() && l[l.size - 1].s == before) return
        l.add(HistEntry(System.currentTimeMillis(), label, before))
        while (l.size > HIST_MAX) l.removeAt(0)
        listPut(c, uKey(scope), l)
        listPut(c, rKey(scope), emptyList())
    }

    /** Forgets every undo and redo step of [scope]. The widget itself stays exactly as it is now. */
    fun clearHistory(c: Context, scope: String) {
        sp(c).edit().remove(uKey(scope)).remove(rKey(scope)).apply()
    }

    fun undoSteps(c: Context, scope: String): Int = listGet(c, uKey(scope)).size
    fun redoSteps(c: Context, scope: String): Int = listGet(c, rKey(scope)).size
    fun hasUndo(c: Context, scope: String): Boolean = undoSteps(c, scope) > 0

    /** Newest first. */
    fun undoList(c: Context, scope: String): List<HistEntry> = listGet(c, uKey(scope)).reversed()

    /** Next one to redo first. */
    fun redoList(c: Context, scope: String): List<HistEntry> = listGet(c, rKey(scope)).reversed()

    /** Takes back the last [n] steps (default 1). The steps move to the redo list. */
    fun undoLook(c: Context, scope: String, n: Int = 1): Boolean {
        val l = listGet(c, uKey(scope))
        if (l.isEmpty() || n < 1) return false
        val count = minOf(n, l.size)
        val idx = l.size - count
        val current = fullJson(c)
        val redo = listGet(c, rKey(scope))
        // state after step j = the "before" copy of step j+1 (the newest step: how things are now)
        for (j in l.size - 1 downTo idx) {
            val after = if (j == l.size - 1) current else l[j + 1].s
            redo.add(HistEntry(l[j].t, l[j].l, after))
        }
        if (!restoreFull(c, l[idx].s)) return false
        listPut(c, uKey(scope), l.subList(0, idx))
        listPut(c, rKey(scope), redo)
        return true
    }

    /** Puts back the next [n] steps that were taken back. */
    fun redoLook(c: Context, scope: String, n: Int = 1): Boolean {
        val redo = listGet(c, rKey(scope))
        if (redo.isEmpty() || n < 1) return false
        val count = minOf(n, redo.size)
        val hist = listGet(c, uKey(scope))
        var cur = fullJson(c)
        var last = ""
        for (k in 0 until count) {
            val e = redo.removeAt(redo.size - 1)
            hist.add(HistEntry(e.t, e.l, cur))
            cur = e.s
            last = e.s
        }
        if (!restoreFull(c, last)) return false
        while (hist.size > HIST_MAX) hist.removeAt(0)
        listPut(c, uKey(scope), hist)
        listPut(c, rKey(scope), redo)
        return true
    }

    /** A short description of what differs between two copies, e.g. "Look: font size, text color". */
    fun describe(before: String, after: String): String {
        return try {
            val b = org.json.JSONObject(before)
            val a = org.json.JSONObject(after)
            val keys = java.util.TreeSet<String>()
            val ib = b.keys(); while (ib.hasNext()) keys.add(ib.next())
            val ia = a.keys(); while (ia.hasNext()) keys.add(ia.next())
            val changed = keys.filter { b.optJSONObject(it)?.toString() != a.optJSONObject(it)?.toString() }
            if (changed.isEmpty()) return "Change"
            fun group(k: String): String = when (k.substringBefore('_')) {
                "look" -> "Look"
                "lay" -> "Layout"
                "free" -> "Moved places"
                "quick" -> "Shortcuts"
                "dial" -> "Fast dial"
                "w" -> "Weather"
                "scr" -> "Pages & screen"
                "cnt" -> "Counting"
                "sn" -> "Snooze"
                "msg" -> "Messages"
                "note", "notes" -> "Notes"
                else -> "Settings"
            }
            fun pretty(k: String): String = (if (k.contains('_')) k.substringAfter('_') else k).replace('_', ' ')
            val groups = changed.map { group(it) }.distinct()
            if (groups.size == 1) {
                val names = changed.map { pretty(it) }
                val shown = names.take(3).joinToString(", ")
                groups[0] + ": " + shown + (if (names.size > 3) " (+" + (names.size - 3) + " more)" else "")
            } else {
                groups.joinToString(", ") + " (" + changed.size + " settings)"
            }
        } catch (e: Exception) {
            "Change"
        }
    }

    fun presetNames(c: Context): List<String> =
        sp(c).all.keys.filter { it.startsWith("preset_") }.map { it.removePrefix("preset_") }.sortedBy { it.lowercase() }
    fun savePreset(c: Context, name: String): Boolean {
        val n = name.trim().take(30)
        if (n.isEmpty()) return false
        sp(c).edit().putString("preset_$n", snapshotJson(c)).apply()
        return true
    }
    fun loadPreset(c: Context, name: String, scope: String): Boolean {
        val j = sp(c).getString("preset_$name", "") ?: ""
        if (j.isEmpty()) return false
        val before = fullJson(c)
        val ok = restoreJson(c, j)
        if (ok && fullJson(c) != before) pushSnapshot(c, scope, before, "Loaded layout " + name)
        return ok
    }
    fun deletePreset(c: Context, name: String) = sp(c).edit().remove("preset_$name").apply()

    // ---- Accent colour (buttons, badge) ----
    fun accent(c: Context): Int = sp(c).getInt("look_accent", 0xFF3B82F6.toInt())
    fun setAccent(c: Context, v: Int) = sp(c).edit().putInt("look_accent", v).apply()

    // ---- Widget arrangement ----
    val ITEMS = listOf("clock", "weather", "date")

    /** Items that can be moved. Each one sits in exactly one row: the top row ("top") or the Inbox row ("head"). */
    val TOP_ITEMS = listOf("clock", "weather", "date", "maps", "music")
    val HEAD_ITEMS = listOf("title", "count", "bell", "mic", "note", "clear", "edit", "gear")
    val ALL_ITEMS = TOP_ITEMS + HEAD_ITEMS

    private fun rowPref(c: Context, key: String): MutableList<String> =
        (sp(c).getString(key, "") ?: "").split(",").filter { it in ALL_ITEMS }.distinct().toMutableList()

    /** Before items could be moved: the three circles in their order, the Where to? box at its place. */
    private fun legacyTop(c: Context): MutableList<String> {
        val s = sp(c)
        val o = (s.getString("lay_order", "clock,weather,date") ?: "").split(",").filter { it in ITEMS }.distinct()
        val l = (if (o.size == 3) o else ITEMS).toMutableList()
        val pos = (if (s.contains("lay_pill_pos")) s.getInt("lay_pill_pos", 3) else if (pillFirst(c)) 0 else 3).coerceIn(0, 3)
        l.add(pos.coerceAtMost(l.size), "maps")
        return l
    }

    /** Which items sit in the top row ("top") and in the Inbox row ("head"), in order. */
    fun rows(c: Context): Map<String, List<String>> {
        val s = sp(c)
        val moved = s.contains("lay_row_top") || s.contains("lay_row_head")
        val top = if (moved) rowPref(c, "lay_row_top") else legacyTop(c)
        val head = (if (moved) rowPref(c, "lay_row_head") else HEAD_ITEMS.toMutableList()).filter { it !in top }.toMutableList()
        // alpha183: a row order saved before the bell was a header item gets it right after the count
        if ("bell" !in top && "bell" !in head) head.indexOf("count").let { if (it >= 0) head.add(it + 1, "bell") }
        // An item that is in neither row goes back to its usual row
        for (k in ALL_ITEMS) if (k !in top && k !in head) { if (k in TOP_ITEMS) top.add(k) else head.add(k) }
        return mapOf("top" to top, "head" to head)
    }

    /** Saves which items sit in each row. */
    fun setRows(c: Context, top: List<String>, head: List<String>) {
        val t = top.filter { it in ALL_ITEMS }.distinct()
        val h = head.filter { it in ALL_ITEMS && it !in t }.distinct()
        sp(c).edit().putString("lay_row_top", t.joinToString(",")).putString("lay_row_head", h.joinToString(",")).apply()
    }

    /** The circles of the top row in their order (clock, weather, date, as far as they sit in the top row). */
    fun order(c: Context): List<String> = rows(c)["top"]!!.filter { it in ITEMS }

    fun setOrder(c: Context, l: List<String>) {
        val r = rows(c)
        val picks = l.filter { it in ITEMS && it in r["top"]!! }.toMutableList()
        val top = r["top"]!!.map { if (it in ITEMS && picks.isNotEmpty()) picks.removeAt(0) else it }
        setRows(c, top, r["head"]!!)
    }

    /** key: clock, weather, date, maps, dial */
    fun show(c: Context, key: String): Boolean = sp(c).getBoolean("lay_show_$key", true)
    fun setShow(c: Context, key: String, v: Boolean) { sp(c).edit().putBoolean("lay_show_$key", v).apply(); markTidy(c, v) }

    /** Top-row items merged into ONE shape (any of clock, weather, date; fewer than 2 = nothing merged). */
    fun merged(c: Context): Set<String> =
        (sp(c).getString("lay_merge", "") ?: "").split(",").filter { it in MERGE_EXTRA_KEYS }.toSet()
    /** The parts of the first shape (any part can sit here). An item sits in one shape only: it leaves the others. */
    fun setMerged(c: Context, s: Set<String>) {
        val keys = s.filter { it in MERGE_EXTRA_KEYS }.distinct()
        sp(c).edit().putString("lay_merge", keys.joinToString(",")).apply()
        dropFromShapes(c, keys, 1)
    }

    /** Merged shape: false = parts one under the other (default), true = side by side on one line. */
    fun mergeHoriz(c: Context): Boolean = sp(c).getBoolean("lay_merge_h", false)
    fun setMergeHoriz(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_merge_h", v).apply()

    /** Extra space around each part of the merged shape, in dp (a bigger area to tap for each app). 0 = as before. */
    fun mergeGap(c: Context): Int = sp(c).getInt("lay_merge_gap", 0).coerceIn(0, 30)
    fun setMergeGap(c: Context, v: Int) = sp(c).edit().putInt("lay_merge_gap", v).apply()

    /** Background shape of the merged shape: -1 = the same shape as the clock, weather and date boxes, else a number from Look.SHAPES. */
    fun mergeShape(c: Context): Int = sp(c).getInt("lay_merge_shape", -1).let { if (it in 0..23) it else -1 }
    fun setMergeShape(c: Context, v: Int) = sp(c).edit().putInt("lay_merge_shape", v).apply()

    /** Room inside the merged shape: dp between its edge and its parts (0 to 30). */
    fun mergeRoom(c: Context): Int = sp(c).getInt("lay_merge_room", 0).coerceIn(0, 30)
    fun setMergeRoom(c: Context, v: Int) = sp(c).edit().putInt("lay_merge_room", v.coerceIn(0, 30)).apply()

    /** Icons and shortcuts that can sit in the merged shape too: the mic, pencil, gear, notes and shortcut slots. */
    val MERGE_EXTRA_KEYS = listOf("w_mic", "w_edit", "w_gear", "w_note", "w_title", "w_count", "w_bell", "w_clear", "w_where", "w_refresh", "w_flower", "clock", "weather", "date") +
        (0 until QUICK_SLOTS).map { "q$it" } + (0 until DIAL_SLOTS).map { "d$it" }
    fun mergeExtra(c: Context): List<String> =
        (sp(c).getString("lay_merge_extra", "") ?: "").split(",").filter { it in MERGE_EXTRA_KEYS }
    fun setMergeExtra(c: Context, v: List<String>) {
        val before = mergeExtra(c)
        val keys = v.filter { it in MERGE_EXTRA_KEYS }.distinct()
        sp(c).edit().putString("lay_merge_extra", keys.joinToString(",")).apply()
        // An item sits in one shape only: it leaves the other shapes
        dropFromShapes(c, keys, 2)
        // Free layout: a part joined the second shape, which may now sit on top of other items (Move separates them)
        if (keys.any { it !in before }) markTidy(c, true)
    }

    /** The second shape (icons and shortcuts merged in): false = one under the other (as before), true = side by side on one line. */
    fun merge2Horiz(c: Context): Boolean = sp(c).getBoolean("lay_merge2_h", false)
    fun setMerge2Horiz(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_merge2_h", v).apply()

    /** Which row the second shape sits in (rows layout): "new" = its own row under the top row (as before), "top" = the top row, "head" = the Inbox row. */
    fun merge2Row(c: Context): String = (sp(c).getString("lay_merge2_row", "new") ?: "new").let { if (it == "top" || it == "head") it else "new" }
    fun setMerge2Row(c: Context, v: String) = sp(c).edit().putString("lay_merge2_row", if (v == "top" || v == "head") v else "new").apply()

    // ---- Merged widgets panel (Settings > Merged widgets, and the pencil > Arrange & resize) ----
    /** Look of the second shape (icons + fast dial + shortcuts). Shape: -1 = as before (round pill), else a number from Look.SHAPES. */
    fun merge2Shape(c: Context): Int = sp(c).getInt("lay_merge2_shape", -1).let { if (it in 0..23) it else -1 }
    fun setMerge2Shape(c: Context, v: Int) = sp(c).edit().putInt("lay_merge2_shape", if (v in 0..23) v else -1).apply()
    /** Background colour of the second shape: 0 = automatic (as before). */
    fun merge2Color(c: Context): Int = sp(c).getInt("lay_merge2_color", 0)
    fun setMerge2Color(c: Context, v: Int) = sp(c).edit().putInt("lay_merge2_color", v).apply()
    /** Background strength in percent: 100 = as before, 0 = no background. */
    fun merge2Alpha(c: Context): Int = sp(c).getInt("lay_merge2_alpha", 100).coerceIn(0, 100)
    fun setMerge2Alpha(c: Context, v: Int) = sp(c).edit().putInt("lay_merge2_alpha", v.coerceIn(0, 100)).apply()
    /** Room inside the second shape, dp between its edge and its parts (0 = as before). */
    fun merge2Room(c: Context): Int = sp(c).getInt("lay_merge2_room", 0).coerceIn(0, 30)
    fun setMerge2Room(c: Context, v: Int) = sp(c).edit().putInt("lay_merge2_room", v.coerceIn(0, 30)).apply()

    /** Colour of the icons and text inside the second shape: 0 = automatic (readable on the shape's colour). */
    fun merge2IconColor(c: Context): Int = sp(c).getInt("lay_merge2_icolor", 0)
    fun setMerge2IconColor(c: Context, v: Int) = sp(c).edit().putInt("lay_merge2_icolor", v).apply()
    /** Size of the icons and text inside the second shape in percent (100 = as before). */
    fun merge2IconSize(c: Context): Int = sp(c).getInt("lay_merge2_isize", 100).coerceIn(50, 200)
    fun setMerge2IconSize(c: Context, v: Int) = sp(c).edit().putInt("lay_merge2_isize", v.coerceIn(50, 200)).apply()
    /** Extra space between the parts of the second shape, dp (0 = as before). */
    fun merge2Gap(c: Context): Int = sp(c).getInt("lay_merge2_gap", 0).coerceIn(0, 30)
    fun setMerge2Gap(c: Context, v: Int) = sp(c).edit().putInt("lay_merge2_gap", v.coerceIn(0, 30)).apply()

    // ---- Every merged shape: 1 = clock, weather, date; 2 = icons, dial, shortcuts; 3 and 4 = extra shapes (Merged widgets board) ----
    // Shapes 1 and 2 keep the keys they always had. Shapes 3 and 4 use lay_merge3_... and lay_merge4_... An item sits in one shape only.

    /** How many extra shapes the board has: 0, 1 or 2 (shape 3 comes first, then shape 4). */
    fun extraShapes(c: Context): Int = sp(c).getInt("lay_extra_shapes", 0).coerceIn(0, 2)
    fun setExtraShapes(c: Context, v: Int) = sp(c).edit().putInt("lay_extra_shapes", v.coerceIn(0, 2)).apply()

    /** Shape n is on: 1 and 2 always, 3 and 4 once added on the board. */
    fun shapeOn(c: Context, n: Int): Boolean = n <= 2 || n - 2 <= extraShapes(c)

    private fun shapePfx(n: Int): String = when (n) {
        1 -> "lay_merge_"
        2 -> "lay_merge2_"
        else -> "lay_merge${n}_"
    }

    /** The parts of shape n. Shape 1 = clock, weather, date; shape 2 = the merged list; shapes 3 and 4 their own list. */
    fun shapeParts(c: Context, n: Int): List<String> = when (n) {
        1 -> merged(c).toList()
        2 -> mergeExtra(c)
        else -> (sp(c).getString("lay_merge${n}_parts", "") ?: "").split(",").filter { it in MERGE_EXTRA_KEYS }
    }

    /** Puts the parts of extra shape 3 or 4 in order. Shapes 1 and 2 have their own setters. */
    fun setShapeParts(c: Context, n: Int, v: List<String>) {
        if (n != 3 && n != 4) return
        val keys = v.filter { it in MERGE_EXTRA_KEYS }.distinct()
        val before = shapeParts(c, n)
        sp(c).edit().putString("lay_merge${n}_parts", keys.joinToString(",")).apply()
        dropFromShapes(c, keys, n)
        if (keys.any { it !in before }) markTidy(c, true)
    }

    /** Takes these parts out of every shape except [except] (0 = every shape). Plain writes, so the setters do not call each other. */
    private fun dropFromShapes(c: Context, keys: Collection<String>, except: Int) {
        if (keys.isEmpty()) return
        if (except != 1) {
            val m = merged(c)
            if (m.any { it in keys }) sp(c).edit().putString("lay_merge", m.filter { it !in keys }.joinToString(",")).apply()
        }
        if (except != 2) {
            val ex = mergeExtra(c)
            if (ex.any { it in keys }) sp(c).edit().putString("lay_merge_extra", ex.filter { it !in keys }.joinToString(",")).apply()
        }
        for (n in 3..4) {
            if (n == except) continue
            val cur = shapeParts(c, n)
            if (cur.any { it in keys }) sp(c).edit().putString("lay_merge${n}_parts", cur.filter { it !in keys }.joinToString(",")).apply()
        }
    }

    /**
     * Puts a part into one shape: 0 = loose, 1 = the clock, weather or date shape, 2 to 4 = the other shapes.
     * It goes in front of [before] when that is given. It leaves the shape it was in.
     */
    fun putInShape(c: Context, k: String, target: Int, before: String? = null) {
        dropFromShapes(c, listOf(k), target)
        when (target) {
            1 -> setMerged(c, insertAt(merged(c).toList().filter { it != k }, k, before).toSet())
            2 -> setMergeExtra(c, insertAt(mergeExtra(c).filter { it != k }, k, before))
            3, 4 -> setShapeParts(c, target, insertAt(shapeParts(c, target).filter { it != k }, k, before))
        }
    }

    /** alpha165: once only, hides the Clear all word-button on the widget (Settings > Show / hide parts turns it back on). */
    fun hideWidgetClearOnce(c: Context) {
        if (sp(c).getBoolean("mig_hide_widget_clear_165", false)) return
        sp(c).edit().putBoolean("mig_hide_widget_clear_165", true).putBoolean("lay_item_w_clear", false).apply()
    }

    /** v1.1.270: once only, takes the count out of any merged shape so it is a loose item that Move can drag on its own. */
    fun countLooseOnce(c: Context) {
        if (sp(c).getBoolean("mig_count_loose_270", false)) return
        sp(c).edit().putBoolean("mig_count_loose_270", true).apply()
        if (shapeParts(c, 1).contains("w_count") || (1..4).any { "w_count" in shapeParts(c, it) }) putInShape(c, "w_count", 0)
    }

    /** alpha104: once only, shows every message button again (the earlier drag hid them). The user can hide them again in Settings. */
    fun unhideButtonsOnce(c: Context) {
        if (sp(c).getBoolean("mig_unhide_btns_104", false)) return
        sp(c).edit().putBoolean("mig_unhide_btns_104", true).apply()
        sp(c).edit().remove("card_btn_hidden").apply()
    }

    /** alpha100: once only, puts the refresh icon into merged widget 1 (clock, weather, date), so it always shows there. Move can still take it out. */
    fun refreshInShape1Once(c: Context) {
        if (sp(c).getBoolean("mig_refresh_shape1_100", false)) return
        sp(c).edit().putBoolean("mig_refresh_shape1_100", true).apply()
        setRefreshShow(c, true)
        putInShape(c, "w_refresh", 1)
    }

    private fun insertAt(list: List<String>, k: String, before: String?): List<String> {
        val i = if (before != null) list.indexOf(before) else -1
        return if (i >= 0) list.toMutableList().apply { add(i, k) } else list + k
    }

    /** Look of shape n: shape (-1 = as before), colour (0 = automatic), opacity in percent (0 = none), no background, room. */
    fun shapeShape(c: Context, n: Int): Int = sp(c).getInt(shapePfx(n) + "shape", -1).let { if (it in 0..23) it else -1 }
    fun setShapeShape(c: Context, n: Int, v: Int) = sp(c).edit().putInt(shapePfx(n) + "shape", if (v in 0..23) v else -1).apply()
    fun shapeColor(c: Context, n: Int): Int = sp(c).getInt(shapePfx(n) + "color", 0)
    fun setShapeColor(c: Context, n: Int, v: Int) = sp(c).edit().putInt(shapePfx(n) + "color", v).apply()
    /** Opacity in percent: 100 = solid (as before), 0 = see-through. */
    fun shapeAlpha(c: Context, n: Int): Int = sp(c).getInt(shapePfx(n) + "alpha", 100).coerceIn(0, 100)
    fun setShapeAlpha(c: Context, n: Int, v: Int) = sp(c).edit().putInt(shapePfx(n) + "alpha", v.coerceIn(0, 100)).apply()
    /** No background at all: the parts stay where they are, the shape is not drawn. */
    fun shapeNoBg(c: Context, n: Int): Boolean = if (noCircles(c)) true else sp(c).getBoolean(shapePfx(n) + "nobg", true)
    fun setShapeNoBg(c: Context, n: Int, v: Boolean) = sp(c).edit().putBoolean(shapePfx(n) + "nobg", v).apply()
    fun shapeRoom(c: Context, n: Int): Int = sp(c).getInt(shapePfx(n) + "room", 0).coerceIn(0, 30)
    fun setShapeRoom(c: Context, n: Int, v: Int) = sp(c).edit().putInt(shapePfx(n) + "room", v.coerceIn(0, 30)).apply()
    /** Side by side on one line (true) or one under the other (false, as before). */
    fun shapeHoriz(c: Context, n: Int): Boolean = sp(c).getBoolean(shapePfx(n) + "h", false)
    fun setShapeHoriz(c: Context, n: Int, v: Boolean) = sp(c).edit().putBoolean(shapePfx(n) + "h", v).apply()
    /** Extra space between the parts, dp (0 = as before). */
    /** No longer used (1.1.189): it pushed items out of the shape. "Space between items" (shapeTidyGap) replaces it, so an old saved value is ignored. */
    fun shapeGap(c: Context, n: Int): Int = 0
    /** Shape n sits in the middle of its own row instead of at the left (rows layout, row "new" only). */
    fun shapeCentre(c: Context, n: Int): Boolean = sp(c).getBoolean(shapePfx(n) + "centre", false)
    fun setShapeCentre(c: Context, n: Int, v: Boolean) = sp(c).edit().putBoolean(shapePfx(n) + "centre", v).apply()
    /** Shape n sits at the right end of its own row (rows layout; "Centre" wins if both are on). */
    fun shapeRight(c: Context, n: Int): Boolean = sp(c).getBoolean(shapePfx(n) + "right", false)
    fun setShapeRight(c: Context, n: Int, v: Boolean) = sp(c).edit().putBoolean(shapePfx(n) + "right", v).apply()
    fun setShapeGap(c: Context, n: Int, v: Int) = sp(c).edit().putInt(shapePfx(n) + "gap", v.coerceIn(0, 30)).apply()
    /** Space (dp) between the items' boxes when Tidy up lines up the items of shape n in Customize. 6 = as before. */
    fun shapeTidyGap(c: Context, n: Int): Int = sp(c).getInt(shapePfx(n) + "tidygap", 6).coerceIn(0, 1000)
    fun setShapeTidyGap(c: Context, n: Int, v: Int) = sp(c).edit().putInt(shapePfx(n) + "tidygap", v.coerceIn(0, 1000)).apply()
    /** Colour of the icons and text inside the shape: 0 = automatic. */
    fun shapeIconColor(c: Context, n: Int): Int = sp(c).getInt(shapePfx(n) + "icolor", 0)
    fun setShapeIconColor(c: Context, n: Int, v: Int) = sp(c).edit().putInt(shapePfx(n) + "icolor", v).apply()
    /** Size of the icons and text inside the shape in percent (100 = as before). */
    fun shapeIconSize(c: Context, n: Int): Int = sp(c).getInt(shapePfx(n) + "isize", 100).coerceIn(50, 200)
    fun setShapeIconSize(c: Context, n: Int, v: Int) = sp(c).edit().putInt(shapePfx(n) + "isize", v.coerceIn(50, 200)).apply()
    /** Row of shape n in the rows layout: "new" = its own row under the top row (as before), "top" = the top row, "head" = the Inbox row. */
    fun shapeRow(c: Context, n: Int): String = (sp(c).getString(shapePfx(n) + "row", "new") ?: "new").let { if (it == "top" || it == "head") it else "new" }
    fun setShapeRow(c: Context, n: Int, v: String) = sp(c).edit().putString(shapePfx(n) + "row", if (v == "top" || v == "head") v else "new").apply()
    /** Space around shape n in the rows layout, dp on one side: "t" top, "b" bottom, "l" left, "r" right (0 = as before). */
    fun shapeMargin(c: Context, n: Int, side: String): Int = sp(c).getInt(shapePfx(n) + "m" + side, 0).coerceIn(-20, 40)
    fun setShapeMargin(c: Context, n: Int, side: String, v: Int) = sp(c).edit().putInt(shapePfx(n) + "m" + side, v.coerceIn(-20, 40)).apply()

    /** Free placement: the items of shape n sit at their own places inside it (any direction), not in the list. */
    fun shapeAbs(c: Context, n: Int): Boolean = sp(c).getBoolean(shapePfx(n) + "abs", false)
    fun setShapeAbs(c: Context, n: Int, v: Boolean) = sp(c).edit().putBoolean(shapePfx(n) + "abs", v).apply()
    /** Place of an item in free placement, dp from the top-left corner of its shape. Not set = a tidy default by its place in the list. */
    fun itemPos(c: Context, k: String, idx: Int): Pair<Int, Int> {
        val x = sp(c).getInt("lay_apos_${k}_x", -1)
        val y = sp(c).getInt("lay_apos_${k}_y", -1)
        if (x >= 0 && y >= 0) return Pair(x, y)
        // Not placed yet: its tidy place in the shape it sits in
        val n = (1..4).firstOrNull { k in shapeParts(c, it) } ?: 2
        return tidyPlaces(c, n, shapeParts(c, n))[k] ?: Pair(0, idx * 30)
    }

    /** Estimated size in dp of one item in a merged shape (its size slider counts). Used by the tidy-up and default places. */
    fun estSize(c: Context, k: String): Pair<Int, Int> {
        val sc = itemScale(c, k) / 100f
        val wh = when {
            k == "w_mic" -> 36 to 36
            k == "w_gear" -> 34 to 34
            k == "w_flower" -> 50 to 50
            k == "w_edit" -> 30 to 30
            k == "w_note" -> 64 to 30
            k == "w_title" -> 60 to 30
            k == "w_count" -> 28 to 28
            k == "w_bell" -> 26 to 26
            k == "w_clear" -> 118 to 30
            k == "w_where" -> 104 to 30
            k == "clock" -> 72 to 30
            k == "weather" -> 80 to 30
            k == "date" -> 72 to 30
            else -> 44 to 44
        }
        return Pair(Math.round(wh.first * sc), Math.round(wh.second * sc))
    }

    /**
     * Lines the items up left to right, the same space between all of them (4 dp + the Space between the parts setting),
     * and the next line starts under the first one when an item does not fit the line.
     */
    fun tidyPlaces(c: Context, n: Int, keys: List<String>): Map<String, Pair<Int, Int>> = tidyPlaces(c, n, keys, emptyMap())

    /** Same, with the real size in dp of each item when it is known (sizes), else the estimate. */
    fun tidyPlaces(c: Context, n: Int, keys: List<String>, sizes: Map<String, Pair<Int, Int>>, vertical: Boolean = false, lineLen: Int = 260): Map<String, Pair<Int, Int>> {
        // The space between the items' boxes: this shape's own setting (6 dp unless changed). The Space between the parts setting still adds inside each item.
        val gap = shapeTidyGap(c, n)
        val maxLen = lineLen
        val out = LinkedHashMap<String, Pair<Int, Int>>()
        var along = 0
        var line = 0
        var lineSize = 0
        for (k in keys) {
            val (w, h) = sizes[k] ?: estSize(c, k)
            val len = if (vertical) h else w
            val thick = if (vertical) w else h
            if (along > 0 && along + len > maxLen) {
                along = 0
                line += lineSize + gap
                lineSize = 0
            }
            out[k] = if (vertical) Pair(line, along) else Pair(along, line)
            along += len + gap
            lineSize = maxOf(lineSize, thick)
        }
        return out
    }
    fun setItemPos(c: Context, k: String, x: Int, y: Int) =
        sp(c).edit().putInt("lay_apos_${k}_x", x.coerceIn(0, 400)).putInt("lay_apos_${k}_y", y.coerceIn(0, 400)).apply()
    fun clearItemPos(c: Context, k: String) = sp(c).edit().remove("lay_apos_${k}_x").remove("lay_apos_${k}_y").apply()

    /** Shape of one item inside a merged shape: -1 = its own look (as before), else a number from Look.SHAPES. */
    fun itemShape(c: Context, k: String): Int = sp(c).getInt("lay_ishape_$k", -1).let { if (it in 0..23) it else -1 }
    fun setItemShape(c: Context, k: String, v: Int) = sp(c).edit().putInt("lay_ishape_$k", if (v in 0..23) v else -1).apply()
    /** No background behind one item inside a merged shape: only its icon, text or circle shows (its shape is not drawn). */
    fun itemNoBg(c: Context, k: String): Boolean = if (noCircles(c)) true else sp(c).getBoolean("lay_inobg_$k", false)
    fun setItemNoBg(c: Context, k: String, v: Boolean) = sp(c).edit().putBoolean("lay_inobg_$k", v).apply()
    /** Shift of one item from its normal place, dp: minus = left / up, plus = right / down (0 = its normal place). Works for loose items and inside merged shapes (not in free placement inside a shape: Move places those). */
    fun itemOffX(c: Context, k: String): Int = sp(c).getInt("lay_ioff_${k}_x", 0).coerceIn(-1000, 1000)
    fun itemOffY(c: Context, k: String): Int = sp(c).getInt("lay_ioff_${k}_y", 0).coerceIn(-1000, 1000)
    fun setItemOff(c: Context, k: String, x: Int, y: Int) =
        sp(c).edit().putInt("lay_ioff_${k}_x", x.coerceIn(-1000, 1000)).putInt("lay_ioff_${k}_y", y.coerceIn(-1000, 1000)).apply()

    /** Moves an item one place earlier (dir -1) or later (dir 1) inside its shape. Shape 1 follows the top-row order. */
    fun moveInShape(c: Context, k: String, n: Int, dir: Int) {
        if (n == 1) {
            val o = order(c).toMutableList()
            val i = o.indexOf(k)
            val j = i + dir
            if (i < 0 || j !in o.indices) return
            java.util.Collections.swap(o, i, j)
            setOrder(c, o)
            return
        }
        val list = shapeParts(c, n).toMutableList()
        val i = list.indexOf(k)
        val j = i + dir
        if (i < 0 || j !in list.indices) return
        java.util.Collections.swap(list, i, j)
        if (n == 2) setMergeExtra(c, list) else setShapeParts(c, n, list)
    }

    /** True when every fast-dial circle sits in the second shape. */
    fun fastDialMerged(c: Context): Boolean {
        val now = mergeExtra(c)
        return (0 until DIAL_SLOTS).all { "d$it" in now }
    }
    /** Puts all fast-dial circles into the second shape (or takes them out). The other parts of the shape stay as they are. */
    fun setFastDialMerged(c: Context, on: Boolean) {
        val keys = (0 until DIAL_SLOTS).map { "d$it" }
        val now = mergeExtra(c)
        setMergeExtra(c, if (on) now + keys.filter { it !in now } else now.filter { it !in keys })
    }
    /** True when every shortcut circle that is set sits in the second shape. */
    fun shortcutsMerged(c: Context): Boolean {
        val set = (0 until QUICK_SLOTS).filter { quick(c, it) != null }
        if (set.isEmpty()) return false
        val now = mergeExtra(c)
        return set.all { "q$it" in now }
    }
    fun setShortcutsMerged(c: Context, on: Boolean) {
        val keys = (0 until QUICK_SLOTS).filter { quick(c, it) != null }.map { "q$it" }
        val now = mergeExtra(c)
        setMergeExtra(c, if (on) now + keys.filter { it !in now } else now.filter { it !in keys })
    }

    fun pillFirst(c: Context): Boolean = sp(c).getBoolean("lay_pill_first", false)
    fun setPillFirst(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_pill_first", v).apply()

    /** Where the "Where to?" box sits in the top row: 0 = before the 1st item ... 3 = after the 3rd (3 when it is not in the top row). */
    fun pillPos(c: Context): Int = rows(c)["top"]!!.indexOf("maps").let { if (it < 0) 3 else it }

    fun setPillPos(c: Context, v: Int) {
        val r = rows(c)
        val top = r["top"]!!.filter { it != "maps" }.toMutableList()
        top.add(v.coerceIn(0, top.size), "maps")
        setRows(c, top, r["head"]!!.filter { it != "maps" })
    }

    /** Whether an item is shown: the switch for it in Arrange & resize. */
    fun itemOn(c: Context, key: String): Boolean = when (key) {
        "title", "count", "mic", "note", "clear", "gear", "music" -> showItem(c, "w_$key")
        "bell" -> showItem(c, "w_bell")
        "edit" -> editBtn(c)
        else -> show(c, key)
    }

    fun setItemOn(c: Context, key: String, v: Boolean) = when (key) {
        "title", "count", "mic", "note", "clear", "gear", "music" -> setShowItem(c, "w_$key", v)
        "bell" -> setShowItem(c, "w_bell", v)
        "edit" -> setEditBtn(c, v)
        else -> setShow(c, key, v)
    }

    /** The sections of the widget above the tiles, top to bottom: top = clock/weather/date/Where to?, dial, quick = shortcuts row, head = Inbox row. */
    val BLOCKS = listOf("top", "dial", "quick", "head")
    val ITEM_KEYS = listOf("w_title", "w_note", "w_clear", "w_mic", "w_gear", "w_edit")
    fun blockOrder(c: Context): List<String> {
        val l = (sp(c).getString("lay_blocks", "top,dial,quick,head") ?: "").split(",").filter { it in BLOCKS }.distinct()
        return if (l.size == BLOCKS.size) l else BLOCKS
    }
    fun setBlockOrder(c: Context, l: List<String>) = sp(c).edit().putString("lay_blocks", l.joinToString(",")).apply()

    /** Size of one single item (w_title, w_note, w_clear, w_mic, w_gear) in percent, on top of its section's size. */
    /** "Keep every item of this row the same size": while on, changing the size / width / height of one item sets all items of the row. */
    fun matchRow(c: Context, group: String): Boolean = sp(c).getBoolean("lay_match_$group", false)
    fun setMatchRow(c: Context, group: String, v: Boolean) = sp(c).edit().putBoolean("lay_match_$group", v).apply()
    fun itemScale(c: Context, key: String): Int = sp(c).getInt("lay_iscale_$key", 100).coerceIn(50, 250)
    fun setItemScale(c: Context, key: String, v: Int) = sp(c).edit().putInt("lay_iscale_$key", v.coerceIn(50, 250)).apply()

    /** Extra width / height of one box item in percent (100 = the Size slider alone), on top of its Size. */
    fun itemW(c: Context, key: String): Int = sp(c).getInt("lay_wscale_$key", 100).coerceIn(50, 250)
    fun setItemW(c: Context, key: String, v: Int) = sp(c).edit().putInt("lay_wscale_$key", v.coerceIn(50, 250)).apply()
    fun itemH(c: Context, key: String): Int = sp(c).getInt("lay_hscale_$key", 100).coerceIn(50, 250)
    fun setItemH(c: Context, key: String, v: Int) = sp(c).edit().putInt("lay_hscale_$key", v.coerceIn(50, 250)).apply()

    /** Width of the Where to? box in the normal (rows) layout, in dp. 0 = it fills the rest of its row (as before). */
    fun whereWidth(c: Context): Int = sp(c).getInt("lay_where_w", 0).coerceIn(0, 400)
    fun setWhereWidth(c: Context, v: Int) = sp(c).edit().putInt("lay_where_w", v.coerceIn(0, 400)).apply()

    /** The small pencil on the widget (opens Move / Arrange & resize / Reset). On by default so Reset can always be reached. */
    fun editBtn(c: Context): Boolean = sp(c).getBoolean("lay_editbtn", true)
    fun setEditBtn(c: Context, v: Boolean) { sp(c).edit().putBoolean("lay_editbtn", v).apply(); markTidy(c, v) }

    /** Size of one widget section in percent (100 = as before). */
    fun blockScale(c: Context, key: String): Int = sp(c).getInt("lay_scale_$key", 100).coerceIn(50, 200)
    fun setBlockScale(c: Context, key: String, v: Int) = sp(c).edit().putInt("lay_scale_$key", v.coerceIn(50, 200)).apply()
    fun resetArrange(c: Context) {
        val e = sp(c).edit()
        for (k in listOf("lay_blocks", "lay_order", "lay_pill_pos", "lay_pill_first", "lay_merge", "lay_merge_h", "lay_merge_gap", "lay_merge_shape", "lay_merge_room", "lay_merge_extra", "lay_merge2_h", "lay_merge2_row", "lay_merge2_shape", "lay_merge2_color", "lay_merge2_alpha", "lay_merge2_room", "lay_where_w", "lay_editbtn", "lay_row_top", "lay_row_head")) e.remove(k)
        for (k in sp(c).all.keys) if (k.startsWith("lay_iscale_") || k.startsWith("lay_wscale_") || k.startsWith("lay_hscale_") || k.startsWith("lay_match_")) e.remove(k)
        for (k in BLOCKS) e.remove("lay_scale_$k")
        for (k in sp(c).all.keys) if (k.startsWith("lay_merge") || k == "lay_extra_shapes" || k.startsWith("lay_ishape_") || k.startsWith("lay_ioff_") || k.startsWith("lay_apos_")) e.remove(k)
        e.remove("free_on").remove("free_pos").remove("free_ref_w").remove("free_grid_top")
        e.apply()
    }

    // ---- Free layout: every item of the widget sits at its own place (off until the first item is moved) ----
    /** A place on the widget in dp from its top-left corner; [w] is a width in dp (0 = the item's own width). */
    class FreePos(val x: Float, val y: Float, val w: Float)

    /** Every item that can be placed freely: the 11 items, the merged shapes (up to four), the 5 fast-dial and the 5 shortcut circles. */
    val FREE_KEYS: List<String> = ALL_ITEMS + listOf("merge", "merge2") +
        (0 until DIAL_SLOTS).map { "d$it" } + (0 until QUICK_SLOTS).map { "q$it" } + listOf("merge3", "merge4", "refresh", "updated")

    /**
     * Something was switched ON or added in the free layout: it may now sit on top of other items. Remember that, and
     * when this is called from a screen, open Move for a moment (it fixes the overlaps by itself, then closes).
     */
    fun markTidy(c: Context, shown: Boolean) {
        if (!shown || !freeOn(c)) return
        setTidyPending(c, true)
    }

    /** Set when something was added to the widget (a shortcut circle): Move then fixes overlaps by itself once. */
    fun tidyPending(c: Context): Boolean = sp(c).getBoolean("tidy_pending", false)
    fun setTidyPending(c: Context, v: Boolean) = sp(c).edit().putBoolean("tidy_pending", v).apply()
    fun freeOn(c: Context): Boolean = sp(c).getBoolean("free_on", false)
    fun setFreeOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("free_on", v).apply()

    // The parsed places are remembered while the saved text stays the same (the widget reads them on every redraw)
    private var freeRaw: String? = null
    private var freeParsed: Map<String, FreePos> = emptyMap()

    fun freePos(c: Context): Map<String, FreePos> {
        val raw = sp(c).getString("free_pos", "") ?: ""
        synchronized(this) {
            if (raw != freeRaw) {
                freeParsed = FreeCodec.parse(raw, FREE_KEYS).mapValues { FreePos(it.value.x, it.value.y, it.value.w) }
                freeRaw = raw
            }
            return LinkedHashMap(freeParsed)
        }
    }

    fun setFreePos(c: Context, m: Map<String, FreePos>) {
        val s = FreeCodec.encode(m.mapValues { FreeCodec.Spot(it.value.x, it.value.y, it.value.w) }, FREE_KEYS)
        sp(c).edit().putString("free_pos", s).apply()
    }

    /** Width of the widget (dp) the saved places were made for, 0 = unknown. Places are stretched when the widget is resized. */
    fun freeRefW(c: Context): Float = sp(c).getFloat("free_ref_w", 0f)

    /** The real width of the widget on the home screen, in dp (the launcher reports less than it really is). 0 = not known yet. */
    fun widgetRealW(c: Context): Float = sp(c).getFloat("widget_real_w", 0f)
    fun setWidgetRealW(c: Context, v: Float) = sp(c).edit().putFloat("widget_real_w", v.coerceAtLeast(0f)).apply()
    fun setFreeRefW(c: Context, v: Float) {
        if (v > 0f) sp(c).edit().putFloat("free_ref_w", v).apply() else sp(c).edit().remove("free_ref_w").apply()
    }
    fun freeScaleFor(c: Context, curW: Float): Float {
        val ref = freeRefW(c)
        return if (ref <= 0f || curW <= 0f) 1f else (curW / ref).coerceIn(0.5f, 2f)
    }

    /** Where the message tiles start, in dp from the top of the widget. */
    fun freeGridTop(c: Context): Float = sp(c).getFloat("free_grid_top", 120f).coerceAtLeast(0f)
    fun setFreeGridTop(c: Context, v: Float) = sp(c).edit().putFloat("free_grid_top", v.coerceAtLeast(0f)).apply()

    /** Real height (dp) of every item, as Move measures it: "key:h;key:h". The widget uses it to start the messages right under the last visible item. */
    fun freeHeights(c: Context): Map<String, Float> {
        val raw = sp(c).getString("free_heights", "") ?: ""
        val out = HashMap<String, Float>()
        for (part in raw.split(';')) {
            val i = part.indexOf(':')
            if (i <= 0) continue
            val h = part.substring(i + 1).toFloatOrNull() ?: continue
            out[part.substring(0, i)] = h
        }
        return out
    }
    fun setFreeHeights(c: Context, m: Map<String, Float>) {
        val s = m.entries.joinToString(";") { it.key + ":" + Math.round(it.value * 10f) / 10f }
        if (s != (sp(c).getString("free_heights", "") ?: "")) sp(c).edit().putString("free_heights", s).apply()
    }
    /** The space (dp) you chose between the last item on show and the first message tile: set by dragging the "Messages start here" bar. Default 10. */
    fun freeGridGap(c: Context): Float = sp(c).getFloat("free_grid_gap", 10f).coerceIn(0f, 300f)
    fun setFreeGridGap(c: Context, v: Float) = sp(c).edit().putFloat("free_grid_gap", v.coerceIn(0f, 300f)).apply()
    /** The message tiles start right under the last item that is on show (on by default), instead of at the saved "Messages start here" line when that is lower. */
    fun messagesAuto(c: Context): Boolean = sp(c).getBoolean("free_messages_auto", true)
    fun setMessagesAuto(c: Context, v: Boolean) = sp(c).edit().putBoolean("free_messages_auto", v).apply()

    /** While moving, items snap to a 4dp grid (on by default: lines things up). */
    /** Gap (dp) used by "Tidy up: pack items closer", and whether a packed row is centred in the widget. */
    fun freeGap(c: Context): Int = sp(c).getInt("free_gap", 12).coerceIn(0, 40)
    fun setFreeGap(c: Context, v: Int) = sp(c).edit().putInt("free_gap", v).apply()
    fun freePackCenter(c: Context): Boolean = sp(c).getBoolean("free_pack_center", false)
    fun setFreePackCenter(c: Context, v: Boolean) = sp(c).edit().putBoolean("free_pack_center", v).apply()

    /** Space (dp) below each block of the widget in the rows layout: top row, fast dial, shortcuts row, Inbox row. 6 = as designed. */
    fun rowGap(c: Context): Int = sp(c).getInt("lay_row_gap", 6).coerceIn(0, 30)
    fun setRowGap(c: Context, v: Int) = sp(c).edit().putInt("lay_row_gap", v).apply()

    // ---- Message filters and limits
    /** Messages containing any of these words (comma separated) are hidden from the widget and the panel. */
    fun muteWords(c: Context): String = sp(c).getString("flt_words", "") ?: ""
    fun setMuteWords(c: Context, v: String) = sp(c).edit().putString("flt_words", v.trim()).apply()
    /** Messages from these names (comma separated) are always listed first. */
    fun vipNames(c: Context): String = sp(c).getString("flt_vip", "") ?: ""
    fun setVipNames(c: Context, v: String) = sp(c).edit().putString("flt_vip", v.trim()).apply()
    /** Messages older than this many hours are hidden; 0 = never. */
    fun maxAgeHours(c: Context): Int = sp(c).getInt("flt_age", 0).coerceIn(0, 720)
    fun setMaxAgeHours(c: Context, v: Int) = sp(c).edit().putInt("flt_age", v).apply()
    /** Most tiles drawn on the widget (fewer = lighter and faster); 0 = all. */
    fun maxTiles(c: Context): Int = sp(c).getInt("flt_max", 0).coerceIn(0, 100)
    fun setMaxTiles(c: Context, v: Int) = sp(c).edit().putInt("flt_max", v).apply()

    // ---- Mute one chat (not the whole app); the key is "package|chat title" (see Feed.chatKey)
    fun mutedChats(c: Context): Set<String> = HashSet(sp(c).getStringSet("chat_muted", emptySet()) ?: emptySet())
    fun setChatMuted(c: Context, key: String, on: Boolean) {
        val s = HashSet(mutedChats(c))
        if (on) s.add(key) else s.remove(key)
        sp(c).edit().putStringSet("chat_muted", s).apply()
    }

    // ---- Reply templates: one per line, shown as quick buttons above the reply box
    private const val DEFAULT_TEMPLATES = "On my way\nThanks\nOK\nI'll call you later"
    fun replyTemplatesRaw(c: Context): String = sp(c).getString("reply_tpl", DEFAULT_TEMPLATES) ?: DEFAULT_TEMPLATES
    fun setReplyTemplates(c: Context, v: String) = sp(c).edit().putString("reply_tpl", v.trim()).apply()
    fun replyTemplates(c: Context): List<String> =
        replyTemplatesRaw(c).split("\n").map { it.trim() }.filter { it.isNotEmpty() }.take(12)

    // ---- Snooze one chat: key -> time (ms) when it comes back
    fun chatSnoozeMap(c: Context): Map<String, Long> {
        val raw = sp(c).getString("chat_snz", "") ?: ""
        if (raw.isEmpty()) return emptyMap()
        return try {
            val o = org.json.JSONObject(raw)
            val now = System.currentTimeMillis()
            val m = HashMap<String, Long>()
            for (k in o.keys()) {
                val t = o.getLong(k)
                if (t > now) m[k] = t
            }
            m
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** until = 0 wakes the chat again. */
    fun setChatSnooze(c: Context, key: String, until: Long) {
        val m = HashMap(chatSnoozeMap(c))
        if (until <= 0L) m.remove(key) else m[key] = until
        while (m.size > 60) {
            val oldest = m.minByOrNull { it.value }?.key ?: break
            m.remove(oldest)
        }
        val o = org.json.JSONObject()
        for ((k, v) in m) o.put(k, v)
        sp(c).edit().putString("chat_snz", o.toString()).apply()
    }

    /** Settings: opening a section closes the others. */
    /** Simple view: Settings lists the common sections only (the rest is under Advanced, or found with the search box). */
    fun simpleSettings(c: Context): Boolean = sp(c).getBoolean("ui_simple", false)
    fun setSimpleSettings(c: Context, v: Boolean) = sp(c).edit().putBoolean("ui_simple", v).apply()
    /** The short "make the panel yours" tour was shown once. */
    fun tourSeen(c: Context): Boolean = sp(c).getBoolean("ui_tour_seen", false)
    fun setTourSeen(c: Context, v: Boolean) = sp(c).edit().putBoolean("ui_tour_seen", v).apply()
    fun oneSection(c: Context): Boolean = sp(c).getBoolean("ui_one_section", false)
    fun setOneSection(c: Context, v: Boolean) = sp(c).edit().putBoolean("ui_one_section", v).apply()

    /** One step of undo for Move: the places before the last drag or tidy-up. */
    fun saveFreePrev(c: Context) {
        val p = sp(c)
        p.edit().putBoolean("free_prev_has", true).putBoolean("free_prev_on", p.getBoolean("free_on", false))
            .putString("free_prev_pos", p.getString("free_pos", "") ?: "").putFloat("free_prev_ref", p.getFloat("free_ref_w", 0f)).apply()
    }
    fun hasFreePrev(c: Context): Boolean = sp(c).getBoolean("free_prev_has", false)
    fun undoFree(c: Context) {
        val p = sp(c)
        if (!p.getBoolean("free_prev_has", false)) return
        val e = p.edit().putBoolean("free_on", p.getBoolean("free_prev_on", false)).putString("free_pos", p.getString("free_prev_pos", "") ?: "")
        val ref = p.getFloat("free_prev_ref", 0f)
        if (ref > 0f) e.putFloat("free_ref_w", ref) else e.remove("free_ref_w")
        e.remove("free_prev_has").apply()
    }

    fun freeSnap(c: Context): Boolean = sp(c).getBoolean("free_snap", true)
    fun setFreeSnap(c: Context, v: Boolean) = sp(c).edit().putBoolean("free_snap", v).apply()

    /** Auto-fix: after every move, items that now overlap are separated and the Messages line stays below them (on by default). */
    fun freeAuto(c: Context): Boolean = sp(c).getBoolean("free_auto_fix", true)
    fun setFreeAuto(c: Context, v: Boolean) = sp(c).edit().putBoolean("free_auto_fix", v).apply()

    /** Width of the Where to? box in the free layout, in dp (0 = as it was). */
    fun setFreeWidth(c: Context, key: String, w: Float) {
        val m = freePos(c).toMutableMap()
        val p = m[key] ?: return
        m[key] = FreePos(p.x, p.y, w)
        setFreePos(c, m)
    }

    /** Back to the rows layout (the places are forgotten). */
    fun resetFree(c: Context) {
        sp(c).edit().remove("free_on").remove("free_pos").remove("free_ref_w").remove("free_grid_top").apply()
    }

    // ---- "Where to?" ----
    fun travelMode(c: Context): String = sp(c).getString("dest_mode", "driving") ?: "driving"
    fun setTravelMode(c: Context, v: String) = sp(c).edit().putString("dest_mode", v).apply()

    fun fav(c: Context, key: String): String = sp(c).getString("dest_fav_$key", "") ?: ""
    fun setFav(c: Context, key: String, v: String) = sp(c).edit().putString("dest_fav_$key", v.trim()).apply()

    fun recents(c: Context): List<String> =
        (sp(c).getString("dest_recent", "") ?: "").split("\n").filter { it.isNotBlank() }

    fun addRecent(c: Context, q: String) {
        val l = listOf(q) + recents(c).filter { !it.equals(q, ignoreCase = true) }
        sp(c).edit().putString("dest_recent", l.take(10).joinToString("\n")).apply()
    }

    fun clearRecents(c: Context) = sp(c).edit().remove("dest_recent").apply()

    fun rememberPlaces(c: Context): Boolean = sp(c).getBoolean("dest_remember", true)
    fun setRememberPlaces(c: Context, v: Boolean) = sp(c).edit().putBoolean("dest_remember", v).apply()

    fun suggestions(c: Context): Boolean = sp(c).getBoolean("dest_suggest", true)
    fun setSuggestions(c: Context, v: Boolean) = sp(c).edit().putBoolean("dest_suggest", v).apply()

    fun voiceButton(c: Context): Boolean = sp(c).getBoolean("dest_voice", true)
    fun setVoiceButton(c: Context, v: Boolean) = sp(c).edit().putBoolean("dest_voice", v).apply()

    fun navNow(c: Context): Boolean = sp(c).getBoolean("dest_nav_now", true)
    fun setNavNow(c: Context, v: Boolean) = sp(c).edit().putBoolean("dest_nav_now", v).apply()

    fun autoLocation(c: Context): Boolean = sp(c).getBoolean("dest_auto_loc", true)
    fun setAutoLocation(c: Context, v: Boolean) = sp(c).edit().putBoolean("dest_auto_loc", v).apply()

    // Also switch Location off after a navigation started from "Where to?" when Location was already on before
    fun locOffAlways(c: Context): Boolean = sp(c).getBoolean("loc_off_always", true)
    fun setLocOffAlways(c: Context, v: Boolean) = sp(c).edit().putBoolean("loc_off_always", v).apply()

    // Closing the Google Maps pop-up (picture-in-picture window) also ends the navigation (needs the Accessibility helper)
    fun exitOnPopupClose(c: Context): Boolean = sp(c).getBoolean("nav_exit_popup", true)
    fun setExitOnPopupClose(c: Context, v: Boolean) = sp(c).edit().putBoolean("nav_exit_popup", v).apply()

    // "Where to?" opens the Google Maps search screen directly (the Accessibility helper taps Maps' search bar)
    fun mapsSearchDirect(c: Context): Boolean = sp(c).getBoolean("dest_maps_direct", false)
    fun setMapsSearchDirect(c: Context, v: Boolean) = sp(c).edit().putBoolean("dest_maps_direct", v).apply()

    // Location that Notif Tiles switched on by itself for navigation, so it can switch it off again afterwards
    fun autoLocationOff(c: Context): Boolean = sp(c).getBoolean("loc_auto_off", true)
    fun setAutoLocationOff(c: Context, v: Boolean) = sp(c).edit().putBoolean("loc_auto_off", v).apply()
    fun locOwned(c: Context): Boolean = sp(c).getBoolean("loc_owned", false)
    fun locSince(c: Context): Long = sp(c).getLong("loc_since", 0L)
    fun locSeen(c: Context): Boolean = sp(c).getBoolean("loc_seen", false)
    fun setLocSeen(c: Context, v: Boolean) = sp(c).edit().putBoolean("loc_seen", v).apply()
    fun setLocOwned(c: Context, on: Boolean) = sp(c).edit()
        .putBoolean("loc_owned", on)
        .putLong("loc_since", if (on) System.currentTimeMillis() else 0L)
        .putBoolean("loc_seen", false)
        .apply()

    // ---- Borders (0 thickness = none; colour 0 = automatic) ----
    fun borderWidth(c: Context): Int = sp(c).getInt("look_bw", 0)
    fun setBorderWidth(c: Context, v: Int) = sp(c).edit().putInt("look_bw", v).apply()
    fun borderColor(c: Context): Int = sp(c).getInt("look_bc", 0)
    fun setBorderColor(c: Context, v: Int) = sp(c).edit().putInt("look_bc", v).apply()
    fun borderPanel(c: Context): Boolean = sp(c).getBoolean("look_bpanel", true)
    fun setBorderPanel(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_bpanel", v).apply()
    fun borderTiles(c: Context): Boolean = sp(c).getBoolean("look_btiles", true)
    fun setBorderTiles(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_btiles", v).apply()
    // Own thickness + colour for each border ("panel", "tiles", "widget"); until one is set it follows the shared values above.
    fun borderWidthOf(c: Context, kind: String): Int =
        sp(c).getInt("look_bw_$kind", -1).let { if (it >= 0) it else borderWidth(c) }
    fun setBorderWidthOf(c: Context, kind: String, v: Int) = sp(c).edit().putInt("look_bw_$kind", v).apply()
    fun borderColorOf(c: Context, kind: String): Int =
        if (sp(c).contains("look_bc_$kind")) sp(c).getInt("look_bc_$kind", 0) else borderColor(c)
    fun setBorderColorOf(c: Context, kind: String, v: Int) = sp(c).edit().putInt("look_bc_$kind", v).apply()
    fun clearBorderParts(c: Context) {
        val e = sp(c).edit()
        for (k in listOf("panel", "tiles", "widget")) e.remove("look_bw_$k").remove("look_bc_$k")
        e.apply()
    }
    fun borderWidget(c: Context): Boolean = sp(c).getBoolean("look_bwidget", false)
    fun setBorderWidget(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_bwidget", v).apply()

    // ---- Panel text sizes per part (percent, on top of the overall text size) ----
    val PANEL_GROUPS = listOf(
        "head" to "Header title (Inbox, Back)",
        "hdr" to "+ Note button",
        "clear" to "Clear all button",
        "gear" to "Settings icon",
        "title" to "Message titles",
        "text" to "Message text and notes",
        "small" to "Small labels (app name, counts)",
        "buttons" to "Buttons and reply box"
    )
    // Separate text colour per part (0 = automatic / the overall text colour)
    val WIDGET_PARTS = listOf(
        "title" to "Widget: Inbox title",
        "mic" to "Widget: mic icon",
        "music" to "Widget: music tile",
        "note" to "Widget: + Note",
        "clear" to "Widget: Clear all",
        "gear" to "Widget: settings icon",
        "refresh" to "Widget: refresh icon",
        "count" to "Widget: message count number",
        "bell" to "Widget: reminder bell (while reminders wait)",
        "edit" to "Widget: pencil (arrange) button",
        "clock" to "Widget: clock",
        "weather" to "Widget: weather",
        "date" to "Widget: date",
        "merge" to "Widget: merged shape (clock + weather + date together)",
        "where" to "Widget: Where to?",
        "empty" to "Widget: Nothing new text",
        "updated" to "Widget: Updated line (weather)",
        "dialletter" to "Widget: fast-dial letters (inside circles)",
        "dialnames" to "Widget: fast-dial names (under circles)",
        "quicknames" to "Widget: shortcut names (under shortcut circles)",
        "tapp" to "Widget tiles: app name",
        "ttitle" to "Widget tiles: message title",
        "ttext" to "Widget tiles: message text",
        "pages" to "Widget: page buttons"
    )
    // Text size per part of the widget (percent, 100 = as designed)
    val WIDGET_SIZE_PARTS = listOf(
        "title" to "Inbox title",
        "note" to "+ Note",
        "clear" to "Clear all / Read all",
        "clock" to "Clock",
        "weather" to "Weather",
        "date" to "Date",
        "merge" to "Merged shape (clock, weather, date together)",
        "where" to "Where to? text",
        "empty" to "Nothing new text",
        "dialletter" to "Fast-dial letters (inside circles)",
        "dialnames" to "Names under fast-dial circles",
        "quickletter" to "Shortcut letters (inside circles)",
        "quicknames" to "Names under shortcut circles",
        "tapp" to "Tiles: app name",
        "ttitle" to "Tiles: message title",
        "ttext" to "Tiles: message text",
        "pages" to "Page buttons"
    )
    fun partSize(c: Context, k: String): Int = sp(c).getInt("look_ps_$k", 100).coerceIn(50, 300)
    fun setPartSize(c: Context, k: String, v: Int) = sp(c).edit().putInt("look_ps_$k", v).apply()
    // Wording of the widget's empty message and of the weather "Updated" line (blank = original wording)
    const val EMPTY_DEFAULT = "Nothing new from your apps"
    const val UPDATED_DEFAULT = "Updated"
    fun emptyText(c: Context): String = (sp(c).getString("look_empty_text", "") ?: "").ifBlank { EMPTY_DEFAULT }
    fun setEmptyText(c: Context, v: String) = sp(c).edit().putString("look_empty_text", v.trim()).apply()
    // Show or hide the widget's "Nothing new" message (the refresh button stays)
    fun showEmptyText(c: Context): Boolean = sp(c).getBoolean("look_empty_show", true)
    fun setShowEmptyText(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_empty_show", v).apply()
    fun updatedLabel(c: Context): String = (sp(c).getString("look_updated_text", "") ?: "").ifBlank { UPDATED_DEFAULT }
    fun setUpdatedLabel(c: Context, v: String) = sp(c).edit().putString("look_updated_text", v.trim()).apply()
    /** Size of the weather "Updated" line, percent (100 = as designed). */
    fun updSize(c: Context): Int = sp(c).getInt("look_upd_size", 100).coerceIn(50, 250)
    fun setUpdSize(c: Context, v: Int) = sp(c).edit().putInt("look_upd_size", v).apply()
    fun partColor(c: Context, k: String): Int = sp(c).getInt("look_pc_$k", 0)
    /** alpha197: space between the message count and the reminder bell, in dp. */
    fun bellGap(c: Context): Int = sp(c).getInt("bell_gap", 2).coerceIn(0, 20)
    fun setBellGap(c: Context, v: Int) = sp(c).edit().putInt("bell_gap", v.coerceIn(0, 20)).apply()

    fun setPartColor(c: Context, k: String, v: Int) = sp(c).edit().putInt("look_pc_$k", v).apply()
    fun grpColor(c: Context, g: String): Int = sp(c).getInt("look_gc_$g", 0)
    fun setGrpColor(c: Context, g: String, v: Int) = sp(c).edit().putInt("look_gc_$g", v).apply()
    fun grpSize(c: Context, g: String): Int = sp(c).getInt("look_grp_$g", 100)
    fun setGrpSize(c: Context, g: String, v: Int) = sp(c).edit().putInt("look_grp_$g", v).apply()

    // ---- Fast dial: ask before calling ----
    fun dialAsk(c: Context): Boolean = sp(c).getBoolean("dial_ask", false)
    fun setDialAsk(c: Context, v: Boolean) = sp(c).edit().putBoolean("dial_ask", v).apply()

    // ---- Fonts ----
    fun fontFamily(c: Context): String = sp(c).getString("look_font", "sans-serif") ?: "sans-serif"
    fun setFontFamily(c: Context, v: String) = sp(c).edit().putString("look_font", v).apply()
    /** 0 = as designed, 1 = all bold, 2 = no bold */
    fun boldMode(c: Context): Int = sp(c).getInt("look_bold", 0)
    fun setBoldMode(c: Context, v: Int) = sp(c).edit().putInt("look_bold", v).apply()
    fun italic(c: Context): Boolean = sp(c).getBoolean("look_italic", false)
    fun setItalic(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_italic", v).apply()
    fun fontScale(c: Context): Int = sp(c).getInt("look_fscale", 100)
    fun setFontScale(c: Context, v: Int) = sp(c).edit().putInt("look_fscale", v).apply()

    // ---- Text colour, shapes, sizes (0 = automatic) ----
    fun textColor(c: Context): Int = sp(c).getInt("look_text", 0)
    fun setTextColor(c: Context, v: Int) = sp(c).edit().putInt("look_text", v).apply()
    /** Auto text colour: light or dark text chosen from what is behind it (widget colour + wallpaper). On unless switched off. */
    fun textAuto(c: Context): Boolean = sp(c).getBoolean("look_text_auto", true)
    fun setTextAuto(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_text_auto", v).apply()
    /** Auto text colour mode: 0 = by the wallpaper (worst spot), 1 = always light, 2 = always dark. */
    /** Dark plate behind the merged shapes while Auto is unsure (off by default: the text is light anyway, the plate only guards a light wallpaper). */
    fun autoPlate(c: Context): Boolean = sp(c).getBoolean("look_auto_plate", false)
    fun setAutoPlate(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_auto_plate", v).apply()
    fun textAutoMode(c: Context): Int = sp(c).getInt("look_text_auto_mode", 0)
    fun setTextAutoMode(c: Context, v: Int) = sp(c).edit().putInt("look_text_auto_mode", v).apply()
    fun textAutoSig(c: Context): String = sp(c).getString("look_wp_sig_auto", "") ?: ""
    fun setTextAutoSig(c: Context, v: String) = sp(c).edit().putString("look_wp_sig_auto", v).apply()
    /** The text colour the widget really uses: the automatic one while Auto is on, else the picked one (0 = theme default). */
    fun textColorEff(c: Context): Int = if (textAuto(c)) WallpaperTheme.autoInk(c) else textColor(c)
    fun circleColor(c: Context): Int = if (noCircles(c)) DIAL_NO_CIRCLE else sp(c).getInt("look_circle", 0)
    fun setCircleColor(c: Context, v: Int) = sp(c).edit().putInt("look_circle", v).apply()
    // Each fast-dial circle can have its own background and text colour (0 = automatic)
    /** A circle colour that cannot be seen (alpha 1 of 255): the fast-dial circle is gone but its letter stays. */
    const val DIAL_NO_CIRCLE = 0x01000000
    fun noCircles(c: Context): Boolean = sp(c).getBoolean("look_nocircles", false)
    /** The saved circle colour, whether or not circles are switched off (the flower has its own switch). */
    fun storedCircle(c: Context): Int = sp(c).getInt("look_circle", 0)
    fun musicGapAbove(c: Context): Float = sp(c).getFloat("look_musicgap", -6f)
    fun setMusicGapAbove(c: Context, v: Float) = sp(c).edit().putFloat("look_musicgap", v).apply()
    /** Space (dp) between the lowest item above the music tile and the tile. Smart layouts > Space above music tile. */
    fun musicSpaceAbove(c: Context): Float = sp(c).getFloat("look_music_above", 0f)
    fun setMusicSpaceAbove(c: Context, v: Float) = sp(c).edit().putFloat("look_music_above", v).apply()
    /** Space (dp) between the music tile and the messages under it. Smart layouts > Space below music tile. */
    fun musicSpaceBelow(c: Context): Float = sp(c).getFloat("look_music_below", 6f)
    fun setMusicSpaceBelow(c: Context, v: Float) = sp(c).edit().putFloat("look_music_below", v).apply()
    fun cardBg(c: Context): Int = sp(c).getInt("look_cardbg", 0)
    fun cardInk(c: Context): Int = sp(c).getInt("look_cardink", 0)
    fun setCards(c: Context, bg: Int, ink: Int) = sp(c).edit().putInt("look_cardbg", bg).putInt("look_cardink", ink).apply()
    fun setNoCircles(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_nocircles", v).apply()
    fun dialCircleOf(c: Context, i: Int): Int = if (noCircles(c)) DIAL_NO_CIRCLE else sp(c).getInt("look_dialc_$i", 0)
    fun setDialCircleOf(c: Context, i: Int, v: Int) = sp(c).edit().putInt("look_dialc_$i", v).apply()
    fun dialTextOf(c: Context, i: Int): Int = sp(c).getInt("look_dialt_$i", 0)
    fun setDialTextOf(c: Context, i: Int, v: Int) = sp(c).edit().putInt("look_dialt_$i", v).apply()
    fun dialCircle(c: Context): Int = if (noCircles(c)) DIAL_NO_CIRCLE else sp(c).getInt("look_dialcircle", 0)
    fun setDialCircle(c: Context, v: Int) = sp(c).edit().putInt("look_dialcircle", v).apply()
    fun squareShape(c: Context): Boolean = sp(c).getBoolean("look_square", false)
    // Shape of the clock / weather / date / fast-dial shapes: index into Look.SHAPES (old Round / Rounded square choice is kept)
    fun shape(c: Context): Int {
        val s = sp(c)
        return if (s.contains("look_shape")) s.getInt("look_shape", 0).coerceIn(0, Look.SHAPES.size - 1)
        else if (squareShape(c)) 1 else 0
    }
    fun setShape(c: Context, v: Int) = sp(c).edit().putInt("look_shape", v).putBoolean("look_square", v == 1).apply()
    // Colour of the icons and the Clear all button (mic, settings, refresh), set by the themes (0 = automatic)
    fun iconColor(c: Context): Int = sp(c).getInt("look_icon", 0)
    fun setIconColor(c: Context, v: Int) = sp(c).edit().putInt("look_icon", v).apply()
    fun setSquareShape(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_square", v).apply()
    fun gearSize(c: Context): Int = sp(c).getInt("look_szgear", 22)
    fun setGearSize(c: Context, v: Int) = sp(c).edit().putInt("look_szgear", v).apply()
    fun micSize(c: Context): Int = sp(c).getInt("look_szmic", 22)
    fun setMicSize(c: Context, v: Int) = sp(c).edit().putInt("look_szmic", v).apply()
    fun refreshShow(c: Context): Boolean = sp(c).getBoolean("look_refresh", true)
    fun setRefreshShow(c: Context, v: Boolean) { sp(c).edit().putBoolean("look_refresh", v).apply(); markTidy(c, v) }
    fun refreshSize(c: Context): Int = sp(c).getInt("look_szrefresh", 16)
    fun setRefreshSize(c: Context, v: Int) = sp(c).edit().putInt("look_szrefresh", v).apply()
    fun topSize(c: Context): Int = sp(c).getInt("look_sztop", 50)
    fun setTopSize(c: Context, v: Int) = sp(c).edit().putInt("look_sztop", v).apply()
    /** Last size (dp) chosen with "Same size for icons". */
    fun sameIconDp(c: Context): Int = sp(c).getInt("look_same_icon", 24)

    /**
     * One size for the small icons (mic, gear, + Note, edit pencil, refresh and the shortcut icons such as the picture and the flask):
     * every one of them ends up [dp] wide on the home screen. Their per-item size changes are set to 100 % so nothing multiplies it again.
     * Text parts, fast-dial circles and the music tile keep their own sizes.
     */
    private fun sameIconKeys(): List<String> =
        listOf("look_szgear", "look_szmic", "look_szrefresh") +
            listOf("w_mic", "w_gear", "w_note", "w_edit", "w_refresh").map { "lay_iscale_$it" } +
            (0 until QUICK_SLOTS).map { "lay_iscale_q$it" }

    /** Keeps the sizes from before the first use of "Same size for icons", so they can be put back. */
    private fun sameIconBackup(c: Context) {
        val s = sp(c)
        if (s.contains("look_same_icon_bak")) return
        val parts = sameIconKeys().map { k -> if (s.contains(k)) k + "=" + s.getInt(k, 0) else "$k=-" }
        s.edit().putString("look_same_icon_bak", parts.joinToString(";")).apply()
    }

    fun sameIconCanUndo(c: Context): Boolean = sp(c).contains("look_same_icon_bak")

    /** Puts the icon sizes back as they were before "Same size for icons". False when nothing was kept. */
    fun sameIconUndo(c: Context): Boolean {
        val s = sp(c)
        val b = s.getString("look_same_icon_bak", null) ?: return false
        val e = s.edit()
        for (part in b.split(";")) {
            val i = part.indexOf('=')
            if (i < 0) continue
            val k = part.substring(0, i)
            val v = part.substring(i + 1)
            if (v == "-") e.remove(k) else v.toIntOrNull()?.let { e.putInt(k, it) }
        }
        e.remove("look_same_icon_bak").remove("look_same_icon")
        e.apply()
        return true
    }

    fun sameIconSize(c: Context, dp: Int) {
        sameIconBackup(c)
        val v = dp.coerceIn(12, 40)
        val head = blockScale(c, "head") / 100f
        val baseHead = Math.round(v / head).coerceIn(8, 80)
        val e = sp(c).edit()
        e.putInt("look_same_icon", v)
        e.putInt("look_szgear", baseHead).putInt("look_szmic", baseHead)
        e.putInt("look_szrefresh", v)
        for (k in listOf("w_mic", "w_gear", "w_note", "w_edit", "w_refresh")) e.putInt("lay_iscale_$k", 100)
        // Shortcut icons: dial size x shortcuts block x 0.62 x own scale
        val per = dialSize(c) * (blockScale(c, "quick") / 100f) * 0.62f
        val q = if (per > 0f) Math.round(v / per * 100f).coerceIn(50, 250) else 100
        for (i in 0 until QUICK_SLOTS) e.putInt("lay_iscale_q$i", q)
        e.apply()
    }

    fun dialSize(c: Context): Int = sp(c).getInt("look_szdial", 42)
    fun setDialSize(c: Context, v: Int) = sp(c).edit().putInt("look_szdial", v).apply()

    // ---- Fast-dial strip background colour + images (kind: widget, dial, panel) ----
    fun dialBg(c: Context): Int = sp(c).getInt("look_dialbg", 0)
    fun setDialBg(c: Context, v: Int) = sp(c).edit().putInt("look_dialbg", v).apply()
    fun dialBgAlpha(c: Context): Int = sp(c).getInt("look_dialalpha", 70)
    fun setDialBgAlpha(c: Context, v: Int) = sp(c).edit().putInt("look_dialalpha", v).apply()
    fun imgAlpha(c: Context, kind: String): Int = sp(c).getInt("look_imgalpha_$kind", 100)
    fun setImgAlpha(c: Context, kind: String, v: Int) = sp(c).edit().putInt("look_imgalpha_$kind", v).apply()

    // ---- Time stamp in front of each message line: 0 = smart (time today, Yesterday, date), 1 = date + time, 2 = time only, 3 = none
    fun stampStyle(c: Context): Int = sp(c).getInt("msg_stamp", 0).coerceIn(0, 3)
    fun setStampStyle(c: Context, v: Int) = sp(c).edit().putInt("msg_stamp", v).apply()

    // ---- Layout extras ----
    /** The "+ Add" circle: empty fast-dial circles and the shortcuts row's Add circle can be hidden (add contacts and shortcuts from Settings instead). */
    fun dialAdd(c: Context): Boolean = sp(c).getBoolean("lay_dial_add", true)
    fun setDialAdd(c: Context, v: Boolean) { sp(c).edit().putBoolean("lay_dial_add", v).apply(); markTidy(c, v) }
    fun quickAdd(c: Context): Boolean = sp(c).getBoolean("lay_quick_add", true)
    /** Pinned pictures sit inside the circle/shape like app icons (true), or fill the whole shape (false). */
    fun picInside(c: Context): Boolean = sp(c).getBoolean("lay_pic_inside", true)
    fun setPicInside(c: Context, v: Boolean) { sp(c).edit().putBoolean("lay_pic_inside", v).apply() }
    /** After a shortcut is chosen in the free layout, hide the + circle so no new item appears and crowds the row. */
    fun keepPlusHidden(c: Context): Boolean = sp(c).getBoolean("keep_plus_hidden", true)
    fun setKeepPlusHidden(c: Context, v: Boolean) = sp(c).edit().putBoolean("keep_plus_hidden", v).apply()
    fun setQuickAdd(c: Context, v: Boolean) { sp(c).edit().putBoolean("lay_quick_add", v).apply(); markTidy(c, v) }

    fun dialNames(c: Context): Boolean = sp(c).getBoolean("lay_dialnames", true)
    fun setDialNames(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_dialnames", v).apply()
    /** 0 = follow phone, 1 = 12-hour, 2 = 24-hour */
    fun clockFmt(c: Context): Int = sp(c).getInt("lay_clockfmt", 0)
    fun setClockFmt(c: Context, v: Int) = sp(c).edit().putInt("lay_clockfmt", v).apply()
    val DATE_FORMATS = listOf(
        "EEE\nd MMM" to "Sat / 21 Nov",
        "d MMM" to "21 Nov",
        "EEE d" to "Sat 21",
        "d/M" to "21/11",
        "M/d" to "11/21",
        "EEEE" to "Saturday"
    )
    fun dateFmt(c: Context): Int = sp(c).getInt("lay_datefmt", 0).coerceIn(0, DATE_FORMATS.size - 1)
    fun setDateFmt(c: Context, v: Int) = sp(c).edit().putInt("lay_datefmt", v).apply()

    // ---- Counts: what counts as "handled" (read or replied) ----
    fun countRead(c: Context): Boolean = sp(c).getBoolean("cnt_read", true)
    fun setCountRead(c: Context, v: Boolean) = sp(c).edit().putBoolean("cnt_read", v).apply()
    /** Just opening a message card and closing it again counts as read (off = it stays until you act on it). */
    fun countLeave(c: Context): Boolean = sp(c).getBoolean("cnt_leave", false)
    fun setCountLeave(c: Context, v: Boolean) = sp(c).edit().putBoolean("cnt_leave", v).apply()
    fun countReply(c: Context): Boolean = sp(c).getBoolean("cnt_reply", true)
    fun setCountReply(c: Context, v: Boolean) = sp(c).edit().putBoolean("cnt_reply", v).apply()

    /** Also remove the notification from the phone's notification shade once it is handled here. */
    fun dismissHandled(c: Context): Boolean = sp(c).getBoolean("cnt_dismiss", true)
    fun setDismissHandled(c: Context, v: Boolean) = sp(c).edit().putBoolean("cnt_dismiss", v).apply()

    /** notification key -> time up to which it no longer counts (a newer post counts again). */
    fun handledMap(c: Context): Map<String, Long> {
        val raw = sp(c).getString("handled", "") ?: ""
        if (raw.isEmpty()) return emptyMap()
        return try {
            val o = org.json.JSONObject(raw)
            val m = HashMap<String, Long>()
            for (k in o.keys()) m[k] = o.getLong(k)
            m
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun markHandled(c: Context, key: String, until: Long) {
        val m = HashMap(handledMap(c))
        m[key] = maxOf(until, m[key] ?: 0L)
        while (m.size > 60) {
            val oldest = m.minByOrNull { it.value }?.key ?: break
            m.remove(oldest)
        }
        val o = org.json.JSONObject()
        for ((k, v) in m) o.put(k, v)
        sp(c).edit().putString("handled", o.toString()).apply()
    }

    // ---- Dynamic header: a part that shows only while there are messages (the count badge already does) ----
    val HIDE_EMPTY_PARTS: List<Pair<String, String>> = listOf(
        "title" to "Inbox title",
        "mic" to "Mic icon",
        "note" to "+ Note",
        "clear" to "Clear all / Read all"
    )
    fun hideWhenEmpty(c: Context, k: String): Boolean = sp(c).getBoolean("hide_empty_$k", false)
    fun setHideWhenEmpty(c: Context, k: String, v: Boolean) = sp(c).edit().putBoolean("hide_empty_$k", v).apply()

    // ---- Buttons under a message: order, hidden ones, and use counts ----
    val CARD_BTNS: List<Pair<String, String>> = listOf(
        "app" to "The app's own buttons (View, Notifications, ...)",
        "read" to "Mark as read (own button, for apps without one)",
        "snooze" to "Snooze",
        "mute" to "Mute chat",
        "open" to "Open",
        "clear" to "Clear all of the app"
    )

    /** The buttons in the order they are shown: the saved order (or the sort by use), with every button present once. */
    fun cardBtnOrder(c: Context): List<String> {
        val all = CARD_BTNS.map { it.first }
        val saved = (sp(c).getString("card_btn_order", "") ?: "").split(",").filter { it in all }.distinct()
        val manual = saved + all.filter { it !in saved }
        if (!cardBtnAuto(c)) return manual
        val uses = cardBtnUses(c)
        return manual.sortedByDescending { uses[it] ?: 0 } // a stable sort: equal counts keep the saved order
    }

    fun setCardBtnOrder(c: Context, l: List<String>) = sp(c).edit().putString("card_btn_order", l.joinToString(",")).apply()

    fun cardBtnHidden(c: Context): Set<String> =
        (sp(c).getString("card_btn_hidden", "") ?: "").split(",").filter { it.isNotEmpty() }.toSet()

    fun setCardBtnHidden(c: Context, s: Set<String>) = sp(c).edit().putString("card_btn_hidden", s.joinToString(",")).apply()

    /** On: the buttons sort themselves, the most used first. */
    fun cardBtnAuto(c: Context): Boolean = sp(c).getBoolean("card_btn_auto", false)
    fun setCardBtnAuto(c: Context, v: Boolean) = sp(c).edit().putBoolean("card_btn_auto", v).apply()

    fun cardBtnUses(c: Context): Map<String, Int> {
        val m = HashMap<String, Int>()
        for ((k, _) in CARD_BTNS) m[k] = sp(c).getInt("card_btn_use_$k", 0)
        return m
    }

    fun countBtnUse(c: Context, key: String) {
        val k = "card_btn_use_$key"
        sp(c).edit().putInt(k, sp(c).getInt(k, 0) + 1).apply()
    }

    fun resetBtnUses(c: Context) {
        val e = sp(c).edit()
        for ((k, _) in CARD_BTNS) e.remove("card_btn_use_$k")
        e.apply()
    }

    // ---- Read for good: what a notification said when you marked it read (so an identical re-post stays hidden) ----
    private const val READ_SIG_DAYS = 3L

    fun readSigs(c: Context): Map<String, Long> {
        val raw = sp(c).getString("read_sigs", "") ?: ""
        if (raw.isEmpty()) return emptyMap()
        return try {
            val o = org.json.JSONObject(raw)
            val now = System.currentTimeMillis()
            val m = HashMap<String, Long>()
            for (k in o.keys()) {
                val t = o.getLong(k)
                if (now - t < READ_SIG_DAYS * 86_400_000L) m[k] = t
            }
            m
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun addReadSig(c: Context, sig: String) {
        val m = HashMap(readSigs(c))
        m[sig] = System.currentTimeMillis()
        while (m.size > 80) {
            val oldest = m.minByOrNull { it.value }?.key ?: break
            m.remove(oldest)
        }
        val o = org.json.JSONObject()
        for ((k, v) in m) o.put(k, v)
        sp(c).edit().putString("read_sigs", o.toString()).apply()
    }

    /** Mark as read also hides a re-post of the same notification when only its numbers changed (e.g. "20 messages" -> "21 messages"). */
    fun readRepeatNumbers(c: Context): Boolean = sp(c).getBoolean("read_repeat_numbers", true)
    fun setReadRepeatNumbers(c: Context, v: Boolean) = sp(c).edit().putBoolean("read_repeat_numbers", v).apply()

    // ---- Snooze and quiet hours (minutes of the day) ----
    fun snoozeUntil(c: Context): Long = sp(c).getLong("sn_until", 0L)
    fun setSnoozeUntil(c: Context, v: Long) = sp(c).edit().putLong("sn_until", v).apply()
    fun quietOn(c: Context): Boolean = sp(c).getBoolean("sn_quiet", false)
    fun setQuietOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("sn_quiet", v).apply()
    fun quietStart(c: Context): Int = sp(c).getInt("sn_qstart", 22 * 60)
    fun setQuietStart(c: Context, v: Int) = sp(c).edit().putInt("sn_qstart", v).apply()
    fun quietEnd(c: Context): Int = sp(c).getInt("sn_qend", 7 * 60)
    fun setQuietEnd(c: Context, v: Int) = sp(c).edit().putInt("sn_qend", v).apply()

    // ---- What the Clear all button does: 0 = clear the notifications, 1 = only mark them read ----
    /** The bottom popup closes after Clear all / Read all instead of staying open (empty). */
    fun closeAfterClear(c: Context): Boolean = sp(c).getBoolean("close_after_clear", true)
    fun setCloseAfterClear(c: Context, v: Boolean) = sp(c).edit().putBoolean("close_after_clear", v).apply()
    /** The refresh icon (and the Updated line) sit right under the buttons instead of the middle of the widget. */
    /** The round box behind Where to? is not drawn: only the pin and the word show (off = as before). */
    fun whereNoBg(c: Context): Boolean = sp(c).getBoolean("look_where_nobg", false)
    fun setWhereNoBg(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_where_nobg", v).apply()
    /** The pin / Maps icon in Where to? is not shown: only the word shows (off = as before). */
    fun whereNoPin(c: Context): Boolean = sp(c).getBoolean("look_where_nopin", false)
    fun setWhereNoPin(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_where_nopin", v).apply()
    /** Space between the pin / Maps icon and the words in Where to?, in dp. -1 = as before (5 dp, 6 dp inside a merged shape). */
    fun whereGap(c: Context): Int = sp(c).getInt("look_where_gap", -1).coerceIn(-1, 40)
    fun setWhereGap(c: Context, v: Int) = sp(c).edit().putInt("look_where_gap", v.coerceIn(0, 40)).apply()
    fun refreshTop(c: Context): Boolean = sp(c).getBoolean("look_refresh_top", false)
    fun setRefreshTop(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_refresh_top", v).apply()
    fun clearMode(c: Context): Int = sp(c).getInt("look_clearmode", 0)
    fun setClearMode(c: Context, v: Int) = sp(c).edit().putInt("look_clearmode", v).apply()

    // ---- Per app: pinned to the top, muted, own tile colour (0 = automatic) ----
    fun pinned(c: Context): Set<String> = HashSet(sp(c).getStringSet("app_pinned", emptySet()) ?: emptySet())
    fun setPinned(c: Context, pkg: String, on: Boolean) {
        val s = HashSet(pinned(c))
        if (on) s.add(pkg) else s.remove(pkg)
        sp(c).edit().putStringSet("app_pinned", s).apply()
    }
    fun muted(c: Context): Set<String> = HashSet(sp(c).getStringSet("app_muted", emptySet()) ?: emptySet())
    fun setMuted(c: Context, pkg: String, on: Boolean) {
        val s = HashSet(muted(c))
        if (on) s.add(pkg) else s.remove(pkg)
        sp(c).edit().putStringSet("app_muted", s).apply()
    }
    fun appColor(c: Context, pkg: String): Int = sp(c).getInt("look_appc_$pkg", 0)
    fun setAppColor(c: Context, pkg: String, v: Int) = sp(c).edit().putInt("look_appc_$pkg", v).apply()

    // ---- Automatic day / night theme ----
    /** Colours from the phone's wallpaper, kept readable; "follow" = applied again when the wallpaper changes. */
    fun wallpaperMatch(c: Context): Boolean = sp(c).getBoolean("look_wp_follow", false)
    fun setWallpaperMatch(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_wp_follow", v).apply()
    fun wallpaperSig(c: Context): String = sp(c).getString("look_wp_sig", "") ?: ""
    fun setWallpaperSig(c: Context, v: String) = sp(c).edit().putString("look_wp_sig", v).apply()
    fun autoTheme(c: Context): Boolean = sp(c).getBoolean("look_auto", false)
    fun setAutoTheme(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_auto", v).apply()
    fun autoDayTheme(c: Context): Int = sp(c).getInt("look_auto_day", 6)
    fun setAutoDayTheme(c: Context, v: Int) = sp(c).edit().putInt("look_auto_day", v).apply()
    fun autoNightTheme(c: Context): Int = sp(c).getInt("look_auto_night", 1)
    fun setAutoNightTheme(c: Context, v: Int) = sp(c).edit().putInt("look_auto_night", v).apply()
    fun autoDayStart(c: Context): Int = sp(c).getInt("look_auto_ds", 7 * 60)
    fun setAutoDayStart(c: Context, v: Int) = sp(c).edit().putInt("look_auto_ds", v).apply()
    fun autoNightStart(c: Context): Int = sp(c).getInt("look_auto_ns", 19 * 60)
    fun setAutoNightStart(c: Context, v: Int) = sp(c).edit().putInt("look_auto_ns", v).apply()
    /** Which phase (1 = day, 0 = night) was applied last, -1 = none yet. */
    fun autoLast(c: Context): Int = sp(c).getInt("look_auto_last", -1)
    fun setAutoLast(c: Context, v: Int) = sp(c).edit().putInt("look_auto_last", v).apply()

    /** Panel sheet colour actually used. */
    fun panelBgColor(c: Context): Int {
        val v = panelBg(c)
        if (v != 0) return v
        return if (Feed.isDark(c)) 0xFF1C1C20.toInt() else 0xFFF2F2F5.toInt()
    }

    /** The dim ("shadow") drawn behind the panel. */
    fun scrimArgb(c: Context): Int =
        ((scrimAlpha(c) * 255 / 100) shl 24) or (scrimColor(c) and 0xFFFFFF)

    /** Widget background colour including its opacity. */
    fun widgetBgArgb(c: Context): Int {
        val v = widgetBg(c)
        val base = if (v != 0) v else c.getColor(R.color.nt_bg)
        return ((widgetAlpha(c) * 255 / 100) shl 24) or (base and 0xFFFFFF)
    }

    // ---- Show / hide any item (default: shown) ----
    val SHOW_ITEMS = listOf(
        "w_title" to "Widget: Inbox title",
        "w_count" to "Widget: message count badge",
        "w_bell" to "Widget: reminder bell",
        "w_mic" to "Widget: mic icon",
        "w_note" to "Widget: + Note",
        "w_clear" to "Widget: Clear all / Read all",
        "w_gear" to "Widget: settings icon",
        "t_app" to "Widget tiles: app name",
        "t_cnt" to "Widget tiles: count badge",
        "t_title" to "Widget tiles: message title",
        "t_text" to "Widget tiles: message text",
        "p_title" to "Panel: Inbox title",
        "p_badge" to "Panel: message count badge",
        "p_note" to "Panel: + Note",
        "p_clear" to "Panel: Clear all / Read all",
        "p_gear" to "Panel: settings icon",
        "p_back" to "Panel: ‹ Back (in an opened message)",
        "p_mic" to "Panel: mic (new, off until you switch it on)",
        "p_edit" to "Panel: pencil (new, off until you switch it on)",
        "p_refresh" to "Panel: refresh (new, off until you switch it on)",
        "p_icon" to "Panel tiles: app icon",
        "p_cnt" to "Panel tiles: count badge",
        "p_title_t" to "Panel tiles: message title",
        "p_text" to "Panel tiles: message text"
    )
    // Items added later start hidden, so nothing changes until they are switched on
    private val OFF_BY_DEFAULT = setOf("p_mic", "p_edit", "p_refresh")
    /** Hide only the word of the Inbox title or Clear all (key "title" / "clear"): the button keeps its size and tap. */
    fun hideWord(c: Context, key: String): Boolean = sp(c).getBoolean("hide_word_$key", false)
    fun setHideWord(c: Context, key: String, v: Boolean) { sp(c).edit().putBoolean("hide_word_$key", v).apply() }

    /** The music tile's own background: on (the circle colour) or off (no background, only the song and the buttons). */
    fun musicBg(c: Context): Boolean = sp(c).getBoolean("lay_music_bg", true)
    fun setMusicBg(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_music_bg", v).apply()
    /** Free layout: the clock's text starts at the left edge of its box (off = centred in the box, as before). */
    fun clockLeft(c: Context): Boolean = sp(c).getBoolean("lay_clock_left", true)
    fun setClockLeft(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_clock_left", v).apply()
    /** Content (song and buttons) packed to the left of the tile instead of centred: the tile can then sit flush with the left edge (on by default). */
    /** Music tile (song on the left): the buttons are spread over the whole width of the tile. Off = packed at the left, 40 dp each. */
    fun musicSpread(c: Context): Boolean = sp(c).getBoolean("lay_music_spread", true)
    fun setMusicSpread(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_music_spread", v).apply()
    fun musicLeft(c: Context): Boolean = sp(c).getBoolean("lay_music_left", true)
    fun setMusicLeft(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_music_left", v).apply()
    /** Hide the whole tile while no music app has anything to play (on by default). It comes back when music starts. */
    fun musicHideIdle(c: Context): Boolean = sp(c).getBoolean("lay_music_idle", true)
    fun setMusicHideIdle(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_music_idle", v).apply()
    /** Also hide the tile while the song is paused: it shows only while something plays (on by default). */
    fun musicHidePaused(c: Context): Boolean = sp(c).getBoolean("lay_music_paused", true)
    fun setMusicHidePaused(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_music_paused", v).apply()
    /** Its own background colour (0 = the circle colour of the widget) and how solid it is (0 to 100 %). */
    fun musicBgColor(c: Context): Int = sp(c).getInt("lay_music_bgc", 0)
    fun setMusicBgColor(c: Context, v: Int) = sp(c).edit().putInt("lay_music_bgc", v).apply()
    fun musicBgAlpha(c: Context): Int = sp(c).getInt("lay_music_bga", 100).coerceIn(0, 100)
    fun setMusicBgAlpha(c: Context, v: Int) = sp(c).edit().putInt("lay_music_bga", v.coerceIn(0, 100)).apply()
    /** The small icon of the music app that is playing, shown before the song (on by default). */
    fun musicAppIcon(c: Context): Boolean = sp(c).getBoolean("lay_music_appicon", true)
    fun setMusicAppIcon(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_music_appicon", v).apply()
    /** The search icon: off = it opens the search of the playing app; on = our own box first (type there, then the app opens on the results). */
    fun musicSearchBox(c: Context): Boolean = sp(c).getBoolean("lay_music_sbox", false)
    fun setMusicSearchBox(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_music_sbox", v).apply()
    /** Show the search icon on the music tile (on by default). */
    fun musicSearchIcon(c: Context): Boolean = sp(c).getBoolean("lay_music_sicon", true)
    fun setMusicSearchIcon(c: Context, v: Boolean) = sp(c).edit().putBoolean("lay_music_sicon", v).apply()
    /** The app the search button opens instead (its icon shows there). Empty = the playing app's own search, as before. */
    fun musicSearchPkg(c: Context): String = sp(c).getString("lay_music_spkg", "").orEmpty()
    fun setMusicSearchPkg(c: Context, v: String) = sp(c).edit().putString("lay_music_spkg", v).apply()
    /** Look of the four buttons and the search icon: 0 emoji, 1 symbols, 2 round, 3 words. */
    fun musicIconStyle(c: Context): Int = sp(c).getInt("lay_music_style", 0).coerceIn(0, 3)
    fun setMusicIconStyle(c: Context, v: Int) = sp(c).edit().putInt("lay_music_style", v.coerceIn(0, 3)).apply()
    /** Your own text or emoji for one button ("prev", "play", "pause", "next", "search"); empty = the style's icon. */
    fun musicIconOwn(c: Context, name: String): String = sp(c).getString("lay_music_ic_$name", "").orEmpty()
    fun setMusicIconOwn(c: Context, name: String, v: String) = sp(c).edit().putString("lay_music_ic_$name", v.trim().take(6)).apply()

    fun showItem(c: Context, k: String): Boolean = sp(c).getBoolean("lay_item_$k", k !in OFF_BY_DEFAULT)
    fun setShowItem(c: Context, k: String, v: Boolean) { sp(c).edit().putBoolean("lay_item_$k", v).apply(); markTidy(c, v) }

    // ---- Font format: letter case of the widget text, and 3D icons ----
    /** 0 = as typed, 1 = UPPERCASE, 2 = lowercase, 3 = Each Word Capital (widget text only) */
    fun textCase(c: Context): Int = sp(c).getInt("look_case", 0).coerceIn(0, 3)
    fun setTextCase(c: Context, v: Int) = sp(c).edit().putInt("look_case", v).apply()
    // Emoji in place of the built-in icons / words ("" = the normal one). Keys: note, mic, reset, clear, edit, gear, inbox
    fun emojiOf(c: Context, k: String): String = sp(c).getString("look_emoji_$k", "") ?: ""

    /**
     * The emoji for [k] now: while the inbox is empty ([empty]) the one chosen for "when empty" (key + "_e"), if any.
     * A full mailbox 📬 turns into the empty mailbox 📭 by itself (and 📫 into 📪), so the Inbox icon shows mail only while there is mail.
     */
    fun emojiFor(c: Context, k: String, empty: Boolean): String {
        val base = emojiOf(c, k)
        if (!empty) return base
        val e = emojiOf(c, k + "_e")
        if (e.isNotEmpty()) return e
        if (base == "📬") return "📭"
        if (base == "📫") return "📪"
        return base
    }

    /** Alive icons: icons change with the inbox and move a little (on = default). */
    fun aliveOn(c: Context): Boolean = sp(c).getBoolean("alive_on", true)
    fun setAliveOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("alive_on", v).apply()
    /** Alive icons: the widget icons move when something happens (on = default). */
    fun aliveWave(c: Context): Boolean = sp(c).getBoolean("alive_wave", true)
    fun setAliveWave(c: Context, v: Boolean) = sp(c).edit().putBoolean("alive_wave", v).apply()
    /** Alive icons in the panel: the icons move when you tap them (on = default). */
    fun alivePanel(c: Context): Boolean = sp(c).getBoolean("alive_panel", true)
    fun setAlivePanel(c: Context, v: Boolean) = sp(c).edit().putBoolean("alive_panel", v).apply()
    /** Animation: the style picked for one panel part (see Alive.ELEMENTS). Empty = the default style. */
    fun animStyle(c: Context, key: String): String = sp(c).getString("anim_$key", "") ?: ""
    fun setAnimStyle(c: Context, key: String, v: String) = sp(c).edit().putString("anim_$key", v).apply()
    /** Calm mode: only opening, closing, Clear all, presses and page changes move; the small decorations stay still. */
    fun animCalm(c: Context): Boolean = sp(c).getBoolean("anim_calm", false)
    fun setAnimCalm(c: Context, v: Boolean) = sp(c).edit().putBoolean("anim_calm", v).apply()
    /** Animation speed: 0 = Slow, 1 = Normal (default), 2 = Fast. */
    fun animSpeed(c: Context): Int = sp(c).getInt("anim_speed", 1)
    fun setAnimSpeed(c: Context, v: Int) = sp(c).edit().putInt("anim_speed", v).apply()

    fun setEmojiOf(c: Context, k: String, v: String) {
        val t = v.trim().take(8)
        val e = sp(c).edit().putString("look_emoji_$k", t)
        // Choosing an emoji for the Where to? pin also switches the pin to "emoji" (and "Normal icon" switches it back to the Maps icon)
        if (k == "pin") e.putInt("look_pin_mode", if (t.isEmpty()) 0 else 2)
        e.apply()
    }

    // ---- Where to? icon (the pin): 0 = the Google Maps icon from this phone (as before), 1 = the built-in red pin, 2 = an emoji (slot "pin"), 3 = my own picture ----
    fun pinMode(c: Context): Int = sp(c).getInt("look_pin_mode", 0).coerceIn(0, 3)
    fun setPinMode(c: Context, v: Int) = sp(c).edit().putInt("look_pin_mode", v.coerceIn(0, 3)).apply()
    /** The id of the picture chosen for the pin (kept by PinnedPic), or null when none is set or the file is gone. */
    fun pinPic(c: Context): String? {
        val id = sp(c).getString("look_pin_pic", "") ?: ""
        return if (id.isNotEmpty() && PinnedPic.file(c, id).exists()) id else null
    }
    fun setPinPic(c: Context, id: String) = sp(c).edit().putString("look_pin_pic", id).apply()
    // Message tiles in the panel: corner roundness (-1 = as designed), border style (0 solid, 1 dashed, 2 dotted),
    // own fill colour (0 = each app's colour) and how solid the fill is (100 = as designed)
    fun tileRadius(c: Context): Int = sp(c).getInt("look_tile_radius", -1)
    fun setTileRadius(c: Context, v: Int) = sp(c).edit().putInt("look_tile_radius", v).apply()
    fun tileBorderStyle(c: Context): Int = sp(c).getInt("look_tile_bstyle", 0)
    fun setTileBorderStyle(c: Context, v: Int) = sp(c).edit().putInt("look_tile_bstyle", v).apply()
    fun tileFill(c: Context): Int = sp(c).getInt("look_tile_fill", 0)
    fun setTileFill(c: Context, v: Int) = sp(c).edit().putInt("look_tile_fill", v).apply()
    fun tileFillAlpha(c: Context): Int = sp(c).getInt("look_tile_falpha", 100)
    fun setTileFillAlpha(c: Context, v: Int) = sp(c).edit().putInt("look_tile_falpha", v).apply()
    fun icons3d(c: Context): Boolean = sp(c).getBoolean("look_3d", false)
    fun setIcons3d(c: Context, v: Boolean) = sp(c).edit().putBoolean("look_3d", v).apply()

    // ---- Scrolling, pages, grouping and order of the messages ----
    /** 0 = scroll up / down (as before), 1 = pages (widget: ‹ › buttons; panel: swipe left / right or ‹ ›) */
    fun scrollMode(c: Context): Int = sp(c).getInt("scr_mode", 0).coerceIn(0, 2)
    /** True for both Pages and My pages (the page bar and swiping are on). */
    fun pagesOn(c: Context): Boolean = scrollMode(c) >= 1
    /** My pages: pages you add yourself, each with its own apps and shortcuts. Stored as one JSON text. */
    fun customPages(c: Context): List<CPage> {
        val s = sp(c).getString("pg_custom", "") ?: ""
        if (s.isBlank()) return emptyList()
        return try {
            val a = org.json.JSONArray(s)
            fun strs(j: org.json.JSONArray?): List<String> = if (j == null) emptyList() else (0 until j.length()).map { j.getString(it) }
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                CPage(o.optString("n", "Page"), strs(o.optJSONArray("a")), strs(o.optJSONArray("s")))
            }
        } catch (e: Exception) { emptyList() }
    }
    fun setCustomPages(c: Context, l: List<CPage>) {
        val a = org.json.JSONArray()
        for (p in l) a.put(org.json.JSONObject().put("n", p.name).put("a", org.json.JSONArray(p.apps)).put("s", org.json.JSONArray(p.shortcuts)))
        sp(c).edit().putString("pg_custom", a.toString()).apply()
    }
    fun setScrollMode(c: Context, v: Int) = sp(c).edit().putInt("scr_mode", v).apply()
    /** Tiles per page. */
    fun pageSize(c: Context): Int = sp(c).getInt("scr_size", 6).coerceIn(2, 20)
    fun setPageSize(c: Context, v: Int) = sp(c).edit().putInt("scr_size", v).apply()
    /** Current page (0 = first) of "w" (widget) or "p" (panel). */
    fun page(c: Context, key: String): Int = sp(c).getInt("scr_page_$key", 0).coerceAtLeast(0)
    fun setPage(c: Context, key: String, v: Int) = sp(c).edit().putInt("scr_page_$key", v).apply()
    /** Endless: pages wrap around, and the widget list repeats when you reach its end. */
    /** Swipe-through: the widget's tiles are fixed (not a scrolling list), so up / down swipes over them reach the launcher. */
    fun swipeThrough(c: Context): Boolean = sp(c).getBoolean("scr_thru", true)
    fun setSwipeThrough(c: Context, v: Boolean) = sp(c).edit().putBoolean("scr_thru", v).apply()
    /** Swipe-through: false = only the top line of a tile (app name and count) opens it, the rest passes swipes to the launcher; true = the whole tile opens it (a swipe starting on a tile is then taken by the widget). */
    fun swipeTapAll(c: Context): Boolean = sp(c).getBoolean("scr_tap_all", false)
    /** Phone Back button inside an opened message: false = closes the panel, true = goes back to the tiles first. */
    fun backToTiles(c: Context): Boolean = sp(c).getBoolean("back_to_tiles", false)
    fun setBackToTiles(c: Context, v: Boolean) = sp(c).edit().putBoolean("back_to_tiles", v).apply()
    fun setSwipeTapAll(c: Context, v: Boolean) = sp(c).edit().putBoolean("scr_tap_all", v).apply()
    /** Swipe-through: also let the name line of a tile (e.g. the sender) open it, besides the top line. */
    fun swipeTapName(c: Context): Boolean = sp(c).getBoolean("scr_tap_name", true)
    fun setSwipeTapName(c: Context, v: Boolean) = sp(c).edit().putBoolean("scr_tap_name", v).apply()
    /** Once, after updating: swipes on tiles go to the launcher, and the top and name lines still open the message. */
    fun swipeDefaultsOnce(c: Context) {
        if (sp(c).getBoolean("swipe_defaults_118", false)) return
        sp(c).edit().putBoolean("scr_thru", true).putBoolean("scr_tap_all", false).putBoolean("scr_tap_name", true)
            .putBoolean("swipe_defaults_118", true).apply()
    }
    fun loop(c: Context): Boolean = sp(c).getBoolean("scr_loop", false)
    fun setLoop(c: Context, v: Boolean) = sp(c).edit().putBoolean("scr_loop", v).apply()
    /** 0 = one tile per chat (as before), 1 = one tile per app (all its chats together) */
    /** Compact list: from this many tiles on, the tiles become one-line rows in a single column (0 = never). Default 5. */
    fun compactAt(c: Context): Int = sp(c).getInt("scr_compact", 5).coerceIn(0, 50)
    fun setCompactAt(c: Context, v: Int) = sp(c).edit().putInt("scr_compact", v.coerceIn(0, 50)).apply()

    /** 0 = boxes (as before, now packed tightly), 1 = a list: full-width rows with thin lines between them. */
    fun tileLook(c: Context): Int = sp(c).getInt("tile_look", 1).coerceIn(0, 1)
    fun setTileLook(c: Context, v: Int) = sp(c).edit().putInt("tile_look", v.coerceIn(0, 1)).apply()

    // ---- Messages hidden one by one (the small x on a message row) ----
    // Kept apart from "handled" (which keeps only 60 entries): key = which message, value = when it was hidden (old ones are dropped).
    fun hiddenMsgs(c: Context): Set<String> {
        val raw = sp(c).getString("hid_msgs", "") ?: ""
        if (raw.isEmpty()) return emptySet()
        return try {
            val o = org.json.JSONObject(raw)
            val out = HashSet<String>()
            for (k in o.keys()) out.add(k)
            out
        } catch (e: Exception) {
            emptySet()
        }
    }

    fun hideMsgs(c: Context, keys: Collection<String>) {
        if (keys.isEmpty()) return
        val now = System.currentTimeMillis()
        val m = HashMap<String, Long>()
        try {
            val raw = sp(c).getString("hid_msgs", "") ?: ""
            if (raw.isNotEmpty()) {
                val o = org.json.JSONObject(raw)
                for (k in o.keys()) m[k] = o.getLong(k)
            }
        } catch (e: Exception) {
        }
        for (k in keys) m[k] = now
        // A message that old is long gone from the phone's notification: forget it
        val weekAgo = now - 7L * 24 * 3_600_000L
        m.entries.removeAll { it.value < weekAgo }
        while (m.size > 400) {
            val oldest = m.minByOrNull { it.value }?.key ?: break
            m.remove(oldest)
        }
        val o = org.json.JSONObject()
        for ((k, v) in m) o.put(k, v)
        sp(c).edit().putString("hid_msgs", o.toString()).apply()
    }

    fun groupMode(c: Context): Int = sp(c).getInt("scr_group", 0).coerceIn(0, 1)
    fun setGroupMode(c: Context, v: Int) = sp(c).edit().putInt("scr_group", v).apply()
    /** 0 = newest first (as before), 1 = oldest first, 2 = my own app order, 3 = app name A-Z */
    fun sortMode(c: Context): Int = sp(c).getInt("scr_sort", 0).coerceIn(0, 3)
    fun setSortMode(c: Context, v: Int) = sp(c).edit().putInt("scr_sort", v).apply()
    fun appOrder(c: Context): List<String> =
        (sp(c).getString("scr_order", "") ?: "").split(",").filter { it.isNotBlank() }
    fun setAppOrder(c: Context, l: List<String>) = sp(c).edit().putString("scr_order", l.joinToString(",")).apply()
}

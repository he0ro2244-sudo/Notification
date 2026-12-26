package com.example.notiftiles

import android.content.Context

/**
 * Carries out the actions the model chose (see ModelAgent). The model decides WHAT was meant and names the parts;
 * this file only does it, with no word lists of its own. Every change goes through Prefs, so Undo takes it back.
 */
object ModelExec {
    fun merge(c: Context, a: ModelAgent.Action.Merge): Helper.Result {
        val extra = LinkedHashSet<String>()
        val items = LinkedHashSet<String>()
        var picMissing = false
        for (p in a.parts) when {
            p == "clock" || p == "weather" || p == "date" -> items.add(p)
            p == "mic" -> extra.add("w_mic")
            p == "pencil" -> extra.add("w_edit")
            p == "gear" -> extra.add("w_gear")
            p == "notes" -> extra.add("w_note")
            p == "title" -> extra.add("w_title")
            p == "count" -> extra.add("w_count")
            p == "bell" -> extra.add("w_bell")
            p == "clear" -> extra.add("w_clear")
            p == "where" -> extra.add("w_where")
            p == "dials" -> for (i in 0 until Prefs.DIAL_SLOTS) extra.add("d$i")
            p == "shortcuts" -> for (i in 0 until Prefs.QUICK_SLOTS) if (Prefs.quick(c, i) != null) extra.add("q$i")
            p == "icons" -> { extra.add("w_mic"); extra.add("w_edit"); extra.add("w_gear"); extra.add("w_note") }
            p.startsWith("shortcut") -> p.removePrefix("shortcut").toIntOrNull()?.let { if (it in 1..Prefs.QUICK_SLOTS) extra.add("q" + (it - 1)) }
            p.startsWith("dial") -> p.removePrefix("dial").toIntOrNull()?.let { if (it in 1..Prefs.DIAL_SLOTS) extra.add("d" + (it - 1)) }
            p == "pic" -> {
                val before = extra.size
                for (i in 0 until Prefs.QUICK_SLOTS) if (Prefs.quick(c, i)?.type == "pic") extra.add("q$i")
                if (extra.size == before) picMissing = true
            }
        }
        if (extra.isEmpty() && items.size < 2) {
            return Helper.Result(if (picMissing) "There is no pic shortcut on the widget yet, so there is nothing to merge." else "I did not find two or more parts to merge.", false, "")
        }
        if (extra.isNotEmpty()) Prefs.setMergeExtra(c, (Prefs.mergeExtra(c) + extra).distinct())
        if (a.horiz != null) Prefs.setMerge2Horiz(c, a.horiz)
        if (a.row != null) Prefs.setMerge2Row(c, a.row)
        if (items.size >= 2) {
            Prefs.setMerged(c, items)
            if (a.horiz != null) Prefs.setMergeHoriz(c, a.horiz)
        }
        TilesWidget.rebuildAll(c.applicationContext)
        val how = if (Prefs.merge2Horiz(c)) "side by side" else "one under the other"
        val where = if (Prefs.freeOn(c)) "as one item you can drag in Move" else when (Prefs.merge2Row(c)) {
            "top" -> "in the top row"
            "head" -> "in the Inbox row"
            else -> "in a new row under the top row"
        }
        val names = extra.map { LayoutHelper.extraName(c, it) } + items
        return Helper.Result("Merged into one shape, $how, $where: ${names.joinToString(", ")}." +
            (if (picMissing) " (There is no pic shortcut on the widget, so it was left out.)" else "") + " Say \"unmerge\" to split them.", true, "")
    }

    fun unmerge(c: Context): Helper.Result {
        Prefs.setMerged(c, emptySet())
        Prefs.setMergeExtra(c, emptyList())
        TilesWidget.rebuildAll(c.applicationContext)
        return Helper.Result("The merged parts are separate again.", true, "")
    }
}

package com.example.notiftiles

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One saved snapshot of EVERYTHING you set up: every setting, every colour and font, the moved / aligned / resized places
 * (layout stores), the background pictures and the pinned pictures. Save writes it, Restore puts it back exactly:
 * settings you changed after saving are returned to the saved value, and settings that did not exist at save time are removed.
 * Kept in the app's own storage (a reinstall that wipes the app also wipes it: use Export for that).
 */
object Snapshot {
    private const val FILE = "snapshot.json"
    private val STORES = listOf("nt", "v2_layout", "v3_board")
    private val IMAGES = listOf("widget", "dial", "panel")
    /** Live data and short-lived state that must not be rolled back (and the undo lists, which belong to the present). */
    private val KEEP_NOW = setOf(
        "w_try", "w_has", "w_temp", "w_code", "w_day", "w_time", "handled", "chat_snz", "undo_look", "hist_pencil", "hist_settings",
        "h2_pencil", "h2_settings", "r2_pencil", "r2_settings", "reminders", "reminder_next", "music_last_pkg", "music_search_log",
        "look_wp_sig", "look_wp_sig_auto", "swipe_defaults_118"
    )

    private fun file(c: Context) = File(c.filesDir, FILE)
    private fun store(c: Context, n: String): SharedPreferences = c.getSharedPreferences(n, Context.MODE_PRIVATE)

    fun exists(c: Context): Boolean = file(c).exists()

    /** When the snapshot was saved (ms), or 0. */
    fun savedAt(c: Context): Long = try { JSONObject(file(c).readText()).optLong("at", 0L) } catch (e: Exception) { 0L }

    private fun dump(sp: SharedPreferences): JSONObject {
        val o = JSONObject()
        for ((k, v) in sp.all) {
            if (v == null) continue
            val e = JSONObject()
            when (v) {
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is String -> e.put("t", "s").put("v", v)
                is Set<*> -> e.put("t", "ss").put("v", JSONArray(v.map { it.toString() }))
                else -> continue
            }
            o.put(k, e)
        }
        return o
    }

    private fun json(c: Context): String {
        val root = JSONObject().put("app", "NotifTilesSnapshot").put("at", System.currentTimeMillis())
        val stores = JSONObject()
        for (n in STORES) {
            val d = dump(store(c, n))
            if (n == "nt") for (k in KEEP_NOW) d.remove(k)
            stores.put(n, d)
        }
        root.put("stores", stores)
        val imgs = JSONObject()
        for (n in IMAGES) {
            val f = File(c.filesDir, "img_$n.jpg")
            if (f.exists()) imgs.put(n, Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
        }
        root.put("images", imgs)
        val pins = JSONObject()
        File(c.filesDir, "pinned").listFiles()?.forEach { if (it.isFile) pins.put(it.name, Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)) }
        root.put("pinned", pins)
        return root.toString()
    }

    fun save(c: Context): Boolean = try {
        val text = json(c)
        restorePoint(c, text)
        val tmp = File(c.filesDir, "$FILE.tmp")
        tmp.writeText(text)
        tmp.renameTo(file(c)) || run { file(c).writeText(text); tmp.delete(); true }
    } catch (e: Throwable) { false }

    /**
     * A dated copy of everything in Download/NotifTiles, which stays when the app's data is cleared. The newest 30 are kept
     * (after a clear or reinstall Android no longer lets the app delete the older files; they just stay).
     */
    fun restorePoint(c: Context, text: String? = null): Boolean = try {
        val store = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.US).format(java.util.Date())
        val values = android.content.ContentValues()
        values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "restore-$stamp.json")
        values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/json")
        values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/NotifTiles")
        val uri = c.contentResolver.insert(store, values)!!
        c.contentResolver.openOutputStream(uri)!!.use { it.write((text ?: json(c)).toByteArray()) }
        val old = ArrayList<Long>()
        c.contentResolver.query(store, arrayOf("_id"), "_display_name LIKE 'restore-%'", null, "_display_name DESC")?.use {
            while (it.moveToNext()) old.add(it.getLong(0))
        }
        for (id in old.drop(30)) c.contentResolver.delete(android.content.ContentUris.withAppendedId(store, id), null, null)
        true
    } catch (e: Throwable) { false }

    /** The dated backups, newest first: date and time shown to the person, and where to read it. */
    fun backups(c: Context): List<Pair<String, android.net.Uri>> = try {
        val store = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val list = ArrayList<Pair<String, android.net.Uri>>()
        c.contentResolver.query(store, arrayOf("_id", "_display_name"), "_display_name LIKE 'restore-%'", null, "_display_name DESC")?.use {
            while (it.moveToNext()) {
                val name = it.getString(1).removePrefix("restore-").substringBefore(".json")
                val label = name.substringBefore('_') + "  " + name.substringAfter('_').replace('-', ':')
                list.add(label to android.content.ContentUris.withAppendedId(store, it.getLong(0)))
            }
        }
        list
    } catch (e: Throwable) { emptyList() }

    /** Restores one dated backup. What is on the phone now is backed up first, so a wrong pick can be undone. */
    fun restoreBackup(c: Context, uri: android.net.Uri): Boolean = try {
        val text = c.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        restorePoint(c)
        restoreText(c, text)
    } catch (e: Throwable) { false }

    /** Restores a restore point picked from the phone's files. */
    fun restoreText(c: Context, text: String): Boolean = try {
        file(c).writeText(text)
        restore(c)
    } catch (e: Throwable) { false }

    /** Puts the saved snapshot back exactly. False when nothing was saved. */
    fun restore(c: Context): Boolean {
        val root = try { JSONObject(file(c).readText()) } catch (e: Exception) { return false }
        if (root.optString("app") != "NotifTilesSnapshot") return false
        val stores = root.optJSONObject("stores") ?: return false
        for (n in STORES) {
            val d = stores.optJSONObject(n) ?: continue
            val sp = store(c, n)
            val ed = sp.edit()
            // Remove what was not there at save time (except live data), then write every saved value
            for (k in sp.all.keys) if (!(n == "nt" && k in KEEP_NOW) && !d.has(k)) ed.remove(k)
            val it = d.keys()
            while (it.hasNext()) {
                val k = it.next()
                val o = d.optJSONObject(k) ?: continue
                when (o.optString("t")) {
                    "b" -> ed.putBoolean(k, o.getBoolean("v"))
                    "i" -> ed.putInt(k, o.getInt("v"))
                    "l" -> ed.putLong(k, o.getLong("v"))
                    "f" -> ed.putFloat(k, o.getDouble("v").toFloat())
                    "s" -> ed.putString(k, o.getString("v"))
                    "ss" -> {
                        val a = o.getJSONArray("v")
                        ed.putStringSet(k, HashSet<String>().also { s -> for (i in 0 until a.length()) s.add(a.getString(i)) })
                    }
                }
            }
            if (n == "nt") ed.putLong("w_try", 0L)
            ed.commit()
        }
        val imgs = root.optJSONObject("images")
        for (n in IMAGES) {
            val f = File(c.filesDir, "img_$n.jpg")
            val b64 = imgs?.optString(n, "") ?: ""
            try {
                if (b64.isNotEmpty()) f.writeBytes(Base64.decode(b64, Base64.DEFAULT)) else f.delete()
            } catch (e: Exception) { }
        }
        val pins = root.optJSONObject("pinned")
        val dir = File(c.filesDir, "pinned")
        try {
            dir.listFiles()?.forEach { if (it.isFile && pins?.has(it.name) != true) it.delete() }
            if (pins != null) {
                dir.mkdirs()
                val ks = pins.keys()
                while (ks.hasNext()) { val k = ks.next(); File(dir, k).writeBytes(Base64.decode(pins.getString(k), Base64.DEFAULT)) }
            }
        } catch (e: Exception) { }
        Look.clearCache(c)
        return true
    }
}

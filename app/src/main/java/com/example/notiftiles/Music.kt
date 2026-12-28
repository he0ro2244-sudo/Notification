package com.example.notiftiles

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper

/**
 * The music tile: what is playing now (any music app that shows a media notification), the previous / play-pause / next
 * buttons, and a search that opens YouTube Music on the results. It reads the media sessions through the notification
 * access the app already has, so it needs nothing new from the phone.
 */
object Music {
    const val YTM = "com.google.android.apps.youtube.music"
    const val YT = "com.google.android.youtube"

    /** YouTube Music or a patched copy of it under another package name (e.g. app.morphe.android.apps.youtube.music). */
    fun isYtm(pkg: String): Boolean = pkg == YTM || pkg.endsWith(".apps.youtube.music")
    const val ACTION = "com.example.notiftiles.MUSIC"

    class Now(val title: String, val artist: String, val playing: Boolean, val pkg: String)

    private val handler = Handler(Looper.getMainLooper())
    private var manager: MediaSessionManager? = null
    private var sessionsListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val callbacks = HashMap<MediaController, MediaController.Callback>()
    private val redraw = Runnable { try { TilesWidget.refresh(appCtx!!) } catch (e: Throwable) { } }
    private var appCtx: Context? = null

    private fun sessions(c: Context): List<MediaController> {
        // The listener can be unbound while access is still on (after the system stops it): ask for it back, then read
        if (NotifListener.instance == null) try { Access.rebindIfNeeded(c) } catch (e: Throwable) { }
        return try {
            val mgr = c.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mgr.getActiveSessions(ComponentName(c, NotifListener::class.java))
        } catch (e: Throwable) {
            // no notification access yet, or the system refused
            emptyList()
        }
    }

    /** True when the notification listener is connected, so the sessions can be read. */
    fun connected(): Boolean = NotifListener.instance != null

    /** The session to show: one that is playing, else the one with a song, else the first. */
    private fun pick(list: List<MediaController>): MediaController? =
        list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull { it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().isNotEmpty() }
            ?: list.firstOrNull()

    private var nowAt = 0L
    private var nowVal: Now? = null

    /** What is playing now, or null when no music app has a session. Kept for a moment: one redraw asks several times. */
    fun now(c: Context): Now? {
        val t = System.currentTimeMillis()
        if (t - nowAt < 400) return nowVal
        val v = held(c, readNow(c))
        nowVal = v
        nowAt = t
        return v
    }

    // ---- The tile is kept by you: Refresh brings it, X removes it, and it stays when the music app is closed
    private fun store(c: Context) = c.getSharedPreferences("music_tile", Context.MODE_PRIVATE)

    /**
     * What the tile shows: the song of a music app that is open (playing or paused). When that app is stopped or swiped
     * away, the tile goes. X hides it while that music app stays open; once the app is gone, X is forgotten and the tile
     * comes back the next time the app opens.
     */
    private fun held(c: Context, live: Now?): Now? {
        val sp = store(c)
        if (live == null) {
            if (sp.contains("dismissed")) sp.edit().clear().apply()
            return null
        }
        if (sp.getBoolean("dismissed", false)) return null
        return live
    }

    /** The Refresh button: brings back a tile that X hid, and redraws. */
    fun reload(c: Context) {
        nowAt = 0L
        store(c).edit().clear().apply()
    }

    /** The X on the tile: hides it while the same music app stays open (see [held]). */
    fun close(c: Context) {
        nowAt = 0L
        store(c).edit().clear().putBoolean("dismissed", true).apply()
    }

    /** Play or pause just tapped: the player needs a moment, so the tile believes the tap until then. */
    private var expect = false
    private var expectUntil = 0L

    private fun readNow(c: Context): Now? {
        val mc = pick(sessions(c)) ?: return null
        val md = mc.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = (md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty()
        val st = mc.playbackState?.state
        val playing = if (System.currentTimeMillis() < expectUntil) expect else st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
        // A leftover session with no song that is not playing (a player that was opened and closed) is not music: treat it as nothing playing
        if (title.isEmpty() && !playing) return null
        return Now(title, artist, playing, mc.packageName)
    }


    // ---- Button icons: a style, or your own text / emoji for each button
    val STYLE_NAMES = listOf("Emoji  ⏮ ▶ ⏭ 🔍", "Symbols  ◀◀ ▶ ▶▶ ⌕", "Round  ⏪ ▶ ⏩ 🔎", "Words  Prev Play Next Find")
    private val STYLES = listOf(
        mapOf("prev" to "⏮", "play" to "▶", "pause" to "⏸", "next" to "⏭", "search" to "🔍"),
        mapOf("prev" to "◀◀", "play" to "▶", "pause" to "❚❚", "next" to "▶▶", "search" to "⌕"),
        mapOf("prev" to "⏪", "play" to "▶️", "pause" to "⏸", "next" to "⏩", "search" to "🔎"),
        mapOf("prev" to "Prev", "play" to "Play", "pause" to "Pause", "next" to "Next", "search" to "Find")
    )

    /** The text of one button: your own if you typed one, else the chosen style's. [name] = prev, play, pause, next, search. */
    fun icon(c: Context, name: String): String {
        val own = Prefs.musicIconOwn(c, name)
        if (own.isNotEmpty()) return own
        return STYLES[Prefs.musicIconStyle(c)].getValue(name)
    }

    // ---- The small icon of the music app that is playing
    private val iconCache = HashMap<String, Bitmap?>()

    /** The launcher icon of [pkg] as a small bitmap (null when the app has none). Kept in memory: it is drawn at every refresh. */
    fun appIcon(c: Context, pkg: String): Bitmap? {
        if (iconCache.containsKey(pkg)) return iconCache[pkg]
        val bmp = try {
            val d = c.packageManager.getApplicationIcon(pkg)
            val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b)
            d.setBounds(0, 0, 64, 64)
            d.draw(cv)
            b
        } catch (e: Throwable) {
            null
        }
        iconCache[pkg] = bmp
        return bmp
    }

    /** "prev", "play" (play or pause, whichever fits) or "next". Returns false when there is nothing to control. */
    fun command(c: Context, what: String): Boolean {
        val mc = pick(sessions(c))
        if (mc == null) {
            // the app is gone and the tile was kept: play opens it again
            if (what == "play") openPlayer(c)
            return false
        }
        nowAt = 0L
        val t = mc.transportControls
        try {
            when (what) {
                "prev" -> t.skipToPrevious()
                "next" -> t.skipToNext()
                else -> {
                    val wasPlaying = mc.playbackState?.state == PlaybackState.STATE_PLAYING
                    expect = !wasPlaying
                    expectUntil = System.currentTimeMillis() + 1500
                    if (wasPlaying) t.pause() else t.play()
                }
            }
        } catch (e: Throwable) {
            return false
        }
        return true
    }

    /** The app a search goes to: the one playing now, else the last one that played, else YouTube Music. */
    fun searchPackage(c: Context): String {
        val p = now(c)?.pkg
        if (p != null) {
            c.getSharedPreferences("nt", Context.MODE_PRIVATE).edit().putString("music_last_pkg", p).apply()
            return p
        }
        return c.getSharedPreferences("nt", Context.MODE_PRIVATE).getString("music_last_pkg", null) ?: YTM
    }

    /** The name of that app, for the search box. */
    fun searchName(c: Context): String {
        val p = searchPackage(c)
        return when {
            p == YTM -> "YouTube Music"
            p == YT -> "YouTube"
            p == "com.spotify.music" -> "Spotify"
            else -> try {
                c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(p, 0)).toString()
            } catch (e: Throwable) {
                "the music app"
            }
        }
    }

    /** A search address the app is known to open on its search results (null = no known one). */
    private fun searchUri(pkg: String, q: String): Uri? = when {
        isYtm(pkg) -> Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(q))
        else -> searchUriOther(pkg, q)
    }

    private fun searchUriOther(pkg: String, q: String): Uri? = when (pkg) {
        YT -> Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))
        "com.spotify.music" -> Uri.parse("spotify:search:" + Uri.encode(q))
        "deezer.android.app" -> Uri.parse("deezer://www.deezer.com/search/" + Uri.encode(q))
        else -> null
    }

    /**
     * Opens the search for [query] in whatever app is playing (or in [forcePkg]). Several ways are tried in turn, the app
     * that knows its own search comes first: YouTube by its search action, YouTube Music / Spotify / Deezer by their
     * search address, any other music app by Android's standard music search (it may start the best match by itself).
     * The web page of YouTube Music is the last fallback.
     */
    fun search(c: Context, query: String, forcePkg: String? = null): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        val pkg = forcePkg ?: searchPackage(c)
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        fun view(pkg: String): Intent? = searchUri(pkg, q)?.let { Intent(Intent.ACTION_VIEW, it).setPackage(pkg) }
        fun playFromSearch() = Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(pkg)
            .putExtra(SearchManager.QUERY, q).putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
        fun plainSearch() = Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra(SearchManager.QUERY, q).putExtra("query", q)
        val attempts = ArrayList<Intent>()
        when {
            pkg == YT -> { attempts.add(plainSearch()); view(pkg)?.let { attempts.add(it) } }
            isYtm(pkg) -> { view(pkg)?.let { attempts.add(it) }; attempts.add(playFromSearch()); attempts.add(plainSearch()) }
            else -> { view(pkg)?.let { attempts.add(it) }; attempts.add(playFromSearch()); attempts.add(plainSearch()) }
        }
        attempts.add(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(q))))
        for (i in attempts) {
            try {
                c.startActivity(i.addFlags(flags))
                return true
            } catch (e: Throwable) {
                // this app does not take that one: try the next way
            }
        }
        return false
    }

    /**
     * The "Search" item of the app's long-press menu (its static app shortcut), read from the app's own shortcuts file:
     * the same intent the launcher starts. Null when the app has no such item there (a shortcut the app adds while it runs
     * cannot be read), or when its target is not open to other apps.
     */
    fun shortcutIntent(c: Context, pkg: String, word: String = "search", needExported: Boolean = true): Intent? = try {
        val pm = c.packageManager
        val cn = pm.getLaunchIntentForPackage(pkg)?.component
        log(c, pkg + " launcher activity=" + (cn?.className ?: "NONE (not visible to NotifTiles)"))
        val resId = if (cn == null) 0 else pm.getActivityInfo(cn, PackageManager.GET_META_DATA).metaData?.getInt("android.app.shortcuts") ?: 0
        if (resId == 0) {
            log(c, pkg + " no android.app.shortcuts entry")
            null
        } else {
            val res = pm.getResourcesForApplication(pkg)
            val xml = res.getXml(resId)
            val ns = "http://schemas.android.com/apk/res/android"
            var found: Intent? = null
            var matches = false
            var last: Intent? = null
            var ev = xml.eventType
            while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT && found == null) {
                if (ev == org.xmlpull.v1.XmlPullParser.START_TAG) {
                    when (xml.name) {
                        "shortcut" -> {
                            val id = xml.getAttributeValue(ns, "shortcutId").orEmpty()
                            val lr = xml.getAttributeResourceValue(ns, "shortcutShortLabel", 0)
                            val label = if (lr != 0) try { res.getString(lr) } catch (e: Throwable) { "" } else xml.getAttributeValue(ns, "shortcutShortLabel").orEmpty()
                            matches = id.contains(word, true) || label.contains(word, true)
                            log(c, pkg + " shortcut id=" + id + " label=" + label + (if (matches) " (matches)" else ""))
                            last = null
                        }
                        "intent" -> {
                            val action = xml.getAttributeValue(ns, "action")
                            val tp = xml.getAttributeValue(ns, "targetPackage") ?: pkg
                            val tc = xml.getAttributeValue(ns, "targetClass")
                            val data = xml.getAttributeValue(ns, "data")
                            val i = Intent(action ?: Intent.ACTION_MAIN)
                            if (tc != null) i.setClassName(tp, tc) else i.setPackage(tp)
                            if (data != null) i.data = Uri.parse(data)
                            last = i
                        }
                        "extra" -> {
                            val n = xml.getAttributeValue(ns, "name")
                            val v = xml.getAttributeValue(ns, "value")
                            if (n != null && v != null) {
                                when {
                                    v == "true" || v == "false" -> last?.putExtra(n, v == "true")
                                    v.toIntOrNull() != null -> last?.putExtra(n, v.toInt())
                                    else -> last?.putExtra(n, v)
                                }
                            }
                        }
                    }
                } else if (ev == org.xmlpull.v1.XmlPullParser.END_TAG && xml.name == "shortcut") {
                    if (matches && last != null) found = last
                    matches = false
                }
                ev = xml.next()
            }
            val f = found
            if (f == null) {
                why(c, "music_search_why_sc", pkg + ": no Search item in its shortcut list")
                null
            } else {
                val ri = pm.resolveActivity(f, 0)
                log(c, pkg + " search target " + (f.component?.className ?: f.action) + " exported=" + ri?.activityInfo?.exported)
                if (!needExported || (ri != null && ri.activityInfo.exported)) {
                    why(c, "music_search_why_sc", pkg + ": Search shortcut opens " + (f.component?.className ?: f.action))
                    f.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                } else {
                    // The shortcut's own screen is private to the app (only the launcher may open it). Its action may still be open to other apps.
                    val a = f.action
                    val byAction = if (a == null) null else Intent(a).setPackage(pkg).also { b -> b.data = f.data; f.extras?.let { b.putExtras(it) } }
                    val rb = byAction?.let { try { pm.resolveActivity(it, 0) } catch (e: Throwable) { null } }
                    if (byAction != null && rb?.activityInfo?.exported == true) {
                        why(c, "music_search_why_sc", pkg + ": its Search screen is private; used its action " + a)
                        byAction.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    } else {
                        why(c, "music_search_why_sc", pkg + ": its Search screen is private (" + (f.component?.className ?: a) + ") and has no public action")
                        null
                    }
                }
            }
        }
    } catch (e: Throwable) {
        null
    }

    /**
     * What the search icon opens by default: the SEARCH SCREEN of the app that is playing (you type there), not a box of
     * ours. Each app gets the address it knows; if none resolves, the app itself is opened. Null when nothing can open.
     */
    private val searchCache = HashMap<String, Intent?>()

    /** An exported screen of the app whose class name contains "search" (opened to other apps), or null. */
    @Suppress("DEPRECATION")
    private fun searchScreen(c: Context, pkg: String): Intent? = try {
        c.packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES).activities
            ?.firstOrNull { it.exported && it.enabled && it.permission == null && it.name.contains("search", true) }
            ?.let { Intent().setClassName(pkg, it.name) }
    } catch (e: Throwable) {
        null
    }

    /** Notes why the search icon opens what it opens, so Arrange & resize can show it and a wrong pick can be read. */
    /** Whether NotifTiles is the home app. Only then can the launcher's own shortcut list and starter be used. */
    fun isHome(c: Context): Boolean = try {
        c.getSystemService(android.app.role.RoleManager::class.java).isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
    } catch (e: Throwable) {
        false
    }

    /** The id of the app's Search item from the launcher's list, dynamic items included (home app only), or null. */
    private fun launcherSearchId(c: Context, pkg: String): String? = try {
        val la = c.getSystemService(android.content.pm.LauncherApps::class.java)
        val q = android.content.pm.LauncherApps.ShortcutQuery()
            .setPackage(pkg)
            .setQueryFlags(
                android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        val all = la.getShortcuts(q, android.os.Process.myUserHandle()).orEmpty()
        log(c, pkg + " launcher lists " + all.size + " shortcut(s): " + all.joinToString { it.id + "/" + it.shortLabel })
        all.firstOrNull { s -> s.isEnabled && (s.id.contains("search", true) || s.shortLabel?.toString()?.contains("search", true) == true) }?.id
    } catch (e: Throwable) {
        log(c, pkg + " launcher query failed: " + e.javaClass.simpleName)
        null
    }

    /** Adds one timed line to the search log (kept in preferences, saved to Downloads from Arrange & resize). */
    fun log(c: Context, line: String) {
        try {
            val sp = c.getSharedPreferences("nt", Context.MODE_PRIVATE)
            val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
            val text = (sp.getString("music_search_log", "") ?: "") + time + " " + line + "\n"
            sp.edit().putString("music_search_log", text.takeLast(60000)).apply()
        } catch (e: Throwable) {
        }
    }

    fun searchLog(c: Context): String = c.getSharedPreferences("nt", Context.MODE_PRIVATE).getString("music_search_log", "").orEmpty()

    /** Empties the log and forgets the search choices, so the next tap on the tile is checked again. */
    fun clearLog(c: Context) {
        try { c.getSharedPreferences("nt", Context.MODE_PRIVATE).edit().remove("music_search_log").apply() } catch (e: Throwable) { }
        searchCache.clear()
        listedScreens.clear()
    }

    private val listedScreens = HashSet<String>()

    /**
     * Writes every screen of [pkg] that is open to other apps into the search log, once per package until the log is
     * cleared. Screens with "search" in the name are marked and also repeated in one line at the top.
     */
    @Suppress("DEPRECATION")
    private fun logScreens(c: Context, pkg: String) {
        if (!listedScreens.add(pkg)) return
        try {
            val all = c.packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES).activities.orEmpty()
            val open = all.filter { it.exported && it.enabled }
            val hits = open.filter { it.name.contains("search", true) }
            val privateHits = all.filter { !(it.exported && it.enabled) && it.name.contains("search", true) }
            log(c, "SCREENS $pkg: ${all.size} screens, ${open.size} open to other apps, ${hits.size} open with search in the name")
            log(c, "SEARCH-NAMED OPEN: " + (if (hits.isEmpty()) "none" else hits.joinToString { it.name.removePrefix("$pkg.") + (if (it.permission != null) " (needs permission)" else "") }))
            log(c, "SEARCH-NAMED PRIVATE: " + (if (privateHits.isEmpty()) "none" else privateHits.joinToString { it.name.removePrefix("$pkg.") }))
            for (a in open) {
                val mark = if (a.name.contains("search", true)) "  <== SEARCH" else ""
                log(c, "open " + a.name.removePrefix("$pkg.") + (if (a.permission != null) " [permission]" else "") + mark)
            }
        } catch (e: Throwable) {
            log(c, "SCREENS $pkg: could not be read (" + e.javaClass.simpleName + ")")
        }
    }

    /** Saves the log as Downloads/notiftiles_search_log.txt (replacing the previous save). */
    fun saveLog(c: Context): Boolean = try {
        val resolver = c.contentResolver
        val files = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
        resolver.delete(files, android.provider.MediaStore.Downloads.DISPLAY_NAME + " = ?", arrayOf("notiftiles_search_log.txt"))
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "notiftiles_search_log.txt")
            put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(files, values) ?: throw IllegalStateException("no Downloads entry")
        resolver.openOutputStream(uri)?.use { it.write(searchLog(c).toByteArray()) }
        val done = android.content.ContentValues().apply { put(android.provider.MediaStore.Downloads.IS_PENDING, 0) }
        resolver.update(uri, done, null, null)
        true
    } catch (e: Throwable) {
        false
    }

    private fun why(c: Context, key: String, text: String) {
        try { c.getSharedPreferences("nt", Context.MODE_PRIVATE).edit().putString(key, text).apply() } catch (e: Throwable) { }
    }

    fun searchIntent(c: Context): Intent? {
        val pkg = searchPackage(c)
        logScreens(c, pkg)
        if (!isYtm(pkg)) logScreens(c, YTM)
        val viaHelper = isYtm(pkg) && RecorderTapService.enabled(c)
        val key = (if (isHome(c)) "$pkg|home" else pkg) + (if (viaHelper) "|helper" else "")
        if (searchCache.containsKey(key)) return searchCache[key]
        val i = searchIntentFor(c, pkg)
        log(c, pkg + " FINAL " + (i?.getStringExtra("intent") ?: i?.component?.className ?: i?.action ?: "nothing") + " / fallback " + (i?.getStringExtra("fallback") ?: "-"))
        searchCache[key] = i
        return i
    }

    /**
     * The app's own Search shortcut, started the way the panel starts a shortcut you add (even when the app does not
     * export its screen; the launcher can start it). If that fails, the search address rules apply.
     */
    private fun searchIntentFor(c: Context, pkg: String): Intent? {
        // YouTube Music does not open its search screen to other apps: open it and let the accessibility helper tap Search
        if (isYtm(pkg) && RecorderTapService.enabled(c)) {
            log(c, pkg + " search by accessibility helper (opens the app, taps Search)")
            return Intent(c, YtmSearchLaunch::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (isYtm(pkg)) log(c, pkg + " accessibility helper is OFF, so the search address is used instead")
        val fallback = buildSearchIntent(c, pkg)
        // As the home app the launcher starts the app's own Search item, dynamic ones too, the same as its long press
        val id = if (isHome(c)) launcherSearchId(c, pkg) else null
        if (id != null) {
            log(c, pkg + " starting launcher Search item " + id)
            return Intent(c, ShortcutLaunch::class.java)
                .putExtra("pkg", pkg)
                .putExtra("id", id)
                .putExtra("fallback", fallback?.toUri(Intent.URI_INTENT_SCHEME))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val sc = shortcutIntent(c, pkg, "search", false) ?: return fallback
        return Intent(c, ShortcutLaunch::class.java)
            .putExtra("intent", sc.toUri(Intent.URI_INTENT_SCHEME))
            .putExtra("fallback", fallback?.toUri(Intent.URI_INTENT_SCHEME))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun buildSearchIntent(c: Context, pkg: String): Intent? {
        val pm = c.packageManager
        val list = ArrayList<Intent>()
        // YouTube: the action behind the Search item of its long-press menu, sent straight to its main screen (opens the search bar with the keyboard)
        if (pkg == YT) {
            val yt = Intent("com.google.android.youtube.action.open.search").setClassName(pkg, "com.google.android.apps.youtube.app.WatchWhileActivity")
            val ri = try { pm.resolveActivity(yt, 0) } catch (e: Throwable) { null }
            if (ri != null && ri.activityInfo.exported) return yt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // Then the Search item of the app's own long-press menu, read from its shortcut list (what the launcher starts).
        // This is the same item for YouTube Music, so the icon opens exactly what a long press on its icon opens.
        shortcutIntent(c, pkg)?.let { return it }
        // Then a screen of the app whose name says search, if the app opens it to other apps (the YouTube app's Search works this way)
        searchScreen(c, pkg)?.let { s ->
            why(c, "music_search_why", pkg + ": search screen " + s.component?.className)
            return s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        when {
            pkg == YT -> {
                // the action behind the Search shortcut of the YouTube icon, then the plain search action, then the results address
                list.add(Intent("com.google.android.youtube.action.open.search").setPackage(pkg))
                list.add(Intent(Intent.ACTION_SEARCH).setPackage(pkg))
                list.add(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=")).setPackage(pkg))
            }
            isYtm(pkg) -> {
                list.add(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search")).setPackage(pkg))
                list.add(Intent("com.google.android.youtube.music.action.search").setPackage(pkg))
                list.add(Intent(Intent.ACTION_SEARCH).setPackage(pkg))
            }
            pkg == "com.spotify.music" -> list.add(Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search")).setPackage(pkg))
            pkg == "deezer.android.app" -> list.add(Intent(Intent.ACTION_VIEW, Uri.parse("deezer://www.deezer.com/search")).setPackage(pkg))
            else -> list.add(Intent(Intent.ACTION_SEARCH).setPackage(pkg))
        }
        for (i in list) {
            val ok = try { pm.resolveActivity(i, 0) != null } catch (e: Throwable) { false }
            if (ok) {
                why(c, "music_search_why", pkg + ": fallback " + i.action + " " + i.data)
                return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return try { pm.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) } catch (e: Throwable) { null }
    }

    /** Opens the music app that is playing (or YouTube Music). */
    fun openPlayer(c: Context) {
        val pkg = now(c)?.pkg ?: YTM
        try {
            val i = c.packageManager.getLaunchIntentForPackage(pkg) ?: return
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Throwable) {
        }
    }

    /** Called when the notification service connects: redraws the widget whenever the song or the play state changes. */
    fun watch(c: Context) {
        appCtx = c.applicationContext
        try {
            val mgr = c.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            manager = mgr
            val cn = ComponentName(c, NotifListener::class.java)
            sessionsListener?.let { mgr.removeOnActiveSessionsChangedListener(it) }
            val l = MediaSessionManager.OnActiveSessionsChangedListener { list -> track(list ?: emptyList()); later() }
            sessionsListener = l
            mgr.addOnActiveSessionsChangedListener(l, cn)
            track(mgr.getActiveSessions(cn))
        } catch (e: Throwable) {
            // no notification access: the tile then says so
        }
    }

    fun unwatch() {
        try {
            sessionsListener?.let { manager?.removeOnActiveSessionsChangedListener(it) }
        } catch (e: Throwable) {
        }
        sessionsListener = null
        for ((mc, cb) in callbacks) try { mc.unregisterCallback(cb) } catch (e: Throwable) { }
        callbacks.clear()
    }

    private fun track(list: List<MediaController>) {
        for ((mc, cb) in callbacks.toList()) if (list.none { it.sessionToken == mc.sessionToken }) {
            try { mc.unregisterCallback(cb) } catch (e: Throwable) { }
            callbacks.remove(mc)
        }
        for (mc in list) {
            if (callbacks.keys.any { it.sessionToken == mc.sessionToken }) continue
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) = later()
                override fun onPlaybackStateChanged(state: PlaybackState?) = later()
                override fun onSessionDestroyed() = later()
            }
            try { mc.registerCallback(cb, handler); callbacks[mc] = cb } catch (e: Throwable) { }
        }
    }

    /** One redraw for a burst of changes. */
    private fun later() {
        nowAt = 0L
        handler.removeCallbacks(redraw)
        handler.postDelayed(redraw, 80)
        // alpha247: the system can still list a closed player for a moment, so look again shortly after
        handler.postDelayed(redraw, 1500)
        handler.postDelayed(redraw, 5000)
    }

    /** What the tile says: the song, or why there is none. */
    fun line(c: Context): String {
        if (!Access.enabled(c)) return "Allow notification access"
        val n = now(c) ?: return "Nothing playing"
        val t = n.title.ifEmpty { "Playing" }
        return if (n.artist.isEmpty()) t else "$t · ${n.artist}"
    }
}

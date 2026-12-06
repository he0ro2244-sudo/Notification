package com.example.notiftiles

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
    const val ACTION = "com.example.notiftiles.MUSIC"

    class Now(val title: String, val artist: String, val playing: Boolean, val pkg: String)

    private val handler = Handler(Looper.getMainLooper())
    private var manager: MediaSessionManager? = null
    private var sessionsListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val callbacks = HashMap<MediaController, MediaController.Callback>()
    private val redraw = Runnable { try { TilesWidget.refresh(appCtx!!) } catch (e: Throwable) { } }
    private var appCtx: Context? = null

    private fun sessions(c: Context): List<MediaController> = try {
        val mgr = c.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        mgr.getActiveSessions(ComponentName(c, NotifListener::class.java))
    } catch (e: Throwable) {
        // no notification access yet, or the system refused
        emptyList()
    }

    /** The session to show: one that is playing, else the one with a song, else the first. */
    private fun pick(list: List<MediaController>): MediaController? =
        list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull { it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().isNotEmpty() }
            ?: list.firstOrNull()

    /** What is playing now, or null when no music app has a session. */
    fun now(c: Context): Now? {
        val mc = pick(sessions(c)) ?: return null
        val md = mc.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = (md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty()
        val st = mc.playbackState?.state
        val playing = st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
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
        val mc = pick(sessions(c)) ?: return false
        val t = mc.transportControls
        try {
            when (what) {
                "prev" -> t.skipToPrevious()
                "next" -> t.skipToNext()
                else -> if (mc.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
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
        return when (p) {
            YTM -> "YouTube Music"
            YT -> "YouTube"
            "com.spotify.music" -> "Spotify"
            else -> try {
                c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(p, 0)).toString()
            } catch (e: Throwable) {
                "the music app"
            }
        }
    }

    /** A search address the app is known to open on its search results (null = no known one). */
    private fun searchUri(pkg: String, q: String): Uri? = when (pkg) {
        YT -> Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))
        YTM -> Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(q))
        "com.spotify.music" -> Uri.parse("spotify:search:" + Uri.encode(q))
        "deezer.android.app" -> Uri.parse("deezer://www.deezer.com/search/" + Uri.encode(q))
        else -> null
    }

    /**
     * Opens the search for [query] in whatever app is playing. YouTube, YouTube Music, Spotify and Deezer open on their
     * search results. Any other music app is asked to search by the standard Android music search (it may start the best
     * match by itself; that is the app's choice). The app's web page (YouTube Music) is the last fallback.
     */
    fun search(c: Context, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        val pkg = searchPackage(c)
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        searchUri(pkg, q)?.let { uri ->
            try {
                c.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg).addFlags(flags))
                return true
            } catch (e: Throwable) {
                // not installed or it did not take the address: try the next way
            }
        }
        if (searchUri(pkg, q) == null) {
            try {
                c.startActivity(Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(pkg)
                    .putExtra(SearchManager.QUERY, q).addFlags(flags))
                return true
            } catch (e: Throwable) {
            }
        }
        return try {
            c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(q))).addFlags(flags))
            true
        } catch (e: Throwable) {
            false
        }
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
        handler.removeCallbacks(redraw)
        handler.postDelayed(redraw, 250)
    }

    /** What the tile says: the song, or why there is none. */
    fun line(c: Context): String {
        if (!Access.enabled(c)) return "Allow notification access"
        val n = now(c) ?: return "Nothing playing"
        val t = n.title.ifEmpty { "Playing" }
        return if (n.artist.isEmpty()) t else "$t · ${n.artist}"
    }
}

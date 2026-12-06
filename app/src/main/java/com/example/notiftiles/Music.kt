package com.example.notiftiles

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
        return Now(title, artist, playing, mc.packageName)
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

    /** Opens YouTube Music on the search results for [query] (the web page of YouTube Music when the app is not installed). */
    fun search(c: Context, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        val uri = Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(q))
        val app = Intent(Intent.ACTION_VIEW, uri).setPackage(YTM).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            c.startActivity(app)
            return true
        } catch (e: Throwable) {
            // YouTube Music is not installed: the same search in the browser
        }
        return try {
            c.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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

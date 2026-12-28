package com.example.notiftiles

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.util.TypedValue
import android.service.notification.StatusBarNotification
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class TilesWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_CLEAR) {
            Alive.go(context, "clear", 1500)
            // Taken at the tap: a message that arrives while the broom sweeps is not cleared
            val keys = Feed.items(context).filter { it.isClearable }.map { it.key }
            val clearNow = {
                if (Prefs.clearMode(context) == 1) {
                    Extras.markAllRead(context)
                } else {
                    val svc = NotifListener.instance
                    if (svc != null && keys.isNotEmpty()) Feed.cancelKeys(svc, keys)
                }
                refresh(context)
            }
            // alpha186: one tap under the messages: a gust blows the tiles off to the side and they are cleared
            val wind = intent.getBooleanExtra("footer", false) && Prefs.aliveOn(context) && Alive.chosen(context, "clear") != "off"
            if (!wind) clearNow() else {
                val pending = goAsync()
                val main = android.os.Handler(android.os.Looper.getMainLooper())
                val frames = 6
                for (i in 1..frames) main.postDelayed({ blow(context, i / frames.toFloat()) }, i * 30L)
                main.postDelayed({ clearNow() }, frames * 30L + 10L)
                // the empty list is in place by now: bring the area back, so new messages show
                main.postDelayed({ try { blow(context, 0f) } finally { pending.finish() } }, frames * 30L + 450L)
            }
        }
        if (intent.action == ACTION_TICK) {
            Extras.tick(context)
            refresh(context)
        }
        if (intent.action == ACTION_PAGE_PREV || intent.action == ACTION_PAGE_NEXT) {
            val total = Arrange.tileCount(context, Feed.items(context))
            Arrange.move(context, "w", total, if (intent.action == ACTION_PAGE_NEXT) 1 else -1)
            refresh(context)
        }
        if (intent.action == Music.ACTION) musicTap(context, intent.getStringExtra("cmd") ?: "")
        if (intent.action == ACTION_WEATHER) fetchWeatherAsync(context)
        if (intent.action == ACTION_REFRESH_ALL) {
            Music.reload(context)
            // Re-count messages, redraw everything and fetch fresh weather.
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, TilesWidget::class.java))
            for (id in ids) mgr.updateAppWidget(id, build(context, id))
            refresh(context)
            android.widget.Toast.makeText(context, "Refreshing…", android.widget.Toast.LENGTH_SHORT).show()
            Alive.go(context, "refresh", 10000)
            fetchWeatherAsync(context, true)
        }
    }

    override fun onEnabled(context: Context) {
        scheduleWeather(context)
        Extras.tick(context)
    }

    override fun onDisabled(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        am.cancel(weatherPending(context))
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        scheduleWeather(context)
        Extras.tick(context)
        Prefs.swipeDefaultsOnce(context)
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, build(context, id))
        fetchWeatherAsync(context)
    }

    private fun fetchWeatherAsync(context: Context, tell: Boolean = false) {
        val app = context.applicationContext
        val pr = goAsync()
        Thread {
            try {
                val ok = Weather.fetch(app)
                refresh(app)
                if (tell) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        android.widget.Toast.makeText(
                            app,
                            if (ok) "Refreshed: " + Weather.summary(app) else "Could not reach the weather service",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } finally {
                Alive.end(app, "refresh")
                pr.finish()
            }
        }.start()
    }

    companion object {
        private const val WEATHER_EVERY_MS = 15 * 60 * 1000L

        private fun weatherPending(ctx: Context): PendingIntent {
            val i = Intent(ctx, TilesWidget::class.java).setAction(ACTION_WEATHER)
            return PendingIntent.getBroadcast(ctx, 99, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        /** Refreshes the weather about every 15 minutes, even when nothing else updates the widget. */
        fun scheduleWeather(ctx: Context) {
            try {
                val am = ctx.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                am.setInexactRepeating(
                    android.app.AlarmManager.ELAPSED_REALTIME,
                    android.os.SystemClock.elapsedRealtime() + WEATHER_EVERY_MS,
                    WEATHER_EVERY_MS,
                    weatherPending(ctx)
                )
            } catch (e: Exception) {
                // widget still updates on its normal schedule
            }
        }

        const val ACTION_CLEAR = "com.example.notiftiles.CLEAR_ALL"
        const val ACTION_REFRESH_ALL = "com.example.notiftiles.REFRESH_ALL"
        const val ACTION_WEATHER = "com.example.notiftiles.REFRESH_WEATHER"
        const val ACTION_TICK = "com.example.notiftiles.TICK"
        const val ACTION_PAGE_PREV = "com.example.notiftiles.PAGE_PREV"
        const val ACTION_PAGE_NEXT = "com.example.notiftiles.PAGE_NEXT"

        /** True only while Move draws its preview: every part is drawn then, so it can be dragged even when the inbox is empty. */
        @Volatile var ignoreHideEmpty = false

        /** Width (dp) of the Move preview while Move draws it (0 otherwise): the count is kept inside it, as the preview can be narrower than the widget. */
        @Volatile var moveWidthDp = 0f

        // One view per item. Each item is added into the row it sits in (top row or Inbox row), see addItems.
        val ITEM_VIEW = mapOf(
            "clock" to R.id.wclock, "weather" to R.id.wweather, "date" to R.id.wdate, "maps" to R.id.wloc,
            "merge" to R.id.wmerge, "merge2" to R.id.wmerge2, "title" to R.id.hdr_title, "count" to R.id.count_box, "bell" to R.id.bell_box, "mic" to R.id.wmic,
            "note" to R.id.wnote, "clear" to R.id.wclear, "edit" to R.id.wedit, "gear" to R.id.wset, "music" to R.id.wmusic
        )
        private val ITEM_LAYOUT = mapOf(
            "clock" to R.layout.item_clock, "weather" to R.layout.item_weather, "date" to R.layout.item_date,
            "maps" to R.layout.item_where, "title" to R.layout.item_title, "count" to R.layout.item_count, "bell" to R.layout.item_bell,
            "mic" to R.layout.item_mic, "note" to R.layout.item_note, "clear" to R.layout.item_clear,
            "edit" to R.layout.item_edit, "gear" to R.layout.item_gear, "music" to R.layout.item_music
        )

        /** Free layout: every item that can be placed anywhere, and the view that stands for it. */
        val FREE_VIEW: Map<String, Int> = ITEM_VIEW + mapOf(
            "d0" to R.id.dial0, "d1" to R.id.dial1, "d2" to R.id.dial2, "d3" to R.id.dial3, "d4" to R.id.dial4,
            "q0" to R.id.quick0, "q1" to R.id.quick1, "q2" to R.id.quick2, "q3" to R.id.quick3, "q4" to R.id.quick4,
            "merge3" to R.id.wmerge3, "merge4" to R.id.wmerge4, "refresh" to R.id.wrefreshf, "updated" to R.id.wupdatedf
        )
        private val FREE_LAYOUT = mapOf(
            "clock" to R.layout.item_clock, "weather" to R.layout.item_weather, "date" to R.layout.item_date,
            "maps" to R.layout.item_free_where, "merge" to R.layout.item_merge, "merge2" to R.layout.item_merge2, "title" to R.layout.item_free_title,
            "count" to R.layout.item_count, "bell" to R.layout.item_bell, "mic" to R.layout.item_mic, "note" to R.layout.item_note,
            "clear" to R.layout.item_clear, "edit" to R.layout.item_edit, "gear" to R.layout.item_gear, "music" to R.layout.item_music,
            "d0" to R.layout.item_dial0, "d1" to R.layout.item_dial1, "d2" to R.layout.item_dial2,
            "d3" to R.layout.item_dial3, "d4" to R.layout.item_dial4,
            "q0" to R.layout.item_quick0, "q1" to R.layout.item_quick1, "q2" to R.layout.item_quick2,
            "q3" to R.layout.item_quick3, "q4" to R.layout.item_quick4,
            "refresh" to R.layout.item_free_refresh, "updated" to R.layout.item_free_updated
        )
        private val W_CLOCK = intArrayOf(R.id.wclock)
        private val W_WEATHER = intArrayOf(R.id.wweather)
        private val W_DATE = intArrayOf(R.id.wdate)
        private val W_MERGE = intArrayOf(R.id.wmerge)
        // The Where to? box (one view; it sits where the Move screen put it)
        private val W_LOC = intArrayOf(R.id.wloc)
        private val W_PIN = intArrayOf(R.id.wpin)
        private val W_WW = intArrayOf(R.id.ww)

        private val BLOCK_LAYOUT = mapOf(
            "top" to R.layout.widget_blk_top, "dial" to R.layout.widget_blk_dial,
            "quick" to R.layout.widget_blk_quick, "head" to R.layout.widget_blk_header
        )
        /** Gear, refresh, Clear all and pencil: with Auto on they use the full-strength automatic ink (the "secondary" colour is only 70 % opaque, which looked dim). */
        private fun iconSub(ctx: Context, sub: Int): Int {
            val ov = Prefs.textColorEff(ctx)
            return if (Prefs.textAuto(ctx) && ov != 0) WallpaperTheme.readable(ctx, ov) else sub
        }

        private fun bs(ctx: Context, key: String): Float = Prefs.blockScale(ctx, key) / 100f
        private fun isc(ctx: Context, key: String): Float = Prefs.itemScale(ctx, key) / 100f
        private fun psc(ctx: Context, key: String): Float = Prefs.partSize(ctx, key) / 100f
        private fun wst(ctx: Context, key: String): Float = Prefs.itemW(ctx, key) / 100f
        private fun hst(ctx: Context, key: String): Float = Prefs.itemH(ctx, key) / 100f

        // ---- Music tile taps: answered at once, then the tile alone is redrawn
        private val musicUi = android.os.Handler(android.os.Looper.getMainLooper())

        /** The text size of one button of the music tile. Words are smaller than symbols so four of them still fit. */
        private fun buttonSp(ctx: Context, id: Int, label: String): Float {
            val base = if (label.length > 2) 11f else if (id == R.id.wmusic_search) 16f else 18f
            return base * isc(ctx, "w_music") * psc(ctx, "music")
        }

        /**
         * A tap on the music tile. The button answers before the player does: it swells and the play button already shows
         * the state it is about to take. The player is then asked, and the tile redrawn twice (it changes a moment later).
         * Only the music tile is sent to the launcher, so each step is cheap.
         */
        fun musicTap(ctx: Context, cmd: String) {
            val app = ctx.applicationContext
            // a quick second tap replaces the steps still pending from the first
            musicUi.removeCallbacksAndMessages(null)
            if (cmd == "close") {
                Music.close(app)
                refresh(app)
                return
            }
            if (cmd == "open") Music.openPlayer(app) else {
                musicPress(app, cmd)
                Music.command(app, cmd)
            }
            musicUi.postDelayed({ musicRedraw(app) }, 150)
            musicUi.postDelayed({ musicRedraw(app) }, 380)
            // once more after the tap is no longer taken on trust: the button then shows what the player really does
            musicUi.postDelayed({ musicRedraw(app) }, 2000)
        }

        /** The press: the tapped button grows at once, then settles a moment later. */
        private fun musicPress(app: Context, cmd: String) {
            val id = when (cmd) { "prev" -> R.id.wmusic_prev; "next" -> R.id.wmusic_next; "play" -> R.id.wmusic_play; else -> return }
            try {
                val now = try { Music.now(app) } catch (e: Throwable) { null }
                // after a play / pause tap the button shows the other state at once; with nothing playing it keeps its look
                val label = when (id) {
                    R.id.wmusic_prev -> Music.icon(app, "prev")
                    R.id.wmusic_next -> Music.icon(app, "next")
                    else -> Music.icon(app, if (now == null) "play" else if (now.playing) "play" else "pause")
                }
                val mgr = AppWidgetManager.getInstance(app)
                val ids = mgr.getAppWidgetIds(ComponentName(app, TilesWidget::class.java))
                if (ids.isEmpty()) return
                val rv = RemoteViews(app.packageName, tilesLayout(app))
                rv.setTextViewText(id, label)
                rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, buttonSp(app, id, label) * 1.3f)
                for (w in ids) mgr.partiallyUpdateAppWidget(w, rv)
                // the second step: a little smaller, on its way back to normal
                musicUi.postDelayed({ musicStep(app, id, label, 1.12f) }, 70)
            } catch (e: Throwable) {
                // the tile redraws on its own a moment later
            }
        }

        private fun musicStep(app: Context, id: Int, label: String, scale: Float) {
            try {
                val mgr = AppWidgetManager.getInstance(app)
                val ids = mgr.getAppWidgetIds(ComponentName(app, TilesWidget::class.java))
                val rv = RemoteViews(app.packageName, tilesLayout(app))
                rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, buttonSp(app, id, label) * scale)
                for (w in ids) mgr.partiallyUpdateAppWidget(w, rv)
            } catch (e: Throwable) {
            }
        }

        /** Redraws only the music tile, with what the player says now. Cheaper than the whole widget. */
        fun musicRedraw(ctx: Context) {
            try {
                val app = ctx.applicationContext
                val mgr = AppWidgetManager.getInstance(app)
                val ids = mgr.getAppWidgetIds(ComponentName(app, TilesWidget::class.java))
                if (ids.isEmpty()) return
                // The music tile appeared or went away: the message tiles must move too, so draw the whole widget
                if (Prefs.freeOn(app)) {
                    val pos = placesNow(app)
                    val want = autoGridTop(app, pos) ?: -1f
                    if (want != lastAutoTop || (Prefs.showItem(app, "w_music") && !musicAutoHidden(app)) != lastMusicOn) { rebuildAll(app); return }
                }
                val rv = RemoteViews(app.packageName, tilesLayout(app))
                renderMusic(rv, app)
                for (w in ids) mgr.partiallyUpdateAppWidget(w, rv)
            } catch (e: Throwable) {
            }
        }

        private fun clickAll(rv: RemoteViews, ids: IntArray, pi: PendingIntent) {
            for (id in ids) rv.setOnClickPendingIntent(id, pi)
        }

        private val DIAL_CIRCLE = intArrayOf(R.id.dc0, R.id.dc1, R.id.dc2, R.id.dc3, R.id.dc4)
        private val DIAL_NAME = intArrayOf(R.id.dn0, R.id.dn1, R.id.dn2, R.id.dn3, R.id.dn4)
        /** The refresh icon in the message area, and its free copy (used once it has been moved with Move). */
        private val UPDATED_IDS = intArrayOf(R.id.wupdated, R.id.wupdatedf)
        private val REFRESH_IDS = intArrayOf(R.id.wrefresh, R.id.wrefreshf)

        /**
         * alpha171: the views where Clear all and Refresh were drawn by the last full build (the top row, or a merged
         * shape, or a moved copy). Their animation plays on these, so it follows the button wherever it is.
         */
        private object Placed {
            private val clearSet = java.util.Collections.synchronizedSet(LinkedHashSet<Int>())
            private val refreshSet = java.util.Collections.synchronizedSet(LinkedHashSet<Int>())
            fun reset() { clearSet.clear(); refreshSet.clear() }
            fun addClear(id: Int) { clearSet.add(id) }
            fun addRefresh(id: Int) { refreshSet.add(id) }
            fun clearViews(): IntArray = (setOf(R.id.wclear) + clearSet).toIntArray()
            fun refreshViews(): IntArray = (REFRESH_IDS.toSet() + refreshSet).toIntArray()
        }
        private val DIAL_BOX = intArrayOf(R.id.dial0, R.id.dial1, R.id.dial2, R.id.dial3, R.id.dial4)
        private val Q_CIRCLE = intArrayOf(R.id.qc0, R.id.qc1, R.id.qc2, R.id.qc3, R.id.qc4)
        private val Q_ICON = intArrayOf(R.id.qi0, R.id.qi1, R.id.qi2, R.id.qi3, R.id.qi4)
        private val Q_NAME = intArrayOf(R.id.qn0, R.id.qn1, R.id.qn2, R.id.qn3, R.id.qn4)
        private val Q_BOX = intArrayOf(R.id.quick0, R.id.quick1, R.id.quick2, R.id.quick3, R.id.quick4)

        // App icons are drawn once and kept for ten minutes: the widget is redrawn on every notification
        private val iconCache = HashMap<String, Pair<Long, android.graphics.Bitmap>>()

        private fun appIconBitmap(ctx: Context, pkg: String): android.graphics.Bitmap? {
            val now = System.currentTimeMillis()
            synchronized(iconCache) {
                val e = iconCache[pkg]
                if (e != null && now - e.first < 10 * 60 * 1000L) return e.second
            }
            val b = drawIcon(ctx, pkg)
            if (b != null) synchronized(iconCache) {
                if (iconCache.size > 24) iconCache.clear()
                iconCache[pkg] = Pair(now, b)
            }
            return b
        }

        private fun drawIcon(ctx: Context, pkg: String): android.graphics.Bitmap? = try {
            val d = ctx.packageManager.getApplicationIcon(pkg)
            val b = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, 96, 96)
            d.draw(android.graphics.Canvas(b))
            b
        } catch (e: Exception) {
            null
        }

        /** The last thing the widget did, shown by Settings > Widget check: "OK" with the merged parts, or the error. */
        fun diag(ctx: Context): String = try {
            ctx.getSharedPreferences("widget_diag", Context.MODE_PRIVATE).getString("text", "") ?: ""
        } catch (_: Throwable) { "" }

        private fun saveDiag(ctx: Context, text: String) {
            try {
                ctx.getSharedPreferences("widget_diag", Context.MODE_PRIVATE).edit().putString("text", text).apply()
            } catch (_: Throwable) { }
        }

        /** The shift of an item on the widget (dp), so the editor puts its box exactly where the widget draws it. */
        fun editorOffset(ctx: Context, key: String): Pair<Float, Float> {
            val nk = nudgeKey(key) ?: return Pair(0f, 0f)
            return Pair(Prefs.itemOffX(ctx, nk).toFloat(), Prefs.itemOffY(ctx, nk).toFloat())
        }

        /** Free layout is on, or the editor is building its preview (the preview is always drawn as free layout). */
        private fun freeNow(ctx: Context): Boolean = Prefs.freeOn(ctx) || com.example.notiftiles.v2.PrefsBridge.preview != null

        fun build(ctx: Context, id: Int): RemoteViews = try {
            buildNow(ctx, id).also {
                saveDiag(ctx, "Last widget build: OK\n" +
                    "Merged parts saved: ${Prefs.mergeExtra(ctx).joinToString(", ")}\n" +
                    "Parts drawn in the second shape: ${mergedExtras(ctx).joinToString(", ")}\n" +
                    "Shape row shown: ${Prefs.mergeExtra(ctx).isNotEmpty()}\n" +
                    "Free layout: ${Prefs.freeOn(ctx)}")
            }
        } catch (e: Throwable) {
            saveDiag(ctx, "Last widget build FAILED: ${e.javaClass.simpleName}: ${e.message}\n" +
                e.stackTrace.take(8).joinToString("\n"))
            throw e
        }

        private fun buildNow(ctx: Context, id: Int): RemoteViews {
            Placed.reset()
            Prefs.countLooseOnce(ctx)
            Prefs.hideWidgetClearOnce(ctx)
            Prefs.refreshInShape1Once(ctx)
            Prefs.unhideButtonsOnce(ctx)
            Feed.useTheme(ctx)
            val rv = RemoteViews(ctx.packageName, tilesLayout(ctx))
            // The sections above the tiles are added in the order chosen in Arrange (they must exist before anything below is set on them).
            // Clear first: the widget host re-applies these steps on every refresh and would otherwise stack a second copy.
            rv.removeAllViews(R.id.blocks)
            rv.removeAllViews(R.id.canvas)
            // The editor's preview is always drawn in free layout, so it shows the layout it is editing
            val free = freeNow(ctx)
            if (free) {
                // Free layout: no rows and no sections, every item is added on its own and placed by applyFree
                addFree(rv, ctx)
            } else {
                // The second shape (merged icons, title, count, Clear all, Where to?, fast dial) gets its own row under the top row
                val order = Prefs.blockOrder(ctx)
                for (key in order) {
                    rv.addView(R.id.blocks, RemoteViews(ctx.packageName, BLOCK_LAYOUT.getValue(key)))
                    if (key == "top") rv.addView(R.id.blocks, RemoteViews(ctx.packageName, R.layout.widget_blk_extra))
                }
                if ("top" !in order) rv.addView(R.id.blocks, RemoteViews(ctx.packageName, R.layout.widget_blk_extra))
                addItems(rv, ctx)
            }

            val svc = Intent(ctx, TilesService::class.java)
            svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
            if (Prefs.swipeThrough(ctx)) {
                // No scrolling list at all in this mode: even an empty list can take an up / down swipe away from the launcher
                rv.setViewVisibility(R.id.gridbox, View.GONE)
                rv.setViewVisibility(R.id.onebox, View.GONE)
            } else {
                val one = columnsNow(ctx) == 1
                rv.setRemoteAdapter(R.id.grid, svc)
                rv.setRemoteAdapter(R.id.onecol, svc)
                rv.setViewVisibility(R.id.gridbox, if (one) View.GONE else View.VISIBLE)
                rv.setViewVisibility(R.id.onebox, if (one) View.VISIBLE else View.GONE)
            }
            if (Prefs.swipeThrough(ctx)) {
                // Swipe-through: the list stays empty (it would take up / down swipes away from the launcher) and the
                // tiles are drawn as fixed views in "tilelist" by fixedTiles(); the "Nothing new" text is handled there.
                rv.setEmptyView(R.id.grid, R.id.nodata)
                rv.setViewVisibility(R.id.tilelist, View.VISIBLE)
            } else {
                rv.setEmptyView(if (columnsNow(ctx) == 1) R.id.onecol else R.id.grid, R.id.empty)
                rv.removeAllViews(R.id.tilelist)
                rv.setViewVisibility(R.id.tilelist, View.GONE)
            }

            val open = Intent(ctx, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // Free layout: the empty space of the top row must not open the panel; only the title and the count do (below)
            if (!free) rv.setOnClickPendingIntent(
                R.id.header,
                PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val newNote = Intent(ctx, PanelActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("key", "note:new")
            rv.setOnClickPendingIntent(
                R.id.wnote,
                PendingIntent.getActivity(ctx, 2, newNote, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val rec = Intent(ctx, RecordActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            rv.setOnClickPendingIntent(
                R.id.wmic,
                PendingIntent.getActivity(ctx, 40, rec, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val clear = Intent(ctx, TilesWidget::class.java).setAction(ACTION_CLEAR)
            rv.setOnClickPendingIntent(
                R.id.wclear,
                PendingIntent.getBroadcast(ctx, 3, clear, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val pagePrev = Intent(ctx, TilesWidget::class.java).setAction(ACTION_PAGE_PREV)
            rv.setOnClickPendingIntent(
                R.id.wprev,
                PendingIntent.getBroadcast(ctx, 50, pagePrev, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val pageNext = Intent(ctx, TilesWidget::class.java).setAction(ACTION_PAGE_NEXT)
            rv.setOnClickPendingIntent(
                R.id.wnext,
                PendingIntent.getBroadcast(ctx, 51, pageNext, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val template = Intent(ctx, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            rv.setPendingIntentTemplate(
                R.id.grid,
                PendingIntent.getActivity(ctx, 1, template, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            rv.setPendingIntentTemplate(
                R.id.onecol,
                PendingIntent.getActivity(ctx, 1, template, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            for (i in 0 until Prefs.DIAL_SLOTS) {
                val dial = Intent(ctx, DialActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("slot", i)
                rv.setOnClickPendingIntent(
                    DIAL_BOX[i],
                    PendingIntent.getActivity(ctx, 10 + i, dial, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                )
            }
            for (i in 0 until Prefs.QUICK_SLOTS) {
                val qi = Intent(ctx, QuickActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("slot", i)
                rv.setOnClickPendingIntent(
                    Q_BOX[i],
                    PendingIntent.getActivity(ctx, 60 + i, qi, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                )
            }
            val wx = Intent(ctx, OpenWeatherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clickAll(rv, W_WEATHER + intArrayOf(R.id.wmc_weather), PendingIntent.getActivity(ctx, 4, wx, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            val clock = Intent(ctx, OpenClockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clickAll(rv, W_CLOCK + intArrayOf(R.id.wmc_clock), PendingIntent.getActivity(ctx, 6, clock, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            mapsIcon(rv, ctx)
            val look = Intent(ctx, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("from_widget", true)
            rv.setOnClickPendingIntent(
                R.id.wset,
                PendingIntent.getActivity(ctx, 8, look, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val all = Intent(ctx, RefreshActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            for (rid in REFRESH_IDS) rv.setOnClickPendingIntent(
                rid,
                PendingIntent.getActivity(ctx, 11, all, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val cal = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            clickAll(rv, W_DATE + intArrayOf(R.id.wmc_date), PendingIntent.getActivity(ctx, 7, cal, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            val where = Intent(ctx, DestinationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("exit_if_nav", true)
            clickAll(rv, W_LOC, PendingIntent.getActivity(ctx, 5, where, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            // alpha190: the bell opens the reminders (Snooze / Off), not the Inbox
            val bells = Intent(ctx, ReminderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            clickAll(rv, intArrayOf(R.id.bell_box, R.id.wmx_bell, R.id.cbell_box, R.id.mx_cbell_box), PendingIntent.getActivity(ctx, 12_000, bells, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            if (free) {
                // The title and the count used to be part of the Inbox row, which opened the panel
                clickAll(rv, intArrayOf(R.id.hdr_title, R.id.count),
                    PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                applyFree(rv, ctx, id)
            }
            // Empty space on the widget: take the tap and do nothing, so the launcher does not treat it as "open the app".
            rv.setOnClickPendingIntent(
                R.id.root,
                PendingIntent.getBroadcast(ctx, 98, Intent(ctx, TilesWidget::class.java).setAction("com.example.notiftiles.NOOP"),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            setDynamic(rv, ctx)
            hideMergedParts(rv, ctx)
            for (n in 2..4) renderExtraShape(rv, ctx, n)
            if (free) followItems(rv, ctx, id)
            moveParts(rv, ctx)
            // alpha224: spacing runs on the finished widget, after items are hidden, filled and moved
            partsSpaced = false
            if (free) autoSpace(rv, ctx, id)
            fitBell(rv, ctx, id)
            // alpha237: the bell is small, so while a reminder waits the count under it opens the reminders too
            if (free && keepBell(ctx) && Reminders.pendingCount(ctx) > 0) {
                val list = Intent(ctx, ReminderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                clickAll(rv, intArrayOf(R.id.wmx_count, R.id.mx_cbell_box), PendingIntent.getActivity(ctx, 12_000, list, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            return rv
        }

        /** alpha214: a part of a merged shape moved on its own (dp). Drawn as a translation, so the other parts stay. */
        fun partShift(ctx: Context, k: String): Pair<Float, Float> = ctx.getSharedPreferences("nt_part", Context.MODE_PRIVATE)
            .let { it.getFloat("x_$k", 0f) to it.getFloat("y_$k", 0f) }

        fun addPartShift(ctx: Context, k: String, dx: Float, dy: Float) {
            val (x, y) = partShift(ctx, k)
            ctx.getSharedPreferences("nt_part", Context.MODE_PRIVATE).edit().putFloat("x_$k", x + dx).putFloat("y_$k", y + dy).apply()
        }

        fun clearPartShifts(ctx: Context) = ctx.getSharedPreferences("nt_part", Context.MODE_PRIVATE).edit().clear().apply()

        fun partViews(): List<Pair<String, Int>> = PART_ID.toList() + XPART_ID.toList()

        private fun moveParts(rv: RemoteViews, ctx: Context) {
            val d = ctx.resources.displayMetrics.density
            for ((k, id) in partViews()) {
                val (x, y) = partShift(ctx, k)
                if (x == 0f && y == 0f) continue
                rv.setFloat(id, "setTranslationX", x * d)
                rv.setFloat(id, "setTranslationY", y * d)
                if (id == R.id.wmx_count) {
                    rv.setFloat(R.id.mx_cbell_box, "setTranslationX", x * d)
                    rv.setFloat(R.id.mx_cbell_box, "setTranslationY", y * d)
                }
            }
        }

        /**
         * alpha213: measures the built widget. If the bell ends past the right edge, the count and bell are pulled back by
         * that much, and the refresh icon moves left if the count would cover it. Works loose or inside a merged shape.
         */
        private fun fitBell(rv: RemoteViews, ctx: Context, widgetId: Int) {
            try {
                val dm = ctx.resources.displayMetrics
                val widthDp = Prefs.widgetRealW(ctx).takeIf { it > 0f }
                    ?: AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
                        .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
                if (widthDp <= 0f) return
                val w = (widthDp * dm.density).toInt()
                val h = (1000 * dm.density).toInt()
                val root = rv.apply(ctx.applicationContext, android.widget.FrameLayout(ctx.applicationContext))
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, w, h)
                // left, top, right, bottom inside the widget; null when the view is not on show
                fun box(id: Int): IntArray? {
                    val v = root.findViewById<View>(id) ?: return null
                    if (v.width <= 0 || v.height <= 0) return null
                    var x = 0
                    var y = 0
                    var p: View = v
                    while (p !== root) {
                        if (p.visibility != View.VISIBLE) return null
                        x += p.left
                        y += p.top
                        p = p.parent as? View ?: return null
                    }
                    return intArrayOf(x, y, x + v.width, y + v.height)
                }
                val margin = 4 * dm.density
                val gap = 6 * dm.density
                for ((countId, bellId) in listOf(R.id.count to R.id.cbell_box, R.id.wmx_count to R.id.mx_cbell_box)) {
                    if (partsSpaced && countId == R.id.wmx_count) continue // already placed by auto spacing
                    val bell = box(bellId) ?: continue
                    val count = box(countId) ?: continue
                    val own = if (countId == R.id.wmx_count) partShift(ctx, "w_count").first * dm.density else 0f
                    val over = bell[2] + own - (w - margin)
                    if (over <= 0f) continue
                    rv.setFloat(countId, "setTranslationX", own - over)
                    rv.setFloat(bellId, "setTranslationX", own - over)
                    val countLeft = count[0] - over
                    for (rid in listOf(R.id.wrefresh, R.id.wmx_refresh)) {
                        val r = box(rid) ?: continue
                        val sameRow = r[1] < count[3] && r[3] > count[1]
                        val cover = r[2] + gap - countLeft
                        if (sameRow && r[0] < count[0] && cover > 0f) rv.setFloat(rid, "setTranslationX", -cover)
                    }
                }
            } catch (e: Exception) {
                ActionLog.add(ctx, "bell fit failed: " + e.message)
            }
        }

        /** Free layout: adds every item to the canvas (the views are placed by applyFree). */
        private fun musicSlot(ctx: Context): Boolean =
            com.example.notiftiles.v2.PrefsBridge.preview == null && !ignoreHideEmpty && Prefs.showItem(ctx, "w_music")

        private fun lettered(ctx: Context, res: Int): Int {
            val f = Prefs.fontFamily(ctx)
            return when {
            res == R.layout.item_clock && f == "casual" -> R.layout.item_clock_f_casual
            res == R.layout.item_clock && f == "cursive" -> R.layout.item_clock_f_cursive
            res == R.layout.item_clock && f == "monospace" -> R.layout.item_clock_f_monospace
            res == R.layout.item_clock && f == "sans-serif-black" -> R.layout.item_clock_f_sans_serif_black
            res == R.layout.item_clock && f == "sans-serif-condensed" -> R.layout.item_clock_f_sans_serif_condensed
            res == R.layout.item_clock && f == "sans-serif-light" -> R.layout.item_clock_f_sans_serif_light
            res == R.layout.item_clock && f == "sans-serif-medium" -> R.layout.item_clock_f_sans_serif_medium
            res == R.layout.item_clock && f == "serif" -> R.layout.item_clock_f_serif
            res == R.layout.item_clock_l && f == "casual" -> R.layout.item_clock_l_f_casual
            res == R.layout.item_clock_l && f == "cursive" -> R.layout.item_clock_l_f_cursive
            res == R.layout.item_clock_l && f == "monospace" -> R.layout.item_clock_l_f_monospace
            res == R.layout.item_clock_l && f == "sans-serif-black" -> R.layout.item_clock_l_f_sans_serif_black
            res == R.layout.item_clock_l && f == "sans-serif-condensed" -> R.layout.item_clock_l_f_sans_serif_condensed
            res == R.layout.item_clock_l && f == "sans-serif-light" -> R.layout.item_clock_l_f_sans_serif_light
            res == R.layout.item_clock_l && f == "sans-serif-medium" -> R.layout.item_clock_l_f_sans_serif_medium
            res == R.layout.item_clock_l && f == "serif" -> R.layout.item_clock_l_f_serif
            res == R.layout.item_date && f == "casual" -> R.layout.item_date_f_casual
            res == R.layout.item_date && f == "cursive" -> R.layout.item_date_f_cursive
            res == R.layout.item_date && f == "monospace" -> R.layout.item_date_f_monospace
            res == R.layout.item_date && f == "sans-serif-black" -> R.layout.item_date_f_sans_serif_black
            res == R.layout.item_date && f == "sans-serif-condensed" -> R.layout.item_date_f_sans_serif_condensed
            res == R.layout.item_date && f == "sans-serif-light" -> R.layout.item_date_f_sans_serif_light
            res == R.layout.item_date && f == "sans-serif-medium" -> R.layout.item_date_f_sans_serif_medium
            res == R.layout.item_date && f == "serif" -> R.layout.item_date_f_serif
            else -> res
            }
        }

        private fun addFree(rv: RemoteViews, ctx: Context) {
            rv.removeAllViews(R.id.musicslot)
            // v1.1.269: the count is added last so it is drawn on top of every other item and cannot hide behind one
            for (key in Prefs.FREE_KEYS.filter { it != "count" } + Prefs.FREE_KEYS.filter { it == "count" }) rv.addView(if (key == "music" && musicSlot(ctx)) R.id.musicslot else R.id.canvas,
                when (key) {
                    "merge" -> mergeLayout(ctx)
                    "merge2" -> extraShapeLayout(ctx, 2) // the second shape (mic, pencil, notes, Pic ...) is an item of its own here
                    "merge3" -> extraShapeLayout(ctx, 3)
                    "merge4" -> extraShapeLayout(ctx, 4)
                    "music" -> RemoteViews(ctx.packageName, if (Prefs.musicLeft(ctx)) (if (Prefs.musicSpread(ctx)) R.layout.item_music_ls else R.layout.item_music_l) else R.layout.item_music)
                    // The clock's text is centred in a 50 dp box, so it started about 11 dp from the left edge: start it at the edge
                    "clock" -> RemoteViews(ctx.packageName, lettered(ctx, if (Prefs.clockLeft(ctx)) R.layout.item_clock_l else R.layout.item_clock))
                    else -> RemoteViews(ctx.packageName, lettered(ctx, FREE_LAYOUT.getValue(key)))
                })
        }

        private val MC_ID = mapOf("clock" to R.id.wmc_clock, "weather" to R.id.wmc_weather, "date" to R.id.wmc_date)
        private val WMX_Q = intArrayOf(R.id.wmx_q0, R.id.wmx_q1, R.id.wmx_q2, R.id.wmx_q3, R.id.wmx_q4)
        private val WMX_LAYOUT = intArrayOf(R.layout.item_mx_q0, R.layout.item_mx_q1, R.layout.item_mx_q2, R.layout.item_mx_q3, R.layout.item_mx_q4)
        /** The view of every merged part: clock, weather, date, and the icons and shortcuts merged in. */
        private val WMX_D = intArrayOf(R.id.wmx_d0, R.id.wmx_d1, R.id.wmx_d2, R.id.wmx_d3, R.id.wmx_d4)
        private val WMX_DLAYOUT = intArrayOf(R.layout.item_mx_d0, R.layout.item_mx_d1, R.layout.item_mx_d2, R.layout.item_mx_d3, R.layout.item_mx_d4)
        private val PART_ID: Map<String, Int> = MC_ID + mapOf("w_mic" to R.id.wmx_mic, "w_edit" to R.id.wmx_edit,
            "w_gear" to R.id.wmx_gear, "w_note" to R.id.wmx_note, "w_title" to R.id.wmx_title, "w_count" to R.id.wmx_count,
            "w_clear" to R.id.wmx_clear, "w_where" to R.id.wmx_where, "w_refresh" to R.id.wmx_refresh,
            "w_flower" to R.id.wmx_flower, "w_bell" to R.id.wmx_bell) + (0 until Prefs.QUICK_SLOTS).associate { "q$it" to WMX_Q[it] } +
            (0 until Prefs.DIAL_SLOTS).associate { "d$it" to WMX_D[it] }

        /** The view of every part inside the SECOND shape (clock, weather and date have their own views there). */
        private val XPART_ID: Map<String, Int> = PART_ID + mapOf("clock" to R.id.wmx_clock, "weather" to R.id.wmx_weather, "date" to R.id.wmx_date)

        /** The view id of one shape (its box), for the real preview in Customize. */
        fun shapeViewId(n: Int): Int = if (n == 1) R.id.wmerge else extraShapeId(n)

        /** The view id of one item inside the widget, for the real preview in Customize (-1 when it has none). */
        fun partId(k: String, n: Int): Int = if (n == 1 && k in MC_ID) MC_ID.getValue(k) else (XPART_ID[k] ?: -1)

        /** Every part of the merged shape: clock, weather, date, then the icons and shortcuts merged in. */
        private fun mergeAllKeys(ctx: Context): List<String> = mergeKeys(ctx)

        /** The id of extra shape n (2 = the second shape, 3 and 4 = the extra shapes). */
        private fun extraShapeId(n: Int): Int = when (n) {
            2 -> R.id.wmerge2
            3 -> R.id.wmerge3
            else -> R.id.wmerge4
        }

        /** Which extra shape a free-layout key is: 2, 3 or 4; 0 for every other item. */
        private fun extraShapeNo(key: String): Int = when (key) {
            "merge2" -> 2
            "merge3" -> 3
            "merge4" -> 4
            else -> 0
        }

        /** The second, third or fourth shape: its parts inside its own rounded box (rows layout or free layout). */
        private fun extraShapeLayout(ctx: Context, n: Int): RemoteViews {
            if (n >= 2 && Prefs.shapeAbs(ctx, n)) {
                // Free placement: a FrameLayout, so each part sits at its own place (its margins) and the shape sizes to them
                val ab = RemoteViews(ctx.packageName, when (n) { 2 -> R.layout.item_abs2; 3 -> R.layout.item_abs3; else -> R.layout.item_abs4 })
                for (k in Prefs.shapeParts(ctx, n)) ab.addView(extraShapeId(n), RemoteViews(ctx.packageName, extraLayout(k)))
                return ab
            }
            val horiz = Prefs.shapeHoriz(ctx, n)
            val lay = when (n) {
                2 -> if (horiz) R.layout.item_merge2_h else R.layout.item_merge2
                3 -> if (horiz) R.layout.item_merge3_h else R.layout.item_merge3
                else -> if (horiz) R.layout.item_merge4_h else R.layout.item_merge4
            }
            val m = RemoteViews(ctx.packageName, lay)
            for (k in Prefs.shapeParts(ctx, n)) m.addView(extraShapeId(n), RemoteViews(ctx.packageName, extraLayout(k)))
            return m
        }

        /** The layout of one icon or shortcut inside the merged shape. */
        private fun extraLayout(k: String): Int = when (k) {
            "w_mic" -> R.layout.item_mx_mic
            "w_edit" -> R.layout.item_mx_edit
            "w_gear" -> R.layout.item_mx_gear
            "w_bell" -> R.layout.item_mx_bell
            "w_note" -> R.layout.item_mx_note
            "w_title" -> R.layout.item_mx_title
            "w_count" -> R.layout.item_mx_count
            "w_clear" -> R.layout.item_mx_clear
            "w_where" -> R.layout.item_mx_where
            "w_refresh" -> R.layout.item_mx_refresh
            "w_flower" -> R.layout.item_mx_flower
            "clock" -> R.layout.item_mx_clock
            "weather" -> R.layout.item_mx_weather
            "date" -> R.layout.item_mx_date
            else -> if (k.startsWith("d")) WMX_DLAYOUT[k.drop(1).toIntOrNull() ?: 0] else WMX_LAYOUT[k.drop(1).toIntOrNull() ?: 0]
        }

        /** Whether an icon or shortcut merged into the shape is on now (its item is shown, or its shortcut is set). */
        fun extraShown(ctx: Context, k: String): Boolean =
            when {
                FlowerStyle.takes(ctx, k) -> false
                k.startsWith("q") -> Prefs.quick(ctx, k.drop(1).toIntOrNull() ?: -1) != null
                // A dial circle inside a merged shape stays on when "Hide dial row" is on (that switch hides only the loose circles);
                // an empty slot (the + circle) follows the "hide + circles" setting
                k.startsWith("d") -> { val i = k.drop(1).toIntOrNull() ?: 0; Prefs.dialNumber(ctx, i).isNotEmpty() || Prefs.dialAdd(ctx) }
                k == "w_count" -> (keepBell(ctx) || Feed.items(ctx).isNotEmpty() || ignoreHideEmpty || (Prefs.showItem(ctx, "w_bell") && Reminders.pendingCount(ctx) > 0)) && Prefs.showItem(ctx, k)
                k == "w_bell" -> Prefs.showItem(ctx, k) && !Prefs.showItem(ctx, "w_count") && Reminders.pendingCount(ctx) > 0
                k == "w_edit" -> Prefs.editBtn(ctx)
                k == "w_refresh" -> Prefs.refreshShow(ctx)
                k == "w_where" -> Prefs.show(ctx, "maps")
                k == "clock" || k == "weather" || k == "date" -> Prefs.show(ctx, k)
                else -> Prefs.showItem(ctx, k)
            }

        /** The merged shape is on when two or more parts (clock, weather, date, icons, shortcuts) are on together. */
        private fun mergeShapeOn(ctx: Context): Boolean = extraShapeOn(ctx, 1)

        /** Extra shape n (2, 3 or 4) is on when one of its parts is on (icons, shortcuts, title, count, Clear all, Where to?, fast dial ...). */
        private fun extraShapeOn(ctx: Context, n: Int): Boolean = Prefs.shapeOn(ctx, n) && Prefs.shapeParts(ctx, n).any { extraShown(ctx, it) }

        /** The parts that sit in extra shape n now (none while it is off). */
        private fun shownIn(ctx: Context, n: Int): List<String> =
            if (extraShapeOn(ctx, n)) Prefs.shapeParts(ctx, n).filter { extraShown(ctx, it) } else emptyList()

        /** Every icon and shortcut that sits in one of the extra shapes now (none while its shape is off). */
        private fun mergedExtras(ctx: Context): List<String> = (1..4).flatMap { shownIn(ctx, it) }

        /** The parts of the merged shape, in the top-row order. */
        private fun mergeKeys(ctx: Context): List<String> {
            val parts = Prefs.shapeParts(ctx, 1)
            val order = Prefs.order(ctx).filter { it in parts }
            return order + parts.filter { it !in order }
        }

        /** The merged shape: one rounded shape holding the clock, weather and date as separate parts, so each part opens its own app. */
        private fun mergeLayout(ctx: Context): RemoteViews {
            val horiz = Prefs.mergeHoriz(ctx)
            // Free placement: a FrameLayout, so each part sits at its own place (as in shapes 2 to 4)
            val m = RemoteViews(ctx.packageName, if (Prefs.shapeAbs(ctx, 1)) R.layout.item_abs1 else if (horiz) R.layout.item_merge_h else R.layout.item_merge)
            for (k in mergeAllKeys(ctx)) {
                if (k !in MC_ID && k in Prefs.MERGE_EXTRA_KEYS) { m.addView(R.id.wmerge, RemoteViews(ctx.packageName, extraLayout(k))); continue }
                val lay = when (k) {
                    "clock" -> if (horiz) R.layout.item_mc_clock_h else R.layout.item_mc_clock_v
                    "weather" -> if (horiz) R.layout.item_mc_weather_h else R.layout.item_mc_weather_v
                    else -> if (horiz) R.layout.item_mc_date_h else R.layout.item_mc_date_v
                }
                m.addView(R.id.wmerge, RemoteViews(ctx.packageName, lay))
            }
            return m
        }

        /** The key under which an item's shift (Prefs.itemOffX / Y) is saved: the same key as inside a merged shape. */
        private fun nudgeKey(key: String): String? = when {
            key == "clock" || key == "weather" || key == "date" -> key
            key == "maps" -> "w_where"
            key in setOf("title", "count", "bell", "mic", "note", "clear", "edit", "gear", "music") -> "w_$key"
            key.length == 2 && (key[0] == 'd' || key[0] == 'q') && key[1].isDigit() -> key
            else -> null
        }

        /** The item's Shift slider (dp right, dp down) as the widget adds it to the saved place; 0, 0 for items without one. */
        fun nudgeOf(ctx: Context, key: String): Pair<Int, Int> {
            val nk = nudgeKey(key) ?: return 0 to 0
            return Prefs.itemOffX(ctx, nk) to Prefs.itemOffY(ctx, nk)
        }

        /** v1.1.271: the item's Shift slider is set back to 0 when it is dragged in Move: the dropped place already includes the shift, and it was added a second time on every redraw. */
        fun clearNudge(ctx: Context, key: String) {
            val nk = nudgeKey(key) ?: return
            if (Prefs.itemOffX(ctx, nk) != 0 || Prefs.itemOffY(ctx, nk) != 0) Prefs.setItemOff(ctx, nk, 0, 0)
        }

        /** True while there are messages to show: the refresh icon and the Updated line are hidden then, and shown when there are none. */
        private fun messagesPresent(ctx: Context): Boolean = try {
            Feed.items(ctx).isNotEmpty()
        } catch (e: Throwable) {
            false
        }

        /** The automatic message start used by the last full draw (dp, -1 = none), to see when a partial music redraw is not enough. */
        @Volatile private var lastAutoTop = -1f
        /** Whether the music tile was on show at the last full draw: the messages move when that changes. */
        @Volatile private var lastMusicOn = false

        /** True while the music tile is hidden by "Hide the music tile when nothing is playing / while paused". Move never hides it. */
        private fun musicAutoHidden(ctx: Context): Boolean {
            if (ignoreHideEmpty || !Access.enabled(ctx)) return false
            // (alpha41) No "listener not connected" exception here: renderMusic hides the tile whenever nothing is known to play,
            // so the space it held must be given back too. Before, the tile was gone but its gap stayed and the messages started low.
            val now = try { Music.now(ctx) } catch (e: Throwable) { null }
            return now == null
        }

        /** Bottom (dp from the top of the widget) of the lowest visible item, from the 2.0 layout engine. Null = no measurable items yet. */
        private fun itemsBottom(ctx: Context, pos: Map<String, Prefs.FreePos>, musicOn: Boolean): Float? {
            val layout = com.example.notiftiles.v2.PrefsBridge.forWidget(ctx)
            val items = layout.visibleItems.filter { drawnNow(ctx, it.key) }.mapNotNull { item0 ->
                // (alpha48) While the music tile is hidden, the rows that sat under it are drawn higher (closeMusicGap). The messages must start
                // under them where they are drawn now, not where they were saved: measuring the saved places left a gap as tall as the music tile.
                val moved = if (!musicOn) pos[item0.key]?.takeIf { it.y != item0.y } else null
                val item = if (moved != null) item0.copy(y = moved.y) else item0
                when (item.key) {
                    "music" -> if (musicOn) item else null
                    // v1.1.264: the count is one line high. Older measurements (taken while it was squeezed and wrapped) were much taller and held the messages down.
                    "count" -> if (ignoreHideEmpty || messagesPresent(ctx)) item.copy(h = minOf(item.h, 26f)) else null
                    "bell" -> if (Reminders.pendingCount(ctx) > 0) item.copy(h = minOf(item.h, 26f)) else null
                    // They live in the message area, so they never push the message area down.
                    "refresh", "updated" -> null
                    else -> item
                }
            }
            if (items.isEmpty()) return null
            return com.example.notiftiles.v2.Layout(0f, items, messageGap = 0f).messagesTop
        }

        /** True when the widget really draws this layout item now. */
        private fun drawnNow(ctx: Context, key: String): Boolean = when {
            key == "refresh" || key == "updated" || key == "music" -> true
            key == "merge" -> mergeShapeOn(ctx)
            extraShapeNo(key) >= 2 -> extraShapeOn(ctx, extraShapeNo(key))
            else -> {
                val ek = if (key == "maps") "w_where" else if (key in setOf("title", "count", "bell", "mic", "note", "clear", "edit", "gear")) "w_$key" else key
                ek !in mergedExtras(ctx) && key !in mergedItems(ctx) && extraShown(ctx, ek)
            }
        }

        /**
         * Free layout: the messages start at the lowest item on show plus the space you chose (drag the "Messages start here"
         * bar in Move to choose it). The music tile counts only while it is on show, so the tiles move up when it goes and
         * down when it comes back. Null = switched off or not known yet: the saved line is used.
         */
        private fun autoGridTop(ctx: Context, pos: Map<String, Prefs.FreePos>): Float? {
            val musicOn = !musicSlot(ctx) && Prefs.showItem(ctx, "w_music") && !musicAutoHidden(ctx)
            val musicHidden = Prefs.showItem(ctx, "w_music") && !musicOn
            // No music tile (hidden or switched off): the messages move up, also when their start was set by hand
            if (musicSlot(ctx) && !musicAutoHidden(ctx))
                // alpha106: a real gap under the icons (was -6), plus your own "space above the music tile"
                return itemsBottom(ctx, pos, false)?.plus(6f + Prefs.musicSpaceAbove(ctx))
            if (!Prefs.messagesAuto(ctx) && musicOn) return null
            // Music tile hidden: the messages take its place under the icons, without the space set for when it is on show
            val space = if (musicHidden) 6f + Prefs.musicSpaceAbove(ctx) else Prefs.freeGridGap(ctx)
            val under = itemsBottom(ctx, pos, musicOn)?.plus(space) ?: return null
            return if (Prefs.messagesAuto(ctx) || musicHidden) under else minOf(under, Prefs.freeGridTop(ctx))
        }

        /** For Move: where the messages start with the music tile on show (Move always shows it). */
        fun moveGridTop(ctx: Context): Float? =
            if (!Prefs.messagesAuto(ctx)) null
            else itemsBottom(ctx, Prefs.freePos(ctx), Prefs.showItem(ctx, "w_music"))?.plus(Prefs.freeGridGap(ctx))

        /** For Move: the lowest item on show now (music tile counted), to turn a dragged bar into a space. */
        fun moveItemsBottom(ctx: Context): Float? = itemsBottom(ctx, Prefs.freePos(ctx), Prefs.showItem(ctx, "w_music"))

        /**
         * v1.1.273: while the music tile is hidden, every item that sits below it (for example the count dragged under the
         * music row) moves up into its place, so no empty band is left between the icons and the messages. When the music
         * tile shows again they go back to their saved places. Move never hides the music tile, so it never moves them.
         */
        private fun closeMusicGap(ctx: Context, pos: Map<String, Prefs.FreePos>): Map<String, Prefs.FreePos> {
            val musicOn = Prefs.showItem(ctx, "w_music") && !musicAutoHidden(ctx)
            if (musicOn && !musicSlot(ctx)) return pos
            val mp = pos["music"] ?: return pos
            val hs = Prefs.freeHeights(ctx)
            val mh = hs["music"] ?: return pos
            val musicBottom = mp.y + mh
            // bottom of the lowest item that sits fully above the music tile
            var above = -1f
            for ((k, v) in pos) {
                if (k == "music" || k == "refresh" || k == "updated") continue
                val h = hs[k] ?: continue
                if (v.y + h <= mp.y + 4f) above = maxOf(above, v.y + h)
            }
            if (above < 0f) return pos
            val shift = musicBottom - above - 8f
            if (shift <= 0f) return pos
            val out = HashMap<String, Prefs.FreePos>()
            for ((k, v) in pos) {
                out[k] = if (k != "music" && v.y >= musicBottom - 6f) Prefs.FreePos(v.x, maxOf(above + 8f, v.y - shift), v.w) else v
            }
            return out
        }

        /** Where the items are drawn now: the saved places, with the rows under a hidden music tile moved up. Same input for the full draw and the music redraw. */
        private fun placesNow(ctx: Context): Map<String, Prefs.FreePos> {
            val saved = com.example.notiftiles.v2.PrefsBridge.forWidget(ctx).items.associate { it.key to Prefs.FreePos(it.x, it.y, it.w) }
            return closeMusicGap(ctx, if (saved.isNotEmpty()) saved else Prefs.freePos(ctx))
        }

        /** The message margin (dp) from the last measured draw, so a partial redraw keeps it. */
        @Volatile private var measuredTop: Float? = null

        /** Lays the widget out off screen and starts the messages under the lowest thing really drawn on the canvas. */
        private fun followItems(rv: RemoteViews, ctx: Context, widgetId: Int) {
            measuredTop = null
            if (com.example.notiftiles.v2.PrefsBridge.preview != null || ignoreHideEmpty) return
            val musicUsed = Prefs.showItem(ctx, "w_music")
            if (!musicUsed && !Prefs.messagesAuto(ctx)) return // the line set by hand stays
            try {
                val dm = ctx.resources.displayMetrics
                val widthDp = Prefs.widgetRealW(ctx).takeIf { it > 0f }
                    ?: AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
                        .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
                if (widthDp <= 0f) return
                val w = (widthDp * dm.density).toInt()
                val h = (1000 * dm.density).toInt()
                val root = rv.apply(ctx.applicationContext, android.widget.FrameLayout(ctx.applicationContext))
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, w, h)
                val canvas = root.findViewById<android.view.ViewGroup>(R.id.canvas) ?: return
                fun lowest(v: View, top: Int): Int {
                    if (v.visibility != View.VISIBLE || v.alpha == 0f || v.id == R.id.wrefresh || v.id == R.id.wupdated) return 0
                    val y = top + v.top
                    if (v !is android.view.ViewGroup) return if (v.height > 0) y + v.height else 0
                    var best = 0
                    for (i in 0 until v.childCount) best = maxOf(best, lowest(v.getChildAt(i), y))
                    return best
                }
                var bottom = 0
                for (i in 0 until canvas.childCount) bottom = maxOf(bottom, lowest(canvas.getChildAt(i), 0))
                if (bottom <= 0) return
                val space = if (musicUsed) 6f + Prefs.musicSpaceAbove(ctx) else Prefs.freeGridGap(ctx)
                // The content area has an 8dp padding of its own
                measuredTop = (bottom / dm.density + space - 8f).coerceAtLeast(0f)
                measuredTop?.let { rv.setViewLayoutMargin(R.id.gridwrap, RemoteViews.MARGIN_TOP, it, TypedValue.COMPLEX_UNIT_DIP) }
            } catch (e: Exception) {
                ActionLog.add(ctx, "measure failed: " + e.message)
            }
        }

        /**
         * alpha219: even spacing with no fixed places. Draws the widget off screen at the launcher's width, finds the pixels each
         * item really shows, and spreads every row between equal side margins. A hand move only picks the row and the order.
         */
        private fun autoSpace(rv: RemoteViews, ctx: Context, widgetId: Int) {
            if (com.example.notiftiles.v2.PrefsBridge.preview != null || ignoreHideEmpty) return
            if (!Prefs.autoSpaceOn(ctx)) { ActionLog.add(ctx, "spacing: switch is off"); return }
            try {
                val d = ctx.resources.displayMetrics.density
                val o = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
                val reported = Prefs.widgetRealW(ctx).takeIf { it > 0f }
                    ?: o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
                if (reported <= 0f) { ActionLog.add(ctx, "spacing: launcher gave no width"); return }
                // never wider than the screen
                val widthDp = minOf(reported, ctx.resources.displayMetrics.widthPixels / d)
                val w = (widthDp * d).toInt()
                val h = (1000 * d).toInt()
                val root = rv.apply(ctx.applicationContext, android.widget.FrameLayout(ctx.applicationContext))
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, w, h)
                val canvas = root.findViewById<android.view.ViewGroup>(R.id.canvas) ?: return
                class Box(val id: Int, val start: Int, val l: Int, val t: Int, val r: Int, val b: Int, val top: Int)
                val boxes = HashMap<String, Box>()
                for (key in Prefs.FREE_KEYS) {
                    if (key == "music" || key == "updated") continue
                    val id = FREE_VIEW.getValue(key)
                    val v = canvas.findViewById<View>(id) ?: continue
                    if (v.visibility != View.VISIBLE || v.alpha == 0f || v.width <= 0 || v.height <= 0) continue
                    val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
                    v.draw(android.graphics.Canvas(bmp))
                    val px = IntArray(v.width * v.height)
                    bmp.getPixels(px, 0, v.width, 0, 0, v.width, v.height)
                    bmp.recycle()
                    var l = v.width
                    var r = -1
                    var t = v.height
                    var b = -1
                    for (i in px.indices) if ((px[i] ushr 24) > 40) {
                        val x = i % v.width
                        val y = i / v.width
                        if (x < l) l = x
                        if (x > r) r = x
                        if (y < t) t = y
                        if (y > b) b = y
                    }
                    if (r >= l) boxes[key] = Box(id, v.left, v.left + l, v.top + t, v.left + r + 1, v.top + b + 1, v.top)
                }
                ActionLog.add(ctx, "spacing: width ${widthDp}dp, canvas ${canvas.width}px, items " +
                    boxes.entries.joinToString(" ") { "${it.key}=${it.value.start}/${it.value.l}-${it.value.r},${it.value.t}" })
                // the count and the bell travel together
                val units = ArrayList<MutableList<Box>>()
                val bell = boxes["bell"]
                for ((k, box) in boxes) {
                    if (k == "bell" && boxes.containsKey("count")) continue
                    units.add(if (k == "count" && bell != null) mutableListOf(box, bell) else mutableListOf(box))
                }
                val rows = ArrayList<MutableList<MutableList<Box>>>()
                var mid = Int.MIN_VALUE
                for (u in units.sortedBy { (it[0].t + it[0].b) / 2 }) {
                    val c = (u[0].t + u[0].b) / 2
                    if (rows.isEmpty() || c - mid > 24 * d) { rows.add(mutableListOf()); mid = c }
                    rows.last().add(u)
                }
                val margin = Prefs.freeGridGap(ctx).coerceIn(4f, 24f)
                val side = (margin * d).toInt()
                // a row that is too full hands its last items to a new row, so nothing is cut off
                val avail = canvas.width - 2 * side
                val fitted = ArrayList<List<MutableList<Box>>>()
                for (row in rows) {
                    row.sortBy { u -> u.minOf { it.l } }
                    var part = ArrayList<MutableList<Box>>()
                    var used = 0f
                    for (u in row) {
                        val wide = (u.maxOf { it.r } - u.minOf { it.l }).toFloat()
                        if (part.isNotEmpty() && used + 2 * d + wide > avail) { fitted.add(part); part = ArrayList(); used = 0f }
                        used += wide + if (part.isEmpty()) 0f else 2 * d
                        part.add(u)
                    }
                    if (part.isNotEmpty()) fitted.add(part)
                }
                // the music tile keeps its place in the order: rows under it stay under it
                val musicId = FREE_VIEW.getValue("music")
                val music = if (musicSlot(ctx)) null else canvas.findViewById<View>(musicId)?.takeIf { it.visibility == View.VISIBLE && it.height > 0 }
                var musicDone = music == null
                var nextTop = -1
                fun placeMusic() {
                    val m = music ?: return
                    val top = if (nextTop < 0) m.top else nextTop
                    rv.setViewLayoutMargin(musicId, RemoteViews.MARGIN_TOP, top / d, TypedValue.COMPLEX_UNIT_DIP)
                    nextTop = top + m.height + side
                    musicDone = true
                }
                // alpha225: a merged shape alone in its row is opened to the full width and its parts are spaced one by one
                val shapes = ArrayList<Int>()
                for (row in fitted) {
                    if (!musicDone && row.minOf { u -> u.minOf { it.t } } > music!!.top + music.height / 2) placeMusic()
                    val widths = row.map { u -> u.maxOf { it.r } - u.minOf { it.l } }
                    val gap = if (row.size > 1) (avail - widths.sum()).toFloat() / (row.size - 1) else 0f
                    val rowTop = row.minOf { u -> u.minOf { it.t } }
                    val dy = if (nextTop < 0) 0 else nextTop - rowTop
                    val only = row.singleOrNull()?.singleOrNull()
                    if (only != null && boxes.any { it.value === only && it.key.startsWith("merge") }) {
                        val natural = canvas.findViewById<View>(only.id).width
                        rv.setViewLayoutWidth(only.id, maxOf(canvas.width, natural) / d, TypedValue.COMPLEX_UNIT_DIP)
                        rv.setViewLayoutMargin(only.id, RemoteViews.MARGIN_START, 0f, TypedValue.COMPLEX_UNIT_DIP)
                        rv.setViewLayoutMargin(only.id, RemoteViews.MARGIN_TOP, (only.top + dy) / d, TypedValue.COMPLEX_UNIT_DIP)
                        shapes.add(only.id)
                        nextTop = only.b + dy + side
                        continue
                    }
                    var at = side.toFloat()
                    for ((i, u) in row.withIndex()) {
                        val delta = at - u.minOf { it.l }
                        for (box in u) {
                            rv.setViewLayoutMargin(box.id, RemoteViews.MARGIN_START, (box.start + delta) / d, TypedValue.COMPLEX_UNIT_DIP)
                            rv.setViewLayoutMargin(box.id, RemoteViews.MARGIN_TOP, (box.top + dy) / d, TypedValue.COMPLEX_UNIT_DIP)
                        }
                        at += widths[i] + gap
                    }
                    nextTop = row.maxOf { u -> u.maxOf { it.b } } + dy + side
                }
                if (!musicDone) placeMusic()
                ActionLog.add(ctx, "spacing placed: screen ${ctx.resources.displayMetrics.widthPixels}px, side ${side}px, rows " +
                    fitted.joinToString(" | ") { row -> row.joinToString(" ") { u -> u.joinToString("+") { b -> boxes.entries.first { it.value === b }.key } } })
                if (!musicSlot(ctx)) {
                    val id = musicId
                    rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, margin, TypedValue.COMPLEX_UNIT_DIP)
                    rv.setViewLayoutWidth(id, canvas.width / d - 2 * margin, TypedValue.COMPLEX_UNIT_DIP)
                }
                if (shapes.isNotEmpty()) spaceParts(rv, ctx, shapes, w, h, side)
            } catch (e: Exception) {
                ActionLog.add(ctx, "auto space failed: " + e.message)
            }
        }

        private var partsSpaced = false

        /** Spaces the shown parts of each opened shape evenly between equal side margins, by moving them sideways. */
        private fun spaceParts(rv: RemoteViews, ctx: Context, shapes: List<Int>, w: Int, h: Int, side: Int) {
            val root = rv.apply(ctx.applicationContext, android.widget.FrameLayout(ctx.applicationContext))
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, w, h)
            val canvas = root.findViewById<android.view.ViewGroup>(R.id.canvas) ?: return
            val ids = partViews().map { it.second }.toSet() + R.id.mx_cbell_box
            class Part(val id: Int, val l: Float, val r: Float, val tx: Float)
            for (shapeId in shapes) {
                val shape = canvas.findViewById<View>(shapeId) ?: continue
                val parts = ArrayList<Part>()
                for (id in ids) {
                    val v = canvas.findViewById<View>(id) ?: continue
                    if (v.width <= 0 || v.height <= 0) continue
                    var x = 0f
                    var p: View = v
                    var inside = false
                    var shown = true
                    while (p !== canvas) {
                        if (p.visibility != View.VISIBLE || p.alpha == 0f) shown = false
                        if (p === shape) inside = true
                        x += p.left + p.translationX
                        p = p.parent as? View ?: break
                    }
                    if (!shown || !inside) continue
                    val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
                    v.draw(android.graphics.Canvas(bmp))
                    val px = IntArray(v.width * v.height)
                    bmp.getPixels(px, 0, v.width, 0, 0, v.width, v.height)
                    bmp.recycle()
                    var l = v.width
                    var r = -1
                    for (i in px.indices) if ((px[i] ushr 24) > 40) {
                        val col = i % v.width
                        if (col < l) l = col
                        if (col > r) r = col
                    }
                    if (r >= l) parts.add(Part(id, x + l, x + r + 1, v.translationX))
                }
                // parts that overlap (the count and its bell) move together
                val units = ArrayList<MutableList<Part>>()
                var end = -Float.MAX_VALUE
                // alpha230: the bell is a small mark above the count and takes no place in the row
                val bell = if (parts.any { it.id == R.id.wmx_count }) parts.firstOrNull { it.id == R.id.mx_cbell_box } else null
                for (part in parts.filter { it !== bell }.sortedBy { it.l }) {
                    if (units.isEmpty() || part.l >= end) units.add(mutableListOf(part)) else units.last().add(part)
                    end = maxOf(end, part.r)
                }
                if (units.isEmpty()) { ActionLog.add(ctx, "spacing parts: none found"); continue }
                val widths = units.map { u -> u.maxOf { it.r } - u.minOf { it.l } }.toMutableList()
                // alpha227: the count and the bell are two items with fixed places, kept while either is hidden
                val number = (1..4).firstOrNull { shapeViewId(it) == shapeId }
                if (number != null && "w_count" in Prefs.shapeParts(ctx, number) && Prefs.showItem(ctx, "w_count")) {
                    val slot = 24f * ctx.resources.displayMetrics.density
                    fun find(id: Int) = units.indexOfFirst { u -> u.any { it.id == id } }
                    fun hold(at: Int) { units.add(at, mutableListOf()); widths.add(at, slot) }
                    if (find(R.id.wmx_count) < 0) hold(units.size)
                    else widths[find(R.id.wmx_count)] = maxOf(slot, widths[find(R.id.wmx_count)])
                }
                val edge = minOf(side.toFloat(), maxOf(0f, (canvas.width - widths.sum()) / 2f))
                val gap = if (units.size > 1) (canvas.width - 2 * edge - widths.sum()) / (units.size - 1) else 0f
                var at = if (units.size > 1) edge else (canvas.width - widths[0]) / 2f
                for ((i, u) in units.withIndex()) {
                    for (part in u) rv.setFloat(part.id, "setTranslationX", part.tx + at + (widths[i] - (u.maxOf { it.r } - u.minOf { it.l })) / 2f - u.minOf { it.l })
                    val count = u.firstOrNull { it.id == R.id.wmx_count }
                    if (count != null && bell != null) {
                        val d = ctx.resources.displayMetrics.density
                        val countRight = at + (widths[i] + (count.r - count.l)) / 2f
                        rv.setFloat(bell.id, "setTranslationX", bell.tx + countRight - 2f * d - bell.l)
                        rv.setFloat(bell.id, "setTranslationY", (partShift(ctx, "w_count").second - 16f) * d)
                    }
                    at += widths[i] + gap
                }
                partsSpaced = true
                ActionLog.add(ctx, "spacing parts: ${units.size} items, edge ${edge.toInt()}px, gap ${gap.toInt()}px")
            }
        }

        /** Free layout: puts each item at its own place (dp from the top-left corner) and the message tiles under the chosen line. */
        private fun applyFree(rv: RemoteViews, ctx: Context, widgetId: Int) {
            val savedLayout = com.example.notiftiles.v2.PrefsBridge.forWidget(ctx)
            val pos = placesNow(ctx)
            // The places were made for one widget width: when the widget is resized they are stretched to fit
            val curW = Prefs.widgetRealW(ctx).takeIf { it > 0f } ?: try {
                AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
            } catch (e: Exception) { 0f }
            val scale = Prefs.freeScaleFor(ctx, curW)
            // A merged shape with no saved place goes under the lowest item: the message tiles then start below it (they used to start under the saved line and sit on top of it)
            var gridTop = Prefs.freeGridTop(ctx)
            // Items with no saved place (added after the layout was made or saved) flow into free space under the layout,
            // left to right and then down, instead of piling up on one line over the saved items. Saved places never change.
            val flow = HashMap<String, Pair<Float, Float>>()
            if (pos.isNotEmpty()) {
                val mk = mergedItems(ctx)
                val mx = mergedExtras(ctx)
                var fx = 8f
                var fy = pos.values.maxOf { it.y } + 48f
                val maxX = (if (curW > 0f) curW else 320f) - 56f
                for (fk in Prefs.FREE_KEYS) {
                    if (pos.containsKey(fk) || fk.startsWith("merge")) continue
                    val ek = when {
                        fk == "maps" -> "w_where"
                        fk in setOf("title", "count", "bell", "mic", "note", "clear", "edit", "gear", "music") -> "w_$fk"
                        else -> fk
                    }
                    val shownNow = when (fk) {
                        "refresh" -> Prefs.refreshShow(ctx) && "w_refresh" !in mx
                        "updated" -> Weather.showUpdated(ctx) && Weather.updatedText(ctx).isNotEmpty()
                        else -> !(fk in mk || ek in mk || ek in mx) && extraShown(ctx, ek)
                    }
                    if (!shownNow) continue
                    if (fx > maxX) { fx = 8f; fy += 56f }
                    flow[fk] = Pair(fx, fy)
                    fx += 48f
                }
                if (flow.isNotEmpty()) gridTop = maxOf(gridTop, flow.values.maxOf { it.second } + 56f)
            }
            // Messages start right under the last item on show (follows the music tile)
            val auto = autoGridTop(ctx, pos)?.let { a -> if (flow.isEmpty()) a else maxOf(a, flow.values.maxOf { it.second } + 56f) }
            if (com.example.notiftiles.v2.PrefsBridge.preview == null && !ignoreHideEmpty) {
                lastAutoTop = auto ?: -1f
                lastMusicOn = Prefs.showItem(ctx, "w_music") && !musicAutoHidden(ctx)
            }
            if (auto != null) gridTop = auto
            // Row space (Arrange > Row space...): every row sits [rowGap] dp lower than the one above it, the messages too. Added when drawing; saved places stay.
            val rowGap = com.example.notiftiles.v2.PrefsBridge.rowGapDp(ctx)
            val rowExtra = HashMap<String, Float>()
            if (rowGap > 0f) {
                var idx = -1
                var rowBottom = Float.NEGATIVE_INFINITY
                // Only rows drawn now count: a hidden music tile (or an item not on show) must not push the messages down
                val musicGone = !Prefs.showItem(ctx, "w_music") || musicAutoHidden(ctx)
                for (it in savedLayout.items.filter { i -> i.visible && i.key != "refresh" && i.key != "updated" && drawnNow(ctx, i.key) && !(i.key == "music" && musicGone) }.sortedBy { i -> i.y }) {
                    if (it.y < rowBottom - 0.5f) rowBottom = maxOf(rowBottom, it.bottom) else { idx++; rowBottom = it.bottom }
                    rowExtra[it.key] = idx.coerceAtLeast(0) * rowGap
                }
                gridTop += (rowExtra.values.maxOrNull() ?: 0f)
            }
            // The messages never start on top of the music tile. Checked against where the tile is really drawn, also when the
            // saved layout does not list it or the start was set by hand.
            val musicPlace = pos["music"] ?: flow["music"]?.let { Prefs.FreePos(it.first, it.second, 0f) }
            // Space above the music tile: it moves down until the lowest item above it is this far above it.
            if (musicPlace != null && !musicSlot(ctx) && Prefs.showItem(ctx, "w_music") && !musicAutoHidden(ctx)) {
                val heights = Prefs.freeHeights(ctx)
                val aboveBottom = pos.filter { (k, v) -> k != "music" && v.y < musicPlace.y }
                    .maxOfOrNull { (k, v) -> v.y + (heights[k] ?: 0f) }
                if (aboveBottom != null) {
                    val wanted = aboveBottom + Prefs.musicSpaceAbove(ctx) - musicPlace.y - Prefs.itemOffY(ctx, nudgeKey("music") ?: "w_music")
                    rowExtra["music"] = maxOf(rowExtra["music"] ?: 0f, wanted)
                }
            }
            if (musicPlace != null && !musicSlot(ctx) && Prefs.showItem(ctx, "w_music") && !musicAutoHidden(ctx)) {
                val tall = maxOf(Prefs.freeHeights(ctx)["music"] ?: 0f, 84f * Prefs.itemScale(ctx, "w_music") / 100f * ctx.resources.configuration.fontScale.coerceAtLeast(1f))
                gridTop = maxOf(gridTop, musicPlace.y + Prefs.itemOffY(ctx, nudgeKey("music") ?: "w_music") + (rowExtra["music"] ?: 0f) + tall + Prefs.musicSpaceBelow(ctx))
            }
            val edge = com.example.notiftiles.v2.PrefsBridge.edgeDp(ctx)
            // the launcher can report a widget wider than the screen: what can be seen is the limit
            val screenW = ctx.resources.displayMetrics.let { it.widthPixels / it.density }
            val seenW = if (curW > 40f) minOf(curW, screenW) else screenW
            for ((n, key) in Prefs.FREE_KEYS.withIndex()) {
                val id = FREE_VIEW.getValue(key)
                val p = pos[key]
                val fl = flow[key]
                // An extra shape has no place yet: start it under the lowest saved item, at the left edge (Move can separate overlaps)
                val sn = extraShapeNo(key)
                val below = if (sn >= 2 && p == null) pos.filterKeys { it != key }.values.maxOfOrNull { it.y } else null
                // v1.1.269: a count with no saved place starts just right of the bin (first place only; it never follows the bin)
                val binP = if (key == "count" && p == null) pos["clear"] else null
                // alpha188: the bell stays next to the count: right of it, or just under it when the right edge leaves no room
                val countP = if (key == "bell") pos["count"] else null
                val bellNear = countP ?: if (key == "bell" && p == null) pos["clear"] else null
                val under = countP != null && countP.x * scale + 40f > (if (moveWidthDp > 0f) minOf(moveWidthDp, seenW) else seenW) - 44f - edge
                val cdx = if (countP != null) nudgeKey("count")?.let { Prefs.itemOffX(ctx, it) } ?: 0 else 0
                val cdy = if (countP != null) nudgeKey("count")?.let { Prefs.itemOffY(ctx, it) } ?: 0 else 0
                val x0 = if (bellNear != null) bellNear.x * scale + cdx + (if (under) 0f else if (countP != null) 40f else 76f) else if (binP != null) binP.x * scale + 36f else if (p != null) p.x * scale else if (fl != null) fl.first else if (below != null) 8f else (8f + (n % 8) * 34f)
                // v1.1.272: the count may sit 36dp from the right edge (about its own width); it was 64dp (v1.1.264), which kept it from the far right
                val x = if (key == "count" || key == "bell") x0.coerceAtMost((if (moveWidthDp > 0f) minOf(moveWidthDp, seenW) else seenW) - (if (key == "bell") 44f else 36f) - edge).coerceAtLeast(0f) else x0
                val y = bellNear?.let { it.y + cdy + (if (under) 30f else 2f) } ?: binP?.let { it.y + 2f } ?: p?.y ?: if (fl != null) fl.second else if (below != null) below + 44f * (sn - 1) else (Prefs.freeGridTop(ctx) - 40f).coerceAtLeast(0f)
                // "Shift" slider of the item's sheet: a few dp left / right and up / down of its saved place
                val nk = nudgeKey(key)
                val nx = if (nk != null) Prefs.itemOffX(ctx, nk) else 0
                val ny = if (nk != null) Prefs.itemOffY(ctx, nk) else 0
                // alpha197: a wider gap moves only the count item left, so the bell stays on screen; no other item moves
                val bellRoom = if (key == "count" && Prefs.showItem(ctx, "w_bell") && bellNumber(ctx) > 0) Prefs.bellGap(ctx) + 6 else 0
                // alpha207: the refresh icon steps left when the wider count would cover it
                var dodge = 0f
                val cp = if (key == "refresh") pos["count"] else null
                if (cp != null && Prefs.showItem(ctx, "w_count") && Prefs.showItem(ctx, "w_bell") && bellNumber(ctx) > 0) {
                    val wide = if (moveWidthDp > 0f) minOf(moveWidthDp, seenW) else seenW
                    val countLeft = (cp.x * scale).coerceAtMost(wide - 36f - edge).coerceAtLeast(0f) + Prefs.itemOffX(ctx, "w_count") - (Prefs.bellGap(ctx) + 6)
                    val countAt = countLeft.coerceAtMost(countLimit(ctx, wide))
                    val sameRow = kotlin.math.abs(cp.y - (p?.y ?: cp.y)) < 30f
                    if (sameRow && x < countAt + 18f) dodge = (x + nx + 28f - countAt).coerceIn(0f, x)
                }
                // alpha209: count, space and bell always end inside the visible edge, whatever place was saved
                var drawnStart = x + nx - dodge + com.example.notiftiles.v2.PrefsBridge.edgeDp(ctx) - bellRoom
                if (key == "count" && bellRoom > 0) drawnStart = drawnStart.coerceAtMost(countLimit(ctx, if (moveWidthDp > 0f) minOf(moveWidthDp, seenW) else seenW))
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, drawnStart, TypedValue.COMPLEX_UNIT_DIP)
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, (if (key == "music" && musicSlot(ctx)) 0f else (y + ny + (rowExtra[key] ?: 0f)).coerceAtLeast(0f)), TypedValue.COMPLEX_UNIT_DIP)
                if (sn >= 2 && p == null && extraShapeOn(ctx, sn)) gridTop = maxOf(gridTop, y + 48f)
                // Merged shapes are not in this list: a shape hugs its parts. A saved width (often only an estimate) cut off the parts that did not fit
                val sizedItems = setOf("maps", "music", "title")
                if (p != null && p.w > 0f && key in sizedItems) rv.setViewLayoutWidth(id, p.w * scale, TypedValue.COMPLEX_UNIT_DIP)
                // alpha183: the bell takes a saved width only when it was stretched (smaller saved widths are estimates)
                if (p != null && p.w > 44f && key == "bell") rv.setViewLayoutWidth(id, p.w * scale, TypedValue.COMPLEX_UNIT_DIP)
                // the music tile spans the row, with the same room on both sides
                if (key == "music" && musicSlot(ctx)) {
                    // its own slot already has the same side space as the message tiles: fill it, no extra margin
                    rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, 0f, TypedValue.COMPLEX_UNIT_DIP)
                    rv.setViewLayoutWidth(id, -1f, TypedValue.COMPLEX_UNIT_PX) // -1 = the full width of the slot
                } else if (key == "music" && curW > 40f) {
                    rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, 10f, TypedValue.COMPLEX_UNIT_DIP)
                    rv.setViewLayoutWidth(id, curW - 20f, TypedValue.COMPLEX_UNIT_DIP)
                }
                // v1.1.263: the count sits near the right edge, so its room (widget width minus its place) was too small and "18" wrapped
                // into "1" over "8" (and was squeezed to nothing in Move). A negative end margin gives it room to stay on one line.
                // A shape near the right edge gets the same extra room, so "Clear all" is not squeezed into one letter per line
                if (key == "count" || key == "bell" || key == "weather" || key.startsWith("merge")) rv.setViewLayoutMargin(id, RemoteViews.MARGIN_END, -80f, TypedValue.COMPLEX_UNIT_DIP)
            }
            // The gap under the music tile. In its own slot the tiles follow it directly, so the gap is the slot's bottom padding.
            val under = if (musicSlot(ctx) && !musicAutoHidden(ctx)) Prefs.musicSpaceBelow(ctx).coerceAtLeast(0f) else 0f
            rv.setViewPadding(R.id.musicslot, 0, 0, 0, (under * ctx.resources.displayMetrics.density).toInt())
            // The content area has an 8dp padding of its own
            rv.setViewLayoutMargin(R.id.gridwrap, RemoteViews.MARGIN_TOP, (gridTop - 8f).coerceAtLeast(0f), TypedValue.COMPLEX_UNIT_DIP)
        }

        /**
         * Puts every item into the row it sits in, in the order chosen with Move. The merged shape always exists in the
         * top row (hidden unless two or more of its items are on): it sits where the first of them is.
         */
        private fun addItems(rv: RemoteViews, ctx: Context) {
            val rows = Prefs.rows(ctx)
            val top = rows["top"] ?: emptyList()
            val merged = Prefs.shapeParts(ctx, 1).filter { it in top }
            val at = top.indexOfFirst { it in merged }
            val mergeAt = if (mergeShapeOn(ctx) && at >= 0) at else top.size
            for ((i, key) in top.withIndex()) {
                if (i == mergeAt) rv.addView(R.id.top_row, mergeLayout(ctx))
                rv.addView(R.id.top_row, RemoteViews(ctx.packageName, itemLayoutFor(ctx, key)))
            }
            if (mergeAt == top.size) rv.addView(R.id.top_row, mergeLayout(ctx))
            for (key in rows["head"] ?: emptyList()) rv.addView(R.id.header, RemoteViews(ctx.packageName, itemLayoutFor(ctx, key)))
            // the second shape: in its own row under the top row (default), or at the end of the top row or of the Inbox row
            val extras = (2..4).filter { Prefs.shapeOn(ctx, it) && Prefs.shapeParts(ctx, it).isNotEmpty() }
            rv.setViewVisibility(R.id.extra_row, if (extras.any { Prefs.shapeRow(ctx, it) == "new" }) View.VISIBLE else View.GONE)
            for (n in extras) rv.addView(when (Prefs.shapeRow(ctx, n)) { "top" -> R.id.top_row; "head" -> R.id.header; else -> R.id.extra_row }, extraShapeLayout(ctx, n))
            // A shape set to "Centre this shape" sits in the middle of its own row (rows layout)
            rv.setInt(R.id.extra_row, "setGravity",
                if (extras.any { Prefs.shapeRow(ctx, it) == "new" && Prefs.shapeCentre(ctx, it) }) android.view.Gravity.CENTER
                else if (extras.any { Prefs.shapeRow(ctx, it) == "new" && Prefs.shapeRight(ctx, it) }) (android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL)
                else (android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL))
        }

        /** The Where to? box fills the rest of its row; with a chosen width it uses the fixed-width layout instead. */
        private fun itemLayoutFor(ctx: Context, key: String): Int =
            if (key == "maps" && Prefs.whereWidth(ctx) > 0) R.layout.item_free_where
            else if (key == "music" && Prefs.musicLeft(ctx)) (if (Prefs.musicSpread(ctx)) R.layout.item_music_ls else R.layout.item_music_l)
            else lettered(ctx, ITEM_LAYOUT.getValue(key))

        // Show the real Google Maps icon from this phone; the built-in red pin stays if Maps isn't installed.
        // Settings > Where to? > Where to? icon can change it: the Maps icon (normal), the red pin, an emoji or your own picture.
        private fun mapsIcon(rv: RemoteViews, ctx: Context) {
            // v1.1.211: your own space between the icon and the words
            if (Prefs.whereGap(ctx) >= 0) for (w in W_WW) rv.setViewLayoutMargin(w, RemoteViews.MARGIN_START, Prefs.whereGap(ctx).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            for (pin in W_PIN) rv.setViewVisibility(pin, if (Prefs.whereNoPin(ctx)) View.GONE else View.VISIBLE)
            if (Prefs.whereNoPin(ctx)) return
            val bmp: android.graphics.Bitmap? = when (Prefs.pinMode(ctx)) {
                1 -> null
                2 -> Prefs.emojiOf(ctx, "pin").let { if (it.isEmpty()) null else emojiBitmap(it) }
                3 -> Prefs.pinPic(ctx)?.let { PinnedPic.thumb(ctx, it) }
                else -> appIconBitmap(ctx, "com.google.android.apps.maps")
            }
            if (bmp == null) {
                // the built-in red pin (also the fallback when Maps is not installed or the picture is gone)
                for (pin in W_PIN) rv.setImageViewResource(pin, R.drawable.ic_pin)
                return
            }
            for (pin in W_PIN) rv.setImageViewBitmap(pin, bmp)
        }

        private val emojiCache = HashMap<String, android.graphics.Bitmap>()

        /** An emoji drawn as a small picture, so it can stand in the widget's icon. */
        private fun emojiBitmap(e: String): android.graphics.Bitmap {
            synchronized(emojiCache) { emojiCache[e]?.let { return it } }
            val size = 96
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(bmp)
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.textSize = size * 0.78f
            p.textAlign = android.graphics.Paint.Align.CENTER
            val fm = p.fontMetrics
            cv.drawText(e, size / 2f, size / 2f - (fm.ascent + fm.descent) / 2f, p)
            synchronized(emojiCache) {
                if (emojiCache.size > 12) emojiCache.clear()
                emojiCache[e] = bmp
            }
            return bmp
        }

        private fun txt(rv: RemoteViews, ctx: Context, id: Int, text: String, baseSp: Float, bold: Boolean) =
            Look.setText(rv, ctx, id, text, baseSp, bold)

        /** The word of the Inbox title or Clear all can be hidden: the view turns see-through, keeps its size and its tap. */
        private fun hideWord(rv: RemoteViews, ctx: Context, key: String, id: Int) {
            // With an emoji icon only the word goes (see clearText / titleText); with no icon the whole view turns see-through
            val emojiKey = if (key == "title") "inbox" else key
            val iconStays = Prefs.emojiFor(ctx, emojiKey, Feed.items(ctx).isEmpty()).isNotEmpty()
            rv.setFloat(id, "setAlpha", if (Prefs.hideWord(ctx, key) && !iconStays && !ignoreHideEmpty) 0f else 1f) // the editor always shows it, so it can be placed
        }

        /** The Clear all / Read all text: its icon and word, or the icon alone when the word is hidden and an icon is chosen. */
        private fun clearText(ctx: Context, emoji: String): String {
            val word = if (Prefs.clearMode(ctx) == 1) "Read all" else "Clear all"
            return if (Prefs.hideWord(ctx, "clear") && emoji.isNotEmpty()) emoji else Look.withEmoji(emoji, word)
        }

        /** The Inbox title: its icon and word, or the icon alone when the word is hidden and an icon is chosen. */
        private fun titleText(ctx: Context, empty: Boolean): String {
            val e = Prefs.emojiFor(ctx, "inbox", empty)
            return if (Prefs.hideWord(ctx, "title") && e.isNotEmpty()) e else Look.inboxLabel(ctx, empty)
        }

        /** Sets the text and colour of every part of the merged shape (the weather is plain text, so this is redone when the weather changes). */
        private fun mergedFormats(rv: RemoteViews, ctx: Context) {
            val mk = mergedItems(ctx)
            if (mk.isEmpty()) return
            val cf = Prefs.clockFmt(ctx)
            val f12 = if (cf == 2) "HH:mm" else "h:mm"
            val f24 = if (cf == 1) "h:mm" else "HH:mm"
            val dateFmt = Prefs.DATE_FORMATS[Prefs.dateFmt(ctx)].first
            val horiz = Prefs.mergeHoriz(ctx)
            // Colours: a colour picked for "merged shape" colours all of it; otherwise every part keeps its own colour
            // (clock, weather, date) and a part with no colour follows the circle text colour.
            val ov = Prefs.textColorEff(ctx)
            val circ = Prefs.circleColor(ctx)
            val base = if (ov != 0) ov else if (circ != 0) Look.contrast(circ) else ctx.getColor(R.color.nt_text)
            val whole = Prefs.partColor(ctx, "merge")
            val all = mergeKeys(ctx)
            for (k in all) rv.setViewVisibility(PART_ID.getValue(k), if (k in mk) View.VISIBLE else View.GONE)
            val shown = all.filter { it in mk && it in MC_ID }
            for ((i, k) in shown.withIndex()) {
                val id = PART_ID.getValue(k)
                val tail = "" // no dots between the clock, weather and date
                when (k) {
                    "clock" -> {
                        rv.setCharSequence(id, "setFormat12Hour", Look.coffee(ctx, Look.span(ctx, f12 + tail, true)))
                        rv.setCharSequence(id, "setFormat24Hour", Look.coffee(ctx, Look.span(ctx, f24 + tail, true)))
                    }
                    "date" -> {
                        rv.setCharSequence(id, "setFormat12Hour", Look.coffee(ctx, Look.span(ctx, dateFmt + tail, true)))
                        rv.setCharSequence(id, "setFormat24Hour", Look.coffee(ctx, Look.span(ctx, dateFmt + tail, true)))
                    }
                    else -> rv.setTextViewText(id, Look.coffee(ctx, Look.span(ctx, Weather.text(ctx) + tail, true)))
                }
                rv.setTextColor(id, WallpaperTheme.readable(ctx, if (whole != 0) whole else Prefs.partColor(ctx, k).let { if (it != 0) it else base }))
            }
        }

        fun setWeather(rv: RemoteViews, ctx: Context) {
            for (w in W_WEATHER) txt(rv, ctx, w, Weather.text(ctx), 13f * isc(ctx, "w_weather") * psc(ctx, "weather"), true)
            if (ThemeSkin.of(ctx) != null) for (w in W_WEATHER) rv.setTextViewText(w, Look.coffee(ctx, Look.span(ctx, Look.caseOf(ctx, Weather.text(ctx)), true)))
            mergedFormats(rv, ctx)
            if ("weather" in Prefs.mergeExtra(ctx)) rv.setTextViewText(R.id.wmx_weather, Look.coffee(ctx, Look.span(ctx, Weather.text(ctx), true)))
            val upd = Weather.updatedText(ctx)
            val updMoved = freeNow(ctx) && Prefs.freePos(ctx).isNotEmpty()
            val updOn = Weather.showUpdated(ctx) && upd.isNotEmpty()
            for (uid in UPDATED_IDS) {
                val mine = (uid == R.id.wupdatedf) == updMoved
                if (updOn) {
                    rv.setTextViewText(uid, Look.span(ctx, upd, false))
                    rv.setTextViewTextSize(uid, TypedValue.COMPLEX_UNIT_SP, 10f * Look.scale(ctx) * Prefs.updSize(ctx) / 100f)
                } else rv.setTextViewText(uid, "")
                rv.setViewVisibility(uid, if (updOn && mine && !(uid == R.id.wupdatedf && messagesPresent(ctx))) android.view.View.VISIBLE else android.view.View.GONE)
            }
        }

        /** The colour the widget uses for secondary text and icons (same choice as in build). */
        private fun aliveSub(ctx: Context): Int {
            val custom = Prefs.widgetBg(ctx)
            val lightText = custom != 0 && android.graphics.Color.luminance(custom) < 0.5f
            val darkText = custom != 0 && !lightText
            val ov = Prefs.textColorEff(ctx)
            return if (ov != 0) Feed.alpha(ov, 0xB3) else if (lightText) 0xFFB4B4BC.toInt() else if (darkText) 0xFF55555C.toInt() else ctx.getColor(R.color.nt_sub)
        }

        /**
         * One picture of the icons that are moving (Alive icons), as a partial update that holds only those icons.
         * [act] = events that are running now (kind to how far), [rest] = events that just ended: those icons are
         * drawn in their normal look again.
         */
        fun aliveFrame(ctx: Context, act: Map<String, Alive.Ev>, rest: Set<String>): RemoteViews {
            val rv = RemoteViews(ctx.packageName, tilesLayout(ctx))
            val noMsg = Feed.items(ctx).isEmpty()
            val hsc = bs(ctx, "head")
            val ic = Prefs.iconColor(ctx)
            val sub = aliveSub(ctx)
            fun col(part: String, fallback: Int) = Prefs.partColor(ctx, part).let { if (it != 0) it else if (ic != 0) ic else fallback }
            fun ease(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)

            fun pic(id: Int, e: String, res: Int, color: Int, dp: Float, deg: Float, scale: Float) {
                val bmp = if (e.isNotEmpty()) Look.emojiBitmap(ctx, e, dp)?.let { Alive.xform(it, deg, scale) }
                else Alive.glyph(ctx, res, color, dp)?.let { Alive.xform(it, deg, scale) }
                if (bmp != null) {
                    rv.setImageViewBitmap(id, bmp)
                    rv.setInt(id, "setColorFilter", 0)
                }
            }

            // Bell: it wiggles when a reminder is set or rings (its own style in Settings, Animation: Off turns it off)
            (act["bell"] ?: if ("bell" in rest) Alive.Ev(-1, 0f) else null)?.let { ev ->
                val waiting = Reminders.pendingCount(ctx)
                if (waiting > 0 && Prefs.showItem(ctx, "w_bell") && Prefs.aliveOn(ctx) && Alive.chosen(ctx, "bell") != "off") {
                    val iconId = if (!Prefs.showItem(ctx, "w_count")) R.id.bell_icon else if ("w_count" in mergedExtras(ctx)) R.id.mx_cbell_icon else R.id.cbell_icon
                    val deg = if (ev.f < 0) 0f else (26.0 * Math.sin(ev.p * 7.0 * Math.PI) * (1.0 - ev.p)).toFloat()
                    Alive.glyph(ctx, R.drawable.ic_bell, bellColour(ctx), 22f * isc(ctx, "w_bell"))?.let {
                        rv.setImageViewBitmap(iconId, Alive.xform(it, deg))
                    }
                }
            }
            // Mail box (Inbox title): the flag goes up when a message arrives
            (act["inbox"] ?: if ("inbox" in rest) Alive.Ev(-1, 0f) else null)?.let { ev ->
                if (Prefs.showItem(ctx, "w_title")) {
                    val base = Prefs.emojiFor(ctx, "inbox", noMsg)
                    val e = if (ev.f < 0) base else Alive.mailPose(base, ev.f)
                    txt(rv, ctx, R.id.hdr_title, Look.withEmoji(e, "Inbox"), 16f * hsc * isc(ctx, "w_title") * psc(ctx, "title"), true)
                }
            }
            // Note: a writing hand while a note is typed
            (act["note"] ?: if ("note" in rest) Alive.Ev(-1, 0f) else null)?.let { ev ->
                if (Prefs.showItem(ctx, "w_note")) {
                    val base = Prefs.emojiFor(ctx, "note", noMsg)
                    val e = if (ev.f < 0) base else Alive.writePose(base, ev.f)
                    txt(rv, ctx, R.id.wnote, if (e.isEmpty()) "+ Note" else e, 13f * hsc * isc(ctx, "w_note") * psc(ctx, "note"), true)
                }
            }
            // Clear all: the broom sweeps
            (act["clear"] ?: if ("clear" in rest) Alive.Ev(-1, 0f) else null)?.let { ev ->
                if (Prefs.showItem(ctx, "w_clear")) {
                    val base = Prefs.emojiFor(ctx, "clear", noMsg)
                    val e = if (ev.f < 0) base else Alive.sweepPose(base, ev.f)
                    for (cid in Placed.clearViews()) txt(rv, ctx, cid, clearText(ctx, e), 13f * hsc * isc(ctx, "w_clear") * psc(ctx, "clear"), false)
                }
            }
            // Pencil: wiggles when its menu opens
            (act["edit"] ?: if ("edit" in rest) Alive.Ev(-1, 0f) else null)?.let { ev ->
                if (Prefs.editBtn(ctx)) {
                    val base = Prefs.emojiOf(ctx, "edit").ifEmpty { "✎" }
                    rv.setTextViewText(R.id.wedit, if (ev.f < 0) base else Alive.sw(base, ev.f / 2))
                    rv.setFloat(R.id.wedit, "setAlpha", if (ev.f >= 0 && !Alive.has(base)) floatArrayOf(1f, 0.6f)[ev.f % 2] else 1f)
                }
            }
            // Mic: red and pulsing while recording
            (act["mic"] ?: if ("mic" in rest) Alive.Ev(-1, 0f) else null)?.let { ev ->
                if (Prefs.showItem(ctx, "w_mic")) {
                    val sz = Prefs.micSize(ctx).toFloat() * hsc * isc(ctx, "w_mic")
                    val micId = if ("w_mic" in mergedExtras(ctx)) R.id.wmx_mic else R.id.wmic
                    val rec = Recorder.recording(ctx)
                    val pulse = if (ev.f < 0) 1f else floatArrayOf(1f, 1.14f, 1.22f, 1.14f)[ev.f % 4]
                    if (rec) pic(micId, "", R.drawable.ic_stop, 0xFFE53935.toInt(), sz, 0f, pulse)
                    else {
                        val base = Prefs.emojiFor(ctx, "mic", noMsg)
                        pic(micId, if (ev.f < 0) base else Alive.sw(base, ev.f / 2), R.drawable.ic_mic, col("mic", Prefs.accent(ctx)), sz, 0f, pulse)
                    }
                }
            }
            // Gear: spins (and slows down) when you come back from Settings
            (act["gear"] ?: if ("gear" in rest) Alive.Ev(-1, 0f) else null)?.let { ev ->
                if (Prefs.showItem(ctx, "w_gear")) {
                    val sz = Prefs.gearSize(ctx).toFloat() * hsc * isc(ctx, "w_gear")
                    pic(R.id.wset, Prefs.emojiOf(ctx, "gear"), R.drawable.ic_gear, col("gear", sub), sz, if (ev.f < 0) 0f else 720f * ease(ev.p) % 360f, 1f)
                }
            }
            // Refresh: turns while the widget refreshes
            (act["refresh"] ?: if ("refresh" in rest) Alive.Ev(-1, 0f) else null)?.let { ev ->
                if (Prefs.refreshShow(ctx)) {
                    val sz = Prefs.refreshSize(ctx).toFloat() * isc(ctx, "w_refresh")
                    for (rid in Placed.refreshViews()) pic(rid, Prefs.emojiOf(ctx, "reset"), R.drawable.ic_refresh, col("refresh", Feed.alpha(sub, 0x99)), sz, if (ev.f < 0) 0f else (ev.f * 40f) % 360f, 1f)
                }
            }
            return rv
        }

        /** Full redraw of every widget (not a partial update), for switches that must take effect at once. */
        fun rebuildAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, TilesWidget::class.java))
            if (ids.isEmpty()) return
            for (id in ids) mgr.updateAppWidget(id, build(ctx, id))
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.grid)
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.onecol)
        }

        private fun bgImage(rv: RemoteViews, ctx: Context, viewId: Int, kind: String) {
            val bmp = Look.bitmap(ctx, kind)
            if (bmp != null) {
                rv.setImageViewBitmap(viewId, bmp)
                rv.setInt(viewId, "setImageAlpha", Prefs.imgAlpha(ctx, kind) * 255 / 100)
                rv.setViewVisibility(viewId, View.VISIBLE)
            } else {
                rv.setViewVisibility(viewId, View.GONE)
            }
        }

        /** Swipe-through mode: the tiles as fixed, display-only views, two per row. They take no taps, so a swipe that starts on one reaches the launcher. */
        private fun fixedTiles(rv: RemoteViews, ctx: Context) {
            rv.removeAllViews(R.id.tilelist)
            val most = Prefs.maxTiles(ctx).let { if (it > 0) it else 8 }.coerceAtMost(12)
            val list = try {
                TilesFactory(ctx).fixedTiles(most)
            } catch (e: Exception) {
                emptyList()
            }
            rv.setViewVisibility(R.id.empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
            // Taps: only the top line of a tile (app name + count) takes the tap, so a swipe that starts on the rest of the tile still reaches
            // the launcher. With "tap anywhere" on, the whole tile takes it. Each tile gets its own PendingIntent (own data + request code).
            // (if the top line is hidden in Arrange, the whole tile takes the tap, otherwise it could not be opened at all)
            val all = Prefs.swipeTapAll(ctx) || !(Prefs.showItem(ctx, "t_app") || Prefs.showItem(ctx, "t_cnt"))
            val dm = ctx.resources.displayMetrics.density
            ActionLog.add(ctx, "swipe-through: drew " + list.size + " tiles, tap on " + (if (all) "the whole tile" else "the top line"))
            for ((i, p) in list.withIndex()) {
                val go = Intent(ctx, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtras(p.second).setData(Uri.parse("nt://tile/$i"))
                val pi = PendingIntent.getActivity(ctx, 200 + i, go, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                if (Prefs.tileLook(ctx) == 1 && p.second.getBooleanExtra("canreply", false)) {
                    val goR = Intent(ctx, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtras(p.second).putExtra("reply", true).setData(Uri.parse("nt://tile/$i/reply"))
                    p.first.setOnClickPendingIntent(
                        R.id.reply,
                        PendingIntent.getActivity(ctx, 400 + i, goR, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    )
                }
                if (all) {
                    p.first.setOnClickPendingIntent(R.id.tile_root, pi)
                } else {
                    p.first.setOnClickPendingIntent(R.id.tile_head, pi)
                    if (Prefs.swipeTapName(ctx)) p.first.setOnClickPendingIntent(R.id.title, pi)
                    // a taller top line is an easier thing to hit
                    p.first.setViewPadding(R.id.tile_head, 0, (6 * dm).toInt(), 0, (8 * dm).toInt())
                }
            }
            if (Prefs.tileLook(ctx) == 1) {
                // List look: one full-width row under the other, a thin line between them
                for (p in list) rv.addView(R.id.tilelist, p.first)
            } else {
                // Boxes: two columns; each tile goes under the shorter column, so a short tile leaves no hole beside a tall one
                val cols = RemoteViews(ctx.packageName, R.layout.widget_cols)
                val h = floatArrayOf(0f, 0f)
                for (p in list) {
                    val side = if (h[1] < h[0]) 1 else 0
                    cols.addView(if (side == 0) R.id.col_a else R.id.col_b, p.first)
                    h[side] += p.second.getIntExtra("est", 100).toFloat()
                }
                rv.addView(R.id.tilelist, cols)
            }
            if (list.isNotEmpty()) {
                val footer = TilesFactory(ctx).clearFooter()
                val tap = Intent(ctx, TilesWidget::class.java).setAction(ACTION_CLEAR).putExtra("footer", true)
                footer.setOnClickPendingIntent(R.id.clearfooter,
                    PendingIntent.getBroadcast(ctx, 3103, tap, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                rv.addView(R.id.tilelist, footer)
            }
        }

        /** The music tile: the song, the four buttons, its colours and size. Hidden unless it is switched on (Arrange & resize > Every item). */
        private fun renderMusic(rv: RemoteViews, ctx: Context) {
            val now = try { Music.now(ctx) } catch (e: Throwable) { null }
            // Nothing to play: the tile is gone until music starts (Move still shows it, so it can be placed; no notification access: it stays, to say so)
            val idleGone = now == null && !ignoreHideEmpty && Access.enabled(ctx)
            val on = Prefs.showItem(ctx, "w_music") && !idleGone
            rv.setViewVisibility(R.id.wmusic, if (on) View.VISIBLE else View.GONE)
            if (!on) return
            val chosenBg = Prefs.musicBgColor(ctx)
            val baseTint = if (chosenBg != 0) chosenBg else ctx.getColor(R.color.nt_circle)
            val tint = ((android.graphics.Color.alpha(baseTint) * Prefs.musicBgAlpha(ctx) / 100) shl 24) or (baseTint and 0xFFFFFF)
            val own = Prefs.partColor(ctx, "music")
            val bgOn = Prefs.musicBg(ctx)
            // With no background the text sits straight on the widget: it follows the widget's own text colour
            // With no background of its own and a see-through widget the text sits on the wallpaper: light text on a dark wallpaper, dark on a light one
            val wallDark = if (!bgOn && Prefs.widgetAlpha(ctx) < 50) try { WallpaperTheme.isDark(ctx) } catch (e: Throwable) { null } else null
            val onWall = if (wallDark == null) 0 else if (wallDark) 0xFFF2F2F5.toInt() else 0xFF1B1B1F.toInt()
            val ink = if (own != 0) own else if (onWall != 0) onWall else if (!bgOn) Look.contrast(Prefs.widgetBgArgb(ctx)) else if (chosenBg != 0) Look.contrast(chosenBg) else ctx.getColor(R.color.nt_text)
            rv.setColorStateList(R.id.wmusic, "setBackgroundTintList", ColorStateList.valueOf(if (bgOn) tint else 0))
            val k = isc(ctx, "w_music") * psc(ctx, "music")
            // alpha22: in free layout the width saved/stretched in the editor (applyFree) decides; the fixed 190 dp used to be set here
            // afterwards and overwrote it, so Wider / Narrower and the blue arrow did nothing on the home screen or in the preview.
            val freeW = if (freeNow(ctx)) com.example.notiftiles.v2.PrefsBridge.forWidget(ctx).item("music")?.w ?: 0f else 0f
            if (freeW <= 0f) rv.setViewLayoutWidth(R.id.wmusic, 190f * isc(ctx, "w_music") * wst(ctx, "w_music"), TypedValue.COMPLEX_UNIT_DIP)
            Look.setText(rv, ctx, R.id.wmusic_text, Music.line(ctx), 12f * k, false)
            rv.setTextColor(R.id.wmusic_text, ink)
            // The small icon of the app that is playing, before the song (not when nothing plays or it is switched off)
            val appBmp = if (now != null && Prefs.musicAppIcon(ctx)) Music.appIcon(ctx, now.pkg) else null
            if (appBmp != null) {
                rv.setImageViewBitmap(R.id.wmusic_app, appBmp)
                rv.setViewLayoutWidth(R.id.wmusic_app, 14f * k, TypedValue.COMPLEX_UNIT_DIP)
                rv.setViewLayoutHeight(R.id.wmusic_app, 14f * k, TypedValue.COMPLEX_UNIT_DIP)
            }
            rv.setViewVisibility(R.id.wmusic_app, if (appBmp != null) View.VISIBLE else View.GONE)
            for ((id, name) in listOf(R.id.wmusic_prev to "prev", R.id.wmusic_next to "next", R.id.wmusic_search to "search")) {
                val label = Music.icon(ctx, name)
                rv.setTextViewText(id, label)
                rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, buttonSp(ctx, id, label))
                rv.setTextColor(id, ink)
            }
            val playLabel = Music.icon(ctx, if (now?.playing == true) "pause" else "play")
            rv.setTextViewText(R.id.wmusic_play, playLabel)
            rv.setTextViewTextSize(R.id.wmusic_play, TypedValue.COMPLEX_UNIT_SP, buttonSp(ctx, R.id.wmusic_play, playLabel))
            rv.setTextColor(R.id.wmusic_play, ink)
            val fl = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            fun send(code: Int, cmd: String) = PendingIntent.getBroadcast(ctx, 210 + code,
                Intent(ctx, TilesWidget::class.java).setAction(Music.ACTION).putExtra("cmd", cmd), fl)
            rv.setOnClickPendingIntent(R.id.wmusic_prev, send(0, "prev"))
            rv.setOnClickPendingIntent(R.id.wmusic_play, send(1, "play"))
            rv.setOnClickPendingIntent(R.id.wmusic_next, send(2, "next"))
            rv.setOnClickPendingIntent(R.id.wmusic_text, send(3, "open"))
            rv.setTextColor(R.id.wmusic_close, ink)
            rv.setOnClickPendingIntent(R.id.wmusic_close, send(5, "close"))
            // The search icon is hidden unless switched on (Arrange & resize > Music tile)
            val sIcon = Prefs.musicSearchIcon(ctx)
            rv.setViewVisibility(R.id.wmusic_search, if (sIcon) View.VISIBLE else View.GONE)
            if (sIcon) {
                val appSearch = if (Prefs.musicSearchBox(ctx)) null else try { Music.searchIntent(ctx) } catch (e: Throwable) { null }
                rv.setOnClickPendingIntent(R.id.wmusic_search,
                    PendingIntent.getActivity(ctx, 214, appSearch ?: Intent(ctx, MusicSearchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), fl))
            }
        }

        /** Every full and partial draw must use the same layout, or the launcher rebuilds the widget from the wrong one. */
        /** One frame of the wind over the message area: [p] 0 = at rest, 1 = blown away. */
        fun blow(ctx: Context, p: Float) {
            try {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, TilesWidget::class.java))
                if (ids.isEmpty()) return
                val m = ctx.resources.displayMetrics
                val rv = RemoteViews(ctx.packageName, tilesLayout(ctx))
                rv.setFloat(R.id.gridwrap, "setTranslationX", p * p * m.widthPixels)   // starts gently, then gusts
                rv.setFloat(R.id.gridwrap, "setTranslationY", kotlin.math.sin(p * 9f) * 6f * m.density * p)   // flutter
                rv.setFloat(R.id.gridwrap, "setAlpha", 1f - p * p)
                mgr.partiallyUpdateAppWidget(ids, rv)
            } catch (e: Exception) { }
        }

        private fun tilesLayout(ctx: Context): Int =
            if (Prefs.swipeThrough(ctx)) R.layout.widget_tiles_fixed else R.layout.widget_tiles

        private fun setDynamic(rv: RemoteViews, ctx: Context) {
            setCount(rv, ctx)
            setBell(rv, ctx)
            setRing(rv, ctx)
            if (Prefs.swipeThrough(ctx)) fixedTiles(rv, ctx)
            setWeather(rv, ctx)
            applyLayout(rv, ctx)
            renderMusic(rv, ctx)

            // ---- Backgrounds: colour + opacity, then the optional pictures
            rv.setColorStateList(R.id.root, "setBackgroundTintList", ColorStateList.valueOf(Prefs.widgetBgArgb(ctx)))

            // ---- Border around the whole widget (overlay on top of everything; off by default)
            val bw = Prefs.borderWidthOf(ctx, "widget")
            if (Prefs.borderWidget(ctx) && bw > 0) {
                val auto = (Look.contrast(Prefs.widgetBgArgb(ctx)) and 0xFFFFFF) or 0x99000000.toInt()
                val res = when (bw.coerceIn(1, 6)) {
                    1 -> R.drawable.nt_wborder_1
                    2 -> R.drawable.nt_wborder_2
                    3 -> R.drawable.nt_wborder_3
                    4 -> R.drawable.nt_wborder_4
                    5 -> R.drawable.nt_wborder_5
                    else -> R.drawable.nt_wborder_6
                }
                rv.setInt(R.id.wborder, "setBackgroundResource", res)
                rv.setColorStateList(R.id.wborder, "setBackgroundTintList", ColorStateList.valueOf(Look.borderColorOf(ctx, "widget", auto)))
                rv.setViewVisibility(R.id.wborder, View.VISIBLE)
            } else {
                rv.setViewVisibility(R.id.wborder, View.GONE)
            }
            bgImage(rv, ctx, R.id.wbgimg, "widget")
            bgImage(rv, ctx, R.id.dialimg, "dial")
            val dbg = Prefs.dialBg(ctx)
            val dialTint = if (dbg != 0) ((Prefs.dialBgAlpha(ctx) * 255 / 100) shl 24) or (dbg and 0xFFFFFF) else 0
            rv.setColorStateList(R.id.dialwrap, "setBackgroundTintList", ColorStateList.valueOf(dialTint))

            // ---- Text colours (a picked text colour wins over the automatic light/dark choice)
            val custom = Prefs.widgetBg(ctx)
            val lightText = custom != 0 && android.graphics.Color.luminance(custom) < 0.5f
            val darkText = custom != 0 && !lightText
            val ov = Prefs.textColorEff(ctx)
            val main = WallpaperTheme.readable(ctx, if (ov != 0) ov else if (lightText) 0xFFF2F2F5.toInt() else if (darkText) 0xFF1B1B1F.toInt() else ctx.getColor(R.color.nt_text))
            val sub = WallpaperTheme.readable(ctx, if (ov != 0) Feed.alpha(ov, 0xB3) else if (lightText) 0xFFB4B4BC.toInt() else if (darkText) 0xFF55555C.toInt() else ctx.getColor(R.color.nt_sub))
            val hsc = bs(ctx, "head")
            val noMsg = Feed.items(ctx).isEmpty() // the icons can be different while the inbox is empty
            txt(rv, ctx, R.id.hdr_title, titleText(ctx, noMsg), 16f * hsc * isc(ctx, "w_title") * psc(ctx, "title"), true)
            hideWord(rv, ctx, "title", R.id.hdr_title)
            rv.setTextColor(R.id.hdr_title, WallpaperTheme.readable(ctx, Prefs.partColor(ctx, "title").let { if (it != 0) it else main }))
            txt(rv, ctx, R.id.wnote, Look.noteLabel(ctx, noMsg), 13f * hsc * isc(ctx, "w_note") * psc(ctx, "note"), true)
            txt(rv, ctx, R.id.wclear, clearText(ctx, Prefs.emojiFor(ctx, "clear", noMsg)), 13f * hsc * isc(ctx, "w_clear") * psc(ctx, "clear"), false)
            Placed.addClear(R.id.wclear)
            hideWord(rv, ctx, "clear", R.id.wclear)
            val ic = Prefs.iconColor(ctx)
            rv.setTextColor(R.id.wclear, Prefs.partColor(ctx, "clear").let { if (it != 0) it else if (ic != 0) ic else iconSub(ctx, sub) })
            rv.setInt(R.id.wset, "setColorFilter", Prefs.partColor(ctx, "gear").let { if (it != 0) it else if (ic != 0) ic else iconSub(ctx, sub) })
            val gs = Prefs.gearSize(ctx).toFloat() * hsc * isc(ctx, "w_gear")
            rv.setViewLayoutWidth(R.id.wset, gs + 6f, TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutHeight(R.id.wset, gs + 4f, TypedValue.COMPLEX_UNIT_DIP)
            txt(rv, ctx, R.id.empty_txt, Extras.quietText(ctx) ?: Prefs.emptyText(ctx), 13f * psc(ctx, "empty"), false)
            // Hide only the "Nothing new" wording; the snooze / quiet-hours message always stays visible.
            rv.setViewVisibility(
                R.id.empty_txt,
                if (Prefs.showEmptyText(ctx) || Extras.quietText(ctx) != null) android.view.View.VISIBLE else android.view.View.GONE
            )
            rv.setTextColor(R.id.empty_txt, Prefs.partColor(ctx, "empty").let { if (it != 0) it else sub })
            // Once the icon has been moved with Move it is drawn at its own place (the free copy) and not in the message area
            val refreshMoved = freeNow(ctx) && (Prefs.freePos(ctx).isNotEmpty() || com.example.notiftiles.v2.PrefsBridge.forWidget(ctx).item("refresh") != null)
            rv.setViewVisibility(R.id.wrefresh, if (Prefs.refreshShow(ctx) && !refreshMoved) android.view.View.VISIBLE else android.view.View.GONE)
            rv.setViewVisibility(R.id.wrefreshf, if (Prefs.refreshShow(ctx) && refreshMoved) android.view.View.VISIBLE else android.view.View.GONE)
            rv.setInt(R.id.empty, "setGravity", if (Prefs.refreshTop(ctx)) (android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL) else android.view.Gravity.CENTER)
            val rc = Prefs.partColor(ctx, "refresh").let { if (it != 0) it else if (ic != 0) ic else Feed.alpha(sub, 0x99) }
            for (rid in REFRESH_IDS) rv.setInt(rid, "setColorFilter", rc)
            for (uid in UPDATED_IDS) rv.setTextColor(uid, Prefs.partColor(ctx, "updated").let { if (it != 0) it else Feed.alpha(sub, 0x99) })
            val rs = Prefs.refreshSize(ctx).toFloat() * isc(ctx, "w_refresh")
            for (rid in REFRESH_IDS) {
                rv.setViewLayoutWidth(rid, rs + 12f, TypedValue.COMPLEX_UNIT_DIP)
                rv.setViewLayoutHeight(rid, rs + 12f, TypedValue.COMPLEX_UNIT_DIP)
            }

            // ---- Clock / weather / date circles and the Where to? box
            val circ = Prefs.circleColor(ctx)
            val circleTint = ColorStateList.valueOf(if (circ != 0) circ else ctx.getColor(R.color.nt_circle))
            val circleText = if (ov != 0) ov else if (circ != 0) Look.contrast(circ) else ctx.getColor(R.color.nt_text)
            val circleSub = if (ov != 0 || circ != 0) Feed.alpha(circleText, 0xB3) else ctx.getColor(R.color.nt_sub)
            val shapeRes = Look.shapeRes(ctx)
            val topSize = Prefs.topSize(ctx).toFloat() * bs(ctx, "top")
            val clockFmt = Prefs.clockFmt(ctx)
            val f12 = if (clockFmt == 2) "HH:mm" else "h:mm"
            val f24 = if (clockFmt == 1) "h:mm" else "HH:mm"
            val dateFmt = Prefs.DATE_FORMATS[Prefs.dateFmt(ctx)].first
            run {
                val slot = 0 // one view per item now (see addItems)
                for ((id, ik) in listOf(W_CLOCK[slot] to "w_clock", W_WEATHER[slot] to "w_weather", W_DATE[slot] to "w_date")) {
                    rv.setColorStateList(id, "setBackgroundTintList", circleTint)
                    rv.setInt(id, "setBackgroundResource", shapeRes)
                    rv.setTextColor(id, circleText)
                    // alpha201: the weather is never narrower than its temperature, or the degree sign wraps to its own line
                    val least = if (ik != "w_weather") 0f else 13f * isc(ctx, ik) * psc(ctx, "weather") * Look.scale(ctx) * ctx.resources.configuration.fontScale * 5f
                    rv.setViewLayoutWidth(id, maxOf(topSize * isc(ctx, ik) * wst(ctx, ik), least), TypedValue.COMPLEX_UNIT_DIP)
                    rv.setViewLayoutHeight(id, topSize * isc(ctx, ik) * hst(ctx, ik), TypedValue.COMPLEX_UNIT_DIP)
                }
                for ((k, ids) in listOf("clock" to W_CLOCK, "weather" to W_WEATHER, "date" to W_DATE)) {
                    val pc = Prefs.partColor(ctx, k)
                    if (pc != 0) rv.setTextColor(ids[slot], pc)
                }
                // clears the beans an earlier version put under these
                for (tid in listOf(W_CLOCK[slot], W_WEATHER[slot], W_DATE[slot]) + MC_ID.values) rv.setTextViewCompoundDrawables(tid, 0, 0, 0, 0)
                val clock = W_CLOCK[slot]
                rv.setCharSequence(clock, "setFormat12Hour", Look.coffee(ctx, Look.span(ctx, f12, true)))
                rv.setCharSequence(clock, "setFormat24Hour", Look.coffee(ctx, Look.span(ctx, f24, true)))
                rv.setTextViewTextSize(clock, TypedValue.COMPLEX_UNIT_SP, 14f * Look.scale(ctx) * isc(ctx, "w_clock") * psc(ctx, "clock"))
                val date = W_DATE[slot]
                rv.setCharSequence(date, "setFormat12Hour", Look.coffee(ctx, Look.span(ctx, dateFmt, true)))
                rv.setCharSequence(date, "setFormat24Hour", Look.coffee(ctx, Look.span(ctx, dateFmt, true)))
                rv.setTextViewTextSize(date, TypedValue.COMPLEX_UNIT_SP, 12f * Look.scale(ctx) * isc(ctx, "w_date") * psc(ctx, "date"))
                // The merged shape: the chosen parts in the top-row order, one under the other (or side by side).
                val mid = W_MERGE[slot]
                // Colour: the colour chosen for this shape in Customize, else the circle colour
                val ownCol = Prefs.shapeColor(ctx, 1)
                rv.setColorStateList(mid, "setBackgroundTintList", if (ownCol != 0) ColorStateList.valueOf(ownCol) else circleTint)
                rv.setInt(mid, "setBackgroundResource", if (Prefs.mergeShape(ctx) >= 0) Look.shapeResFor(Prefs.mergeShape(ctx)) else shapeRes)
                if (Prefs.shapeNoBg(ctx, 1)) {
                    if (Prefs.autoPlate(ctx) && WallpaperTheme.unsure(ctx)) rv.setColorStateList(mid, "setBackgroundTintList", ColorStateList.valueOf(WallpaperTheme.BACKING))
                    else rv.setInt(mid, "setBackgroundColor", 0)
                } else if (Prefs.shapeAlpha(ctx, 1) < 100) rv.setColorStateList(mid, "setBackgroundTintList", ColorStateList.valueOf(tintOf(if (ownCol != 0) ownCol else circleTint.defaultColor, Prefs.shapeAlpha(ctx, 1))))
                // Space around the merged shape in the rows layout (the free layout places it with Move)
                if (!freeNow(ctx)) setShapeMargins(rv, mid, ctx, 1, 6f)
                val minH = Math.round(topSize * isc(ctx, "w_merge") * hst(ctx, "w_merge") * ctx.resources.displayMetrics.density)
                val perPart = if (Prefs.mergeHoriz(ctx)) minH else minH / mergedItems(ctx).size.coerceAtLeast(1)
                val gapPx = Math.round((Prefs.mergeGap(ctx) + (Prefs.shapeTidyGap(ctx, 1) - 6) / 2f).coerceAtLeast(0f) * ctx.resources.displayMetrics.density)
                for (pid in MC_ID.values) {
                    // Space around each part: bigger and easier to tap (up and down when stacked, left and right when side by side)
                    if (Prefs.mergeHoriz(ctx)) rv.setViewPadding(pid, gapPx, 0, gapPx, 0) else rv.setViewPadding(pid, 0, gapPx, 0, gapPx)
                    rv.setInt(pid, "setMinHeight", perPart)
                    rv.setTextViewTextSize(pid, TypedValue.COMPLEX_UNIT_SP, (if (pid == R.id.wmc_date) 12f else 13f) * Look.scale(ctx) * isc(ctx, "w_merge") * psc(ctx, "merge"))
                }
                // Each part of the first shape: its own shape and its place (right and down), as in the other shapes
                for ((idx, k) in mergeKeys(ctx).filter { it in mergedItems(ctx) }.withIndex()) applyItemLook(rv, ctx, k, PART_ID.getValue(k), 1, idx)
                // Icons, shortcuts and dial circles in the first shape: the same look as in the other shapes
                for (k in mergedItems(ctx)) if (k !in MC_ID) setExtraPart(rv, ctx, k, PART_ID.getValue(k), 1)
                if (Prefs.itemW(ctx, "w_merge") != 100) {
                    // Grow (or shrink) from the shape's natural wrap_content width instead of forcing a fixed width,
                    // so the Width slider always shows and the "Space between the parts" slider still counts.
                    val d = ctx.resources.displayMetrics.density
                    val extra = (wst(ctx, "w_merge") - 1f) * 120f // total dp added (negative = narrower)
                    val side = Math.round((14f + extra / 2f).coerceAtLeast(0f) * d)
                    rv.setViewPadding(mid, side, 0, side, 0)
                }
                // Room inside the merged shape: the parts sit this far from its edge (the width setting above still counts)
                val roomPx = Math.round(Prefs.mergeRoom(ctx) * ctx.resources.displayMetrics.density)
                if (roomPx > 0) {
                    val sidePx = if (Prefs.itemW(ctx, "w_merge") != 100) Math.round((14f + ((wst(ctx, "w_merge") - 1f) * 120f) / 2f).coerceAtLeast(0f) * ctx.resources.displayMetrics.density) else 0
                    val s = maxOf(sidePx, roomPx)
                    rv.setViewPadding(mid, s, roomPx, s, roomPx)
                }
                // Keep every part inside the drawn shape (a hexagon, a circle or a diamond does not fill its box), whatever the
                // shape, the Width / Height sliders, the text size, the font or the number of parts. Only ever adds room.
                run {
                    val d = ctx.resources.displayMetrics.density
                    val horizM = Prefs.mergeHoriz(ctx)
                    val inShape = mergeKeys(ctx).filter { it in mergedItems(ctx) && it in MC_ID }
                    if (inShape.isEmpty()) return@run
                    val shapeNo = if (Prefs.mergeShape(ctx) >= 0) Prefs.mergeShape(ctx) else Prefs.shape(ctx)
                    val parts = ArrayList<Pair<String, Float>>()
                    for ((i, k) in inShape.withIndex()) {
                        val tail = "" // no dots between the clock, weather and date
                        val sp = (if (k == "date") 12f else 13f) * Look.scale(ctx) * isc(ctx, "w_merge") * psc(ctx, "merge")
                        val txt = when (k) {
                            "clock" -> "00:00"
                            "date" -> ShapeFit.dateText(Prefs.DATE_FORMATS[Prefs.dateFmt(ctx)].first)
                            else -> Weather.text(ctx)
                        }
                        parts.add((txt + tail) to sp)
                    }
                    val need = ShapeFit.need(ctx, shapeNo, horizM, gapPx, parts)
                    val wantSide = if (roomPx > 0 || Prefs.itemW(ctx, "w_merge") != 100) {
                        val sidePx = Math.round((14f + ((wst(ctx, "w_merge") - 1f) * 120f) / 2f).coerceAtLeast(0f) * d)
                        maxOf(sidePx, roomPx)
                    } else Math.round(14f * d)
                    val finalSide = maxOf(wantSide, need.sidePx)
                    val finalVert = maxOf(roomPx, need.vertPx)
                    // alpha107: with no background the left padding is invisible and only pushes the clock in; keep it small
                    val leftSide = if (Prefs.shapeNoBg(ctx, 1)) roomPx else finalSide
                    val rightSide = if (Prefs.shapeNoBg(ctx, 1)) roomPx else finalSide
                    rv.setViewPadding(mid, leftSide, finalVert, rightSide, finalVert)
                }
                // alpha109: one rule for every item in the first shape: the space between neighbours is exactly
                // "Space between items", with nothing before the first one.
                if (!Prefs.shapeAbs(ctx, 1) && Prefs.mergeHoriz(ctx)) {
                    val between = Prefs.shapeTidyGap(ctx, 1) + Prefs.mergeGap(ctx) * 2f
                    val shown = mergedItems(ctx)
                    val top = Prefs.order(ctx).filter { it in shown }
                    for ((i, k) in (top + shown.filter { it !in top }).withIndex()) {
                        val id = PART_ID.getValue(k)
                        rv.setViewPadding(id, 0, 0, 0, 0)
                        rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, (if (i == 0) 0f else between) + Prefs.itemOffX(ctx, k), TypedValue.COMPLEX_UNIT_DIP)
                    }
                }
                // Free placement: the first shape hugs its items too (the room set in Customize, a small edge)
                if (Prefs.shapeAbs(ctx, 1)) {
                    val dd = ctx.resources.displayMetrics.density
                    val cor = Prefs.shapeShape(ctx, 1) in 3..7
                    val pad = Math.round(maxOf(4, Prefs.mergeRoom(ctx), if (cor) 8 else 0) * dd)
                    rv.setViewPadding(mid, pad, pad, pad, pad)
                }
            }
            for (i in W_LOC.indices) {
                if (!freeNow(ctx) && Prefs.whereWidth(ctx) > 0)
                    rv.setViewLayoutWidth(W_LOC[i], Prefs.whereWidth(ctx).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                rv.setColorStateList(W_LOC[i], "setBackgroundTintList", circleTint)
                if (Prefs.whereNoBg(ctx)) rv.setInt(W_LOC[i], "setBackgroundColor", 0)
                rv.setViewLayoutHeight(W_LOC[i], 40f * bs(ctx, "top") * isc(ctx, "w_where") * hst(ctx, "w_where"), TypedValue.COMPLEX_UNIT_DIP)
            }
            // While Google Maps is navigating this box becomes a one-tap red "Exit navigation"
            val navigating = LocationAuto.navNotification() != null
            val whereText = if (navigating) "Exit navigation" else "Where to?"
            for (w in W_WW) txt(rv, ctx, w, whereText, 12f * bs(ctx, "top") * isc(ctx, "w_where") * psc(ctx, "where"), false)
            val wc = Prefs.partColor(ctx, "where")
            val whereColor = if (navigating) 0xFFE53935.toInt() else if (wc != 0) wc else circleSub
            for (w in W_WW) rv.setTextColor(w, whereColor)
            if (!navigating) for (w in W_WW) rv.setTextViewText(w, Look.coffee(ctx, Look.span(ctx, Look.caseOf(ctx, whereText), false)))

            // ---- Fast-dial circles
            val dark = Feed.isDark(ctx)
            val filled = Feed.style("com.whatsapp")
            val empty = Feed.style("")
            val dc = Prefs.dialCircle(ctx)
            val free = freeNow(ctx)
            val dsize = Prefs.dialSize(ctx).toFloat() * bs(ctx, "dial")
            val qsize = Prefs.dialSize(ctx).toFloat() * bs(ctx, "quick")
            val showNames = Prefs.dialNames(ctx)
            for (i in 0 until Prefs.DIAL_SLOTS) {
                val name = Prefs.dialName(ctx, i)
                val has = Prefs.dialNumber(ctx, i).isNotEmpty()
                val st = if (has) filled else empty
                val label = if (name.isNotBlank()) name else if (has) Prefs.dialNumber(ctx, i) else ""
                val initial = if (name.isNotBlank()) name.trim().first().uppercaseChar().toString() else if (has) "☎" else "+"
                val own = Prefs.dialCircleOf(ctx, i)
                val bgc = if (own != 0) own else if (dc != 0) dc else st.bg(dark)
                val autoFg = if (own != 0) Look.contrast(own) else if (dc != 0) Look.contrast(dc) else st.fg(dark)
                val ownText = Prefs.dialTextOf(ctx, i)
                val letterC = Prefs.partColor(ctx, "dialletter")
                val fgc = if (ownText != 0) ownText else if (letterC != 0) letterC else autoFg
                txt(rv, ctx, DIAL_CIRCLE[i], initial, 18f * isc(ctx, "d$i") * psc(ctx, "dialletter"), true)
                rv.setTextColor(DIAL_CIRCLE[i], if (ownText == 0 && has && ThemeSkin.of(ctx) != null) ThemeArt.shade(ctx, i) else fgc)
                rv.setColorStateList(DIAL_CIRCLE[i], "setBackgroundTintList", ColorStateList.valueOf(bgc))
                rv.setInt(DIAL_CIRCLE[i], "setBackgroundResource", shapeRes)
                rv.setViewLayoutWidth(DIAL_CIRCLE[i], dsize * isc(ctx, "d$i") * wst(ctx, "d$i"), TypedValue.COMPLEX_UNIT_DIP)
                rv.setViewLayoutHeight(DIAL_CIRCLE[i], dsize * isc(ctx, "d$i") * hst(ctx, "d$i"), TypedValue.COMPLEX_UNIT_DIP)
                txt(rv, ctx, DIAL_NAME[i], if (has) label else "Add", 10f * psc(ctx, "dialnames"), false)
                val dn = Prefs.partColor(ctx, "dialnames")
                rv.setTextColor(DIAL_NAME[i], if (ownText != 0) ownText else if (dn != 0) dn else sub)
                rv.setViewVisibility(DIAL_NAME[i], if (showNames) View.VISIBLE else View.GONE)
                val hideAdd = !has && !Prefs.dialAdd(ctx)
                if (!free) rv.setViewVisibility(DIAL_BOX[i], if (hideAdd) View.GONE else View.VISIBLE)
                if (!free) {
                    val nx = Prefs.itemOffX(ctx, "d$i"); val ny = Prefs.itemOffY(ctx, "d$i")
                    if (nx != 0 || ny != 0) {
                        rv.setViewLayoutMargin(DIAL_BOX[i], RemoteViews.MARGIN_START, nx.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                        rv.setViewLayoutMargin(DIAL_BOX[i], RemoteViews.MARGIN_TOP, ny.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                    }
                }
                if (free) {
                    // Each circle is on its own now: the strip colour (if one is set) becomes a plate behind each circle
                    val pdbg = Prefs.dialBg(ctx)
                    val plate = if (pdbg != 0) ((Prefs.dialBgAlpha(ctx) * 255 / 100) shl 24) or (pdbg and 0xFFFFFF) else 0
                    rv.setInt(DIAL_BOX[i], "setBackgroundResource", R.drawable.nt_dial_bg)
                    rv.setColorStateList(DIAL_BOX[i], "setBackgroundTintList", ColorStateList.valueOf(plate))
                    // A circle that sits inside a merged shape is drawn by the shape, so its own free copy is not drawn too
                    val inShape = "d$i" in mergedItems(ctx) || "d$i" in mergedExtras(ctx)
                    rv.setViewVisibility(DIAL_BOX[i], if (Prefs.show(ctx, "dial") && !hideAdd && !inShape) View.VISIBLE else View.GONE)
                }
            }
            // ---- Shortcuts row under the fast dial (off until switched on; filled slots + one "Add")
            val qOn = Prefs.quickOn(ctx)
            rv.setViewVisibility(R.id.quickwrap, if (qOn) View.VISIBLE else View.GONE)
            if (free && !qOn) for (b in Q_BOX) rv.setViewVisibility(b, View.GONE)
            if (qOn) {
                val qdbg = Prefs.dialBg(ctx)
                val qTint = if (qdbg != 0) ((Prefs.dialBgAlpha(ctx) * 255 / 100) shl 24) or (qdbg and 0xFFFFFF) else 0
                rv.setColorStateList(R.id.quickwrap, "setBackgroundTintList", ColorStateList.valueOf(qTint))
                var addShown = false
                for (i in 0 until Prefs.QUICK_SLOTS) {
                    val q = Prefs.quick(ctx, i)
                    val qs = qsize * isc(ctx, "q$i")
                    val qw = qs * wst(ctx, "q$i")
                    val qh = qs * hst(ctx, "q$i")
                    val qm = minOf(qw, qh)
                    val has = q != null
                    val show = has || (!addShown && Prefs.quickAdd(ctx))
                    if (!has) addShown = true
                    rv.setViewVisibility(Q_BOX[i], if ("q$i" in mergedExtras(ctx)) View.GONE else if (show) View.VISIBLE else if (free) View.GONE else View.INVISIBLE)
                    if (!free) {
                        val nx = Prefs.itemOffX(ctx, "q$i"); val ny = Prefs.itemOffY(ctx, "q$i")
                        if (nx != 0 || ny != 0) {
                            rv.setViewLayoutMargin(Q_BOX[i], RemoteViews.MARGIN_START, nx.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                            rv.setViewLayoutMargin(Q_BOX[i], RemoteViews.MARGIN_TOP, ny.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                        }
                    }
                    if (free) {
                        val pdbg = Prefs.dialBg(ctx)
                        val plate = if (pdbg != 0) ((Prefs.dialBgAlpha(ctx) * 255 / 100) shl 24) or (pdbg and 0xFFFFFF) else 0
                        rv.setInt(Q_BOX[i], "setBackgroundResource", R.drawable.nt_dial_bg)
                        rv.setColorStateList(Q_BOX[i], "setBackgroundTintList", ColorStateList.valueOf(plate))
                    }
                    val st = if (has) filled else empty
                    val bgc = if (dc != 0) dc else st.bg(dark)
                    val letterC = Prefs.partColor(ctx, "dialletter")
                    val fgc = if (letterC != 0) letterC else if (dc != 0) Look.contrast(dc) else st.fg(dark)
                    val picEmoji = if (q != null) Prefs.quickPicEmoji(ctx, i) else ""
                    val own = if (q != null && picEmoji.isEmpty()) Prefs.quickIcon(ctx, i).takeIf { it.isNotEmpty() }?.let { PinnedPic.thumb(ctx, it) } else null
                    val icon = if (q == null) null else if (picEmoji.isNotEmpty()) emojiBitmap(picEmoji) else if (own != null) own else if (q.type == "pic") PinnedPic.thumb(ctx, q.target) else appIconBitmap(ctx, q.pkg)
                    val isPic = own != null || (q?.type == "pic" && picEmoji.isEmpty())
                    val initial = if (q == null) "+" else if (icon != null) "" else q.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "•"
                    txt(rv, ctx, Q_CIRCLE[i], initial, 18f * isc(ctx, "q$i") * psc(ctx, "quickletter"), true)
                    rv.setTextColor(Q_CIRCLE[i], fgc)
                    // "No background" for this shortcut: the shape stays in place (same size, same tap area) but is see-through
                    rv.setColorStateList(Q_CIRCLE[i], "setBackgroundTintList", ColorStateList.valueOf(if (has && Prefs.quickNoBg(ctx, i)) 0 else bgc))
                    rv.setInt(Q_CIRCLE[i], "setBackgroundResource", Prefs.quickShape(ctx, i).let { if (has && it >= 0) Look.shapeResFor(it) else shapeRes })
                    rv.setViewLayoutWidth(Q_CIRCLE[i], qw, TypedValue.COMPLEX_UNIT_DIP)
                    rv.setViewLayoutHeight(Q_CIRCLE[i], qh, TypedValue.COMPLEX_UNIT_DIP)
                    if (icon != null) {
                        rv.setImageViewBitmap(Q_ICON[i], if (picEmoji.isNotEmpty()) ThemeArt.roast(ctx, icon) else ThemeArt.touch(ctx, icon))
                        val iconSize = if (isPic) (if (Prefs.picInside(ctx)) qm * 0.72f else qm * 0.94f) else qm * 0.62f   // a pinned picture sits inside the shape like other icons (or fills it)
                        rv.setViewLayoutWidth(Q_ICON[i], iconSize, TypedValue.COMPLEX_UNIT_DIP)
                        rv.setViewLayoutHeight(Q_ICON[i], iconSize, TypedValue.COMPLEX_UNIT_DIP)
                        rv.setViewVisibility(Q_ICON[i], View.VISIBLE)
                    } else {
                        rv.setViewVisibility(Q_ICON[i], View.GONE)
                    }
                    txt(rv, ctx, Q_NAME[i], q?.name ?: "Add", 10f * psc(ctx, "quicknames"), false)
                    // Its own colour; not set = the same colour as the fast-dial names, as before
                    val dn = Prefs.partColor(ctx, "quicknames").let { if (it != 0) it else Prefs.partColor(ctx, "dialnames") }
                    rv.setTextColor(Q_NAME[i], if (dn != 0) dn else sub)
                    rv.setViewVisibility(Q_NAME[i], if (showNames && !(q != null && Prefs.quickNoName(ctx, i))) View.VISIBLE else View.GONE)
                }
            }
            // Space between the rows of the widget (rows layout; ignored when items are placed freely)
            val rg = Prefs.rowGap(ctx)
            val dens = ctx.resources.displayMetrics.density
            val rgPx = Math.round(rg * dens)
            rv.setViewPadding(R.id.top_row, Math.round(4 * dens), 0, Math.round(4 * dens), rgPx)
            rv.setViewPadding(R.id.extra_row, Math.round(4 * dens), 0, Math.round(4 * dens), rgPx)
            rv.setViewPadding(R.id.header, Math.round(6 * dens), 0, Math.round(6 * dens), rgPx)
            rv.setViewLayoutMargin(R.id.dialwrap, RemoteViews.MARGIN_BOTTOM, rg.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutMargin(R.id.quickwrap, RemoteViews.MARGIN_BOTTOM, rg.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            applyItems(rv, ctx, sub)
        }

        private fun vis(on: Boolean, off: Int): Int = if (on) View.VISIBLE else off

        private fun set3d(rv: RemoteViews, ctx: Context, id: Int, res: Int, color: Int, dp: Float) {
            val bmp = Look.icon3d(ctx, res, color, dp)
            if (bmp != null) {
                rv.setImageViewBitmap(id, bmp)
                rv.setInt(id, "setColorFilter", 0)
            } else {
                rv.setImageViewResource(id, res)
            }
        }

        // Show / hide switches, the page bar and 3D icons. Everything is shown and flat unless changed in Look & colors.
        private fun applyItems(rv: RemoteViews, ctx: Context, sub: Int) {
            // A part set to "only when there are messages" goes while the inbox is empty and comes back with the next message
            val noMsgs = !ignoreHideEmpty && Prefs.HIDE_EMPTY_PARTS.any { Prefs.hideWhenEmpty(ctx, it.first) } && Feed.items(ctx).isEmpty()
            fun onNow(item: String, part: String) = Prefs.showItem(ctx, item) && !(noMsgs && Prefs.hideWhenEmpty(ctx, part))
            val xs0 = mergedExtras(ctx)
            rv.setViewVisibility(R.id.hdr_title, if ("w_title" in xs0) View.GONE else vis(onNow("w_title", "title"), View.INVISIBLE))
            rv.setViewVisibility(R.id.wmic, if ("w_mic" in xs0) View.GONE else vis(onNow("w_mic", "mic"), View.GONE))
            rv.setViewVisibility(R.id.wnote, if ("w_note" in xs0) View.GONE else vis(onNow("w_note", "note"), View.GONE))
            rv.setViewVisibility(R.id.wclear, if ("w_clear" in xs0) View.GONE else vis(onNow("w_clear", "clear"), View.GONE))
            rv.setViewVisibility(R.id.wset, if ("w_gear" in xs0) View.GONE else vis(Prefs.showItem(ctx, "w_gear"), View.GONE))
            rv.setViewVisibility(R.id.wedit, if ("w_edit" in xs0) View.GONE else if (Prefs.editBtn(ctx)) View.VISIBLE else View.GONE)
            rv.setTextViewText(R.id.wedit, Prefs.emojiOf(ctx, "edit").ifEmpty { "✎" })
            rv.setTextViewTextSize(R.id.wedit, TypedValue.COMPLEX_UNIT_SP, 16f * bs(ctx, "head") * isc(ctx, "w_edit"))
            rv.setTextColor(R.id.wedit, Prefs.partColor(ctx, "edit").let { if (it != 0) it else if (Prefs.iconColor(ctx) != 0) Prefs.iconColor(ctx) else iconSub(ctx, sub) })
            rv.setOnClickPendingIntent(
                R.id.wedit,
                PendingIntent.getActivity(ctx, 70, Intent(ctx, EditMenuActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )

            // ---- Pages (‹ 1/3 ›)
            val pages = Prefs.pagesOn(ctx)
            rv.setViewVisibility(R.id.pagebar, if (pages) View.VISIBLE else View.GONE)
            if (pages) {
                val total = Arrange.tileCount(ctx, Feed.items(ctx))
                val n = Arrange.pageCount(ctx, total)
                val now = Arrange.pageNow(ctx, "w", total)
                val pc = Prefs.partColor(ctx, "pages").let { if (it != 0) it else Prefs.accent(ctx) }
                val pn = Arrange.pageName(ctx, "w")
                txt(rv, ctx, R.id.wpage, (if (pn != null) "$pn  " else "") + "${now + 1}/$n", 12f * psc(ctx, "pages"), false)
                rv.setTextColor(R.id.wpage, pc)
                rv.setTextColor(R.id.wprev, pc)
                rv.setTextColor(R.id.wnext, pc)
            }

            // ---- 3D icons
            val ic = Prefs.iconColor(ctx)
            if (Prefs.icons3d(ctx)) {
                val gearC = Prefs.partColor(ctx, "gear").let { if (it != 0) it else if (ic != 0) ic else iconSub(ctx, sub) }
                val refC = Prefs.partColor(ctx, "refresh").let { if (it != 0) it else if (ic != 0) ic else iconSub(ctx, sub) }
                val rec = Recorder.recording(ctx)
                val micC = if (rec) 0xFFE53935.toInt() else Prefs.partColor(ctx, "mic").let { if (it != 0) it else if (ic != 0) ic else Prefs.accent(ctx) }
                set3d(rv, ctx, R.id.wset, R.drawable.ic_gear, gearC, Prefs.gearSize(ctx).toFloat() * bs(ctx, "head") * isc(ctx, "w_gear"))
                for (rid in REFRESH_IDS) set3d(rv, ctx, rid, R.drawable.ic_refresh, refC, Prefs.refreshSize(ctx).toFloat() * isc(ctx, "w_refresh"))
                set3d(rv, ctx, R.id.wmic, if (rec) R.drawable.ic_stop else R.drawable.ic_mic, micC, Prefs.micSize(ctx).toFloat() * bs(ctx, "head") * isc(ctx, "w_mic"))
            } else {
                rv.setImageViewResource(R.id.wset, R.drawable.ic_gear)
                for (rid in REFRESH_IDS) rv.setImageViewResource(rid, R.drawable.ic_refresh)
            }
            applyEmoji(rv, ctx)
        }

        // Emoji instead of the built-in mic / refresh icons (the red stop icon stays while recording)
        private fun applyEmoji(rv: RemoteViews, ctx: Context) {
            val em = Prefs.emojiFor(ctx, "mic", Feed.items(ctx).isEmpty())
            if (em.isNotEmpty() && !Recorder.recording(ctx)) {
                Look.emojiBitmap(ctx, em, Prefs.micSize(ctx).toFloat() * bs(ctx, "head") * isc(ctx, "w_mic"))?.let {
                    rv.setImageViewBitmap(R.id.wmic, it)
                    rv.setInt(R.id.wmic, "setColorFilter", 0)
                }
            }
            val eg = Prefs.emojiOf(ctx, "gear")
            if (eg.isNotEmpty()) {
                Look.emojiBitmap(ctx, eg, Prefs.gearSize(ctx).toFloat() * bs(ctx, "head") * isc(ctx, "w_gear"))?.let {
                    rv.setImageViewBitmap(R.id.wset, it)
                    rv.setInt(R.id.wset, "setColorFilter", 0)
                }
            }
            val er = Prefs.emojiOf(ctx, "reset")
            if (er.isNotEmpty()) {
                Look.emojiBitmap(ctx, er, Prefs.refreshSize(ctx).toFloat() * isc(ctx, "w_refresh"))?.let {
                    for (rid in REFRESH_IDS) {
                        rv.setImageViewBitmap(rid, it)
                        rv.setInt(rid, "setColorFilter", 0)
                    }
                }
            }
        }

        /** One icon or shortcut inside the merged shape: its picture, its size, and the same tap as the standalone one. */
        private fun setExtraPart(rv: RemoteViews, ctx: Context, k: String, id: Int, sh: Int) {
            if (k == "w_clear") Placed.addClear(id)
            if (k == "w_refresh") Placed.addRefresh(id)
            if (k == "clock" || k == "weather" || k == "date") { setExtraTop(rv, ctx, k, id, sh); return }
            if (k == "w_bell") { if (id == R.id.wmx_bell) setBellIn(rv, ctx, R.id.wmx_bell, R.id.mx_bell_icon, R.id.mx_bell_count) else setBell(rv, ctx); return }
            if (k == "w_title" || k == "w_count" || k == "w_clear" || k.startsWith("d")) { setExtraText(rv, ctx, k, id, sh); return }
            if (k == "w_where") { setExtraWhere(rv, ctx, id, sh); return }
            if (k == "w_flower") { setExtraFlower(rv, ctx, id, sh); return }
            val qi = if (k.startsWith("q")) (k.drop(1).toIntOrNull() ?: 0) else -1
            val q = if (qi >= 0) Prefs.quick(ctx, qi) else null
            val emoji: String
            var size: Float
            val drawable: Int
            when (k) {
                "w_mic" -> { emoji = Prefs.emojiOf(ctx, "mic"); size = Prefs.micSize(ctx).toFloat() * isc(ctx, "w_mic"); drawable = R.drawable.ic_mic }
                "w_gear" -> { emoji = Prefs.emojiOf(ctx, "gear"); size = Prefs.gearSize(ctx).toFloat() * isc(ctx, "w_gear"); drawable = R.drawable.ic_gear }
                "w_edit" -> { emoji = Prefs.emojiOf(ctx, "edit").ifEmpty { "✎" }; size = Prefs.micSize(ctx).toFloat() * isc(ctx, "w_edit"); drawable = 0 }
                "w_refresh" -> { emoji = Prefs.emojiOf(ctx, "reset"); size = Prefs.refreshSize(ctx).toFloat() * isc(ctx, "w_refresh"); drawable = R.drawable.ic_refresh }
                "w_note" -> { emoji = Prefs.emojiOf(ctx, "note").ifEmpty { "📝" }; size = Prefs.micSize(ctx).toFloat() * isc(ctx, "w_note"); drawable = 0 }
                else -> {
                    emoji = if (q != null) Prefs.quickPicEmoji(ctx, qi) else ""
                    size = Prefs.dialSize(ctx).toFloat() * (Prefs.blockScale(ctx, "quick") / 100f) * 0.62f * isc(ctx, k)
                    drawable = 0
                }
            }
            val letter = q?.name?.trim()?.take(1)?.uppercase()?.ifEmpty { "•" } ?: "+"
            // Plain glyphs (the pencil, a shortcut letter) are drawn in a colour that can be read on the shape
            // Same colours as the standalone icons: the mic in the accent colour, the gear in the soft text colour
            val defIconC = if (k == "w_mic") Prefs.accent(ctx) else if (k == "w_gear") aliveSub(ctx) else ctx.getColor(R.color.nt_text)
            val glyphC = Prefs.partColor(ctx, k.removePrefix("w_")).let { if (it != 0) it else shapeIcon(ctx, sh, defIconC) }
            size = size * shapeK(ctx, sh)
            val bmp: android.graphics.Bitmap? = when {
                emoji.isNotEmpty() -> Look.emojiBitmap(ctx, emoji, size, glyphC)
                q == null -> null
                Prefs.quickIcon(ctx, qi).isNotEmpty() -> PinnedPic.thumb(ctx, Prefs.quickIcon(ctx, qi)) ?: Look.emojiBitmap(ctx, letter, size, glyphC)
                q.type == "pic" -> PinnedPic.thumb(ctx, q.target) ?: Look.emojiBitmap(ctx, letter, size, glyphC)
                else -> appIconBitmap(ctx, q.pkg) ?: Look.emojiBitmap(ctx, letter, size, glyphC)
            }
            if (k == "w_mic" && Recorder.recording(ctx)) {
                // recording: the stop icon in red, the same as the standalone mic
                rv.setImageViewResource(id, R.drawable.ic_stop)
                rv.setInt(id, "setColorFilter", 0xFFE53935.toInt())
            } else {
                if (bmp != null) {
                    rv.setImageViewBitmap(id, if (qi < 0) bmp else if (emoji.isNotEmpty()) ThemeArt.roast(ctx, bmp) else ThemeArt.touch(ctx, bmp))
                    rv.setInt(id, "setColorFilter", 0)
                } else if (drawable != 0) {
                    // The same picture as the standalone icon: 3D when 3D icons are on, else the flat icon in its colour
                    val b3 = if (Prefs.icons3d(ctx)) Look.icon3d(ctx, drawable, glyphC, size) else null
                    if (b3 != null) {
                        rv.setImageViewBitmap(id, b3)
                        rv.setInt(id, "setColorFilter", 0)
                    } else {
                        rv.setImageViewResource(id, drawable)
                        rv.setInt(id, "setColorFilter", glyphC)
                    }
                }
            }
            // shortcut circles follow their own width and height sliders, the same as the standalone ones
            val wf = if (qi >= 0) wst(ctx, k) else 1f
            val hf = if (qi >= 0) hst(ctx, k) else 1f
            // The room around a part (Space between the parts) is padding inside this fixed-size picture, so it is added to the
            // size: otherwise a big gap leaves no room for the picture itself and the icon disappears while text parts still show.
            val padH = if (Prefs.shapeHoriz(ctx, sh)) 4f + Prefs.mergeGap(ctx) + Prefs.shapeGap(ctx, sh) else 0f
            val padV = if (!Prefs.shapeHoriz(ctx, sh)) Prefs.shapeGap(ctx, sh).toFloat() else 0f
            rv.setViewLayoutWidth(id, (size * wf).coerceAtLeast(10f) + 2f * padH, TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutHeight(id, (size * hf).coerceAtLeast(10f) + 2f * padV, TypedValue.COMPLEX_UNIT_DIP)
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val pi = when (k) {
                "w_mic" -> PendingIntent.getActivity(ctx, 40, Intent(ctx, RecordActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
                "w_edit" -> PendingIntent.getActivity(ctx, 70, Intent(ctx, EditMenuActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
                "w_gear" -> PendingIntent.getActivity(ctx, 8, Intent(ctx, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("from_widget", true), flags)
                "w_refresh" -> PendingIntent.getActivity(ctx, 11, Intent(ctx, RefreshActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
                "w_note" -> PendingIntent.getActivity(ctx, 2, Intent(ctx, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("key", "note:new"), flags)
                else -> PendingIntent.getActivity(ctx, 60 + qi, Intent(ctx, QuickActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("slot", qi), flags)
            }
            rv.setOnClickPendingIntent(id, pi)
        }

        /** The flower inside a merged shape: its chosen icon and size; a tap opens the flower menu around it. */
        private fun setExtraFlower(rv: RemoteViews, ctx: Context, id: Int, sh: Int) {
            val size = Prefs.micSize(ctx).toFloat() * 1.4f * isc(ctx, "w_flower") * shapeK(ctx, sh)
            rv.setImageViewBitmap(id, FlowerStyle.icon(ctx))
            val padH = if (Prefs.shapeHoriz(ctx, sh)) 4f + Prefs.mergeGap(ctx) + Prefs.shapeGap(ctx, sh) else 0f
            val padV = if (!Prefs.shapeHoriz(ctx, sh)) Prefs.shapeGap(ctx, sh).toFloat() else 0f
            rv.setViewLayoutWidth(id, size.coerceAtLeast(10f) + 2f * padH, TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutHeight(id, size.coerceAtLeast(10f) + 2f * padV, TypedValue.COMPLEX_UNIT_DIP)
            val open = Intent(ctx, FlowerActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            // Mutable, so the launcher can add where the icon sits (the flower opens around it)
            rv.setOnClickPendingIntent(id, PendingIntent.getActivity(
                ctx, 900, open, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        /** The clock, the weather or the date inside the second shape: same text, colour, size and tap as the standalone ones. */
        private fun setExtraTop(rv: RemoteViews, ctx: Context, k: String, id: Int, sh: Int) {
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            rv.setTextColor(id, Prefs.partColor(ctx, k).let { if (it != 0) (if (Prefs.shapeNoBg(ctx, sh) || Prefs.shapeAlpha(ctx, sh) < 35) WallpaperTheme.readable(ctx, it) else it) else shapeText(ctx, sh) })
            val sp = (if (k == "clock") 14f else if (k == "date") 12f else 13f) * Look.scale(ctx) * isc(ctx, "w_$k") * psc(ctx, k) * shapeK(ctx, sh)
            rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp)
            when (k) {
                "clock" -> {
                    val cf = Prefs.clockFmt(ctx)
                    rv.setCharSequence(id, "setFormat12Hour", Look.span(ctx, if (cf == 2) "HH:mm" else "h:mm", true))
                    rv.setCharSequence(id, "setFormat24Hour", Look.span(ctx, if (cf == 1) "h:mm" else "HH:mm", true))
                    rv.setOnClickPendingIntent(id, PendingIntent.getActivity(ctx, 6, Intent(ctx, OpenClockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags))
                }
                "date" -> {
                    val dateFmt = Prefs.DATE_FORMATS[Prefs.dateFmt(ctx)].first
                    rv.setCharSequence(id, "setFormat12Hour", Look.coffee(ctx, Look.span(ctx, dateFmt, true)))
                    rv.setCharSequence(id, "setFormat24Hour", Look.coffee(ctx, Look.span(ctx, dateFmt, true)))
                    val cal = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    rv.setOnClickPendingIntent(id, PendingIntent.getActivity(ctx, 7, cal, flags))
                }
                else -> {
                    rv.setTextViewText(id, Look.coffee(ctx, Look.span(ctx, Weather.text(ctx), true)))
                    rv.setOnClickPendingIntent(id, PendingIntent.getActivity(ctx, 4, Intent(ctx, OpenWeatherActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags))
                }
            }
        }

        /** Inbox title, count, Clear all and a fast-dial circle inside the merged shape: the same text, colours and tap as the standalone ones. */
        private fun setExtraText(rv: RemoteViews, ctx: Context, k: String, id: Int, sh: Int) {
            val hsc = bs(ctx, "head")
            val noMsg = Feed.items(ctx).isEmpty()
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val fallback = shapeText(ctx, sh)
            when {
                k == "w_title" -> {
                    txt(rv, ctx, id, titleText(ctx, noMsg), 16f * hsc * isc(ctx, "w_title") * psc(ctx, "title") * shapeK(ctx, sh), true)
                    hideWord(rv, ctx, "title", id)
                    rv.setTextColor(id, Prefs.partColor(ctx, "title").let { if (it != 0) it else fallback })
                    val open = Intent(ctx, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    rv.setOnClickPendingIntent(id, PendingIntent.getActivity(ctx, 0, open, flags))
                }
                k == "w_count" -> {
                    // alpha231: a zero is only there to hold the place, so it is small and faint
                    val zero = Feed.items(ctx).isEmpty() && keepBell(ctx) && !ignoreHideEmpty
                    txt(rv, ctx, id, Feed.items(ctx).size.toString(), 12f * isc(ctx, "w_count") * shapeK(ctx, sh) * (if (zero) 0.7f else 1f), !zero)
                    rv.setFloat(id, "setAlpha", if (zero) 0.35f else 1f)
                    rv.setViewVisibility(id, if (Feed.items(ctx).isNotEmpty() || ignoreHideEmpty || keepBell(ctx)) View.VISIBLE else View.GONE)
                    if (id == R.id.wmx_count) setBellIn(rv, ctx, R.id.mx_cbell_box, R.id.mx_cbell_icon, R.id.mx_cbell_count)
                    rv.setTextColor(id, Prefs.partColor(ctx, "count").let { if (it != 0) it else 0xFFFFFFFF.toInt() })
                    rv.setInt(id, "setBackgroundResource", 0) // a plain number, no circle
                    val open = Intent(ctx, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    rv.setOnClickPendingIntent(id, PendingIntent.getActivity(ctx, 0, open, flags))
                }
                k == "w_clear" -> {
                    txt(rv, ctx, id, clearText(ctx, Prefs.emojiFor(ctx, "clear", noMsg)), 13f * isc(ctx, "w_clear") * psc(ctx, "clear") * shapeK(ctx, sh), false)
                    hideWord(rv, ctx, "clear", id)
                    rv.setTextColor(id, Prefs.partColor(ctx, "clear").let { if (it != 0) it else fallback })
                    val clear = Intent(ctx, TilesWidget::class.java).setAction(ACTION_CLEAR)
                    rv.setOnClickPendingIntent(id, PendingIntent.getBroadcast(ctx, 3, clear, flags))
                }
                else -> {
                    // fast-dial circle: the letter on the same circle as the standalone one, opens the same dial slot
                    val i = k.drop(1).toIntOrNull() ?: 0
                    val dark = Feed.isDark(ctx)
                    val name = Prefs.dialName(ctx, i)
                    val has = Prefs.dialNumber(ctx, i).isNotEmpty()
                    // An empty fast-dial place never shows a "+" inside the merged shape: its circle is hidden instead
                    if (!has && name.isBlank()) { rv.setViewVisibility(id, View.GONE); return }
                    rv.setViewVisibility(id, View.VISIBLE)
                    val st = if (has) Feed.style("com.whatsapp") else Feed.style("")
                    val dc = Prefs.dialCircle(ctx)
                    val own = Prefs.dialCircleOf(ctx, i)
                    val bgc = if (own != 0) own else if (dc != 0) dc else st.bg(dark)
                    val autoFg = if (own != 0) Look.contrast(own) else if (dc != 0) Look.contrast(dc) else st.fg(dark)
                    val ownText = Prefs.dialTextOf(ctx, i)
                    val letterC = Prefs.partColor(ctx, "dialletter")
                    val fgc = if (ownText != 0) ownText else if (letterC != 0) letterC else autoFg
                    val initial = if (name.isNotBlank()) name.trim().first().uppercaseChar().toString() else if (has) "☎" else "+"
                    txt(rv, ctx, id, initial, 18f * isc(ctx, k) * psc(ctx, "dialletter") * shapeK(ctx, sh), true)
                    rv.setTextColor(id, if (ownText == 0 && has && ThemeSkin.of(ctx) != null) ThemeArt.shade(ctx, i) else fgc)
                    rv.setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(bgc))
                    rv.setInt(id, "setBackgroundResource", Look.shapeRes(ctx))
                    val dsize = Prefs.dialSize(ctx).toFloat() * bs(ctx, "dial")
                    rv.setViewLayoutWidth(id, dsize * isc(ctx, k) * wst(ctx, k) * shapeK(ctx, sh), TypedValue.COMPLEX_UNIT_DIP)
                    rv.setViewLayoutHeight(id, dsize * isc(ctx, k) * hst(ctx, k) * shapeK(ctx, sh), TypedValue.COMPLEX_UNIT_DIP)
                    val dial = Intent(ctx, DialActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("slot", i)
                    rv.setOnClickPendingIntent(id, PendingIntent.getActivity(ctx, 10 + i, dial, flags))
                }
            }
        }

        /** The Where to? box inside the merged shape: the pin and the words, and the same tap as the standalone box. */
        private fun setExtraWhere(rv: RemoteViews, ctx: Context, id: Int, sh: Int) {
            val navigating = LocationAuto.navNotification() != null
            val whereText = if (navigating) "Exit navigation" else "Where to?"
            txt(rv, ctx, R.id.wmx_wtext, whereText, 12f * bs(ctx, "top") * isc(ctx, "w_where") * psc(ctx, "where") * shapeK(ctx, sh), false)
            val wc = Prefs.partColor(ctx, "where")
            val whereColor = if (navigating) 0xFFE53935.toInt() else if (wc != 0) wc else ctx.getColor(R.color.nt_sub)
            rv.setTextColor(R.id.wmx_wtext, whereColor)
            if (!navigating) rv.setTextViewText(R.id.wmx_wtext, Look.coffee(ctx, Look.span(ctx, Look.caseOf(ctx, whereText), false)))
            if (Prefs.whereGap(ctx) >= 0) rv.setViewLayoutMargin(R.id.wmx_wtext, RemoteViews.MARGIN_START, Prefs.whereGap(ctx).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            val bmp = pinBitmap(ctx)
            if (bmp == null) rv.setImageViewResource(R.id.wmx_wpin, R.drawable.ic_pin) else rv.setImageViewBitmap(R.id.wmx_wpin, bmp)
            rv.setViewVisibility(R.id.wmx_wpin, if (Prefs.whereNoPin(ctx)) View.GONE else View.VISIBLE)
            val pin = 20f * bs(ctx, "top") * isc(ctx, "w_where")
            rv.setViewLayoutWidth(R.id.wmx_wpin, pin, TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutHeight(R.id.wmx_wpin, pin, TypedValue.COMPLEX_UNIT_DIP)
            val where = Intent(ctx, DestinationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("exit_if_nav", true)
            rv.setOnClickPendingIntent(id, PendingIntent.getActivity(ctx, 5, where, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        /** The same picture the standalone Where to? box shows (Maps icon, red pin, emoji or your own picture). */
        private fun pinBitmap(ctx: Context): android.graphics.Bitmap? = when (Prefs.pinMode(ctx)) {
            1 -> null
            2 -> Prefs.emojiOf(ctx, "pin").let { if (it.isEmpty()) null else emojiBitmap(it) }
            3 -> Prefs.pinPic(ctx)?.let { PinnedPic.thumb(ctx, it) }
            else -> appIconBitmap(ctx, "com.google.android.apps.maps")
        }

        /** Hides the standalone copies of the parts that sit in the merged shape. Runs last, so it wins over the normal layout. */
        private fun hideMergedParts(rv: RemoteViews, ctx: Context) {
            val xs = mergedExtras(ctx)
            if ("w_title" in xs) rv.setViewVisibility(R.id.hdr_title, View.GONE)
            if ("w_count" in xs) rv.setViewVisibility(R.id.count_box, View.GONE)
            if ("w_bell" in xs) rv.setViewVisibility(R.id.bell_box, View.GONE)
            if ("w_clear" in xs) rv.setViewVisibility(R.id.wclear, View.GONE)
            if ("w_where" in xs) for (w in W_LOC) rv.setViewVisibility(w, View.GONE)
            if ("w_refresh" in xs) for (r in REFRESH_IDS) rv.setViewVisibility(r, View.GONE)
            for (i in 0 until Prefs.DIAL_SLOTS) if ("d$i" in xs || FlowerStyle.takes(ctx, "d$i")) rv.setViewVisibility(DIAL_BOX[i], View.GONE)
            // Items ticked into the flower are not drawn on the widget as well
            for ((k, v) in listOf("w_mic" to R.id.wmic, "w_note" to R.id.wnote, "w_gear" to R.id.wset, "w_edit" to R.id.wedit,
                    "w_title" to R.id.hdr_title, "w_clear" to R.id.wclear))
                if (FlowerStyle.takes(ctx, k)) rv.setViewVisibility(v, View.GONE)
            if (FlowerStyle.takes(ctx, "w_where")) for (w in W_LOC) rv.setViewVisibility(w, View.GONE)
            if (FlowerStyle.takes(ctx, "w_refresh")) for (r in REFRESH_IDS) rv.setViewVisibility(r, View.GONE)
            for (i in 0 until Prefs.QUICK_SLOTS) if (FlowerStyle.takes(ctx, "q$i")) rv.setViewVisibility(Q_BOX[i], View.GONE)
        }

        /** The colour extra shape n is drawn in: its own colour, else the circle colour, else the normal circle. */
        private fun shapeBg(ctx: Context, n: Int): Int =
            if (Prefs.shapeColor(ctx, n) != 0) Prefs.shapeColor(ctx, n) else if (Prefs.circleColor(ctx) != 0) Prefs.circleColor(ctx) else ctx.getColor(R.color.nt_circle)

        /** [base] with [pct] percent of its opacity (100 = the colour as it is, 0 = see-through). */
        private fun tintOf(base: Int, pct: Int): Int {
            val a = (android.graphics.Color.alpha(base) * pct / 100).coerceIn(0, 255)
            return (a shl 24) or (base and 0xFFFFFF)
        }

        /** [col] on extra shape n: if they are too alike to read (white on white), the readable colour is used. */
        private fun fitOnShape(ctx: Context, n: Int, col: Int): Int {
            if (Prefs.shapeNoBg(ctx, n) || Prefs.shapeAlpha(ctx, n) < 35) return WallpaperTheme.readable(ctx, col) // almost no background: the widget / wallpaper behind shows through
            val bg = shapeBg(ctx, n)
            return if (Math.abs(android.graphics.Color.luminance(col) - android.graphics.Color.luminance(bg)) < 0.3f) Look.contrast(bg) else col
        }

        /** Colour of the text in extra shape n (title, count, Clear all, clock, weather, date, dial letters without their own colour). */
        private fun shapeText(ctx: Context, n: Int): Int {
            if (Prefs.shapeIconColor(ctx, n) != 0) return Prefs.shapeIconColor(ctx, n)
            val ov = Prefs.textColorEff(ctx)
            return fitOnShape(ctx, n, if (ov != 0) ov else ctx.getColor(R.color.nt_text))
        }

        /** Colour of the icons in extra shape n (mic, gear, pencil, shortcut letters). */
        private fun shapeIcon(ctx: Context, n: Int, def: Int = ctx.getColor(R.color.nt_text)): Int {
            if (Prefs.shapeIconColor(ctx, n) != 0) return Prefs.shapeIconColor(ctx, n)
            val ic = Prefs.iconColor(ctx)
            return fitOnShape(ctx, n, if (ic != 0) ic else def)
        }

        /** Space around a merged shape in the rows layout. [startBase] is the 6dp the layout always had on the start side. */
        private fun setShapeMargins(rv: RemoteViews, id: Int, ctx: Context, n: Int, startBase: Float) {
            rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, startBase + Prefs.shapeMargin(ctx, n, "l"), TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutMargin(id, RemoteViews.MARGIN_END, Prefs.shapeMargin(ctx, n, "r").toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, Prefs.shapeMargin(ctx, n, "t").toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutMargin(id, RemoteViews.MARGIN_BOTTOM, Prefs.shapeMargin(ctx, n, "b").toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        }

        /** One part inside a merged shape: its own shape (if one is chosen) and its place (right and down from its normal place). */
        /** How big everything inside shape n is: its "Icon size" slider times the "Size" +/- of the sheet (v1.1.222: Size used to do nothing for icons, circles and shortcuts). */
        private fun shapeK(ctx: Context, n: Int): Float =
            Prefs.shapeIconSize(ctx, n) / 100f * Prefs.itemScale(ctx, if (n == 1) "w_merge" else "w_merge$n") / 100f

        private fun applyItemLook(rv: RemoteViews, ctx: Context, k: String, id: Int, n: Int, idx: Int) {
            if (Prefs.itemNoBg(ctx, k)) rv.setInt(id, "setBackgroundColor", 0)
            else {
                val s = Prefs.itemShape(ctx, k)
                if (s >= 0) rv.setInt(id, "setBackgroundResource", Look.shapeResFor(s))
            }
            // alpha210: a count inside a merged shape moves left to make room for the bell and the space
            val room = 0 // alpha213: fitBell measures instead
            if (Prefs.shapeAbs(ctx, n)) {
                // Free placement: the part's own place inside the shape
                val (px, py) = Prefs.itemPos(ctx, k, idx)
                // v1.1.210: the Shift sliders (and Shift all) also work here: they add to the saved place
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, (px + Prefs.itemOffX(ctx, k) - room).coerceAtLeast(0).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, (py + Prefs.itemOffY(ctx, k)).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                return
            }
            val x = Prefs.itemOffX(ctx, k) - room
            val y = Prefs.itemOffY(ctx, k)
            if (x != 0 || y != 0) {
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, x.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, y.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            }
        }

        /** Extra shape n (2, 3 or 4): its parts (the shown ones drawn, the others hidden) and its look from the Merged widgets board. */
        private fun renderExtraShape(rv: RemoteViews, ctx: Context, n: Int) {
            val mid = extraShapeId(n)
            val xs = shownIn(ctx, n)
            for (k in Prefs.shapeParts(ctx, n)) rv.setViewVisibility(XPART_ID.getValue(k), if (k in xs) View.VISIBLE else View.GONE)
            rv.setViewVisibility(mid, if (xs.isNotEmpty()) View.VISIBLE else View.GONE)
            for (k in xs) setExtraPart(rv, ctx, k, XPART_ID.getValue(k), n)
            // Look of this shape: its own shape, colour, opacity (0 = see-through, No background = not drawn) and room
            run {
                val d = ctx.resources.displayMetrics.density
                val shapeNo = Prefs.shapeShape(ctx, n)
                rv.setInt(mid, "setBackgroundResource", if (shapeNo >= 0) Look.shapeResFor(shapeNo) else R.drawable.nt_circle_bg)
                if (Prefs.shapeNoBg(ctx, n)) {
                    if (Prefs.autoPlate(ctx) && WallpaperTheme.unsure(ctx)) rv.setColorStateList(mid, "setBackgroundTintList", ColorStateList.valueOf(WallpaperTheme.BACKING))
                    else rv.setInt(mid, "setBackgroundColor", 0)
                } else rv.setColorStateList(mid, "setBackgroundTintList", ColorStateList.valueOf(tintOf(shapeBg(ctx, n), Prefs.shapeAlpha(ctx, n))))
                // Shapes with corners or slanted sides (diamond, hexagon, octagon, teardrop, leaf) need a little more room so the circles stay inside
                val cornered = shapeNo in 3..7 && !Prefs.shapeNoBg(ctx, n) // an invisible shape needs no extra room
                val room = Prefs.shapeRoom(ctx, n)
                // Free placement: the shape hugs its items, so it only gets the room set in Customize and a small edge
                val side = Math.round((if (Prefs.shapeAbs(ctx, n)) maxOf(4, room, if (cornered) 14 else 0) else maxOf(14, room, if (cornered) 22 else 0)) * d)
                val vert = Math.round((if (Prefs.shapeAbs(ctx, n)) maxOf(4, room, if (cornered) 8 else 0) else maxOf(room, if (cornered) 8 else 0)) * d)
                rv.setViewPadding(mid, side, vert, side, vert)
            }
            for (k in xs) setExtraPart(rv, ctx, k, XPART_ID.getValue(k), n)
            for ((idx, k) in Prefs.shapeParts(ctx, n).withIndex()) if (k in xs) applyItemLook(rv, ctx, k, XPART_ID.getValue(k), n, idx)
            if (Prefs.shapeHoriz(ctx, n)) {
                // side by side: a little room left and right of each part, plus the "space between the parts" setting
                val d = ctx.resources.displayMetrics.density
                val side = Math.round((4f + Prefs.mergeGap(ctx) + Prefs.shapeGap(ctx, n)) * d)
                for (k in xs) rv.setViewPadding(XPART_ID.getValue(k), side, 0, side, 0)
            } else if (Prefs.shapeGap(ctx, n) > 0) {
                // one under the other: room above and below each part
                val d = ctx.resources.displayMetrics.density
                val vgap = Math.round(Prefs.shapeGap(ctx, n) * d)
                for (k in xs) rv.setViewPadding(XPART_ID.getValue(k), 0, vgap, 0, vgap)
            }
            // "Space between items" (6 = as before): real space OUTSIDE each part (a margin), so circles and other parts that draw their own
            // shape move apart instead of just getting smaller inside. Half of the extra on each side of a part.
            val outside = maxOf(0f, (Prefs.shapeTidyGap(ctx, n) - 6) / 2f)
            if (outside > 0f && !Prefs.shapeAbs(ctx, n)) {   // free placement keeps its own places (the slider re-tidies them instead)
                val horiz = Prefs.shapeHoriz(ctx, n)
                for (k in xs) {
                    val id = XPART_ID.getValue(k)
                    if (horiz) {
                        rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, outside + Prefs.itemOffX(ctx, k), TypedValue.COMPLEX_UNIT_DIP)
                        rv.setViewLayoutMargin(id, RemoteViews.MARGIN_END, outside, TypedValue.COMPLEX_UNIT_DIP)
                    } else {
                        rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, outside + Prefs.itemOffY(ctx, k), TypedValue.COMPLEX_UNIT_DIP)
                        rv.setViewLayoutMargin(id, RemoteViews.MARGIN_BOTTOM, outside, TypedValue.COMPLEX_UNIT_DIP)
                    }
                }
            }
            // Space around the shape in the rows layout (the free layout places it with Move instead)
            if (!freeNow(ctx)) setShapeMargins(rv, mid, ctx, n, 6f)
        }

        /** Items merged into one shape: the clock, weather and date that are on, when the shape is on. */
        private fun mergedItems(ctx: Context): Set<String> {
            if (!mergeShapeOn(ctx)) return emptySet()
            return Prefs.shapeParts(ctx, 1).filter { extraShown(ctx, it) }.toSet()
        }

        private fun lit(s: String): String = "'" + s.replace("'", "''") + "'"

        // Which top-row items are shown, and the merged shape (it replaces its items while two or more of them are on).
        private fun applyLayout(rv: RemoteViews, ctx: Context) {
            val mergedKeys = mergedItems(ctx) + mergedExtras(ctx)
            rv.setViewVisibility(R.id.wclock, if (Prefs.show(ctx, "clock") && "clock" !in mergedKeys) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.wweather, if (Prefs.show(ctx, "weather") && "weather" !in mergedKeys) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.wdate, if (Prefs.show(ctx, "date") && "date" !in mergedKeys) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.wmerge, if (mergeShapeOn(ctx)) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.wloc, if (Prefs.show(ctx, "maps")) View.VISIBLE else View.GONE)
            // Free placement: each fast-dial circle is placed on its own (the moved ones), so the original row is not drawn too
            rv.setViewVisibility(R.id.dialwrap, if (Prefs.show(ctx, "dial") && !freeNow(ctx)) View.VISIBLE else View.GONE)
            val accent = Prefs.accent(ctx)
            rv.setTextColor(R.id.wnote, Prefs.partColor(ctx, "note").let { if (it != 0) it else accent })
            val recNow = Recorder.recording(ctx)
            rv.setImageViewResource(R.id.wmic, if (recNow) R.drawable.ic_stop else R.drawable.ic_mic)
            rv.setInt(R.id.wmic, "setColorFilter", if (recNow) 0xFFE53935.toInt() else Prefs.partColor(ctx, "mic").let { if (it != 0) it else if (Prefs.iconColor(ctx) != 0) Prefs.iconColor(ctx) else accent })
            val ms = Prefs.micSize(ctx).toFloat() * bs(ctx, "head") * isc(ctx, "w_mic")
            rv.setViewLayoutWidth(R.id.wmic, ms + 12f, TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutHeight(R.id.wmic, ms + 4f, TypedValue.COMPLEX_UNIT_DIP)
            rv.setInt(R.id.count, "setBackgroundResource", 0) // a plain number, no circle
        }

        /** alpha177: the bell's colour: its own colour, else the count's colour, else white. */
        private fun bellColour(ctx: Context): Int = Prefs.partColor(ctx, "bell").let { if (it != 0) it else
            Prefs.partColor(ctx, "count").let { c -> if (c != 0) c else 0xFFFFFFFF.toInt() } }

        /** alpha197: the editor shows a sample bell, so Neat, Fit and the size buttons make room for it. */
        /** The furthest right the count may start so that the bell after it stays in sight. */
        private fun countLimit(ctx: Context, wide: Float): Float =
            wide - 40f - (24f + 8f * (Feed.items(ctx).size.toString().length - 1)) - (Prefs.bellGap(ctx) + 4)

        private fun bellNumber(ctx: Context): Int = Reminders.pendingCount(ctx).let { if (it == 0 && ignoreHideEmpty) 1 else it }

        private fun setCount(rv: RemoteViews, ctx: Context) {
            val n = Feed.items(ctx).size
            txt(rv, ctx, R.id.count, n.toString(), 12f * isc(ctx, "w_count"), true)
            val countK = isc(ctx, "w_count") * ctx.resources.configuration.fontScale
            rv.setViewLayoutWidth(R.id.count, (24f + 8f * (n.toString().length - 1)) * countK, TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewLayoutHeight(R.id.count, 22f * countK, TypedValue.COMPLEX_UNIT_DIP)
            rv.setTextColor(R.id.count, Prefs.partColor(ctx, "count").let { if (it != 0) it else 0xFFFFFFFF.toInt() })
            val countShown = (n > 0 || ignoreHideEmpty) && Prefs.showItem(ctx, "w_count") && "w_count" !in mergedExtras(ctx)
            rv.setViewVisibility(R.id.count, if (countShown) View.VISIBLE else View.GONE)
            // alpha193: the bell is part of the count, so it is always beside it
            val inShape = "w_count" in mergedExtras(ctx)
            val bellHere = !inShape && Prefs.showItem(ctx, "w_count") && Prefs.showItem(ctx, "w_bell") && bellNumber(ctx) > 0
            if (bellHere) setBellIn(rv, ctx, R.id.cbell_box, R.id.cbell_icon, R.id.cbell_count)
            else rv.setViewVisibility(R.id.cbell_box, View.GONE)
            // alpha205: the space is part of the count's own box, so it shows whatever the layout does with margins
            val gapDp = if (bellHere) Prefs.bellGap(ctx) + 4 else 0
            val countW = (24f + 8f * (n.toString().length - 1)) * countK
            rv.setViewLayoutWidth(R.id.count, countW + gapDp, TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewPadding(R.id.count, 0, 0, (gapDp * ctx.resources.displayMetrics.density).toInt(), 0)
            if (bellHere) rv.setViewLayoutMargin(R.id.cbell_box, RemoteViews.MARGIN_START, 0f, TypedValue.COMPLEX_UNIT_DIP)
            rv.setViewVisibility(R.id.count_box, if (countShown || bellHere) View.VISIBLE else View.GONE)
        }

        /** alpha180: the reminder bell is its own item in the free layout. It shows only while reminders wait, with how many. */
        private fun setBell(rv: RemoteViews, ctx: Context) {
            // the separate bell is only for when the count itself is switched off
            if (Prefs.showItem(ctx, "w_count")) rv.setViewVisibility(R.id.bell_box, View.GONE)
            else setBellIn(rv, ctx, R.id.bell_box, R.id.bell_icon, R.id.bell_count)
        }

        private fun keepBell(ctx: Context): Boolean = Prefs.freeOn(ctx) && Prefs.autoSpaceOn(ctx)

        /** The bell in the free layout (its own item) or inside the merged shape: the same drawing, other ids. */
        private fun setBellIn(rv: RemoteViews, ctx: Context, root: Int, icon: Int, text: Int) {
            val waiting = bellNumber(ctx)
            val on = Prefs.showItem(ctx, "w_bell") && waiting > 0
            rv.setViewVisibility(root, if (on) View.VISIBLE else View.GONE)
            if (!on) return
            val inCount = icon == R.id.cbell_icon || icon == R.id.mx_cbell_icon
            // alpha237: a bigger place to tap around the bell
            if (root == R.id.mx_cbell_box && keepBell(ctx)) {
                val pad = (12 * ctx.resources.displayMetrics.density).toInt()
                rv.setViewPadding(root, pad, pad, pad, pad)
            }
            if (inCount) rv.setViewLayoutMargin(root, RemoteViews.MARGIN_START, Prefs.bellGap(ctx).toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            val k = isc(ctx, "w_bell") * (if (inCount) isc(ctx, "w_count") else 1f)
            txt(rv, ctx, text, waiting.toString(), 9f * k, true)
            rv.setColorStateList(text, "setBackgroundTintList", ColorStateList.valueOf(bellColour(ctx)))
            rv.setTextColor(text, Look.contrast(bellColour(ctx)))
            rv.setViewVisibility(text, View.VISIBLE)
            Alive.glyph(ctx, R.drawable.ic_bell, bellColour(ctx), (if (icon == R.id.cbell_icon || icon == R.id.mx_cbell_icon) 16f else 22f) * k)?.let { rv.setImageViewBitmap(icon, it) }
            rv.setViewVisibility(icon, View.VISIBLE)
        }

        /** alpha193: a ringing reminder shows above the tiles with its own Snooze and Off, nothing to open. */
        private fun setRing(rv: RemoteViews, ctx: Context) {
            val r = Reminders.ringing(ctx).firstOrNull()
            rv.setViewVisibility(R.id.ringbar, if (r == null) View.GONE else View.VISIBLE)
            if (r == null) return
            rv.setTextViewText(R.id.ring_text, "\u23F0 " + r.text)
            rv.setOnClickPendingIntent(R.id.ring_snooze, Reminders.action(ctx, r.id, r.text, true))
            rv.setOnClickPendingIntent(R.id.ring_off, Reminders.action(ctx, r.id, r.text, false))
        }

        /** 1 = one column (the compact list, or Tile look "List"), 2 = two columns of boxes. */
        fun columnsNow(ctx: Context): Int = if (Prefs.tileLook(ctx) == 1 || compactNow(ctx)) 1 else 2

        /** True when there are so many tiles that they are shown as a compact one-column list (Settings > Group messages). */
        fun compactNow(ctx: Context): Boolean {
            val at = Prefs.compactAt(ctx)
            if (at <= 0 || Prefs.swipeThrough(ctx)) return false
            return Arrange.tileCount(ctx, Feed.items(ctx)) >= at
        }

        fun refresh(ctx: Context) {
            // Keep the notification listener bound, so the music tile can see what is playing
            try { Access.rebindIfNeeded(ctx) } catch (e: Throwable) { }
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, TilesWidget::class.java))
            if (ids.isEmpty()) return
            // The music tile appeared or went away: the gaps and message tiles must move too
            if (Prefs.freeOn(ctx)) {
                val want = autoGridTop(ctx, placesNow(ctx)) ?: -1f
                if (want != lastAutoTop || (Prefs.showItem(ctx, "w_music") && !musicAutoHidden(ctx)) != lastMusicOn) { rebuildAll(ctx); return }
            }
            // alpha228: a part-update would undo auto spacing (the count came back in its old place), so draw it all again
            if (Prefs.freeOn(ctx) && Prefs.autoSpaceOn(ctx)) {
                rebuildAll(ctx)
                if (Weather.stale(ctx)) {
                    val app = ctx.applicationContext
                    Thread {
                        Weather.fetch(app)
                        rebuildAll(app)
                    }.start()
                }
                return
            }
            val rv = RemoteViews(ctx.packageName, tilesLayout(ctx))
            setDynamic(rv, ctx)
            measuredTop?.let { rv.setViewLayoutMargin(R.id.gridwrap, RemoteViews.MARGIN_TOP, it, TypedValue.COMPLEX_UNIT_DIP) }
            rv.setInt(R.id.grid, "setNumColumns", if (columnsNow(ctx) == 1) 1 else 2)
            if (Prefs.swipeThrough(ctx)) {
                rv.setViewVisibility(R.id.gridbox, View.GONE)
                rv.setViewVisibility(R.id.onebox, View.GONE)
            } else {
                rv.setViewVisibility(R.id.gridbox, if (columnsNow(ctx) == 1) View.GONE else View.VISIBLE)
                rv.setViewVisibility(R.id.onebox, if (columnsNow(ctx) == 1) View.VISIBLE else View.GONE)
            }
            // The count (and the other texts) inside the merged shapes are drawn there, not by setDynamic: redraw them too, or they keep the old number
            hideMergedParts(rv, ctx)
            for (n in 2..4) renderExtraShape(rv, ctx, n)
            for (id in ids) mgr.partiallyUpdateAppWidget(id, rv)
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.grid)
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.onecol)
            if (Weather.stale(ctx)) {
                val app = ctx.applicationContext
                Thread {
                    Weather.fetch(app)
                    val r2 = RemoteViews(app.packageName, tilesLayout(app))
                    setWeather(r2, app)
                    for (id in ids) mgr.partiallyUpdateAppWidget(id, r2)
                }.start()
            }
        }
    }
}

class TilesService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = TilesFactory(applicationContext)
}

class TilesFactory(private val ctx: Context) : RemoteViewsService.RemoteViewsFactory {
    private var tiles: List<Tile> = emptyList()
    private var shortcuts: List<String> = emptyList()
    private var compact = false
    // Swipe-through shows only the first rows: the last shown row of the list look is the one without a line under it
    private var shownLimit = 0

    override fun onCreate() {}

    /** Can this chat be answered with a typed reply (so the row gets a reply arrow)? */
    private fun canReply(sbn: StatusBarNotification): Boolean =
        sbn.notification.actions?.any { a -> a.actionIntent != null && a.remoteInputs?.any { it.allowFreeFormInput } == true } == true

    /** Rough height in dp of a box tile, to put it under the shorter of the two columns. */
    private fun estHeight(t: Tile): Int {
        val perLine = 24
        var lines = 0
        for (l in t.text.lines()) lines += maxOf(1, (l.length + perLine - 1) / perLine)
        return 52 + 16 * minOf(lines, 8)
    }

    /** The newest words of a tile for the list look: two lines (one tile per chat: its lines run oldest to newest; one tile per app: newest first). */
    /** A colour for each app: its usual one for the common apps, otherwise a fixed pick by package name. */
    private fun appColor(pkg: String): Int = when {
        pkg == "com.google.android.gm" -> 0xFFD93025.toInt()
        pkg == "com.facebook.orca" -> 0xFF8E44EC.toInt()
        pkg.startsWith("com.facebook") -> 0xFF1877F2.toInt()
        pkg.startsWith("com.instagram") -> 0xFFE1306C.toInt()
        pkg.startsWith("com.whatsapp") -> 0xFF25A859.toInt()
        pkg.contains("messaging") || pkg.contains("mms") -> 0xFF00939C.toInt()
        else -> intArrayOf(0xFFE8710A.toInt(), 0xFF5C6BC0.toInt(), 0xFF00897B.toInt(), 0xFFAD1457.toInt(), 0xFF7CB342.toInt())[(pkg.hashCode() and 0x7FFFFFFF) % 5]
    }

    /** Blends [part] of [over] into [base], keeping the see-through level of [base]. */
    private fun mix(base: Int, over: Int, part: Float): Int {
        fun ch(shift: Int) = (((base shr shift) and 0xFF) * (1 - part) + ((over shr shift) and 0xFF) * part).toInt() shl shift
        return (base and 0xFF000000.toInt()) or ch(16) or ch(8) or ch(0)
    }

    /** List look: at most two short lines, without the repeated time, sender name, "(23 hours ago)" or blank lines. */
    private fun newestLines(t: Tile): String {
        var ls = t.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // One long text without time stamps (an SMS): join it, so the two lines are filled instead of wasted on the greeting
        if (ls.none { it.startsWith("[") }) return ls.joinToString(" ")
        ls = if (Prefs.groupMode(ctx) == 1) ls.take(2) else ls.takeLast(2)
        return ls.joinToString("\n") { shortLine(it, t.title) }
    }

    private fun shortLine(line: String, title: String): String {
        var s = line.replaceFirst(Regex("^\\[[^\\]]*]\\s*"), "")
            .replace(Regex("\\s*\\(\\d+ (min|minute|hour|day)s? ago\\)"), "")
        if (title.isNotEmpty() && s.startsWith(title + ":")) s = s.substring(title.length + 1).trim()
        return s
    }

    /** The time in front of the newest message ("" when there is none), shown once beside the app name. */
    private fun newestTime(t: Tile): String {
        val stamps = t.text.lines().mapNotNull { Regex("^\\[([^\\]]*)]").find(it.trim())?.groupValues?.get(1) }
        return (if (Prefs.groupMode(ctx) == 1) stamps.firstOrNull() else stamps.lastOrNull()).orEmpty()
    }

    override fun onDataSetChanged() {
        Feed.useTheme(ctx)
        shownLimit = 0
        // One tile per chat (or per app when grouped), in the chosen order; only the current page when pages are on.
        val sliced = Arrange.slice(ctx, "w", Arrange.tiles(ctx, Feed.items(ctx), 4))
        // List look: keep the chats of one app together, apps in the order their first chat had
        val all = if (Prefs.tileLook(ctx) == 1) sliced.groupBy { it.sbn.packageName }.values.flatten() else sliced
        val most = Prefs.maxTiles(ctx)
        tiles = if (most > 0 && Prefs.scrollMode(ctx) == 0) all.take(most) else all
        compact = TilesWidget.compactNow(ctx)
        shortcuts = Arrange.shortcuts(ctx, "w")
    }

    override fun onDestroy() {}

    // Endless scrolling: the list repeats when you reach its end (only with 3 or more tiles, and not in pages mode)
    private fun endless(): Boolean = Prefs.loop(ctx) && Prefs.scrollMode(ctx) == 0 && tiles.size >= 3

    override fun getCount(): Int =
        if (Prefs.swipeThrough(ctx)) 0 else if (endless()) tiles.size * 30 else tiles.size + shortcuts.size + (if (tiles.isEmpty()) 0 else 1)

    /** "Clear all" under the last tile, in the music tile's colours so it follows the theme. */
    fun clearFooter(): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_clear_footer)
        val chosen = Prefs.musicBgColor(ctx)
        val bg = if (chosen != 0) chosen else ctx.getColor(R.color.nt_circle)
        rv.setColorStateList(R.id.clearfooter, "setBackgroundTintList", ColorStateList.valueOf(bg))
        // Icon only (the word is kept for screen readers as the button's description)
        rv.setTextViewText(R.id.clearfooter, "\uD83E\uDDF9")
        rv.setContentDescription(R.id.clearfooter, if (Prefs.clearMode(ctx) == 1) "Read all" else "Clear all")
        rv.setTextColor(R.id.clearfooter, if (chosen != 0) Look.contrast(chosen) else ctx.getColor(R.color.nt_text))
        return rv
    }

    /** Swipe-through mode: the first [max] tiles as ready views, each with what a tap should pass to the panel. */
    fun fixedTiles(max: Int): List<Pair<RemoteViews, Intent>> {
        onDataSetChanged()
        val n = minOf(if (endless()) tiles.size else tiles.size + shortcuts.size, max)
        shownLimit = n
        val out = ArrayList<Pair<RemoteViews, Intent>>()
        for (i in 0 until n) {
            val v = getViewAt(i) ?: continue
            val extra = Intent()
            if (i >= tiles.size) {
                val pkg = shortcuts.getOrNull(i - tiles.size) ?: continue
                extra.putExtra("launch", pkg)
                extra.putExtra("est", 84)
            } else {
                extra.putExtra("key", tiles[i].sbn.key)
                extra.putExtra("est", estHeight(tiles[i]))
                if (canReply(tiles[i].sbn)) extra.putExtra("canreply", true)
            }
            out.add(Pair(v, extra))
        }
        return out
    }

    // My pages: an app shortcut tile (tap opens the app).
    private fun shortcutView(pkg: String): RemoteViews {
        val dark = Feed.isDark(ctx)
        val st = Feed.style(ctx, pkg)
        val bg = st.bg(dark)
        val fg = st.fg(dark)
        val rv = RemoteViews(ctx.packageName, R.layout.widget_tile)
        rv.setColorStateList(R.id.tile_root, "setBackgroundTintList", ColorStateList.valueOf(bg))
        Look.setText(rv, ctx, R.id.appname, Feed.label(ctx, pkg), 11f * Prefs.partSize(ctx, "tapp") / 100f, false)
        rv.setTextColor(R.id.appname, Prefs.partColor(ctx, "tapp").let { if (it != 0) it else Feed.alpha(fg, 0xCC) })
        Look.setText(rv, ctx, R.id.title, "Shortcut", 13f * Prefs.partSize(ctx, "ttitle") / 100f, true)
        rv.setTextColor(R.id.title, Prefs.partColor(ctx, "ttitle").let { if (it != 0) it else fg })
        Look.setText(rv, ctx, R.id.text, "Tap to open", 12f * Prefs.partSize(ctx, "ttext") / 100f, false)
        rv.setTextColor(R.id.text, Prefs.partColor(ctx, "ttext").let { if (it != 0) it else Feed.alpha(fg, 0xDD) })
        rv.setViewVisibility(R.id.cnt, View.GONE)
        rv.setViewVisibility(R.id.appname, if (Prefs.showItem(ctx, "t_app")) View.VISIBLE else View.INVISIBLE)
        rv.setViewVisibility(R.id.title, if (Prefs.showItem(ctx, "t_title")) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.text, if (Prefs.showItem(ctx, "t_text")) View.VISIBLE else View.GONE)
        rv.setOnClickFillInIntent(R.id.tile_root, Intent().putExtra("launch", pkg))
        return rv
    }

    /** One line per tile: app, then "title: latest text", then the count. Used when there are many tiles (compact list). */
    private fun compactView(tile: Tile, bg: Int, fg: Int): RemoteViews {
        val sbn = tile.sbn
        val rv = RemoteViews(ctx.packageName, R.layout.widget_tile_row)
        rv.setColorStateList(R.id.tile_root, "setBackgroundTintList", ColorStateList.valueOf(bg))
        Look.setText(rv, ctx, R.id.appname, Feed.label(ctx, sbn.packageName), 11f * Prefs.partSize(ctx, "tapp") / 100f, false)
        rv.setTextColor(R.id.appname, Prefs.partColor(ctx, "tapp").let { if (it != 0) it else Feed.alpha(fg, 0xCC) })
        // The newest words of the tile. One tile per chat: its lines run oldest to newest, so the newest is the last (the compact row used to
        // show the oldest of the recent lines). One tile per app: the lines are newest chat first, so the first. A time stamp "[10:30] " in
        // front and a sender name that is already the title are cut, so the row does not say "Mum: [10:30] Mum: hello".
        val grouped = Prefs.groupMode(ctx) == 1
        val lines = tile.text.lines().filter { it.isNotBlank() }
        var msg = (if (grouped) lines.firstOrNull() else lines.lastOrNull()).orEmpty().replace(Regex("^\\[[^\\]]*\\]\\s*"), "")
        if (!grouped && tile.title.isNotBlank() && msg.startsWith(tile.title + ":")) msg = msg.removePrefix(tile.title + ":").trim()
        val line = if (grouped) msg else listOf(tile.title, msg).filter { it.isNotBlank() }.joinToString(": ")
        Look.setText(rv, ctx, R.id.title, line.ifBlank { tile.title }, 12f * Prefs.partSize(ctx, "ttitle") / 100f, false)
        rv.setTextColor(R.id.title, Prefs.partColor(ctx, "ttitle").let { if (it != 0) it else fg })
        Look.setText(rv, ctx, R.id.cnt, tile.count.toString(), 11f, true)
        rv.setTextColor(R.id.cnt, bg)
        rv.setColorStateList(R.id.cnt, "setBackgroundTintList", ColorStateList.valueOf(fg))
        rv.setViewVisibility(R.id.appname, if (Prefs.showItem(ctx, "t_app")) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.cnt, if (Prefs.showItem(ctx, "t_cnt")) View.VISIBLE else View.GONE)
        rv.setOnClickFillInIntent(R.id.tile_root, Intent().putExtra("key", sbn.key))
        // A reply button on the row (only when this chat can be replied to): opens the panel on this chat with the Reply box ready
        val canReply = sbn.notification.actions?.any { a -> a.actionIntent != null && a.remoteInputs?.any { it.allowFreeFormInput } == true } == true
        rv.setViewVisibility(R.id.reply, if (canReply) View.VISIBLE else View.GONE)
        rv.setTextColor(R.id.reply, fg)
        rv.setOnClickFillInIntent(R.id.reply, Intent().putExtra("key", sbn.key).putExtra("reply", true))
        return rv
    }

    override fun getViewAt(position: Int): RemoteViews? {
        if (!endless() && tiles.isNotEmpty() && position == tiles.size + shortcuts.size) {
            val footer = clearFooter()
            footer.setOnClickFillInIntent(R.id.clearfooter, Intent().putExtra("clearall", true))
            return footer
        }
        if (!endless() && position >= tiles.size) {
            val pkg = shortcuts.getOrNull(position - tiles.size) ?: return null
            return shortcutView(pkg)
        }
        if (tiles.isEmpty()) return null
        val tile = tiles[position % tiles.size]
        val sbn = tile.sbn
        val dark = Feed.isDark(ctx)
        val st = Feed.style(ctx, sbn.packageName)
        val bg = st.bg(dark)
        val fg = st.fg(dark)

        if (compact) return compactView(tile, bg, fg)
        val listLook = Prefs.tileLook(ctx) == 1
        val rv = RemoteViews(ctx.packageName, if (listLook) R.layout.widget_tile_list else R.layout.widget_tile)
        // List look. Swipe-through (rows sit directly under each other): the first row has rounded top corners, the last rounded bottom
        // corners, the rows between are square, and a thin line sits under every row but the last. The scrolling list has a fixed gap
        // between its rows, so there each row is a rounded band of its own.
        val joined = shownLimit > 0
        val rows = if (joined) shownLimit else tiles.size + shortcuts.size
        val idx = if (endless()) -1 else position
        val pkg = sbn.packageName
        val isFirst = joined && idx >= 0 && (idx == 0 || tiles.getOrNull(idx - 1)?.sbn?.packageName != pkg)
        val isLast = joined && idx >= 0 && (idx >= rows - 1 || tiles.getOrNull(idx + 1)?.sbn?.packageName != pkg)
        val appColor = appColor(pkg)
        if (listLook) {
            if (android.os.Build.VERSION.SDK_INT >= 31) rv.setViewLayoutMargin(
                R.id.tile_root, RemoteViews.MARGIN_TOP, if (isFirst && idx > 0) 6f else 0f, TypedValue.COMPLEX_UNIT_DIP
            )
            rv.setInt(
                R.id.tile_root, "setBackgroundResource",
                when {
                    !joined -> R.drawable.nt_band_one
                    idx < 0 -> R.drawable.nt_band_mid
                    isFirst && isLast -> R.drawable.nt_band_one
                    isFirst -> R.drawable.nt_band_top
                    isLast -> R.drawable.nt_band_bot
                    else -> R.drawable.nt_band_mid
                }
            )
            rv.setViewVisibility(R.id.divider, if (!joined || isLast) View.GONE else View.VISIBLE)
            rv.setInt(R.id.divider, "setBackgroundColor", Feed.alpha(fg, 0x40))
        }
        rv.setColorStateList(R.id.tile_root, "setBackgroundTintList", ColorStateList.valueOf(if (listLook) mix(bg, appColor, 0.22f) else bg))
        // One app header per group; the other rows of the group only show their time
        val time = if (listLook) newestTime(tile) else ""
        val header = if (listLook && joined && !isFirst) time
            else Feed.label(ctx, pkg) + (if (time.isEmpty()) "" else " · $time")
        Look.setText(rv, ctx, R.id.appname, header, 11f * Prefs.partSize(ctx, "tapp") / 100f, false)
        rv.setTextColor(R.id.appname, Prefs.partColor(ctx, "tapp").let { if (it != 0) it else if (listLook) mix(fg, appColor, 0.65f) else Feed.alpha(fg, 0xCC) })
        Look.setText(rv, ctx, R.id.cnt, tile.count.toString(), 11f, true)
        rv.setTextColor(R.id.cnt, bg)
        rv.setColorStateList(R.id.cnt, "setBackgroundTintList", ColorStateList.valueOf(fg))
        Look.setText(rv, ctx, R.id.title, tile.title, 13f * Prefs.partSize(ctx, "ttitle") / 100f, true)
        rv.setTextColor(R.id.title, Prefs.partColor(ctx, "ttitle").let { if (it != 0) it else fg })
        Look.setText(rv, ctx, R.id.text, if (listLook) newestLines(tile) else tile.text, 12f * Prefs.partSize(ctx, "ttext") / 100f, false)
        rv.setTextColor(R.id.text, Prefs.partColor(ctx, "ttext").let { if (it != 0) it else Feed.alpha(fg, 0xDD) })

        // Show / hide the parts of a tile
        val showApp = Prefs.showItem(ctx, "t_app")
        val showCnt = Prefs.showItem(ctx, "t_cnt")
        rv.setViewVisibility(R.id.appname, if (showApp) View.VISIBLE else View.INVISIBLE)
        rv.setViewVisibility(R.id.cnt, if (showCnt) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.tile_head, if (showApp || showCnt) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.title, if (Prefs.showItem(ctx, "t_title")) View.VISIBLE else View.GONE)
        rv.setViewVisibility(R.id.text, if (Prefs.showItem(ctx, "t_text")) View.VISIBLE else View.GONE)

        rv.setOnClickFillInIntent(R.id.tile_root, Intent().putExtra("key", sbn.key))
        if (listLook) {
            // A reply arrow on the row (only when this chat can be answered): opens the panel on this chat with the Reply box ready
            val cr = canReply(sbn)
            rv.setViewVisibility(R.id.reply, if (cr) View.VISIBLE else View.GONE)
            rv.setTextColor(R.id.reply, fg)
            rv.setOnClickFillInIntent(R.id.reply, Intent().putExtra("key", sbn.key).putExtra("reply", true))
        }
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 3
    override fun getItemId(position: Int): Long {
        if (!endless() && position >= tiles.size) return ("sc" + shortcuts.getOrNull(position - tiles.size)).hashCode().toLong()
        if (tiles.isEmpty()) return position.toLong()
        return tiles[position % tiles.size].sbn.key.hashCode().toLong()
    }
    override fun hasStableIds(): Boolean = false
}

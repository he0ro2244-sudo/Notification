package com.example.notiftiles

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

/**
 * Move: shows the real widget and lets you press and drag ANY item (clock, date, weather, Where to?, every fast-dial
 * circle, every shortcut circle, title, count, mic, + Note, Clear all, pencil, gear) to any place. There are no rows:
 * each item keeps exactly the place where you let go. The line "Messages start here" can be dragged too.
 *
 * Nothing changes until the first item is moved: at that moment the places of all items are read from the widget as it
 * looks now (so everything stays where it is) and the free layout is switched on.
 */
class MoveActivity : Activity() {

    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private lateinit var holder: FrameLayout
    private lateinit var note: TextView
    private var root: View? = null
    private var widthDp = 250
    private var heightDp = 300
    private val scope: String get() = intent.getStringExtra("scope") ?: Prefs.SCOPE_PENCIL
    private lateinit var tracker: ChangeTracker
    private var undoBar: UndoBar? = null
    private var scrollView: LockScrollView? = null
    private var guide: GuideLayer? = null
    private var optW = 0f // the widget width (dp) the home screen reports; the places are saved for it
    // Moves are kept only on Done. Cancel, Back or leaving any other way puts the widget and its undo list back to these
    private var baseline: String? = null
    private var baselineHist: Pair<String, String>? = null
    private var ended = false // Done or Cancel already happened
    private var liveInfo: TextView? = null

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun dpf(n: Float) = (n * resources.displayMetrics.density).toInt()
    private val density: Float get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tracker = ChangeTracker(this, scope) { undoBar?.refresh() }
        baseline = savedInstanceState?.getString("mv_base") ?: Prefs.fullJson(this)
        baselineHist = savedInstanceState?.getStringArray("mv_hist")?.let { Pair(it[0], it[1]) } ?: Prefs.historyRaw(this, scope)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(32))

        val heading = TextView(this)
        heading.text = "Move items"
        heading.textSize = 20f
        heading.setTypeface(heading.typeface, Typeface.BOLD)
        col.addView(heading)

        val hint = TextView(this)
        hint.text = "Press and drag any item of the widget to any place, then let go. Every item (clock, date, weather, Where to?, each fast-dial circle, each shortcut circle, title, count, mic, + Note, Clear all, pencil, gear) stays exactly where you drop it. Tap an item (without dragging) to change just that item: show or hide, size, colour, emoji, animation. Drag the bar \"Messages start here\" to choose where the message tiles begin. While you drag, a dashed guide line and a dot show when the item is in line with a neighbour (same height, same left or right edge) or with the middle or the sides of the widget, and the item clicks onto the line (Snap to neighbours, in Arrange & resize, must be on for the click). \"Tidy up\" lines up whole rows for you. With Auto-fix on, the widget checks for overlaps after every move and separates them by itself. The Fix layout button at the bottom is always on screen. A hidden item is shown again in Arrange & resize first."
        hint.textSize = 13f
        hint.alpha = 0.7f
        hint.setPadding(0, dp(2), 0, dp(6))
        col.addView(hint)

        note = TextView(this)
        note.textSize = 13f
        note.setPadding(0, dp(6), 0, dp(6))
        note.visibility = View.GONE
        col.addView(note)

        val autoBox = android.widget.CheckBox(this)
        autoBox.text = "Auto-fix after every move (separate overlaps, keep the Messages line below the items)"
        autoBox.isChecked = Prefs.freeAuto(this)
        autoBox.setOnCheckedChangeListener { _, v -> Prefs.setFreeAuto(this, v) }
        col.addView(autoBox)

        // The preview is as wide as the real widget, so a place here is the same place on the home screen
        holder = FrameLayout(this)
        holder.layoutDirection = View.LAYOUT_DIRECTION_LTR
        holder.clipChildren = false
        col.addView(holder, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        val allBtn = Button(this)
        allBtn.text = "ALIGN ALL (one tap: every row starts at the same left)"
        allBtn.isAllCaps = false
        allBtn.setOnClickListener { alignAll(false) }
        col.addView(allBtn, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(16) })

        val alignBtn = Button(this)
        alignBtn.text = "Tidy up: align items in each row"
        alignBtn.isAllCaps = false
        alignBtn.setOnClickListener { tidy(0) }
        col.addView(alignBtn, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(16) })

        val reflowBtn = Button(this)
        reflowBtn.text = "Fix layout: close gaps and line everything up"
        reflowBtn.isAllCaps = false
        reflowBtn.setOnClickListener { reflowAll(false) }
        col.addView(reflowBtn, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(16) })

        val fixBtn = Button(this)
        fixBtn.text = "Tidy up: fix overlapping items (smart)"
        fixBtn.isAllCaps = false
        fixBtn.setOnClickListener { fixOverlaps(false) }
        col.addView(fixBtn, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        val spaceBtn = Button(this)
        spaceBtn.text = "Tidy up: align and space evenly"
        spaceBtn.isAllCaps = false
        spaceBtn.setOnClickListener { tidy(1) }
        col.addView(spaceBtn, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        // Pack closer: items of a row sit next to each other with a small gap you choose (no big empty spaces)
        val gapLabel = TextView(this)
        gapLabel.textSize = 13f
        gapLabel.setPadding(0, dp(12), 0, 0)
        gapLabel.text = "Gap between items when packing: ${Prefs.freeGap(this)} dp"
        col.addView(gapLabel)
        val gapBar = android.widget.SeekBar(this)
        gapBar.max = 40
        gapBar.progress = Prefs.freeGap(this)
        gapBar.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: android.widget.SeekBar, p: Int, fromUser: Boolean) {
                gapLabel.text = "Gap between items when packing: $p dp"
                if (fromUser) Prefs.setFreeGap(this@MoveActivity, p)
            }
            override fun onStartTrackingTouch(s: android.widget.SeekBar) {}
            override fun onStopTrackingTouch(s: android.widget.SeekBar) {}
        })
        col.addView(gapBar)
        val centre = android.widget.CheckBox(this)
        centre.text = "Centre each packed row in the widget"
        centre.isChecked = Prefs.freePackCenter(this)
        centre.setOnCheckedChangeListener { _, v -> Prefs.setFreePackCenter(this, v) }
        col.addView(centre)
        val packBtn = Button(this)
        packBtn.text = "Tidy up: pack items closer"
        packBtn.isAllCaps = false
        packBtn.setOnClickListener { tidy(2) }
        col.addView(packBtn, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })

        // Same undo as in Arrange & resize: every move, tidy-up or change takes back one step at a time (the list of whoever opened Move)
        val ub = UndoBar(this, scope, tracker) { holder.post { render() } }
        undoBar = ub

        val back = Button(this)
        back.text = "Back to the old rows layout"
        back.isAllCaps = false
        back.setOnClickListener {
            Prefs.resetFree(this)
            TilesWidget.rebuildAll(applicationContext)
            render()
        }
        col.addView(back, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        val tilesBtn = Button(this)
        tilesBtn.text = "Message tiles (what shows, text size)…"
        tilesBtn.isAllCaps = false
        tilesBtn.setOnClickListener { PanelEdit.openTiles(this) { TilesWidget.rebuildAll(applicationContext); holder.post { render() } } }
        col.addView(tilesBtn, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        val arr = Button(this)
        arr.text = "Arrange & resize (sizes, colours, show / hide)…"
        arr.isAllCaps = false
        arr.setOnClickListener { startActivity(android.content.Intent(this, ArrangeActivity::class.java).putExtra("scope", scope)) }
        col.addView(arr, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        val done = Button(this)
        done.text = "Done"
        done.setOnClickListener { commitAndClose() }
        col.addView(done, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        val scroll = LockScrollView(this)
        scrollView = scroll
        // No scroll bar on the right: the page still scrolls by touch
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(col)
        // A bar that stays on screen while the page scrolls: Fix layout and Done
        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        // Undo sits at the top, above the preview, always in reach
        ub.view.setPadding(dp(8), dp(6), dp(8), dp(6))
        ub.view.setBackgroundColor(0xF0202020.toInt())
        page.addView(ub.view, LinearLayout.LayoutParams(MATCH, WRAP))
        // Live line: where the dragged item is and whether it lines up with another item or the widget
        val live = TextView(this)
        live.setPadding(dp(10), dp(4), dp(10), dp(4))
        live.textSize = 13f
        live.setTextColor(0xFFDDDDDD.toInt())
        liveInfo = live
        showLive(null)
        page.addView(live, LinearLayout.LayoutParams(MATCH, WRAP))
        page.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setPadding(dp(8), dp(6), dp(8), dp(6))
        bar.setBackgroundColor(0xF0202020.toInt())
        val fixPinned = Button(this)
        fixPinned.text = "Neat all"
        fixPinned.isAllCaps = false
        fixPinned.setOnClickListener { neatAll(false) }
        bar.addView(fixPinned, LinearLayout.LayoutParams(0, WRAP, 1f))
        val savePinned = Button(this)
        savePinned.text = "Save layout"
        savePinned.isAllCaps = false
        savePinned.setOnClickListener { PanelEdit.openLayouts(this) { holder.post { render() } } }
        bar.addView(savePinned, LinearLayout.LayoutParams(0, WRAP, 1f))
        val donePinned = Button(this)
        donePinned.text = "Done"
        donePinned.isAllCaps = false
        donePinned.setOnClickListener { commitAndClose() }
        val cancelPinned = Button(this)
        cancelPinned.text = "Cancel"
        cancelPinned.isAllCaps = false
        cancelPinned.setOnClickListener { discardAndClose() }
        bar.addView(cancelPinned, LinearLayout.LayoutParams(0, WRAP, 1f))
        bar.addView(donePinned, LinearLayout.LayoutParams(0, WRAP, 1f))
        page.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        setContentView(page)
        render()
    }

    /** A page scroll that can be switched off for the length of one drag (the page can then not take the touch from the item). */
    private class LockScrollView(c: android.content.Context) : ScrollView(c) {
        var locked = false
        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = if (locked) false else super.onInterceptTouchEvent(ev)
        override fun onTouchEvent(ev: MotionEvent): Boolean = if (locked) false else super.onTouchEvent(ev)
    }

    private fun lockScroll(on: Boolean) {
        scrollView?.locked = on
    }

    // Whatever happens to a drag, the page can scroll again as soon as the finger is up
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val r = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) lockScroll(false)
        return r
    }

    // Sizes or switches may have changed in Arrange & resize: draw the preview again when coming back
    private var firstResume = true

    override fun onResume() {
        super.onResume()
        tracker.start()
        undoBar?.refresh()
        if (firstResume) { firstResume = false; return }
        render()
    }

    override fun onPause() {
        tracker.stop()
        super.onPause()
    }

    override fun onBackPressed() {
        discardAndClose()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        baseline?.let { out.putString("mv_base", it) }
        baselineHist?.let { out.putStringArray("mv_hist", arrayOf(it.first, it.second)) }
    }

    override fun onDestroy() {
        // Finished some other way than Done: the moves are not kept
        if (isFinishing) discardAndClose()
        super.onDestroy()
    }

    /** Done: the moves made in this screen are kept. */
    private fun commitAndClose() {
        if (ended) return
        ended = true
        tracker.flush()
        TilesWidget.rebuildAll(applicationContext)
        finish()
    }

    /** Cancel, Back or leaving without Done: the widget and its undo list go back to how they were when Move opened. */
    private fun discardAndClose() {
        if (ended) return
        ended = true
        tracker.stop()
        val b = baseline
        val changed = b != null && Prefs.fullJson(this) != b
        if (b != null) Prefs.restoreFullJson(this, b)
        baselineHist?.let { Prefs.setHistoryRaw(this, scope, it) }
        TilesWidget.rebuildAll(applicationContext)
        if (changed) android.widget.Toast.makeText(this, "Changes not kept", android.widget.Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun showLive(s: Snap?) {
        val t = liveInfo ?: return
        if (s == null) {
            t.text = "Drag an item. Nothing is kept until you tap Done."
            return
        }
        val where = "x ${Math.round(s.x)} · y ${Math.round(s.y)} dp"
        t.text = if (s.what.isEmpty()) "$where · not lined up with anything" else "$where · lined up: ${s.what}"
    }

    private fun showNote(text: String) {
        note.text = text
        note.visibility = View.VISIBLE
    }

    /** Draws the real widget (built the same way the home screen gets it) and makes its items draggable. */
    private fun render() {
        holder.removeAllViews()
        guide = null
        root = null
        val mgr = AppWidgetManager.getInstance(this)
        val ids = mgr.getAppWidgetIds(ComponentName(this, TilesWidget::class.java))
        if (ids.isEmpty()) {
            showNote("Add the NotifTiles widget to your home screen first, then come back here.")
            return
        }
        val view: View
        TilesWidget.ignoreHideEmpty = true // draw every part, even those set to "only when there are messages"
        try {
            val o0 = mgr.getAppWidgetOptions(ids[0]).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val sw = (resources.displayMetrics.widthPixels / density).toInt() - 32
            TilesWidget.moveWidthDp = (if (o0 > 0) o0 else 320).coerceIn(120, sw.coerceAtLeast(120)).toFloat()
        } catch (e: Throwable) { TilesWidget.moveWidthDp = 0f }
        try {
            view = TilesWidget.build(applicationContext, ids[0]).apply(this, holder)
        } catch (e: Throwable) {
            TilesWidget.ignoreHideEmpty = false
            TilesWidget.moveWidthDp = 0f
            android.util.Log.e("NotifTilesMove", "Could not draw the widget preview", e)
            showNote("The widget could not be drawn here: $e")
            return
        }
        TilesWidget.ignoreHideEmpty = false
        TilesWidget.moveWidthDp = 0f
        val opt = mgr.getAppWidgetOptions(ids[0])
        val screenW = (resources.displayMetrics.widthPixels / density).toInt() - 32
        val wOpt = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        optW = wOpt.toFloat()
        widthDp = (if (wOpt > 0) wOpt else 320).coerceIn(120, screenW.coerceAtLeast(120))
        val hMax = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        val hMin = opt.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        heightDp = (if (hMax > 0) hMax else hMin).coerceAtLeast(260)
        root = view
        holder.addView(view, FrameLayout.LayoutParams(dp(widthDp), dp(heightDp)))
        note.visibility = View.GONE
        // Each step is separate, so a problem in one never hides the widget itself
        try {
            clearClicks(view)
            view.findViewById<View>(R.id.grid)?.visibility = View.INVISIBLE
        } catch (e: Throwable) {
            android.util.Log.e("NotifTilesMove", "Preview setup failed", e)
        }
        // Wait until the widget has been measured: the places are read from it
        holder.post {
            try {
                setupDrag(view)
            } catch (e: Throwable) {
                android.util.Log.e("NotifTilesMove", "Could not make the items draggable", e)
            }
            // The real height of every item: the widget starts the messages right under the last one that is on show
            try {
                // Only items that can really be seen: an invisible one (the Inbox title when it is switched off) keeps its room
                // but is not something the messages must stay below
                val hs = HashMap<String, Float>()
                for ((k, sz) in sizes()) {
                    val id = TilesWidget.FREE_VIEW[k] ?: continue
                    val v = view.findViewById<View>(id) ?: continue
                    if (v.visibility == View.VISIBLE && v.alpha > 0.05f) hs[k] = sz.second
                }
                if (hs.isNotEmpty()) Prefs.setFreeHeights(this, hs)
                if (!reportSaved) { reportSaved = true; saveReport(view) }
            } catch (e: Throwable) {
                android.util.Log.e("NotifTilesMove", "Could not save the item heights", e)
            }
            if (intent.getIntExtra("tidy_mode", -1) >= 0 && !fixAllDone) {
                // Asked by the helper: the same as the Tidy up buttons (0 align, 1 align and space evenly, 2 pack closer)
                fixAllDone = true
                Prefs.setTidyPending(this, false)
                val mode = intent.getIntExtra("tidy_mode", 0)
                val only = intent.getStringArrayExtra("tidy_keys")?.toSet()
                holder.postDelayed({
                    if (mode == 3) {
                        // The helper made icons the same size: separate what now overlaps, line the rows up on one line and space them evenly
                        Prefs.saveFreePrev(this) // one Undo takes back all three
                        fixOverlaps(true, true)
                        tidy(1, false, only)
                    } else tidy(mode)
                    closeIfAuto()
                }, 500)
            } else if (intent.getBooleanExtra("neat_all", false) && !fixAllDone) {
                fixAllDone = true
                Prefs.setTidyPending(this, false)
                holder.postDelayed({ neatAll(true) }, 500)
            } else if (intent.getBooleanExtra("fix_all", false) && !fixAllDone) {
                fixAllDone = true
                Prefs.setTidyPending(this, false)
                holder.postDelayed({ alignAll(true) }, 500)
            } else if (Prefs.tidyPending(this) && Prefs.freeOn(this)) {
                Prefs.setTidyPending(this, false)
                holder.postDelayed({ fixOverlaps(true) }, 500)
            } else {
                closeIfAuto()
            }
        }
    }

    private var reportSaved = false

    /** Writes Downloads/notiftiles_move_report.txt: every item, whether it is visible, its size and place. For finding why an item is missing in Move. */
    private fun saveReport(view: View) {
        try {
            val sb = StringBuilder()
            sb.append("NotifTiles Move report\n")
            sb.append("messagesAuto=").append(Prefs.messagesAuto(this)).append(" gridTop=").append(Prefs.freeGridTop(this))
                .append(" gap=").append(Prefs.freeGridGap(this)).append(" moveGridTop=").append(TilesWidget.moveGridTop(this)).append("\n")
            sb.append("feedItems=").append(try { Feed.items(this).size } catch (e: Throwable) { -1 }).append("\n")
            for (n in 1..4) sb.append("shape").append(n).append(" on=").append(Prefs.shapeOn(this, n)).append(" parts=").append(Prefs.shapeParts(this, n)).append("\n")
            val pos = Prefs.freePos(this)
            val hs = Prefs.freeHeights(this)
            for ((k, id) in TilesWidget.FREE_VIEW) {
                val v = view.findViewById<View>(id)
                val vis = if (v == null) "missing" else when (v.visibility) { View.VISIBLE -> "VISIBLE"; View.INVISIBLE -> "INVISIBLE"; else -> "GONE" }
                val p = pos[k]
                sb.append(k).append(": ").append(vis)
                if (v != null) sb.append(" size=").append(Math.round(v.width / density)).append("x").append(Math.round(v.height / density))
                sb.append(" saved=").append(if (p == null) "none" else "x" + Math.round(p.x) + " y" + Math.round(p.y))
                sb.append(" savedH=").append(hs[k]).append("\n")
            }
            val resolver = contentResolver
            val files = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
            resolver.delete(files, android.provider.MediaStore.Downloads.DISPLAY_NAME + " = ?", arrayOf("notiftiles_move_report.txt"))
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "notiftiles_move_report.txt")
                put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(files, values) ?: return
            resolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray()) }
            resolver.update(uri, android.content.ContentValues().apply { put(android.provider.MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            android.util.Log.e("NotifTilesMove", "Could not save the Move report", e)
        }
    }

    private class DragItem(val view: View, val key: String, val handler: View.OnTouchListener)
    private val drags = ArrayList<DragItem>()

    private fun setupDrag(view: View) {
        drags.clear()
        for ((key, id) in TilesWidget.FREE_VIEW) {
            try {
                val item = view.findViewById<View>(id) ?: continue
                if (item.visibility == View.VISIBLE && item.width > 0) attachDrag(item, key)
            } catch (e: Throwable) {
                android.util.Log.e("NotifTilesMove", "Could not make $key draggable", e)
            }
        }
        // The refresh icon: before it has been moved it is the one in the message area; after, its own item (done in the loop above)
        try {
            if (!Prefs.freeOn(this) || Prefs.freePos(this)["refresh"] == null) {
                val rf = view.findViewById<View>(R.id.wrefresh)
                if (rf != null && rf.isShown && rf.width > 0) attachDrag(rf, "refresh")
            }
        } catch (e: Throwable) {
            android.util.Log.e("NotifTilesMove", "Could not make the refresh icon draggable", e)
        }
        // The Updated line: same idea as the refresh icon
        try {
            if (!Prefs.freeOn(this) || Prefs.freePos(this)["updated"] == null) {
                val uf = view.findViewById<View>(R.id.wupdated)
                if (uf != null && uf.isShown && uf.width > 0) attachDrag(uf, "updated")
            }
        } catch (e: Throwable) {
            android.util.Log.e("NotifTilesMove", "Could not make the Updated line draggable", e)
        }
        try {
            val cv = view.findViewById<View>(R.id.count)
            val inShape = (1..4).filter { "w_count" in Prefs.shapeParts(this, it) }
            val vis = if (cv == null) "missing" else when (cv.visibility) { View.VISIBLE -> "VISIBLE"; View.INVISIBLE -> "INVISIBLE"; else -> "GONE" }
            val cd = cv == null || cv.visibility != View.VISIBLE || cv.width <= 0 || cv.x + cv.width > holder.width + 1
            if (cd || inShape.isNotEmpty()) {
                val msg = "COUNT CHECK (send a screenshot of this)\n" +
                    "loose count view: " + vis + (if (cv != null) " size=" + Math.round(cv.width / density) + "x" + Math.round(cv.height / density) + " x=" + Math.round(cv.x / density) else "") + "\n" +
                    "count inside merged shape: " + (if (inShape.isEmpty()) "no" else inShape.joinToString(",")) + "\n" +
                    "shown in settings: " + Prefs.showItem(this, "w_count") + "   saved place: " + (Prefs.freePos(this)["count"]?.let { "x" + Math.round(it.x) + " y" + Math.round(it.y) } ?: "none") + "\n" +
                    "preview width " + Math.round(holder.width / density) + "dp"
                showNote(msg)
                android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_LONG).show()
            }
        } catch (e: Throwable) { }
        guide = GuideLayer(this).also { holder.addView(it, FrameLayout.LayoutParams(MATCH, MATCH)) }
        addTouchLayer()
        addGridBar()
    }

    /**
     * One transparent layer over the whole preview takes the touch first. Where a finger lands on an item (the smallest
     * item under it, so an icon inside a shape is found before the shape) that item is dragged and the page scroll is
     * off until the finger is up. Where it lands on empty space the layer lets go and the page scrolls as usual.
     */
    private fun addTouchLayer() {
        val layer = View(this)
        var active: DragItem? = null
        layer.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                lockScroll(false)
                active = null
                var bestArea = Long.MAX_VALUE
                val loc = IntArray(2)
                for (d in drags) {
                    val v = d.view
                    if (!v.isShown || v.width <= 0 || v.height <= 0) continue
                    v.getLocationOnScreen(loc)
                    if (ev.rawX >= loc[0] && ev.rawX <= loc[0] + v.width && ev.rawY >= loc[1] && ev.rawY <= loc[1] + v.height) {
                        val area = v.width.toLong() * v.height
                        if (area < bestArea) { bestArea = area; active = d }
                    }
                }
                if (active == null) return@setOnTouchListener false
                lockScroll(true)
                layer.parent?.requestDisallowInterceptTouchEvent(true)
            }
            val a = active ?: return@setOnTouchListener false
            a.handler.onTouch(a.view, ev)
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) active = null
            true
        }
        holder.addView(layer, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** The preview only shows the layout: taps must not open the app or the panel. */
    private fun clearClicks(v: View) {
        v.setOnClickListener(null)
        v.isClickable = false
        v.isLongClickable = false
        if (v is ViewGroup) for (i in 0 until v.childCount) clearClicks(v.getChildAt(i))
    }

    // ---- Places ----

    private fun rootLoc(): IntArray {
        val loc = IntArray(2)
        root?.getLocationOnScreen(loc)
        return loc
    }

    /** The place of a view now, in dp from the top-left corner of the widget. */
    private fun placeOf(v: View, rl: IntArray): Pair<Float, Float> {
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        return Pair((loc[0] - rl[0]) / density, (loc[1] - rl[1]) / density)
    }

    /** The places of every item on show, as the widget looks now (used the first time an item is moved). */
    private fun measureAll(): MutableMap<String, Prefs.FreePos> {
        val out = LinkedHashMap<String, Prefs.FreePos>()
        val r = root ?: return out
        val rl = rootLoc()
        for ((key, id) in TilesWidget.FREE_VIEW) {
            val v = r.findViewById<View>(id) ?: continue
            if (v.visibility == View.GONE || v.width <= 0) continue
            val p = placeOf(v, rl)
            out[key] = Prefs.FreePos(p.first, p.second, if (key == "maps") v.width / density else 0f)
        }
        return out
    }

    /** Where the message tiles start now, in dp from the top of the widget. */
    private fun measureGridTop(): Float {
        val r = root ?: return Prefs.freeGridTop(this)
        val g = r.findViewById<View>(R.id.gridwrap) ?: return Prefs.freeGridTop(this)
        return placeOf(g, rootLoc()).second
    }

    /** Width and height in dp of every item on show, read from the preview. */
    private fun sizes(): Map<String, Pair<Float, Float>> {
        val out = HashMap<String, Pair<Float, Float>>()
        val r = root ?: return out
        for ((key, id) in TilesWidget.FREE_VIEW) {
            val v = r.findViewById<View>(id) ?: continue
            if (v.visibility == View.GONE || v.width <= 0) continue
            out[key] = Pair(v.width / density, v.height / density)
        }
        return out
    }

    /**
     * Lines items up. Items whose middles are within about 14dp of each other form a row and are put on one line;
     * with [space] the items of a row (3 or more) also get equal gaps between the first and the last.
     */
    private fun tidy(mode: Int, savePrev: Boolean = true, only: Set<String>? = null, leftX: Float? = null) {
        val space = mode == 1
        if (!Prefs.freeOn(this)) {
            showNote("Move an item first, then Tidy up lines the items up.")
            return
        }
        val sz = sizes()
        val places = currentPlaces()
        if (savePrev) Prefs.saveFreePrev(this)
        // Rows are lined up on the middle of the visible shape (the circle of a shortcut, not the circle plus its name),
        // so a shortcut circle, an emoji and a text button sit at the same height
        fun mid(k: String): Float = places.getValue(k).y + anchorOf(k, sz.getValue(k).second)
        val keys = places.keys.filter { it in sz && it != "refresh" && it != "updated" }.sortedBy { mid(it) }
        val rows = ArrayList<MutableList<String>>()
        for (k in keys) {
            val c = mid(k)
            val row = rows.lastOrNull()
            if (row != null) {
                val mean = row.map { mid(it) }.average().toFloat()
                if (kotlin.math.abs(c - mean) <= 14f) { row.add(k); continue }
            }
            rows.add(mutableListOf(k))
        }
        for (row in rows) {
            if (row.size < 2) continue
            if (only != null && row.none { it in only }) continue // only the rows that hold the items the helper just resized
            val line = row.map { mid(it) }.average().toFloat()
            for (k in row) {
                val p = places.getValue(k)
                places[k] = Prefs.FreePos(p.x, (line - anchorOf(k, sz.getValue(k).second)).coerceAtLeast(0f), p.w)
            }
            if (mode == 2) {
                // Pack: the items of the row sit side by side with the chosen gap, from the first item's place or centred
                val gap = Prefs.freeGap(this).toFloat()
                val byX = row.sortedBy { places.getValue(it).x }
                val total = byX.sumOf { sz.getValue(it).first.toDouble() }.toFloat() + gap * (byX.size - 1)
                val full = if (optW > 0f) optW else widthDp.toFloat()
                var x = if (leftX != null) leftX else if (Prefs.freePackCenter(this)) ((full - total) / 2f).coerceAtLeast(0f) else places.getValue(byX.first()).x
                for (k in byX) {
                    val p = places.getValue(k)
                    places[k] = Prefs.FreePos(x, p.y, p.w)
                    x += sz.getValue(k).first + gap
                }
            }
            if (space && row.size >= 3) {
                val byX = row.sortedBy { places.getValue(it).x }
                val first = places.getValue(byX.first()).x
                val last = byX.last()
                val end = places.getValue(last).x + sz.getValue(last).first
                val total = byX.sumOf { sz.getValue(it).first.toDouble() }.toFloat()
                val gap = (end - first - total) / (byX.size - 1)
                if (gap >= 0f) {
                    var x = first
                    for (k in byX) {
                        val p = places.getValue(k)
                        places[k] = Prefs.FreePos(x, p.y, p.w)
                        x += sz.getValue(k).first + gap
                    }
                }
            }
        }
        Prefs.setFreePos(this, places)
        Prefs.setFreeRefW(this, optW)
        TilesWidget.rebuildAll(applicationContext)
        holder.post { render() }
    }

    /**
     * The height (dp) from the top of an item to the middle of its visible shape. Circles and hexagons carry a name under
     * them, so their middle is higher than the middle of the whole item; rows are lined up on this line so a circle and a
     * text button sit at the same height.
     */
    private fun anchorOf(key: String, h: Float): Float {
        val labelId = when (key) {
            "q0" -> R.id.qn0; "q1" -> R.id.qn1; "q2" -> R.id.qn2; "q3" -> R.id.qn3; "q4" -> R.id.qn4
            "d0" -> R.id.dn0; "d1" -> R.id.dn1; "d2" -> R.id.dn2; "d3" -> R.id.dn3; "d4" -> R.id.dn4
            else -> 0
        }
        if (labelId == 0) return h / 2f
        val lv = root?.findViewById<View>(labelId)
        if (lv == null || lv.visibility == View.GONE || lv.height <= 0) return h / 2f
        val shapeH = h - lv.height / density
        return if (shapeH > 8f) shapeH / 2f else h / 2f
    }

    // Opened by itself after something was switched on: close again once the overlaps are fixed
    private fun closeIfAuto() {
        if (intent.getBooleanExtra("auto_tidy", false)) holder.postDelayed({ if (!isFinishing) finish() }, 900)
    }

    private var fixAllDone = false

    /**
     * v1.1.217: ONE button that makes the whole widget neat, the way it looked before an item was moved and pushed down:
     *  1. every merged shape's items go back to the same size, no shifts, the same gap (6 dp) and sit side by side on one middle line;
     *  2. every row starts at the same left edge, equal gaps between items, equal gaps between rows, items lined up on the middle of their shape;
     *  3. a merged shape that sits alone on a row joins the shortcut circles' row when it fits (so mic, note, ... follow the shortcuts, not drop below).
     * The widget as it was is saved first as the layout "Before neat" (Save layout > Before neat brings it back); Undo works too.
     */
    private fun neatAll(auto: Boolean) {
        if (!Prefs.freeOn(this)) {
            // normal rows layout: the pencil's version of the same thing
            PanelEdit.alignAllRows(this) { holder.post { render() } }
            return
        }
        Prefs.savePreset(this, "Before neat")
        Prefs.saveFreePrev(this)
        for (n in 1..4) {
            if (!Prefs.shapeOn(this, n)) continue
            val wasAbs = Prefs.shapeAbs(this, n)
            for (k in Prefs.shapeParts(this, n)) {
                Prefs.setItemOff(this, k, 0, 0)
                Prefs.clearItemPos(this, k)
                PanelEdit.scaleKeyOf(k)?.let { sc ->
                    Prefs.setItemScale(this, sc, 100); Prefs.setItemW(this, sc, 100); Prefs.setItemH(this, sc, 100)
                }
            }
            Prefs.setShapeTidyGap(this, n, 6)
            for (side in listOf("t", "b", "l", "r")) Prefs.setShapeMargin(this, n, side, 0)
            if (wasAbs) { Prefs.setShapeAbs(this, n, false); Prefs.setShapeHoriz(this, n, true) }
            if (n >= 2) { Prefs.setShapeCentre(this, n, false); Prefs.setShapeRight(this, n, false) }
        }
        TilesWidget.rebuildAll(applicationContext)
        render()
        // the new sizes are known after the preview has been laid out
        holder.postDelayed({ neatRows(auto) }, 450)
    }

    private fun neatRows(auto: Boolean) {
        try {
            val sz = sizes()
            val places = currentPlaces()
            val keys = places.keys.filter { it in sz && it != "refresh" && it != "updated" }
            if (keys.isEmpty()) { closeIfAuto(); return }
            val full = if (optW > 0f) optW else widthDp.toFloat()
            val gap = Prefs.freeGap(this).toFloat().coerceAtLeast(6f)
            val vgap = (gap / 2f).coerceIn(4f, 10f)
            val shapeKeys = setOf("merge2", "merge3", "merge4")
            // v1.1.218: a merged shape is lined up on the middle of the icons INSIDE it (the tallest one), not on the middle of its box,
            // so mic, note, key ... sit on the same horizontal line as the shortcut circles next to them
            fun shapeMid(k: String): Float? {
                if (k != "merge" && k !in shapeKeys) return null
                val id = TilesWidget.FREE_VIEW[k] ?: return null
                val g = root?.findViewById<View>(id) as? ViewGroup ?: return null
                var best: View? = null
                for (i in 0 until g.childCount) {
                    val c = g.getChildAt(i)
                    if (c.visibility == View.GONE || c.height <= 0) continue
                    if (best == null || c.height > best.height) best = c
                }
                return best?.let { (it.top + it.height / 2f) / density }
            }
            fun anc(k: String) = shapeMid(k) ?: anchorOf(k, sz.getValue(k).second)
            fun cy(k: String) = places.getValue(k).y + anc(k)
            val left = keys.minOf { places.getValue(it).x }.coerceIn(0f, 16f)
            // rows: items whose middle lines are within 14 dp of each other
            val rows = ArrayList<MutableList<String>>()
            for (k in keys.sortedBy { cy(it) }) {
                val r = rows.lastOrNull()
                if (r != null && Math.abs(cy(k) - r.map { cy(it) }.average().toFloat()) <= 14f) r.add(k) else rows.add(mutableListOf(k))
            }
            // a merged shape alone on its row joins the row of the shortcut circles when everything fits on one line
            val qRow = rows.firstOrNull { r -> r.any { it.startsWith("q") } }
            if (qRow != null) {
                for (r in ArrayList(rows)) {
                    if (r === qRow || r.isEmpty() || !r.all { it in shapeKeys }) continue
                    val all = qRow + r
                    val need = all.sumOf { sz.getValue(it).first.toDouble() }.toFloat() + 4f * (all.size - 1)
                    if (left + need <= full) { qRow.addAll(r); rows.remove(r) }
                }
            }
            val out = LinkedHashMap(places)
            var y = keys.minOf { places.getValue(it).y }
            for (r in rows) {
                // inside a row: left to right as they are now; shapes that joined the shortcut row come after its circles
                val line = if (r === qRow) r.filter { it !in shapeKeys }.sortedBy { places.getValue(it).x } + r.filter { it in shapeKeys }.sortedBy { places.getValue(it).x }
                           else r.sortedBy { places.getValue(it).x }
                val total = line.sumOf { sz.getValue(it).first.toDouble() }.toFloat()
                // the same gap everywhere; when a line is too long the gap shrinks to 4 dp at the least
                val g = if (line.size > 1 && left + total + gap * (line.size - 1) > full) ((full - left - total) / (line.size - 1)).coerceIn(4f, gap) else gap
                val above = line.maxOf { anc(it) }
                val below = line.maxOf { sz.getValue(it).second - anc(it) }
                var px = left
                for (k in line) {
                    val p = places.getValue(k)
                    out[k] = Prefs.FreePos(px, y + above - anc(k), p.w)
                    px += sz.getValue(k).first + g
                }
                y += above + below + vgap
            }
            Prefs.saveFreePrev(this)
            Prefs.setFreePos(this, out)
            Prefs.setFreeRefW(this, optW)
            Prefs.setFreeGridTop(this, y + 4f)
            Prefs.setRefreshTop(this, true)
            TilesWidget.rebuildAll(applicationContext)
            holder.post {
                render()
                showNote("Neat: same sizes, same left edge, equal gaps. The widget as it was is saved as the layout \"Before neat\".")
                closeIfAuto()
            }
        } catch (e: Throwable) {
            android.util.Log.e("NotifTilesMove", "neatRows", e)
            showNote("Could not make it neat: " + (e.message ?: e.javaClass.simpleName))
            closeIfAuto()
        }
    }

    /**
     * ONE button for everything: separates overlapping items, puts each top row (clock, weather, date, Where to?,
     * fast dial) on one line starting at the SAME LEFT edge, then lays out everything below it (shortcuts, buttons,
     * Inbox row) from that same left with the same gap and closes the empty spaces. One Undo takes back all of it.
     */
    private fun alignAll(auto: Boolean) {
        if (!Prefs.freeOn(this)) {
            android.widget.Toast.makeText(this, "The widget is in the normal rows layout: it is already lined up. Use Move first.", android.widget.Toast.LENGTH_LONG).show()
            closeIfAuto()
            return
        }
        Prefs.saveFreePrev(this) // one Undo for all steps
        try { fixOverlaps(true, true) } catch (e: Throwable) { android.util.Log.e("NotifTilesMove", "alignAll overlaps", e) }
        // One common left edge: every row starts at the same left, the items follow side by side with the same gap
        val left = try {
            val sz = sizes()
            currentPlaces().filter { it.key in sz && it.key != "refresh" }.values.minOfOrNull { it.x }?.coerceIn(0f, 16f) ?: 0f
        } catch (e: Throwable) { 0f }
        try { tidy(2, false, null, left) } catch (e: Throwable) { android.util.Log.e("NotifTilesMove", "alignAll rows", e) }
        reflowAll(auto, false, left)
    }

    /**
     * One-tap "Fix layout": everything below the clock / fast-dial rows (shortcut circles, title, count, mic, + Note,
     * Clear all, pencil, gear) is laid out again in reading order, side by side with a small gap, a new line when a row is full.
     * Gaps left by deleted items close, and the line "Messages start here" moves up or down to sit just under them.
     */
    private fun reflowAll(auto: Boolean, savePrev: Boolean = true, leftOverride: Float? = null) {
        if (!Prefs.freeOn(this)) {
            android.widget.Toast.makeText(this, "The widget is in the normal rows layout: nothing to fix. Use Move first.", android.widget.Toast.LENGTH_LONG).show()
            closeIfAuto()
            return
        }
        val sz = sizes()
        val places = currentPlaces()
        val topKeys = setOf("clock", "weather", "date", "merge", "maps", "music", "d0", "d1", "d2", "d3", "d4")
        val group = places.keys.filter { it in sz && it !in topKeys && it != "refresh" && it != "updated" }
        if (group.isEmpty()) {
            closeIfAuto()
            return
        }
        val full = if (optW > 0f) optW else widthDp.toFloat()
        val gap = Prefs.freeGap(this).toFloat().coerceAtLeast(6f)
        val vgap = (gap / 2f).coerceIn(4f, 10f) // the same space between every two rows
        fun cy(k: String) = places.getValue(k).y + sz.getValue(k).second / 2f
        // Order: shortcut circles (left to right), then + Note, mic, pencil, gear; Inbox, Clear all and the count always go last,
        // on their own line just above the messages.
        val bottomKeys = listOf("title", "clear", "count").filter { it in group }
        val buttonKeys = listOf("note", "mic", "edit", "gear").filter { it in group }
        val circles = group.filter { it.startsWith("q") }.sortedBy { places.getValue(it).x }
        val rest = group.filter { it !in bottomKeys && it !in buttonKeys && it !in circles }
        val main = circles + buttonKeys + rest
        val topBottom = places.keys.filter { it in sz && it in topKeys && it != "merge" }.maxOfOrNull { places.getValue(it).y + sz.getValue(it).second } ?: 0f
        val left = leftOverride ?: group.minOf { places.getValue(it).x }.coerceIn(0f, 16f)
        var y = maxOf(group.minOf { places.getValue(it).y }, topBottom + 4f)
        val out = LinkedHashMap(places)
        var bottom = y
        fun flow(order: List<String>) {
            var i = 0
            while (i < order.size) {
                val line = ArrayList<String>()
                var x = left
                while (i < order.size) {
                    val w = sz.getValue(order[i]).first
                    if (line.isNotEmpty() && x + w > full) break
                    line.add(order[i])
                    x += w + gap
                    i++
                }
                // Line the row up on the middle of each visible shape (not on the whole item with its name)
                val anc = HashMap<String, Float>()
                for (k in line) anc[k] = anchorOf(k, sz.getValue(k).second)
                val above = line.maxOf { anc.getValue(it) }
                val below = line.maxOf { sz.getValue(it).second - anc.getValue(it) }
                var px = left
                for (k in line) {
                    val (w, _) = sz.getValue(k)
                    val p = places.getValue(k)
                    out[k] = Prefs.FreePos(px, y + above - anc.getValue(k), p.w)
                    px += w + gap
                }
                y += above + below + vgap
                bottom = y
            }
        }
        flow(main)
        flow(bottomKeys)
        if (savePrev) Prefs.saveFreePrev(this)
        Prefs.setFreePos(this, out)
        Prefs.setFreeRefW(this, optW)
        Prefs.setFreeGridTop(this, bottom + 4f)
        Prefs.setRefreshTop(this, true) // the refresh icon sits right under the items, not in the middle
        TilesWidget.rebuildAll(applicationContext)
        holder.post {
            render()
            showNote("Layout fixed: gaps closed and items lined up. Undo is below if you do not like it.")
            closeIfAuto()
        }
    }

    private class Box(val key: String, var x: Float, var y: Float, val w: Float, val h: Float)

    /**
     * Smart fix after something was added or switched on again: items that sit on top of each other are separated.
     * The item that comes later (further down, then further right) is the one that moves. In order:
     *  1. it goes to a free gap on its own row, the one closest to where it was (the end of the row counts too);
     *  2. else the items of that row are packed side by side in their order, the moved item last, if they all fit;
     *  3. else it goes to the right of what it overlaps, or to the next line.
     */
    private fun fixOverlaps(auto: Boolean, quiet: Boolean = false, redrawAlways: Boolean = false, movedKey: String? = null) {
        if (!Prefs.freeOn(this)) {
            if (!auto) showNote("Move an item first, then Tidy up can fix overlaps.")
            return
        }
        val sz = sizes()
        val places = currentPlaces()
        val keys = places.keys.filter { it in sz && it != "merge" && it != "refresh" && it != "updated" }
            .sortedWith(compareBy({ places.getValue(it).y }, { places.getValue(it).x }))
            // The item the finger just dropped is handled last: it is the one that gives way, everything else stays put
            .let { l -> if (movedKey != null && movedKey in l) l.filter { it != movedKey } + movedKey else l }
        val full = if (optW > 0f) optW else widthDp.toFloat()
        val m = 4f // smallest space kept between two items
        val placed = ArrayList<Box>()
        val moved = LinkedHashSet<String>()
        fun hits(x: Float, y: Float, w: Float, h: Float, o: Box) =
            x < o.x + o.w - 2f && x + w > o.x + 2f && y < o.y + o.h - 2f && y + h > o.y + 2f
        fun vOverlap(y: Float, h: Float, o: Box) = minOf(y + h, o.y + o.h) - maxOf(y, o.y)

        for (k in keys) {
            val p = places.getValue(k)
            val (w, h) = sz.getValue(k)
            // The item the finger just dropped stays exactly where it was dropped: it never jumps. (Overlaps are fixed by moving the others only when asked: Tidy up.)
            if (k == movedKey) {
                placed.add(Box(k, p.x, p.y, w, h))
                continue
            }
            if (placed.none { hits(p.x, p.y, w, h, it) }) {
                placed.add(Box(k, p.x, p.y, w, h))
                continue
            }
            val mnx = minXFor(k)
            // 1. a free gap on its own row
            val row = placed.filter { vOverlap(p.y, h, it) > 4f }.sortedBy { it.x }
            var bestX = Float.NaN
            var bestD = Float.MAX_VALUE
            var edge = mnx
            val gaps = ArrayList<Pair<Float, Float>>()
            for (o in row) {
                gaps.add(Pair(edge, o.x - m))
                edge = o.x + o.w + m
            }
            gaps.add(Pair(edge, full))
            for ((a, b) in gaps) {
                if (b - a < w) continue
                val x = p.x.coerceIn(a, b - w)
                val d = kotlin.math.abs(x - p.x)
                if (d < bestD) { bestD = d; bestX = x }
            }
            if (!bestX.isNaN() && placed.none { hits(bestX, p.y, w, h, it) }) {
                placed.add(Box(k, bestX, p.y, w, h))
                moved.add(k)
                continue
            }
            // 2. pack the row: the items already there keep their order, this one goes last
            val cluster = placed.filter { vOverlap(p.y, h, it) >= 0.3f * minOf(h, it.h) }.sortedBy { it.x }
            val total = cluster.sumOf { it.w.toDouble() }.toFloat() + w + m * cluster.size
            if (k != movedKey && cluster.isNotEmpty() && total <= full) { // the dropped item never makes the others slide
                var x = cluster.first().x
                if (x + total > full) x = (full - total).coerceAtLeast(0f)
                val snapshot = cluster.map { Pair(it.x, it.y) }
                for (o in cluster) {
                    o.x = x
                    x += o.w + m
                }
                val inRow = cluster.map { c -> c.key }
                val ok = placed.none { o -> o.key !in inRow && hits(x, p.y, w, h, o) }
                if (ok) {
                    for ((i, o) in cluster.withIndex()) if (o.x != snapshot[i].first) moved.add(o.key)
                    placed.add(Box(k, x, p.y, w, h))
                    moved.add(k)
                    continue
                }
                for ((i, o) in cluster.withIndex()) o.x = snapshot[i].first // did not work out: put them back
            }
            // 3. the row is full: a new line just under it. Wrapped items line up there from the left, in order.
            val band = placed.filter { vOverlap(p.y, h, it) > 4f }
            var y = (band.maxOfOrNull { it.y + it.h } ?: (p.y + h)) + m
            var nx = Float.NaN
            var guard = 0
            while (guard++ < 40 && nx.isNaN()) {
                val cy = y
                val line = placed.filter { vOverlap(cy, h, it) > 4f }.sortedBy { it.x }
                var edge = mnx
                val free = ArrayList<Pair<Float, Float>>()
                for (o in line) {
                    free.add(Pair(edge, o.x - m))
                    edge = o.x + o.w + m
                }
                free.add(Pair(edge, full))
                val spot = free.firstOrNull { it.second - it.first >= w }
                if (spot != null) nx = spot.first else if (line.isEmpty()) nx = mnx else y = line.maxOf { it.y + it.h } + m
            }
            if (nx.isNaN()) nx = p.x
            placed.add(Box(k, nx, y, w, h))
            moved.add(k)
        }
        val out = LinkedHashMap(places)
        var count = 0
        for (b in placed) {
            val p = places.getValue(b.key)
            if (b.x != p.x || b.y != p.y) {
                out[b.key] = Prefs.FreePos(b.x, b.y, p.w)
                count++
            }
        }
        if (count == 0) {
            if (redrawAlways) {
                TilesWidget.rebuildAll(applicationContext)
                holder.post { render() }
            }
            if (!auto) showNote("Nothing overlaps.")
            if (!quiet) closeIfAuto()
            return
        }
        if (!quiet) Prefs.saveFreePrev(this) // after a move the step saved by the move is kept, so one Undo takes back both
        Prefs.setFreePos(this, out)
        Prefs.setFreeRefW(this, optW)
        // Items that wrapped to a new line must not end up on top of the messages: they start lower then
        val lowest = placed.maxOfOrNull { it.y + it.h } ?: 0f
        if (lowest + 8f > Prefs.freeGridTop(this)) Prefs.setFreeGridTop(this, lowest + 8f)
        TilesWidget.rebuildAll(applicationContext)
        holder.post {
            render()
            showNote(if (quiet) "Auto-fix: moved $count item(s) so nothing overlaps. Undo is below if you do not like it." else "Moved $count item(s) so nothing overlaps. Undo is below if you do not like it.")
            if (!quiet) closeIfAuto()
        }
    }

    // ---- Dragging ----

    private fun attachDrag(item: View, key: String) {
        val slop = dp(8).toFloat()
        var downX = 0f
        var downY = 0f
        var moving = false
        var p0x = 0f
        var p0y = 0f
        var livePlaces: Map<String, Prefs.FreePos> = emptyMap()
        var liveSizes: Map<String, Pair<Float, Float>> = emptyMap()
        val handler = View.OnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    moving = false
                    lockScroll(true)
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    if (!moving && (abs(dx) > slop || abs(dy) > slop)) {
                        moving = true
                        v.elevation = dp(6).toFloat()
                        v.alpha = 0.85f
                        // The start place and the neighbours are read once, before the item has moved
                        try {
                            val st = placeOf(v, rootLoc())
                            p0x = st.first
                            p0y = st.second
                            livePlaces = currentPlaces()
                            liveSizes = sizes()
                        } catch (e: Throwable) {
                            android.util.Log.e("NotifTilesMove", "Guides could not start", e)
                            livePlaces = emptyMap()
                        }
                    }
                    if (moving) {
                        if (livePlaces.isEmpty()) {
                            v.translationX = dx
                            v.translationY = dy
                        } else {
                            // Live: the item clicks onto the guide while the finger is still down
                            val mw = v.width / density
                            val mh = v.height / density
                            val sn = snapCalc(key, mw, mh, p0x + dx / density, p0y + dy / density, livePlaces, liveSizes)
                            v.translationX = (sn.x - p0x) * density
                            v.translationY = (sn.y - p0y) * density
                            guide?.show(sn, mw, mh)
                            showLive(sn)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val didMove = moving
                    moving = false
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    v.elevation = 0f
                    v.alpha = 1f
                    guide?.clear()
                    showLive(null)
                    if (didMove && ev.actionMasked == MotionEvent.ACTION_UP) {
                        // The item stays where it was let go until the preview is redrawn: it no longer jumps back and forth
                        drop(v, key, dx / density, dy / density)
                    } else {
                        v.translationX = 0f
                        v.translationY = 0f
                        // a plain tap (no drag): edit this item
                        if (ev.actionMasked == MotionEvent.ACTION_UP && abs(dx) < slop && abs(dy) < slop) {
                            PanelEdit.openWidget(this@MoveActivity, key, { holder.post { render() } }) {
                                TilesWidget.rebuildAll(applicationContext)
                                holder.post { render() }
                            }
                        }
                    }
                    true
                }
                else -> true
            }
        }
        item.setOnTouchListener(handler)
        drags.add(DragItem(item, key, handler))
    }

    /** The places of every item: the saved ones, or (the first time) read from the widget as it looks now. */
    private fun currentPlaces(): MutableMap<String, Prefs.FreePos> {
        if (Prefs.freeOn(this)) {
            // Saved places are stretched to the current widget width first, the same way the widget draws them
            val s = Prefs.freeScaleFor(this, optW)
            val m = LinkedHashMap<String, Prefs.FreePos>()
            for ((k, p) in Prefs.freePos(this)) m[k] = if (s == 1f) p else Prefs.FreePos(p.x * s, p.y, p.w * s)
            return m
        }
        Prefs.setFreeGridTop(this, measureGridTop())
        return measureAll()
    }

    /** A merged shape has an empty edge of 14 dp inside it, so its place may go a little left of 0: then its items reach the left edge of the widget. */
    private fun minXFor(key: String): Float {
        val n = when (key) { "merge" -> 1; "merge2" -> 2; "merge3" -> 3; "merge4" -> 4; else -> 0 }
        // the widget has an 8 dp edge: the music tile may use it, so it can touch the left side
        if (key == "music") return -8f
        if (n == 0) return 0f
        return -(if (Prefs.shapeAbs(this, n)) 4 else maxOf(14, Prefs.shapeRoom(this, n))).toFloat().coerceAtMost(30f)
    }

    /** Where an item ends up: its place (dp) and the guides it is in line with (dp from the top-left of the widget). */
    private class Snap(val x: Float, val y: Float, val guideX: Float?, val guideY: Float?, val what: String)

    /**
     * The place of a dragged item (raw place [rawX], [rawY] in dp) after the 4 dp grid and the click onto neighbours:
     * same middle height, same left or right edge, and the middle / sides of the widget. With Snap to neighbours off
     * nothing moves, but a guide is still shown when the item is exactly in line.
     */
    private fun snapCalc(
        key: String, mw: Float, mh: Float, rawX: Float, rawY: Float,
        places: Map<String, Prefs.FreePos>, sz: Map<String, Pair<Float, Float>>
    ): Snap {
        val on = Prefs.freeSnap(this)
        // the wide music tile may reach the right edge of the widget; small items keep a little room
        val maxX = (if (key == "music" || key == "count") widthDp - mw else (widthDp - 24).toFloat()).coerceAtLeast(0f)
        val maxY = (heightDp - 24).toFloat().coerceAtLeast(0f)
        val minX = minXFor(key)
        var x = snap(rawX).coerceIn(minX, maxX)
        var y = snap(rawY).coerceIn(0f, maxY)
        var gx: Float? = null
        var gy: Float? = null
        var whatX = ""
        var whatY = ""
        var bestY = if (on) 9f else 1f
        var bestX = if (on) 7f else 1f
        val myA = anchorOf(key, mh)
        for ((ok, op) in places) {
            if (ok == key) continue
            val s = sz[ok] ?: continue
            val oa = anchorOf(ok, s.second)
            val lineY = op.y + oa
            val dyc = lineY - (rawY + myA)
            if (abs(dyc) < bestY) {
                bestY = abs(dyc); gy = lineY; whatY = "same height"
                if (on) y = (lineY - myA).coerceIn(0f, maxY)
            }
            val dl = op.x - rawX
            val dr = (op.x + s.first) - (rawX + mw)
            if (abs(dl) < bestX) {
                bestX = abs(dl); gx = op.x; whatX = "same left edge"
                if (on) x = op.x.coerceIn(minX, maxX)
            }
            if (abs(dr) < bestX) {
                bestX = abs(dr); gx = op.x + s.first; whatX = "same right edge"
                if (on) x = (op.x + s.first - mw).coerceIn(minX, maxX)
            }
        }
        // The widget itself: its left side, its middle and its right side
        val wd = widthDp.toFloat()
        val dc = wd / 2f - (rawX + mw / 2f)
        if (abs(dc) < bestX) {
            bestX = abs(dc); gx = wd / 2f; whatX = "middle of the widget"
            if (on) x = (wd / 2f - mw / 2f).coerceIn(minX, maxX)
        }
        val dw0 = 0f - rawX
        if (if (key == "music") abs(dw0) <= minOf(bestX, if (on) 4f else 1f) else abs(dw0) < minOf(bestX, if (on) 4f else 1f)) {
            bestX = abs(dw0); gx = 0f; whatX = "left side of the widget"
            if (on) x = (if (key == "music") minX else 0f).coerceIn(minX, maxX)
        }
        val dw1 = wd - (rawX + mw)
        if (abs(dw1) < minOf(bestX, if (on) 4f else 1f)) {
            bestX = abs(dw1); gx = wd; whatX = "right side of the widget"
            if (on) x = (wd - mw).coerceIn(minX, maxX)
        }
        val what = listOf(whatY, whatX).filter { it.isNotEmpty() }.joinToString(" · ")
        return Snap(x, y, gx, gy, what)
    }

    /** Draws the dashed guide lines, the dots and a small label over the preview while an item is dragged. Never takes a touch. */
    private inner class GuideLayer(c: Context) : View(c) {
        private var sn: Snap? = null
        private var mw = 0f
        private var mh = 0f
        private val line = Paint(Paint.ANTI_ALIAS_FLAG)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        init {
            val col = 0xFF000000.toInt() or (Prefs.accent(c) and 0xFFFFFF)
            line.color = col
            line.style = Paint.Style.STROKE
            line.strokeWidth = density * 1.5f
            line.pathEffect = DashPathEffect(floatArrayOf(density * 6f, density * 4f), 0f)
            fill.color = col
            fill.style = Paint.Style.FILL
            txt.color = 0xFFFFFFFF.toInt()
            txt.textSize = density * 11f
        }

        fun show(s: Snap, w: Float, h: Float) {
            sn = s; mw = w; mh = h
            invalidate()
        }

        fun clear() {
            if (sn != null) { sn = null; invalidate() }
        }

        override fun onDraw(cv: Canvas) {
            val s = sn ?: return
            val gx = s.guideX
            val gy = s.guideY
            val midX = (s.x + mw / 2f) * density
            val midY = (s.y + mh / 2f) * density
            if (gx != null) {
                cv.drawLine(gx * density, 0f, gx * density, height.toFloat(), line)
                cv.drawCircle(gx * density, midY, density * 3.5f, fill)
            }
            if (gy != null) {
                cv.drawLine(0f, gy * density, width.toFloat(), gy * density, line)
                cv.drawCircle(midX, gy * density, density * 3.5f, fill)
            }
            if (s.what.isNotEmpty()) {
                val tw = txt.measureText(s.what)
                val pad = density * 6f
                rect.set(density * 4f, density * 4f, density * 4f + tw + pad * 2, density * 4f + density * 20f)
                cv.drawRoundRect(rect, density * 10f, density * 10f, fill)
                cv.drawText(s.what, rect.left + pad, rect.top + density * 14f, txt)
            }
        }
    }

    /** Rounds a place to a 4dp grid when snapping is on. */
    private fun snap(v: Float): Float = if (Prefs.freeSnap(this)) Math.round(v / 4f) * 4f else v

    /** The dragged item keeps the place where it was let go. */
    private fun drop(dragged: View, key: String, dxDp: Float, dyDp: Float) {
        val rl = rootLoc()
        val places = currentPlaces()
        Prefs.saveFreePrev(this)
        val here = placeOf(dragged, rl)
        // placeOf counts the drag offset the item still has: take it off to get the place it started from
        val p0 = Pair(here.first - dragged.translationX / density, here.second - dragged.translationY / density)
        val old = places[key]
        // The same calculation as the live guides while dragging, so the item lands exactly where the guide showed it
        val sn = snapCalc(key, dragged.width / density, dragged.height / density, p0.first + dxDp, p0.second + dyDp, places, sizes())
        val x = sn.x
        val y = sn.y
        guide?.clear()
        val w = old?.w ?: (if (key == "maps") dragged.width / density else 0f)
        places[key] = Prefs.FreePos(x, y, w)
        TilesWidget.clearNudge(this, key) // v1.1.271: the place saved here is where the item shows now (shift included)
        Prefs.setFreePos(this, places)
        Prefs.setFreeRefW(this, optW)
        Prefs.setFreeOn(this, true)
        showNote("Moved. Undo at the top takes it back. Tap Done to keep it, or Cancel to drop every change.")
        if (Prefs.freeAuto(this)) {
            // Auto-detect: an item let go on the line where the messages start pushes the line down below it
            val h = dragged.height / density
            val gt = Prefs.freeGridTop(this)
            if (key != "refresh" && key != "updated" && y < gt && y + h > gt - 2f) Prefs.setFreeGridTop(this, y + h + 8f)
        }
        if (Prefs.freeAuto(this)) {
            // Items that now sit on top of each other are separated (the one that moved last gives way); the widget is
            // redrawn once, not twice
            fixOverlaps(true, true, redrawAlways = true, movedKey = key)
        } else {
            TilesWidget.rebuildAll(applicationContext)
            holder.post { render() }
        }
    }

    // ---- The bar where the message tiles start ----

    private fun addGridBar() {
        val bar = TextView(this)
        bar.text = "▼  Messages start here  (drag)"
        bar.textSize = 11f
        bar.gravity = Gravity.CENTER
        bar.setTextColor(0xFFFFFFFF.toInt())
        bar.setBackgroundColor(0xB0000000.toInt() or (Prefs.accent(this) and 0xFFFFFF))
        val top = if (Prefs.freeOn(this)) (TilesWidget.moveGridTop(this) ?: Prefs.freeGridTop(this)) else measureGridTop()
        val lp = FrameLayout.LayoutParams(MATCH, dp(22))
        lp.topMargin = dpf(top.coerceIn(0f, (heightDp - 22).toFloat().coerceAtLeast(0f)))
        holder.addView(bar, lp)
        val slop = dp(8).toFloat()
        var downY = 0f
        var startTop = 0f
        var moving = false
        bar.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = ev.rawY
                    startTop = (v.layoutParams as FrameLayout.LayoutParams).topMargin.toFloat()
                    moving = false
                    lockScroll(true)
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = ev.rawY - downY
                    if (!moving && abs(dy) > slop) moving = true
                    if (moving) v.translationY = dy
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val didMove = moving
                    moving = false
                    val dy = ev.rawY - downY
                    v.translationY = 0f
                    if (didMove && ev.actionMasked == MotionEvent.ACTION_UP) {
                        val maxTop = (heightDp - 22).toFloat().coerceAtLeast(0f)
                        val newTop = snap((startTop + dy) / density).coerceIn(0f, maxTop)
                        val places = currentPlaces()
                        Prefs.setFreePos(this, places)
        Prefs.setFreeRefW(this, optW)
                        Prefs.setFreeGridTop(this, newTop)
                        // Your choice: this much space under the last item on show (the messages keep it when the music tile comes and goes)
                        TilesWidget.moveItemsBottom(this)?.let { Prefs.setFreeGridGap(this, newTop - it) }
                        Prefs.setFreeOn(this, true)
                        TilesWidget.rebuildAll(applicationContext)
                        holder.post { render() }
                    }
                    true
                }
                else -> true
            }
        }
    }
}

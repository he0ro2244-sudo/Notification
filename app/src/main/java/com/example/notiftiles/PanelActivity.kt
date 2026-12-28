package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.speech.RecognizerIntent
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class PanelActivity : Activity() {

    private lateinit var list: LinearLayout
    private lateinit var badge: TextView
    private lateinit var back: TextView
    private lateinit var titleView: TextView
    private val aliveViews = HashMap<String, View>()
    private var clearing = false
    private var editModeOn = false
    private var lastCount = -1
    private var arrived = false
    private lateinit var fxRoot: FrameLayout
    private var expanded: String? = null
    private lateinit var sheetView: View
    private var lastExp: String? = "?"
    private var lastPage = -1
    private var closing = false
    private var dark = false

    private var cBg = 0
    private var cText = 0
    private var cSub = 0
    private var viewing: StatusBarNotification? = null

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, r: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(r).toFloat()
    }

    private fun tileBg(bg: Int, fg: Int, r: Int): GradientDrawable {
        // Message tile extras: own corner roundness, own fill colour / solidity, solid / dashed / dotted border
        val fill = Prefs.tileFill(this).let { if (it != 0) it else bg }
        val fa = Prefs.tileFillAlpha(this)
        val fillC = if (fa < 100) Feed.alpha(fill, (0xFF * fa / 100).coerceIn(0, 0xFF)) else fill
        val rad = Prefs.tileRadius(this).let { if (it >= 0) it else r }
        val d = rounded(fillC, rad)
        if (Prefs.borderTiles(this) && Prefs.borderWidthOf(this, "tiles") > 0) {
            val w = dp(Prefs.borderWidthOf(this, "tiles")).coerceAtLeast(1)
            val col = Look.borderColorOf(this, "tiles", Feed.alpha(fg, 0x99))
            when (Prefs.tileBorderStyle(this)) {
                1 -> d.setStroke(w, col, w * 4f, w * 3f)
                2 -> d.setStroke(w, col, w.toFloat(), w * 2f)
                else -> d.setStroke(w, col)
            }
        }
        return d
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dark = Feed.isDark(this)
        if (Prefs.panelBg(this) != 0) dark = android.graphics.Color.luminance(Prefs.panelBg(this)) < 0.5f
        Themes.syncPanel(this)
        cBg = Prefs.panelBgColor(this)
        cText = if (dark) 0xFFECECEF.toInt() else 0xFF1B1B1F.toInt()
        cSub = if (dark) 0xFFA8A8B0.toInt() else 0xFF5E5E66.toInt()
        ActionLog.add(this, "panel opened by a tap: " + (intent?.getStringExtra("key") ?: intent?.getStringExtra("launch") ?: "no message"))
        if (intent?.getBooleanExtra("clearall", false) == true) { sendBroadcast(Intent(this, TilesWidget::class.java).setAction(TilesWidget.ACTION_CLEAR).putExtra("footer", true)); finish(); return }
        intent?.getStringExtra("launch")?.let { launchApp(it); finish(); return }
        expanded = intent?.getStringExtra("key")
        if (expanded == "note:new" && openNotesDirect()) expanded = null

        val root = FrameLayout(this)
        fxRoot = root
        root.setBackgroundColor(Prefs.scrimArgb(this))
        root.setOnClickListener { dismissPanel() }
        root.setOnApplyWindowInsetsListener { v, insets ->
            val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            v.setPadding(0, b.top, 0, b.bottom)
            insets
        }

        lateinit var scrollRef: ScrollView
        val sheet = PanelFx.SwipeSheet(this, { !scrollRef.canScrollVertically(-1) }) { dismissPanel(it) }
        sheetView = sheet
        sheet.orientation = LinearLayout.VERTICAL
        sheet.background = Look.panelBackground(this, cBg, dp(24))
        sheet.setPadding(dp(12), dp(12), dp(12), dp(8))
        sheet.setOnClickListener { }
        val lp = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM)
        lp.setMargins(dp(8), dp(8), dp(8), dp(8))
        root.addView(sheet, lp)

        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(dp(4), 0, dp(4), dp(8))

        back = TextView(this)
        back.text = "‹ Back"
        back.textSize = 15f
        back.setTag(R.id.nt_grp, "head")
        back.setTextColor(Prefs.accent(this))
        back.setTypeface(null, Typeface.BOLD)
        back.setPadding(0, dp(6), dp(12), dp(6))
        back.visibility = View.GONE
        back.setOnClickListener {
            finishViewing()
            expanded = null
            refresh()
        }
        header.addView(back)
        aliveViews["back"] = back

        val title = TextView(this)
        titleView = title
        aliveViews["title"] = title
        val noMsgs = Feed.items(this, true).isEmpty()
        title.text = Look.inboxLabel(this, noMsgs)
        title.textSize = 20f
        title.setTag(R.id.nt_grp, "head")
        title.setTypeface(null, Typeface.BOLD)
        title.setTextColor(cText)
        title.visibility = if (Prefs.showItem(this, "p_title")) View.VISIBLE else View.GONE
        header.addView(title)

        badge = TextView(this)
        badge.textSize = 12f
        badge.setTag(R.id.nt_grp, "small")
        badge.setTypeface(null, Typeface.BOLD)
        badge.setTextColor(0xFFFFFFFF.toInt())
        badge.background = rounded(Prefs.accent(this), 10)
        badge.setPadding(dp(8), dp(2), dp(8), dp(2))
        val blp = LinearLayout.LayoutParams(WRAP, WRAP)
        blp.marginStart = dp(8)
        header.addView(badge, blp)
        aliveViews["badge"] = badge

        header.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))



        val clear = TextView(this)
        // One ✕ at the top: clears all messages (shown only when there are messages, see refresh)
        clear.text = "✕"
        clear.contentDescription = if (Prefs.clearMode(this) == 1) "Read all" else "Clear all"
        clear.textSize = 18f
        clear.setTag(R.id.nt_grp, "clear")
        clear.setTextColor(if (Prefs.iconColor(this) != 0) Prefs.iconColor(this) else cSub)
        clear.setPadding(dp(12), dp(8), dp(12), dp(8))
        clear.visibility = View.GONE
        clear.setOnClickListener {
            // one animation only (the chosen Clear all style): no widget broom behind it, and no list rebuild while the messages go
            clearing = true
            PanelFx.rowsOut(this, list)
            PanelFx.clearAll(this, fxRoot, clear, if (Prefs.clearMode(this) == 1) "Read all" else "Clear all") {
                if (Prefs.clearMode(this) == 1) {
                    Extras.markAllRead(this)
                    TilesWidget.refresh(applicationContext)
                    refresh()
                } else {
                    clearAll()
                }
                if (Prefs.closeAfterClear(this)) finish()
                else list.postDelayed({ clearing = false; refresh() }, 900)
            }
        }
        header.addView(clear)
        aliveViews["clear"] = clear

        // Extra header buttons (hidden until switched on in Settings > Show / hide parts)
        fun extraBtn(key: String, show: String, glyph: String, emojiKey: String, onTap: () -> Unit) {
            val b = TextView(this)
            b.text = Prefs.emojiOf(this, emojiKey).ifEmpty { glyph }
            b.textSize = 18f
            b.setTag(R.id.nt_grp, "hdr")
            b.setTextColor(if (Prefs.iconColor(this) != 0) Prefs.iconColor(this) else cSub)
            if (key == "mic" && Recorder.recording(this)) { b.text = "⏹"; b.setTextColor(0xFFE53935.toInt()) }
            b.setPadding(dp(12), dp(8), dp(12), dp(8))
            b.visibility = if (Prefs.showItem(this, show)) View.VISIBLE else View.GONE
            b.setOnClickListener {
                when (key) {
                    "mic" -> PanelFx.mic(this, fxRoot, b, onTap)
                    "edit" -> PanelFx.pencil(this, fxRoot, b, onTap)
                    "refresh" -> PanelFx.refresh(this, b, onTap)
                    else -> onTap()
                }
            }
            header.addView(b)
            aliveViews[key] = b
        }
        extraBtn("edit", "p_edit", "✎", "edit") {
            startActivity(Intent(this, EditMenuActivity::class.java))
            finish()
        }
        extraBtn("refresh", "p_refresh", "↻", "reset") {
            sendBroadcast(Intent(this, TilesWidget::class.java).setAction(TilesWidget.ACTION_REFRESH_ALL))
            refresh()
        }

        val gear = ImageView(this)
        gear.setImageResource(R.drawable.ic_gear)
        val gsz = dp((22 * Prefs.grpSize(this, "gear") / 100f).toInt().coerceAtLeast(10))
        gear.setColorFilter(Prefs.grpColor(this, "gear").let { if (it != 0) it else if (Prefs.iconColor(this) != 0) Prefs.iconColor(this) else cSub })
        Prefs.emojiOf(this, "gear").let { eg ->
            if (eg.isNotEmpty()) Look.emojiBitmap(this, eg, gsz / resources.displayMetrics.density)?.let {
                gear.setImageBitmap(it)
                gear.clearColorFilter()
            }
        }
        gear.setPadding(dp(4), dp(2), dp(2), dp(2))
        gear.visibility = if (Prefs.showItem(this, "p_gear")) View.VISIBLE else View.GONE
        gear.setOnClickListener {
            PanelFx.gear(this, gear) {
                startActivity(Intent(this, SettingsActivity::class.java))
                finish()
            }
        }
        header.addView(gear, LinearLayout.LayoutParams(gsz + dp(6), gsz + dp(4)))
        aliveViews["gear"] = gear
        sheet.addView(header)
        if (intent?.getBooleanExtra("edit_mode", false) == true) {
            // Edit mode: every part opens its own small sheet; hidden parts show faded so they can be switched back on
            for (part in PanelEdit.PARTS) {
                val v = aliveViews[part.key] ?: continue
                if (v.visibility == View.GONE) { v.visibility = View.VISIBLE; v.alpha = 0.35f }
                v.setOnClickListener { PanelEdit.open(this, part.key) { recreate() } }
            }
            editModeOn = true
            sheet.addView(PanelEdit.banner(this, { PanelEdit.openTiles(this) { recreate() } }, {
                startActivity(Intent(this, PanelActivity::class.java))
                finish()
            }, { PanelEdit.openWidgetList(this) { recreate() } }), 0)
        }
                val scroll = ScrollView(this)
        scrollRef = scroll
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        scroll.addView(list)
        sheet.addView(scroll, LinearLayout.LayoutParams(MATCH, WRAP))

        PanelFx.attach(this, root)
        setContentView(root)
        Look.applyTree(root, this)
        PanelFx.pressAll(this, header)
        PanelFx.open(this, sheet, header, root, intent?.sourceBounds)
        if (!Prefs.tourSeen(this) && intent?.getBooleanExtra("edit_mode", false) != true) {
            list.postDelayed({ if (!isFinishing && !isDestroyed) showTour() }, 900)
        }
    }

    /** Shown once: three lines on how to make the panel yours. */
    private fun showTour() {
        Prefs.setTourSeen(this, true)
        AlertDialog.Builder(this)
            .setTitle("Make the panel yours")
            .setMessage(
                "1. Tap the pencil ✎ on the widget, then \"Edit the panel\": tap any part to show, hide, resize or recolour it.\n\n" +
                "2. \"Quick looks\" in the same menu: Minimal, Large text or Calm in one tap.\n\n" +
                "3. In Settings, switch on \"Simple view\" for the common settings only, and use the search box to find any setting."
            )
            .setPositiveButton("Edit the panel now") { _, _ ->
                startActivity(Intent(this, PanelActivity::class.java).putExtra("edit_mode", true))
                finish()
            }
            .setNegativeButton("Later", null)
            .show()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ActionLog.add(this, "panel opened by a tap: " + (intent.getStringExtra("key") ?: intent.getStringExtra("launch") ?: "no message"))
        if (intent.getBooleanExtra("clearall", false)) { sendBroadcast(Intent(this, TilesWidget::class.java).setAction(TilesWidget.ACTION_CLEAR).putExtra("footer", true)); finish(); return }
        intent.getStringExtra("launch")?.let { launchApp(it); return }
        finishViewing()
        expanded = intent.getStringExtra("key")
        if (expanded == "note:new" && openNotesDirect()) expanded = null
        refresh()
    }

    private fun openChat(sbn: StatusBarNotification, msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        try {
            sbn.notification.contentIntent?.send()
        } catch (e: Exception) {
        }
    }

    // Plays the video inside the card, with the usual play/pause bar.
    private fun playVideo(box: FrameLayout, uri: android.net.Uri, sbn: StatusBarNotification) {
        box.removeAllViews()
        val vv = android.widget.VideoView(this)
        box.addView(vv, FrameLayout.LayoutParams(MATCH, dp(260)))
        val mc = android.widget.MediaController(this)
        mc.setAnchorView(vv)
        vv.setMediaController(mc)
        vv.setOnPreparedListener { vv.start() }
        vv.setOnErrorListener { _, _, _ ->
            openChat(sbn, "Can't play this video here, opening the app")
            true
        }
        vv.setVideoURI(uri)
    }

    /** "+ Note" with the straight-to-notes-app option on: opens the notes app and closes the panel. */
    private fun openNotesDirect(): Boolean {
        if (!Notes.direct(this) || Notes.keepInApp(this)) return false
        if (Notes.needsPick(this)) {
            Notes.pickDialog(this) { if (Notes.openNew(this)) finish() }
            return true
        }
        if (Notes.openNew(this)) {
            finish()
            return true
        }
        return false
    }

    // The phone's Back button closes the panel; with "Back goes to the tiles first" on, an opened message goes back to the tiles first
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (expanded != null && Prefs.backToTiles(this)) {
            finishViewing()
            expanded = null
            refresh()
        } else {
            dismissPanel()
        }
    }

    /** Closes the panel with its closing animation ([from] = how far the sheet was already dragged down). */
    private fun dismissPanel(from: Float = 0f) {
        if (closing) return
        closing = true
        PanelFx.close(this, sheetView, fxRoot, from, intent?.sourceBounds) { finish() }
    }

    override fun onResume() {
        super.onResume()
        Access.rebindIfNeeded(this)
        NotifListener.onChange = { runOnUiThread { if (!clearing && !hasDraft() && screenSig() != lastSig) refresh() } }
        refresh()

    }

    override fun onPause() {
        super.onPause()
        finishViewing()
        NotifListener.onChange = null
    }

    private fun hasDraft(): Boolean {
        fun scan(v: View): Boolean = when (v) {
            is EditText -> v.text.isNotEmpty()
            is ViewGroup -> (0 until v.childCount).any { scan(v.getChildAt(it)) }
            else -> false
        }
        return scan(list)
    }

    private fun note(msg: String): TextView {
        val t = TextView(this)
        t.text = msg
        t.textSize = 14f
        t.setTag(R.id.nt_grp, "text")
        t.setTextColor(cSub)
        t.setPadding(dp(8), dp(12), dp(8), dp(16))
        return t
    }

    // Removes a handled notification from the phone's shade too (only ones Android lets you swipe away).
    private fun dismissFromShade(sbn: StatusBarNotification, delayMs: Long = 0L) {
        if (!Prefs.dismissHandled(this) || !sbn.isClearable) return
        val key = sbn.key
        if (delayMs <= 0L) {
            Feed.cancelKeys(NotifListener.instance, listOf(key))
        } else {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                Feed.cancelKeys(NotifListener.instance, listOf(key))
            }, delayMs)
        }
    }

    // Leaving an opened message counts it as read: it stops being counted until something newer arrives.
    // The panel lives in its own task: close that task so Android returns to the home screen, not to the Setup screen
    override fun finish() {
        if (isTaskRoot) finishAndRemoveTask() else super.finish()
    }

    private fun finishViewing() {
        val v = viewing ?: return
        viewing = null
        if (Prefs.countRead(this) && Prefs.countLeave(this)) {
            Feed.markDone(this, v, Feed.handledStamp(v))
            dismissFromShade(v)
            TilesWidget.refresh(applicationContext)
        }
    }

    // What the panel shows, in short: lets a notification update that changes nothing visible skip the redraw (no flicker)
    private var lastSig = ""
    private fun screenSig(): String = try {
        val svc = NotifListener.instance
        val items = if (svc == null) emptyList() else Feed.items(this, true)
        expanded + "|" + Prefs.notes(this).size + "|" + items.joinToString(";") {
            it.key + "," + it.postTime + "," + (it.notification.extras.getCharSequence("android.text")?.toString()?.hashCode() ?: 0) + "," + it.notification.number
        }
    } catch (e: Exception) {
        System.nanoTime().toString()
    }

    // alpha175: voice input for the note box (the phone's own speech recognition)
    private var voiceTarget: EditText? = null
    private val REQ_VOICE = 4417

    private fun startVoice(et: EditText) {
        voiceTarget = et
        try {
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say your note")
            startActivityForResult(i, REQ_VOICE)
        } catch (e: Exception) {
            toast("Voice input is not available on this phone")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_VOICE || resultCode != RESULT_OK) return
        val said = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        val et = voiceTarget ?: return
        if (said.isEmpty()) return
        val pos = et.selectionStart.coerceAtLeast(0)
        val lead = if (pos == 0 || et.text.getOrNull(pos - 1) == ' ' || et.text.getOrNull(pos - 1) == '\n') "" else " "
        et.text.insert(pos, lead + said)
        et.setSelection(pos + lead.length + said.length)
    }

    private fun refresh() {
        val page = Prefs.page(this, "p")
        val navChanged = lastExp == "?" || lastExp != expanded || page != lastPage
        val lastPageBefore = lastPage
        lastExp = expanded
        lastPage = page
        // An open message or note keeps only Back at the top
        val listing = expanded == null
        // edit mode keeps hidden parts on screen, faded, so they can be switched back on
        if (!editModeOn) for ((key, show) in listOf("title" to "p_title", "edit" to "p_edit", "refresh" to "p_refresh", "gear" to "p_gear"))
            aliveViews[key]?.visibility = if (listing && Prefs.showItem(this, show)) View.VISIBLE else View.GONE
        if (!editModeOn) aliveViews["clear"]?.visibility =
            if (listing && Prefs.showItem(this, "p_clear") && Feed.items(this, true).isNotEmpty()) View.VISIBLE else View.GONE
        refreshInner()
        if (expanded != null) badge.visibility = View.GONE
        Look.applyTree(list, this)
        PanelFx.pressAll(this, list)
        if (navChanged && expanded != null) {
            // Opening a message: show it at once with a short fade, not the list's one-after-another rise
            list.animate().cancel()
            list.translationX = 0f
            list.alpha = 0.4f
            list.animate().alpha(1f).setStartDelay(0).setDuration(90).start()
        } else if (navChanged) {
            if (pageDir != 0 && page != lastPageBefore) PanelFx.pageSlide(this, list, pageDir) else PanelFx.cascade(this, list)
        } else if (arrived) { arrived = false; list.getChildAt(0)?.let { PanelFx.newRow(this, it) } }
        arrived = false
        pageDir = 0
        lastSig = screenSig()
    }

    private fun refreshInner() {
        list.removeAllViews()
        val svc = NotifListener.instance
        val items = if (svc == null) emptyList() else Feed.items(this, true)
        val notes = Prefs.notes(this)
        val prevCount = badge.text.toString()
        badge.text = items.size.toString()
        arrived = lastCount in 0 until items.size
        if (arrived) { PanelFx.badge(this, badge, prevCount); PanelFx.mail(this, titleView, "Inbox") }
        lastCount = items.size
        badge.visibility = if (items.isEmpty() || !Prefs.showItem(this, "p_badge")) View.GONE else View.VISIBLE
        // Edit mode: the count is always there to tap (faded while it is switched off)
        if (editModeOn) { badge.visibility = View.VISIBLE; badge.alpha = if (Prefs.showItem(this, "p_badge")) 1f else 0.35f }

        val key = expanded
        if (key != null) {
            viewing = if (key.startsWith("note:")) null else items.firstOrNull { it.key == key }
            val view: View? = when {
                key == "note:new" -> composer(null)
                key.startsWith("note:") ->
                    notes.firstOrNull { "note:" + it.id == key }?.let { composer(it) }
                else ->
                    items.firstOrNull { it.key == key }
                        ?.let { s -> expandedCard(s, items.count { x -> x.packageName == s.packageName }) }
            }
            if (view != null) {
                back.visibility = if (Prefs.showItem(this, "p_back")) View.VISIBLE else View.GONE
                list.addView(view)
                return
            }
            expanded = null
            viewing = null
        }
        back.visibility = View.GONE
        // Edit mode: the Back button is always there to tap (faded while it is switched off)
        if (editModeOn) { back.visibility = View.VISIBLE; back.alpha = if (Prefs.showItem(this, "p_back")) 1f else 0.35f }

        if (svc == null) {
            list.addView(
                note(
                    if (Access.enabled(this)) "Connecting to notifications…"
                    else "Notification access is off. Open Notif Tiles setup and turn it on."
                )
            )
        }
        val allTiles = Arrange.tiles(this, items, 3)
        val pagesOn = Prefs.pagesOn(this)
        val cells = ArrayList<View>()
        for (t in Arrange.slice(this, "p", allTiles)) cells.add(compact(t.sbn, t.count, t.title, t.text))
        for (pkg in Arrange.shortcuts(this, "p")) cells.add(shortcutTile(pkg))
        val onLastPage = Arrange.pageNow(this, "p", allTiles.size) >= Arrange.pageCount(this, allTiles.size) - 1
        if (!pagesOn || onLastPage) for (n in notes) cells.add(noteTile(n))
        if (cells.isEmpty()) {
            if (svc != null) list.addView(note(Prefs.emptyText(this).trimEnd('.', ' ') + ". Tap + Note to write something down."))
            if (pagesOn && Arrange.customOn(this)) list.addView(pageBar(allTiles.size))
            return
        }
        if (Prefs.tileLook(this) == 1) {
            // List look: one full-width row under the other, rounded only at the top of the first and the bottom of the last, thin lines between
            val block = LinearLayout(this)
            block.orientation = LinearLayout.VERTICAL
            val blp = LinearLayout.LayoutParams(MATCH, WRAP)
            blp.bottomMargin = dp(8)
            block.layoutParams = blp
            val r = dp(16).toFloat()
            for ((idx, cell) in cells.withIndex()) {
                if (idx > 0) {
                    val ln = View(this)
                    ln.setBackgroundColor(if (dark) 0x33FFFFFF else 0x33000000)
                    block.addView(ln, LinearLayout.LayoutParams(MATCH, dp(1)))
                }
                val top = if (idx == 0) r else 0f
                val bot = if (idx == cells.size - 1) r else 0f
                (cell.background as? GradientDrawable)?.cornerRadii = floatArrayOf(top, top, top, top, bot, bot, bot, bot)
                block.addView(cell, LinearLayout.LayoutParams(MATCH, WRAP))
            }
            list.addView(block)
        } else {
            var i = 0
            while (i < cells.size) {
                list.addView(rowOf(cells[i], cells.getOrNull(i + 1)))
                i += 2
            }
        }
        if (pagesOn && (Arrange.pageCount(this, allTiles.size) > 1 || Prefs.loop(this) || Arrange.customOn(this))) list.addView(pageBar(allTiles.size))
    }

    // ‹ 1/3 › under the tiles when pages are on (swiping left / right does the same)
    private fun pageBar(total: Int): View {
        val n = Arrange.pageCount(this, total)
        val now = Arrange.pageNow(this, "p", total)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        fun btn(t: String, delta: Int): TextView {
            val b = TextView(this)
            b.text = t
            b.textSize = 24f
            b.setTextColor(Prefs.accent(this))
            b.setPadding(dp(24), dp(2), dp(24), dp(2))
            b.setOnClickListener {
                Arrange.move(this, "p", total, delta)
                pageDir = if (delta > 0) 1 else -1
                refresh()
            }
            return b
        }
        row.addView(btn("‹", -1))
        val label = TextView(this)
        label.text = (Arrange.pageName(this, "p")?.let { "$it  " } ?: "") + "${now + 1}/$n"
        label.textSize = 13f
        label.setTextColor(cSub)
        label.setTag(R.id.nt_grp, "small")
        row.addView(label)
        row.addView(btn("›", 1))
        if (Arrange.customOn(this)) {
            val plus = TextView(this)
            plus.text = "＋"
            plus.textSize = 22f
            plus.setTextColor(Prefs.accent(this))
            plus.setPadding(dp(16), dp(2), dp(16), dp(2))
            plus.setOnClickListener { addPageDialog() }
            row.addView(plus)
        }
        return row
    }

    // ---- My pages helpers ----
    private fun launchApp(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let {
            try { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) {}
        }
    }

    private fun addPageDialog() {
        val et = EditText(this)
        et.hint = "Page name"
        android.app.AlertDialog.Builder(this).setTitle("Add a page").setView(et)
            .setPositiveButton("Add") { _, _ ->
                Arrange.addPage(this, et.text.toString())
                Prefs.setPage(this, "p", Prefs.customPages(this).size - 1)
                TilesWidget.refresh(applicationContext)
                refresh()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun movePicker(pkg: String) {
        val names = Prefs.customPages(this).map { it.name }.toTypedArray()
        if (names.isEmpty()) return
        android.app.AlertDialog.Builder(this).setTitle("Move " + Feed.label(this, pkg) + " to page")
            .setItems(names) { _, i ->
                Arrange.moveApp(this, pkg, i)
                TilesWidget.refresh(applicationContext)
                refresh()
            }.show()
    }

    private fun shortcutTile(pkg: String): View {
        val st = Feed.style(this, pkg)
        val bg = st.bg(dark)
        val fg = st.fg(dark)
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = tileBg(bg, fg, 16)
        card.setPadding(dp(10), dp(10), dp(10), dp(10))
        card.minimumHeight = dp(104)
        appIcon(pkg, 28)?.let { card.addView(it) }
        val t = TextView(this)
        t.text = Feed.label(this, pkg)
        t.textSize = 14f
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(fg)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.setPadding(0, dp(8), 0, 0)
        card.addView(t)
        val m = TextView(this)
        m.text = "Shortcut"
        m.textSize = 12f
        m.setTextColor(Feed.alpha(fg, 0xDD))
        card.addView(m)
        card.setOnClickListener { launchApp(pkg) }
        card.setOnLongClickListener {
            android.app.AlertDialog.Builder(this).setTitle("Remove " + Feed.label(this, pkg) + " shortcut?")
                .setPositiveButton("Remove") { _, _ ->
                    Arrange.removeShortcut(this, Arrange.pageNow(this, "p", 0), pkg)
                    TilesWidget.refresh(applicationContext)
                    refresh()
                }.setNegativeButton("Cancel", null).show()
            true
        }
        return card
    }

    private var pageDir = 0

    private val swipe by lazy {
        android.view.GestureDetector(this, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: android.view.MotionEvent?, e2: android.view.MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (!Prefs.pagesOn(this@PanelActivity) || expanded != null) return false
                val dx = e2.x - (e1?.x ?: e2.x)
                if (Math.abs(dx) > dp(80) && Math.abs(velocityX) > Math.abs(velocityY) * 1.5f) {
                    val total = Arrange.tileCount(this@PanelActivity, Feed.items(this@PanelActivity, true))
                    Arrange.move(this@PanelActivity, "p", total, if (dx < 0) 1 else -1)
                    pageDir = if (dx < 0) 1 else -1
                    refresh()
                    return true
                }
                return false
            }
        })
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        swipe.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    private fun rowOf(a: View, b: View?): View {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        val rlp = LinearLayout.LayoutParams(MATCH, WRAP)
        rlp.bottomMargin = dp(8)
        r.layoutParams = rlp
        r.addView(a, cell(true))
        r.addView(b ?: View(this), cell(false))
        return r
    }

    private fun cell(first: Boolean): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, MATCH, 1f)
        if (first) lp.marginEnd = dp(4) else lp.marginStart = dp(4)
        return lp
    }

    private fun appIcon(pkg: String, size: Int): ImageView? = try {
        val iv = ImageView(this)
        iv.setImageDrawable(packageManager.getApplicationIcon(pkg))
        iv.layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        iv
    } catch (e: Exception) {
        null
    }

    private fun countBadge(count: Int, bg: Int, fg: Int): TextView {
        val t = TextView(this)
        t.text = count.toString()
        t.textSize = 11f
        t.setTag(R.id.nt_grp, "small")
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(bg)
        t.background = rounded(fg, 10)
        t.setPadding(dp(7), dp(1), dp(7), dp(1))
        return t
    }

    /** Tile look "List": one full-width row (app icon, chat name, count, the newest two lines); the rows sit in one rounded block with thin lines between them. */
    private fun listRow(sbn: StatusBarNotification, count: Int, title: String?, text: String?, bg: Int, fg: Int): View {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = tileBg(bg, fg, 0).also { it.cornerRadius = 0f }
        card.setPadding(dp(12), dp(10), dp(12), dp(10))
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val ic = appIcon(sbn.packageName, 20)
        if (ic != null && Prefs.showItem(this, "p_icon")) head.addView(ic)
        if (Prefs.showItem(this, "p_title_t")) {
            val t = TextView(this)
            t.text = title ?: Feed.title(sbn)
            t.textSize = 15f
            t.setTag(R.id.nt_grp, "title")
            t.setTypeface(null, Typeface.BOLD)
            t.setTextColor(fg)
            t.maxLines = 1
            t.ellipsize = TextUtils.TruncateAt.END
            t.setPadding(dp(8), 0, dp(8), 0)
            head.addView(t, LinearLayout.LayoutParams(0, WRAP, 1f))
        } else {
            head.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        }
        if (Prefs.showItem(this, "p_cnt")) head.addView(countBadge(count, bg, fg))
        card.addView(head)
        val msgs = (text ?: Feed.recentText(this, sbn, 3)).lines().filter { it.isNotBlank() }
        val newest = if (Prefs.groupMode(this) == 1) msgs.take(2) else msgs.takeLast(2)
        if (Prefs.showItem(this, "p_text") && newest.isNotEmpty()) {
            val m = TextView(this)
            m.text = newest.joinToString("\n")
            m.textSize = 13f
            m.setTag(R.id.nt_grp, "text")
            m.setTextColor(Feed.alpha(fg, 0xDD))
            m.maxLines = 2
            m.ellipsize = TextUtils.TruncateAt.END
            m.setPadding(0, dp(3), 0, 0)
            card.addView(m)
        }
        if (Arrange.customOn(this)) card.setOnLongClickListener { movePicker(sbn.packageName); true }
        card.setOnClickListener {
            ActionLog.add(this, "tile tapped: " + Feed.label(this, sbn.packageName))
            expanded = sbn.key
            refresh()
        }
        return card
    }

    private fun compact(sbn: StatusBarNotification, count: Int, title: String? = null, text: String? = null): View {
        val st = Feed.style(this, sbn.packageName)
        val bg = st.bg(dark)
        val fg = st.fg(dark)
        if (Prefs.tileLook(this) == 1) return listRow(sbn, count, title, text, bg, fg)
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = tileBg(bg, fg, 16)
        card.setPadding(dp(10), dp(10), dp(10), dp(10))
        card.minimumHeight = dp(80)

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val ic = appIcon(sbn.packageName, 22)
        if (ic != null && Prefs.showItem(this, "p_icon")) head.addView(ic)
        head.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        if (Prefs.showItem(this, "p_cnt")) head.addView(countBadge(count, bg, fg))
        card.addView(head)

        val t = TextView(this)
        t.text = title ?: Feed.title(sbn)
        t.textSize = 14f
        t.setTag(R.id.nt_grp, "title")
        t.setTypeface(null, Typeface.BOLD)
        t.setTextColor(fg)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.setPadding(0, dp(8), 0, 0)
        if (Prefs.showItem(this, "p_title_t")) card.addView(t)

        val m = TextView(this)
        m.text = text ?: Feed.recentText(this, sbn, 3)
        m.textSize = 13f
        m.setTag(R.id.nt_grp, "text")
        m.setTextColor(Feed.alpha(fg, 0xDD))
        m.maxLines = 6
        m.ellipsize = TextUtils.TruncateAt.END
        if (Prefs.showItem(this, "p_text")) card.addView(m)

        if (Arrange.customOn(this)) card.setOnLongClickListener { movePicker(sbn.packageName); true }
        card.setOnClickListener {
            ActionLog.add(this, "tile tapped: " + Feed.label(this, sbn.packageName))
            expanded = sbn.key
            refresh()
        }
        return card
    }

    private fun noteTile(n: Note): View {
        val st = Feed.NOTES
        val bg = st.bg(dark)
        val fg = st.fg(dark)
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = tileBg(bg, fg, 16)
        card.setPadding(dp(10), dp(10), dp(10), dp(10))
        card.minimumHeight = dp(104)

        val label = TextView(this)
        label.text = "Note"
        label.textSize = 12f
        label.setTag(R.id.nt_grp, "small")
        label.setTypeface(null, Typeface.BOLD)
        label.setTextColor(Feed.alpha(fg, 0xCC))
        card.addView(label)

        val m = TextView(this)
        m.text = n.text
        m.textSize = 14f
        m.setTag(R.id.nt_grp, "text")
        m.setTextColor(fg)
        m.maxLines = 4
        m.ellipsize = TextUtils.TruncateAt.END
        m.setPadding(0, dp(6), 0, 0)
        card.addView(m)

        card.setOnClickListener {
            expanded = "note:" + n.id
            refresh()
        }
        return card
    }

    private fun pill(label: String, fg: Int, bg: Int, filled: Boolean, onClick: () -> Unit): Button {
        val b = Button(this, null, android.R.attr.borderlessButtonStyle)
        b.text = label
        b.isAllCaps = false
        b.setSingleLine(true)
        b.textSize = 13f
        b.setTag(R.id.nt_grp, "buttons")
        b.minHeight = 0
        b.minimumHeight = 0
        b.setPadding(dp(14), dp(8), dp(14), dp(8))
        if (filled) {
            b.setTextColor(bg)
            b.background = rounded(fg, 12)
        } else {
            b.setTextColor(fg)
            b.background = rounded(Feed.alpha(fg, 0x26), 12)
        }
        b.setOnClickListener { onClick() }
        return b
    }

    private fun composer(existing: Note?): View {
        val st = Feed.NOTES
        val bg = st.bg(dark)
        val fg = st.fg(dark)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = tileBg(bg, fg, 18)
        card.setPadding(dp(12), dp(10), dp(12), dp(12))
        val clp = LinearLayout.LayoutParams(MATCH, WRAP)
        clp.bottomMargin = dp(8)
        card.layoutParams = clp

        val label = TextView(this)
        label.text = if (existing == null) "New note" else "Note"
        label.textSize = 13f
        label.setTag(R.id.nt_grp, "small")
        label.setTypeface(null, Typeface.BOLD)
        label.setTextColor(Feed.alpha(fg, 0xCC))
        // alpha187: the label, with a small voice input mic at the top right
        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(label, LinearLayout.LayoutParams(0, WRAP, 1f))
        card.addView(head, LinearLayout.LayoutParams(MATCH, WRAP))

        val et = EditText(this)
        et.hint = "Type a note…"
        et.setHintTextColor(Feed.alpha(fg, 0x99))
        et.setTextColor(fg)
        et.textSize = 15f
        et.setTag(R.id.nt_grp, "text")
        // Alive icons: the Note icon writes while you type (here and on the widget)
        et.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {
                Alive.go(this@PanelActivity, "note", 2200)
                PanelFx.writing(this@PanelActivity, label, "Note") // alpha168: the note animation plays on the composer's own label
            }
        })
        et.minLines = 4
        et.gravity = Gravity.TOP or Gravity.START
        et.background = rounded(if (dark) 0x33FFFFFF else 0xAAFFFFFF.toInt(), 12)
        et.setPadding(dp(12), dp(10), dp(12), dp(10))
        if (existing != null) et.setText(existing.text)
        val elp = LinearLayout.LayoutParams(MATCH, WRAP)
        elp.topMargin = dp(8)
        card.addView(et, elp)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setPadding(0, dp(10), 0, 0)
        val plp = { LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(6) } }
        // Reminder: pick a time and the note comes back as a notification then
        var remindAt = 0L
        var remindBtn: Button? = null
        val remindLabel = {
            if (remindAt == 0L) "\u23F0 Remind me"
            else "\u23F0 " + android.text.format.DateFormat.format(
                if (android.text.format.DateFormat.is24HourFormat(this)) "EEE d MMM, HH:mm" else "EEE d MMM, h:mm a", remindAt)
        }
        val setRemind = { at: Long ->
            remindAt = at
            remindBtn?.text = remindLabel()
            // alpha188: with a time picked, only the time and Done are left
            for (tag in listOf("nt_open", "nt_list")) card.findViewWithTag<View>(tag)?.visibility = if (at != 0L) View.GONE else View.VISIBLE
            if (at != 0L) {
                if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 78)
                else if (!Reminders.exactAllowed(this)) { toast("Turn ON Alarms & reminders for Notif Tiles so it rings at the exact minute"); Reminders.askExact(this) }
            }
        }
        val pickDateTime = {
            val now = java.util.Calendar.getInstance()
            android.app.DatePickerDialog(this, { _, y, m, d ->
                android.app.TimePickerDialog(this, { _, h, min ->
                    val cal = java.util.Calendar.getInstance()
                    cal.set(y, m, d, h, min, 0)
                    cal.set(java.util.Calendar.MILLISECOND, 0)
                    if (cal.timeInMillis <= System.currentTimeMillis() + 5000L) toast("Pick a time in the future")
                    else setRemind(cal.timeInMillis)
                }, now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE),
                    android.text.format.DateFormat.is24HourFormat(this)).show()
            }, now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH), now.get(java.util.Calendar.DAY_OF_MONTH)).show()
        }
        val tomorrow9 = {
            val cal = java.util.Calendar.getInstance()
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            cal.set(java.util.Calendar.HOUR_OF_DAY, 9); cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }
        // alpha218: a note goes to the phone's notes app. A reminder is kept and rung here.
        val sendNote = { txt: String ->
            val go = {
                if (Notes.send(this, txt)) { et.setText(""); finish() }
                else toast("No notes app found, so nothing was saved")
            }
            if (Notes.needsPick(this)) Notes.pickDialog(this) { go() } else go()
        }
        val submit = { txt: String ->
            if (remindAt == 0L) sendNote(txt)
            // alpha239: the Clock app rings it; a Clock alarm has only a time of day, so 24 hours at most
            else if (remindAt - System.currentTimeMillis() >= 24 * 3600_000L) toast("Pick a time within 24 hours")
            else if (Reminders.toClock(this, remindAt, txt)) { Reminders.add(this, remindAt, txt, true); toast("Reminder set in Clock"); et.setText(""); finish() }
            else toast("Clock did not take it")
        }
        // alpha238: Done saves; this only opens the notes app to read earlier notes
        card.addView(pill("Open notes", fg, bg, true) {
            if (Notes.openApp(this)) finish() else Notes.pickDialog(this) { if (Notes.openApp(this)) finish() }
        }.also { it.tag = "nt_open" }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
        // alpha178: Done saves what is typed (and sets its reminder) and closes the note
        bar.addView(pill("Done", fg, bg, false) {
            val txt = et.text.toString().trim()
            if (txt.isEmpty()) finish() else submit(txt)
        }, plp())
        val rb = pill(remindLabel(), fg, bg, false) {
            val opts = arrayListOf("In 30 minutes", "In 1 hour", "Tomorrow 9:00", "Pick date and time\u2026")
            if (remindAt != 0L) opts.add("No reminder")
            AlertDialog.Builder(this)
                .setTitle("Remind me")
                .setItems(opts.toTypedArray()) { _, i ->
                    when (i) {
                        0 -> setRemind(System.currentTimeMillis() + 30 * 60_000L)
                        1 -> setRemind(System.currentTimeMillis() + 60 * 60_000L)
                        2 -> setRemind(tomorrow9())
                        3 -> pickDateTime()
                        else -> setRemind(0L)
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        remindBtn = rb
        // alpha232: checklist, bullets, numbers or dashes; Enter starts the next item by itself
        val marker = Regex("^(☐ |☑ |• |– |\\d+\\. )")
        et.addTextChangedListener(object : android.text.TextWatcher {
            private var newLineAt = -1
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                newLineAt = if (count == before + 1 && s[start + count - 1] == '\n') start + count - 1 else -1
            }
            override fun afterTextChanged(e: android.text.Editable) {
                val at = newLineAt
                if (at < 0) return
                newLineAt = -1
                val lineStart = e.toString().lastIndexOf('\n', at - 1).let { if (at == 0 || it < 0) 0 else it + 1 }
                val line = e.substring(lineStart, at)
                val m = marker.find(line) ?: return
                // Enter on an empty item ends the list
                if (line.length == m.value.length) { e.delete(lineStart, at + 1); return }
                val number = m.value.trim().removeSuffix(".").toIntOrNull()
                val next = if (number != null) "${number + 1}. " else if (m.value == "☑ ") "☐ " else m.value
                e.insert(at + 1, next)
            }
        })
        bar.addView(pill("☰ List", fg, bg, false) {
            val kinds = arrayOf("☐ Checklist", "• Bullets", "1. Numbers", "– Dashes")
            val marks = arrayOf("☐ ", "• ", "1. ", "– ")
            AlertDialog.Builder(this)
                .setTitle("List")
                .setItems(kinds) { _, i ->
                    val text = et.text
                    val pos = et.selectionStart.coerceAtLeast(0)
                    val lineStart = text.toString().substring(0, pos).lastIndexOf('\n') + 1
                    val lineEnd = text.toString().indexOf('\n', lineStart).let { if (it < 0) text.length else it }
                    val old = marker.find(text.substring(lineStart, lineEnd))?.value?.length ?: 0
                    // numbers carry on from the line above
                    val above = if (lineStart > 0) text.toString().substring(0, lineStart - 1).substringAfterLast('\n') else ""
                    val last = Regex("^(\\d+)\\. ").find(above)?.groupValues?.get(1)?.toIntOrNull()
                    val mark = if (i == 2 && last != null) "${last + 1}. " else marks[i]
                    text.replace(lineStart, lineStart + old, mark)
                    et.setSelection((pos - old + mark.length).coerceIn(lineStart + mark.length, text.length))
                    PanelFx.writing(this, label, "Note")
                }
                .show()
        }.also { it.tag = "nt_list" }, plp())
        // alpha175: speak the note: the phone's speech recognition writes the words in at the cursor
        val mic = android.widget.ImageView(this)
        mic.setImageResource(R.drawable.ic_mic)
        mic.setColorFilter(fg)
        mic.contentDescription = "Voice input"
        mic.setPadding(dp(8), dp(8), dp(8), dp(8))
        mic.setOnClickListener { startVoice(et) }
        head.addView(mic, LinearLayout.LayoutParams(dp(36), dp(36)))
        bar.addView(rb, plp())
        if (existing != null) {
            bar.addView(pill("Delete", fg, bg, false) {
                Prefs.deleteNote(this, existing.id)
                et.setText("")
                expanded = null
                refresh()
            }, plp())
        }
        card.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))

        if (existing == null) {
            et.post {
                et.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
            }
        }
        return card
    }

    /**
     * The messages of one chat, each in a row of its own: who and when above the text, a thin line between the rows, and (when the
     * chat has two or more messages) a small x on each row that hides just that message. The Reply box under them answers the chat:
     * an app takes one reply per chat, never one for a single message.
     */
    private fun addMessageRows(card: LinearLayout, s: StatusBarNotification, fg: Int) {
        val all = Feed.rows(this, s, true).ifEmpty { Feed.rows(this, s, false) }
        if (all.isEmpty()) return
        val shown = if (all.size > 8) all.takeLast(8) else all
        if (all.size > shown.size) {
            val more = TextView(this)
            more.text = "… " + (all.size - shown.size) + " earlier"
            more.textSize = 12f
            more.setTag(R.id.nt_grp, "small")
            more.setTextColor(Feed.alpha(fg, 0xAA))
            more.setPadding(0, dp(6), 0, 0)
            card.addView(more)
        }
        for ((i, r) in shown.withIndex()) {
            if (i > 0) {
                val ln = View(this)
                ln.setBackgroundColor(Feed.alpha(fg, 0x26))
                card.addView(ln, LinearLayout.LayoutParams(MATCH, dp(1)))
            }
            val rowV = LinearLayout(this)
            rowV.orientation = LinearLayout.HORIZONTAL
            rowV.gravity = Gravity.CENTER_VERTICAL
            rowV.setPadding(0, dp(6), 0, dp(6))
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            val meta = listOf(r.stamp, r.who).filter { it.isNotEmpty() }.joinToString("  ·  ")
            if (meta.isNotEmpty()) {
                val mv = TextView(this)
                mv.text = meta
                mv.textSize = 12f
                mv.setTag(R.id.nt_grp, "small")
                mv.setTextColor(Feed.alpha(fg, 0xAA))
                col.addView(mv)
            }
            val tv = TextView(this)
            tv.text = r.text
            tv.textSize = 14f
            tv.setTag(R.id.nt_grp, "text")
            tv.setTextColor(Feed.alpha(fg, 0xEE))
            tv.maxLines = 20
            tv.ellipsize = TextUtils.TruncateAt.END
            col.addView(tv)
            rowV.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f))
            if (all.size > 1) {
                val rx = TextView(this)
                rx.text = "×"
                rx.textSize = 20f
                rx.setTag(R.id.nt_grp, "title")
                rx.setTextColor(Feed.alpha(fg, 0xCC))
                rx.setPadding(dp(14), dp(4), dp(2), dp(4))
                rx.setOnClickListener {
                    Prefs.hideMsgs(this, listOf(r.key))
                    ActionLog.add(this, "x on one message of " + Feed.label(this, s.packageName) + ": only that message hidden, the rest of the chat stays")
                    TilesWidget.refresh(applicationContext)
                    refresh()
                }
                rowV.addView(rx)
            }
            card.addView(rowV)
        }
    }

    private fun expandedCard(sbn: StatusBarNotification, count: Int): View {
        val n = sbn.notification
        val st = Feed.style(this, sbn.packageName)
        val bg = st.bg(dark)
        val fg = st.fg(dark)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = tileBg(bg, fg, 18)
        card.setPadding(dp(12), dp(10), dp(12), dp(12))
        val clp = LinearLayout.LayoutParams(MATCH, WRAP)
        clp.bottomMargin = dp(8)
        card.layoutParams = clp

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val ic = appIcon(sbn.packageName, 24)
        if (ic != null) head.addView(ic)
        val name = TextView(this)
        val label = Feed.label(this, sbn.packageName)
        name.text = if (count > 1) "$label · $count" else label
        name.textSize = 13f
        name.setTag(R.id.nt_grp, "small")
        name.setTextColor(Feed.alpha(fg, 0xCC))
        name.setPadding(dp(8), 0, 0, 0)
        head.addView(name, LinearLayout.LayoutParams(0, WRAP, 1f))
        val x = TextView(this)
        x.text = "×"
        x.textSize = 26f
        x.setTag(R.id.nt_grp, "title")
        x.setTextColor(fg)
        x.setPadding(dp(14), 0, dp(2), 0)
        x.setOnClickListener {
            // Like swiping it away: hidden for now (apps that re-post, like WhatsApp, cannot bring it back), but not read.
            // A newer message shows again together with the older unread ones. Only THIS chat goes: the other chats of the app stay
            // ("Clear N" under the message hides them all).
            Feed.markDismissed(this, sbn, Feed.handledStamp(sbn))
            ActionLog.add(this, "x on " + Feed.label(this, sbn.packageName) + ": only this chat hidden like a swipe, nothing marked read")
            Feed.cancelKeys(NotifListener.instance, listOf(sbn.key))
            viewing = null
            expanded = null
            TilesWidget.refresh(applicationContext)
            // One tile with several chats of the app: go on to the next chat instead of closing the panel
            val left = if (count > 1 && Prefs.groupMode(this) == 1)
                Feed.items(this, true).filter { it.packageName == sbn.packageName && it.key != sbn.key }
            else emptyList()
            if (left.isNotEmpty()) {
                expanded = left.maxByOrNull { it.postTime }?.key
                refresh()
            } else {
                finish()
            }
        }
        head.addView(x)
        card.addView(head)

        val tt = Feed.title(sbn)
        if (tt.isNotEmpty()) {
            val t = TextView(this)
            t.text = tt
            t.textSize = 16f
            t.setTag(R.id.nt_grp, "title")
            t.setTypeface(null, Typeface.BOLD)
            t.setTextColor(fg)
            t.setPadding(0, dp(8), 0, 0)
            card.addView(t)
        }
        val tx = Feed.fullText(this, sbn)
        addMessageRows(card, sbn, fg)

        // Photo or video sent with the message, shown (and played) here so you do not have to open the app,
        // when the app lets us read it.
        val mediaBox = FrameLayout(this)
        mediaBox.visibility = View.GONE
        val pic = ImageView(this)
        pic.adjustViewBounds = true
        pic.scaleType = ImageView.ScaleType.FIT_CENTER
        pic.maxHeight = dp(280)
        pic.background = rounded(0x22808080, 12)
        pic.clipToOutline = true
        mediaBox.addView(pic, FrameLayout.LayoutParams(MATCH, WRAP))
        val play = TextView(this)
        play.text = "▶"
        play.textSize = 30f
        play.gravity = Gravity.CENTER
        play.setTextColor(0xFFFFFFFF.toInt())
        play.background = rounded(0x99000000.toInt(), 32)
        play.visibility = View.GONE
        mediaBox.addView(play, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER))
        val picLp = LinearLayout.LayoutParams(MATCH, WRAP)
        picLp.topMargin = dp(8)
        card.addView(mediaBox, picLp)
        val hasPhotoWord = Feed.photoHint(this, sbn)
        Thread {
            // Snapchat is tried like every other app now: when it gives a real picture it is shown, when it only gives an icon the note below stays
            val md = Feed.media(this, sbn, 1024)
            val isSnapCard = sbn.packageName == "com.snapchat.android"
            if (md == null && !hasPhotoWord && (isSnapCard || (tt.isEmpty() && tx.isEmpty()))) {
                // The app gave no text and no picture (for example Snapchat, which only sends a short alert, or a
                // "someone is typing" alert that was already replaced): say so instead of showing an empty card.
                runOnUiThread {
                    val ph = TextView(this)
                    ph.text = if (isSnapCard) "👻  Snapchat doesn't share the snap or chat here · tap to open Snapchat"
                    else "💬  The app gave no text for this message · tap to open it"
                    ph.textSize = 14f
                    ph.gravity = Gravity.CENTER
                    ph.setTextColor(fg)
                    ph.setPadding(dp(12), dp(20), dp(12), dp(20))
                    ph.setOnClickListener { open(sbn) }
                    ph.setOnLongClickListener { showDump(sbn); true }
                    mediaBox.removeAllViews()
                    mediaBox.addView(ph, FrameLayout.LayoutParams(MATCH, WRAP))
                    mediaBox.background = rounded(0x22808080, 12)
                    mediaBox.visibility = View.VISIBLE
                }
            }
            if (md == null && hasPhotoWord) {
                // Instagram / Snapchat do not hand the photo to other apps: say so clearly and open the app on tap.
                runOnUiThread {
                    val ph = TextView(this)
                    ph.text = "📷  Photo · tap to view in the app"
                    ph.textSize = 15f
                    ph.gravity = Gravity.CENTER
                    ph.setTextColor(fg)
                    ph.setPadding(dp(12), dp(28), dp(12), dp(28))
                    ph.setOnClickListener { open(sbn) }
                    ph.setOnLongClickListener { showDump(sbn); true }
                    mediaBox.removeAllViews()
                    mediaBox.addView(ph, FrameLayout.LayoutParams(MATCH, WRAP))
                    mediaBox.background = rounded(0x22808080, 12)
                    mediaBox.visibility = View.VISIBLE
                }
            }
            if (md != null) {
                runOnUiThread {
                    if (md.bmp != null) pic.setImageBitmap(md.bmp) else pic.minimumHeight = dp(180)
                    mediaBox.visibility = View.VISIBLE
                    if (!md.isVideo) pic.setOnClickListener { open(sbn) }
                    if (md.isVideo) {
                        play.visibility = View.VISIBLE
                        val tap = View.OnClickListener {
                            val vu = md.videoUri
                            if (vu != null) playVideo(mediaBox, vu, sbn) else openChat(sbn, "Opening the app to play the video")
                        }
                        play.setOnClickListener(tap)
                        pic.setOnClickListener(tap)
                    }
                }
            }
        }.start()

        // One set of buttons per chat: its own Reply box, reply templates and buttons sit right under its message,
        // so with several chats of one app on a tile each chat has its own actions and they act on that chat only.
        fun chatActions(s: StatusBarNotification, first: Boolean) {
            val actions = s.notification.actions?.toList() ?: emptyList()
            val snap = s.packageName == "com.snapchat.android"
            ActionLog.add(
                this,
                "card " + Feed.label(this, s.packageName) + ": tap on card = " + ActionLog.kind(s.notification.contentIntent) + "; buttons: " +
                    (if (actions.isEmpty()) "none" else actions.joinToString(", ") {
                        "'" + it.title + "' (" + ActionLog.kind(it.actionIntent) +
                            (if (it.remoteInputs?.isNotEmpty() == true) ", typing box" + (if (it.remoteInputs?.any { r -> r.allowFreeFormInput } == true) "" else " choices-only") else "") + ")"
                    })
            )
            val reply = actions.firstOrNull { a ->
                a.actionIntent != null && a.remoteInputs?.any { it.allowFreeFormInput } == true
            } ?: (if (snap) actions.firstOrNull { a ->
                a.actionIntent != null && a.remoteInputs?.isNotEmpty() == true
            } else null)

            if (reply != null) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(0, dp(10), 0, 0)
                val et = EditText(this)
                et.hint = "Reply…"
                et.setHintTextColor(Feed.alpha(fg, 0x99))
                et.setTextColor(fg)
                et.textSize = 14f
                et.setTag(R.id.nt_grp, "buttons")
                et.maxLines = 3
                et.background = rounded(if (dark) 0x33FFFFFF else 0xAAFFFFFF.toInt(), 12)
                et.setPadding(dp(12), dp(10), dp(12), dp(10))
                row.addView(et, LinearLayout.LayoutParams(0, WRAP, 1f))
                // Opened with the reply arrow of a compact row: put the cursor in this chat's Reply box and show the keyboard
                if (intent?.getBooleanExtra("reply", false) == true && expanded == s.key) {
                    et.post {
                        et.requestFocus()
                        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
                    }
                }
                val send = pill("Send", fg, bg, true) { sendReply(reply, et, s) }
                val slp = LinearLayout.LayoutParams(WRAP, WRAP)
                slp.marginStart = dp(8)
                row.addView(send, slp)
                // Reply templates: tap one to put it in the box (nothing is sent until you tap Send).
                val tpls = Prefs.replyTemplates(this)
                if (tpls.isNotEmpty()) {
                    val tplBar = LinearLayout(this)
                    tplBar.orientation = LinearLayout.HORIZONTAL
                    tplBar.setPadding(0, dp(10), 0, 0)
                    for (t in tpls) {
                        val lp = LinearLayout.LayoutParams(WRAP, WRAP)
                        lp.marginEnd = dp(6)
                        tplBar.addView(pill(t, fg, bg, false) {
                            et.setText(t)
                            et.setSelection(et.text.length)
                            et.requestFocus()
                        }, lp)
                    }
                    val tplScroll = android.widget.HorizontalScrollView(this)
                    tplScroll.isHorizontalScrollBarEnabled = false
                    tplScroll.addView(tplBar)
                    card.addView(tplScroll)
                }
                card.addView(row)
            }

            val others = actions.filter {
                it !== reply && it.actionIntent != null &&
                    (it.remoteInputs == null || it.remoteInputs.isEmpty())
            }.take(3)

            val bar = LinearLayout(this)
            bar.orientation = LinearLayout.HORIZONTAL
            bar.setPadding(0, dp(10), 0, 0)
            val blp = { LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(6) } }
            // The buttons under a message. Their order and which are shown is chosen in Settings > Message buttons
            // (or they sort themselves by how often each is used).
            val hasRead = actions.any { a -> a.title.toString().lowercase().let { it.contains("read") && !it.contains("unread") } }
            val adders = HashMap<String, () -> Unit>()
            // Snapchat: View / Reply / Open all only open Snapchat, so one honest button.
            adders["app"] = {
                if (!snap) {
                    for (a in others) {
                        bar.addView(pill(a.title.toString(), fg, bg, false) { Prefs.countBtnUse(this, "app"); runAction(s, a) }, blp())
                    }
                }
            }
            // Apps like Teams give no "Mark as read" button of their own: offer one here (hides this chat, like the app's own button would).
            adders["read"] = {
                if (!snap && !hasRead) {
                    bar.addView(pill("Mark as read", fg, bg, false) {
                        Prefs.countBtnUse(this, "read")
                        ActionLog.add(this, "Mark as read (own button) on " + Feed.label(this, s.packageName) + ": chat marked done and hidden")
                        Feed.markDone(this, s, maxOf(Feed.handledStamp(s), System.currentTimeMillis()) + 4000)
                        Feed.markReadSticky(this, s)
                        dismissFromShade(s, 800L)
                        if (viewing?.key == s.key) viewing = null
                        expanded = null
                        TilesWidget.refresh(applicationContext)
                        finish()
                    }, blp())
                }
            }
            adders["snooze"] = { bar.addView(pill("Snooze", fg, bg, false) { Prefs.countBtnUse(this, "snooze"); snoozeDialog(s) }, blp()) }
            adders["mute"] = {
                if (Feed.chatKey(s) != null) {
                    bar.addView(pill("Mute chat", fg, bg, false) { Prefs.countBtnUse(this, "mute"); muteChatDialog(s) }, blp())
                }
            }
            adders["open"] = { bar.addView(pill(if (snap) "Open Snapchat" else "Open", fg, bg, false) { Prefs.countBtnUse(this, "open"); open(s) }, blp()) }
            adders["clear"] = {
                if (first && count > 1) {
                    bar.addView(pill("Clear $count", fg, bg, false) { Prefs.countBtnUse(this, "clear"); clearApp(s.packageName) }, blp())
                }
            }
            val hiddenBtns = Prefs.cardBtnHidden(this)
            for (k in Prefs.cardBtnOrder(this)) {
                if (k in hiddenBtns) continue
                val before = bar.childCount
                adders[k]?.invoke()
                for (n in before until bar.childCount) bar.getChildAt(n).setOnLongClickListener { arrangeButton(k); true }
            }

            // In a sideways scroll like the shortcuts row: a long row of buttons never squeezes one into "Mar / k as / read"
            val barScroll = android.widget.HorizontalScrollView(this)
            barScroll.isHorizontalScrollBarEnabled = false
            barScroll.addView(bar)
            card.addView(barScroll)
        }
        chatActions(sbn, true)

        // One tile per app: also show the other chats of this app here, newest first (tap a name to open that chat).
        if (Prefs.groupMode(this) == 1) {
            val siblings = Feed.items(this, true)
                .filter { it.packageName == sbn.packageName && it.key != sbn.key }
                .sortedByDescending { it.postTime }
            for (o in siblings) {
                val line = View(this)
                line.setBackgroundColor(Feed.alpha(fg, 0x33))
                val llp = LinearLayout.LayoutParams(MATCH, dp(1))
                llp.topMargin = dp(12)
                card.addView(line, llp)
                val oh = LinearLayout(this)
                oh.orientation = LinearLayout.HORIZONTAL
                oh.gravity = Gravity.CENTER_VERTICAL
                oh.setPadding(0, dp(10), 0, 0)
                val ot = TextView(this)
                ot.text = (Feed.title(o).ifEmpty { Feed.label(this, o.packageName) }) + "  ›"
                ot.textSize = 16f
                ot.setTag(R.id.nt_grp, "title")
                ot.setTypeface(null, Typeface.BOLD)
                ot.setTextColor(fg)
                ot.setOnClickListener { expanded = o.key; refresh() }
                oh.addView(ot, LinearLayout.LayoutParams(0, WRAP, 1f))
                // x: hides just this chat (the others of the app stay)
                val ox = TextView(this)
                ox.text = "×"
                ox.textSize = 22f
                ox.setTag(R.id.nt_grp, "title")
                ox.setTextColor(fg)
                ox.setPadding(dp(14), 0, dp(2), 0)
                ox.setOnClickListener {
                    Feed.markDismissed(this, o, Feed.handledStamp(o))
                    ActionLog.add(this, "x on one chat of " + Feed.label(this, o.packageName) + ": only that chat hidden like a swipe, nothing marked read")
                    Feed.cancelKeys(NotifListener.instance, listOf(o.key))
                    TilesWidget.refresh(applicationContext)
                    refresh()
                }
                oh.addView(ox)
                card.addView(oh)
                addMessageRows(card, o, fg)
                chatActions(o, false)
            }
        }
        // Shortcuts that belong to this app (add them in Settings > Apps, or with the + here). Long-press one to remove it.
        val scBar = LinearLayout(this)
        scBar.orientation = LinearLayout.HORIZONTAL
        scBar.setPadding(0, dp(6), 0, 0)
        val pkgNow = sbn.packageName
        for ((idx, sc) in Prefs.appShortcuts(this, pkgNow).withIndex()) {
            val b = pill(sc.name, fg, bg, false) { QuickActivity.go(this, sc); finish() }
            b.setOnLongClickListener {
                android.app.AlertDialog.Builder(this).setMessage("Remove shortcut \"" + sc.name + "\"?")
                    .setPositiveButton("Remove") { _, _ -> Prefs.removeAppShortcut(this, pkgNow, idx); b.visibility = View.GONE }
                    .setNegativeButton("Cancel", null).show()
                true
            }
            scBar.addView(b, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(6) })
        }
        scBar.addView(pill("＋ Shortcut", fg, bg, false) {
            startActivity(Intent(this, QuickActivity::class.java).putExtra("for_pkg", pkgNow).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(6) })
        val scScroll = android.widget.HorizontalScrollView(this)
        scScroll.isHorizontalScrollBarEnabled = false
        scScroll.addView(scBar)
        card.addView(scScroll)
        return card
    }

    // Snooze one chat: it leaves the widget and the panel for a while and comes back by itself (still in the phone's shade).
    private fun snoozeDialog(sbn: StatusBarNotification) {
        val names = arrayOf("15 minutes", "1 hour", "3 hours", "Until tomorrow 8:00")
        android.app.AlertDialog.Builder(this).setTitle("Snooze this chat")
            .setItems(names) { _, which ->
                val until = when (which) {
                    0 -> System.currentTimeMillis() + 15 * 60000L
                    1 -> System.currentTimeMillis() + 60 * 60000L
                    2 -> System.currentTimeMillis() + 180 * 60000L
                    else -> Extras.nextAt(8 * 60)
                }
                Feed.snoozeChat(this, sbn, until)
                ActionLog.add(this, "Snooze on " + Feed.label(this, sbn.packageName) + ": chat hidden until " + Extras.fmtTime(until))
                if (viewing?.key == sbn.key) viewing = null
                expanded = null
                TilesWidget.refresh(applicationContext)
                finish()
            }
            .setNegativeButton("Cancel", null).show()
    }

    // Mute one chat for good (until you unmute it in Settings > Messages > Filters & limits).
    private fun muteChatDialog(sbn: StatusBarNotification) {
        val key = Feed.chatKey(sbn) ?: return
        android.app.AlertDialog.Builder(this)
            .setMessage("Mute \"" + Feed.title(sbn) + "\"? It will no longer show on the widget or here. Other chats of this app are not affected. You can unmute it in Settings > Messages > Filters & limits.")
            .setPositiveButton("Mute") { _, _ ->
                Prefs.setChatMuted(this, key, true)
                ActionLog.add(this, "Mute chat on " + Feed.label(this, sbn.packageName) + ": this chat is hidden until unmuted in Settings")
                if (viewing?.key == sbn.key) viewing = null
                expanded = null
                TilesWidget.refresh(applicationContext)
                finish()
            }
            .setNegativeButton("Cancel", null).show()
    }

    // Long press on the photo box: what the app offers in its notification (to see whether it gives any picture).
    private fun showDump(sbn: StatusBarNotification) {
        val tv = TextView(this)
        tv.text = Feed.debugDump(sbn)
        tv.typeface = Typeface.MONOSPACE
        tv.textSize = 12f
        tv.setTextIsSelectable(true)
        tv.setPadding(dp(20), dp(12), dp(20), dp(12))
        val sv = android.widget.ScrollView(this)
        sv.addView(tv)
        android.app.AlertDialog.Builder(this).setTitle("What this app gives").setView(sv)
            .setPositiveButton("Close", null).show()
    }

    private fun sendReply(a: Notification.Action, et: EditText, target: StatusBarNotification? = null) {
        val msg = et.text.toString().trim()
        if (msg.isEmpty()) {
            toast("Type a reply first")
            return
        }
        val inputs = a.remoteInputs ?: return
        val results = Bundle()
        for (ri in inputs) results.putCharSequence(ri.resultKey, msg)
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, results)
        RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
        try {
            a.actionIntent.send(this, 0, intent)
            ActionLog.add(this, "Send: reply handed to the app ('" + a.title + "'); the app gives no answer whether it arrived")
            et.setText("")
            // No pop-up toast (it stayed on screen for seconds): a short "Sent ✓" in the reply box instead.
            val oldHint = et.hint
            et.hint = "Sent ✓"
            et.postDelayed({ et.hint = oldHint }, 1200)
            val v = target ?: viewing
            if (v != null) Feed.rememberSent(v, msg)
            if (v != null && Prefs.countReply(this)) {
                // Everything in this chat up to now counts as answered: the app's "you replied" re-post carries only
                // messages up to now, so it stays hidden; only a message that arrives later shows again.
                val until = maxOf(Feed.handledStamp(v), System.currentTimeMillis()) +
                    (if (Feed.hasMessages(v)) 10000L else 60000L)
                Feed.markDone(this, v, until)
                dismissFromShade(v, 1500L)
                sweepEcho(v.key)
                viewing = null
                expanded = null
                refresh()
                TilesWidget.refresh(applicationContext)
            }
            // The panel closes by itself once the reply is sent.
            finish()
        } catch (e: PendingIntent.CanceledException) {
            ActionLog.add(this, "Send FAILED: the app's reply button expired (" + e.javaClass.simpleName + ")")
            toast("Couldn't send. Open the app to reply.")
        }
    }

    // Apps re-post the chat a few seconds after a reply (with our own reply inside). Remove that copy again, but only
    // when its newest message is ours, so a real new message from the other person is never swept away.
    private fun sweepEcho(key: String) {
        val app = applicationContext
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        for (d in longArrayOf(1500L, 5000L, 12000L, 30000L)) {
            h.postDelayed({
                val svc = NotifListener.instance ?: return@postDelayed
                val n = try {
                    svc.activeNotifications?.firstOrNull { it.key == key }
                } catch (e: Exception) {
                    null
                }
                if (n != null && n.isClearable && Prefs.dismissHandled(app) &&
                    Feed.newestTs(n) <= Feed.handledUntil(app, n)
                ) {
                    Feed.cancelKeys(svc, listOf(key))
                }
                TilesWidget.refresh(app)
            }, d)
        }
    }

    private fun balOptions(): Bundle? {
        if (Build.VERSION.SDK_INT < 34) return null
        return try {
            val o = ActivityOptions.makeBasic()
            ActivityOptions::class.java
                .getMethod("setPendingIntentBackgroundActivityStartMode", Int::class.javaPrimitiveType)
                .invoke(o, 1)
            o.toBundle()
        } catch (e: Throwable) {
            null
        }
    }

    private fun fire(pi: PendingIntent): Boolean = try {
        pi.send(this, 0, null, null, null, null, balOptions())
        true
    } catch (e: PendingIntent.CanceledException) {
        false
    }

    // Snapchat's own buttons only work while Snapchat is already running (that is why View / Reply / Open did nothing).
    // So: start Snapchat first, then send the chat / button a moment later.
    private fun openSnapchat(sbn: StatusBarNotification, pi: PendingIntent?) {
        try {
            packageManager.getLaunchIntentForPackage(sbn.packageName)
                ?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        } catch (e: Exception) {
        }
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        val target = pi ?: sbn.notification.contentIntent
        if (target == null) {
            ActionLog.add(this, "Snapchat: started the app; Snapchat gave nothing to send to the chat")
            return
        }
        ActionLog.add(this, "Snapchat: started the app, sending its " + (if (pi == null) "chat" else "button") + " (" + ActionLog.kind(target) + ") after 0.9 s and 3.5 s")
        val opts = balOptions()
        val app = applicationContext
        for (d in longArrayOf(900L, 3500L)) {
            h.postDelayed({
                try {
                    target.send(app, 0, null, null, null, null, opts)
                    ActionLog.add(app, "Snapchat: sent to Snapchat OK after " + (d / 1000.0) + " s (if nothing opened, Snapchat ignored it)")
                } catch (e: Exception) {
                    ActionLog.add(app, "Snapchat: sending FAILED: " + e.javaClass.simpleName + " " + (e.message ?: ""))
                }
            }, d)
        }
    }

    private fun runAction(sbn: StatusBarNotification, a: Notification.Action) {
        val title = a.title.toString().lowercase()
        if (sbn.packageName == "com.snapchat.android" && !(title.contains("read") && !title.contains("unread"))) {
            if (Prefs.countRead(this)) {
                Feed.markDone(this, sbn, Feed.handledStamp(sbn))
                dismissFromShade(sbn, 4000L)
            }
            viewing = null
            openSnapchat(sbn, a.actionIntent)
            finish()
            return
        }
        val pi = a.actionIntent
        val fired = fire(pi)
        ActionLog.add(this, "Button '" + a.title + "' on " + Feed.label(this, sbn.packageName) + " (" + ActionLog.kind(pi) + "): " + (if (fired) "sent" else "FAILED, the button expired"))
        val isRead = title.contains("read") && !title.contains("unread")
        if (isRead) {
            // The app's own "Mark as read": whatever the app does with it (it may only open its screen, or the button may have
            // expired), it counts as opened and read here, and the same notification re-posted by the app stays hidden.
            Feed.markDone(this, sbn, maxOf(Feed.handledStamp(sbn), System.currentTimeMillis()) + 4000)
            Feed.markReadSticky(this, sbn)
            ActionLog.add(this, "Mark as read on " + Feed.label(this, sbn.packageName) + ": counted as opened and read, repeats of it stay hidden")
            dismissFromShade(sbn, 800L)
            if (viewing?.key == sbn.key) viewing = null
            expanded = null
            TilesWidget.refresh(applicationContext)
            finish()
            return
        }
        if (!fired) {
            toast("That action expired, opening the app instead")
            open(sbn)
            return
        }
        if (pi.isActivity) {
            finish()
            return
        }
        val t = a.title.toString().lowercase()
        if (t.contains("read") && !t.contains("unread")) {
            // "Mark as read" from the app's own button: handled here as well.
            Feed.markDone(this, sbn, maxOf(Feed.handledStamp(sbn), System.currentTimeMillis()) + 4000)
            dismissFromShade(sbn, 800L)
            if (viewing?.key == sbn.key) viewing = null
            expanded = null
            TilesWidget.refresh(applicationContext)
            finish()
            return
        }
        if (t.contains("view") || t.contains("open") || t.contains("play") || t.contains("watch")) {
            open(sbn)
            return
        }
        // Any other quick action (Like, ...) is done: close the panel.
        finish()
    }

    private fun open(sbn: StatusBarNotification) {
        if (Prefs.countRead(this)) {
            Feed.markDone(this, sbn, Feed.handledStamp(sbn))
            Feed.markReadSticky(this, sbn)
            dismissFromShade(sbn, if (sbn.packageName == "com.snapchat.android") 4000L else 1500L)
        }
        viewing = null
        if (sbn.packageName == "com.snapchat.android") {
            openSnapchat(sbn, null)
            finish()
            return
        }
        try {
            val pi = sbn.notification.contentIntent
            if (pi != null) {
                val opened = fire(pi)
                ActionLog.add(this, "Open " + Feed.label(this, sbn.packageName) + " (" + ActionLog.kind(pi) + "): " + (if (opened) "sent" else "FAILED, the chat link expired"))
                if (!opened) toast("Couldn't open")
                if ((sbn.notification.flags and Notification.FLAG_AUTO_CANCEL) != 0) {
                    Feed.cancelKeys(NotifListener.instance, listOf(sbn.key))
                }
            } else {
                packageManager.getLaunchIntentForPackage(sbn.packageName)?.let { startActivity(it) }
            }
        } catch (e: Exception) {
        }
        finish()
    }

    private fun clearApp(pkg: String) {
        val svc = NotifListener.instance ?: return
        val keys = Feed.items(this, true).filter { it.packageName == pkg && it.isClearable }
            .map { it.key }.toTypedArray()
        expanded = null
        if (keys.isNotEmpty()) Feed.cancelKeys(svc, keys.toList())
    }

    private fun clearAll() {
        val svc = NotifListener.instance ?: return
        val keys = Feed.items(this, true).filter { it.isClearable }.map { it.key }.toTypedArray()
        if (keys.isNotEmpty()) Feed.cancelKeys(svc, keys.toList())
    }

    private var lastToast: Toast? = null

    private fun toast(m: String) {
        lastToast?.cancel()
        lastToast = Toast.makeText(this, m, Toast.LENGTH_SHORT).also { it.show() }
    }

    private fun arrangeButton(key: String) {
        android.app.AlertDialog.Builder(this)
            .setTitle(Prefs.CARD_BTNS.first { it.first == key }.second)
            .setItems(arrayOf("Move left", "Move right", "Move to start", "Hide")) { _, w ->
                if (w == 3) Prefs.setCardBtnHidden(this, Prefs.cardBtnHidden(this) + key)
                else {
                    val order = Prefs.cardBtnOrder(this).toMutableList()
                    val shown = order.filter { it !in Prefs.cardBtnHidden(this) }
                    val at = shown.indexOf(key)
                    val to = when (w) { 0 -> at - 1; 1 -> at + 1; else -> 0 }.coerceIn(0, shown.size - 1)
                    val target = order.indexOf(shown[to])
                    order.remove(key)
                    order.add(target, key)
                    Prefs.setCardBtnAuto(this, false)
                    Prefs.setCardBtnOrder(this, order)
                }
                recreate()
            }
            .show()
    }
}

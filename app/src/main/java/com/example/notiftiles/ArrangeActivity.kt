package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/**
 * Arrange & resize: drag the sections of the widget (top row, fast dial, shortcuts row, Inbox row) and the items of the
 * top row (clock, weather, date, Where to?) into the order you want, hide them, and make each section bigger or smaller.
 * Also drag the apps into your own tile order. The widget on the home screen is the live preview.
 */
class ArrangeActivity : Activity() {

    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private lateinit var scroll: ScrollView
    private lateinit var col: LinearLayout
    private lateinit var live: LivePreview
    // Which undo list this screen writes to: Settings' (opened from Settings) or the pencil's (the default)
    private val scope: String get() = intent.getStringExtra("scope") ?: Prefs.SCOPE_PENCIL
    private lateinit var tracker: ChangeTracker
    private lateinit var undoBar: UndoBar

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scroll = ScrollView(this)
        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(32))
        scroll.addView(col)
        live = LivePreview(this)
        val screen = live.wrap(scroll)
        tracker = ChangeTracker(this, scope) { if (::undoBar.isInitialized) undoBar.refresh() }
        undoBar = UndoBar(this, scope, tracker) { rebuild() }
        UndoBar.pin(screen, undoBar)
        setContentView(screen)
        build()
    }

    override fun onResume() {
        super.onResume()
        live.start()
        tracker.start()
        undoBar.refresh()
    }

    override fun onPause() {
        tracker.stop()
        live.stop()
        super.onPause()
    }

    private fun redraw() {
        TilesWidget.rebuildAll(applicationContext)
    }

    private fun rebuild() {
        val y = scroll.scrollY
        col.removeAllViews()
        build()
        scroll.post { scroll.scrollTo(0, y) }
    }

    private fun title(t: String, size: Float, top: Int) = TextView(this).apply {
        text = t
        textSize = size
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(top), 0, dp(4))
    }

    private fun hint(t: String) = TextView(this).apply {
        text = t
        textSize = 13f
        alpha = 0.7f
        setPadding(0, dp(2), 0, dp(6))
    }

    private fun build() {
        col.addView(title("Arrange & resize the widget", 20f, 0))
        col.addView(hint("Hold the ☰ handle of a row and drag it up or down. The widget on your home screen follows at once. Switches hide a part, sliders make a part bigger or smaller (100% = as before)."))
        val moveBtn = Button(this)
        moveBtn.text = "Move items (drag every item to any place)…"
        moveBtn.setOnClickListener { startActivity(Intent(this, MoveActivity::class.java).putExtra("scope", scope)) }
        col.addView(moveBtn, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })

        // ---- Merged widgets: merge the fast dial, hide + circles / rows, look of the merged shape (same panel as in Settings)
        col.addView(title("Merged widgets", 18f, 12))
        col.addView(hint("Merge the fast dial and icons into one shape, hide the + circles or the whole fast-dial row, and give the merged shape its own colour and shape."))
        MergedUi.addTo(this, col, { }, { rebuild() })

        val free = Prefs.freeOn(this)
        if (free) addFreeSection()

        // ---- 1. Sections of the widget (rows layout only)
        if (!free) {
        col.addView(title("Sections (top to bottom)", 16f, 16))
        col.addView(hint("The message tiles always fill the space under these sections. (Once you have moved an item with Move, items sit where you put them and these sections are not used; Move > 'Back to the old rows layout' brings them back.)"))
        val names = mapOf("top" to "Top row (clock, weather, date, Where to?)", "dial" to "Fast-dial circles",
            "quick" to "Shortcuts row", "head" to "Inbox row (title, mic, + Note, Clear all, gear)")
        col.addView(dragList(Prefs.blockOrder(this), { key ->
            val box = LinearLayout(this)
            box.orientation = LinearLayout.VERTICAL
            val head = LinearLayout(this)
            head.orientation = LinearLayout.HORIZONTAL
            head.gravity = Gravity.CENTER_VERTICAL
            val name = TextView(this)
            name.text = names[key]
            name.textSize = 15f
            head.addView(name, LinearLayout.LayoutParams(0, WRAP, 1f))
            when (key) {
                "dial" -> head.addView(smallSwitch(Prefs.show(this, "dial")) { Prefs.setShow(this, "dial", it); redraw() })
                "quick" -> head.addView(smallSwitch(Prefs.quickOn(this)) { Prefs.setQuickOn(this, it); redraw() })
            }
            box.addView(head)
            box.addView(sizeBar(Prefs.blockScale(this, key), 50, 200, "Whole section size") { Prefs.setBlockScale(this, key, it) })
            box
        }) { l -> Prefs.setBlockOrder(this, l); redraw(); rebuild() })
        }

        // ---- Every item: show / hide, size and colour of each one on its own
        col.addView(title("Every item", 16f, 20))
        col.addView(hint("Each item has its own size (100% = as before); circles, shapes and boxes also have Shape width / Shape height sliders that stretch only the shape, not the text. Switches hide an item. Tap Colour to change it (Auto = the normal colour)."))
        // key, label, show getter/setter (null = no switch), colour key (null = none)
        class Spec(val key: String, val label: String, val on: (() -> Boolean)?, val setOn: ((Boolean) -> Unit)?, val color: String?)
        fun hdr(k: String, label: String, color: String?) =
            Spec(k, label, { Prefs.showItem(this, k) }, { v -> Prefs.setShowItem(this, k, v) }, color)
        fun top(k: String, shown: String, label: String, color: String?) =
            Spec(k, label, { Prefs.show(this, shown) }, { v -> Prefs.setShow(this, shown, v) }, color)
        val specs = ArrayList<Pair<String, List<Spec>>>()
        specs.add("Top row" to listOf(
            top("w_clock", "clock", "Clock", "clock"), top("w_weather", "weather", "Weather", "weather"),
            top("w_date", "date", "Date", "date"), Spec("w_merge", "Merged shape", null, null, "merge"),
            top("w_where", "maps", "Where to? box", "where"), hdr("w_music", "Music tile (song, play, search)", "music")))
        specs.add("Fast-dial circles" to (0 until Prefs.DIAL_SLOTS).map { Spec("d$it", "Circle ${it + 1}", null, null, null) })
        specs.add("Shortcuts row circles" to (0 until Prefs.QUICK_SLOTS).map { Spec("q$it", "Circle ${it + 1}", null, null, null) })
        specs.add("Inbox row" to listOf(
            hdr("w_title", "Title (Inbox)", "title"), hdr("w_count", "Count badge", null), hdr("w_mic", "Mic", "mic"),
            hdr("w_note", "+ Note", "note"), hdr("w_clear", "Clear all", "clear"), hdr("w_gear", "Settings gear", "gear"),
            Spec("w_edit", "Pencil ✎ (opens this screen)", { Prefs.editBtn(this) }, { v -> Prefs.setEditBtn(this, v) }, "edit"),
            Spec("w_refresh", "Refresh icon", { Prefs.refreshShow(this) }, { v -> Prefs.setRefreshShow(this, v) }, "refresh")))
        fun isBoxKey(k: String) = k in setOf("w_clock", "w_weather", "w_date", "w_merge") || k.startsWith("d") || k.startsWith("q")
        for ((groupName, list) in specs) {
            col.addView(title(groupName, 14f, 12))
            val gKey = groupName.replace(Regex("[^A-Za-z0-9]"), "_")
            val matching = list.size > 1 && Prefs.matchRow(this, gKey)
            // kind: 0 = size, 1 = shape width, 2 = shape height. While "same size" is on, the change goes to every item of the row.
            fun spread(kind: Int, v: Int) {
                if (!Prefs.matchRow(this, gKey)) return
                for (o in list) {
                    when (kind) {
                        0 -> Prefs.setItemScale(this, o.key, v)
                        1 -> if (isBoxKey(o.key)) Prefs.setItemW(this, o.key, v)
                        else -> if (isBoxKey(o.key) || o.key == "w_where") Prefs.setItemH(this, o.key, v)
                    }
                }
            }
            val after: (() -> Unit)? = if (matching) ({ rebuild() }) else null
            if (list.size > 1) {
                val cb = android.widget.CheckBox(this)
                cb.text = "Same size for every item in this row (matches \"" + list[0].label + "\")"
                cb.isChecked = matching
                cb.setOnCheckedChangeListener { _, v ->
                    Prefs.setMatchRow(this, gKey, v)
                    if (v) {
                        // Match the whole row to its first item now, so the sliders below agree at once.
                        val first = list[0].key
                        spread(0, Prefs.itemScale(this, first))
                        if (isBoxKey(first)) { spread(1, Prefs.itemW(this, first)); spread(2, Prefs.itemH(this, first)) }
                        redraw()
                    }
                    rebuild()
                }
                col.addView(cb)
            }
            for (sp in list) {
                val box = LinearLayout(this)
                box.orientation = LinearLayout.VERTICAL
                val rowTop = LinearLayout(this)
                rowTop.orientation = LinearLayout.HORIZONTAL
                rowTop.gravity = Gravity.CENTER_VERTICAL
                val nm = TextView(this)
                nm.text = sp.label
                nm.textSize = 15f
                rowTop.addView(nm, LinearLayout.LayoutParams(0, WRAP, 1f))
                if (sp.color != null) {
                    val cb = TextView(this)
                    cb.text = "Colour"
                    cb.textSize = 13f
                    cb.setPadding(dp(12), dp(8), dp(12), dp(8))
                    val cd = GradientDrawable()
                    cd.cornerRadius = dp(8).toFloat()
                    cd.setStroke(dp(1), 0x66888888)
                    val cur = Prefs.partColor(this, sp.color)
                    if (cur != 0) { cd.setColor(cur); cb.setTextColor(0xFF000000.toInt() or (cur.inv() and 0xFFFFFF)) }
                    cb.background = cd
                    cb.setOnClickListener {
                        ColorPicker.show(this, sp.label, Prefs.partColor(this, sp.color), true) { v ->
                            Prefs.setPartColor(this, sp.color, v); redraw(); rebuild()
                        }
                    }
                    rowTop.addView(cb)
                }
                if (sp.on != null && sp.setOn != null) rowTop.addView(smallSwitch(sp.on.invoke()) { sp.setOn.invoke(it); redraw() })
                box.addView(rowTop)
                box.addView(sizeBar(Prefs.itemScale(this, sp.key), 50, 250, "Size", after) { Prefs.setItemScale(this, sp.key, it); spread(0, it) })
                val isBox = sp.key in setOf("w_clock", "w_weather", "w_date", "w_merge") || sp.key.startsWith("d") || sp.key.startsWith("q")
                if (isBox || sp.key == "w_music") box.addView(sizeBar(Prefs.itemW(this, sp.key), 50, 250, if (sp.key == "w_music") "Tile width" else "Shape width only (text size stays)", after) { Prefs.setItemW(this, sp.key, it); spread(1, it) })
                if (sp.key == "w_music") {
                    val bgRow = LinearLayout(this)
                    bgRow.orientation = LinearLayout.HORIZONTAL
                    bgRow.gravity = Gravity.CENTER_VERTICAL
                    bgRow.addView(TextView(this).apply { text = "Background (off = no background)"; textSize = 13f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    bgRow.addView(smallSwitch(Prefs.musicBg(this)) { Prefs.setMusicBg(this, it); redraw() })
                    box.addView(bgRow)
                    val leftRow = LinearLayout(this)
                    leftRow.orientation = LinearLayout.HORIZONTAL
                    leftRow.gravity = Gravity.CENTER_VERTICAL
                    leftRow.addView(TextView(this).apply { text = "Song and buttons to the left (off = centred)"; textSize = 13f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    leftRow.addView(smallSwitch(Prefs.musicLeft(this)) { Prefs.setMusicLeft(this, it); redraw() })
                    box.addView(leftRow)
                    val idleRow = LinearLayout(this)
                    idleRow.orientation = LinearLayout.HORIZONTAL
                    idleRow.gravity = Gravity.CENTER_VERTICAL
                    idleRow.addView(TextView(this).apply { text = "Hide the tile when nothing is playing"; textSize = 13f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    idleRow.addView(smallSwitch(Prefs.musicHideIdle(this)) { Prefs.setMusicHideIdle(this, it); redraw() })
                    box.addView(idleRow)
                    val pausedRow = LinearLayout(this)
                    pausedRow.orientation = LinearLayout.HORIZONTAL
                    pausedRow.gravity = Gravity.CENTER_VERTICAL
                    pausedRow.addView(TextView(this).apply { text = "Hide it while the song is paused too (shows only while playing)"; textSize = 13f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    pausedRow.addView(smallSwitch(Prefs.musicHidePaused(this)) { Prefs.setMusicHidePaused(this, it); redraw() })
                    box.addView(pausedRow)
                    val autoRow = LinearLayout(this)
                    autoRow.orientation = LinearLayout.HORIZONTAL
                    autoRow.gravity = Gravity.CENTER_VERTICAL
                    autoRow.addView(TextView(this).apply { text = "Messages start right under the last item on show (no empty gap; moves with the music tile)"; textSize = 13f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    autoRow.addView(smallSwitch(Prefs.messagesAuto(this)) { Prefs.setMessagesAuto(this, it); redraw() })
                    box.addView(autoRow)
                    val appRow = LinearLayout(this)
                    appRow.orientation = LinearLayout.HORIZONTAL
                    appRow.gravity = Gravity.CENTER_VERTICAL
                    appRow.addView(TextView(this).apply { text = "Small icon of the playing app before the song"; textSize = 13f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    appRow.addView(smallSwitch(Prefs.musicAppIcon(this)) { Prefs.setMusicAppIcon(this, it); redraw() })
                    box.addView(appRow)
                    val siRow = LinearLayout(this)
                    siRow.orientation = LinearLayout.HORIZONTAL
                    siRow.gravity = Gravity.CENTER_VERTICAL
                    siRow.addView(TextView(this).apply { text = "Show the search icon"; textSize = 13f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    siRow.addView(smallSwitch(Prefs.musicSearchIcon(this)) { Prefs.setMusicSearchIcon(this, it); redraw() })
                    box.addView(siRow)
                    val sRow = LinearLayout(this)
                    sRow.orientation = LinearLayout.HORIZONTAL
                    sRow.gravity = Gravity.CENTER_VERTICAL
                    sRow.addView(TextView(this).apply { text = "Search icon: type in a box here first (off = open the playing app's own search)"; textSize = 13f }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    sRow.addView(smallSwitch(Prefs.musicSearchBox(this)) { Prefs.setMusicSearchBox(this, it); redraw() })
                    box.addView(sRow)
                    // Why the search button opens what it opens (for the playing app; filled in once the tile has drawn)
                    val sp = getSharedPreferences("nt", MODE_PRIVATE)
                    box.addView(TextView(this).apply {
                        text = "Search now: " + (sp.getString("music_search_why_sc", null) ?: "not checked yet") +
                            "\nFallback: " + (sp.getString("music_search_why", null) ?: "not used yet")
                        textSize = 12f
                    })
                    // The search log: each step for each app, kept until cleared; saved as a file you can open
                    val saveLogBtn = Button(this)
                    saveLogBtn.text = "Save search log to Downloads"
                    saveLogBtn.setOnClickListener {
                        val ok = Music.saveLog(this)
                        android.widget.Toast.makeText(this, if (ok) "Saved: Downloads/notiftiles_search_log.txt" else "Could not save the log", android.widget.Toast.LENGTH_LONG).show()
                    }
                    box.addView(saveLogBtn)
                    val clearLogBtn = Button(this)
                    clearLogBtn.text = "Clear search log, then tap the search icon again"
                    clearLogBtn.setOnClickListener {
                        Music.clearLog(this)
                        android.widget.Toast.makeText(this, "Cleared. Tap the search icon, then save the log.", android.widget.Toast.LENGTH_LONG).show()
                    }
                    box.addView(clearLogBtn)
                    // The launcher starts an app's Search item only for the home app, so NotifTiles is chosen as home here
                    val homeBtn = Button(this)
                    homeBtn.text = if (Music.isHome(this)) "NotifTiles is the home app (search uses each app's own Search)"
                        else "Make NotifTiles the home app (search uses each app's own Search)"
                    homeBtn.setOnClickListener {
                        if (!Music.isHome(this)) try {
                            startActivity(getSystemService(android.app.role.RoleManager::class.java)
                                .createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME))
                        } catch (e: Throwable) {
                        }
                    }
                    box.addView(homeBtn)
                    // Button icons: one panel to pick the look of all buttons, or an icon for each button
                    val iconBtn = Button(this)
                    iconBtn.text = "Button icons: " + Music.STYLE_NAMES[Prefs.musicIconStyle(this)].substringBefore("  ") + "  ›  choose"
                    iconBtn.isAllCaps = false
                    iconBtn.setOnClickListener { musicIconPanel() }
                    box.addView(iconBtn)
                    // Opacity and colour are always here; they show when Background is on
                    if (!Prefs.musicBg(this)) box.addView(hint("Background is off: switch it on above to see the opacity and the colour."))
                    box.addView(sizeBar(Prefs.musicBgAlpha(this), 0, 100, "Background opacity %", after) { Prefs.setMusicBgAlpha(this, it) })
                    val bgc = Button(this)
                    bgc.text = "Background colour"
                    bgc.isAllCaps = false
                    bgc.setOnClickListener {
                        ColorPicker.show(this, "Music tile background", Prefs.musicBgColor(this), true) { v ->
                            Prefs.setMusicBgColor(this, v); redraw(); rebuild()
                        }
                    }
                    box.addView(bgc)
                }
                if (sp.key == "w_where") box.addView(if (free) freeWhereWidthBar() else whereWidthBar())
                if (isBox || sp.key == "w_where") box.addView(sizeBar(Prefs.itemH(this, sp.key), 50, 250, "Shape height only (text size stays)", after) { Prefs.setItemH(this, sp.key, it); spread(2, it) })
                col.addView(box)
            }
        }

        // ---- 2. Items of the top row (any item can be moved to the other row with Move)
        val itemNames = mapOf("clock" to "Clock", "weather" to "Weather", "date" to "Date", "maps" to "Where to? box",
            "title" to "Title (Inbox)", "count" to "Count badge", "mic" to "Mic", "note" to "+ Note",
            "clear" to "Clear all", "edit" to "Pencil ✎", "gear" to "Settings gear", "music" to "Music tile")
        if (!free) {
        col.addView(title("Top row items (left to right)", 16f, 20))
        col.addView(hint("Drag to change the order. To move an item into the Inbox row, or anywhere else, use Move (the button above, or the pencil ✎ on the widget)."))
        col.addView(dragList(Prefs.rows(this)["top"] ?: emptyList(), { key ->
            val h = LinearLayout(this)
            h.orientation = LinearLayout.HORIZONTAL
            h.gravity = Gravity.CENTER_VERTICAL
            val name = TextView(this)
            name.text = itemNames[key] ?: key
            name.textSize = 15f
            h.addView(name, LinearLayout.LayoutParams(0, WRAP, 1f))
            h.addView(smallSwitch(Prefs.itemOn(this, key)) { Prefs.setItemOn(this, key, it); redraw() })
            h
        }) { l ->
            Prefs.setRows(this, l, Prefs.rows(this)["head"] ?: emptyList())
            redraw(); rebuild()
        })
        }

        col.addView(title("Merge into one shape", 16f, 20))
        col.addView(hint("Tick two or more to show them together in one shape (for example clock + date). The shape sits where the first of them is."))
        val mergedNow = Prefs.merged(this)
        for (k in listOf("clock", "weather", "date")) {
            val cb = android.widget.CheckBox(this)
            cb.text = itemNames[k]
            cb.isChecked = k in mergedNow
            cb.setOnCheckedChangeListener { _, v ->
                Prefs.setMerged(this, if (v) Prefs.merged(this) + k else Prefs.merged(this) - k)
                redraw()
            }
            col.addView(cb)
        }
        val horiz = android.widget.CheckBox(this)
        horiz.text = "Side by side (one line) instead of one under the other"
        horiz.isChecked = Prefs.mergeHoriz(this)
        horiz.setOnCheckedChangeListener { _, v -> Prefs.setMergeHoriz(this, v); redraw() }
        col.addView(horiz)
        col.addView(hint("Icons and shortcuts that join the merged shape as well:"))
        val extraNow = Prefs.mergeExtra(this)
        val extraItems = listOf("w_mic" to "Mic", "w_edit" to "Pencil", "w_gear" to "Gear", "w_note" to "Notes",
            "w_title" to "Inbox title", "w_count" to "Count", "w_clear" to "Clear all", "w_where" to "Where to?") +
            (0 until Prefs.DIAL_SLOTS).map { "d$it" to "Fast dial ${it + 1}" } +
            (0 until Prefs.QUICK_SLOTS).mapNotNull { i -> Prefs.quick(this, i)?.let { "q$i" to "Shortcut ${i + 1}: ${it.name}" } }
        for ((k, label) in extraItems) {
            val cb = android.widget.CheckBox(this)
            cb.text = label
            cb.isChecked = k in extraNow
            cb.setOnCheckedChangeListener { _, v ->
                val now = Prefs.mergeExtra(this)
                Prefs.setMergeExtra(this, if (v) now + k else now - k)
                redraw()
            }
            col.addView(cb)
        }
        val horiz2 = android.widget.CheckBox(this)
        horiz2.text = "Icons and shortcuts shape: side by side (one line)"
        horiz2.isChecked = Prefs.merge2Horiz(this)
        horiz2.setOnCheckedChangeListener { _, v -> Prefs.setMerge2Horiz(this, v); redraw() }
        col.addView(horiz2)
        col.addView(hint("Which row the icons and shortcuts shape sits in (rows layout):"))
        val rowGroup = android.widget.RadioGroup(this)
        for ((rk, rl) in listOf("new" to "In a new row under the top row", "top" to "In the top row", "head" to "In the Inbox row")) {
            val rb = android.widget.RadioButton(this)
            rb.text = rl
            rb.id = View.generateViewId()
            rb.isChecked = Prefs.merge2Row(this) == rk
            rb.setOnClickListener { Prefs.setMerge2Row(this, rk); redraw() }
            rowGroup.addView(rb)
        }
        col.addView(rowGroup)
        val gapLabel = TextView(this)
        gapLabel.textSize = 12f
        gapLabel.alpha = 0.7f
        gapLabel.text = "Space between the parts: ${Prefs.mergeGap(this)} dp (bigger = easier to tap each one)"
        col.addView(gapLabel)
        val gapBar = SeekBar(this)
        gapBar.max = 30
        gapBar.progress = Prefs.mergeGap(this)
        gapBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                gapLabel.text = "Space between the parts: $p dp (bigger = easier to tap each one)"
                if (fromUser) Prefs.setMergeGap(this@ArrangeActivity, p)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) { redraw() }
        })
        col.addView(gapBar)

        // Background shape of the merged shape, and the room inside it
        col.addView(hint("Background shape of the merged shape (the clock, weather and date boxes keep their own shape)."))
        val shapeNames = listOf("Same as the clock, weather and date") + Look.SHAPES.map { it.second }
        val shapeSpin = android.widget.Spinner(this)
        shapeSpin.adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, shapeNames)
        shapeSpin.setSelection(Prefs.mergeShape(this) + 1)
        shapeSpin.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) {
                val nv = pos - 1
                if (nv != Prefs.mergeShape(this@ArrangeActivity)) { Prefs.setMergeShape(this@ArrangeActivity, nv); redraw() }
            }
            override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
        }
        col.addView(shapeSpin)
        val roomLabel = TextView(this)
        roomLabel.textSize = 12f
        roomLabel.alpha = 0.7f
        roomLabel.text = "Room inside the merged shape: ${Prefs.mergeRoom(this)} dp (between its edge and the parts)"
        col.addView(roomLabel)
        val roomBar = SeekBar(this)
        roomBar.max = 30
        roomBar.progress = Prefs.mergeRoom(this)
        roomBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                roomLabel.text = "Room inside the merged shape: $p dp (between its edge and the parts)"
                if (fromUser) Prefs.setMergeRoom(this@ArrangeActivity, p)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) { redraw() }
        })
        col.addView(roomBar)

        // ---- 3. Order of the message tiles (apps)
        col.addView(title("Order of the message tiles (apps)", 16f, 20))
        col.addView(hint("Drag an app to where you want its tiles. Pinned apps still come first. Dragging switches \"Order of the tiles\" to My own order."))
        val enabledApps = Prefs.enabled(this).toList()
        if (enabledApps.isEmpty()) {
            col.addView(hint("No apps chosen yet. Choose them on the main screen first."))
        } else {
            val saved = Prefs.appOrder(this).filter { it in enabledApps }
            val mine = saved + enabledApps.filter { it !in saved }.sortedBy { Feed.label(this, it).lowercase() }
            col.addView(dragList(mine, { pkg ->
                val name = TextView(this)
                name.text = Feed.label(this, pkg)
                name.textSize = 15f
                name
            }) { l ->
                Prefs.setAppOrder(this, l)
                Prefs.setSortMode(this, 2)
                TilesWidget.refresh(applicationContext)
                rebuild()
            })
        }

        val reset = Button(this)
        reset.text = "Reset widget arrangement"
        reset.setOnClickListener {
            AlertDialog.Builder(this).setMessage("Put the sections, the top row and all sizes back to how they were?")
                .setPositiveButton("Reset") { _, _ -> Prefs.resetArrange(this); redraw(); rebuild() }
                .setNegativeButton("Cancel", null).show()
        }
        col.addView(reset, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(20) })
    }

    /** Shown instead of the sections list while the free layout is on: what it is, snap, Where to? width, back to rows. */
    private fun addFreeSection() {
        col.addView(title("Free layout is ON", 16f, 16))
        col.addView(hint("Every item sits where you put it with Move, so the sections list and the top-row order are not used. Sizes, colours, switches and Merge below still work. The Where to? box width is in the Where to? card below."))
        val sw = Switch(this)
        sw.text = "Snap to a small grid while moving"
        sw.isChecked = Prefs.freeSnap(this)
        sw.setOnCheckedChangeListener { _, v -> Prefs.setFreeSnap(this, v) }
        col.addView(sw, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        val back = Button(this)
        back.text = "Back to the old rows layout"
        back.isAllCaps = false
        back.setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage("Forget the places of all items and use the rows and sections again?")
                .setPositiveButton("Yes") { _, _ -> Prefs.resetFree(this); redraw(); rebuild() }
                .setNegativeButton("No", null)
                .show()
        }
        col.addView(back, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
    }

    private fun smallSwitch(on: Boolean, change: (Boolean) -> Unit): View {
        val sw = Switch(this)
        sw.isChecked = on
        sw.setOnCheckedChangeListener { _, v -> change(v) }
        return sw
    }

    /** Width of the Where to? box in the free layout, in dp (the same slider that used to sit at the top of this screen). */
    private fun freeWhereWidthBar(): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val wp = Prefs.freePos(this)["maps"]
        val cur = (if (wp != null && wp.w > 0f) wp.w else 150f).toInt().coerceIn(80, 320)
        val t = TextView(this)
        t.text = "Box width: $cur dp"
        t.textSize = 12f
        t.alpha = 0.7f
        box.addView(t)
        val sb = SeekBar(this)
        sb.max = 240
        sb.progress = cur - 80
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                t.text = "Box width: ${p + 80} dp"
                if (fromUser) Prefs.setFreeWidth(this@ArrangeActivity, "maps", (p + 80).toFloat())
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) { redraw() }
        })
        box.addView(sb)
        return box
    }

    /** Width of the Where to? box in the rows layout: far left = fills the row (as before), otherwise a width in dp. */
    private fun whereWidthBar(): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val t = TextView(this)
        t.textSize = 12f
        t.alpha = 0.7f
        fun label(w: Int) = if (w <= 0) "Box width: fills the row (default)" else "Box width: $w dp"
        val cur = Prefs.whereWidth(this)
        t.text = label(cur)
        box.addView(t)
        val sb = SeekBar(this)
        sb.max = 280
        sb.progress = if (cur <= 0) 0 else (cur - 79).coerceIn(1, 280)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                val w = if (p <= 0) 0 else p + 79
                t.text = label(w)
                if (fromUser) Prefs.setWhereWidth(this@ArrangeActivity, w)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) { redraw() }
        })
        box.addView(sb)
        return box
    }

    /** The panel to choose how the music tile's buttons look: a whole style, or one icon per button (tap to pick, ✎ to type your own). */
    private fun musicIconPanel() {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(8), dp(16), dp(8))
        val sv = ScrollView(this)
        sv.addView(col)
        val dlg = AlertDialog.Builder(this).setTitle("Music button icons").setView(sv)
            .setPositiveButton("Done") { _, _ -> rebuild() }
            .setNeutralButton("Reset") { _, _ ->
                Prefs.setMusicIconStyle(this, 0)
                for (n in listOf("prev", "play", "pause", "next", "search")) Prefs.setMusicIconOwn(this, n, "")
                redraw(); rebuild()
            }.create()
        fun chip(text: String, on: Boolean, big: Boolean, click: () -> Unit): TextView = TextView(this).apply {
            this.text = text
            textSize = if (big) 22f else 20f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(6), dp(12), dp(6))
            val bg = GradientDrawable()
            bg.cornerRadius = dp(10).toFloat()
            bg.setStroke(dp(if (on) 2 else 1), if (on) 0xFF2962FF.toInt() else 0x66888888)
            if (on) bg.setColor(0x222962FF)
            background = bg
            setOnClickListener { click() }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.setMargins(dp(3), dp(3), dp(3), dp(3))
            layoutParams = lp
        }
        val options = listOf(
            Triple("prev", "Previous", listOf("⏮", "◀◀", "⏪", "◀", "«", "⏴", "⬅")),
            Triple("play", "Play", listOf("▶", "▶️", "⏵", "►", "➤", "▷")),
            Triple("pause", "Pause", listOf("⏸", "❚❚", "‖", "⏹", "⏯")),
            Triple("next", "Next", listOf("⏭", "▶▶", "⏩", "▶", "»", "⏵", "➡")),
            Triple("search", "Search", listOf("🔍", "🔎", "⌕", "⚲", "🎵", "🎶", "＋"))
        )
        fun fill() {
            col.removeAllViews()
            col.addView(TextView(this).apply { text = "Look of all buttons"; textSize = 14f; alpha = 0.7f })
            val cur = Prefs.musicIconStyle(this)
            Music.STYLE_NAMES.forEachIndexed { i, name ->
                col.addView(chip(name, i == cur && options.all { Prefs.musicIconOwn(this, it.first).isEmpty() }, false) {
                    Prefs.setMusicIconStyle(this, i)
                    for (o in options) Prefs.setMusicIconOwn(this, o.first, "")
                    redraw(); fill()
                })
            }
            col.addView(TextView(this).apply { text = "Or pick each button"; textSize = 14f; alpha = 0.7f; setPadding(0, dp(12), 0, 0) })
            for ((key, label, list) in options) {
                col.addView(TextView(this).apply { text = label; textSize = 13f; setPadding(0, dp(6), 0, 0) })
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                val own = Prefs.musicIconOwn(this, key)
                chip("Auto", own.isEmpty(), false) { Prefs.setMusicIconOwn(this, key, ""); redraw(); fill() }.also { row.addView(it) }
                for (ic in list) row.addView(chip(ic, own == ic, true) { Prefs.setMusicIconOwn(this, key, ic); redraw(); fill() })
                row.addView(chip(if (own.isNotEmpty() && own !in list) "✎ $own" else "✎", own.isNotEmpty() && own !in list, false) {
                    val e = EditText(this)
                    e.setText(own)
                    e.hint = "emoji or short text"
                    e.isSingleLine = true
                    AlertDialog.Builder(this).setTitle("Your own icon for $label").setView(e)
                        .setPositiveButton("OK") { _, _ -> Prefs.setMusicIconOwn(this, key, e.text.toString()); redraw(); fill() }
                        .setNegativeButton("Cancel", null).show()
                })
                val hs = android.widget.HorizontalScrollView(this)
                hs.isHorizontalScrollBarEnabled = false
                hs.addView(row)
                col.addView(hs)
            }
        }
        fill()
        dlg.show()
    }

    private fun sizeBar(value: Int, min: Int = 50, max: Int = 200, label: String = "Size", onDone: (() -> Unit)? = null, set: (Int) -> Unit): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val t = TextView(this)
        t.text = "$label: $value%"
        t.textSize = 12f
        t.alpha = 0.7f
        box.addView(t)
        val sb = SeekBar(this)
        sb.max = max - min
        sb.progress = (value - min).coerceIn(0, max - min)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                t.text = "$label: ${p + min}%"
                if (fromUser) set(p + min)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) { redraw(); onDone?.invoke() }
        })
        box.addView(sb)
        return box
    }

    /**
     * A column of rows that can be re-ordered by dragging the ☰ handle. [content] makes the part right of the handle.
     * When a drag ends in a new place, [onMoved] gets the new order of [items] (it should redraw the screen).
     */
    private fun dragList(items: List<String>, content: (String) -> View, onMoved: (List<String>) -> Unit): LinearLayout {
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        val n = items.size
        val gap = dp(6)
        for ((idx, key) in items.withIndex()) {
            val rowView = LinearLayout(this)
            rowView.orientation = LinearLayout.HORIZONTAL
            rowView.gravity = Gravity.CENTER_VERTICAL
            val bg = GradientDrawable()
            bg.cornerRadius = dp(10).toFloat()
            bg.setColor(0x22888888)
            rowView.background = bg
            rowView.setPadding(dp(4), dp(4), dp(10), dp(4))

            val handle = TextView(this)
            handle.text = "☰"
            handle.textSize = 22f
            handle.gravity = Gravity.CENTER
            rowView.addView(handle, LinearLayout.LayoutParams(dp(52), dp(52)))
            rowView.addView(content(key), LinearLayout.LayoutParams(0, WRAP, 1f))

            var startY = 0f
            var from = idx
            var target = idx
            var tops = IntArray(n)
            var hs = IntArray(n)
            handle.setOnTouchListener { v, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.parent.requestDisallowInterceptTouchEvent(true)
                        from = list.indexOfChild(rowView)
                        target = from
                        tops = IntArray(n) { list.getChildAt(it).top }
                        hs = IntArray(n) { list.getChildAt(it).height }
                        startY = ev.rawY
                        rowView.elevation = dp(8).toFloat()
                        rowView.alpha = 0.9f
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dy = ev.rawY - startY
                        rowView.translationY = dy
                        val center = tops[from] + hs[from] / 2f + dy
                        var t = from
                        for (j in 0 until n) if (center >= tops[j] && center < tops[j] + hs[j] + gap) t = j
                        if (center < tops[0]) t = 0
                        if (center >= tops[n - 1] + hs[n - 1]) t = n - 1
                        target = t
                        val shift = (hs[from] + gap).toFloat()
                        for (j in 0 until n) {
                            if (j == from) continue
                            list.getChildAt(j).translationY = when {
                                from < t && j in (from + 1)..t -> -shift
                                from > t && j in t until from -> shift
                                else -> 0f
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        for (j in 0 until n) {
                            val ch = list.getChildAt(j)
                            ch.translationY = 0f
                            ch.elevation = 0f
                            ch.alpha = 1f
                        }
                        if (ev.actionMasked == MotionEvent.ACTION_UP && target != from) {
                            val l = items.toMutableList()
                            val item = l.removeAt(from)
                            l.add(target, item)
                            list.post { onMoved(l) }
                        }
                        true
                    }
                    else -> true
                }
            }
            list.addView(rowView, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = gap })
        }
        return list
    }
}

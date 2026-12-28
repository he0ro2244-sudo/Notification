package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.EditText
import android.widget.Toast

/** type: "app" (open an app), "act" (open one screen of an app), "sc" (a shortcut made by an app, like Nova's Shortcuts). */
data class Quick(val type: String, val name: String, val pkg: String, val target: String)

// Invisible activity behind the shortcut circles under the fast dial.
// Empty slot (or "pick") -> choose what to add. Filled slot -> open it.
class QuickActivity : Activity() {

    private var slot = 0
    private var creatorPkg = ""
    private var forPkg = ""   // set = the shortcut is added to that app (shown on its card), not to a slot

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        slot = intent.getIntExtra("slot", 0).coerceIn(0, Prefs.QUICK_SLOTS - 1)
        forPkg = intent.getStringExtra("for_pkg") ?: ""
        if (savedInstanceState != null) {
            creatorPkg = savedInstanceState.getString("creator", "") ?: ""
            forPkg = savedInstanceState.getString("for_pkg", forPkg) ?: forPkg
            return
        }
        if (forPkg.isNotEmpty()) { chooseKind(); return }
        val q = Prefs.quick(this, slot)
        if (q == null || intent.getBooleanExtra("pick", false)) chooseKind() else launch(q)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("creator", creatorPkg)
        outState.putString("for_pkg", forPkg)
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    private fun launch(q: Quick) {
        go(this, q)
        finish()
    }

    private fun chooseKind() {
        AlertDialog.Builder(this)
            .setTitle(if (forPkg.isNotEmpty()) "Add a shortcut for " + Feed.label(this, forPkg) else "Add to shortcuts row")
            .setItems(
                (listOf("App", "Activity (a screen inside an app)", "Shortcut (like Camera, New post...)", "Type my own link", "Voice assistant (Gemini: start talking)") +
                    // Pinned pic lives in the shortcuts row only (not on an app's card)
                    (if (forPkg.isEmpty()) listOf("Pinned pic (press it to see your picture)") else emptyList())).toTypedArray()
            ) { _, w ->
                when (w) {
                    5 -> pickPic()
                    4 -> pickVoice()
                    0 -> pickApp { pkg -> nameIt(Feed.label(this, pkg)) { n -> save(Quick("app", n, pkg, "")) } }
                    1 -> pickApp { pkg -> pickActivity(pkg) }
                    3 -> typeOwnLink()
                    else -> pickAllShortcuts()
                }
            }
            .setOnCancelListener { finish() }
            .show()
    }

    /** Pinned pic: choose a picture; pressing the circle shows it full screen. */
    private fun pickPic() {
        try {
            startActivityForResult(
                Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), REQ_PIC
            )
        } catch (e: Exception) {
            toast("No gallery or file app found to pick a picture")
            finish()
        }
    }

    /** Voice assistant: opens the phone's assistant (Gemini when it is the default assistant) ready to talk. */
    private fun pickVoice() {
        val gemini = "com.google.android.apps.bard"
        val gApp = "com.google.android.googlequicksearchbox"
        val pkg = listOf(gemini, gApp).firstOrNull { packageManager.getLaunchIntentForPackage(it) != null } ?: gemini
        fun uri(action: String) = Intent(action).toUri(Intent.URI_INTENT_SCHEME)
        val lines = listOf(
            "Gemini: talk (opens Gemini ready to listen, the \"What's next\" screen)",
            "Google voice search (the \"Listening...\" screen: Search, AI mode, Talk, Song)",
            "Tip: the Gemini app may list its own Live shortcut under \"Shortcut\""
        )
        pickFrom("Voice assistant", lines) { w ->
            when (w) {
                0 -> saveChain(pkg, listOf(uri(Intent.ACTION_ASSIST)), "Gemini")
                1 -> saveChain(
                    if (packageManager.getLaunchIntentForPackage(gApp) != null) gApp else pkg,
                    listOf(uri("android.intent.action.VOICE_ASSIST"), uri(Intent.ACTION_VOICE_COMMAND)),
                    "Voice search"
                )
                else -> pickAllShortcuts()
            }
        }
    }

    /** A list with a search box on top. Typing filters the lines; tapping one calls onPick with its index in `lines`. */
    private fun pickFrom(title: String, lines: List<String>, onPick: (Int) -> Unit) {
        val box = android.widget.LinearLayout(this)
        box.orientation = android.widget.LinearLayout.VERTICAL
        box.setPadding(40, 8, 40, 0)
        val et = EditText(this)
        et.hint = "Search"
        et.isSingleLine = true
        val lv = android.widget.ListView(this)
        val shown = ArrayList(lines.indices.toList())
        val ad = android.widget.ArrayAdapter(this, android.R.layout.simple_list_item_1, ArrayList(lines))
        lv.adapter = ad
        box.addView(et)
        val h = (resources.displayMetrics.heightPixels * 0.55).toInt()
        box.addView(lv, android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, h))
        et.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val q = s.toString().trim().lowercase()
                shown.clear()
                ad.clear()
                for (i in lines.indices) if (q.isEmpty() || lines[i].lowercase().contains(q)) { shown.add(i); ad.add(lines[i]) }
                ad.notifyDataSetChanged()
            }
        })
        val dlg = AlertDialog.Builder(this).setTitle(title).setView(box)
            .setOnCancelListener { finish() }
            .show()
        lv.setOnItemClickListener { _, _, pos, _ -> dlg.dismiss(); onPick(shown[pos]) }
    }

    private fun launcherApps(): List<String> {
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(launch, 0).map { it.activityInfo.packageName }.distinct()
            .filter { it != packageName }.sortedBy { Feed.label(this, it).lowercase() }
    }

    private fun pickApp(done: (String) -> Unit) {
        val all = launcherApps()
        if (all.isEmpty()) { toast("No apps found"); finish(); return }
        pickFrom("Choose an app", all.map { Feed.label(this, it) }) { w -> done(all[w]) }
    }

    @Suppress("DEPRECATION")
    private fun pickActivity(pkg: String) {
        var all: List<android.content.pm.ActivityInfo> = emptyList()
        try {
            all = packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES).activities?.toList() ?: emptyList()
        } catch (e: Exception) {
        }
        val acts = all.filter { it.exported && it.isEnabled && it.permission == null }
            .map { ai -> Pair(ai, ai.loadLabel(packageManager).toString()) }
            .sortedBy { it.second.lowercase() }
        if (acts.isEmpty()) { toast("This app has no screens that can be opened from here"); finish(); return }
        val lines = acts.map { (ai, lbl) -> lbl + "  ·  " + ai.name.substringAfterLast('.') }
        pickFrom(Feed.label(this, pkg) + ": choose a screen", lines) { w ->
            val (ai, lbl) = acts[w]
            val def = if (lbl.isBlank() || lbl == Feed.label(this, pkg)) ai.name.substringAfterLast('.') else lbl
            nameIt(def) { n -> save(Quick("act", n, pkg, ai.name)) }
        }
    }

    private class StaticSc(val label: String, val uri: String)

    /** The shortcuts an app lists in its own manifest (what a long-press on its icon shows), read from the app's resources. */
    @Suppress("DEPRECATION")
    private fun staticShortcuts(pkg: String): List<StaticSc> {
        val out = ArrayList<StaticSc>()
        try {
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
            val res = packageManager.getResourcesForApplication(pkg)
            val ns = "http://schemas.android.com/apk/res/android"
            for (ri in packageManager.queryIntentActivities(main, PackageManager.GET_META_DATA)) {
                val resId = ri.activityInfo.metaData?.getInt("android.app.shortcuts") ?: 0
                if (resId == 0) continue
                val xml = res.getXml(resId)
                var label = ""
                var enabled = true
                var intent: Intent? = null
                var ev = xml.eventType
                while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                    if (ev == org.xmlpull.v1.XmlPullParser.START_TAG) {
                        when (xml.name) {
                            "shortcut" -> {
                                enabled = xml.getAttributeBooleanValue(ns, "enabled", true)
                                val lid = xml.getAttributeResourceValue(ns, "shortcutShortLabel", 0)
                                label = if (lid != 0) try { res.getString(lid) } catch (e: Exception) { "" }
                                        else xml.getAttributeValue(ns, "shortcutShortLabel") ?: ""
                                intent = null
                            }
                            "intent" -> if (intent == null) {
                                val i = Intent()
                                xml.getAttributeValue(ns, "action")?.let { i.action = it }
                                val tp = xml.getAttributeValue(ns, "targetPackage") ?: pkg
                                val tc = xml.getAttributeValue(ns, "targetClass")
                                if (tc != null) i.setClassName(tp, tc) else i.setPackage(tp)
                                xml.getAttributeValue(ns, "data")?.let { i.data = android.net.Uri.parse(it) }
                                intent = i
                            }
                            "extra" -> intent?.let { i ->
                                val k = xml.getAttributeValue(ns, "name")
                                val v = xml.getAttributeValue(ns, "value")
                                if (k != null && v != null) i.putExtra(k, v)
                            }
                        }
                    } else if (ev == org.xmlpull.v1.XmlPullParser.END_TAG && xml.name == "shortcut") {
                        val i = intent
                        if (enabled && i != null && label.isNotBlank()) out.add(StaticSc(label, i.toUri(Intent.URI_INTENT_SCHEME)))
                        intent = null
                    }
                    ev = xml.next()
                }
            }
        } catch (e: Exception) {
        }
        return out.distinctBy { it.uri }
    }

    /** Shortcut: a list of apps that have shortcuts; tap an app to see its own shortcuts (no links). */
    private fun pickAllShortcuts() {
        toast("Looking for shortcuts (a few seconds)...")
        Thread {
            val byPkg = LinkedHashMap<String, ArrayList<Pair<String, () -> Unit>>>()
            for (pkg in launcherApps()) {
                for (sc in staticShortcuts(pkg)) {
                    byPkg.getOrPut(pkg) { ArrayList() }.add(Pair(sc.label) { nameIt(sc.label) { n -> save(Quick("sc", n, pkg, sc.uri)) } })
                }
            }
            val creators = try { packageManager.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0) } catch (e: Exception) { emptyList() }
            for (ri in creators) {
                val ai = ri.activityInfo
                byPkg.getOrPut(ai.packageName) { ArrayList() }.add(Pair(ri.loadLabel(packageManager).toString() + " (choose...)") { startCreator(ai) })
            }
            val pkgs = byPkg.keys.sortedBy { Feed.label(this, it).lowercase() }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (pkgs.isEmpty()) { toast("No app offers shortcuts here"); finish(); return@runOnUiThread }
                pickFrom("Choose an app", pkgs.map { Feed.label(this, it) }) { w ->
                    val list = byPkg[pkgs[w]]!!
                    pickFrom(Feed.label(this, pkgs[w]) + ": choose a shortcut", list.map { it.first }) { i -> list[i].second() }
                }
            }
        }.start()
    }

    private fun startCreator(ai: android.content.pm.ActivityInfo) {
        creatorPkg = ai.packageName
        try {
            startActivityForResult(
                Intent(Intent.ACTION_CREATE_SHORTCUT).setComponent(ComponentName(ai.packageName, ai.name)), REQ_SC
            )
        } catch (e: Exception) {
            toast("That shortcut could not be started")
            finish()
        }
    }

    private fun saveLink(pkg: String, link: String, def: String) {
        val uri = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link)).setPackage(pkg).toUri(Intent.URI_INTENT_SCHEME)
        nameIt(def) { n -> save(Quick("sc", n, pkg, uri)) }
    }

    private fun saveChain(pkg: String, uris: List<String>, def: String) {
        nameIt(def) { n -> save(Quick("sc", n, pkg, uris.joinToString("\n"))) }
    }

    private fun askText(title: String, hint: String, done: (String) -> Unit) {
        val et = EditText(this)
        et.hint = hint
        et.isSingleLine = true
        AlertDialog.Builder(this).setTitle(title).setView(et)
            .setPositiveButton("OK") { _, _ ->
                val t = et.text.toString().trim()
                if (t.isEmpty()) finish() else done(t)
            }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private class Preset(val label: String, val pkg: String, val link: String, val ask: String, val name: String, val extra: String = "")

    /** Opens one screen of an app through a link (not every app supports every link; apps can change them). */
    private fun pickLink() {
        val ig = "com.instagram.android"
        val fb = "com.facebook.katana"
        val sn = "com.snapchat.android"
        val wa = "com.whatsapp"
        val gm = "com.google.android.gm"
        val tm = "com.microsoft.teams"
        val presets = listOf(
            Preset("Instagram: Story camera (exact screen)", ig, "instagram://story-camera", "exact", "Story", "MainTabActivity"),
            Preset("Instagram: Reels camera (exact screen)", ig, "instagram://reels-camera", "exact", "Reels cam", "MainTabActivity"),
            Preset("Instagram: Camera screen (CameraLauncherActivity)", ig, "", "findact", "Camera", "CameraLauncherActivity"),
            Preset("Instagram: New post", ig, "instagram://create_post", "", "New post"),
            Preset("Instagram: Story camera", ig, "instagram://story_camera", "", "Story"),
            Preset("Instagram: Camera", ig, "instagram://camera_modal", "", "Camera"),
            Preset("Instagram: Reels camera", ig, "instagram://reels-camera", "", "Reels cam"),
            Preset("Instagram: Messages", ig, "instagram://direct-inbox", "", "Messages"),
            Preset("Instagram: Feed", ig, "instagram://mainfeed", "", "Feed"),
            Preset("Instagram: Explore", ig, "instagram://explore", "", "Explore"),
            Preset("Instagram: Reels", ig, "instagram://reels_home", "", "Reels"),
            Preset("Instagram: Search", ig, "instagram://search", "", "Search"),
            Preset("Instagram: Saved", ig, "instagram://saved", "", "Saved"),
            Preset("Instagram: Activity", ig, "instagram://news", "", "Activity"),
            Preset("Instagram: My profile", ig, "instagram://profile", "", "Profile"),
            Preset("Facebook: Feed", fb, "fb://feed", "", "Feed"),
            Preset("Facebook: Notifications", fb, "fb://notifications", "", "Alerts"),
            Preset("Facebook: My profile", fb, "fb://profile", "", "Profile"),
            Preset("Snapchat: Camera", sn, "snapchat://", "", "Camera"),
            Preset("Snapchat: Add a friend (username)", sn, "snapchat://add/", "user", "Add"),
            Preset("WhatsApp: chat with a phone number", wa, "https://wa.me/", "phone", "Chat"),
            Preset("Gmail: Write a new email", gm, "mailto:", "", "Compose"),
            Preset("Gmail: Write to an address", gm, "mailto:", "mail", "Email"),
            Preset("Teams: Open", tm, "msteams://", "", "Teams"),
            Preset("Teams: Chat with an email", tm, "https://teams.microsoft.com/l/chat/0/0?users=", "mail", "Chat"),
            Preset("Type my own link", "", "", "own", "")
        )
        pickFrom("Choose a link", presets.map { it.label }) { w ->
            val p = presets[w]
            when (p.ask) {
                "" -> saveLink(p.pkg, p.link, p.name)
                "exact" -> {
                    val cls = findActivity(p.pkg, p.extra)
                    if (cls == null) { toast("That screen was not found in this app"); finish() } else saveLinkExact(p.pkg, p.link, cls, p.name)
                }
                "findact" -> {
                    val cls = findActivity(p.pkg, p.extra)
                    if (cls == null) { toast("That screen was not found in this app"); finish() } else nameIt(p.name) { n -> save(Quick("act", n, p.pkg, cls)) }
                }
                "phone" -> askText("Phone number with country code", "e.g. 966501234567") { num ->
                    val digits = num.filter { it.isDigit() }
                    if (digits.isEmpty()) finish() else saveLink(p.pkg, p.link + digits, p.name)
                }
                "user" -> askText("Snapchat username", "username") { u -> saveLink(p.pkg, p.link + u, p.name) }
                "mail" -> askText("Email address", "name@example.com") { m ->
                    saveLink(p.pkg, p.link + m, p.name)
                }
                else -> askText("Link", "e.g. instagram://camera") { link ->
                    pickApp { pkg -> saveLink(pkg, link, Feed.label(this, pkg)) }
                }
            }
        }
    }

    private class FoundLink(val uri: String, val acts: List<String>)

    @Suppress("DEPRECATION")
    private fun findActivity(pkg: String, suffix: String): String? {
        return try {
            packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES).activities?.toList().orEmpty()
                .filter { it.name.endsWith("." + suffix) }
                .sortedByDescending { it.exported }.firstOrNull()?.name
        } catch (e: Exception) { null }
    }

    /** Every link (custom scheme) an app's manifest says one of its screens opens, with the screens that declare it (real screens before aliases). */
    private fun foundLinks(pkg: String): List<FoundLink> {
        linkCache[pkg]?.let { return it }
        val real = java.util.TreeMap<String, ArrayList<String>>()
        val alias = java.util.TreeMap<String, ArrayList<String>>()
        val ns = "http://schemas.android.com/apk/res/android"
        try {
            val assets = packageManager.getResourcesForApplication(pkg).assets
            for (cookie in 0..40) {
                val xml = try { assets.openXmlResourceParser(cookie, "AndroidManifest.xml") } catch (e: Throwable) { continue }
                try {
                    var cur = ""
                    var isAlias = false
                    var inFilter = false
                    var isView = false
                    val schemes = ArrayList<String>()
                    val hosts = ArrayList<String>()
                    var ev = xml.eventType
                    while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                        if (ev == org.xmlpull.v1.XmlPullParser.START_TAG) {
                            when (xml.name) {
                                "activity", "activity-alias" -> {
                                    isAlias = xml.name == "activity-alias"
                                    cur = xml.getAttributeValue(ns, "name") ?: ""
                                    if (cur.startsWith(".")) cur = pkg + cur
                                }
                                "intent-filter" -> { inFilter = true; isView = false; schemes.clear(); hosts.clear() }
                                "action" -> if (inFilter && xml.getAttributeValue(ns, "name") == "android.intent.action.VIEW") isView = true
                                "data" -> if (inFilter) {
                                    xml.getAttributeValue(ns, "scheme")?.let { schemes.add(it) }
                                    val h = xml.getAttributeValue(ns, "host")
                                    val path = xml.getAttributeValue(ns, "path") ?: xml.getAttributeValue(ns, "pathPrefix")
                                    if (h != null) hosts.add(h + (path ?: ""))
                                }
                            }
                        } else if (ev == org.xmlpull.v1.XmlPullParser.END_TAG && xml.name == "intent-filter") {
                            inFilter = false
                            if (isView && cur.isNotBlank()) {
                                for (sc in schemes) {
                                    if (sc == "http" || sc == "https") continue
                                    val uris = if (hosts.isEmpty()) listOf(sc + "://") else hosts.map { sc + "://" + it }
                                    for (u in uris) (if (isAlias) alias else real).getOrPut(u) { ArrayList() }.add(cur)
                                }
                            }
                        }
                        ev = xml.next()
                    }
                } catch (e: Throwable) {
                }
            }
        } catch (e: Throwable) {
        }
        val keys = java.util.TreeSet<String>()
        keys.addAll(real.keys); keys.addAll(alias.keys)
        val out = keys.map { k -> FoundLink(k, ((real[k] ?: ArrayList<String>()) + (alias[k] ?: ArrayList<String>())).distinct()) }
        linkCache[pkg] = out
        return out
    }

    private fun linkIntent(pkg: String, uri: String, act: String?): Intent {
        val i = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri))
        if (act != null) i.setComponent(ComponentName(pkg, act)) else i.setPackage(pkg)
        return i
    }

    private fun saveLinkExact(pkg: String, link: String, act: String, def: String) {
        val uri = linkIntent(pkg, link, act).toUri(Intent.URI_INTENT_SCHEME)
        nameIt(def) { n -> save(Quick("sc", n, pkg, uri)) }
    }

    private fun testLink(pkg: String, uri: String, act: String?) {
        try {
            startActivity(linkIntent(pkg, uri, act).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            toast("The app did not accept that link")
        }
    }

    private fun niceName(f: FoundLink): String =
        f.uri.substringAfter("://").replace('_', ' ').replace('-', ' ').trim().replaceFirstChar { it.uppercase() }.take(14).ifBlank { "Link" }

    private fun pickExact(pkg: String, f: FoundLink, done: (String) -> Unit) {
        if (f.acts.size == 1) { done(f.acts[0]); return }
        pickFrom("Which screen of the app?", f.acts.map { it.substringAfterLast('.') }) { w -> done(f.acts[w]) }
    }

    /** Test a link right now, or save it (the app is opened by the link alone, or by the link plus the exact screen that declares it). */
    private fun linkActions(pkg: String, f: FoundLink) {
        AlertDialog.Builder(this).setTitle(Feed.label(this, pkg) + ": " + f.uri)
            .setItems(arrayOf("Test now (any screen of the app)", "Test now (exact screen)", "Save this link", "Save this link (exact screen)", "Back to the list")) { _, w ->
                when (w) {
                    0 -> { testLink(pkg, f.uri, null); linkActions(pkg, f) }
                    1 -> pickExact(pkg, f) { a -> testLink(pkg, f.uri, a); linkActions(pkg, f) }
                    2 -> saveLink(pkg, f.uri, niceName(f))
                    3 -> pickExact(pkg, f) { a -> saveLinkExact(pkg, f.uri, a, niceName(f)) }
                    else -> pickFoundLink(pkg)
                }
            }
            .setOnCancelListener { finish() }
            .show()
    }

    /** Link finder: every link the app declares, tap one to test it or save it. */
    private fun pickFoundLink(pkg: String) {
        toast("Reading...")
        Thread {
            val list = foundLinks(pkg)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (list.isEmpty()) { toast("No links found for this app"); finish(); return@runOnUiThread }
                val lines = ArrayList<String>()
                lines.add("» Raw list of everything this app accepts (copy)")
                for (f in list) lines.add(f.uri + "  ·  " + f.acts[0].substringAfterLast('.') + (if (f.acts.size > 1) " +" + (f.acts.size - 1) else ""))
                pickFrom(Feed.label(this, pkg) + ": " + list.size + " links", lines) { w ->
                    if (w == 0) showLinks(pkg) else linkActions(pkg, list[w - 1])
                }
            }
        }.start()
    }

    private fun typeOwnLink() {
        askText("Link", "e.g. instagram://camera") { link ->
            pickApp { pkg -> saveLink(pkg, link, Feed.label(this, pkg)) }
        }
    }

    private fun pickLinkHub() {
        AlertDialog.Builder(this).setTitle("Links")
            .setItems(arrayOf("Ready-made links (Instagram, WhatsApp, Gmail...)", "Link finder: pick an app, test and save its links", "Type my own link")) { _, w ->
                when (w) {
                    0 -> pickLink()
                    1 -> pickApp { pkg -> pickFoundLink(pkg) }
                    else -> typeOwnLink()
                }
            }
            .setOnCancelListener { finish() }
            .show()
    }

    /** Reads the app's own manifest on this phone (every piece of it, apps are often installed in several pieces) and lists every link and action its screens declare. */
    private fun dumpManifest(pkg: String): String {
        val custom = java.util.TreeSet<String>()
        val web = java.util.TreeSet<String>()
        var parsed = 0
        var acts = 0
        var filters = 0
        val ns = "http://schemas.android.com/apk/res/android"
        try {
            val assets = packageManager.getResourcesForApplication(pkg).assets
            for (cookie in 0..40) {
                val xml = try { assets.openXmlResourceParser(cookie, "AndroidManifest.xml") } catch (e: Throwable) { continue }
                try {
                    parsed++
                    var cur = ""
                    var exported = ""
                    var inFilter = false
                    val actions = ArrayList<String>()
                    val datas = ArrayList<String>()
                    var ev = xml.eventType
                    while (ev != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                        if (ev == org.xmlpull.v1.XmlPullParser.START_TAG) {
                            when (xml.name) {
                                "activity", "activity-alias" -> { acts++; cur = xml.getAttributeValue(ns, "name") ?: ""; exported = xml.getAttributeValue(ns, "exported") ?: "" }
                                "intent-filter" -> { inFilter = true; filters++; actions.clear(); datas.clear() }
                                "action" -> if (inFilter) actions.add(xml.getAttributeValue(ns, "name") ?: "")
                                "data" -> if (inFilter) {
                                    val sch = xml.getAttributeValue(ns, "scheme")
                                    val host = xml.getAttributeValue(ns, "host")
                                    val path = xml.getAttributeValue(ns, "path") ?: xml.getAttributeValue(ns, "pathPrefix")?.let { it + "*" } ?: xml.getAttributeValue(ns, "pathPattern")
                                    val mime = xml.getAttributeValue(ns, "mimeType")
                                    if (sch != null || host != null || path != null) datas.add((sch ?: "") + "://" + (host ?: "") + (path ?: ""))
                                    if (mime != null) datas.add("type=" + mime)
                                }
                            }
                        } else if (ev == org.xmlpull.v1.XmlPullParser.END_TAG && xml.name == "intent-filter") {
                            inFilter = false
                            val a = actions.filter { it != "android.intent.action.MAIN" }
                            if (a.isNotEmpty()) {
                                val line = cur.substringAfterLast('.') + " [" + exported + "] " + a.joinToString(",") + "  " + datas.joinToString(" ")
                                if (datas.any { it.startsWith("http") }) web.add(line) else custom.add(line)
                            }
                        }
                        ev = xml.next()
                    }
                } catch (e: Throwable) {
                }
            }
        } catch (e: Throwable) {
            return "Could not read this app: " + e.javaClass.simpleName + " " + (e.message ?: "")
        }
        return "read " + parsed + " manifest(s): " + acts + " screens, " + filters + " filters\n\n" +
            "== custom links and actions (" + custom.size + ") ==\n" + custom.joinToString("\n") +
            "\n\n== web links (" + web.size + ") ==\n" + web.joinToString("\n")
    }

    private fun showLinks(pkg: String) {
        toast("Reading...")
        Thread {
            val t = pkg + "\n" + dumpManifest(pkg)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val tv = android.widget.TextView(this)
                tv.text = t
                tv.typeface = android.graphics.Typeface.MONOSPACE
                tv.textSize = 11f
                tv.setTextIsSelectable(true)
                tv.setPadding(32, 24, 32, 24)
                val sv = android.widget.ScrollView(this)
                sv.addView(tv)
                AlertDialog.Builder(this).setTitle(Feed.label(this, pkg) + ": what it accepts").setView(sv)
                    .setPositiveButton("Close") { _, _ -> finish() }
                    .setNeutralButton("Copy") { _, _ ->
                        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("links", t))
                        toast("Copied")
                        finish()
                    }
                    .setOnCancelListener { finish() }
                    .show()
            }
        }.start()
    }

    private fun pickStaticApp() {
        toast("Looking for app shortcuts...")
        Thread {
            val withSc = launcherApps().filter { staticShortcuts(it).isNotEmpty() }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (withSc.isEmpty()) { toast("No app lists shortcuts of its own on this phone"); finish(); return@runOnUiThread }
                AlertDialog.Builder(this).setTitle("Apps with shortcuts")
                    .setItems(withSc.map { Feed.label(this, it) }.toTypedArray()) { _, w -> pickStaticShortcut(withSc[w]) }
                    .setOnCancelListener { finish() }
                    .show()
            }
        }.start()
    }

    private fun pickStaticShortcut(pkg: String) {
        val list = staticShortcuts(pkg)
        AlertDialog.Builder(this).setTitle(Feed.label(this, pkg) + ": choose a shortcut")
            .setItems(list.map { it.label }.toTypedArray()) { _, w ->
                val s = list[w]
                nameIt(s.label) { n -> save(Quick("sc", n, pkg, s.uri)) }
            }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun pickCreator() {
        val list = packageManager.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0)
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        if (list.isEmpty()) { toast("No apps offer shortcuts here"); finish(); return }
        val lines = list.map { it.loadLabel(packageManager).toString() + "  (" + Feed.label(this, it.activityInfo.packageName) + ")" }
        AlertDialog.Builder(this).setTitle("Choose a shortcut")
            .setItems(lines.toTypedArray()) { _, w ->
                val ai = list[w].activityInfo
                creatorPkg = ai.packageName
                try {
                    startActivityForResult(
                        Intent(Intent.ACTION_CREATE_SHORTCUT).setComponent(ComponentName(ai.packageName, ai.name)), REQ_SC
                    )
                } catch (e: Exception) {
                    toast("That shortcut could not be started")
                    finish()
                }
            }
            .setOnCancelListener { finish() }
            .show()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PIC) {
            val uri = if (resultCode == RESULT_OK) data?.data else null
            if (uri == null) { finish(); return }
            val id = PinnedPic.save(this, uri)
            if (id == null) { toast("Could not read that picture"); finish(); return }
            nameIt("Pic") { n -> save(Quick("pic", n, "", id)) }
            return
        }
        if (requestCode != REQ_SC) { finish(); return }
        val sc: Intent? = if (resultCode == RESULT_OK) data?.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT) else null
        if (sc == null) {
            if (resultCode == RESULT_OK) toast("That shortcut cannot be added here (the app gave a newer kind of shortcut)")
            finish()
            return
        }
        val def = data?.getStringExtra(Intent.EXTRA_SHORTCUT_NAME).orEmpty().ifBlank { Feed.label(this, creatorPkg) }
        val uri = sc.toUri(Intent.URI_INTENT_SCHEME)
        val pkg = creatorPkg
        nameIt(def) { n -> save(Quick("sc", n, pkg, uri)) }
    }

    private fun nameIt(def: String, done: (String) -> Unit) {
        val et = EditText(this)
        et.setText(def)
        et.setSelection(et.text.length)
        et.isSingleLine = true
        AlertDialog.Builder(this).setTitle("Name under the circle")
            .setView(et)
            .setPositiveButton("Save") { _, _ -> done(et.text.toString().trim().ifBlank { def }) }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun save(q: Quick) {
        if (forPkg.isNotEmpty()) {
            Prefs.addAppShortcut(this, forPkg, q)
            toast("Saved: " + q.name)
            finish()
            return
        }
        // alpha244: added from the flower: it goes inside the flower and leaves the widget's row as it is
        if (intent.getBooleanExtra("flower", false)) {
            Prefs.setQuick(this, slot, q)
            Prefs.setEmojiOf(this, "qpic$slot", "")
            FlowerStyle.addInside(this, "q$slot")
            TilesWidget.rebuildAll(applicationContext)
            toast("Added to the flower: " + q.name)
            finish()
            return
        }
        val wasEmpty = Prefs.quick(this, slot) == null
        // The slot the + circle sits in already has a place
        val wasPlus = Prefs.quickOn(this) && Prefs.quickAdd(this) && (0 until Prefs.QUICK_SLOTS).firstOrNull { Prefs.quick(this, it) == null } == slot
        Prefs.setQuick(this, slot, q)
        Prefs.setEmojiOf(this, "qpic$slot", "")
        Prefs.setQuickOn(this, true)
        PinnedPic.cleanUp(this)
        // Free layout: the next empty + circle would appear by itself and crowd the row, so it stays hidden
        if (Prefs.freeOn(this) && Prefs.keepPlusHidden(this)) Prefs.setQuickAdd(this, false)
        if (wasEmpty && !wasPlus) com.example.notiftiles.v2.PrefsBridge.fitShortcut(this, slot)
        // A + circle that moved on to the next empty slot needs a place too
        if (wasPlus && Prefs.quickAdd(this)) (0 until Prefs.QUICK_SLOTS).firstOrNull { Prefs.quick(this, it) == null }
            ?.let { com.example.notiftiles.v2.PrefsBridge.fitShortcut(this, it) }
        toast("Saved: " + q.name)
        TilesWidget.rebuildAll(applicationContext)
        finish()
    }

    companion object {
        private const val REQ_SC = 1
        private const val REQ_PIC = 2
        private val linkCache = HashMap<String, List<FoundLink>>()
        private val QUICK_WORDS = listOf("camera", "create", "compose", "new", "post", "story", "reel", "scan", "qr", "record", "capture", "upload", "search", "inbox", "direct", "message", "chat", "write", "note", "call", "voice", "send")

        /** A shortcut can hold several ways to reach one screen (one per line): the first one the app understands is used; if none, the app itself opens. */
        private fun chainIntent(ctx: android.content.Context, q: Quick): Intent {
            val parts = q.target.split("\n").filter { it.isNotBlank() }
            if (parts.size <= 1) return Intent.parseUri(q.target, 0)
            for (t in parts) {
                val ii = try { Intent.parseUri(t, 0) } catch (e: Exception) { continue }
                if (ctx.packageManager.resolveActivity(ii, 0) != null) return ii
            }
            return ctx.packageManager.getLaunchIntentForPackage(q.pkg) ?: throw IllegalStateException("app gone")
        }

        /** Opens what a shortcut points at (an app, one screen of an app, or an app's own shortcut). */
        fun go(ctx: android.content.Context, q: Quick) {
            try {
                val i: Intent = when (q.type) {
                    "app" -> ctx.packageManager.getLaunchIntentForPackage(q.pkg) ?: throw IllegalStateException("app gone")
                    "act" -> Intent().setComponent(ComponentName(q.pkg, q.target))
                    "pic" -> Intent(ctx, PinnedPicActivity::class.java).putExtra("id", q.target)
                    else -> chainIntent(ctx, q)
                }
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
            } catch (e: Exception) {
                Toast.makeText(ctx, "Could not open " + q.name + " (it may have been removed or changed)", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

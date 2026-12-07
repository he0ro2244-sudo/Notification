package com.example.notiftiles

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

// Does what you do by hand: opens the Recorder (its list screen), then taps the red record button.
// The tap is repeated until the Recorder really shows that it is recording, so a slow start
// doesn't make it miss. Only listens to recorder apps (see res/xml/recorder_tap_service.xml).
class RecorderTapService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var attempts = 0
    private var backs = 0
    private var running = false
    private var tapped = false

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkgName = event.packageName?.toString() ?: ""
        if (Music.isYtm(pkgName)) {
            maybeYtmSearch()
            return
        }
        if (pkgName == LocationAuto.MAPS) {
            watchMapsPopup()
            maybeOpenMapsSearch()
            maybeExitFromMapsScreen()
            return
        }
        if (pkgName in Weather.APPS) {
            maybeReadWeather()
            return
        }
        val now = System.currentTimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            if (now < learnUntil) learn(event)
            else if (Recorder.phoneFlag(this) && now - lastPhoneStop > 3000L) {
                // you pressed save/stop yourself in the Recorder: clear the red stop on the widget
                val id = event.source?.viewIdResourceName ?: ""
                if (id.endsWith(":id/recorder_save") || (Recorder.learnedId(this).isNotBlank() && id == Recorder.learnedId(this))) {
                    lastPhoneStop = now
                    handler.postDelayed({ Recorder.phoneStoppedByHand(this) }, 800)
                }
            }
            return
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (now > pendingUntil || running) return
        pendingUntil = 0L
        running = true
        attempts = 0
        backs = 0
        tapped = false
        handler.postDelayed({ attempt() }, 500)
    }

    override fun onInterrupt() {}

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            am.registerAudioRecordingCallback(micWatch, handler)
        } catch (e: Throwable) { }
    }

    private var lastPhoneStop = 0L

    // The microphone stopped being used (you stopped the Recorder yourself, from its notification, etc.): clear the red stop.
    private val micWatch = object : android.media.AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<android.media.AudioRecordingConfiguration>?) {
            if (configs.isNullOrEmpty()) handler.postDelayed({ Recorder.syncPhone(this@RecorderTapService) }, 800)
        }
    }

    override fun onDestroy() {
        try {
            (getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager).unregisterAudioRecordingCallback(micWatch)
        } catch (e: Throwable) { }
        instance = null
        super.onDestroy()
    }

    private var stopTries = 0

    /** Second press in phone-Recorder mode: bring the Recorder forward, then press its save (stop) button. */
    fun stopRecorder() {
        stopTries = 0
        // bring the running Recorder forward as it is: a fresh start (clear task) would show its main screen, which has no stop button
        Recorder.open(this, false)
        handler.postDelayed({ stopStep() }, 1200)
    }

    private fun stopStep() {
        val root = rootInActiveWindow
        val inRecorder = root != null && Recorder.KNOWN.any { it.first == root.packageName?.toString() }
        if (root != null && inRecorder) {
            val id = Recorder.learnedId(this).ifBlank { root.packageName.toString() + ":id/recorder_save" }
            val node = root.findAccessibilityNodeInfosByViewId(id).firstOrNull { it.isVisibleToUser }
            if (node != null) {
                var n: AccessibilityNodeInfo? = node
                while (n != null && !n.isClickable) n = n.parent
                (n ?: node).performAction(AccessibilityNodeInfo.ACTION_CLICK)
                Recorder.setPhoneOn(this, false)
                try { TilesWidget.refresh(applicationContext) } catch (e: Exception) { }
                toast("recording saved")
                return
            }
        }
        if (++stopTries >= 6) {
            toast("could not find the stop button in the Recorder")
            Recorder.setPhoneOn(this, false)
            try { TilesWidget.refresh(applicationContext) } catch (e: Exception) { }
            return
        }
        handler.postDelayed({ stopStep() }, 1000)
    }

    // ---- Closing the Google Maps pop-up (picture-in-picture window) ends the navigation ----
    // While Maps is navigating we look once a second: if the Maps pop-up was there and is gone, and Maps is not open
    // full screen either, the pop-up was closed, so "Exit navigation" is pressed for you.
    private var pipPolling = false
    private var pipSeen = false
    private var pipGone = 0
    private var pipCheckedAt = 0L

    private fun watchMapsPopup() {
        if (pipPolling || !Prefs.exitOnPopupClose(this)) return
        val now = System.currentTimeMillis()
        if (now - pipCheckedAt < 3000L) return
        pipCheckedAt = now
        if (LocationAuto.navNotification() == null) return
        pipPolling = true
        pipSeen = false
        pipGone = 0
        handler.postDelayed({ pipTick() }, 1000)
    }

    private fun pipTick() {
        if (!Prefs.exitOnPopupClose(this) || LocationAuto.navNotification() == null) {
            pipPolling = false
            return
        }
        // Screen off: nothing can be closed, so scan far less often (saves battery)
        val pm = getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        if (!pm.isInteractive) {
            handler.postDelayed({ pipTick() }, 5000)
            return
        }
        var pip = false
        var mapsOpen = false
        try {
            for (w in windows) {
                val pkg = w.root?.packageName?.toString()
                val isMaps = pkg == LocationAuto.MAPS ||
                    (pkg == null && (w.isInPictureInPictureMode || w.title?.toString()?.contains("Maps", ignoreCase = true) == true))
                if (!isMaps) continue
                if (w.isInPictureInPictureMode) pip = true else mapsOpen = true
            }
        } catch (e: Exception) {
        }
        if (pip) {
            pipSeen = true
            pipGone = 0
        } else if (mapsOpen) {
            pipSeen = false
            pipGone = 0
        } else if (pipSeen) {
            pipGone++
            if (pipGone >= 2) {
                pipPolling = false
                pipSeen = false
                LocationAuto.exitSolid(this) { msg ->
                    toast(msg)
                    // Switch Location off right away (checked again a little later in case Maps was slow to end)
                    for (d in longArrayOf(600L, 1500L, 3000L)) {
                        handler.postDelayed({
                            if (LocationAuto.navNotification() == null) LocationAuto.release(this)
                        }, d)
                    }
                }
                return
            }
        }
        handler.postDelayed({ pipTick() }, 1000)
    }

    // ---- "Where to?" straight into Google Maps' own search: tap Maps' search bar once after it opens ----
    private var mapsQueued = false

    private fun maybeOpenMapsSearch() {
        if (System.currentTimeMillis() > mapsSearchUntil || mapsQueued) return
        mapsQueued = true
        handler.postDelayed({
            mapsQueued = false
            if (System.currentTimeMillis() <= mapsSearchUntil && clickMapsSearch()) mapsSearchUntil = 0L
        }, 600)
    }

    // ---- The music tile's search icon: open YouTube Music, tap its Search, then the search field (keyboard) ----
    private var ytmRunning = false
    private var ytmTries = 0
    private var ytmTabClicked = false

    private fun maybeYtmSearch() {
        if (System.currentTimeMillis() > ytmSearchUntil || ytmRunning) return
        ytmRunning = true
        ytmTries = 0
        ytmTabClicked = false
        handler.postDelayed({ ytmStep() }, 700)
    }

    private fun ytmNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo?, d: Int) {
            if (n == null || d > 40 || out.size > 400) return
            if (n.isVisibleToUser) out.add(n)
            for (i in 0 until n.childCount) walk(n.getChild(i), d + 1)
        }
        walk(root, 0)
        return out
    }

    private fun ytmLabel(n: AccessibilityNodeInfo): String =
        listOfNotNull(n.text?.toString(), n.contentDescription?.toString(), n.hintText?.toString()).joinToString(" | ")

    private fun ytmClickUp(n: AccessibilityNodeInfo): Boolean {
        var t: AccessibilityNodeInfo? = n
        var depth = 0
        while (t != null && !t.isClickable && depth < 6) {
            t = t.parent
            depth++
        }
        return t != null && t.isClickable && t.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun ytmDump(nodes: List<AccessibilityNodeInfo>, why: String) {
        val r = Rect()
        val s = nodes.take(40).joinToString("; ") { n ->
            n.getBoundsInScreen(r)
            (n.className?.toString()?.substringAfterLast('.') ?: "?") + " y" + r.top + (if (n.isClickable) " click" else "") + " [" + ytmLabel(n).take(40) + "]"
        }
        Music.log(this, "helper: $why. On screen: " + s.take(1500))
    }

    private fun ytmStep() {
        if (System.currentTimeMillis() > ytmSearchUntil) {
            ytmRunning = false
            return
        }
        ytmTries++
        val root = rootInActiveWindow
        if (root == null || !Music.isYtm(root.packageName?.toString() ?: "")) {
            if (ytmTries >= 14) {
                Music.log(this, "helper: gave up, the music app was not in front")
                ytmSearchUntil = 0L
                ytmRunning = false
            } else handler.postDelayed({ ytmStep() }, 700)
            return
        }
        val h = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds.height()
        val nodes = ytmNodes(root)
        val r = Rect()
        fun top(n: AccessibilityNodeInfo): Int { n.getBoundsInScreen(r); return r.top }
        var done = false
        var did = false
        // 1. the typing field itself: focus it so the keyboard comes up
        val edit = nodes.firstOrNull { it.className?.toString()?.contains("EditText") == true }
        if (edit != null) {
            edit.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            if (!edit.performAction(AccessibilityNodeInfo.ACTION_CLICK)) ytmClickUp(edit)
            Music.log(this, "helper: search field found and tapped (try $ytmTries)")
            done = true
        }
        // 2. the Search tab at the bottom of the app (once)
        if (!done && !ytmTabClicked) {
            val tab = nodes.firstOrNull { n ->
                val l = ytmLabel(n).trim()
                (l.equals("Search", true) || l == "بحث") && top(n) > h * 0.6
            }
            if (tab != null && ytmClickUp(tab)) {
                ytmTabClicked = true
                did = true
                Music.log(this, "helper: bottom Search tab tapped (try $ytmTries)")
            }
        }
        // 3. a search bar or icon near the top of the screen
        if (!done && !did) {
            val bar = nodes.firstOrNull { n ->
                val l = ytmLabel(n)
                l.contains("search", true) && !l.contains("recent", true) && top(n) < h * 0.3
            }
            if (bar != null && ytmClickUp(bar)) {
                did = true
                Music.log(this, "helper: top search bar tapped [" + ytmLabel(bar).take(40) + "] (try $ytmTries)")
            }
        }
        if (done) {
            ytmSearchUntil = 0L
            ytmRunning = false
            return
        }
        if (!did && (ytmTries == 4 || ytmTries == 9)) ytmDump(nodes, "nothing to tap yet (try $ytmTries)")
        if (ytmTries >= 14) {
            ytmDump(nodes, "gave up after $ytmTries tries")
            ytmSearchUntil = 0L
            ytmRunning = false
            return
        }
        handler.postDelayed({ ytmStep() }, 700)
    }

    // ---- Exit navigation from inside Maps (used only when the notification has no Exit button to press) ----
    private var exitQueued = false

    private fun maybeExitFromMapsScreen() {
        if (System.currentTimeMillis() > mapsExitUntil || exitQueued) return
        exitQueued = true
        handler.postDelayed({
            exitQueued = false
            if (System.currentTimeMillis() <= mapsExitUntil && clickMapsExit()) {
                mapsExitUntil = 0L
                toast("navigation ended")
                for (d in longArrayOf(800L, 2000L, 4000L)) {
                    handler.postDelayed({
                        if (LocationAuto.navNotification() == null) LocationAuto.release(this)
                    }, d)
                }
            }
        }, 700)
    }

    private fun clickMapsExit(): Boolean {
        val root = rootInActiveWindow ?: return false
        if ((root.packageName?.toString() ?: "") != LocationAuto.MAPS) return false
        // findAccessibilityNodeInfosByText also matches the content description (the "X" button has no text)
        for (label in listOf("Exit navigation", "Exit", "إنهاء")) {
            for (n in root.findAccessibilityNodeInfosByText(label)) {
                if (!n.isVisibleToUser) continue
                var t: AccessibilityNodeInfo? = n
                var depth = 0
                while (t != null && !t.isClickable && depth < 6) {
                    t = t.parent
                    depth++
                }
                if (t != null && t.isClickable && t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
        }
        return false
    }

    private fun clickMapsSearch(): Boolean {
        val root = rootInActiveWindow ?: return false
        if ((root.packageName?.toString() ?: "") != LocationAuto.MAPS) return false
        for (label in listOf("Search here", "Search Google Maps")) {
            for (n in root.findAccessibilityNodeInfosByText(label)) {
                if (!n.isVisibleToUser) continue
                var t: AccessibilityNodeInfo? = n
                var depth = 0
                while (t != null && !t.isClickable && depth < 6) {
                    t = t.parent
                    depth++
                }
                if (t != null && t.isClickable && t.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
        }
        return false
    }

    // ---- Copy the temperature shown in the phone's weather app to the widget ----
    private var lastRead = 0L
    private var readQueued = false
    private val bigTemp = Regex("^\\s*(-?\\d{1,3})\\s*°\\s*[CFcf]?\\s*$")
    private val condLine = Regex("^\\s*([A-Za-z][A-Za-z ]{2,28}?)\\s+-?\\d{1,3}°\\s*/\\s*-?\\d{1,3}°")

    private fun maybeReadWeather() {
        if (!Weather.useApp(this) || readQueued) return
        if (System.currentTimeMillis() - lastRead < 2500) return
        readQueued = true
        if (autoCloseUntil > 0L && !timeoutQueued) {
            timeoutQueued = true
            val wait = (autoCloseUntil - System.currentTimeMillis()).coerceAtLeast(500L) + 200L
            handler.postDelayed({
                timeoutQueued = false
                if (autoCloseUntil > 0L) {
                    autoCloseUntil = 0L
                    toast("could not read the weather app's temperature")
                    if ((rootInActiveWindow?.packageName?.toString() ?: "") in Weather.APPS) performGlobalAction(GLOBAL_ACTION_BACK)
                }
            }, wait)
        }
        handler.postDelayed({
            readQueued = false
            readWeather()
        }, 700)
    }

    private var timeoutQueued = false

    // After a refresh-button read: leave the weather app again (a second Back if it stayed open).
    private fun closeWeatherApp() {
        handler.postDelayed({
            performGlobalAction(GLOBAL_ACTION_BACK)
            handler.postDelayed({
                if ((rootInActiveWindow?.packageName?.toString() ?: "") in Weather.APPS) performGlobalAction(GLOBAL_ACTION_BACK)
            }, 700)
        }, 500)
    }

    private fun readWeather() {
        val root = rootInActiveWindow ?: return
        if ((root.packageName?.toString() ?: "") !in Weather.APPS) return
        var bestH = 0
        var bestTemp: Int? = null
        var cond: String? = null
        val r = Rect()
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40) return
            val t = n.text?.toString()
            if (t != null) {
                val m = bigTemp.matchEntire(t)
                if (m != null && n.isVisibleToUser) {
                    n.getBoundsInScreen(r)
                    if (r.height() > bestH) {
                        bestH = r.height()
                        bestTemp = m.groupValues[1].toIntOrNull()
                    }
                } else if (cond == null) {
                    condLine.find(t)?.let { cond = it.groupValues[1].trim() }
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        val temp = bestTemp ?: return
        val before = Weather.appTemp(this)
        val beforeTime = Weather.appTime(this)
        Weather.saveFromApp(this, temp, cond)
        lastRead = System.currentTimeMillis()
        if (Weather.mode(this) == "both") {
            val app = applicationContext
            Thread {
                Weather.learnGap(app)
                try {
                    TilesWidget.refresh(app)
                } catch (e: Exception) {
                }
            }.start()
        }
        if (autoCloseUntil > System.currentTimeMillis()) {
            autoCloseUntil = 0L
            toast("widget weather set to $temp°")
            closeWeatherApp()
        } else if (temp != before || lastRead - beforeTime > 5 * 60 * 1000L) {
            toast("widget weather set to $temp°")
        }
        try {
            TilesWidget.refresh(applicationContext)
        } catch (e: Exception) {
        }
    }

    private fun toast(s: String) = Toast.makeText(this, "Notif Tiles: $s", Toast.LENGTH_SHORT).show()

    private fun attempt() {
        val root = rootInActiveWindow
        val inRecorder = root != null && Recorder.KNOWN.any { it.first == root.packageName?.toString() }
        if (root != null && inRecorder && isRecording(root)) {
            toast("recording started")
            running = false
            return
        }
        // Without a learned recording-screen button we can't tell it started, so press only once.
        if (tapped && Recorder.learnedId(this).isBlank()) {
            running = false
            return
        }
        if (attempts >= 6) {
            toast("could not start recording")
            Recorder.setPhoneOn(this, false)
            running = false
            return
        }
        attempts++
        if (root != null && inRecorder) {
            if (onSavedRecordingPage(root) && backs < 2) {
                backs++
                performGlobalAction(GLOBAL_ACTION_BACK)
            } else {
                tap()
                tapped = true
            }
        }
        handler.postDelayed({ attempt() }, 1300)
    }

    // A saved recording's page has these buttons; the red play button there is not "record".
    private fun onSavedRecordingPage(root: AccessibilityNodeInfo): Boolean =
        root.findAccessibilityNodeInfosByText("Transcribe").isNotEmpty() ||
            root.findAccessibilityNodeInfosByText("AI Summary").isNotEmpty()

    // The recording screen has the save (stop) button, learned from a real recording.
    private fun isRecording(root: AccessibilityNodeInfo): Boolean {
        val id = Recorder.learnedId(this)
        if (id.isNotBlank() && root.findAccessibilityNodeInfosByViewId(id).any { it.isVisibleToUser }) return true
        return root.findAccessibilityNodeInfosByViewId(root.packageName.toString() + ":id/recorder_save")
            .any { it.isVisibleToUser }
    }

    private fun tap() {
        val b = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        val x = b.width() * Recorder.tapX(this) / 100f
        val y = b.height() * Recorder.tapY(this) / 100f
        val p = Path()
        p.moveTo(x, y)
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 80))
            .build()
        dispatchGesture(g, null, null)
    }

    // "Learn the red button": remember the button you really pressed (used to tell when recording has started).
    private fun learn(event: AccessibilityEvent) {
        val n = event.source
        if (n == null) {
            Toast.makeText(this, "Notif Tiles: couldn't read that button", Toast.LENGTH_LONG).show()
            return
        }
        learnUntil = 0L
        val r = Rect()
        n.getBoundsInScreen(r)
        val b = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        // Keep the saved tap position: the learned button here is the one on the recording screen.
        Recorder.setLearned(this, n.viewIdResourceName ?: "", n.contentDescription?.toString() ?: "", Recorder.tapX(this), Recorder.tapY(this))
        Toast.makeText(this, "Notif Tiles learned: " + (n.viewIdResourceName ?: "button"), Toast.LENGTH_LONG).show()
    }

    companion object {
        /** The running helper, so the mic can ask it to stop a phone-Recorder recording. */
        @Volatile
        var instance: RecorderTapService? = null
        /** Time up to which the next Recorder window should get its red button pressed. */
        @Volatile
        var pendingUntil = 0L
        /** Set by "Where to?" (Maps search option): until then, tap the search bar of the next Google Maps window. */
        @Volatile var mapsSearchUntil = 0L
        @Volatile var mapsExitUntil = 0L
        /** Set by the music tile's search icon: until then, tap Search inside the YouTube Music window that opens. */
        @Volatile var ytmSearchUntil = 0L
        /** Set by the widget's refresh button: read the weather app, then close it again. */
        @Volatile var autoCloseUntil = 0L

        /** While set, the next click inside the Recorder is remembered. */
        @Volatile
        var learnUntil = 0L

        fun enabled(c: Context): Boolean {
            val s = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return s.contains(c.packageName) && s.contains("RecorderTapService")
        }
    }
}

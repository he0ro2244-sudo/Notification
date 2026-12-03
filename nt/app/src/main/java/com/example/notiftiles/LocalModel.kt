package com.example.notiftiles

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.os.Handler
import android.os.Looper
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The small offline language model (Qwen2.5 0.5B, 8-bit, about 550 MB, Apache-2.0) that understands sentences the rules
 * do not. It is not in the APK or in git: it is downloaded once, to the app's private storage, and then runs on the phone
 * with no internet. Your sentences never leave the phone. Only the download needs internet.
 *
 * Everything that touches MediaPipe is in this one file, so a different runtime can replace it later without
 * changing the rest of the app.
 */
object LocalModel {
    /** The two offline models the person can choose. Both are public (not gated) files from Google's LiteRT community on Hugging Face. */
    enum class Size(val url: String, val fileName: String, val mb: Int, val minBytes: Long, val needFree: Long, val label: String) {
        SMALL("https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            "qwen2.5-0.5b-q8.task", 550, 450_000_000L, 800_000_000L, "Small"),
        BIG("https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            "qwen2.5-1.5b-q8.task", 1600, 1_400_000_000L, 2_000_000_000L, "Smarter")
    }
    private const val IDLE_MS = 90_000L

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val downloading = AtomicBoolean(false)
    @Volatile private var cancelled = false
    // v1.1.145: what the Settings screen shows while the download runs (the notification is no longer the only place)
    @Volatile private var gen = 0
    @Volatile private var doneBytes = 0L
    @Volatile private var totalBytes = -1L
    @Volatile private var lastTick = 0L
    @Volatile private var lastError: String? = null
    @Volatile private var engine: LlmInference? = null
    @Volatile private var broken = false
    /** Why the last model run gave nothing (null = it worked), so the helper can say so instead of just "not sure". */
    @Volatile var lastRunError: String? = null
    private var offeredThisSession = false

    private val idleClose = Runnable { worker.execute { closeEngine() } }

    /** The model the person chose: Small (default, so an existing install keeps working) or Smarter. */
    fun size(c: Context): Size = try { Size.valueOf(prefs(c).getString("size", Size.SMALL.name) ?: Size.SMALL.name) } catch (_: Exception) { Size.SMALL }
    fun mb(c: Context): Int = size(c).mb
    fun setSize(c: Context, s: Size) {
        prefs(c).edit().putString("size", s.name).apply()
        broken = false
        worker.execute { closeEngine() }
    }

    /** When on, the model reads every sentence first and the rules then run its rewrite. */
    fun modelFirst(c: Context): Boolean = prefs(c).getBoolean("first", true)
    fun setModelFirst(c: Context, on: Boolean) { prefs(c).edit().putBoolean("first", on).apply() }

    /** The model chooses the setting itself from a menu of the real settings (see ModelAgent). Off = it only rewrites the sentence. */
    fun agentOn(c: Context): Boolean = prefs(c).getBoolean("agent", true)
    fun setAgent(c: Context, on: Boolean) { prefs(c).edit().putBoolean("agent", on).apply() }

    /**
     * Rules as a fallback (default off since 1.1.130): when the model is missing, or has nothing usable, the old keyword rules run the sentence.
     * Off = model only: the model decides everything, and a sentence it cannot read is answered with "I did not understand".
     */
    fun rulesFallback(c: Context): Boolean = prefs(c).getBoolean("rules_fallback", false)
    fun setRulesFallback(c: Context, on: Boolean) { prefs(c).edit().putBoolean("rules_fallback", on).apply() }

    /** One plain sentence: which way the helper understands sentences right now (shown in Settings > Ask the helper). */
    fun modeText(c: Context): String = when {
        !isReady(c) -> "Keyword rules and the small built-in understanding model. No language model is on the phone."
        isBroken() -> "Keyword rules and the small built-in understanding model. The language model is installed but this phone could not start it."
        modelFirst(c) && agentOn(c) -> "The language model chooses the setting from a menu of the closest real settings" +
            (if (rulesFallback(c)) "; the keyword rules run only when it has no answer." else ". The keyword rules are OFF as a backup.")
        modelFirst(c) -> "The language model rewrites your sentence, then the keyword rules run it."
        else -> "Keyword rules first; the language model is used only when they do not understand."
    }

    /** The model's own name, so Settings can say exactly which one is in use. */
    fun nameOf(s: Size): String = when (s) {
        Size.SMALL -> "Qwen2.5 0.5B Instruct, 8-bit"
        Size.BIG -> "Qwen2.5 1.5B Instruct, 8-bit"
    }

    /** True when this size is on the phone in full, in any folder the app uses. */
    fun isInstalled(c: Context, s: Size): Boolean {
        for (where in listOf(location(c), "private", "app", "custom")) {
            val f = File(dirFor(c, where, false), s.fileName)
            if (f.isFile && f.length() >= s.minBytes) return true
        }
        return false
    }

    /** Which model the helper runs on now: name, size, date saved and the full path (v1.1.147). */
    fun inUseText(c: Context): String {
        val f = installedFile(c) ?: return "None yet. The helper uses the keyword rules and the small built-in understanding model."
        val s = Size.values().first { it.fileName == f.name }
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(f.lastModified()))
        return s.label + ": " + nameOf(s) + "\n" + (f.length() / 1_000_000) + " MB, saved " + date + "\n" + f.absolutePath
    }

    /** A line when the model you chose is not the one in use (the other size is what is on the phone). */
    fun chosenNote(c: Context): String? {
        val chosen = size(c)
        val used = installedSize(c) ?: return null
        return if (used != chosen) "You chose ${chosen.label}, but ${used.label} is what is on the phone and in use. Download ${chosen.label} to switch." else null
    }

    // ---- Newer version online (v1.1.147): compares the size of the file online with the one on the phone ----
    @Volatile private var checkNote: String? = null
    @Volatile private var newerOnline = false
    @Volatile private var checking = false
    fun checkNote(): String? = checkNote
    fun isNewerOnline(): Boolean = newerOnline
    fun isChecking(): Boolean = checking
    /** The next download starts from zero and replaces the old file when it finishes (an update, not a resume). */
    @Volatile var freshNext = false

    /** Asks the server for the size of the chosen model (one tiny request, not the file) and compares it with the file on the phone. */
    fun checkOnline(c: Context, onDone: () -> Unit) {
        if (checking) return
        checking = true
        checkNote = null
        newerOnline = false
        val app = c.applicationContext
        Thread {
            try {
                val s = size(app)
                val conn = URL(s.url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 15_000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("Range", "bytes=0-0")
                val code = conn.responseCode
                if (code != 200 && code != 206) throw IOException("The server answered $code.")
                val range = conn.getHeaderField("Content-Range")
                val remote = range?.substringAfterLast('/')?.toLongOrNull() ?: conn.contentLengthLong
                conn.disconnect()
                val f = installedFile(app)?.takeIf { it.name == s.fileName }
                val mbRemote = remote / 1_000_000
                if (remote <= 0) checkNote = "Could not read the size online."
                else if (f == null) { newerOnline = true; checkNote = "Online: $mbRemote MB. This one is not on the phone yet." }
                else if (f.length() != remote) { newerOnline = true; checkNote = "A different version is online ($mbRemote MB; the phone has ${f.length() / 1_000_000} MB)." }
                else checkNote = "Up to date: same size as the file online ($mbRemote MB)."
            } catch (e: Throwable) {
                checkNote = "Could not check: " + (e.message ?: "no internet")
            }
            checking = false
            main.post { onDone() }
        }.start()
    }

    /** Where the model is saved: "private" (hidden, the default), "app" (the app's folder on shared storage) or "custom" (a path you type). */
    fun location(c: Context): String = prefs(c).getString("where", "private") ?: "private"
    fun customDir(c: Context): String = prefs(c).getString("dir", "/storage/emulated/0/Download/NotifTiles") ?: ""
    fun setLocation(c: Context, where: String, dir: String? = null) {
        prefs(c).edit().putString("where", where).apply()
        if (dir != null) prefs(c).edit().putString("dir", dir).apply()
        broken = false
        worker.execute { closeEngine() }
    }

    private fun dirFor(c: Context, where: String = location(c), create: Boolean = true): File {
        val d = when (where) {
            "app" -> c.getExternalFilesDir(null)?.let { File(it, "models") } ?: File(c.filesDir, "models")
            "custom" -> File(customDir(c))
            else -> File(c.filesDir, "models")
        }
        if (create) d.mkdirs()
        return d
    }

    /** The model file in full, in any folder the app uses (the chosen folder first) and of either size. */
    private fun installedFile(c: Context): File? {
        val sizes = listOf(size(c), Size.values().first { it != size(c) })
        for (where in listOf(location(c), "private", "app", "custom")) for (s in sizes) {
            val f = File(dirFor(c, where, false), s.fileName)
            if (f.isFile && f.length() >= s.minBytes) return f
        }
        return null
    }

    /** Full path of the model file on the phone (null when there is none). */
    fun installedPath(c: Context): String? = installedFile(c)?.absolutePath

    /** The size of the model on the phone in full (null when there is none). */
    fun installedSize(c: Context): Size? = installedFile(c)?.let { f -> Size.values().first { it.fileName == f.name } }

    /** Where a download goes: the chosen size in the chosen folder. */
    private fun file(c: Context, s: Size = size(c)): File = File(dirFor(c), s.fileName)

    /** The file the engine loads: the installed model, else the chosen size's file. */
    private fun modelPath(c: Context): File = installedFile(c) ?: file(c)

    fun isReady(c: Context): Boolean = installedFile(c) != null
    fun isDownloading(): Boolean = downloading.get()
    /** True when the model file is there but this phone could not start it. */
    fun isBroken(): Boolean = broken

    /** 0..100 while downloading (0 when the size is not known yet). */
    fun percent(): Int = if (totalBytes > 0) (doneBytes * 100 / totalBytes).toInt().coerceIn(0, 100) else 0
    /** True when the size of the file is known, so the bar can show a real percent. */
    fun sizeKnown(): Boolean = totalBytes > 0
    /** "123 of 550 MB" while downloading. */
    fun progressText(): String {
        val d = doneBytes / 1_000_000
        return if (totalBytes > 0) "$d of ${totalBytes / 1_000_000} MB (${percent()}%)" else "$d MB so far"
    }
    /** True when a download has not moved for 45 seconds (a stuck connection). The Restart button then appears. */
    fun isStalled(): Boolean = downloading.get() && System.currentTimeMillis() - lastTick > 45_000L
    /** The reason the last download stopped (null after a success or when none ran). */
    fun lastError(): String? = lastError
    fun clearError() { lastError = null }
    /** Megabytes already saved of a download that stopped (0 when there is none), so the button can say Continue. */
    fun partialMb(c: Context, s: Size = size(c)): Int = try { (File(file(c, s).path + ".part").length() / 1_000_000).toInt() } catch (_: Exception) { 0 }

    /**
     * Turns a folder picked with the system folder picker into a normal path (the model engine needs a path, not a content:// link).
     * Works for the phone's own storage and for an SD card; gives null for anything else (cloud folders, other providers).
     */
    fun pathFromTree(uri: Uri): String? = try {
        val id = DocumentsContract.getTreeDocumentId(uri)
        when {
            id.startsWith("raw:") -> id.substring(4)
            id.indexOf(':') < 0 -> null
            else -> {
                val vol = id.substring(0, id.indexOf(':'))
                val rel = id.substring(id.indexOf(':') + 1)
                val base = when {
                    vol.equals("primary", true) -> "/storage/emulated/0"
                    Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}").matches(vol) -> "/storage/$vol"
                    else -> null
                }
                if (base == null) null else if (rel.isEmpty()) base else "$base/$rel"
            }
        }
    } catch (_: Exception) { null }

    /** True when the app can create and write files in this folder right now. */
    fun canWriteTo(path: String): Boolean = try {
        val d = File(path)
        d.mkdirs()
        d.isDirectory && d.canWrite()
    } catch (_: Exception) { false }

    // ---- Asking the person ----

    private fun prefs(c: Context) = c.getSharedPreferences("local_model", Context.MODE_PRIVATE)

    /** True when the download offer may be shown now: once per app start, and never again after "Don't ask again". */
    fun shouldOffer(c: Context): Boolean = !offeredThisSession && !downloading.get() && !prefs(c).getBoolean("never", false) && !prefs(c).getBoolean("offered", false)
    fun markOffered(c: Context) { offeredThisSession = true; prefs(c).edit().putBoolean("offered", true).apply() }
    fun neverOffer(c: Context) { prefs(c).edit().putBoolean("never", true).apply() }

    // ---- Download (resumes where it stopped) ----

    fun cancel() { cancelled = true }

    /** Downloads the model. [onProgress] gets 0..100 and [onDone] gets null on success or a short error. Both run on the main thread. */
    fun download(c: Context, onProgress: (Int) -> Unit, onDone: (String?) -> Unit) {
        if (isStalled()) { cancelled = true; gen++; downloading.set(false) } // a stuck one: the old thread stops by itself, this one takes over
        if (!downloading.compareAndSet(false, true)) { onDone("Already downloading."); return }
        cancelled = false
        val myGen = ++gen
        doneBytes = 0L
        totalBytes = -1L
        lastError = null
        lastTick = System.currentTimeMillis()
        val app = c.applicationContext
        Thread {
            var err: String? = null
            try {
                val s = size(app)
                val dest = file(app, s)
                val part = File(dest.path + ".part")
                if (freshNext) { part.delete(); freshNext = false } // an update: start from zero, the old file stays until the new one is complete
                var have = if (part.exists()) part.length() else 0L
                val folder = dest.parentFile
                if (folder != null && !(folder.isDirectory && folder.canWrite())) {
                    throw IOException("Cannot save in " + folder.path + ". Allow All files access for NotifTiles, or choose another folder.")
                }
                doneBytes = have
                if ((dest.parentFile?.usableSpace ?: app.filesDir.usableSpace) + have < s.needFree) throw IOException("Not enough free space (about ${s.mb + 250} MB needed).")
                val conn = URL(s.url).openConnection() as HttpURLConnection
                conn.connectTimeout = 20_000
                conn.readTimeout = 30_000
                conn.instanceFollowRedirects = true
                if (have > 0) conn.setRequestProperty("Range", "bytes=$have-")
                val code = conn.responseCode
                if (code != 200 && code != 206) throw IOException("The server answered $code.")
                if (code == 200) have = 0L // the server ignored the range: start again
                val total = if (conn.contentLengthLong > 0) have + conn.contentLengthLong else -1L
                totalBytes = total
                lastTick = System.currentTimeMillis()
                conn.inputStream.use { input ->
                    FileOutputStream(part, have > 0).use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = have
                        var last = -1
                        while (true) {
                            if (cancelled || myGen != gen) throw IOException("Cancelled. It will carry on from here next time.")
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            doneBytes = done
                            lastTick = System.currentTimeMillis()
                            if (total > 0) {
                                val p = (done * 100 / total).toInt()
                                if (p != last) { last = p; main.post { onProgress(p) } }
                            }
                        }
                    }
                }
                if (part.length() < s.minBytes) throw IOException("The download stopped early. Try again to carry on.")
                if (!part.renameTo(dest)) throw IOException("Could not save the model file.")
                broken = false
                newerOnline = false
                checkNote = null
                worker.execute { closeEngine() } // the next sentence loads the new file
            } catch (e: Throwable) {
                err = e.message ?: "The download failed."
            }
            if (myGen == gen) {
                lastError = err
                downloading.set(false)
                main.post { onDone(err) }
            }
        }.start()
    }

    /** Deletes the model file and frees the memory it used. */
    fun remove(c: Context) {
        worker.execute {
            closeEngine()
            for (f in listOfNotNull(installedFile(c), file(c))) { f.delete(); File(f.path + ".part").delete() }
            broken = false
        }
    }

    // ---- Running it ----

    private fun closeEngine() {
        try { engine?.close() } catch (_: Throwable) { }
        engine = null
    }

    private fun createEngine(app: Context): LlmInference {
        try {
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelPath(app).absolutePath)
                .setMaxTokens(2048)
                .setPreferredBackend(LlmInference.Backend.CPU)
                .build()
            return LlmInference.createFromOptions(app, options).also { engine = it }
        } catch (e: Throwable) {
            broken = true
            throw e
        }
    }

    /**
     * Rewrites [sentence] as one command in the helper's own words, or gives null when the model has nothing sensible to say.
     * It runs in the background (the first call after a while takes a few seconds to load the model) and [onResult] is called on the main thread.
     * The model frees its memory after 90 seconds without use.
     */
    fun rewrite(c: Context, sentence: String, settingNames: List<String>, onResult: (String?) -> Unit) {
        val app = c.applicationContext
        worker.execute {
            var out: String? = null
            try {
                if (isReady(app) && !broken) {
                    main.removeCallbacks(idleClose)
                    val llm = engine ?: createEngine(app)
                    val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                        .setTopK(1)
                        .setTemperature(0.1f)
                        .build()
                    LlmInferenceSession.createFromOptions(llm, sessionOptions).use { session ->
                        session.addQueryChunk(ModelPrompt.build(sentence, settingNames))
                        out = ModelPrompt.cleanReply(session.generateResponse())
                    }
                }
            } catch (_: Throwable) {
                out = null
            }
            main.postDelayed(idleClose, IDLE_MS)
            main.post { onResult(out) }
        }
    }

    /** Runs a finished prompt and gives the model's raw answer (null when the model is not ready or failed). [onResult] runs on the main thread. */
    fun complete(c: Context, prompt: String, onResult: (String?) -> Unit) {
        val app = c.applicationContext
        worker.execute {
            var out: String? = null
            try {
                if (isReady(app) && !broken) {
                    main.removeCallbacks(idleClose)
                    val llm = engine ?: createEngine(app)
                    val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                        .setTopK(1)
                        .setTemperature(0.1f)
                        .build()
                    LlmInferenceSession.createFromOptions(llm, sessionOptions).use { session ->
                        session.addQueryChunk(prompt)
                        out = session.generateResponse()
                    }
                    lastRunError = if (out.isNullOrBlank()) "the model answered with nothing" else null
                }
            } catch (e: Throwable) {
                out = null
                lastRunError = (e.message ?: e.javaClass.simpleName).take(160)
            }
            main.postDelayed(idleClose, IDLE_MS)
            main.post { onResult(out) }
        }
    }
}

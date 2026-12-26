package com.example.notiftiles

import android.app.Notification
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Style(private val bgL: Long, private val fgL: Long, private val bgD: Long, private val fgD: Long) {
    fun bg(dark: Boolean): Int = (if (dark) bgD else bgL).toInt()
    fun fg(dark: Boolean): Int = (if (dark) fgD else fgL).toInt()
}

object Feed {
    private val DEFAULT = Style(0xFFEDEDF1, 0xFF1B1B1F, 0xFF2B2B31, 0xFFECECEF)
    private val WHATSAPP = Style(0xFFDCF8E6, 0xFF0B6B3A, 0xFF12372A, 0xFF7EE2A8)
    private val FACEBOOK = Style(0xFFDCE9FF, 0xFF1B4FA8, 0xFF172A4A, 0xFF9DC1FF)
    private val PHONE = Style(0xFFFFE0E0, 0xFFA32020, 0xFF4A1C1C, 0xFFFFA3A3)
    private val SMS = Style(0xFFD8F1F4, 0xFF0E6674, 0xFF123B42, 0xFF8FDDE8)
    private val GMAIL = Style(0xFFFFE4DE, 0xFFB3261E, 0xFF4A211C, 0xFFFFB4A8)
    private val OUTLOOK = Style(0xFFD9ECFB, 0xFF0F5C9E, 0xFF14304A, 0xFF8CC6F5)
    private val TEAMS = Style(0xFFE5E3FA, 0xFF4B3FA8, 0xFF2A274F, 0xFFBDB6FF)
    private val INSTAGRAM = Style(0xFFFBE0F0, 0xFFA31F6E, 0xFF4A1A38, 0xFFFFA6D6)
    private val SNAPCHAT = Style(0xFFFFF6C2, 0xFF7A6400, 0xFF4A4210, 0xFFFFE35C)

    val NOTES = Style(0xFFFFE8CC, 0xFF8A4B00, 0xFF4A3016, 0xFFFFC98A)

    @Volatile private var cards: Pair<Int, Int>? = null
    fun useTheme(c: android.content.Context) {
        val bg = Prefs.cardBg(c)
        cards = if (bg == 0) null else Pair(bg, Prefs.cardInk(c))
    }

    fun style(pkg: String): Style {
        val t = cards ?: return appStyle(pkg)
        val bg = t.first.toLong()
        val fg = t.second.toLong()
        return Style(bg, fg, bg, fg)
    }

    private fun appStyle(pkg: String): Style = when {
        pkg.startsWith("com.whatsapp") -> WHATSAPP
        pkg.startsWith("com.facebook") -> FACEBOOK
        pkg.contains("dialer") || pkg.contains("incallui") || pkg.contains("telecom") ||
            pkg == "com.android.phone" || pkg == "com.android.contacts" -> PHONE
        pkg.contains("messaging") || pkg.contains("mms") -> SMS
        pkg == "com.google.android.gm" -> GMAIL
        pkg == "com.microsoft.office.outlook" -> OUTLOOK
        pkg.startsWith("com.microsoft.teams") -> TEAMS
        pkg == "com.instagram.android" -> INSTAGRAM
        pkg == "com.snapchat.android" -> SNAPCHAT
        else -> DEFAULT
    }

    fun isDark(c: Context): Boolean =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    fun alpha(color: Int, a: Int): Int = (color and 0x00FFFFFF) or (a shl 24)

    fun title(n: StatusBarNotification): String =
        n.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()

    fun text(n: StatusBarNotification): String {
        val ex = n.notification.extras
        return (ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
    }

    /**
     * Every message of the chat, oldest first, one line each like the app shows them:
     * "[10:54 PM] Name: text" (today), "[Yesterday, 10:54 PM] ..." or "[11/21, 10:54 PM] ..." (older); the style is
     * chosen in Look & colors. Falls back to inbox lines, then to the single text.
     */
    @Suppress("DEPRECATION")
    fun lines(c: Context, n: StatusBarNotification, unreadOnly: Boolean = false): List<String> =
        rows(c, n, unreadOnly).map { it.line }

    /** One message of a chat, ready to show in a row of its own (stamp = the text in the brackets, empty = none). */
    class Row(val ts: Long, val stamp: String, val who: String, val text: String, val key: String) {
        val line: String
            get() = (if (stamp.isNotEmpty()) "[$stamp] " else "") + (if (who.isNotEmpty()) "$who: " else "") + text
    }

    /** Which message this is, for hiding it one by one (the x on a message row). */
    private fun msgKey(n: StatusBarNotification, ts: Long, who: String, text: String): String =
        n.packageName + "|" + title(n) + "|" + ts + "|" + who + "|" + text.hashCode()

    /**
     * The same messages as [lines], but one object each, so the panel can give every message its own row and its own x.
     * [skipHidden] = false also returns the messages hidden one by one (used to find out whether a chat has any left).
     */
    @Suppress("DEPRECATION")
    fun rows(c: Context, n: StatusBarNotification, unreadOnly: Boolean = false, skipHidden: Boolean = true): List<Row> {
        val ex = n.notification.extras
        val hid: Set<String> = if (skipHidden) Prefs.hiddenMsgs(c) else emptySet()
        val out = ArrayList<Row>()
        var hiddenSome = false
        try {
            val msgs = ArrayList<Notification.MessagingStyle.Message>()
            ex.getParcelableArray(Notification.EXTRA_HISTORIC_MESSAGES)?.let {
                msgs.addAll(Notification.MessagingStyle.Message.getMessagesFromBundleArray(it))
            }
            ex.getParcelableArray(Notification.EXTRA_MESSAGES)?.let {
                msgs.addAll(Notification.MessagingStyle.Message.getMessagesFromBundleArray(it))
            }
            val seen = HashSet<String>()
            val handledTs = if (unreadOnly) handledUntil(c, n) else 0L
            val anySender = msgs.any { it.senderPerson != null }
            for (m in msgs.sortedBy { it.timestamp }) {
                val t = m.text?.toString().orEmpty()
                if (t.isEmpty()) continue
                if (unreadOnly && (m.timestamp <= handledTs || isOwnMsg(n, m, anySender))) continue
                val who = m.senderPerson?.name?.toString().orEmpty()
                val row = Row(m.timestamp, stamp(c, m.timestamp), who, t, msgKey(n, m.timestamp, who, t))
                if (seen.add(row.line)) {
                    if (row.key in hid) hiddenSome = true else out.add(row)
                }
            }
        } catch (e: Exception) {
        }
        // Messages that were all hidden one by one must not come back through the single-text fallback below
        if (out.isNotEmpty() || hiddenSome) return out
        val inbox = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.map { it.toString() }?.filter { it.isNotEmpty() }.orEmpty()
        if (inbox.isNotEmpty()) {
            return inbox.map { Row(0L, "", "", it, msgKey(n, 0L, "", it)) }.filter { it.key !in hid }
        }
        val t = text(n)
        if (t.isEmpty()) return emptyList()
        return listOf(Row(0L, "", "", t, msgKey(n, 0L, "", t))).filter { it.key !in hid }
    }

    /** True when the chat has unread messages and every one of them was hidden one by one with the x on its row. */
    fun allRowsHidden(c: Context, n: StatusBarNotification, hid: Set<String>): Boolean {
        if (hid.isEmpty()) return false
        val all = rows(c, n, true, false)
        return all.isNotEmpty() && all.all { it.key in hid }
    }

    /** The text in the brackets in front of a message, by the chosen style ("" = none). */
    private fun stamp(c: Context, ts: Long): String {
        val style = Prefs.stampStyle(c)
        if (style == 3) return ""
        val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ts))
        val full = SimpleDateFormat("M/d, h:mm a", Locale.getDefault()).format(Date(ts))
        if (style == 1) return full
        if (style == 2) return time
        if (android.text.format.DateUtils.isToday(ts)) return time
        if (android.text.format.DateUtils.isToday(ts + android.text.format.DateUtils.DAY_IN_MILLIS)) return "Yesterday, $time"
        return full
    }

    /**
     * The photo that came with the notification, if the app gives us one (a big picture, or the picture of a photo
     * message). Not the sender's avatar. Blocking: call it from a background thread. Null when there is none or when
     * the app does not let other apps read it.
     */
    @Suppress("DEPRECATION")
    fun picture(c: Context, n: StatusBarNotification, maxPx: Int): Bitmap? {
        val ex = n.notification.extras
        try {
            val raw = ex.get(Notification.EXTRA_PICTURE_ICON) ?: ex.get(Notification.EXTRA_PICTURE)
            if (raw is Bitmap) return if (looksLikeGlyph(raw)) null else raw
            if (raw is android.graphics.drawable.Icon) {
                val d = raw.loadDrawable(c)
                if (d != null) {
                    val w = d.intrinsicWidth
                    val h = d.intrinsicHeight
                    if (w > 0 && h > 0) {
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        d.setBounds(0, 0, w, h)
                        d.draw(Canvas(bmp))
                        return if (looksLikeGlyph(bmp)) null else bmp
                    }
                }
            }
        } catch (e: Exception) {
        }
        try {
            val arr = ex.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
            val msgs = Notification.MessagingStyle.Message.getMessagesFromBundleArray(arr)
            for (m in msgs.sortedByDescending { it.timestamp }) {
                val uri = m.dataUri ?: continue
                val mime = m.dataMimeType ?: continue
                if (!mime.startsWith("image/")) continue
                val b = decode(c, uri, maxPx)
                if (b != null) return b
            }
        } catch (e: Exception) {
        }
        return null
    }

    /** A photo or video that came with the message: [bmp] is the picture / first frame, [videoUri] plays the video. */
    class Media(val bmp: Bitmap?, val videoUri: Uri?, val isVideo: Boolean)

    /**
     * The newest photo or video of the chat notification, if the app lets us read it. Blocking: call from a
     * background thread. For a video with a readable file it gives its first frame and the file to play; when the app
     * only gives a still picture for a video, isVideo is true but videoUri is null.
     */
    @Suppress("DEPRECATION")
    fun media(c: Context, n: StatusBarNotification, maxPx: Int): Media? {
        try {
            val arr = n.notification.extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            if (arr != null) {
                val msgs = Notification.MessagingStyle.Message.getMessagesFromBundleArray(arr)
                val videoWord = Regex("🎥|video|فيديو", RegexOption.IGNORE_CASE)
                for (m in msgs.sortedByDescending { it.timestamp }) {
                    val uri = m.dataUri ?: continue
                    val mime = m.dataMimeType ?: continue
                    if (mime.startsWith("video/")) return Media(frame(c, uri, maxPx), uri, true)
                    if (mime.startsWith("image/")) {
                        val b = decode(c, uri, maxPx) ?: continue
                        return Media(b, null, videoWord.containsMatchIn(m.text?.toString().orEmpty()))
                    }
                }
            }
        } catch (e: Exception) {
        }
        val p = picture(c, n, maxPx) ?: return null
        return Media(p, null, false)
    }

    private fun frame(c: Context, uri: Uri, maxPx: Int): Bitmap? {
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(c, uri)
            val f = r.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (f != null && f.width > maxPx) Bitmap.createScaledBitmap(f, maxPx, f.height * maxPx / f.width, true) else f
        } catch (e: Exception) {
            null
        } finally {
            try {
                r.release()
            } catch (e: Exception) {
            }
        }
    }

    private fun decode(c: Context, uri: Uri, maxPx: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
            val o = BitmapFactory.Options()
            o.inSampleSize = sample
            c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Some apps (Snapchat) hand over a flat icon (a chat bubble) instead of the real photo. A real photo has many
     * colours and no see-through areas; an icon has few colours or lots of transparency.
     */
    private fun looksLikeGlyph(b: Bitmap): Boolean {
        if (b.width <= 0 || b.height <= 0) return true
        return try {
            val n = 24
            var clear = 0
            val colours = HashSet<Int>()
            for (iy in 0 until n) {
                for (ix in 0 until n) {
                    val px = b.getPixel(ix * (b.width - 1) / (n - 1), iy * (b.height - 1) / (n - 1))
                    if ((px ushr 24) < 40) clear++ else colours.add((px and 0xF0F0F0) or 0xFF000000.toInt())
                }
            }
            // few colours only means "icon" for a small picture: a big black story card with white text is a real picture
            val big = maxOf(b.width, b.height) >= 200
            clear > n * n / 4 || (colours.size <= 4 && !big)
        } catch (e: Exception) {
            false
        }
    }

    private val PHOTO_WORDS = Regex(
        "(sent|shared)\\b.{0,14}\\b(photo|image|picture|video|snap|reel|story|gif|sticker)|^\\s*(📷|🖼|📹|🎥)|أرسل.*(صورة|فيديو)|صورة|فيديو",
        RegexOption.IGNORE_CASE
    )

    /** True when the newest message only says that a photo / video / snap was sent (the app gives no picture for it). */
    fun photoHint(c: Context, n: StatusBarNotification): Boolean {
        val last = lines(c, n).lastOrNull() ?: return false
        val body = last.replace(Regex("^\\[[^\\]]*\\]\\s*"), "")
        return PHOTO_WORDS.containsMatchIn(body)
    }

    // ---- What is new: decided by the time of the MESSAGES, never by when the app re-posted the notification ----
    // (Apps re-post a chat after every reply / read; that must not bring an answered message back.)

    @Suppress("DEPRECATION")
    private fun messageList(n: StatusBarNotification): List<Notification.MessagingStyle.Message> = try {
        val arr = n.notification.extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (arr == null) emptyList() else Notification.MessagingStyle.Message.getMessagesFromBundleArray(arr)
    } catch (e: Exception) {
        emptyList()
    }

    fun hasMessages(n: StatusBarNotification): Boolean = messageList(n).isNotEmpty()

    /** Time of the newest message; the post time when the app gives no message list (or no usable times). */
    fun newestTs(n: StatusBarNotification): Long {
        val t = messageList(n).maxOfOrNull { it.timestamp } ?: 0L
        return if (t > 0L) t else n.postTime
    }

    /** What to store in Prefs.markHandled when this chat is read: everything up to now, including its newest message. */
    fun handledStamp(n: StatusBarNotification): Long = maxOf(n.postTime, newestTs(n))

    /** Is [m] written by the phone's owner? (no sender = the owner, as in Android's own MessagingStyle) */
    @Suppress("DEPRECATION")
    private fun isOwnMsg(n: StatusBarNotification, m: Notification.MessagingStyle.Message, anySender: Boolean): Boolean {
        val p = m.senderPerson ?: return anySender
        val ex = n.notification.extras
        val name = p.name?.toString().orEmpty()
        val user = try {
            ex.get(Notification.EXTRA_MESSAGING_PERSON) as? android.app.Person
        } catch (e: Exception) {
            null
        }
        if (user != null) {
            val uk = user.key
            if (uk != null && uk == p.key) return true
            val un = user.name?.toString().orEmpty()
            if (un.isNotEmpty() && un == name) return true
        }
        val self = ex.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME)?.toString().orEmpty()
        return name == "You" || name == "أنت" || (self.isNotEmpty() && name == self)
    }

    // ---- Done / answered: remembered per notification AND per conversation (an app may re-post under a new key) ----

    /** Identifies one chat ("package|title") for mute and snooze; null when the notification has no title. */
    fun chatKey(n: StatusBarNotification): String? {
        val t = title(n)
        return if (t.isEmpty()) null else n.packageName + "|" + t
    }

    /** Hide this chat for [minutes] (0 = wake it again). Nothing is removed from the phone. */
    fun snoozeChat(c: Context, n: StatusBarNotification, until: Long) {
        Prefs.setChatSnooze(c, chatKey(n) ?: n.key, until)
        Extras.tick(c)
    }

    private fun convKey(n: StatusBarNotification): String? {
        val t = title(n)
        return if (t.isEmpty()) null else "conv:" + n.packageName + "|" + t
    }

    /** The time up to which this chat counts as done (read or answered). */
    fun handledUntil(c: Context, n: StatusBarNotification, map: Map<String, Long> = Prefs.handledMap(c)): Long {
        val a = map[n.key] ?: 0L
        val b = convKey(n)?.let { map[it] } ?: 0L
        return maxOf(a, b)
    }

    /** The time up to which the x (a plain dismiss, like a swipe) hid this chat. Unlike "done" it does not hide older lines. */
    fun dismissedUntil(c: Context, n: StatusBarNotification, map: Map<String, Long> = Prefs.handledMap(c)): Long {
        val a = map["dis:" + n.key] ?: 0L
        val b = convKey(n)?.let { map["dis:$it"] } ?: 0L
        return maxOf(a, b)
    }

    /** x on a card: hide what is there now, like swiping the notification; older unread lines come back with the next message. */
    fun markDismissed(c: Context, n: StatusBarNotification, until: Long) {
        Prefs.markHandled(c, "dis:" + n.key, until)
        convKey(n)?.let { Prefs.markHandled(c, "dis:$it", until) }
    }

    fun markDone(c: Context, n: StatusBarNotification, until: Long) {
        Prefs.markHandled(c, n.key, until)
        convKey(n)?.let { Prefs.markHandled(c, it, until) }
    }

    // ---- Read for good ----
    // Some apps (Facebook: "Waiting for you: 20 messages ...") post the same notification again and again with a newer time,
    // so a time-based "done" is not enough. When you mark such a notification read we also remember what it said; a re-post
    // with the same words stays hidden (with the numbers ignored too, if that switch is on). Chats with a message list are
    // left out: they are told apart by the time of each message, and the same short answer may arrive twice.

    private fun contentOf(n: StatusBarNotification): String =
        n.packageName + "|" + title(n).trim() + "|" + text(n).trim()

    private fun sigExact(n: StatusBarNotification): String {
        val s = contentOf(n)
        return "x:" + s.length + ":" + s.hashCode()
    }

    private fun sigLoose(n: StatusBarNotification): String {
        val s = contentOf(n).replace(Regex("[0-9\\u0660-\\u0669]+"), "#")
        return "n:" + s.length + ":" + s.hashCode()
    }

    /** Call when the person marks a notification read or opens it: its identical re-posts stay hidden. */
    fun markReadSticky(c: Context, n: StatusBarNotification) {
        if (hasMessages(n)) return
        Prefs.addReadSig(c, sigExact(n))
        if (Prefs.readRepeatNumbers(c)) Prefs.addReadSig(c, sigLoose(n))
    }

    fun isReadRepeat(c: Context, n: StatusBarNotification, sigs: Map<String, Long>): Boolean {
        if (sigs.isEmpty() || hasMessages(n)) return false
        if (sigs.containsKey(sigExact(n))) return true
        return Prefs.readRepeatNumbers(c) && sigs.containsKey(sigLoose(n))
    }

    private class Sent(val pkg: String, val title: String, val text: String, val time: Long)

    private val sentList = java.util.concurrent.CopyOnWriteArrayList<Sent>()

    /** Remember a reply sent from the panel, so the app's re-post with that very text is never shown as new. */
    fun rememberSent(n: StatusBarNotification, text: String) {
        val now = System.currentTimeMillis()
        sentList.removeAll { now - it.time > 600000L }
        sentList.add(Sent(n.packageName, title(n), text.trim(), now))
    }

    private fun matchesSent(n: StatusBarNotification): Boolean {
        if (sentList.isEmpty()) return false
        val now = System.currentTimeMillis()
        sentList.removeAll { now - it.time > 600000L }
        val m = messageList(n).maxByOrNull { it.timestamp }
        val t = (m?.text?.toString() ?: text(n)).trim()
        if (t.isEmpty()) return false
        val ttl = title(n)
        return sentList.any {
            it.pkg == n.packageName && (it.title.isEmpty() || ttl.isEmpty() || it.title == ttl) &&
                (t == it.text || t.endsWith(": " + it.text))
        }
    }

    /** True when the newest message of the chat was written by the phone's owner (so there is nothing new to read). */
    fun ownLast(n: StatusBarNotification): Boolean {
        if (matchesSent(n)) return true
        val l = messageList(n)
        val last = l.maxByOrNull { it.timestamp } ?: return false
        return isOwnMsg(n, last, l.any { it.senderPerson != null })
    }

    /** All messages, one per line. */
    fun fullText(c: Context, n: StatusBarNotification): String =
        lines(c, n, true).ifEmpty { lines(c, n) }.let {
            if (it.size > 5) listOf("… " + (it.size - 5) + " earlier") + it.takeLast(5) else it
        }.joinToString("\n")

    /**
     * What this app gives us for a notification: the names and kinds of its fields and the type of each message's
     * attachment (never the texts). Shown by a long press on the photo box, to see whether any picture is offered.
     */
    @Suppress("DEPRECATION")
    fun debugDump(n: StatusBarNotification): String {
        val ex = n.notification.extras
        val sb = StringBuilder()
        sb.append(n.packageName).append('\n')
        for (k in ex.keySet().sorted()) {
            val v = try {
                ex.get(k)
            } catch (e: Exception) {
                null
            }
            val d = when (v) {
                null -> "null"
                is CharSequence -> "text(" + v.length + ")"
                is Bitmap -> "BITMAP " + v.width + "x" + v.height
                is android.graphics.drawable.Icon -> "ICON"
                is Array<*> -> "array(" + v.size + ")"
                else -> v.javaClass.simpleName
            }
            sb.append(k.removePrefix("android.")).append(": ").append(d).append('\n')
        }
        for (m in messageList(n)) {
            sb.append("message: mime=").append(m.dataMimeType).append(" uri=").append(if (m.dataUri == null) "none" else "yes").append('\n')
        }
        return sb.toString()
    }

    /** The latest [k] messages, one per line (newest at the bottom). */
    fun recentText(c: Context, n: StatusBarNotification, k: Int): String = lines(c, n, true).takeLast(k).joinToString("\n")

    fun label(c: Context, pkg: String): String = try {
        c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    fun iconBitmap(c: Context, pkg: String, px: Int): Bitmap? = try {
        val d = c.packageManager.getApplicationIcon(pkg)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, px, px)
        d.draw(Canvas(bmp))
        bmp
    } catch (e: Exception) {
        null
    }

    /** Tile colours of one app: the colour picked for it in Look & colors, else the built-in style. */
    fun style(c: Context, pkg: String): Style {
        val own = Prefs.appColor(c, pkg)
        if (own == 0) return style(pkg)
        val bg = own.toLong() and 0xFFFFFFFFL
        val fg = Look.contrast(own).toLong() and 0xFFFFFFFFL
        return Style(bg, fg, bg, fg)
    }

    /** [showAlways]: the panel passes true so it still lists messages hidden by snooze / quiet hours. */
    fun items(c: Context, showAlways: Boolean = false): List<StatusBarNotification> {
        val svc = NotifListener.instance ?: return emptyList()
        if (!showAlways && Extras.quietActive(c)) return emptyList()
        val enabled = Prefs.enabled(c)
        val muted = Prefs.muted(c)
        val pinned = Prefs.pinned(c)
        val handled = Prefs.handledMap(c)
        val readSigs = Prefs.readSigs(c)
        val all: List<StatusBarNotification> = try {
            svc.activeNotifications?.toList() ?: emptyList()
        } catch (e: Exception) {
            return emptyList()
        }
        val withKids = all
            .filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .map { it.packageName to it.notification.group }
            .toSet()
        val mutedChats = Prefs.mutedChats(c)
        val snoozedChats = Prefs.chatSnoozeMap(c)
        val hidMsgs = Prefs.hiddenMsgs(c)
        val badWords = words(Prefs.muteWords(c))
        val vips = words(Prefs.vipNames(c))
        val maxAge = Prefs.maxAgeHours(c) * 3_600_000L
        val now = System.currentTimeMillis()
        return all
            // alpha172: a note reminder (its own channel) shows in the message tiles when it rings; the app's other notifications stay out
            .filter { (it.notification.channelId == "reminders_alarm" || it.notification.channelId == "reminders_pending") || (it.packageName in enabled && it.packageName != c.packageName) }
            .filter { it.packageName !in muted }
            .filter { (it.notification.flags and Notification.FLAG_ONGOING_EVENT) == 0 }
            .filter { newestTs(it) > maxOf(handledUntil(c, it, handled), dismissedUntil(c, it, handled)) }
            .filter { !isReadRepeat(c, it, readSigs) }
            .filter { !ownLast(it) }
            .filter { n -> hidMsgs.isEmpty() || !allRowsHidden(c, n, hidMsgs) }
            .filter { n -> chatKey(n).let { k -> k == null || k !in mutedChats } }
            .filter { n -> (snoozedChats[chatKey(n) ?: n.key] ?: 0L) <= now }
            .filter { title(it).isNotEmpty() || text(it).isNotEmpty() }
            .filter {
                val summary = (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                !summary || (it.packageName to it.notification.group) !in withKids
            }
            .filter { n ->
                badWords.isEmpty() || (title(n) + " " + text(n)).lowercase().let { t -> badWords.none { w -> t.contains(w) } }
            }
            .filter { maxAge == 0L || now - newestTs(it) <= maxAge }
            .sortedWith(compareByDescending<StatusBarNotification> { n -> vips.isNotEmpty() && title(n).lowercase().let { t -> vips.any { w -> t.contains(w) } } }
                .then(order(c, pinned)))
    }

    /** "mum, promo , offer" -> [mum, promo, offer] (lower case, no empty ones). */
    private fun words(raw: String): List<String> =
        raw.split(",", "\n").map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    /** Pinned apps first, then the order chosen in Look & colors (newest first unless changed). */
    private fun order(c: Context, pinned: Set<String>): Comparator<StatusBarNotification> {
        val pinFirst = compareByDescending<StatusBarNotification> { it.packageName in pinned }
        return when (Prefs.sortMode(c)) {
            1 -> pinFirst.thenBy { it.postTime }
            2 -> {
                val mine = Prefs.appOrder(c)
                pinFirst
                    .thenBy { val i = mine.indexOf(it.packageName); if (i < 0) Int.MAX_VALUE else i }
                    .thenByDescending { it.postTime }
            }
            3 -> {
                val names = HashMap<String, String>()
                pinFirst
                    .thenBy { names.getOrPut(it.packageName) { label(c, it.packageName).lowercase() } }
                    .thenByDescending { it.postTime }
            }
            else -> pinFirst.thenByDescending { it.postTime }
        }
    }

    /**
     * Removes these notifications from the phone's shade. Apps like Gmail also post a group "summary" (the "2 new messages" bar):
     * the panel hides it, so removing only the messages left that bar behind. When the last message of a group goes, its summary goes too.
     */
    fun cancelKeys(svc: android.service.notification.NotificationListenerService?, keys: List<String>) {
        if (svc == null || keys.isEmpty()) return
        val ks = keys.toSet()
        val all = ArrayList<String>(ks)
        try {
            val active = svc.activeNotifications?.toList() ?: emptyList()
            val groups = active.filter { it.key in ks }.map { it.groupKey }.distinct()
            for (g in groups) {
                val same = active.filter { it.groupKey == g }
                val left = same.filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 && it.key !in ks }
                if (left.isEmpty()) {
                    for (sm in same) if ((sm.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 && sm.isClearable) all.add(sm.key)
                }
            }
        } catch (e: Exception) {
        }
        try { svc.cancelNotifications(all.distinct().toTypedArray()) } catch (e: Exception) { }
    }
}

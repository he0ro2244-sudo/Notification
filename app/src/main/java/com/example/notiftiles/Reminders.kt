package com.example.notiftiles

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import org.json.JSONArray
import org.json.JSONObject

/** v1.1.221: a note can be made a reminder. The text comes back as a notification at the time you pick (kept over reboots). */
object Reminders {
    const val ACTION_FIRE = "com.example.notiftiles.REMINDER_FIRE"
    // v1.1.229: a new channel (a channel keeps its sound for life, so the old silent one is deleted): alarm ringtone at alarm volume
    private const val CHANNEL = "reminders_alarm"
    private const val OLD_CHANNEL = "reminders"
    const val ACTION_SNOOZE = "com.example.notiftiles.REMINDER_SNOOZE"
    const val ACTION_OFF = "com.example.notiftiles.REMINDER_OFF"
    const val SNOOZE_MIN = 10

    class Item(val id: Int, val at: Long, val text: String, val clock: Boolean = false)

    /** Turned off a moment ago: the system may still list the notification for an instant. */
    private val dismissed = java.util.Collections.synchronizedSet(HashSet<Int>())

    private fun sp(c: Context) = c.getSharedPreferences("nt", Context.MODE_PRIVATE)

    private fun load(c: Context): MutableList<Item> {
        val out = ArrayList<Item>()
        try {
            val a = JSONArray(sp(c).getString("reminders", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Item(o.getInt("id"), o.getLong("at"), o.getString("text"), o.optBoolean("clock")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun save(c: Context, list: List<Item>) {
        val a = JSONArray()
        for (r in list) a.put(JSONObject().put("id", r.id).put("at", r.at).put("text", r.text).put("clock", r.clock))
        sp(c).edit().putString("reminders", a.toString()).apply()
    }

    private fun pending(c: Context, id: Int): PendingIntent = PendingIntent.getBroadcast(
        c, 6000 + id,
        Intent(c, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** True when the phone lets this app ring at the exact minute. */
    fun exactAllowed(c: Context): Boolean =
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    private fun arm(c: Context, r: Item) {
        try {
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, pending(c, r.id))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, pending(c, r.id))
        } catch (e: Exception) {
        }
    }

    /** True when a Clock alarm was stopped: the phone's next alarm is now later than it, or there is none. */
    private fun stopped(c: Context, r: Item): Boolean {
        if (!r.clock) return false
        // the Clock app needs a moment to set a new alarm
        if (System.currentTimeMillis() - sp(c).getLong("clock_added_${r.id}", 0L) < 15_000L) return false
        val next = (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).nextAlarmClock
        return next == null || next.triggerTime > r.at + 60_000L
    }

    /** Asks the Clock app to dismiss the alarm with this label. */
    fun stopInClock(c: Context, text: String) {
        try {
            c.startActivity(Intent(android.provider.AlarmClock.ACTION_DISMISS_ALARM)
                .putExtra(android.provider.AlarmClock.EXTRA_ALARM_SEARCH_MODE, android.provider.AlarmClock.ALARM_SEARCH_MODE_LABEL)
                .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            android.widget.Toast.makeText(c, "Stop it in the Clock app", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** Remembers a reminder and sets its alarm. */
    fun add(c: Context, at: Long, text: String, clock: Boolean = false) {
        val list = load(c)
        val id = sp(c).getInt("reminder_next", 1)
        sp(c).edit().putInt("reminder_next", id + 1).apply()
        val r = Item(id, at, text, clock)
        list.add(r)
        save(c, list)
        if (clock) sp(c).edit().putLong("clock_added_$id", System.currentTimeMillis()).apply()
        arm(c, r)
        bellChanged(c)
    }

    /** alpha177: how many reminders are still waiting (the bell in the widget shows this number). */
    fun pendingCount(c: Context): Int {
        val now = System.currentTimeMillis()
        return load(c).count { it.at > now && !stopped(c, it) } + ringing(c).size
    }

    fun waiting(c: Context): List<Item> = load(c).filter { it.at > System.currentTimeMillis() && !stopped(c, it) }.sortedBy { it.at }

    /** Reminders that have rung and were not turned off yet (their notification is still there). */
    fun ringing(c: Context): List<Item> = try {
        (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).activeNotifications
            .filter { it.notification.channelId == CHANNEL && (it.id - 8000) !in dismissed }
            .map { Item(it.id - 8000, it.postTime, it.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString() ?: "") }
    } catch (e: Exception) { emptyList() }

    /** Turns a reminder off, whether it is ringing or still waiting. */
    fun off(c: Context, id: Int) {
        dismissed.add(id)
        try { c.getSystemService(android.os.Vibrator::class.java)?.cancel() } catch (e: Exception) { }
        try { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(c, id)) } catch (e: Exception) { }
        try { c.stopService(Intent(c, ReminderRingService::class.java)) } catch (e: Exception) { }
        clearOldNotice(c, id)
        save(c, load(c).filter { it.id != id })
        bellChanged(c)
    }

    fun snooze(c: Context, id: Int, text: String) {
        off(c, id)
        add(c, System.currentTimeMillis() + SNOOZE_MIN * 60_000L, text)
    }

    /** Hands the reminder to the phone's Clock app. An alarm has only a time of day, so this is for the next 24 hours. */
    fun toClock(c: Context, at: Long, text: String): Boolean {
        if (at - System.currentTimeMillis() >= 24 * 3600_000L) return false
        val t = java.util.Calendar.getInstance().apply { timeInMillis = at }
        return try {
            c.startActivity(Intent(android.provider.AlarmClock.ACTION_SET_ALARM)
                .putExtra(android.provider.AlarmClock.EXTRA_HOUR, t.get(java.util.Calendar.HOUR_OF_DAY))
                .putExtra(android.provider.AlarmClock.EXTRA_MINUTES, t.get(java.util.Calendar.MINUTE))
                .putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, text)
                .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) { false }
    }

    fun action(c: Context, id: Int, text: String, snooze: Boolean): PendingIntent = PendingIntent.getBroadcast(
        c, 10_000 + id * 2 + (if (snooze) 0 else 1),
        Intent(c, ReminderReceiver::class.java).setAction(if (snooze) ACTION_SNOOZE else ACTION_OFF).putExtra("id", id).putExtra("text", text),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** The Snooze and Off buttons under a ringing reminder. */
    fun buttons(c: Context, id: Int, text: String): List<android.app.Notification.Action> =
        listOf(ACTION_SNOOZE to "Snooze $SNOOZE_MIN min", ACTION_OFF to "Off").mapIndexed { i, (action, label) ->
            val pi = PendingIntent.getBroadcast(c, 10_000 + id * 2 + i,
                Intent(c, ReminderReceiver::class.java).setAction(action).putExtra("id", id).putExtra("text", text),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            android.app.Notification.Action.Builder(null, label, pi).build()
        }

    /** alpha177: the bell does not post a message any more; this clears a notice left by an older build. */
    private fun clearOldNotice(c: Context, id: Int) {
        try {
            (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(8000 + id)
        } catch (e: Exception) {
        }
    }

    /** Bell changed: redraw the widget and let it wiggle. */
    private fun bellChanged(c: Context) {
        try {
            TilesWidget.rebuildAll(c)
            Alive.go(c, "bell", 1600)
        } catch (e: Exception) {
        }
    }

    /** Sets the alarms again after a restart or an update. One that came due while the phone was off rings now. */
    fun rearm(c: Context) {
        for (r in load(c)) if (!r.clock || r.at > System.currentTimeMillis()) arm(c, r)
    }

    fun fire(c: Context, id: Int) {
        val list = load(c)
        val r = list.firstOrNull { it.id == id } ?: return
        list.remove(r)
        save(c, list)
        dismissed.remove(id)
        bellChanged(c)
        if (r.clock) return // the Clock app does the ringing
        try {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ch = NotificationChannel(CHANNEL, "Note reminders (alarm sound)", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Rings like an alarm when a note reminder is due"
            ch.setSound(sound, AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            ch.enableVibration(true)
            ch.vibrationPattern = longArrayOf(0, 700, 300, 700, 300, 700)
            ch.lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            // Rings through Do Not Disturb when the phone allows it for this app
            ch.setBypassDnd(true)
            nm.createNotificationChannel(ch)
            nm.deleteNotificationChannel(OLD_CHANNEL)
            val open = PendingIntent.getActivity(
                c, 7000 + id, Intent(c, PanelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = android.app.Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Reminder")
                .setContentText(r.text)
                .setStyle(android.app.Notification.BigTextStyle().bigText(r.text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(android.app.Notification.CATEGORY_ALARM)
                .apply { for (b in buttons(c, id, r.text)) addAction(b) }
                .build()
            // alpha190: it stays until Snooze, Off or a swipe; ReminderRingService does the ringing for a minute
            nm.notify(8000 + id, n)
            bellChanged(c) // the bell stays while it is ringing
        } catch (e: Exception) {
        }
        // v1.1.257: do not trust the notification channel for sound (ColorOS often silences it): ring ourselves too
        try {
            val svc = Intent(c, ReminderRingService::class.java).putExtra("id", id).putExtra("text", r.text)
            c.startForegroundService(svc)
        } catch (e: Exception) {
        }
    }

    /** Opens the phone's "Alarms & reminders" page for this app (needed to ring at the exact minute). */
    fun askExact(c: Context) {
        try {
            c.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                android.net.Uri.parse("package:" + c.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
        }
    }
}

/** Rings the alarm sound itself (alarm volume) for up to a minute, until the reminder notification is tapped or swiped away. */
class ReminderRingService : android.app.Service() {
    private var player: android.media.MediaPlayer? = null
    private var vib: android.os.Vibrator? = null
    private val h = android.os.Handler(android.os.Looper.getMainLooper())
    private var nid = -1

    override fun onBind(i: Intent?): android.os.IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val id = i?.getIntExtra("id", -1) ?: -1
        nid = 8000 + id
        // a second reminder while one rings: end the first sound before starting
        try { player?.release() } catch (e: Exception) {}
        player = null
        val text = i?.getStringExtra("text") ?: ""
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel("reminders_ring", "Reminder ringing", NotificationManager.IMPORTANCE_LOW)
            ch.setSound(null, null)
            nm.createNotificationChannel(ch)
            val n = android.app.Notification.Builder(this, "reminders_ring")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Reminder ringing")
                .setContentText(text)
                .apply { for (b in Reminders.buttons(this@ReminderRingService, id, text)) addAction(b) }
                .build()
            startForeground(8500, n)
        } catch (e: Exception) {
        }
        if (i?.action == "STOP") { stopAll(); return START_NOT_STICKY }
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player = android.media.MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@ReminderRingService, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
        }
        try {
            vib = getSystemService(android.os.Vibrator::class.java)
            vib?.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 700, 300, 700, 300, 700), 0),
                android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_ALARM))
        } catch (e: Exception) {
        }
        h.removeCallbacksAndMessages(null)
        h.postDelayed({ stopAll() }, 60_000L)
        h.postDelayed({ TilesWidget.refresh(applicationContext) }, 800L)
        // stop as soon as the reminder notification is gone (tapped or swiped)
        h.postDelayed(object : Runnable {
            override fun run() {
                val gone = try {
                    (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                        .activeNotifications.none { it.id == nid }
                } catch (e: Exception) { false }
                if (gone) stopAll() else h.postDelayed(this, 1000L)
            }
        }, 2000L)
        return START_NOT_STICKY
    }

    private fun stopAll() {
        try { player?.stop(); player?.release() } catch (e: Exception) {}
        player = null
        try { vib?.cancel() } catch (e: Exception) {}
        h.removeCallbacksAndMessages(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        // alpha193: the vibration repeats until it is cancelled, so it must end with the service
        try { vib?.cancel() } catch (e: Exception) {}
        try { player?.release() } catch (e: Exception) {}
        h.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            Reminders.ACTION_FIRE -> Reminders.fire(c, i.getIntExtra("id", -1))
            Reminders.ACTION_SNOOZE -> Reminders.snooze(c, i.getIntExtra("id", -1), i.getStringExtra("text") ?: "")
            Reminders.ACTION_OFF -> Reminders.off(c, i.getIntExtra("id", -1))
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Reminders.rearm(c)
        }
    }
}

/** alpha190: tap the bell: the reminders that are ringing or waiting, each with Snooze and Off. */
class ReminderActivity : android.app.Activity() {
    override fun onCreate(state: android.os.Bundle?) {
        super.onCreate(state)
        show()
    }

    private fun show() {
        val items = Reminders.ringing(this) + Reminders.waiting(this)
        if (items.isEmpty()) { finish(); return }
        val now = System.currentTimeMillis()
        // alpha235: each reminder has its own Edit and Delete
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val list = android.widget.LinearLayout(this)
        list.orientation = android.widget.LinearLayout.VERTICAL
        list.setPadding(dp(20), dp(8), dp(12), 0)
        var dialog: android.app.AlertDialog? = null
        for (r in items) {
            val time = if (r.at <= now) "Now" else android.text.format.DateFormat.format("EEE d MMM, HH:mm", r.at)
            val row = android.widget.LinearLayout(this)
            row.gravity = android.view.Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(6), 0, dp(6))
            val text = android.widget.TextView(this)
            text.textSize = 16f
            text.text = "$time\n${r.text}" + if (r.clock) "\n(in Clock)" else ""
            text.setOnClickListener { dialog?.dismiss(); choose(r) }
            row.addView(text, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
            for (name in listOf("Edit", "Delete")) {
                val button = android.widget.Button(this, null, android.R.attr.borderlessButtonStyle)
                button.text = name
                button.minWidth = 0
                button.minimumWidth = 0
                button.setPadding(dp(8), 0, dp(8), 0)
                button.setOnClickListener {
                    dialog?.dismiss()
                    if (name == "Edit") edit(r, r.text, r.at) else delete(r)
                }
                row.addView(button, android.widget.LinearLayout.LayoutParams(-2, -2))
            }
            list.addView(row)
        }
        val scroll = android.widget.ScrollView(this)
        scroll.addView(list)
        dialog = android.app.AlertDialog.Builder(this)
            .setTitle("Reminders")
            .setView(scroll)
            .setNegativeButton("Close") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun delete(r: Reminders.Item) {
        Reminders.off(this, r.id)
        if (!r.clock) { show(); return }
        // alpha241: no app can delete a Clock alarm, so open the alarm list to remove it by hand
        try {
            startActivity(android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Delete it in the Clock app", android.widget.Toast.LENGTH_LONG).show()
        }
        finish()
    }

    /** Change the words or the time of one reminder. */
    private fun edit(r: Reminders.Item, words: String, at: Long) {
        val box = android.widget.EditText(this)
        box.setText(words)
        android.app.AlertDialog.Builder(this)
            .setTitle(android.text.format.DateFormat.format("EEE d MMM, HH:mm", at))
            .setView(box)
            .setPositiveButton("Save") { _, _ -> save(r, box.text.toString().trim(), at) }
            .setNeutralButton("Time") { _, _ -> pickTime(r, box.text.toString(), at) }
            .setNegativeButton("Cancel") { _, _ -> show() }
            .setOnCancelListener { show() }
            .show()
    }

    private fun pickTime(r: Reminders.Item, words: String, at: Long) {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = maxOf(at, System.currentTimeMillis())
        val picker = android.app.DatePickerDialog(this, { _, y, m, day ->
            val clock = android.app.TimePickerDialog(this, { _, h, min ->
                cal.set(y, m, day, h, min, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                edit(r, words, cal.timeInMillis)
            }, cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(this))
            clock.setOnCancelListener { edit(r, words, at) }
            clock.show()
        }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH))
        picker.setOnCancelListener { edit(r, words, at) }
        picker.show()
    }

    private fun save(r: Reminders.Item, words: String, at: Long) {
        if (words == r.text && at == r.at) { show(); return }
        val wait = at - System.currentTimeMillis()
        val problem = when {
            words.isEmpty() -> "Type something first"
            wait <= 0L -> "Pick a time in the future"
            r.clock && wait > 24 * 3600_000L -> "Pick a time within 24 hours"
            else -> null
        }
        if (problem != null) {
            android.widget.Toast.makeText(this, problem, android.widget.Toast.LENGTH_LONG).show()
            edit(r, words, at)
            return
        }
        if (r.clock) {
            // the old alarm goes first; if Clock will not take the new one, the old entry stays listed
            Reminders.stopInClock(this, r.text)
            if (!Reminders.toClock(this, at, words)) {
                android.widget.Toast.makeText(this, "Clock did not take it. Check the Clock app", android.widget.Toast.LENGTH_LONG).show()
                finish()
                return
            }
        }
        Reminders.off(this, r.id)
        Reminders.add(this, at, words, r.clock)
        if (r.clock) finish() else show()
    }

    private fun choose(r: Reminders.Item) {
        if (r.clock) {
            android.app.AlertDialog.Builder(this)
                .setTitle(r.text)
                .setItems(arrayOf("Stop")) { _, _ ->
                    Reminders.stopInClock(this, r.text)
                    Reminders.off(this, r.id)
                    finish()
                }
                .setOnCancelListener { finish() }
                .show()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(r.text)
            .setItems(arrayOf("Snooze ${Reminders.SNOOZE_MIN} min", "Off")) { _, i ->
                if (i == 0) Reminders.snooze(this, r.id, r.text) else Reminders.off(this, r.id)
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }
}

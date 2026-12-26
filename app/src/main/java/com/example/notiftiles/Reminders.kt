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
    private const val RING_MS = 60_000L

    class Item(val id: Int, val at: Long, val text: String)

    private fun sp(c: Context) = c.getSharedPreferences("nt", Context.MODE_PRIVATE)

    private fun load(c: Context): MutableList<Item> {
        val out = ArrayList<Item>()
        try {
            val a = JSONArray(sp(c).getString("reminders", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                out.add(Item(o.getInt("id"), o.getLong("at"), o.getString("text")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun save(c: Context, list: List<Item>) {
        val a = JSONArray()
        for (r in list) a.put(JSONObject().put("id", r.id).put("at", r.at).put("text", r.text))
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

    /** Remembers a reminder and sets its alarm. */
    fun add(c: Context, at: Long, text: String) {
        val list = load(c)
        val id = sp(c).getInt("reminder_next", 1)
        sp(c).edit().putInt("reminder_next", id + 1).apply()
        val r = Item(id, at, text)
        list.add(r)
        save(c, list)
        arm(c, r)
        bellChanged(c)
    }

    /** alpha177: how many reminders are still waiting (the bell in the widget shows this number). */
    fun pendingCount(c: Context): Int {
        val now = System.currentTimeMillis()
        return load(c).count { it.at > now }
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
            Alive.go(c, "bell", 1600)
            TilesWidget.refresh(c)
        } catch (e: Exception) {
        }
    }

    /** After a reboot or an update the alarms are gone: set them again (and show any that were missed). */
    fun rearm(c: Context) {
        val now = System.currentTimeMillis()
        for (r in load(c)) if (r.at > now) { arm(c, r); clearOldNotice(c, r.id) } else fire(c, r.id)
    }

    fun fire(c: Context, id: Int) {
        val list = load(c)
        val r = list.firstOrNull { it.id == id } ?: return
        list.remove(r)
        save(c, list)
        bellChanged(c)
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
                .setTimeoutAfter(RING_MS)
                .build()
            // Keeps ringing (like an alarm) until it is tapped or swiped away; stops by itself after a minute
            n.flags = n.flags or android.app.Notification.FLAG_INSISTENT
            nm.notify(8000 + id, n)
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
        val text = i?.getStringExtra("text") ?: ""
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel("reminders_ring", "Reminder ringing", NotificationManager.IMPORTANCE_LOW)
            ch.setSound(null, null)
            nm.createNotificationChannel(ch)
            val stop = PendingIntent.getService(this, 9000 + id,
                Intent(this, ReminderRingService::class.java).setAction("STOP"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = android.app.Notification.Builder(this, "reminders_ring")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Reminder ringing")
                .setContentText(text)
                .addAction(android.app.Notification.Action.Builder(null, "Stop", stop).build())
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
        try { player?.release() } catch (e: Exception) {}
        h.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            Reminders.ACTION_FIRE -> Reminders.fire(c, i.getIntExtra("id", -1))
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Reminders.rearm(c)
        }
    }
}

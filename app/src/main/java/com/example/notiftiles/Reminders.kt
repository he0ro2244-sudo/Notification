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
    }

    /** After a reboot or an update the alarms are gone: set them again (and show any that were missed). */
    fun rearm(c: Context) {
        val now = System.currentTimeMillis()
        for (r in load(c)) if (r.at > now) arm(c, r) else fire(c, r.id)
    }

    fun fire(c: Context, id: Int) {
        val list = load(c)
        val r = list.firstOrNull { it.id == id } ?: return
        list.remove(r)
        save(c, list)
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

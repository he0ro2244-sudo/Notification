package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** A plain news page from free RSS or Atom feeds. Opened from the "Notif Tiles news" launcher icon or Settings. */
class NewsActivity : Activity() {
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val d = resources.displayMetrics.density
        val pad = (12 * d).toInt()

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.addView(button("Refresh") { refresh() })
        bar.addView(button("Sources") { editSources() })

        status = TextView(this)
        status.setTextColor(Color.rgb(190, 200, 220))
        status.textSize = 13f

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(this)
        scroll.addView(list)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.rgb(18, 18, 22))
        root.setPadding(pad, pad, pad, pad)
        root.addView(bar)
        root.addView(status)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        show(NewsFeed.cached(this), "Showing saved news. Tap Refresh for the latest.")
        refresh()
    }

    private fun button(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun refresh() {
        status.text = "Loading..."
        val app = applicationContext
        Thread {
            val result = NewsFeed.refreshAll(app)
            ui.post {
                val note = if (result.errors.isEmpty()) "Updated." else "Some sources failed: " + result.errors.joinToString("; ")
                show(result.items, note)
            }
        }.start()
    }

    private fun show(items: List<NewsFeed.Item>, note: String) {
        status.text = note
        list.removeAllViews()
        if (items.isEmpty()) {
            val t = TextView(this)
            t.text = "No news yet. Add a source with Sources, then tap Refresh."
            t.setTextColor(Color.rgb(190, 200, 220))
            list.addView(t)
            return
        }
        for (item in items) {
            val row = TextView(this)
            row.text = item.title + "\n" + listOf(item.source, item.date).filter { it.isNotEmpty() }.joinToString("  -  ")
            row.setTextColor(Color.WHITE)
            row.textSize = 16f
            row.setPadding(0, 16, 0, 16)
            row.setOnClickListener { open(item.link) }
            list.addView(row)
        }
    }

    private fun open(link: String) {
        if (link.isEmpty()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun editSources() {
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.hint = "One web address (RSS or Atom) per line"
        input.setText(NewsFeed.sources(this).joinToString("\n"))
        AlertDialog.Builder(this).setTitle("News sources").setView(input)
            .setPositiveButton("Save") { _, _ ->
                val urls = input.text.toString().lines().map { it.trim() }.filter { it.startsWith("http") }
                NewsFeed.saveSources(this, urls)
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}

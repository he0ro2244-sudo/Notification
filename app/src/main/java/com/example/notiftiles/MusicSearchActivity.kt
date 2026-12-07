package com.example.notiftiles

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** The small box the search icon of the music tile opens: type a song or an artist, confirm, and YouTube Music opens on the results. */
class MusicSearchActivity : Activity() {

    private lateinit var box: EditText

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER_HORIZONTAL
        root.setPadding(dp(20), dp(24), dp(20), dp(16))
        root.setBackgroundColor(Color.parseColor("#CC000000"))
        root.setOnClickListener { finish() }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(18), dp(16), dp(18), dp(14))
        card.background = GradientDrawable().also { it.setColor(Color.parseColor("#FF23262B")); it.cornerRadius = dp(18).toFloat() }
        card.isClickable = true

        val title = TextView(this)
        title.text = "Search " + Music.searchName(this)
        title.setTextColor(Color.WHITE)
        title.textSize = 17f
        card.addView(title)

        box = EditText(this)
        box.hint = "Song or artist"
        box.setHintTextColor(Color.parseColor("#99FFFFFF"))
        box.setTextColor(Color.WHITE)
        box.isSingleLine = true
        box.inputType = InputType.TYPE_CLASS_TEXT
        box.imeOptions = EditorInfo.IME_ACTION_SEARCH
        box.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEARCH || id == EditorInfo.IME_ACTION_DONE) { go(); true } else false }
        card.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(8) })

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.END
        val cancel = Button(this)
        cancel.text = "Cancel"
        cancel.setOnClickListener { finish() }
        val ok = Button(this)
        ok.text = "Search"
        ok.setOnClickListener { go() }
        row.addView(cancel)
        // The playing app is not YouTube Music: a second button searches there instead
        if (!Music.isYtm(Music.searchPackage(this))) {
            val ytm = Button(this)
            ytm.text = "YouTube Music"
            ytm.setOnClickListener { go(Music.YTM) }
            row.addView(ytm)
        }
        row.addView(ok)
        card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(8) })

        root.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = dp(40) })
        setContentView(root)
    }

    private fun go(pkg: String? = null) {
        val q = box.text.toString().trim()
        if (q.isEmpty()) return
        if (Music.search(this, q, pkg)) finish()
        else Toast.makeText(this, "Could not open a music app or the browser.", Toast.LENGTH_LONG).show()
    }
}

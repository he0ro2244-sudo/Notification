package com.example.notiftiles

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * The music tile's search icon for YouTube Music (and patched copies of it): opens the app, then the accessibility helper
 * taps its Search for you (see RecorderTapService.ytmStep). The app does not open its search screen to other apps.
 */
class YtmSearchLaunch : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = Music.searchPackage(this)
        try {
            val i = packageManager.getLaunchIntentForPackage(pkg)
            if (i == null) {
                Toast.makeText(this, "Could not open the music app", Toast.LENGTH_SHORT).show()
            } else {
                RecorderTapService.ytmSearchUntil = System.currentTimeMillis() + 10000L
                Music.log(this, "helper: opening $pkg, then its Search will be tapped")
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (e: Throwable) {
            Music.log(this, "helper: could not open $pkg (" + e.javaClass.simpleName + ")")
        }
        finish()
    }
}

package com.example.notiftiles

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Opens an app's own Search shortcut (read from the app's list, the same way the panel opens a shortcut you add).
 * If the app will not open it for NotifTiles, the search address opens instead.
 */
class ShortcutLaunch : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        var opened = false
        try {
            val targets = listOfNotNull(
                intent.getStringExtra("intent")?.let { Intent.parseUri(it, Intent.URI_INTENT_SCHEME) },
                intent.getStringExtra("fallback")?.let { Intent.parseUri(it, Intent.URI_INTENT_SCHEME) }
            )
            for (t in targets) {
                try {
                    startActivity(t.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    opened = true
                    break
                } catch (e: Throwable) {
                }
            }
        } catch (e: Throwable) {
        }
        if (!opened) Toast.makeText(this, "Could not open the search", Toast.LENGTH_SHORT).show()
        finish()
    }
}

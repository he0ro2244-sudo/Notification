package com.example.notiftiles

import android.app.Activity
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Bundle
import android.os.Process
import android.widget.Toast

/**
 * Opens an app's own Search item. As the home app, the launcher starts it (dynamic items too), the same as a long press.
 * Otherwise the item's own intent is tried, then the search address.
 */
class ShortcutLaunch : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        var opened = false
        val pkg = intent.getStringExtra("pkg")
        val id = intent.getStringExtra("id")
        if (pkg != null && id != null) {
            try {
                getSystemService(LauncherApps::class.java).startShortcut(pkg, id, null, null, Process.myUserHandle())
                opened = true
            } catch (e: Throwable) {
            }
        }
        if (!opened) {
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
        }
        if (!opened) Toast.makeText(this, "Could not open the search", Toast.LENGTH_SHORT).show()
        finish()
    }
}

package com.example.notiftiles

import android.app.Activity
import android.os.Bundle
import android.widget.FrameLayout

/** A bare host for the real widget RemoteViews in the instrumented render checks. */
class WidgetRenderTestActivity : Activity() {
    lateinit var host: FrameLayout
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = FrameLayout(this)
        host.id = android.R.id.content
        setContentView(host)
    }
}

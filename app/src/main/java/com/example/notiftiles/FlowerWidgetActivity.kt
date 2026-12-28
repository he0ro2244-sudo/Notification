package com.example.notiftiles

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast

/** alpha244: other apps' widgets, opened from a flower petal. With no "id" it adds a new one. */
class FlowerWidgetActivity : Activity() {

    private lateinit var host: AppWidgetHost
    private lateinit var manager: AppWidgetManager
    private var id = 0
    private var adding = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        host = AppWidgetHost(applicationContext, HOST)
        manager = AppWidgetManager.getInstance(this)
        id = state?.getInt("id") ?: intent.getIntExtra("id", 0)
        adding = state?.getBoolean("adding") ?: (id == 0)
        if (!adding) show() else if (state == null) pick()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("id", id)
        out.putBoolean("adding", adding)
    }

    override fun onStart() { super.onStart(); try { host.startListening() } catch (e: Exception) { } }
    override fun onStop() { super.onStop(); try { host.stopListening() } catch (e: Exception) { } }

    private fun pick() {
        val all = manager.installedProviders.map { it to app(it) + ": " + it.loadLabel(packageManager) }
            .sortedBy { it.second.lowercase() }
        AlertDialog.Builder(this)
            .setTitle("Choose a widget")
            .setItems(all.map { it.second }.toTypedArray()) { _, w -> bind(all[w].first) }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun app(p: AppWidgetProviderInfo): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(p.provider.packageName, 0)).toString()
    } catch (e: Exception) { p.provider.packageName }

    private fun bind(p: AppWidgetProviderInfo) {
        id = host.allocateAppWidgetId()
        if (manager.bindAppWidgetIdIfAllowed(id, p.profile, p.provider, null)) configure()
        else try {
            startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, p.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, p.profile), BIND)
        } catch (e: Exception) { fail() }
    }

    private fun configure() {
        if (manager.getAppWidgetInfo(id)?.configure == null) { keep(); return }
        try { host.startAppWidgetConfigureActivityForResult(this, id, 0, CONFIG, null) } catch (e: Exception) { keep() }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (result != RESULT_OK) fail() else if (request == BIND) configure() else keep()
    }

    private fun fail() {
        host.deleteAppWidgetId(id)
        Toast.makeText(this, "Widget not added", Toast.LENGTH_LONG).show()
        finish()
    }

    private fun keep() {
        save(this, ids(this) + id)
        adding = false
        show()
    }

    private fun show() {
        val info = manager.getAppWidgetInfo(id)
        if (info == null) { finish(); return }
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val d = resources.displayMetrics.density
        val h = maxOf(info.minHeight, (180 * d).toInt())
        box.addView(host.createView(applicationContext, id, info), LinearLayout.LayoutParams((320 * d).toInt(), h))
        val remove = Button(this)
        remove.text = "Remove from flower"
        remove.setOnClickListener {
            host.deleteAppWidgetId(id)
            save(this, ids(this) - id)
            finish()
        }
        box.addView(remove)
        setContentView(box)
    }

    companion object {
        private const val HOST = 4401
        private const val BIND = 1
        private const val CONFIG = 2

        private fun sp(c: Context) = c.getSharedPreferences("nt", Context.MODE_PRIVATE)
        fun ids(c: Context): List<Int> = (sp(c).getString("flower_widgets", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }
        private fun save(c: Context, v: List<Int>) = sp(c).edit().putString("flower_widgets", v.joinToString(",")).apply()
        fun label(c: Context, id: Int): String? =
            AppWidgetManager.getInstance(c).getAppWidgetInfo(id)?.loadLabel(c.packageManager)
    }
}

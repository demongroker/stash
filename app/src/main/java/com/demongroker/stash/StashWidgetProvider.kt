package com.demongroker.stash

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** 4x1 widget: cached numbers only, never scans. Reads the last published snapshot. */
class StashWidgetProvider : AppWidgetProvider() {
  override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
    appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, buildViews(context)) }
  }

  companion object {
    fun update(context: Context) {
      runCatching {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, StashWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val views = buildViews(context)
        ids.forEach { mgr.updateAppWidget(it, views) }
      }
    }

    private fun buildViews(context: Context): RemoteViews {
      val p = context.getSharedPreferences("stash_widget", Context.MODE_PRIVATE)
      val hasData = p.getBoolean("hasData", false)
      val scanning = p.getBoolean("scanning", false)
      val needs = p.getInt("needs", 0)
      val heavy = p.getInt("heavy", 0)
      val freePct = p.getInt("freePct", 0)
      val heat = p.getInt("heat", 0)
      val text = when {
        scanning -> "Scanning library…"
        !hasData -> "Scan in Stash"
        else -> "Needs subtitles $needs · Heavy $heavy · Storage $freePct% free · $heat °C"
      }
      val views = RemoteViews(context.packageName, R.layout.stash_widget)
      views.setTextViewText(R.id.widget_text, text)
      val open = Intent(context, MainActivity::class.java).apply {
        action = MainActivity.ACTION_OPEN_TODAY
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
      val pi = PendingIntent.getActivity(
        context, 0, open,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      views.setOnClickPendingIntent(R.id.widget_root, pi)
      return views
    }
  }
}

/** Writes widget prefs from the current in-memory state and refreshes all widgets. */
object WidgetSnapshot {
  fun publish(context: Context) {
    val state = com.demongroker.stash.data.StashState
    val prefs = context.getSharedPreferences("stash_widget", Context.MODE_PRIVATE)
    val total = state.totalBytes
    val freePct = if (total > 0) ((state.freeBytes * 100.0) / total).toInt() else 0
    prefs.edit()
      .putBoolean("hasData", state.scanned || state.titles.isNotEmpty())
      .putBoolean("scanning", state.scanning)
      .putInt("needs", state.needsSubtitles)
      .putInt("heavy", state.heavyFiles)
      .putInt("freePct", freePct)
      .putInt("heat", state.heatC)
      .apply()
    StashWidgetProvider.update(context)
  }
}

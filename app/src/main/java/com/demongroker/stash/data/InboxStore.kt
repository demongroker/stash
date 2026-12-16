package com.demongroker.stash.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

/** One thing shared into Stash: a link/text or a video file. */
data class InboxEntry(
  val id: String,
  val kind: String, // "text" | "video"
  val value: String, // link/text or content URI
  val label: String = "",
  val addedAt: Long = System.currentTimeMillis(),
)

/**
 * Stash Inbox — the share-target sink. Persisted as a JSON array in
 * SharedPreferences (no backend, no network). M3 scope.
 */
object InboxStore {
  private const val PREFS = "stash_prefs"
  private const val KEY = "inbox_entries"
  private const val MAX = 50

  val entries = mutableStateListOf<InboxEntry>()

  fun load(context: Context) {
    val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
    val list = runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        InboxEntry(
          id = o.optString("id"),
          kind = o.optString("kind", "text"),
          value = o.optString("value"),
          label = o.optString("label"),
          addedAt = o.optLong("addedAt"),
        )
      }
    }.getOrDefault(emptyList())
    entries.clear()
    entries.addAll(list)
  }

  private fun save(context: Context) {
    val arr = JSONArray()
    entries.forEach { e ->
      arr.put(
        JSONObject().apply {
          put("id", e.id)
          put("kind", e.kind)
          put("value", e.value)
          put("label", e.label)
          put("addedAt", e.addedAt)
        },
      )
    }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
  }

  fun add(context: Context, kind: String, value: String, label: String = "") {
    if (value.isBlank()) return
    // Re-sharing the same thing moves it to the top instead of duplicating.
    entries.removeAll { it.kind == kind && it.value == value }
    entries.add(0, InboxEntry(id = "${System.currentTimeMillis()}-${entries.size}", kind = kind, value = value, label = label))
    while (entries.size > MAX) entries.removeAt(entries.size - 1)
    save(context)
  }

  fun remove(context: Context, id: String) {
    entries.removeAll { it.id == id }
    save(context)
  }

  fun clear(context: Context) {
    entries.clear()
    save(context)
  }
}

package com.smartx.cinema.player

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.smartx.cinema.synchronization.VideoPlatform
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.cinemaDataStore: DataStore<Preferences> by preferencesDataStore(name = "smartx_cinema_prefs")

data class RecentVideoEntry(
  val url: String,
  val title: String,
  val platform: VideoPlatform,
)

class RecentVideosRepository(private val context: Context) {

  companion object {
    private val KEY_RECENT_VIDEOS = stringPreferencesKey("recent_videos_json")
    private const val MAX_HISTORY = 8
  }

  val recentVideos: Flow<List<RecentVideoEntry>> =
    context.cinemaDataStore.data.map { prefs ->
      val raw = prefs[KEY_RECENT_VIDEOS] ?: "[]"
      parseList(raw)
    }

  suspend fun recordVideo(url: String, title: String, platform: VideoPlatform) {
    context.cinemaDataStore.edit { prefs ->
      val existing = parseList(prefs[KEY_RECENT_VIDEOS] ?: "[]").toMutableList()
      existing.removeAll { it.url == url }
      existing.add(0, RecentVideoEntry(url = url, title = title, platform = platform))
      val trimmed = existing.take(MAX_HISTORY)
      val arr = JSONArray()
      trimmed.forEach { entry ->
        arr.put(
          JSONObject()
            .put("url", entry.url)
            .put("title", entry.title)
            .put("platform", entry.platform.name)
        )
      }
      prefs[KEY_RECENT_VIDEOS] = arr.toString()
    }
  }

  private fun parseList(raw: String): List<RecentVideoEntry> {
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          val platform =
            runCatching { VideoPlatform.valueOf(obj.optString("platform", "YOUTUBE")) }
              .getOrDefault(VideoPlatform.YOUTUBE)
          add(
            RecentVideoEntry(
              url = obj.optString("url"),
              title = obj.optString("title"),
              platform = platform,
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }
}

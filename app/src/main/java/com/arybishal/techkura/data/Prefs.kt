package com.arybishal.techkura.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("techkura", Context.MODE_PRIVATE)

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()

    var countryCode: String
        get() = sp.getString("country", "AE") ?: "AE"
        set(v) = sp.edit().putString("country", v).apply()

    var autoCheckUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit().putBoolean("auto_update", v).apply()

    var lastNewsRefresh: Long
        get() = sp.getLong("news_refresh", 0)
        set(v) = sp.edit().putLong("news_refresh", v).apply()

    private fun stringSet(key: String): MutableSet<String> =
        (sp.getStringSet(key, emptySet()) ?: emptySet()).toMutableSet()

    fun savedArticles(): Set<String> = stringSet("saved_articles")
    fun toggleSavedArticle(id: String): Boolean {
        val s = stringSet("saved_articles")
        val now = if (id in s) { s.remove(id); false } else { s.add(id); true }
        sp.edit().putStringSet("saved_articles", s).apply(); return now
    }

    fun watchlist(): Set<String> = stringSet("watchlist")
    fun toggleWatch(id: String): Boolean {
        val s = stringSet("watchlist")
        val now = if (id in s) { s.remove(id); false } else { s.add(id); true }
        sp.edit().putStringSet("watchlist", s).apply(); return now
    }

    fun cacheNews(items: List<NewsItem>) {
        try {
            val arr = JSONArray()
            items.take(160).forEach { n ->
                arr.put(JSONObject().apply {
                    put("id", n.id); put("title", n.title); put("summary", n.summary)
                    put("body", n.body.take(4000)); put("image", n.imageUrl ?: "")
                    put("link", n.link); put("source", n.sourceName)
                    put("cat", n.category); put("pub", n.publishedAt)
                })
            }
            sp.edit().putString("news_cache", arr.toString()).apply()
        } catch (_: Exception) { }
    }

    fun cachedNews(): List<NewsItem> {
        return try {
            val raw = sp.getString("news_cache", null) ?: return emptyList()
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                NewsItem(o.optString("id"), o.optString("title"), o.optString("summary"),
                    o.optString("body"), o.optString("image").ifBlank { null },
                    o.optString("link"), o.optString("source"), o.optString("cat"),
                    o.optLong("pub"))
            }.filter { it.title.isNotBlank() }
        } catch (_: Exception) { emptyList() }
    }
}

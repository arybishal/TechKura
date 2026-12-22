package com.arybishal.techkura.data

import android.content.Context
import java.io.File

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("techkura", Context.MODE_PRIVATE)
    private val dir: File = context.filesDir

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

    // ---- Offline news cache (files, capped + pruned by NewsStore rules) ----

    private fun file(name: String) = File(dir, name)
    private fun readFile(name: String): String? =
        try { file(name).takeIf { it.exists() }?.readText() } catch (_: Exception) { null }
    private fun writeFile(name: String, text: String) {
        try { file(name).writeText(text) } catch (_: Exception) { }
    }

    fun cacheNews(items: List<NewsItem>) {
        val pruned = NewsStore.pruneItems(items, System.currentTimeMillis())
        writeFile("news_cache.json", NewsStore.encodeItems(pruned))
        sp.edit().remove("news_cache").apply() // migrated from SharedPreferences
    }

    fun cachedNews(): List<NewsItem> {
        val fromFile = NewsStore.decodeItems(readFile("news_cache.json"))
        val items = if (fromFile.isNotEmpty()) fromFile
            else NewsStore.decodeItems(sp.getString("news_cache", null))
        // Prune on read too: month-old stories never show, even offline.
        return NewsStore.pruneItems(items, System.currentTimeMillis())
    }

    fun cachedBodies(): Map<String, NewsStore.CachedBody> =
        NewsStore.pruneBodies(
            NewsStore.decodeBodies(readFile("article_bodies.json")),
            System.currentTimeMillis(), savedArticles(),
        )

    fun cachedBody(id: String): NewsStore.CachedBody? = cachedBodies()[id]

    fun saveBodies(bodies: Map<String, NewsStore.CachedBody>) {
        val pruned = NewsStore.pruneBodies(bodies, System.currentTimeMillis(), savedArticles())
        writeFile("article_bodies.json", NewsStore.encodeBodies(pruned))
    }

    fun saveBody(id: String, body: String) {
        if (body.isBlank()) return
        val all = cachedBodies().toMutableMap()
        all[id] = NewsStore.CachedBody(body.take(NewsStore.MAX_BODY_CHARS), System.currentTimeMillis())
        saveBodies(all)
    }

    /** Bytes used by offline news data (items + article bodies). */
    fun offlineCacheBytes(): Long =
        listOf("news_cache.json", "article_bodies.json")
            .sumOf { try { file(it).length() } catch (_: Exception) { 0L } }

    fun clearOfflineData() {
        listOf("news_cache.json", "article_bodies.json").forEach {
            try { file(it).delete() } catch (_: Exception) { }
        }
        sp.edit().remove("news_cache").apply()
    }

    // ---- Web-fetched phones + saved comparisons (offline snapshots) ----

    fun webPhones(): List<Phone> = ComparisonStore.decodePhones(readFile("web_phones.json"))

    fun saveWebPhone(phone: Phone) {
        val all = (listOf(phone) + webPhones().filterNot { it.id == phone.id })
            .take(ComparisonStore.MAX_SAVED)
        writeFile("web_phones.json", ComparisonStore.encodePhones(all))
    }

    fun savedComparisons(): List<SavedComparison> =
        ComparisonStore.decode(readFile("saved_comparisons.json"))

    fun saveComparison(c: SavedComparison): List<SavedComparison> {
        val updated = ComparisonStore.add(savedComparisons(), c)
        writeFile("saved_comparisons.json", ComparisonStore.encode(updated))
        return updated
    }

    fun deleteComparison(id: String): List<SavedComparison> {
        val updated = savedComparisons().filterNot { it.id == id }
        writeFile("saved_comparisons.json", ComparisonStore.encode(updated))
        return updated
    }

    // ---- My Devices price watch + notifications inbox ----

    fun myDevices(): List<MyDevice> = PriceWatch.decode(readFile("my_devices.json"))

    fun saveMyDevices(list: List<MyDevice>) {
        writeFile("my_devices.json", PriceWatch.encode(list))
    }

    var lastPriceCheck: Long
        get() = sp.getLong("price_check", 0)
        set(v) = sp.edit().putLong("price_check", v).apply()

    fun alerts(): List<AlertItem> =
        Alerts.prune(Alerts.decode(readFile("alerts.json")), System.currentTimeMillis())

    fun saveAlerts(list: List<AlertItem>) {
        writeFile("alerts.json", Alerts.encode(
            Alerts.prune(list, System.currentTimeMillis())))
    }

    /** Add alerts (de-duplicated); returns only the truly new ones. */
    fun addAlerts(incoming: List<AlertItem>): List<AlertItem> {
        val existing = alerts()
        val merged = Alerts.merge(existing, incoming, System.currentTimeMillis())
        saveAlerts(merged)
        val oldKeys = existing.map { it.key }.toSet()
        return merged.filter { it.key !in oldKeys }
    }

    var notifyPrice: Boolean
        get() = sp.getBoolean("notify_price", true)
        set(v) = sp.edit().putBoolean("notify_price", v).apply()
    var notifyAi: Boolean
        get() = sp.getBoolean("notify_ai", true)
        set(v) = sp.edit().putBoolean("notify_ai", v).apply()
    var notifyUpdate: Boolean
        get() = sp.getBoolean("notify_update", true)
        set(v) = sp.edit().putBoolean("notify_update", v).apply()
}

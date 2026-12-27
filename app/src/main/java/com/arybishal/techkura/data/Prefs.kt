package com.arybishal.techkura.data

import android.content.Context
import java.io.File

class Prefs(context: Context) {
    val appContext: Context = context.applicationContext
    private val sp = context.getSharedPreferences("techkura", Context.MODE_PRIVATE)
    private val dir: File = context.filesDir

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()


    /** Liquid Glass (v2.2.0): on/off kill-switch + intensity 0.4x-1.6x. */
    var glassEnabled: Boolean
        get() = sp.getBoolean("glass_enabled", true)
        set(v) = sp.edit().putBoolean("glass_enabled", v).apply()

    var glassIntensity: Float
        get() = sp.getFloat("glass_intensity", 1f).coerceIn(0.4f, 1.6f)
        set(v) = sp.edit().putFloat("glass_intensity", v.coerceIn(0.4f, 1.6f)).apply()

    var autoCheckUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit().putBoolean("auto_update", v).apply()

    /** Version the user chose "Skip this version" for (v2.1.0).
     *  Auto-check stays quiet for exactly this version; a newer
     *  release or a manual Settings check shows the card again. */
    var skippedUpdateVersion: String
        get() = sp.getString("skipped_update_version", "") ?: ""
        set(v) = sp.edit().putString("skipped_update_version", v).apply()

    /** Onboarding topic picks (v2.0.0, replaces country picker). */
    var interests: Set<String>
        get() = stringSet("interests")
        set(v) = sp.edit().putStringSet("interests", v).apply()

    var lastLaunchRefresh: Long
        get() = sp.getLong("launch_refresh", 0)
        set(v) = sp.edit().putLong("launch_refresh", v).apply()

    fun cachedLaunchGroups(): List<LaunchFeed.LaunchGroup> =
        LaunchFeed.decode(readFile("launch_groups.tsv"))

    fun saveLaunchGroups(groups: List<LaunchFeed.LaunchGroup>) {
        writeFile("launch_groups.tsv", LaunchFeed.encode(groups))
    }

    var lastNewsRefresh: Long
        get() = sp.getLong("news_refresh", 0)
        set(v) = sp.edit().putLong("news_refresh", v).apply()

    var lastAppsRefresh: Long
        get() = sp.getLong("apps_refresh", 0)
        set(v) = sp.edit().putLong("apps_refresh", v).apply()

    fun cachedApps(): List<AppsFeed.AppEntry> =
        AppsFeed.decode(readFile("apps_cache.tsv"))

    fun saveApps(entries: List<AppsFeed.AppEntry>) {
        writeFile("apps_cache.tsv", AppsFeed.encode(entries))
    }

    /** Trending-apps alerts: opt-in, off by default (v2.1.0). */
    var notifyApps: Boolean
        get() = sp.getBoolean("notify_apps", false)
        set(v) = sp.edit().putBoolean("notify_apps", v).apply()

    private fun stringSet(key: String): MutableSet<String> =
        (sp.getStringSet(key, emptySet()) ?: emptySet()).toMutableSet()

    fun savedArticles(): Set<String> = stringSet("saved_articles")
    fun toggleSavedArticle(id: String): Boolean {
        val s = stringSet("saved_articles")
        val now = if (id in s) { s.remove(id); false } else { s.add(id); true }
        sp.edit().putStringSet("saved_articles", s).apply(); return now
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

    // ---- Offline images (files/images/, capped by ImageStore rules) ----

    fun imageDir(): File = File(dir, "images").apply { try { mkdirs() } catch (_: Exception) { } }

    fun cachedImageFile(url: String): File? =
        try {
            File(imageDir(), ImageStore.fileNameFor(url))
                .takeIf { it.exists() && it.length() > 0 }
        } catch (_: Exception) { null }

    fun saveImage(url: String, bytes: ByteArray): Boolean = try {
        if (bytes.isEmpty() || bytes.size > ImageStore.MAX_IMAGE_BYTES) false
        else { File(imageDir(), ImageStore.fileNameFor(url)).writeBytes(bytes); true }
    } catch (_: Exception) { false }

    fun cachedImageCount(): Int =
        try { imageDir().listFiles()?.count { it.isFile && it.length() > 0 } ?: 0 }
        catch (_: Exception) { 0 }

    /** Delete cached images beyond count/size caps; current stories last. */
    fun pruneImages(keepUrls: Collection<String>) {
        try {
            val files = imageDir().listFiles()?.filter { it.isFile } ?: return
            val keep = keepUrls.map { ImageStore.fileNameFor(it) }.toSet()
            val entries = files.map {
                ImageStore.Entry(it.name, it.length(), it.lastModified())
            }
            val byName = files.associateBy { it.name }
            ImageStore.filesToDelete(entries, keep).forEach { name ->
                try { byName[name]?.delete() } catch (_: Exception) { }
            }
        } catch (_: Exception) { }
    }

    /** Bytes used by offline news data (items + bodies + images). */
    fun offlineCacheBytes(): Long {
        val textBytes = listOf("news_cache.json", "article_bodies.json")
            .sumOf { try { file(it).length() } catch (_: Exception) { 0L } }
        val imageBytes = try {
            imageDir().listFiles()?.sumOf { it.length() } ?: 0L
        } catch (_: Exception) { 0L }
        return textBytes + imageBytes
    }

    fun clearOfflineData() {
        listOf("news_cache.json", "article_bodies.json").forEach {
            try { file(it).delete() } catch (_: Exception) { }
        }
        try { imageDir().listFiles()?.forEach { it.delete() } } catch (_: Exception) { }
        sp.edit().remove("news_cache").apply()
    }

    // ---- Web-fetched phones + saved comparisons (offline snapshots) ----




    fun alerts(): List<AlertItem> {
        var list = Alerts.decode(readFile("alerts.json"))
        if (!sp.getBoolean("alerts_migrated_v223", false)) {
            list = Alerts.migrateMarkAllRead(list)
            writeFile("alerts.json", Alerts.encode(
                Alerts.prune(list, System.currentTimeMillis())))
            sp.edit().putBoolean("alerts_migrated_v223", true).commit()
        }
        return Alerts.prune(list, System.currentTimeMillis())
    }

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

    var notifyAi: Boolean
        get() = sp.getBoolean("notify_ai", true)
        set(v) = sp.edit().putBoolean("notify_ai", v).apply()
    var notifyUpdate: Boolean
        get() = sp.getBoolean("notify_update", true)
        set(v) = sp.edit().putBoolean("notify_update", v).apply()

    // ---- Periodic latest-news notifications ----

    var notifyNews: Boolean
        get() = sp.getBoolean("notify_news", true)
        set(v) = sp.edit().putBoolean("notify_news", v).apply()

    /** Check interval in hours: 2, 3, or 0 = off. */
    var newsNotifyHours: Int
        get() = sp.getInt("news_notify_hours", 3)
        set(v) = sp.edit().putInt("news_notify_hours", v).apply()

    var lastNewsNotifyCheck: Long
        get() = sp.getLong("news_notify_check", 0)
        set(v) = sp.edit().putLong("news_notify_check", v).apply()

    fun notifiedNewsIds(): List<String> =
        (readFile("notified_news.json") ?: "")
            .split("\n").map { it.trim() }.filter { it.isNotBlank() }

    // ---- Listen voices (v1.4.0) ----
    var voiceKind: String
        get() = sp.getString("voice_kind", "GOOGLE") ?: "GOOGLE"
        set(v) { sp.edit().putString("voice_kind", v).commit() }
    var kokoroSpeakerId: Int
        get() = sp.getInt("kokoro_speaker", 31)
        set(v) { sp.edit().putInt("kokoro_speaker", v).commit() }
    var voiceLastError: String
        get() = sp.getString("voice_last_error", "") ?: ""
        set(v) { sp.edit().putString("voice_last_error", v).commit() }
    var listenSpeed: Float
        get() = sp.getFloat("listen_speed", 1f)
        set(v) = sp.edit().putFloat("listen_speed", v).apply()

    fun saveNotifiedNewsIds(ids: List<String>) {
        writeFile("notified_news.json",
            ids.take(NewsNotify.MAX_SEEN_IDS).joinToString("\n"))
    }
}

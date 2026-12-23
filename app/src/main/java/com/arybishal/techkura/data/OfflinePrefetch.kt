package com.arybishal.techkura.data

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Blocking offline-sync work shared by the UI refresh and the
 * background news-check alarm. Call off the main thread only.
 *
 * Everything fetched once must stay readable offline afterwards:
 * story list + full article text + hero/thumbnail images, within the
 * NewsStore (300 tech + 300 AI, 45 days) and ImageStore caps.
 */
object OfflinePrefetch {

    /** Fetch every source, merge with the existing cache (so one failed
     *  source never wipes its stories), prune, persist, return merged. */
    fun fetchAndCacheNews(prefs: Prefs): List<NewsItem> {
        val pool = Executors.newFixedThreadPool(6)
        val fetched = try {
            Sources.everything.map { src ->
                pool.submit<List<NewsItem>> {
                    val xml = Net.get(src.feedUrl) ?: return@submit emptyList()
                    try {
                        Rss.parse(xml, src)
                            .filter { NewsStore.isFresh(it.publishedAt, System.currentTimeMillis()) }
                            .sortedByDescending { it.publishedAt }
                            .take(80)
                    } catch (_: Exception) { emptyList() }
                }
            }.flatMap { future ->
                try { future.get(45, TimeUnit.SECONDS) } catch (_: Exception) { emptyList() }
            }
        } finally {
            pool.shutdownNow()
        }
        if (fetched.isEmpty()) return prefs.cachedNews()
        val merged = NewsStore.pruneItems(
            fetched + prefs.cachedNews(), System.currentTimeMillis())
        prefs.cacheNews(merged)
        prefs.lastNewsRefresh = System.currentTimeMillis()
        return merged
    }

    /** Download missing full-text bodies + images for [items]. */
    fun prefetchBodiesAndImages(prefs: Prefs, items: List<NewsItem>) {
        val bodies = prefs.cachedBodies().toMutableMap()
        val now = System.currentTimeMillis()
        // Feed-provided full text is free: cache without a download.
        items.forEach { item ->
            if (item.body.length > 400 &&
                item.body.length > (bodies[item.id]?.body?.length ?: 0)) {
                bodies[item.id] = NewsStore.CachedBody(
                    item.body.take(NewsStore.MAX_BODY_CHARS), now)
            }
        }
        prefs.saveBodies(bodies)

        // Missing OR short (summary-length) bodies are (re)fetched from
        // the original article page — a cached description is not full.
        val bodyTodo = items.filter {
            (bodies[it.id]?.body?.length ?: 0) < ArticleExtract.FULL_MIN_CHARS
        }.sortedByDescending { it.publishedAt }
        val imageTodo = items.mapNotNull { it.imageUrl }
            .filter { it.startsWith("http") }
            .distinct()
            .filter { prefs.cachedImageFile(it) == null }
        if (bodyTodo.isEmpty() && imageTodo.isEmpty()) {
            prefs.pruneImages(items.mapNotNull { it.imageUrl })
            return
        }
        val pool = Executors.newFixedThreadPool(6)
        try {
            val bodyFutures = bodyTodo.map { item ->
                pool.submit<Pair<String, String>?> {
                    val html = Net.get(item.link, 20000) ?: return@submit null
                    val paras = try {
                        ArticleExtract.extract(html).paragraphs
                    } catch (_: Exception) { emptyList() }
                    if (paras.isEmpty()) null
                    else item.id to paras.joinToString("\n\n")
                }
            }
            val imageFutures = imageTodo.map { url ->
                pool.submit {
                    Net.getBytes(url, ImageStore.MAX_IMAGE_BYTES)?.let { bytes ->
                        prefs.saveImage(url, bytes)
                    }
                }
            }
            var done = 0
            bodyFutures.forEach { future ->
                try {
                    future.get(60, TimeUnit.SECONDS)?.let { (id, body) ->
                        if (body.length > (bodies[id]?.body?.length ?: 0)) {
                            bodies[id] = NewsStore.CachedBody(
                                body.take(NewsStore.MAX_BODY_CHARS),
                                System.currentTimeMillis())
                        }
                    }
                } catch (_: Exception) { }
                // Progressive: persist every 30 so offline fills steadily
                // even if the app is closed mid-sync (300 + 300 quota).
                if (++done % 30 == 0) prefs.saveBodies(bodies)
            }
            imageFutures.forEach { future ->
                try { future.get(60, TimeUnit.SECONDS) } catch (_: Exception) { }
            }
        } finally {
            pool.shutdownNow()
        }
        prefs.saveBodies(bodies)
        prefs.pruneImages(items.mapNotNull { it.imageUrl })
    }
}

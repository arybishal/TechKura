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
    /** [onProgress] reports (fullBodiesCached, totalStories) so the UI
     *  can show honest offline fill progress instead of a mystery count. */
    fun prefetchBodiesAndImages(
        prefs: Prefs, items: List<NewsItem>,
        onProgress: ((Int, Int) -> Unit)? = null,
    ) {
        val bodies = prefs.cachedBodies().toMutableMap()
        val now = System.currentTimeMillis()
        // Feed-provided full text is free: cache without a download.
        items.forEach { item ->
            if (ArticleExtract.isFull(item.body.length) &&
                item.body.length > (bodies[item.id]?.body?.length ?: 0)) {
                bodies[item.id] = NewsStore.CachedBody(
                    item.body.take(NewsStore.MAX_BODY_CHARS), now)
            }
        }
        prefs.saveBodies(bodies)

        // Missing OR short (summary-length) bodies are (re)fetched from
        // the original article page — a cached description is not full.
        // Cap per run (ANR fix): newest 80 bodies; the rest fill on
        // later refreshes instead of saturating CPU for 600 articles.
        val bodyTodo = items.filter {
            (bodies[it.id]?.body?.length ?: 0) < ArticleExtract.FULL_MIN_CHARS
        }.sortedByDescending { it.publishedAt }.take(80)
        val imageTodo = items.mapNotNull { it.imageUrl }
            .filter { it.startsWith("http") }
            .distinct()
            .filter { prefs.cachedImageFile(it) == null }
        onProgress?.invoke(
            bodies.values.count { ArticleExtract.isFull(it.body.length) }, items.size)
        if (bodyTodo.isEmpty() && imageTodo.isEmpty()) {
            prefs.pruneImages(items.mapNotNull { it.imageUrl })
            return
        }
        val pool = Executors.newFixedThreadPool(3)
        try {
            val bodyFutures = bodyTodo.map { item ->
                pool.submit<Pair<String, String>?> {
                    val paras = try {
                        ArticleExtract.fetchFull(item.link, maxUrls = 3, timeoutMs = 10000)?.paragraphs ?: emptyList()
                    } catch (_: Exception) { emptyList() }
                    val chars = paras.sumOf { it.length }
                    prefs.recordExtraction(ArticleExtract.domainOf(item.link),
                        ArticleExtract.isFull(chars), chars)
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
                if (++done % 10 == 0) {
                    prefs.saveBodies(bodies)
                    onProgress?.invoke(
                        bodies.values.count { ArticleExtract.isFull(it.body.length) },
                        items.size)
                }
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

package com.arybishal.techkura.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline news cache rules (pure Kotlin, unit-testable).
 * Freshness: nothing older than 45 days is kept — at fetch time or in
 * cache. The window was extended from 30 days in v1.3.0 so the
 * 300-per-section offline quota can actually fill for AI news.
 * Size caps keep storage bounded: max items, max cached article
 * bodies, max chars per body and in total.
 */
object NewsStore {
    const val MAX_AGE_MS = 45L * 24 * 3600 * 1000
    /** Offline quotas: 300 tech + 300 AI stories, latest within 45 days. */
    const val MAX_TECH_ITEMS = 300
    const val MAX_AI_ITEMS = 300
    const val MAX_ITEMS = MAX_TECH_ITEMS + MAX_AI_ITEMS
    const val MAX_BODIES = 600
    const val MAX_BODY_CHARS = 30_000
    const val MAX_TOTAL_BODY_CHARS = 12_000_000

    data class CachedBody(val body: String, val savedAt: Long)

    fun isFresh(publishedAt: Long, nowMs: Long): Boolean =
        publishedAt > 0 && publishedAt >= nowMs - MAX_AGE_MS

    /** Latest-first, de-duplicated, fresh-only, quota-balanced:
     *  up to 300 AI + 300 tech stories so neither section starves offline. */
    /** Canonical story key: normalized title (punctuation/source
     *  suffix stripped) — same story from two feeds = one card. */
    fun canonicalKey(item: NewsItem): String {
        val title = item.title.lowercase()
            .substringBefore(" - ").substringBefore(" | ")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ").trim()
        return title.take(90)
    }

    fun canonicalLink(link: String): String =
        link.substringBefore('?').substringBefore('#').trimEnd('/').lowercase()
            .replace("://www.", "://")

    /** One dedupe pass at ingest; every tab consumes the same list. */
    fun dedupeItems(items: List<NewsItem>): List<NewsItem> {
        val seenLinks = HashSet<String>(); val seenTitles = HashSet<String>()
        return items.filter { item ->
            val link = canonicalLink(item.link)
            val title = canonicalKey(item)
            val linkOk = link.isBlank() || seenLinks.add(link)
            val titleOk = title.length < 18 || seenTitles.add(title)
            linkOk && titleOk
        }
    }

    fun pruneItems(items: List<NewsItem>, nowMs: Long): List<NewsItem> {
        val fresh = dedupeItems(items.filter { isFresh(it.publishedAt, nowMs) }
            .sortedByDescending { it.publishedAt }
            .distinctBy { it.id })
        val ai = fresh.filter { AiClassify.isAi(it) }.take(MAX_AI_ITEMS)
        val tech = fresh.filter { !AiClassify.isAi(it) }.take(MAX_TECH_ITEMS)
        return (ai + tech).sortedByDescending { it.publishedAt }
    }

    /** Keep newest bodies within count + total-size caps; drop stale ones. */
    fun pruneBodies(
        bodies: Map<String, CachedBody>,
        nowMs: Long,
        keepIds: Set<String> = emptySet(),
    ): Map<String, CachedBody> {
        val sorted = bodies.entries
            .filter { it.value.body.isNotBlank() }
            .filter { it.key in keepIds || it.value.savedAt >= nowMs - MAX_AGE_MS }
            .sortedByDescending { it.value.savedAt }
        val out = LinkedHashMap<String, CachedBody>()
        var total = 0
        for ((id, cb) in sorted) {
            if (out.size >= MAX_BODIES) break
            val body = cb.body.take(MAX_BODY_CHARS)
            if (total + body.length > MAX_TOTAL_BODY_CHARS && out.isNotEmpty()) continue
            out[id] = CachedBody(body, cb.savedAt)
            total += body.length
        }
        return out
    }

    fun encodeItems(items: List<NewsItem>): String {
        val arr = JSONArray()
        items.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id); put("title", n.title); put("summary", n.summary)
                put("body", n.body.take(12000)); put("image", n.imageUrl ?: "")
                put("link", n.link); put("source", n.sourceName)
                put("cat", n.category); put("pub", n.publishedAt)
            })
        }
        return arr.toString()
    }

    fun decodeItems(raw: String?): List<NewsItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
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

    fun encodeBodies(bodies: Map<String, CachedBody>): String {
        val obj = JSONObject()
        bodies.forEach { (id, cb) ->
            obj.put(id, JSONObject().apply {
                put("body", cb.body.take(MAX_BODY_CHARS)); put("savedAt", cb.savedAt)
            })
        }
        return obj.toString()
    }

    fun decodeBodies(raw: String?): Map<String, CachedBody> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, CachedBody>()
            obj.keys().forEach { id ->
                val o = obj.optJSONObject(id) ?: return@forEach
                val body = o.optString("body")
                if (body.isNotBlank()) out[id] = CachedBody(body, o.optLong("savedAt"))
            }
            out
        } catch (_: Exception) { emptyMap() }
    }
}

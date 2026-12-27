package com.arybishal.techkura.data

import org.json.JSONArray
import org.json.JSONObject

/** In-app notifications inbox item. [key] de-duplicates repeat alerts. */
data class AlertItem(
    val id: String,
    val key: String,
    val type: String, // update | ai | news | launch
    val title: String,
    val body: String,
    val createdAt: Long,
    val read: Boolean = false,
    val targetId: String = "", // article id / phone id / version
)

object Alerts {
    const val MAX_ALERTS = 20
    const val MAX_AGE_MS = 14L * 24 * 3600 * 1000

    /** Newest-first, de-duplicated by key, capped, pruned after 30 days. */
    fun merge(existing: List<AlertItem>, incoming: List<AlertItem>, nowMs: Long): List<AlertItem> {
        val seen = existing.map { it.key }.toSet()
        val fresh = incoming.filter { it.key !in seen }
        return (fresh + existing)
            .filter { it.createdAt >= nowMs - MAX_AGE_MS }
            .filter { !(it.read && it.createdAt < nowMs - 3L * 24 * 3600 * 1000) }
            .sortedByDescending { it.createdAt }
            .distinctBy { it.key }
            .distinctBy { (it.title + "|" + it.body).lowercase()
                .replace(Regex("[^a-z0-9]"), "") }
            .take(MAX_ALERTS)
    }

    fun prune(list: List<AlertItem>, nowMs: Long): List<AlertItem> =
        merge(list, emptyList(), nowMs)

    fun unreadCount(list: List<AlertItem>, nowMs: Long = System.currentTimeMillis()): Int =
        list.count { !it.read && it.createdAt >= nowMs - 24L * 3600 * 1000 }

    /** v2.2.3 migration: pre-existing inbox marked read on update. */
    fun migrateMarkAllRead(list: List<AlertItem>): List<AlertItem> =
        list.map { if (it.read) it else it.copy(read = true) }

    fun encode(list: List<AlertItem>): String {
        val arr = JSONArray()
        list.take(MAX_ALERTS).forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id); put("key", a.key); put("type", a.type)
                put("title", a.title); put("body", a.body)
                put("createdAt", a.createdAt); put("read", a.read)
                put("targetId", a.targetId)
            })
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<AlertItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                AlertItem(
                    o.optString("id"), o.optString("key"), o.optString("type"),
                    o.optString("title"), o.optString("body"),
                    o.optLong("createdAt"), o.optBoolean("read"), o.optString("targetId"),
                )
            }.filter { it.title.isNotBlank() }
        } catch (_: Exception) { emptyList() }
    }
}

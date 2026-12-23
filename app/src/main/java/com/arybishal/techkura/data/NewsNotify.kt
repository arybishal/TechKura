package com.arybishal.techkura.data

/**
 * Periodic latest-news notifications: pick up to 5 newest important
 * stories (tech + AI) that were never notified before.
 * Pure Kotlin, unit-testable; storage/alarm live in Prefs/Notify.
 */
object NewsNotify {
    const val MAX_PER_CHECK = 5
    const val MAX_SEEN_IDS = 1200
    val FREQUENCY_CHOICES = listOf(2, 3, 0) // hours; 0 = off

    /** Importance score: recency dominates, launches/breaking get a boost
     *  worth a few hours so a big launch is not buried by minor items. */
    fun score(item: NewsItem, nowMs: Long): Long {
        var s = item.publishedAt
        val t = item.title.lowercase()
        if (AiClassify.isLaunch(item)) s += 6L * 3600 * 1000
        if (listOf("launch", "unveil", "announce", "release", "breaking")
                .any { it in t }) s += 3L * 3600 * 1000
        if (item.category == "AI") s += 1L * 3600 * 1000
        return s.coerceAtMost(nowMs + 12L * 3600 * 1000)
    }

    /**
     * Newest important unseen stories, capped at [MAX_PER_CHECK].
     * Only stories published after [sinceMs] qualify (the last check),
     * so an old backlog never floods the user. De-duplicated by id
     * against [seenIds] and within the batch.
     */
    fun pick(
        items: List<NewsItem>,
        seenIds: Set<String>,
        sinceMs: Long,
        nowMs: Long,
        max: Int = MAX_PER_CHECK,
    ): List<NewsItem> = items
        .filter { it.publishedAt > sinceMs && it.publishedAt <= nowMs + 3600_000L }
        .filter { it.id !in seenIds }
        .distinctBy { it.id }
        .distinctBy { it.title.lowercase().take(80) }
        .sortedByDescending { score(it, nowMs) }
        .take(max.coerceIn(0, MAX_PER_CHECK))

    /** Seen-id list stays bounded: newest ids kept, oldest dropped. */
    fun mergeSeen(existing: List<String>, added: List<String>): List<String> =
        (added + existing).distinct().take(MAX_SEEN_IDS)

    /** Quiet hours 23:00-06:59 local: inbox still records the alert,
     *  but no system notification buzzes the user at night. */
    fun isQuietHour(hourOfDay: Int): Boolean = hourOfDay >= 23 || hourOfDay < 7

    fun alertFor(item: NewsItem, nowMs: Long): AlertItem = AlertItem(
        id = "news-${item.id}",
        key = "news:${item.id}",
        type = "news",
        title = (if (AiClassify.isAi(item)) "AI · " else "") + item.sourceName,
        body = item.title,
        createdAt = nowMs,
        targetId = item.id,
    )
}

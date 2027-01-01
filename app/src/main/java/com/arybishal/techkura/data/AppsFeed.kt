package com.arybishal.techkura.data

import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Automated Apps discovery (v2.1.0).
 *
 * No hardcoded app list. Every refresh searches live sources that
 * were verified returning current data from the build VM on
 * 2026-12-26:
 *  - GitHub repository search API (no token): recently created and
 *    recently pushed `topic:android-app` repos, ranked by real star
 *    counts from the API (never invented ratings/downloads).
 *  - Product Hunt Atom feed (new products, filtered to app-like).
 *  - APKMirror RSS (new/updated Android releases).
 *  - F-Droid news feed + It's FOSS (open-source app coverage).
 *  - App blogs: Android Police (apps feed), 9to5Google (apps feed),
 *    Android Authority, XDA, Beebom, Guiding Tech, Droid Life,
 *    Android Central, TechCrunch Apps, How-To Geek, MakeUseOf —
 *    keyword-filtered so general tech/phone stories stay out.
 *  - Hacker News (Algolia) Show HN / Android app stories.
 *  - Google News search RSS for new/useful/open-source Android apps.
 * Excluded after live checks: AlternativeTo feed (403), IzzyOnDroid
 * blog feed (404); the F-Droid/Izzy full repo indexes are 79MB/15MB
 * JSON (diffs are merge-patches needing the base), too heavy to pull
 * on a phone, so open-source discovery uses GitHub + F-Droid news.
 *
 * Entries are classified into Trending / New Apps / Open Source /
 * Useful Picks / App Blogs, de-duplicated by canonical link with
 * sections+badges merged, cached offline with a last-updated stamp,
 * and refreshed on open (when stale) and with the news-check alarm.
 */
object AppsFeed {

    const val TRENDING = "Trending"
    const val NEW = "New Apps"
    const val OPEN_SOURCE = "Open Source"
    const val USEFUL = "Useful Picks"
    const val BLOGS = "App Blogs"
    val sections = listOf(TRENDING, NEW, OPEN_SOURCE, USEFUL, BLOGS)

    data class AppEntry(
        val id: String,
        val title: String,
        val summary: String,
        val body: String,
        val imageUrl: String?,
        val link: String,
        val sourceName: String,
        val publishedAt: Long,
        val sections: Set<String>,
        val badges: List<String>,
        val getLink: String?,
        val getLabel: String?,
        val score: Int,
    ) {
        fun toNewsItem(): NewsItem = NewsItem(
            id = id, title = title, summary = summary, body = body,
            imageUrl = imageUrl, link = link, sourceName = sourceName,
            category = "Apps", publishedAt = publishedAt,
        )
    }

    /** Blog/feed sources verified live 2026-12-26. The Boolean is
     *  "app-dedicated feed" (no keyword filter needed). */
    data class FeedSpec(val source: NewsSource, val dedicated: Boolean, val homeSection: String)

    val feeds = listOf(
        FeedSpec(NewsSource("ap-apps", "Android Police", "https://www.androidpolice.com/feed/apps/", "Apps"), true, USEFUL),
        FeedSpec(NewsSource("9to5-apps", "9to5Google", "https://9to5google.com/guides/apps/feed/", "Apps"), true, BLOGS),
        FeedSpec(NewsSource("apkmirror", "APKMirror", "https://www.apkmirror.com/feed/", "Apps"), true, NEW),
        FeedSpec(NewsSource("producthunt", "Product Hunt", "https://www.producthunt.com/feed", "Apps"), false, NEW),
        FeedSpec(NewsSource("fdroid", "F-Droid", "https://f-droid.org/feed.xml", "Apps"), false, OPEN_SOURCE),
        FeedSpec(NewsSource("itsfoss", "It's FOSS", "https://itsfoss.com/feed/", "Apps"), false, OPEN_SOURCE),
        FeedSpec(NewsSource("aa-apps", "Android Authority", "https://www.androidauthority.com/feed/", "Apps"), false, BLOGS),
        FeedSpec(NewsSource("xda-apps", "XDA", "https://www.xda-developers.com/feed/", "Apps"), false, BLOGS),
        FeedSpec(NewsSource("beebom", "Beebom", "https://beebom.com/feed/", "Apps"), false, BLOGS),
        FeedSpec(NewsSource("guidingtech", "Guiding Tech", "https://www.guidingtech.com/feed/", "Apps"), false, USEFUL),
        FeedSpec(NewsSource("droidlife", "Droid Life", "https://www.droid-life.com/feed/", "Apps"), false, BLOGS),
        FeedSpec(NewsSource("androidcentral", "Android Central", "https://www.androidcentral.com/feed", "Apps"), false, BLOGS),
        FeedSpec(NewsSource("tc-apps", "TechCrunch Apps", "https://techcrunch.com/category/apps/feed/", "Apps"), true, BLOGS),
        FeedSpec(NewsSource("howtogeek", "How-To Geek", "https://www.howtogeek.com/feed/", "Apps"), false, USEFUL),
        FeedSpec(NewsSource("makeuseof", "MakeUseOf", "https://www.makeuseof.com/feed/", "Apps"), false, USEFUL),
        FeedSpec(NewsSource("ghacks", "gHacks", "https://www.ghacks.net/feed/", "Apps"), false, OPEN_SOURCE),
    )

    val searchSources = listOf(
        NewsSource("gn-newapps", "Google News",
            "https://news.google.com/rss/search?q=" +
                URLEncoder.encode("\"new Android app\" OR \"best new apps\" when:14d", "UTF-8") +
                "&hl=en-US&gl=US&ceid=US:en", "Apps"),
        NewsSource("gn-ossapps", "Google News",
            "https://news.google.com/rss/search?q=" +
                URLEncoder.encode("\"open source\" Android app when:30d", "UTF-8") +
                "&hl=en-US&gl=US&ceid=US:en", "Apps"),
        NewsSource("gn-usefulapps", "Google News",
            "https://news.google.com/rss/search?q=" +
                URLEncoder.encode("useful Android apps you should try when:21d", "UTF-8") +
                "&hl=en-IN&gl=IN&ceid=IN:en", "Apps"),
    )

    private val appWords = listOf(
        " app", "apps", "android app", "play store", "apk", "launcher",
        "open source", "open-source", "f-droid", "fdroid", "github",
    )
    private val rejectWords = listOf(
        "deal", "deals", "discount", "sale ends", "price cut", "giveaway",
        "phone launch", "smartphone launch", "leak", "rumour", "rumor",
        "camera test", "battery test", "benchmark", "wallpaper pack",
    )
    private val usefulWords = listOf(
        "best", "useful", "must-have", "must have", "you should", "try",
        "alternative", "hidden feature", "tips", "trick", "free app",
        "apps i use", "discovered", "underrated", "essential",
    )
    private val newWords = listOf(
        "new app", "new android app", "launches", "launched", "released",
        "now available", "debut", "introduces", "rolls out", "update",
    )
    private val ossWords = listOf(
        "open source", "open-source", "f-droid", "fdroid", "github",
        "foss", "self-host", "self host",
    )

    /** Classify a blog/feed story into Apps sections; empty = not an
     *  app story (general tech stays in News, not here). */
    fun classify(title: String, summary: String, homeSection: String, dedicated: Boolean): Set<String> {
        val t = " " + (title + " " + summary).lowercase() + " "
        if (rejectWords.any { it in t } && homeSection != NEW) {
            // Deals/discount posts are not app discovery.
            if ("deal" in t || "discount" in t || "giveaway" in t) return emptySet()
        }
        val isApp = dedicated || appWords.any { it in t }
        if (!isApp) return emptySet()
        val out = mutableSetOf(homeSection, BLOGS)
        if (ossWords.any { it in t }) out += OPEN_SOURCE
        if (usefulWords.any { it in t }) out += USEFUL
        if (newWords.any { it in t }) out += NEW
        if (homeSection == NEW) out += TRENDING
        return out
    }

    fun badgesFor(sections: Set<String>, publishedAt: Long, nowMs: Long): List<String> {
        val out = mutableListOf<String>()
        if (OPEN_SOURCE in sections) out += "OPEN SOURCE"
        if (NEW in sections || (publishedAt > 0 && nowMs - publishedAt < 7L * 24 * 3600 * 1000)) out += "NEW"
        if (TRENDING in sections) out += "TRENDING"
        return out.distinct()
    }

    /** First real get-it link (Play / F-Droid / GitHub) in raw feed HTML. */
    fun extractGetLink(raw: String): Pair<String, String>? {
        val patterns = listOf(
            Regex("""https?://play\.google\.com/store/apps/details\?id=[\w.]+""") to "Google Play",
            Regex("""https?://f-droid\.org/(?:en/)?packages/[\w.]+/?""") to "F-Droid",
            Regex("""https?://github\.com/[\w.-]+/[\w.-]+""") to "GitHub",
        )
        for ((re, label) in patterns) {
            re.find(raw)?.let { return it.value.trimEnd('.', ',', ')') to label }
        }
        return null
    }

    fun fromNewsItem(item: NewsItem, homeSection: String, dedicated: Boolean, rawBlock: String = ""): AppEntry? {
        val secs = classify(item.title, item.summary, homeSection, dedicated)
        if (secs.isEmpty()) return null
        val get = extractGetLink(rawBlock.ifBlank { item.body + " " + item.summary })
            ?: when (item.sourceName) {
                "APKMirror" -> item.link to "APKMirror"
                "Product Hunt" -> item.link to "Product Hunt"
                else -> null
            }
        val now = System.currentTimeMillis()
        return AppEntry(
            id = "app:" + item.link.hashCode().toString(),
            title = item.title, summary = item.summary, body = item.body,
            imageUrl = item.imageUrl, link = item.link,
            sourceName = item.sourceName, publishedAt = item.publishedAt,
            sections = secs, badges = badgesFor(secs, item.publishedAt, now),
            getLink = get?.first, getLabel = get?.second,
            score = scoreFor(item.publishedAt, now, secs),
        )
    }

    fun scoreFor(publishedAt: Long, nowMs: Long, sections: Set<String>, stars: Int = 0): Int {
        val ageDays = if (publishedAt > 0) ((nowMs - publishedAt) / 86_400_000L).coerceAtLeast(0) else 30
        var s = (100 - ageDays.toInt() * 2).coerceAtLeast(0)
        if (TRENDING in sections) s += 40
        if (NEW in sections) s += 20
        if (stars > 0) s += (kotlin.math.log10(stars.toDouble() + 1) * 30).toInt()
        return s
    }

    // ---- GitHub search API (verified live, no token, 2026-12-26) ----

    fun githubQueries(nowMs: Long): List<Pair<String, String>> {
        fun daysAgo(d: Int): String {
            val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            f.timeZone = TimeZone.getTimeZone("UTC")
            return f.format(java.util.Date(nowMs - d * 86_400_000L))
        }
        return listOf(
            TRENDING to "topic:android-app pushed:>${daysAgo(21)} stars:>500",
            NEW to "topic:android-app created:>${daysAgo(180)} stars:>20",
            OPEN_SOURCE to "topic:android-app topic:open-source pushed:>${daysAgo(45)} stars:>100",
        )
    }

    fun parseGitHub(json: String, section: String, nowMs: Long): List<AppEntry> {
        return try {
            val items = JSONObject(json).optJSONArray("items") ?: return emptyList()
            (0 until items.length()).mapNotNull { i ->
                val o = items.optJSONObject(i) ?: return@mapNotNull null
                val fullName = o.optString("full_name").ifBlank { return@mapNotNull null }
                val name = o.optString("name").ifBlank { fullName.substringAfter('/') }
                val desc = o.optString("description")
                if (desc.isBlank()) return@mapNotNull null
                // Lists/awesome collections are not apps.
                val low = (fullName + " " + desc).lowercase()
                if ("awesome-" in low || "curated list" in low) return@mapNotNull null
                val stars = o.optInt("stargazers_count")
                val created = Rss.parseDate(o.optString("created_at"))
                val pushed = Rss.parseDate(o.optString("pushed_at"))
                val published = if (section == NEW) created else pushed
                val lang = o.optString("language")
                val license = o.optJSONObject("license")?.optString("spdx_id") ?: ""
                val homepage = o.optString("homepage")
                val topics = o.optJSONArray("topics")?.let { arr ->
                    (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
                } ?: emptyList()
                val secs = mutableSetOf(section, OPEN_SOURCE)
                if (created > 0 && nowMs - created < 180L * 86_400_000) secs += NEW
                if (stars >= 1000 && pushed > 0 && nowMs - pushed < 21L * 86_400_000) secs += TRENDING
                val meta = listOfNotNull(
                    "★ $stars on GitHub".takeIf { stars > 0 },
                    lang.ifBlank { null },
                    license.takeIf { it.isNotBlank() && it != "NOASSERTION" }?.let { "$it licence" },
                    topics.take(5).joinToString(", ").ifBlank { null },
                ).joinToString(" · ")
                val get = when {
                    homepage.contains("play.google.com") -> homepage to "Google Play"
                    homepage.contains("f-droid.org") -> homepage to "F-Droid"
                    else -> o.optString("html_url") to "GitHub"
                }
                AppEntry(
                    id = "app:gh:" + fullName.lowercase(),
                    title = "$name — $desc".take(140),
                    summary = desc,
                    body = desc + "\n\n" + meta +
                        "\n\nOpen-source Android app by ${fullName.substringBefore('/')}." +
                        " Source code, releases and install options are on GitHub" +
                        if (homepage.isNotBlank()) " and the project site: $homepage" else ".",
                    imageUrl = o.optJSONObject("owner")?.optString("avatar_url")?.ifBlank { null },
                    link = o.optString("html_url"),
                    sourceName = "GitHub",
                    publishedAt = published,
                    sections = secs,
                    badges = badgesFor(secs, created, nowMs),
                    getLink = get.first, getLabel = get.second,
                    score = scoreFor(published, nowMs, secs, stars),
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    // ---- Hacker News Algolia (verified live 2026-12-26) ----

    fun parseHackerNews(json: String, nowMs: Long): List<AppEntry> {
        return try {
            val hits = JSONObject(json).optJSONArray("hits") ?: return emptyList()
            (0 until hits.length()).mapNotNull { i ->
                val o = hits.optJSONObject(i) ?: return@mapNotNull null
                val title = o.optString("title").ifBlank { return@mapNotNull null }
                val t = title.lowercase()
                if ("android" !in t && "app" !in t) return@mapNotNull null
                val url = o.optString("url").ifBlank {
                    "https://news.ycombinator.com/item?id=" + o.optString("objectID")
                }
                val points = o.optInt("points")
                val published = o.optLong("created_at_i") * 1000
                val secs = mutableSetOf(NEW, BLOGS)
                if (points >= 20) secs += TRENDING
                if (ossWords.any { it in t }) secs += OPEN_SOURCE
                AppEntry(
                    id = "app:hn:" + o.optString("objectID"),
                    title = title.removePrefix("Show HN: ").trim(),
                    summary = "Hacker News · $points points · ${o.optInt("num_comments")} comments",
                    body = Rss.htmlToText(o.optString("story_text")),
                    imageUrl = null, link = url, sourceName = "Hacker News",
                    publishedAt = published, sections = secs,
                    badges = badgesFor(secs, published, nowMs),
                    getLink = extractGetLink(url)?.first ?: url,
                    getLabel = extractGetLink(url)?.second ?: "Open link",
                    score = scoreFor(published, nowMs, secs) + points,
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    /** Merge duplicates by canonical link, union sections/badges,
     *  keep the richest summary/body and the highest score. */
    fun dedupe(entries: List<AppEntry>, nowMs: Long): List<AppEntry> {
        val cutoff = nowMs - 60L * 24 * 3600 * 1000
        return entries
            .filter { it.title.isNotBlank() && it.link.startsWith("http") }
            .filter { it.publishedAt == 0L || it.publishedAt >= cutoff }
            .groupBy { NewsStore.canonicalLink(it.link) }
            .map { (_, group) ->
                val best = group.maxByOrNull { it.score } ?: group.first()
                val secs = group.flatMap { it.sections }.toSet()
                best.copy(
                    summary = group.maxByOrNull { it.summary.length }?.summary ?: best.summary,
                    body = group.maxByOrNull { it.body.length }?.body ?: best.body,
                    imageUrl = best.imageUrl ?: group.firstNotNullOfOrNull { it.imageUrl },
                    sections = secs,
                    badges = badgesFor(secs, best.publishedAt, nowMs),
                    getLink = best.getLink ?: group.firstNotNullOfOrNull { it.getLink },
                    getLabel = best.getLabel ?: group.firstNotNullOfOrNull { it.getLabel },
                    score = group.maxOf { it.score },
                )
            }
            .sortedWith(compareByDescending<AppEntry> { it.score }
                .thenByDescending { it.publishedAt })
            .take(220)
    }

    fun inSection(entries: List<AppEntry>, section: String): List<AppEntry> =
        if (section == "All") entries else entries.filter { section in it.sections }

    /**
     * Blocking refresh (call off main thread). On total failure the
     * cached entries are returned so the tab works offline.
     */
    fun refresh(prefs: Prefs, force: Boolean = false): List<AppEntry> {
        val now = System.currentTimeMillis()
        if (!force && prefs.lastAppsRefresh > 0 &&
            now - prefs.lastAppsRefresh < 30L * 60 * 1000 &&
            prefs.cachedApps().isNotEmpty()) {
            return prefs.cachedApps()
        }
        val jobs = mutableListOf<() -> List<AppEntry>>()
        // GitHub: 3 searches. Rate-limit honesty (v2.3.0): a 403/429
        // sets a visible status + backoff instead of silent cache.
        if (now < prefs.githubBackoffUntil) {
            prefs.githubStatus = "GitHub limit — showing cached apps, retry after " +
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH)
                    .format(java.util.Date(prefs.githubBackoffUntil))
        } else {
            githubQueries(now).forEach { (section, q) ->
                jobs += {
                    val url = "https://api.github.com/search/repositories?q=" +
                        URLEncoder.encode(q, "UTF-8") + "&sort=stars&order=desc&per_page=30"
                    val res = Net.getDetailed(url, 15000,
                        mapOf("Accept" to "application/vnd.github+json"))
                    when {
                        res.code == 403 || res.code == 429 -> {
                            prefs.githubBackoffUntil = now + 30L * 60 * 1000
                            prefs.githubStatus =
                                "GitHub limit reached — showing cached apps for now"
                            emptyList()
                        }
                        res.body == null -> emptyList()
                        else -> {
                            prefs.githubStatus = ""
                            parseGitHub(res.body, section, now)
                        }
                    }
                }
            }
        }
        jobs += {
            val url = "https://hn.algolia.com/api/v1/search_by_date?query=" +
                URLEncoder.encode("Show HN android app", "UTF-8") +
                "&tags=story&hitsPerPage=30"
            val json = Net.get(url, 15000)
            if (json == null) emptyList() else parseHackerNews(json, now)
        }
        feeds.forEach { spec ->
            jobs += {
                val xml = Net.get(spec.source.feedUrl, 15000) ?: ""
                try {
                    val blocks = Regex("<item[ >](.*?)</item>|<entry[ >](.*?)</entry>",
                        RegexOption.DOT_MATCHES_ALL).findAll(xml)
                        .map { it.groupValues[1].ifBlank { it.groupValues[2] } }.toList()
                    Rss.parse(xml, spec.source).take(40).mapIndexedNotNull { idx, item ->
                        fromNewsItem(item, spec.homeSection, spec.dedicated,
                            blocks.getOrElse(idx) { "" })
                    }
                } catch (_: Exception) { emptyList() }
            }
        }
        searchSources.forEach { src ->
            jobs += {
                val xml = Net.get(src.feedUrl, 15000) ?: ""
                try {
                    Rss.parse(xml, src).take(40).mapNotNull { item ->
                        val publisher = item.title.substringAfterLast(" - ", "").trim()
                        val cleaned = if (publisher.isNotBlank() && publisher.length < 40)
                            item.copy(title = item.title.substringBeforeLast(" - ").trim(),
                                sourceName = publisher)
                        else item
                        fromNewsItem(cleaned, BLOGS, dedicated = false)
                    }
                } catch (_: Exception) { emptyList() }
            }
        }
        val pool = Executors.newFixedThreadPool(6)
        val fetched = try {
            jobs.map { job -> pool.submit<List<AppEntry>> { try { job() } catch (_: Exception) { emptyList() } } }
                .flatMap { f ->
                    try { f.get(40, TimeUnit.SECONDS) } catch (_: Exception) { emptyList() }
                }
        } finally {
            pool.shutdownNow()
        }
        if (fetched.isEmpty()) return prefs.cachedApps()
        val merged = dedupe(fetched + prefs.cachedApps(), now)
        prefs.saveApps(merged)
        prefs.lastAppsRefresh = now
        return merged
    }

    // ---- Cache encode/decode (tab-separated, like LaunchFeed) ----

    private fun esc(s: String): String =
        s.replace("\t", " ").replace("\n", " ").replace("\r", " ")

    fun encode(entries: List<AppEntry>): String =
        entries.joinToString("\n") { e ->
            listOf(
                e.id, esc(e.title), esc(e.summary), esc(e.body.take(4000).replace("\n", "\\n")),
                e.imageUrl ?: "", e.link, e.sourceName,
                e.publishedAt.toString(), e.sections.joinToString(","),
                e.badges.joinToString(","), e.getLink ?: "", e.getLabel ?: "",
                e.score.toString(),
            ).joinToString("\t")
        }

    fun decode(raw: String?): List<AppEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val p = line.split("\t")
            if (p.size < 13) return@mapNotNull null
            AppEntry(
                id = p[0], title = p[1], summary = p[2], body = p[3].replace("\\n", "\n"),
                imageUrl = p[4].ifBlank { null }, link = p[5],
                sourceName = p[6], publishedAt = p[7].toLongOrNull() ?: 0L,
                sections = p[8].split(",").filter { it.isNotBlank() }.toSet(),
                badges = p[9].split(",").filter { it.isNotBlank() },
                getLink = p[10].ifBlank { null }, getLabel = p[11].ifBlank { null },
                score = p[12].toIntOrNull() ?: 0,
            )
        }.sortedByDescending { it.score }
    }
}

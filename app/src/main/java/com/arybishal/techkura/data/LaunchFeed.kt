package com.arybishal.techkura.data

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Automated phone-launch tracking (v2.0.0).
 *
 * Nothing here is a hardcoded device list. On every refresh the app
 * fetches live launch/rumour news (Google News search RSS + the
 * regular tech feeds already cached for News), classifies each story
 * as UPCOMING (leak / rumour / expected / teaser / certification) or
 * LAUNCHED (launched / unveiled / announced / now available),
 * extracts the device name from the headline, and groups stories by
 * device. A phone therefore moves from Upcoming to Recently
 * Launched by itself when launch news appears — it can never sit in
 * "Coming Soon" a year after release the way the old curated list did.
 *
 * Results are cached (Prefs) with a last-updated stamp so the
 * sections work offline and always show how fresh they are.
 */
object LaunchFeed {

    enum class Kind { UPCOMING, LAUNCHED }

    data class LaunchStory(
        val device: String,
        val kind: Kind,
        val item: NewsItem,
    )

    data class LaunchGroup(
        val device: String,
        val kind: Kind,
        val stories: List<NewsItem>,
    ) {
        val latest: NewsItem get() = stories.first()
        val latestAt: Long get() = stories.maxOf { it.publishedAt }
    }

    /** Live search feeds verified returning RSS on 2026-12-25.
     *  `when:21d` keeps results current; old stories age out alone. */
    val searchSources = listOf(
        NewsSource(
            "gn-upcoming", "Google News",
            "https://news.google.com/rss/search?q=" +
                "upcoming%20smartphone%20launch%20when%3A21d" +
                "&hl=en-US&gl=US&ceid=US:en", "Phones"),
        NewsSource(
            "gn-rumour", "Google News",
            "https://news.google.com/rss/search?q=" +
                "smartphone%20leak%20rumour%20launch%20date%20when%3A21d" +
                "&hl=en-IN&gl=IN&ceid=IN:en", "Phones"),
        NewsSource(
            "gn-launched", "Google News",
            "https://news.google.com/rss/search?q=" +
                "smartphone%20launched%20unveiled%20announced%20when%3A21d" +
                "&hl=en-US&gl=US&ceid=US:en", "Phones"),
        NewsSource(
            "gn-india", "Google News",
            "https://news.google.com/rss/search?q=" +
                "phone%20launch%20India%20January%20when%3A21d" +
                "&hl=en-IN&gl=IN&ceid=IN:en", "Phones"),
    )

    private val upcomingWords = listOf(
        "leak", "leaked", "leaks", "rumour", "rumor", "rumoured", "rumored",
        "expected", "upcoming", "coming soon", "teaser", "teases", "teased",
        "certification", "certified", "spotted", "tipped", "tipster",
        "launch date", "launch timeline", "to launch", "will launch",
        "set to launch", "launching on", "launching in", "launching soon",
        "before launch", "ahead of launch", "pre-order", "preorder",
        "renders", "dummy unit", "fcc", "geekbench listing",
    )
    private val launchedWords = listOf(
        "launched", "launches", "unveiled", "unveils", "announced",
        "announces", "now available", "goes official", "officially",
        "debuts", "debuted", "introduced", "goes on sale", "on sale now",
        "released", "release date announced",
    )
    /** Headlines that are not a phone launch at all. */
    private val rejectWords = listOf(
        "game", "laptop", "tablet", "watch", "earbuds", "headphones",
        "teardown", "best phones", "best smartphone", "deals", "discount",
        "sale ends", "price cut", "update rolling", "software update",
        "android 1", "one ui", "hyperos", "ios 2", "trends", "ranked",
        "how to", "vs ", "comparison", "review", "camera test",
    )
    private val phoneWords = listOf(
        "phone", "smartphone", "galaxy", "iphone", "pixel", "oneplus",
        "xiaomi", "redmi", "poco", "vivo", "iqoo", "oppo", "realme",
        "honor", "huawei", "nothing", "motorola", "moto", "nokia", "hmd",
        "asus", "sony xperia", "infinix", "tecno", "itel", "lava",
        "fold", "flip", "razr",
    )

    /** Classify one headline; null = not a launch story. */
    fun classify(title: String): Kind? {
        val t = " " + title.lowercase() + " "
        if (rejectWords.any { it in t }) return null
        if (phoneWords.none { it in t }) return null
        val up = upcomingWords.count { it in t }
        val launched = launchedWords.count { it in t }
        // "launch date leaked / expected" is upcoming even though it
        // contains launch words; a plain past-tense launch is launched.
        return when {
            up > 0 && launched == 0 -> Kind.UPCOMING
            launched > 0 && up == 0 -> Kind.LAUNCHED
            up > launched -> Kind.UPCOMING
            launched > up -> Kind.LAUNCHED
            else -> null
        }
    }

    private val brands = listOf(
        "Samsung Galaxy", "Galaxy", "iPhone", "Google Pixel", "Pixel",
        "OnePlus", "Xiaomi", "Redmi", "Poco", "POCO", "Vivo", "iQOO",
        "Oppo", "OPPO", "Realme", "realme", "Honor", "Huawei",
        "Nothing Phone", "Nothing", "Motorola", "Moto", "Nokia", "HMD",
        "Asus ROG Phone", "Sony Xperia", "Infinix", "Tecno", "Lava",
    )

    /**
     * Pull a device name out of a headline, e.g.
     * "New leak confirms Galaxy S27, S27+ specs" -> "Galaxy S27",
     * "Xiaomi 18 Pro India launch on January 7" -> "Xiaomi 18 Pro".
     * Returns null when no recognisable device is named, so generic
     * "7 new phones could launch" stories never become a device card.
     */
    fun deviceName(title: String): String? {
        val clean = title.substringBefore(" - ").trim()
        for (brand in brands) {
            val idx = clean.indexOf(brand, ignoreCase = true)
            if (idx < 0) continue
            val rest = clean.substring(idx)
            // Brand + up to 3 following model tokens (letters/digits/+).
            val tokens = rest.split(Regex("\\s+")).take(5)
            val kept = mutableListOf<String>()
            for ((i, tok) in tokens.withIndex()) {
                val bare = tok.trim(',', ':', ';', '(', ')', '[', ']')
                if (i == 0) { kept += bare; continue }
                val isModel = bare.matches(Regex("[A-Za-z]*\\d+[A-Za-z0-9+]*")) ||
                    bare in setOf("Pro", "Max", "Ultra", "Plus", "Lite", "FE",
                        "Fold", "Flip", "Air", "Edge", "Note", "Turbo",
                        "Power", "Flex", "Duo", "e", "s", "R", "GT", "Neo")
                if (isModel) kept += bare else break
                // "Galaxy S27, S27+ and S27 Ultra" names three phones;
                // the first (comma-terminated) is the device.
                if (tok.endsWith(",")) break
                if (kept.size >= 4) break
            }
            val name = kept.joinToString(" ").trim()
            // Must contain a digit (a real model) unless it is a named
            // foldable line; otherwise it is a generic brand mention.
            if (name.any { it.isDigit() } || "Fold" in name || "Flip" in name) {
                return name.replace(Regex("\\s+"), " ")
            }
        }
        return null
    }

    /** Group classified stories by device, newest first. A device
     *  with any LAUNCHED story is shown only as launched. */
    fun group(items: List<NewsItem>, nowMs: Long): List<LaunchGroup> {
        val cutoff = nowMs - 45L * 24 * 3600 * 1000
        val stories = items
            .filter { it.publishedAt == 0L || it.publishedAt >= cutoff }
            .mapNotNull { item ->
                val kind = classify(item.title) ?: return@mapNotNull null
                val device = deviceName(item.title) ?: return@mapNotNull null
                LaunchStory(device, kind, item)
            }
            .distinctBy { it.item.link }
        val launchedDevices = stories.filter { it.kind == Kind.LAUNCHED }
            .map { it.device.lowercase() }.toSet()
        return stories
            .filter { !(it.kind == Kind.UPCOMING &&
                it.device.lowercase() in launchedDevices) }
            .groupBy { it.device.lowercase() to it.kind }
            .map { (_, group) ->
                LaunchGroup(
                    device = group.first().device,
                    kind = group.first().kind,
                    stories = group.map { it.item }
                        .sortedByDescending { it.publishedAt }
                        .distinctBy { it.title.lowercase() }
                        .take(6),
                )
            }
            .sortedByDescending { it.latestAt }
    }

    fun upcoming(groups: List<LaunchGroup>): List<LaunchGroup> =
        groups.filter { it.kind == Kind.UPCOMING }

    fun launched(groups: List<LaunchGroup>): List<LaunchGroup> =
        groups.filter { it.kind == Kind.LAUNCHED }

    /**
     * Blocking fetch (call off main thread): live search feeds plus
     * the already-cached tech news, merged + grouped + cached.
     * On total network failure returns the cached groups.
     */
    fun refresh(prefs: Prefs): List<LaunchGroup> {
        val pool = Executors.newFixedThreadPool(4)
        val fetched = try {
            searchSources.map { src ->
                pool.submit<List<NewsItem>> {
                    val xml = Net.get(src.feedUrl, 15000)
                        ?: return@submit emptyList()
                    try {
                        Rss.parse(xml, src).map { item ->
                            // Google News titles end " - Publisher";
                            // show the real publisher as the source.
                            val publisher = item.title
                                .substringAfterLast(" - ", "").trim()
                            if (publisher.isNotBlank() &&
                                publisher.length < 40) {
                                item.copy(
                                    title = item.title
                                        .substringBeforeLast(" - ").trim(),
                                    sourceName = publisher,
                                    category = "Phones",
                                )
                            } else item
                        }
                    } catch (_: Exception) { emptyList() }
                }
            }.flatMap { f ->
                try { f.get(30, TimeUnit.SECONDS) }
                catch (_: Exception) { emptyList() }
            }
        } finally {
            pool.shutdownNow()
        }
        val all = fetched + prefs.cachedNews()
        if (all.isEmpty()) return prefs.cachedLaunchGroups()
        val groups = group(all, System.currentTimeMillis())
        if (groups.isNotEmpty()) {
            prefs.saveLaunchGroups(groups)
            prefs.lastLaunchRefresh = System.currentTimeMillis()
        }
        return groups.ifEmpty { prefs.cachedLaunchGroups() }
    }

    // ---- Cache encode/decode (tab-separated, no JSON dependency) ----

    fun encode(groups: List<LaunchGroup>): String =
        groups.flatMap { g ->
            g.stories.map { item ->
                listOf(
                    g.device, g.kind.name, item.id, item.title,
                    item.summary.replace("\t", " ").replace("\n", " "),
                    item.imageUrl ?: "", item.link, item.sourceName,
                    item.publishedAt.toString(),
                ).joinToString("\t") { it.replace("\t", " ") }
            }
        }.joinToString("\n")

    fun decode(raw: String?): List<LaunchGroup> {
        if (raw.isNullOrBlank()) return emptyList()
        val stories = raw.lines().mapNotNull { line ->
            val p = line.split("\t")
            if (p.size < 9) return@mapNotNull null
            val kind = try { Kind.valueOf(p[1]) } catch (_: Exception) {
                return@mapNotNull null
            }
            LaunchStory(p[0], kind, NewsItem(
                id = p[2], title = p[3], summary = p[4], body = "",
                imageUrl = p[5].ifBlank { null }, link = p[6],
                sourceName = p[7], category = "Phones",
                publishedAt = p[8].toLongOrNull() ?: 0L,
            ))
        }
        return stories.groupBy { it.device.lowercase() to it.kind }
            .map { (_, g) ->
                LaunchGroup(g.first().device, g.first().kind,
                    g.map { it.item }.sortedByDescending { it.publishedAt })
            }
            .sortedByDescending { it.latestAt }
    }
}

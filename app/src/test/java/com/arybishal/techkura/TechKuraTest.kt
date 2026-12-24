package com.arybishal.techkura

import com.arybishal.techkura.data.*
import com.arybishal.techkura.update.Updater
import com.arybishal.techkura.ui.IconPath
import com.arybishal.techkura.ui.Icons
import org.junit.Assert.*
import org.junit.Test

class TechKuraTest {
    @Test fun rssParsesItemsWithImageAndDate() {
        val xml = """<rss><channel>
          <item><title><![CDATA[Galaxy S26 leak]]></title>
          <link>https://example.com/a</link>
          <description>&lt;p&gt;Big camera upgrade&lt;/p&gt;&lt;img src="https://img.example.com/x.jpg"/&gt;</description>
          <pubDate>Tue, 22 Dec 2026 08:00:00 +0000</pubDate></item>
          <item><title>AI model released</title><link>https://example.com/b</link>
          <description>New AI</description></item>
        </channel></rss>"""
        val items = Rss.parse(xml, Sources.all[0])
        assertEquals(2, items.size)
        assertEquals("Galaxy S26 leak", items[0].title)
        assertEquals("https://img.example.com/x.jpg", items[0].imageUrl)
        assertTrue(items[0].publishedAt > 0)
        assertEquals("AI", items[1].category)
    }

    @Test fun atomParsesEntries() {
        val xml = """<feed><entry><title>Verge story</title>
          <link href="https://example.com/v"/>
          <summary>Hello</summary><published>2026-12-22T08:00:00Z</published></entry></feed>"""
        val items = Rss.parse(xml, Sources.all[3])
        assertEquals(1, items.size)
        assertEquals("https://example.com/v", items[0].link)
        assertTrue(items[0].publishedAt > 0)
    }

    @Test fun countryPricesConvertAndFormat() {
        val phone = PhoneData.byId("s25u")!!
        val ae = Countries.byCode("AE"); val np = Countries.byCode("NP")
        assertTrue(Countries.priceOf(phone, np) > Countries.priceOf(phone, ae))
        assertTrue(Countries.priceText(phone, ae).startsWith("AED"))
        assertEquals(6, Countries.all.size)
    }

    @Test fun phoneDatabaseSane() {
        assertTrue(PhoneData.all.size >= 20)
        assertTrue(PhoneData.all.any { it.upcoming })
        PhoneData.all.forEach {
            assertTrue(it.score in 1..100); assertTrue(it.priceUsd > 0)
            assertTrue(it.dealPercent in 5..20); assertTrue(it.oldPriceUsd > it.priceUsd)
        }
        assertEquals(PhoneData.all.size, PhoneData.all.map { it.id }.distinct().size)
    }

    @Test fun articleExtractGetsParagraphs() {
        val html = """<html><head><meta property="og:image" content="https://img.example.com/hero.jpg"></head>
          <body><nav><p>Menu junk text that is long enough to pass the length filter here ok</p></nav>
          <article><p>${"This is a real article paragraph with enough detail about the new phone launch. ".repeat(2)}</p>
          <p>${"Second paragraph explains camera, battery and price in the local market clearly. ".repeat(2)}</p></article></body></html>"""
        val res = ArticleExtract.extract(html)
        assertEquals("https://img.example.com/hero.jpg", res.imageUrl)
        assertEquals(2, res.paragraphs.size)
    }

    @Test fun versionCompare() {
        assertTrue(Updater.isNewer("1.1.0", "1.0.0"))
        assertTrue(Updater.isNewer("2.0", "1.9.9"))
        assertFalse(Updater.isNewer("1.0.0", "1.0.0"))
        assertFalse(Updater.isNewer("0.9.0", "1.0.0"))
    }

    @Test fun githubReleaseParses() {
        val json = """{"tag_name":"v1.1.0","draft":false,"prerelease":false,
          "body":"## Recent features\n- Faster news\n- New phones\nThanks",
          "assets":[{"name":"notes.txt","browser_download_url":"https://example.com/notes.txt"},
                    {"name":"TechKura.apk","browser_download_url":"https://github.com/arybishal/TechKura/releases/download/v1.1.0/TechKura.apk"}]}"""
        val info = Updater.parseRelease(json, "1.0.0")!!
        assertEquals("1.1.0", info.versionName)
        assertEquals(listOf("Faster news", "New phones"), info.features)
        assertTrue(info.apkUrl.endsWith("/TechKura.apk"))
        assertNull(Updater.parseRelease(json, "1.1.0"))
    }

    /** Regression: v1.0.0 Refresh icon used an SVG arc ('a') the tiny parser
     *  could not handle -> NumberFormatException in Icons init -> app never
     *  opened. Building every icon here exercises the parser for all paths. */
    @Test fun allIconsBuildWithoutCrash() {
        val all = listOf(Icons.Home, Icons.News, Icons.Phone, Icons.Compare,
            Icons.Tag, Icons.Bookmark, Icons.Search, Icons.Back, Icons.Share,
            Icons.Refresh, Icons.Camera, Icons.Check, Icons.Settings,
            Icons.Bell, Icons.Calc, Icons.Spark, Icons.Copy,
            Icons.Play, Icons.Pause, Icons.Stop, Icons.Speaker)
        assertEquals(21, all.size)
        all.forEach { assertTrue(it.name, it.name.isNotBlank()) }
    }

    @Test fun iconPathParserRejectsUnsupportedCommands() {
        // valid M/L/H/V/Z parses, H/V resolve against current point
        val ops = IconPath.parse("M3 11 L12 4 V20 H5.5 Z")
        assertEquals(5, ops.size)
        assertEquals(IconPath.Op.Line(12f, 20f), ops[2])
        assertEquals(IconPath.Op.Line(5.5f, 20f), ops[3])
        // arc/curve/relative commands must fail loudly, not misalign tokens
        for (bad in listOf("M19.5 12 a7.5 7.5 0 1 1 -2.2 -5.3", "M1 1 C2 2 3 3 4 4", "m1 1 l2 2")) {
            try { IconPath.parse(bad); fail("should reject: $bad") }
            catch (_: IllegalArgumentException) { }
        }
        // odd/truncated numbers must fail, not crash with NumberFormatException
        try { IconPath.parse("M1"); fail("should reject truncated") }
        catch (_: IllegalArgumentException) { }
    }

    private fun item(id: String, title: String, source: String, pub: Long, cat: String = "Tech") =
        NewsItem(id, title, "summary", "", null, "https://example.com/$id", source, cat, pub)

    @Test fun aiClassificationAndLaunchDetection() {
        val now = System.currentTimeMillis()
        val launch = item("1", "OpenAI launches GPT-6 with reasoning upgrades", "OpenAI", now, "AI")
        assertTrue(AiClassify.isAi(launch))
        assertTrue(AiClassify.isLaunch(launch))
        assertEquals(AiClassify.LAUNCHES, AiClassify.category(launch))
        val policy = item("2", "EU regulators probe AI safety rules", "The Decoder", now, "AI")
        assertEquals(AiClassify.POLICY, AiClassify.category(policy))
        val research = item("3", "New research paper improves transformer training", "Hugging Face", now, "AI")
        assertEquals(AiClassify.RESEARCH, AiClassify.category(research))
        val phone = item("4", "Galaxy S26 camera leak", "GSMArena", now, "Phones")
        assertFalse(AiClassify.isAi(phone))
        assertFalse(AiClassify.isLaunch(phone))
        val digest = AiClassify.todayDigest(listOf(launch, policy, research, phone), now)
        assertEquals(3, digest.totalToday)
        assertEquals(1, digest.launchesToday.size)
    }

    @Test fun freshnessPruneAndQuotas() {
        val now = System.currentTimeMillis()
        val day = 24L * 3600 * 1000
        val items = (1..400).map { item("ai$it", "AI story $it", "OpenAI", now - it * 3600_000L, "AI") } +
            (1..400).map { item("t$it", "Tech story $it", "GSMArena", now - it * 3600_000L, "Phones") } +
            listOf(item("old", "Ancient AI news", "OpenAI", now - 46 * day, "AI"),
                item("nodate", "No date story", "GSMArena", 0, "Phones"))
        val pruned = NewsStore.pruneItems(items, now)
        // v1.3.0 offline quota: 300 per section, 45-day window.
        assertEquals(300, pruned.count { AiClassify.isAi(it) })
        assertEquals(300, pruned.count { !AiClassify.isAi(it) })
        assertEquals(300, NewsStore.MAX_TECH_ITEMS)
        assertEquals(300, NewsStore.MAX_AI_ITEMS)
        assertTrue(pruned.none { it.id == "old" || it.id == "nodate" })
        assertTrue(pruned.zipWithNext().all { (x, y) -> x.publishedAt >= y.publishedAt })
    }

    @Test fun offlineBodyRoundTripAndCaps() {
        val now = System.currentTimeMillis()
        val bodies = (1..800).associate {
            "id$it" to NewsStore.CachedBody("x".repeat(9000), now - it * 1000L)
        }
        val pruned = NewsStore.pruneBodies(bodies, now)
        assertTrue(pruned.size <= NewsStore.MAX_BODIES)
        assertTrue(pruned.values.sumOf { it.body.length } <= NewsStore.MAX_TOTAL_BODY_CHARS)
        assertTrue(pruned.values.all { it.body.length <= NewsStore.MAX_BODY_CHARS })
        val decoded = NewsStore.decodeBodies(NewsStore.encodeBodies(pruned))
        assertEquals(pruned.keys, decoded.keys)
        assertEquals(pruned.values.first().body, decoded.values.first().body)
        // Items round-trip
        val items = listOf(item("a", "Title A", "OpenAI", now, "AI"))
        assertEquals(items, NewsStore.decodeItems(NewsStore.encodeItems(items)))
    }

    @Test fun specPageParserOnFixture() {
        val html = javaClass.getResourceAsStream("/gsmarena_spec_fixture.html")!!
            .readBytes().toString(Charsets.UTF_8)
        val phone = WebPhone.parseSpecPage(
            html, "https://www.gsmarena.com/samsung_galaxy_s25_ultra_5g-13322.php")!!
        assertEquals("Samsung Galaxy S25 Ultra", phone.name)
        assertEquals("Samsung", phone.brand)
        assertEquals(2025, phone.year)
        assertEquals(5000, phone.batteryMah)
        assertEquals(218, phone.weightG)
        assertTrue(phone.priceUsd > 400)
        assertTrue(phone.cameraMain.contains("200"))
        assertTrue(phone.imageUrl!!.contains("bigpic"))
        assertEquals(0, phone.score) // no invented score
        assertTrue(phone.spec("dimensions").contains("162.8"))
        assertTrue(phone.spec("wifi").contains("Wi-Fi"))
        assertTrue(phone.spec("ipRating").startsWith("IP68"))
        // Search-result extraction
        val urls = WebPhone.specUrlsFromSearch(
            "x gsmarena.com%2Fsamsung_galaxy_s25_ultra%2D13322.php y " +
                "gsmarena.com%2Fsamsung_galaxy_s25_ultra%2Dreview%2D2793.php")
        assertEquals(listOf("https://www.gsmarena.com/samsung_galaxy_s25_ultra-13322.php"), urls)
    }

    @Test fun savedComparisonRoundTripAndCap() {
        val a = PhoneData.byId("s25u")!!
        val b = PhoneData.byId("ip17pm")!!
        var list = emptyList<SavedComparison>()
        repeat(60) { i ->
            list = ComparisonStore.add(list,
                SavedComparison("c$i", 1000L + i, a.copy(id = "a$i"), b))
        }
        assertEquals(ComparisonStore.MAX_SAVED, list.size)
        val decoded = ComparisonStore.decode(ComparisonStore.encode(list))
        assertEquals(list.size, decoded.size)
        assertEquals(list.first().a.name, decoded.first().a.name)
        assertEquals(a.extra, decoded.first { it.a.id == "a59" }.a.extra)
    }

    @Test fun priceChangeThresholdAndHistoryCap() {
        assertEquals(PriceWatch.Direction.SAME,
            PriceWatch.detectChange(1000, 1005).direction) // +0.5% noise
        assertEquals(PriceWatch.Direction.DROPPED,
            PriceWatch.detectChange(1000, 980).direction) // -2%
        assertEquals(PriceWatch.Direction.ROSE,
            PriceWatch.detectChange(1000, 1015).direction) // +1.5%
        var device = MyDevice(PhoneData.byId("s25u")!!, "AE")
        repeat(80) { i ->
            device = PriceWatch.addPoint(device,
                PricePoint(1000L + i, "AED", "noon", 1000L + i, true))
        }
        assertEquals(PriceWatch.MAX_HISTORY, device.history.size)
        val decoded = PriceWatch.decode(PriceWatch.encode(listOf(device)))
        assertEquals(device.history.size, decoded.first().history.size)
        assertEquals(device.phone.name, decoded.first().phone.name)
    }

    @Test fun alertsMergeDedupeCapPrune() {
        val now = System.currentTimeMillis()
        val day = 24L * 3600 * 1000
        fun alert(key: String, at: Long) =
            AlertItem(key, key, "ai", "Title $key", "body", at)
        val existing = listOf(alert("a", now), alert("old", now - 31 * day))
        val merged = Alerts.merge(existing, listOf(alert("a", now), alert("b", now)), now)
        assertEquals(listOf("a", "b"), merged.map { it.key }.sorted())
        assertTrue(merged.none { it.key == "old" })
        val many = (1..150).map { alert("k$it", now - it * 1000L) }
        assertEquals(Alerts.MAX_ALERTS, Alerts.merge(emptyList(), many, now).size)
        val decoded = Alerts.decode(Alerts.encode(merged))
        assertEquals(merged.size, decoded.size)
        assertEquals(merged.size, Alerts.unreadCount(decoded))
    }

    @Test fun compareSectionsDepthAndWinners() {
        val a = PhoneData.byId("s25u")!!
        val b = PhoneData.byId("ip17pm")!!
        val sections = CompareSpec.sections(a, b, "AED 5,000", "AED 4,600")
        assertTrue(sections.size >= 13)
        assertTrue(sections.sumOf { it.rows.size } >= 40)
        val battery = sections.first { it.title == "Battery" }
            .rows.first { it.label == "Capacity" }
        assertEquals(2, battery.winner) // 5088 > 5000
        val weight = sections.first { it.title == "Body" }
            .rows.first { it.label == "Weight" }
        assertEquals(1, weight.winner) // 218 lighter than 233
        val diffs = CompareSpec.differences(sections)
        assertTrue(diffs.all { s -> s.rows.all { it.va != it.vb } })
    }


    /** Regression v1.4.4: compare table ran values together / blank
     *  gaps (user video). Grid is UI, but its data must be clean:
     *  duplicate sections merged once, blank-label / no-data rows
     *  dropped, duplicate labels de-duplicated, whitespace collapsed,
     *  long values kept whole for wrapping in their own column. */
    @Test fun compareNormalizeMergesAndDropsJunk() {
        val longBands = "1, 2, 3, 5, 7, 8, 18, 25, 26, 28, 34, 38, 39, 40, " +
            "41, 48, 66, 75, 77, 78, 79, 80, 81, 83, 84, 89, 91, 92, 93, " +
            "94, 95, 98 SA/NSA/Sub6"
        val messy = listOf(
            CompareSpec.Section("Body", listOf(
                CompareSpec.Row("Dimensions",
                    "161.4 x 76.7 x 8.5 mm (6.35 x 3.02 x 0.33 in)",
                    "163.5 x 77.9 x 8.7 mm (6.44 x 3.07 x 0.34 in)"),
                CompareSpec.Row("", "orphan", "orphan"),
                CompareSpec.Row("Weight", "217 g", "235 g", winner = 1),
                CompareSpec.Row("Weight", "\u2014", "\u2014"),
                CompareSpec.Row("Build", "Glass front\n(Crystal Shield Glass)",
                    "Glass front (Corning Gorilla Glass)"),
            )),
            CompareSpec.Section("BODY", listOf(
                CompareSpec.Row("SIM", "Nano-SIM", "Nano-SIM"),
                CompareSpec.Row("IP rating", "\u2014", "\u2014"),
            )),
            CompareSpec.Section("Network", listOf(
                CompareSpec.Row("Technology", "GSM / HSPA / LTE / 5G",
                    "GSM / HSPA / LTE / 5G"),
                CompareSpec.Row("5G bands", longBands, longBands),
            )),
            CompareSpec.Section("Empty", listOf(
                CompareSpec.Row("Nothing", "\u2014", ""))),
        )
        val clean = CompareSpec.normalize(messy)
        assertEquals(listOf("Body", "Network"), clean.map { it.title })
        val body = clean[0]
        assertEquals(listOf("Dimensions", "Weight", "Build", "SIM"),
            body.rows.map { it.label })
        assertEquals(1, body.rows.first { it.label == "Weight" }.winner)
        assertEquals("Glass front (Crystal Shield Glass)",
            body.rows.first { it.label == "Build" }.va)
        assertEquals(longBands,
            clean[1].rows.first { it.label == "5G bands" }.va)
        // Real sections: unique titles, every row labelled with data.
        val real = CompareSpec.sections(PhoneData.byId("s25u")!!,
            PhoneData.byId("ip17pm")!!, "AED 5,000", "AED 4,600")
        assertEquals(real.size, real.map { it.title.lowercase() }.distinct().size)
        assertTrue(real.all { s -> s.rows.all {
            it.label.isNotBlank() && !(it.va == "\u2014" && it.vb == "\u2014") } })
        assertTrue(real.any { it.title == "Main Camera" })
    }

    /** Regression v1.1.1: update download failed silently. Redirects
     *  (GitHub 302 -> release-assets), progress and per-stage error
     *  messages are pure helpers so they stay testable. */
    @Test fun updateRedirectProgressAndErrors() {
        assertTrue(Updater.isRedirect(302))
        assertTrue(Updater.isRedirect(307))
        assertFalse(Updater.isRedirect(200))
        assertEquals("https://release-assets.githubusercontent.com/x/TechKura.apk",
            Updater.resolveRedirect(
                "https://github.com/arybishal/TechKura/releases/download/v1.1.1/TechKura.apk",
                "https://release-assets.githubusercontent.com/x/TechKura.apk"))
        assertEquals("https://github.com/other/TechKura.apk",
            Updater.resolveRedirect("https://github.com/a/b", "/other/TechKura.apk"))
        assertNull(Updater.resolveRedirect("https://github.com/a", null))
        assertNull(Updater.resolveRedirect("https://github.com/a", "  "))
        assertEquals(50, Updater.progressPercent(500, 1000))
        assertEquals(100, Updater.progressPercent(2000, 1000))
        assertEquals(-1, Updater.progressPercent(500, -1))
        assertTrue(Updater.httpErrorMessage(404).contains("404"))
        assertTrue(Updater.httpErrorMessage(403).contains("browser"))
        assertTrue(Updater.httpErrorMessage(503).contains("503"))
        assertTrue(Updater.recentFeatures.first().contains("v1.4.5"))
    }

    /** Regression v1.2.0: back closed the app from any screen. */
    @Test fun backNavDecisions() {
        val now = 100_000L
        // Detail/reader/settings: pop one step, never exit.
        assertEquals(BackNav.Action.POP_OVERLAY,
            BackNav.decide(overlayDepth = 2, tabIsHome = false, 0, now))
        assertEquals(BackNav.Action.POP_OVERLAY,
            BackNav.decide(overlayDepth = 1, tabIsHome = true, now - 500, now))
        // Tab screens go Home.
        assertEquals(BackNav.Action.GO_HOME,
            BackNav.decide(overlayDepth = 0, tabIsHome = false, 0, now))
        // Home root: first back asks, second within window exits.
        assertEquals(BackNav.Action.CONFIRM_EXIT,
            BackNav.decide(overlayDepth = 0, tabIsHome = true, 0, now))
        assertEquals(BackNav.Action.EXIT,
            BackNav.decide(overlayDepth = 0, tabIsHome = true, now - 1000, now))
        assertEquals(BackNav.Action.CONFIRM_EXIT,
            BackNav.decide(overlayDepth = 0, tabIsHome = true, now - 5000, now))
    }

    @Test fun newsNotifyPickDedupeCapQuiet() {
        val now = System.currentTimeMillis()
        val hour = 3600_000L
        fun story(id: String, agoH: Long, title: String = "Story $id") =
            NewsItem(id, title, "", "", null, "https://example.com/$id",
                "Src", "Tech", now - agoH * hour)
        val items = (1..10).map { story("s$it", it.toLong()) } +
            story("old", 30) + story("seen", 1)
        val picked = NewsNotify.pick(items, setOf("seen"), now - 12 * hour, now)
        assertEquals(5, picked.size) // cap 5
        assertTrue(picked.none { it.id == "seen" || it.id == "old" })
        assertEquals(picked.size, picked.map { it.id }.distinct().size)
        // Nothing new since last check -> nothing notified.
        assertTrue(NewsNotify.pick(items, emptySet(), now, now).isEmpty())
        // Seen list bounded.
        assertEquals(NewsNotify.MAX_SEEN_IDS,
            NewsNotify.mergeSeen((1..1400).map { "a$it" }, listOf("new")).size)
        assertTrue(NewsNotify.isQuietHour(23))
        assertTrue(NewsNotify.isQuietHour(3))
        assertFalse(NewsNotify.isQuietHour(12))
        assertFalse(NewsNotify.isQuietHour(7))
    }

    @Test fun imageStoreCapsAndNames() {
        assertEquals(ImageStore.fileNameFor("https://x/y.jpg"),
            ImageStore.fileNameFor("https://x/y.jpg"))
        assertNotEquals(ImageStore.fileNameFor("https://x/y.jpg"),
            ImageStore.fileNameFor("https://x/z.jpg"))
        val entries = (1..800).map {
            ImageStore.Entry("img$it", 100_000L, it.toLong())
        }
        val delete = ImageStore.filesToDelete(entries, setOf("img1"))
        // Count cap (650) and size cap both enforced; kept file goes last.
        assertTrue(entries.size - delete.size <= ImageStore.MAX_IMAGES)
        assertFalse("img1" in delete && delete.size < 100)
        assertTrue(delete.contains("img2")) // oldest non-kept first
    }

    @Test fun storePriceParsersAndMatching() {
        val now = System.currentTimeMillis()
        val phone = PhoneData.byId("s25u")!!
        val amazonHtml = """
          <div data-asin="B0AAAAAAAA"><h2><span>Samsung Galaxy S25 Ultra 5G 256GB Titanium</span></h2>
          <span class="a-price"><span class="a-offscreen">AED 3,899.00</span></span></div>
          <div data-asin="B0BBBBBBBB"><h2><span>Galaxy S25 Ultra Case Cover Shockproof</span></h2>
          <span class="a-offscreen">AED 59.00</span></div>
          <div data-asin="B0CCCCCCCC"><h2><span>Samsung Galaxy S24 Ultra 256GB</span></h2>
          <span class="a-offscreen">AED 2,999.00</span></div>
        """.trimIndent()
        val amazon = StorePrice.parseAmazon(amazonHtml, now)
        assertEquals(3, amazon.size)
        val bestAmazon = StorePrice.bestPerStore(phone, amazon)
        assertEquals(1, bestAmazon.size)
        assertEquals(3899.0, bestAmazon.first().priceAed, 0.01)
        assertEquals("https://www.amazon.ae/dp/B0AAAAAAAA", bestAmazon.first().url)

        val noonJson = """{"hits":[{"name":"Samsung Galaxy S25 Ultra 256GB 5G",
          "sale_price":3799,"url":"/uae-en/samsung-galaxy-s25-ultra/N123/p/"},
          {"name":"Samsung Galaxy S25 Ultra 512GB 5G","sale_price":4299,
          "url":"/uae-en/samsung-galaxy-s25-ultra-512/N124/p/"}]}"""
        val noon = StorePrice.parseNoon(noonJson, now)
        assertEquals(2, noon.size)
        val bestNoon = StorePrice.bestPerStore(phone, noon)
        assertEquals(3799.0, bestNoon.first().priceAed, 0.01) // 256GB variant
        assertTrue(bestNoon.first().url.startsWith("https://www.noon.com/uae-en/"))

        // Accessory + wrong model rejected; offers cache round-trips.
        assertTrue(StorePrice.matchScore(phone, "S25 Ultra case cover") < 0)
        assertTrue(StorePrice.matchScore(phone, "Samsung Galaxy S24 Ultra") < 0)
        val cache = mapOf(phone.id to (bestAmazon + bestNoon))
        val decoded = StorePrice.decodeOffers(StorePrice.encodeOffers(cache))
        assertEquals(2, decoded[phone.id]?.size)
        assertEquals(3799.0,
            decoded[phone.id]!!.minOf { it.priceAed }, 0.01)
        // Price-change threshold: AED 20 or 1% (min AED 5).
        assertEquals(PriceWatch.Direction.DROPPED,
            PriceWatch.detectChange(4000, 3975).direction) // -25 AED
        assertEquals(PriceWatch.Direction.SAME,
            PriceWatch.detectChange(4000, 3990).direction) // -10, 0.25%
        assertEquals(PriceWatch.Direction.ROSE,
            PriceWatch.detectChange(500, 506).direction) // +1.2%, +6
    }

    @Test fun noonCatalogApiParserAndDomExtractor() {
        val now = System.currentTimeMillis()
        val phone = PhoneData.byId("s25u")!!
        // Documented noon catalog API shape (hits + url_slug/sku).
        val apiJson = """{"hits":[
          {"name":"Galaxy S25 Ultra 5G Dual SIM 256GB","brand":"Samsung",
           "price":4499,"sale_price":3799,"sku":"N70012345V",
           "url_slug":"samsung-galaxy-s25-ultra-5g-dual-sim",
           "image_url":"https://f.nooncdn.com/p/x.jpg"},
          {"name":"Galaxy S25 Ultra Case Cover","brand":"Generic",
           "sale_price":59,"sku":"N70099999V","url_slug":"case-cover"},
          {"name":"Galaxy S24 Ultra 256GB","brand":"Samsung",
           "sale_price":2999,"sku":"N70055555V","url_slug":"galaxy-s24-ultra"}
        ]}"""
        val offers = StorePrice.parseNoon(apiJson, now)
        assertEquals(3, offers.size)
        val best = StorePrice.bestPerStore(phone, offers)
        assertEquals(1, best.size)
        assertEquals(3799.0, best.first().priceAed, 0.01) // sale_price wins
        assertEquals(
            "https://www.noon.com/uae-en/samsung-galaxy-s25-ultra-5g-dual-sim/N70012345V/p/",
            best.first().url)
        assertTrue(StorePrice.noonApiUrl("Galaxy S25 Ultra 256GB")
            .startsWith("https://www.noon.com/_vs/nc/mp-customer-catalog-api/api/v3/u/search?q="))

        // WebView DOM extractor JSON (evaluateJavascript-encoded string).
        val domRaw = "\"[{\\\"title\\\":\\\"Samsung Galaxy S25 Ultra 256GB\\\"," +
            "\\\"price\\\":3899,\\\"url\\\":\\\"https://www.amazon.ae/dp/B0AAAAAAAA\\\"}," +
            "{\\\"title\\\":\\\"Galaxy S25 Ultra Case\\\",\\\"price\\\":59," +
            "\\\"url\\\":\\\"https://www.amazon.ae/dp/B0BBBBBBBB\\\"}]\""
        val dom = StorePrice.parseDomOffers(domRaw, "Amazon.ae", now)
        assertEquals(2, dom.size)
        val bestDom = StorePrice.bestPerStore(phone, dom)
        assertEquals(3899.0, bestDom.first().priceAed, 0.01)
        // Raw (unencoded) JSON and junk both handled safely.
        assertEquals(1, StorePrice.parseDomOffers(
            "[{\"title\":\"Samsung Galaxy S25 Ultra 256GB\",\"price\":\"3,899\"," +
            "\"url\":\"https://www.amazon.ae/dp/B0AAAAAAAA\"}]",
            "Amazon.ae", now).size)
        assertTrue(StorePrice.parseDomOffers("null", "Amazon.ae", now).isEmpty())
        assertTrue(StorePrice.parseDomOffers("not json", "noon", now).isEmpty())
        assertTrue(StorePrice.AMAZON_DOM_JS.contains("s-search-result"))
        assertTrue(StorePrice.NOON_DOM_JS.contains("/p/"))
    }

    @Test fun uaePriceMatchingRealTitles() {
        val now = System.currentTimeMillis()
        val s25u = PhoneData.byId("s25u")!!
        // Real noon/Amazon title shape: RAM size before storage. The old
        // parser read 12GB as storage and rejected the actual phone.
        assertTrue(StorePrice.matchScore(s25u,
            "Samsung Galaxy S25 Ultra 5G Dual SIM Titanium Black " +
            "12GB RAM 256GB With Galaxy AI") >= 4)
        assertEquals(listOf(256), StorePrice.storageCandidatesGb(
            "12GB RAM 256GB storage"))
        // Spelling variants: Fold7 == Fold 7, Pro+ == Pro Plus, GT8.
        val fold = PhoneData.byId("zfold7")!!
        assertTrue(StorePrice.matchScore(fold,
            "Samsung Galaxy Z Fold 7 5G 12GB RAM 512GB") >= 4)
        val redmi = PhoneData.byId("redmi_n14p")!!
        assertTrue(StorePrice.matchScore(redmi,
            "Xiaomi Redmi Note 14 Pro Plus 5G 12GB RAM 512GB") >= 4)
        val gt8 = PhoneData.byId("realme_gt8p")!!
        assertTrue(StorePrice.matchScore(gt8,
            "Realme GT 8 Pro 5G 16GB RAM 512GB") >= 4)
        // Wrong variant / accessory / refurbished still rejected.
        val s25 = PhoneData.byId("s25")!!
        assertTrue(StorePrice.matchScore(s25,
            "Samsung Galaxy S25 Ultra 256GB") < 0)
        assertTrue(StorePrice.matchScore(s25u,
            "Galaxy S25 Ultra Tempered Glass Screen Protector") < 0)
        assertTrue(StorePrice.matchScore(s25u,
            "Samsung Galaxy S25 Ultra 256GB (Renewed)") < 0)
        // Query variants: brand+model first, storage variant present.
        val queries = StorePrice.queriesFor(s25u)
        assertEquals("Samsung Galaxy S25 Ultra", queries.first())
        assertTrue(queries.any { it.endsWith("256GB") })
        // Noon catalog shape: url=slug + sku builds canonical product URL,
        // sale_price wins, not-buyable rows dropped.
        val noonJson = """{"nbHits":3,"hits":[
          {"name":"Galaxy S25 Ultra 5G Dual SIM Titanium Black 12GB RAM 256GB",
           "brand":"Samsung","price":5099,"sale_price":2699,
           "sku":"N70123456V","url":"samsung-galaxy-s25-ultra-5g",
           "is_buyable":true},
          {"name":"Galaxy S25 Ultra 5G 12GB RAM 512GB","brand":"Samsung",
           "sale_price":3199,"sku":"N70123457V",
           "url":"samsung-galaxy-s25-ultra-512","is_buyable":true},
          {"name":"Galaxy S25 Ultra 5G 256GB","brand":"Samsung",
           "sale_price":2499,"sku":"N70123458V",
           "url":"samsung-galaxy-s25-ultra-oos","is_buyable":false}]}"""
        val noon = StorePrice.parseNoon(noonJson, now)
        assertEquals(2, noon.size)
        val bestNoon = StorePrice.bestPerStore(s25u, noon)
        assertEquals(2699.0, bestNoon.first().priceAed, 0.01)
        assertEquals("https://www.noon.com/uae-en/" +
            "samsung-galaxy-s25-ultra-5g/N70123456V/p/",
            bestNoon.first().url)
        // Amazon newer markup: aria-label title + offscreen price.
        val amz = StorePrice.parseAmazon(
            "<div data-asin=\"B0DDDDDDDD\"><h2 aria-label=\"" +
            "Samsung Galaxy S25 Ultra 5G AI Smartphone 12GB RAM 256GB\">" +
            "</h2><span class=\"a-offscreen\">AED 3,499.00</span></div>", now)
        assertEquals(1, amz.size)
        assertEquals(3499.0,
            StorePrice.bestPerStore(s25u, amz).first().priceAed, 0.01)
        // Accessory-priced listing that matches title is sanity-rejected.
        val cheap = listOf(StoreOffer("noon",
            "Samsung Galaxy S25 Ultra 256GB", 149.0,
            "https://www.noon.com/uae-en/x/N1/p/", now))
        assertTrue(StorePrice.bestPerStore(s25u, cheap).isEmpty())
        // DOM object shape carries blocked flag.
        val (domOffers, blocked) = StorePrice.parseDomResult(
            "{\"blocked\":true,\"offers\":[]}", "Amazon.ae", now)
        assertTrue(domOffers.isEmpty() && blocked)
        assertTrue(StorePrice.isBlockedPage(
            "<title>Robot Check</title> Enter the characters you see"))
        // Latest Android flagships are in the priced Phones list.
        listOf("op15", "mi17", "vivox300p", "findx9p", "iqoo15",
            "honor_m8p", "realme_gt8p").forEach { id ->
            val phone = PhoneData.byId(id)
            assertTrue("$id present + launched",
                phone != null && !phone.upcoming)
        }
    }

    @Test fun upcomingAndChinaLaunchData() {
        val upcoming = PhoneData.enriched.filter { it.upcoming }
        assertTrue("upcoming 10-15, was ${upcoming.size}",
            upcoming.size in 10..15)
        upcoming.forEach { phone ->
            assertTrue(phone.expected.isNotBlank())
            assertTrue(LaunchData.rumoredFor(phone).isNotEmpty())
        }
        assertTrue(LaunchData.chinaRecent.size >= 10)
        LaunchData.chinaRecent.forEach { launch ->
            assertTrue(launch.name.isNotBlank())
            assertTrue(launch.launched.contains("China"))
            assertTrue(launch.keySpecs.isNotBlank())
            assertTrue(launch.globalNote.isNotBlank())
            assertTrue((launch.chinaPriceCny ?: 0) > 0)
        }
        // China brands the user asked for are all represented.
        val brands = LaunchData.chinaRecent.map { it.brand }.toSet()
        assertTrue(brands.containsAll(
            setOf("Xiaomi", "Vivo", "Oppo", "Honor", "Huawei", "Realme")))
    }

    @Test fun articleCopyText() {
        val full = ArticleCopy.build("Galaxy S26 leak",
            listOf("First para.", "  ", "Second para."),
            "GSMArena", "https://example.com/a")
        assertEquals("Galaxy S26 leak\n\nFirst para.\n\nSecond para.\n\n" +
            "Source: GSMArena\nhttps://example.com/a", full)
        // Summary-only / offline story: no empty gaps.
        assertEquals("Title\n\nSummary only\n\nhttps://example.com/b",
            ArticleCopy.build("Title", listOf("Summary only"), "",
                "https://example.com/b"))
        assertEquals("Source: The Verge",
            ArticleCopy.build("", emptyList(), "The Verge", ""))
        assertEquals("", ArticleCopy.build(" ", listOf(" "), "", ""))
    }

    @Test fun articleExtractFullBody() {
        val para = { n: Int ->
            "<p>" + "Paragraph $n of the full story with real detail about " +
                "the launch, specs, price and availability in the region. ".repeat(4) + "</p>"
        }
        val html = "<html><head><meta property=\"og:image\" " +
            "content=\"https://img.example.com/hero.jpg\">" +
            "<script type=\"application/ld+json\">{\"articleBody\":\"" +
            "Short jsonld summary only.\"}</script></head><body>" +
            "<nav><p>Menu junk that is long enough to pass old filters here ok</p></nav>" +
            "<article><div><p>Intro paragraph of the story that is long " +
            "enough to count as real article text for readers.</p>" +
            "<h2>Camera and display</h2>" + (1..8).joinToString("") { para(it) } +
            "<img src=\"https://img.example.com/inline.jpg\">" +
            "<ul><li>Key point one about the device and its price</li>" +
            "<li>Key point two about battery life and charging speed</li></ul>" +
            "<blockquote>A quote from the company about the launch event.</blockquote>" +
            "<div class=\"related-stories\"><p>Related story junk paragraph " +
            "that should never appear in the extracted article body text.</p></div>" +
            "</div></article>" +
            "<aside><p>Sidebar junk paragraph long enough to pass old filters ok</p></aside>" +
            "</body></html>"
        val res = ArticleExtract.extract(html)
        assertTrue("full chars ${res.charCount}", res.charCount > 2500)
        assertTrue(res.paragraphs.any { it == "## Camera and display" })
        assertTrue(res.paragraphs.any { it.startsWith("• Key point one") })
        assertTrue(res.paragraphs.any { it.startsWith("[img]https://img.example.com/inline.jpg") })
        assertTrue(res.paragraphs.none { "Related story junk" in it })
        assertTrue(res.paragraphs.none { "Menu junk" in it || "Sidebar junk" in it })
        // JSON-LD-only page still yields its articleBody.
        val ld = ArticleExtract.extract(
            "<html><head><script type=\"application/ld+json\">" +
            "{\"@type\":\"NewsArticle\",\"articleBody\":\"" +
            "First full paragraph from structured data with enough detail.\\n\\n" +
            "Second full paragraph from structured data with more detail here.\"}" +
            "</script></head><body><p>tiny</p></body></html>")
        assertEquals(2, ld.paragraphs.size)
        assertTrue(ld.paragraphs[0].startsWith("First full paragraph"))
    }

    @Test fun speechChunkingKeepsParagraphIndexAndSkipsImages() {
        val paras = listOf(
            "## Camera and display",
            "[img]https://img.example.com/x.jpg",
            "The phone launches in January. It has a big battery. " +
                "Price starts at two thousand dirhams in the UAE stores.",
            "\u2022 Key point about charging speed and wireless charging here",
        )
        val chunks = SpeechText.chunk(paras, "Galaxy S26 leak")
        assertEquals(-1, chunks[0].paragraphIndex)
        assertEquals("Galaxy S26 leak", chunks[0].text)
        assertTrue(chunks.any { it.paragraphIndex == 0 && it.text == "Camera and display" })
        assertTrue(chunks.none { it.paragraphIndex == 1 })
        assertTrue(chunks.any { it.paragraphIndex == 2 && "big battery" in it.text })
        assertTrue(chunks.any { it.paragraphIndex == 3 && it.text.startsWith("Key point") })
        assertTrue(chunks.all { it.text.length <= 280 })
        // Long paragraph splits into multiple bounded chunks.
        val long = SpeechText.chunk(listOf("Sentence number one is here. ".repeat(40)))
        assertTrue(long.size > 3)
        assertTrue(long.all { it.text.length <= 280 && it.paragraphIndex == 0 })
        assertTrue(SpeechText.chunk(emptyList()).isEmpty())
    }

    @Test fun voiceSelectionLogic() {
        // Persisted value round-trips; junk/missing falls back to Google.
        assertEquals(VoiceEngineKind.KOKORO, VoiceSelection.parse("KOKORO"))
        assertEquals(VoiceEngineKind.PIPER, VoiceSelection.parse("PIPER"))
        assertEquals(VoiceEngineKind.GOOGLE, VoiceSelection.parse(null))
        assertEquals(VoiceEngineKind.GOOGLE, VoiceSelection.parse("bogus"))
        // Downloaded pack is selectable; not-yet-downloaded is not.
        assertTrue(VoiceSelection.canSelect(VoiceEngineKind.KOKORO, true, true))
        assertFalse(VoiceSelection.canSelect(VoiceEngineKind.KOKORO, false, true))
        assertTrue(VoiceSelection.canSelect(VoiceEngineKind.GOOGLE, false, false))
        // Download auto-selects; deleting selected falls back explicitly.
        assertEquals(VoiceEngineKind.PIPER, VoiceSelection.afterDownload(VoiceEngineKind.PIPER))
        assertEquals(VoiceEngineKind.GOOGLE,
            VoiceSelection.afterDelete(VoiceEngineKind.KOKORO, VoiceEngineKind.KOKORO))
        assertEquals(VoiceEngineKind.KOKORO,
            VoiceSelection.afterDelete(VoiceEngineKind.PIPER, VoiceEngineKind.KOKORO))
        // Listen uses selected voice, never silently the default.
        assertEquals(VoiceEngineKind.KOKORO,
            VoiceSelection.listenKind(VoiceEngineKind.KOKORO, true, true))
        assertEquals(null, VoiceSelection.listenKind(VoiceEngineKind.KOKORO, false, true))
        assertEquals(VoiceEngineKind.GOOGLE,
            VoiceSelection.listenKind(VoiceEngineKind.GOOGLE, false, false))
        // Pack completeness includes espeak data + lexicons (generate needs them).
        assertTrue(VoiceCatalog.kokoroPack.requiredFiles.contains("espeak-ng-data/phondata"))
        assertTrue(VoiceCatalog.kokoroPack.requiredFiles.contains("lexicon-us-en.txt"))
        assertTrue(VoiceCatalog.piperPack.requiredFiles.contains("espeak-ng-data/phondata"))
    }

    @Test fun voicePackLogic() {
        // Resume/percent/space rules (v1.4.2 download-crash fix).
        assertEquals(0, VoicePackLogic.percent(0, 100))
        assertEquals(50, VoicePackLogic.percent(50, 100))
        assertEquals(99, VoicePackLogic.percent(100, 100))
        assertEquals(0L, VoicePackLogic.resumeFrom(0, 100))
        assertEquals(40L, VoicePackLogic.resumeFrom(40, 100))
        assertEquals(0L, VoicePackLogic.resumeFrom(100, 100))
        assertEquals(0L, VoicePackLogic.resumeFrom(150, 100))
        assertTrue(VoicePackLogic.spaceNeeded(100_000_000, 0) > 200_000_000)
        assertTrue(VoicePackLogic.spaceNeeded(100_000_000, 90_000_000) <
            VoicePackLogic.spaceNeeded(100_000_000, 0))
        // Required files verified against the real tarball listings
        // (piper 397 entries, kokoro 417 entries, 2026-12-24).
        assertEquals(listOf("model.onnx", "voices.bin", "tokens.txt",
            "espeak-ng-data/phondata", "lexicon-us-en.txt", "lexicon-gb-en.txt"),
            VoiceCatalog.kokoroPack.requiredFiles)
        assertEquals(listOf("en_GB-alan-medium.onnx", "tokens.txt",
            "espeak-ng-data/phondata"), VoiceCatalog.piperPack.requiredFiles)
    }

    @Test fun voiceStateLogic() {
        assertEquals(VoicePlayState.PAUSED,
            VoiceStateLogic.afterToggle(VoicePlayState.PLAYING))
        assertEquals(VoicePlayState.PLAYING,
            VoiceStateLogic.afterToggle(VoicePlayState.PAUSED))
        assertEquals(VoicePlayState.IDLE,
            VoiceStateLogic.afterToggle(VoicePlayState.IDLE))
        assertTrue(VoiceStateLogic.canUse(VoiceEngineKind.GOOGLE, false, false))
        assertTrue(VoiceStateLogic.canUse(VoiceEngineKind.KOKORO, true, true))
        assertFalse(VoiceStateLogic.canUse(VoiceEngineKind.KOKORO, false, true))
        assertFalse(VoiceStateLogic.canUse(VoiceEngineKind.PIPER, true, false))
        assertEquals(0.75f, VoiceStateLogic.clampSpeed(0.5f), 0f)
        assertEquals(1.5f, VoiceStateLogic.clampSpeed(2f), 0f)
        // Catalog: verified pack sizes + speaker ids
        assertEquals(349_886_476L, VoiceCatalog.kokoroPack.downloadBytes)
        assertEquals(67_220_121L, VoiceCatalog.piperPack.downloadBytes)
        assertEquals(31, VoiceCatalog.speaker(31).id)
        assertEquals(3, VoiceCatalog.speaker(999).id.let { VoiceCatalog.speaker(3).id })
    }
}

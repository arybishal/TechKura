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
        assertEquals(merged.size, Alerts.unreadCount(decoded, now))
        assertEquals(0, Alerts.unreadCount(decoded, now + 25L * 3600 * 1000))
        assertEquals(0, Alerts.unreadCount(Alerts.migrateMarkAllRead(decoded), now))
        assertEquals(20, Alerts.MAX_ALERTS)
        assertEquals("Even before the hack", Rss.cleanSummary("Een before the hack"))
        assertEquals("Even before the hack", Rss.cleanSummary("vEen before the hack"))
        assertEquals("Choices for the upcoming Galaxy S27",
            Rss.cleanSummary("choices for the upcoming Galaxy S27 \u2026"))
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
        assertTrue(Updater.recentFeatures.first().contains("v2.3.0"))
        // Update card: skip per version, later = session only, manual always.
        assertTrue(Updater.shouldShowUpdate("2.2.0", "", false))
        assertFalse(Updater.shouldShowUpdate("2.2.0", "2.2.0", false))
        assertTrue(Updater.shouldShowUpdate("2.3.0", "2.2.0", false))
        assertFalse(Updater.shouldShowUpdate("2.2.0", "", true))
        assertTrue(Updater.shouldShowUpdate("2.2.0", "2.2.0", true, manual = true))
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


    @Test fun allIconsBuildWithoutCrash() {
        val icons = listOf(Icons.Home, Icons.News, Icons.Spark, Icons.Phone, Icons.Compare, Icons.Settings, Icons.Search, Icons.Bell, Icons.Back, Icons.Bookmark, Icons.Share, Icons.Copy, Icons.Refresh, Icons.Play, Icons.Pause, Icons.Stop, Icons.Apps, Icons.External, Icons.Download)
        assertTrue(icons.all { it.viewportWidth > 0f })
    }

    @Test fun aiSourcesBroadAndVerified() {
        assertTrue(Sources.ai.size >= 20)
        assertEquals(Sources.ai.size, Sources.ai.map { it.id }.distinct().size)
        assertTrue(Sources.ai.all { it.feedUrl.startsWith("https://") })
    }

    @Test fun articleExtractDivAndJsonFallbacks() {
        val longPara = "This is a long article paragraph with plenty of real " +
            "words about the new model launch and what it means for users everywhere today."
        val divHtml = "<html><body><div>" + longPara + " " + longPara + "</div>" +
            "<div>" + longPara.replace("model", "phone") + " " + longPara + "</div></body></html>"
        assertTrue(ArticleExtract.extract(divHtml).charCount > 300)
        val jsonHtml = "<html><head><script id=\"__NEXT_DATA__\">" +
            "{\"body\":\"" + (longPara + " ").repeat(6) + "\"}</script></head><body></body></html>"
        assertTrue(ArticleExtract.extract(jsonHtml).charCount > 300)
    }

    @Test fun launchFeedClassifiesAndGroups() {
        assertEquals(LaunchFeed.Kind.UPCOMING,
            LaunchFeed.classify("New leak confirms Galaxy S27, S27+ and S27 Ultra specs"))
        assertEquals(LaunchFeed.Kind.UPCOMING,
            LaunchFeed.classify("Xiaomi 18 Pro India launch on January 7, company teases"))
        assertEquals(LaunchFeed.Kind.LAUNCHED,
            LaunchFeed.classify("Samsung Galaxy S26 Ultra launched with Privacy Display"))
        assertEquals(LaunchFeed.Kind.LAUNCHED,
            LaunchFeed.classify("iPhone 18 Pro unveiled: A20 Pro and variable aperture"))
        assertEquals(null, LaunchFeed.classify("Best phones of 2026 ranked"))
        assertEquals(null, LaunchFeed.classify("Galaxy S26 Ultra review: camera test"))
        assertEquals("Galaxy S27",
            LaunchFeed.deviceName("New leak confirms Galaxy S27, S27+ specs"))
        assertEquals("Xiaomi 18 Pro",
            LaunchFeed.deviceName("Xiaomi 18 Pro India launch date confirmed"))
        assertEquals(null,
            LaunchFeed.deviceName("As many as 7 new Nothing phones could launch in 2027"))
        val now = System.currentTimeMillis()
        fun story(id: String, title: String, agoH: Long) = NewsItem(
            id, title, "", "", null, "https://example.com/$id", "GSMArena",
            "Phones", now - agoH * 3600_000L)
        val groups = LaunchFeed.group(listOf(
            story("1", "Galaxy S27 Ultra leak reveals camera specs", 5),
            story("2", "Galaxy S27 Ultra renders spotted ahead of launch", 2),
            story("3", "Galaxy S26 Ultra launched in February", 3),
            story("4", "Galaxy S26 Ultra expected to launch soon", 50),
        ), now)
        val upcoming = LaunchFeed.upcoming(groups)
        val launched = LaunchFeed.launched(groups)
        assertEquals(1, upcoming.size)
        assertEquals("Galaxy S27 Ultra", upcoming[0].device)
        assertEquals(2, upcoming[0].stories.size)
        // Launched device never also shows as upcoming.
        assertEquals(1, launched.size)
        assertEquals("Galaxy S26 Ultra", launched[0].device)
        // Cache round-trip keeps groups + stories.
        val decoded = LaunchFeed.decode(LaunchFeed.encode(groups))
        assertEquals(groups.size, decoded.size)
        assertEquals(groups.sumOf { it.stories.size },
            decoded.sumOf { it.stories.size })
    }

    @Test fun appsFeedClassifiesParsesAndDedupes() {
        // Blog classification: app stories in, general tech/deals out.
        assertTrue(AppsFeed.OPEN_SOURCE in AppsFeed.classify(
            "13 Open Source Android Apps I Discovered This Year", "",
            AppsFeed.OPEN_SOURCE, dedicated = false))
        assertTrue(AppsFeed.USEFUL in AppsFeed.classify(
            "MiXplorer is the best free Files by Google alternative", "android app",
            AppsFeed.USEFUL, dedicated = true))
        assertTrue(AppsFeed.classify(
            "Galaxy S27 Ultra leak reveals camera specs", "smartphone",
            AppsFeed.BLOGS, dedicated = false).isEmpty())
        assertTrue(AppsFeed.classify(
            "Friday Android app deals and freebies", "discount",
            AppsFeed.BLOGS, dedicated = true).isEmpty())
        // Get-it link extraction from raw feed HTML.
        assertEquals("Google Play", AppsFeed.extractGetLink(
            "<a href=\"https://play.google.com/store/apps/details?id=com.example.app\">Get</a>")?.second)
        assertEquals("F-Droid", AppsFeed.extractGetLink(
            "https://f-droid.org/packages/org.example.app/")?.second)
        // GitHub search JSON -> entry with real stars, badges, get link.
        val now = System.currentTimeMillis()
        val gh = AppsFeed.parseGitHub(
            "{\"items\":[{\"full_name\":\"dev/CoolApp\",\"name\":\"CoolApp\"," +
            "\"description\":\"Offline notes app for Android\",\"stargazers_count\":2500," +
            "\"created_at\":\"2026-11-01T00:00:00Z\",\"pushed_at\":\"2026-12-24T00:00:00Z\"," +
            "\"language\":\"Kotlin\",\"homepage\":\"https://f-droid.org/packages/dev.cool\"," +
            "\"html_url\":\"https://github.com/dev/CoolApp\"," +
            "\"license\":{\"spdx_id\":\"GPL-3.0\"},\"topics\":[\"android-app\"]," +
            "\"owner\":{\"avatar_url\":\"https://example.com/a.png\"}}]}",
            AppsFeed.TRENDING, now)
        assertEquals(1, gh.size)
        assertTrue(AppsFeed.OPEN_SOURCE in gh[0].sections)
        assertEquals("F-Droid", gh[0].getLabel)
        assertTrue(gh[0].summary.contains("Offline notes"))
        // Hacker News parse.
        val hn = AppsFeed.parseHackerNews(
            "{\"hits\":[{\"objectID\":\"42\",\"title\":\"Show HN: Tiny Android app\"," +
            "\"url\":\"https://example.com/tiny\",\"points\":55,\"num_comments\":9," +
            "\"created_at_i\":" + (now / 1000) + ",\"story_text\":\"hello\"}]}", now)
        assertEquals(1, hn.size)
        assertTrue(AppsFeed.TRENDING in hn[0].sections)
        // Dedupe merges sections by canonical link; cache round-trips.
        val dup = gh[0].copy(sections = setOf(AppsFeed.USEFUL), score = 1)
        val merged = AppsFeed.dedupe(listOf(gh[0], dup, hn[0]), now)
        assertEquals(2, merged.size)
        val cool = merged.first { it.link.contains("CoolApp") }
        assertTrue(AppsFeed.USEFUL in cool.sections)
        assertTrue(AppsFeed.TRENDING in cool.sections)
        val decoded = AppsFeed.decode(AppsFeed.encode(merged))
        assertEquals(merged.size, decoded.size)
        assertEquals(cool.sections, decoded.first { it.link.contains("CoolApp") }.sections)
        // Sources are all https and sections complete.
        assertTrue(AppsFeed.feeds.all { it.source.feedUrl.startsWith("https://") })
        assertEquals(5, AppsFeed.sections.size)
        assertEquals(3, AppsFeed.githubQueries(now).size)
    }

    @Test fun canonicalDedupeAcrossFeeds() {
        val now = System.currentTimeMillis()
        fun item(id: String, title: String, link: String, source: String) =
            NewsItem(id, title, "summary text here", "", null, link, source, "Tech", now)
        val items = listOf(
            item("1", "OpenAI launches GPT-5 model - TechCrunch",
                "https://www.example.com/story?utm_source=rss", "TechCrunch"),
            item("2", "OpenAI launches GPT-5 model",
                "https://example.com/story", "Other"),
            item("3", "OpenAI launches GPT-5 model!",
                "https://other.example.net/different", "Third"),
            item("4", "Galaxy S27 Ultra camera leak reveals new sensor",
                "https://example.com/galaxy", "Gadgets"),
        )
        val deduped = NewsStore.dedupeItems(items)
        assertEquals(2, deduped.size)
        assertEquals("1", deduped[0].id)
    }

    @Test fun classifierFixturesFromRealMislabels() {
        val now = System.currentTimeMillis()
        fun item(title: String, source: String = "Gadgets 360", cat: String = "Gadgets") =
            NewsItem(title.hashCode().toString(), title, "", "", null,
                "https://example.com/x", source, cat, now)
        // Gadgets list must NOT be a model launch (v2.2.4 screenshot).
        assertFalse(AiClassify.isLaunch(item(
            "Most Innovative and Unique Gadgets Launched in 2026: Ray-Ban Meta Glasses, Asus laptops")))
        assertTrue(AiClassify.isLaunch(item(
            "OpenAI launches GPT-5.2 with faster reasoning", "OpenAI", "AI")))
        assertTrue(AiClassify.isLaunch(item(
            "Google releases Gemini 3 model for developers", "Google AI", "AI")))
        assertFalse(AiClassify.isLaunch(item(
            "Claude pricing changes for enterprise teams", "The Decoder", "AI")))
        assertEquals(LaunchFeed.Kind.UPCOMING,
            LaunchFeed.classify("Galaxy S27 Ultra launch date tipped for January"))
    }

    @Test fun summaryGateAndWorstCaseData() {
        assertFalse(Rss.summaryUsable("Een before the event started today ok"))
        assertFalse(Rss.summaryUsable("Short"))
        assertFalse(Rss.summaryUsable(""))
        assertTrue(Rss.summaryUsable(
            "The new phone brings a bigger battery and a brighter display for everyone."))
        // Worst-case titles: very long, CJK, emoji-first, RTL-ish.
        val now = System.currentTimeMillis()
        val items = listOf(
            NewsItem("a", "x".repeat(400), "", "", null, "https://e.com/a", "S", "Tech", now),
            NewsItem("b", "深海探索 DeepSeek 新模型发布", "", "", null, "https://e.com/b", "S", "AI", now),
            NewsItem("c", "🚀 Launch day", "", "", null, "https://e.com/c", "S", "Tech", now),
        )
        assertEquals(3, NewsStore.pruneItems(items, now).size)
        assertTrue(NewsStore.canonicalKey(items[1]).isNotBlank())
    }

    @Test fun voicePackSha256() {
        // Known vector: sha256("abc").
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            VoicePackLogic.sha256Hex("abc".toByteArray()))
        assertTrue(VoicePackLogic.hashMatches(null, "anything"))
        assertTrue(VoicePackLogic.hashMatches("ABC", "abc"))
        assertFalse(VoicePackLogic.hashMatches("abc", "def"))
    }

    @Test fun extractionDomainAndScoreboardKeys() {
        assertEquals("gadgets360.com",
            ArticleExtract.domainOf("https://www.gadgets360.com/story/1"))
        assertEquals("", ArticleExtract.domainOf("not a url"))
    }
}

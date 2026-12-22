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
            Icons.Bell, Icons.Calc, Icons.Spark)
        assertEquals(16, all.size)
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
}

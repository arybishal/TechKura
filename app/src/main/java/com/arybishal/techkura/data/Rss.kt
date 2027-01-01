package com.arybishal.techkura.data

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** RSS 2.0 + Atom parser (pure Kotlin, unit-testable). */
object Rss {
    fun parse(xml: String, source: NewsSource): List<NewsItem> {
        val items = Regex("<item[ >](.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.groupValues[1] }.toList()
        val blocks = if (items.isNotEmpty()) items
            else Regex("<entry[ >](.*?)</entry>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.groupValues[1] }.toList()
        val out = mutableListOf<NewsItem>()
        for (block in blocks) {
            val title = cleanText(tag(block, "title")) ?: continue
            if (title.isBlank()) continue
            val link = cleanText(tag(block, "link"))?.trim()?.takeIf { it.startsWith("http") }
                ?: Regex("<link[^>]*href=\"([^\"]+)\"").find(block)?.groupValues?.get(1)
                ?: continue
            val descRaw = tag(block, "description") ?: tag(block, "summary") ?: ""
            val contentRaw = tag(block, "content:encoded") ?: tag(block, "content") ?: ""
            val summary = cleanSummary(htmlToText(descRaw)).take(600)
            val body = htmlToText(contentRaw)
            val cats = Regex("<category[^>]*>(.*?)</category>", RegexOption.DOT_MATCHES_ALL)
                .findAll(block).map { cleanText(it.groupValues[1]) ?: "" }.filter { it.isNotBlank() }.toList() +
                Regex("<category[^>]*term=\"([^\"]+)\"").findAll(block).map { it.groupValues[1] }.toList()
            val image = extractImage(block, descRaw, contentRaw)
            val pub = parseDate(
                cleanText(tag(block, "pubDate")) ?: cleanText(tag(block, "published"))
                    ?: cleanText(tag(block, "updated")) ?: cleanText(tag(block, "dc:date"))
            )
            out.add(NewsItem(
                id = source.id + ":" + link.hashCode().toString(),
                title = title.trim(), summary = summary,
                body = if (body.length > summary.length) body else "",
                imageUrl = image, link = link, sourceName = source.name,
                category = categorize(cats, title, source.category), publishedAt = pub,
            ))
        }
        return out
    }

    fun categorize(cats: List<String>, title: String, fallback: String): String {
        val hay = (cats.joinToString(" ") + " " + title).lowercase()
        return when {
            listOf("artificial intelligence", " ai ", "chatgpt", "gemini", "openai", "llm").any { it in " $hay " } -> "AI"
            listOf("review", "hands-on", "hands on", "tested").any { it in hay } -> "Reviews"
            listOf("iphone", "galaxy", "pixel", "oneplus", "xiaomi", "phone", "smartphone").any { it in hay } -> "Phones"
            listOf("android").any { it in hay } -> "Android"
            listOf("laptop", "watch", "earbuds", "tablet", "gadget", "camera").any { it in hay } -> "Gadgets"
            else -> fallback
        }
    }

    private fun tag(block: String, name: String): String? =
        Regex("<$name(?:\\s[^>]*)?>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)

    private fun extractImage(block: String, desc: String, content: String): String? {
        Regex("<media:(?:thumbnail|content)[^>]*url=\"([^\"]+)\"").find(block)?.let { return decodeEntities(it.groupValues[1]) }
        Regex("<enclosure[^>]*url=\"([^\"]+)\"[^>]*type=\"image").find(block)?.let { return decodeEntities(it.groupValues[1]) }
        Regex("<enclosure[^>]*type=\"image[^\"]*\"[^>]*url=\"([^\"]+)\"").find(block)?.let { return decodeEntities(it.groupValues[1]) }
        for (html in listOf(desc, content)) {
            Regex("<img[^>]*src=\"([^\"]+)\"").find(decodeEntities(html))?.let {
                val u = decodeEntities(it.groupValues[1])
                if (u.startsWith("http") && !u.contains("emoji") && !u.contains("gravatar") && !u.contains("1x1")) return u
            }
        }
        return null
    }

    /** Re-clean cached summaries on display: broken drop-cap fragments
     *  ("vEen"/"Een before") and awkward trailing ellipses. */
    /** Summary quality gate: fragments / mid-word starts / too-short
     *  summaries are hidden instead of shown broken ("Een before…"). */
    fun summaryUsable(s: String): Boolean {
        val t = s.trim()
        if (t.length < 30) return false
        val words = t.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size < 5) return false
        val first = words.first()
        // Mid-word fragment: short lowercase start then normal casing,
        // or a lone lowercase stub like "een"/"ing".
        if (first.lowercase() in setOf("een", "veen", "ing", "tion", "ally", "ment")) return false
        if (first.length <= 3 && first.all { it.isLowerCase() } &&
            words.getOrNull(1)?.firstOrNull()?.isUpperCase() == true) return false
        return true
    }

    fun cleanSummary(s: String): String {
        var out = s.trim()
        out = out.replace(Regex("^(?:vEen|Een)(?=\\s)"), "Even")
        out = out.replace(Regex("^[a-z](?=[A-Z])"), "")
        if (out.firstOrNull()?.isLowerCase() == true) {
            out = out.replaceFirstChar { it.uppercase() }
        }
        return tidySummary(out)
    }

    /** Strip source-side truncation marks; UI ellipsis handles overflow. */
    fun tidySummary(s: String): String {
        var out = s.trim()
        out = out.replace(Regex("(?:\\s*(?:…|\\.\\.\\.|\\[\\.\\.\\.\\]))+\\s*$"), "")
        out = out.trimEnd(' ', ',', ';', ':', '-', '–', '—')
        return out
    }

    fun cleanText(raw: String?): String? {
        if (raw == null) return null
        var s = raw.trim()
        s = s.replace(Regex("^<!\\[CDATA\\["), "").replace(Regex("\\]\\]>$"), "")
        s = s.replace(Regex("<[^>]+>"), " ")
        return decodeEntities(s).replace(Regex("\\s+"), " ").trim()
    }

    fun htmlToText(html: String): String {
        var s = html.replace(Regex("^<!\\[CDATA\\["), "").replace(Regex("\\]\\]>$"), "")
        s = s.replace(Regex("(?is)<(script|style|noscript)[^>]*>.*?</\\1>"), " ")
        s = s.replace(Regex("(?i)</p>|<br\\s*/?>|</div>|</li>|</h[1-6]>"), "\n\n")
        // Inline tags (drop-cap spans, b/i/a) join without a space so
        // "<span>E</span>ven" stays "Even", never a broken fragment.
        s = s.replace(Regex("(?i)</?(span|b|strong|i|em|a|small|sup|sub)[^>]*>"), "")
        s = s.replace(Regex("<[^>]+>"), " ")
        s = decodeEntities(s)
        s = s.replace(Regex("[ \\t\\u00A0]+"), " ").replace(Regex("\\n{3,}"), "\n\n")
        return s.lines().joinToString("\n") { it.trim() }.trim()
    }

    fun decodeEntities(s: String): String {
        var out = s.replace("&nbsp;", " ").replace("&thinsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'").replace("&#039;", "'").replace("&rsquo;", "’")
            .replace("&lsquo;", "‘").replace("&rdquo;", "”").replace("&ldquo;", "“")
            .replace("&hellip;", "…").replace("&mdash;", "—").replace("&ndash;", "–")
        out = Regex("&#(\\d+);").replace(out) { m ->
            val c = m.groupValues[1].toIntOrNull()
            if (c != null && c in 32..0x10FFFF) String(Character.toChars(c)) else ""
        }
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { m ->
            val c = m.groupValues[1].toIntOrNull(16)
            if (c != null && c in 32..0x10FFFF) String(Character.toChars(c)) else ""
        }
        return out
    }

    private val DATE_FORMATS = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd MMM yyyy HH:mm Z", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ssZ",
        "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd HH:mm:ss",
    )

    fun parseDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0
        val s = raw.trim().replace(Regex("\\s+"), " ")
        for (pattern in DATE_FORMATS) {
            try {
                val f = SimpleDateFormat(pattern, Locale.ENGLISH)
                if (pattern.endsWith("'Z'")) f.timeZone = TimeZone.getTimeZone("UTC")
                f.parse(s)?.let { return it.time }
            } catch (_: Exception) { }
        }
        return 0
    }
}

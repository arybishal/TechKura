package com.arybishal.techkura.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

object Net {
    /** Body + failure kind, so callers can show blocked/timeout honestly. */
    data class Result(val body: String?, val code: Int, val error: String?)

    const val UA = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    fun get(
        url: String, timeoutMs: Int = 15000,
        headers: Map<String, String> = emptyMap(),
    ): String? {
        // One retry: article pages occasionally drop the first request.
        return getOnce(url, timeoutMs, headers).body
            ?: getOnce(url, timeoutMs, headers).body
    }

    /** Single attempt (no hidden retry) with HTTP code / error kind. */
    fun getDetailed(
        url: String, timeoutMs: Int = 15000,
        headers: Map<String, String> = emptyMap(),
    ): Result = getOnce(url, timeoutMs, headers)

    private fun getOnce(
        url: String, timeoutMs: Int,
        headers: Map<String, String>,
    ): Result {
        var current = url
        repeat(6) {
            try {
                val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    connectTimeout = timeoutMs; readTimeout = timeoutMs
                    setRequestProperty("User-Agent", UA)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/rss+xml,application/xml;q=0.9,*/*;q=0.8")
                    headers.forEach { (k, v) -> setRequestProperty(k, v) }
                    setRequestProperty("Accept-Encoding", "gzip")
                    setRequestProperty("Accept-Language", "en-AE,en;q=0.9")
                    // Manual redirects: HttpURLConnection will not follow
                    // http->https hops, which many article links still use.
                    instanceFollowRedirects = false
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (loc.isNullOrBlank()) return Result(null, code, "redirect without location")
                    current = URL(URL(current), loc).toString()
                    return@repeat
                }
                if (code !in 200..299) { conn.disconnect(); return Result(null, code, "HTTP $code") }
                val stream = if (conn.contentEncoding?.contains("gzip", true) == true)
                    GZIPInputStream(conn.inputStream) else conn.inputStream
                val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
                    .use { it.readText() }
                conn.disconnect()
                val body = text.takeIf { it.isNotBlank() }
                return Result(body, code, if (body == null) "empty response" else null)
            } catch (e: java.net.SocketTimeoutException) {
                return Result(null, 0, "timeout")
            } catch (e: Exception) {
                return Result(null, 0, e.javaClass.simpleName)
            }
        }
        return Result(null, 0, "too many redirects")
    }

    /** Download raw bytes (images) with a hard size cap; null on any failure. */
    fun getBytes(url: String, maxBytes: Long, timeoutMs: Int = 15000): ByteArray? {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs; readTimeout = timeoutMs
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "image/*,*/*;q=0.8")
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) { conn.disconnect(); return null }
            if (conn.contentLengthLong > maxBytes) { conn.disconnect(); return null }
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) { conn.disconnect(); return null }
                }
            }
            conn.disconnect()
            out.toByteArray().takeIf { it.isNotEmpty() }
        } catch (_: Exception) { null }
    }
}

/** Readability-style extraction of the FULL article from its page:
 *  JSON-LD articleBody, else the densest article/main/content region,
 *  keeping paragraphs, headings ("## "), list items, quotes and
 *  inline images ("[img]url") in order. Nav/ads/related stripped. */
object ArticleExtract {
    data class Result(val paragraphs: List<String>, val imageUrl: String?) {
        val charCount: Int get() = paragraphs.sumOf { it.length }
    }

    /** Below this a body is a summary, not the full article. */
    const val FULL_MIN_CHARS = 1200
    fun isFull(charCount: Int): Boolean = charCount >= FULL_MIN_CHARS

    /** Host for the per-source extraction scoreboard. */
    fun domainOf(link: String): String = try {
        java.net.URL(link).host.removePrefix("www.").lowercase()
    } catch (_: Exception) { "" }

    fun extract(htmlRaw: String): Result {
        val html = if (htmlRaw.length > 1_500_000) htmlRaw.take(1_500_000) else htmlRaw
        val ogImage = Regex("<meta[^>]*property=\"og:image\"[^>]*content=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
            ?: Regex("<meta[^>]*content=\"([^\"]+)\"[^>]*property=\"og:image\"").find(html)?.groupValues?.get(1)
        // Every route runs; longest coherent prose wins (v2.2.3:
        // description-only is a defect, never accept short early).
        // Each route isolated: a regex StackOverflow on one route
        // (seen live on 9to5Google) must never kill the article.
        val candidates = listOf(
            runCatching { jsonLdBody(html) }.getOrDefault(emptyList()),
            runCatching { domBlocks(html) }.getOrDefault(emptyList()),
            runCatching { divTextBlocks(html) }.getOrDefault(emptyList()),
            runCatching { nextDataBlocks(html) }.getOrDefault(emptyList()),
        ).filter { it.isNotEmpty() }
        val paras = candidates.maxByOrNull { c ->
            c.sumOf { it.length } + c.count { it.startsWith("[img]") } * 40
        } ?: emptyList()
        val img = ogImage?.let { Rss.decodeEntities(it) }?.takeIf { it.startsWith("http") }
            ?: paras.firstOrNull { it.startsWith("[img]") }?.removePrefix("[img]")
        return Result(paras.take(240), img)
    }

    private fun jsonLdBody(html: String): List<String> {
        val m = Regex("\"articleBody\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
            .findAll(html).maxByOrNull { it.groupValues[1].length } ?: return emptyList()
        val raw = m.groupValues[1]
            .replace("\\n", "\n").replace("\\r", " ").replace("\\t", " ")
            .replace("\\\"", "\"").replace("\\\\", "\\")
        val text = Rss.htmlToText(raw)
        return text.split(Regex("\n{2,}")).map { it.replace("\n", " ").trim() }
            .filter { it.length >= 25 && !junk(it) }.distinct()
    }

    private fun domBlocks(html: String): List<String> {
        var s = html
        s = s.replace(Regex("(?is)<(script|style|noscript|nav|header|footer|aside|form|iframe|svg|button|select)[^>]*>.*?</\\1>"), " ")
        // Drop obvious non-article containers by class/id keyword.
        s = s.replace(Regex("(?is)<(div|section|ul)[^>]*(?:class|id)=\"[^\"]*(?:related|recommend|newsletter|subscribe|share|social|comment|promo|advert|sidebar|cookie|paywall|signup|most-popular|trending)[^\"]*\"[^>]*>.*?</\\1>"), " ")
        val region = bestRegion(s)
        val out = mutableListOf<String>()
        val blockRe = Regex(
            "(?is)<(p|h2|h3|li|blockquote)[^>]*>(.*?)</\\1>" +
                "|<img[^>]*(?:src|data-src)=\"(https?://[^\"]+)\"[^>]*>")
        for (m in blockRe.findAll(region)) {
            val imgUrl = m.groupValues[3]
            if (imgUrl.isNotBlank()) {
                val u = Rss.decodeEntities(imgUrl)
                if (u.startsWith("http") && !u.contains("emoji") &&
                    !u.contains("gravatar") && !u.contains("1x1") &&
                    !u.contains("logo") && out.count { it.startsWith("[img]") } < 12 &&
                    "[img]$u" !in out) out += "[img]$u"
                continue
            }
            val tag = m.groupValues[1].lowercase()
            val text = Rss.htmlToText(m.groupValues[2]).replace("\n", " ")
                .replace(Regex("\\s+"), " ").trim()
            val min = if (tag == "h2" || tag == "h3") 4 else 25
            if (text.length < min || junk(text) || text in out) continue
            out += if (tag == "h2" || tag == "h3") "## $text"
                else if (tag == "li") "• $text" else text
        }
        // Trim leading/trailing images with no text around them.
        while (out.firstOrNull()?.startsWith("[img]") == true) out.removeAt(0)
        while (out.lastOrNull()?.startsWith("[img]") == true) out.removeAt(out.lastIndex)
        return out
    }

    /** Densest candidate region: every <article>/<main>/articleBody/
     *  content-class block scored by paragraph text, else whole page.
     *  (Old code took the FIRST </article>, truncating nested markup.) */
    private fun bestRegion(s: String): String {
        val candidates = mutableListOf<String>()
        Regex("(?is)<article[^>]*>(.*)</article>").find(s)?.let { candidates += it.groupValues[1] }
        Regex("(?is)<main[^>]*>(.*)</main>").find(s)?.let { candidates += it.groupValues[1] }
        Regex("(?is)itemprop=\"articleBody\"[^>]*>(.*?)</(?:div|section)>")
            .find(s)?.let { candidates += it.groupValues[1] }
        Regex("(?is)<div[^>]*(?:class|id)=\"[^\"]*(?:article-body|article__body|article__content|story-body|story-content|entry-content|post-content|post-body|article-content|content-body|caas-body|article-text|td-post-content|s-content|articleBody|main-content|page-content)[^\"]*\"[^>]*>(.*)</div>")
            .find(s)?.let { candidates += it.groupValues[1] }
        fun score(region: String) = Regex("(?is)<p[^>]*>(.*?)</p>").findAll(region)
            .sumOf { Rss.htmlToText(it.groupValues[1]).length }
        val best = candidates.maxByOrNull { score(it) }
        return if (best != null && score(best) > 400) best else s
    }

    /** Fetch the full article, trying the AMP version when the normal
     *  page extracts short (paywalls/JS shells). Blocking; IO thread. */
    fun fetchFull(link: String, maxUrls: Int = 8, timeoutMs: Int = 20000): Result? {
        var best: Result? = null
        val urls = mutableListOf(link)
        var i = 0
        while (i < urls.size && i < maxUrls) {
            val url = urls[i++]
            val html = Net.get(url, timeoutMs) ?: continue
            val res = try { extract(html) } catch (_: Throwable) { null } ?: continue
            if (best == null || res.charCount > best!!.charCount) best = res
            if (isFull(res.charCount)) return res
            if (url == link) {
                Regex("<link[^>]*rel=\"amphtml\"[^>]*href=\"([^\"]+)\"")
                    .find(html)?.groupValues?.get(1)?.let {
                        urls += Rss.decodeEntities(it) }
                val base = link.substringBefore("?").trimEnd('/')
                urls += "$base/amp"
                urls += "$base?output=1"
                urls += "$base?amp=1"
                urls += if ("?" in link) "$link&output=1" else "$link?output=1"
                urls += "$base/amp/"
                urls += "$base?outputType=amp"
            }
        }
        return best
    }

    /** __NEXT_DATA__ / __NUXT__ embedded JSON prose. */
    private fun nextDataBlocks(html: String): List<String> {
        val out = mutableListOf<String>()
        for (id in listOf("__NEXT_DATA__", "__NUXT_DATA__", "__INITIAL_STATE__")) {
            val m = Regex("(?is)<script[^>]*id=\"$id\"[^>]*>(.*?)</script>")
                .find(html) ?: continue
            out += jsonTextBlocks(m.groupValues[1])
        }
        return out.distinct()
    }

    /** Long text blocks inside plain divs (no <p> markup). */
    private fun divTextBlocks(html: String): List<String> {
        var s = html.replace(
            Regex("(?is)<(script|style|noscript|nav|header|footer|aside|form|iframe|svg)[^>]*>.*?</\\1>"), " ")
        val out = mutableListOf<String>()
        for (m in Regex("(?is)<div[^>]*>([^<]{80,})</div>").findAll(s)) {
            val t = Rss.htmlToText(m.groupValues[1]).replace(Regex("\\s+"), " ").trim()
            if (t.length >= 80 && !junk(t) && out.none { it.contains(t) || t.contains(it) }) out += t
        }
        return out.take(120)
    }

    /** Long prose strings embedded in page JSON (__NEXT_DATA__ etc.). */
    private fun jsonTextBlocks(html: String): List<String> {
        val out = mutableListOf<String>()
        val re = Regex("\"((?:[^\"\\\\]|\\\\.){120,4000})\"")
        for (m in re.findAll(html)) {
            var t = m.groupValues[1]
                .replace("\\n", "\n").replace("\\\"", "\"")
                .replace("\\\\/", "/").replace("\\\\", "\\")
            t = Rss.htmlToText(t).replace(Regex("[ \\t]+"), " ").trim()
            val words = t.split(" ").size
            if (words < 25 || junk(t)) continue
            if (t.count { it == ' ' } < t.length / 12) continue // code/ids
            for (para in t.split(Regex("\n{2,}"))) {
                val pp = para.replace("\n", " ").trim()
                if (pp.length >= 60 && out.none { it.contains(pp) || pp.contains(it) }) out += pp
            }
            if (out.sumOf { it.length } > 30000) break
        }
        return out.take(160)
    }

    private fun junk(t: String): Boolean {
        val l = t.lowercase()
        return listOf("cookie", "subscribe", "sign up", "newsletter", "advertisement",
            "all rights reserved", "privacy policy", "follow us", "share this",
            "read more:", "also read", "related:", "terms of use").any { it in l } &&
            t.length < 220
    }
}

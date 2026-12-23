package com.arybishal.techkura.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

object Net {
    const val UA = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36 TechKura/1.0"

    fun get(
        url: String, timeoutMs: Int = 15000,
        headers: Map<String, String> = emptyMap(),
    ): String? {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs; readTimeout = timeoutMs
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/rss+xml,application/xml;q=0.9,*/*;q=0.8")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                setRequestProperty("Accept-Encoding", "gzip")
                setRequestProperty("Accept-Language", "en-AE,en;q=0.9")
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) { conn.disconnect(); return null }
            val stream = if (conn.contentEncoding?.contains("gzip", true) == true)
                GZIPInputStream(conn.inputStream) else conn.inputStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()
            text.takeIf { it.isNotBlank() }
        } catch (_: Exception) { null }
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

/** Extract readable article paragraphs + hero image from an article page. */
object ArticleExtract {
    data class Result(val paragraphs: List<String>, val imageUrl: String?)

    fun extract(html: String): Result {
        var s = html
        val ogImage = Regex("<meta[^>]*property=\"og:image\"[^>]*content=\"([^\"]+)\"").find(s)?.groupValues?.get(1)
            ?: Regex("<meta[^>]*content=\"([^\"]+)\"[^>]*property=\"og:image\"").find(s)?.groupValues?.get(1)
        s = s.replace(Regex("(?is)<(script|style|noscript|nav|header|footer|aside|form|iframe)[^>]*>.*?</\\1>"), " ")
        // Prefer <article> region when present
        val article = Regex("(?is)<article[^>]*>(.*?)</article>").find(s)?.groupValues?.get(1)
        val region = if (!article.isNullOrBlank() && article.length > 800) article else s
        val paras = Regex("(?is)<p[^>]*>(.*?)</p>").findAll(region)
            .map { Rss.htmlToText(it.groupValues[1]).replace("\n", " ").trim() }
            .filter { it.length >= 60 }
            .filterNot { junk(it) }
            .distinct()
            .take(40)
            .toList()
        val img = ogImage?.let { Rss.decodeEntities(it) }?.takeIf { it.startsWith("http") }
            ?: Regex("<img[^>]*src=\"(https?://[^\"]+)\"").find(region)?.groupValues?.get(1)
        return Result(paras, img)
    }

    private fun junk(t: String): Boolean {
        val l = t.lowercase()
        return listOf("cookie", "subscribe", "sign up", "newsletter", "advertisement",
            "all rights reserved", "privacy policy", "follow us", "share this").any { it in l } && t.length < 220
    }
}

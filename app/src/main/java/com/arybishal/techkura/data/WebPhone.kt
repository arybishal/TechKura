package com.arybishal.techkura.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Live web phone lookup: search finds a GSMArena spec page, the page is
 * fetched and parsed into a Phone. GSMArena's own search is bot-checked,
 * so discovery goes through DuckDuckGo Lite results (verified 2026-12-22);
 * spec pages themselves fetch fine. Nothing is invented: missing fields
 * stay blank / 0 and the UI shows them as unavailable.
 */
object WebPhone {

    fun searchUrl(query: String): String =
        "https://lite.duckduckgo.com/lite/?q=" +
            URLEncoder.encode("gsmarena $query specifications", "UTF-8")

    /** Extract GSMArena spec-page URLs from search-result HTML. */
    fun specUrlsFromSearch(html: String): List<String> {
        val decoded = html.replace("%2F", "/").replace("%2f", "/")
            .replace("%2D", "-").replace("%2d", "-")
            .replace("&amp;", "&")
        return Regex("""gsmarena\.com/([a-z0-9_]+-\d+)\.php""")
            .findAll(decoded)
            .map { it.groupValues[1] }
            .filterNot { it.contains("review") || it.contains("price") || it.contains("pictures") }
            .distinct()
            .map { "https://www.gsmarena.com/$it.php" }
            .toList()
    }

    /** Parse a GSMArena spec page into a Phone, or null if it is not one. */
    fun parseSpecPage(html: String, url: String): Phone? {
        val name = Regex("""<h1[^>]*>(.*?)</h1>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1)?.let { Rss.cleanText(it) }
            ?.takeIf { it.isNotBlank() } ?: return null
        val specs = LinkedHashMap<String, MutableList<String>>()
        Regex("""<td class="ttl"[^>]*>(.*?)</td>\s*<td class="nfo"[^>]*>(.*?)</td>""",
            RegexOption.DOT_MATCHES_ALL).findAll(html).forEach { m ->
            val key = (Rss.cleanText(m.groupValues[1]) ?: "").replace(" ", " ").trim()
            val value = Rss.htmlToText(m.groupValues[2]).replace("\n", " ")
                .replace(Regex("\\s+"), " ").trim()
            // Keep unlabelled rows too (IP rating hides there on GSMArena).
            if (value.isNotBlank())
                specs.getOrPut(key.lowercase()) { mutableListOf() }.add(value)
        }
        if (specs.size < 5) return null
        fun spec(vararg keys: String): String =
            keys.firstNotNullOfOrNull { specs[it]?.firstOrNull() } ?: ""
        fun specAll(key: String): String = specs[key]?.joinToString(" · ") ?: ""

        val announced = spec("announced")
        val year = Regex("""(20\d{2})""").find(announced)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val status = spec("status")
        val upcoming = status.contains("Coming soon", true) ||
            status.contains("Rumored", true) || status.contains("Announced", true) &&
            !status.contains("Released", true)
        val displayType = spec("type")
        val displaySize = spec("size")
        val resolution = spec("resolution")
        val display = listOf(displaySize.substringBefore("(").trim(), displayType)
            .filter { it.isNotBlank() }.joinToString(" · ")
            .ifBlank { resolution }
        val internal = spec("internal")
        val ram = Regex("""(\d+)\s*GB RAM""").find(internal)?.groupValues?.get(1)
            ?.let { "$it GB" } ?: ""
        val storage = Regex("""(\d+)\s*GB""").find(internal)?.groupValues?.get(1)
            ?.let { "$it GB" } ?: internal
        val mainCam = listOf("quad", "triple", "dual", "single")
            .firstNotNullOfOrNull { specs[it]?.firstOrNull() } ?: ""
        val camParts = mainCam.split(Regex("""\s+(?=\d+(?:\.\d+)? MP)"""))
            .map { it.trim().trim(',') }.filter { it.contains("MP") }
        val batteryType = specAll("type").let { if (it.contains("mAh")) it else spec("battery") }
        val batteryMah = Regex("""(\d{3,5})\s*mAh""").find(
            specs.values.flatten().joinToString(" ")
        )?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val weight = Regex("""(\d{2,3})\s*g\b""").find(spec("weight"))
            ?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val priceText = spec("price")
        val priceUsd = Regex("""\$\s*([\d,]+(?:\.\d+)?)""").find(priceText)
            ?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0
        val image = Regex("""https://fdn2\.gsmarena\.com/vv/bigpic/[^"'\s<>]+""")
            .find(html)?.value
        val slug = url.substringAfterLast("/").removeSuffix(".php")
        val extra = mutableMapOf<String, String>()
        fun put(key: String, value: String) { if (value.isNotBlank()) extra[key] = value }
        put("announced", announced); put("status", status)
        put("dimensions", spec("dimensions")); put("build", spec("build"))
        put("sim", spec("sim")); put("colors", spec("colors"))
        put("displayResolution", resolution); put("protection", spec("protection"))
        Regex("""(\d{3,5})\s*nits""").find(displayType)
            ?.let { put("brightness", "${it.groupValues[1]} nits (peak)") }
        Regex("""(\d{2,3})Hz""").find(displayType)
            ?.let { put("refreshRate", "${it.groupValues[1]}Hz") }
        put("cpu", spec("cpu")); put("gpu", spec("gpu")); put("cardSlot", spec("card slot"))
        put("video", specs["video"]?.firstOrNull() ?: "")
        put("selfieVideo", specs["video"]?.getOrNull(1) ?: "")
        put("cameraFeatures", specs["features"]?.firstOrNull() ?: "")
        put("batteryType", batteryType)
        put("network", spec("technology")); put("bands5g", spec("5g bands"))
        put("wifi", spec("wlan")); put("bluetooth", spec("bluetooth"))
        put("nfc", spec("nfc")); put("usb", spec("usb")); put("jack", spec("3.5mm jack"))
        put("speakers", spec("loudspeaker")); put("sensors", spec("sensors"))
        put("positioning", spec("positioning")); put("radio", spec("radio"))
        Regex("""IP\d{2}[^.,)]*""").find(specs.values.flatten().joinToString(" "))
            ?.let { put("ipRating", it.value.trim()) }
        Regex("""up to (\d+) major OS updates""").find(spec("os"))
            ?.let { put("updates", "${it.groupValues[1]} major OS updates") }
        return Phone(
            id = "web:$slug",
            name = name,
            brand = name.substringBefore(" ").trim(),
            year = year,
            display = display.ifBlank { "—" },
            chipset = spec("chipset").ifBlank { "—" },
            ram = ram.ifBlank { "—" },
            storage = storage.ifBlank { "—" },
            cameraMain = camParts.getOrNull(0) ?: mainCam.ifBlank { "—" },
            cameraUltra = camParts.firstOrNull { it.contains("ultrawide", true) } ?: "—",
            cameraTele = camParts.firstOrNull {
                it.contains("telephoto", true) || it.contains("periscope", true)
            } ?: "—",
            selfie = specs["single"]?.lastOrNull()?.takeIf { it != mainCam }
                ?: spec("selfie").ifBlank { "—" },
            batteryMah = batteryMah,
            charging = spec("charging").ifBlank { "—" },
            os = spec("os").ifBlank { "—" },
            weightG = weight,
            // No invented scores for fetched phones: 0 renders as "—".
            score = 0, cameraScore = 0, displayScore = 0, batteryScore = 0, perfScore = 0,
            priceUsd = priceUsd,
            pros = listOf("Specs fetched live from the web (GSMArena)"),
            cons = listOf("No TechKura score yet — compare the raw specs"),
            upcoming = upcoming,
            expected = if (upcoming) status else "",
            imageUrl = image,
            extra = extra,
        )
    }

    /** Search the web for [query] and fetch the best-matching spec page. */
    fun fetch(query: String): Phone? {
        val q = query.trim()
        if (q.length < 2) return null
        val searchHtml = Net.get(searchUrl(q), 20000) ?: return null
        val urls = specUrlsFromSearch(searchHtml)
        if (urls.isEmpty()) return null
        val tokens = q.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length > 1 }
        val ranked = urls.sortedByDescending { url ->
            val slug = url.lowercase()
            tokens.count { it in slug }
        }
        for (url in ranked.take(3)) {
            val html = Net.get(url, 20000) ?: continue
            val phone = parseSpecPage(html, url) ?: continue
            // Guard against landing on a different phone than asked for.
            val nameTokens = phone.name.lowercase()
            if (tokens.isEmpty() || tokens.any { it in nameTokens }) return phone
        }
        return null
    }
}

/** A comparison saved for offline viewing: full spec snapshot of both phones. */
data class SavedComparison(val id: String, val savedAt: Long, val a: Phone, val b: Phone)

object ComparisonStore {
    const val MAX_SAVED = 50

    fun add(list: List<SavedComparison>, item: SavedComparison): List<SavedComparison> =
        (listOf(item) + list.filterNot { it.a.id == item.a.id && it.b.id == item.b.id })
            .sortedByDescending { it.savedAt }
            .take(MAX_SAVED)

    fun encode(list: List<SavedComparison>): String {
        val arr = JSONArray()
        list.take(MAX_SAVED).forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id); put("savedAt", c.savedAt)
                put("a", encodePhone(c.a)); put("b", encodePhone(c.b))
            })
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<SavedComparison> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val a = o.optJSONObject("a")?.let { decodePhone(it) } ?: return@mapNotNull null
                val b = o.optJSONObject("b")?.let { decodePhone(it) } ?: return@mapNotNull null
                SavedComparison(o.optString("id"), o.optLong("savedAt"), a, b)
            }.take(MAX_SAVED)
        } catch (_: Exception) { emptyList() }
    }

    fun encodePhone(p: Phone): JSONObject = JSONObject().apply {
        put("id", p.id); put("name", p.name); put("brand", p.brand); put("year", p.year)
        put("display", p.display); put("chipset", p.chipset); put("ram", p.ram)
        put("storage", p.storage); put("cameraMain", p.cameraMain)
        put("cameraUltra", p.cameraUltra); put("cameraTele", p.cameraTele)
        put("selfie", p.selfie); put("batteryMah", p.batteryMah)
        put("charging", p.charging); put("os", p.os); put("weightG", p.weightG)
        put("score", p.score); put("cameraScore", p.cameraScore)
        put("displayScore", p.displayScore); put("batteryScore", p.batteryScore)
        put("perfScore", p.perfScore); put("priceUsd", p.priceUsd)
        put("pros", JSONArray(p.pros)); put("cons", JSONArray(p.cons))
        put("upcoming", p.upcoming); put("expected", p.expected)
        put("imageUrl", p.imageUrl ?: "")
        put("extra", JSONObject(p.extra))
    }

    fun decodePhone(o: JSONObject): Phone {
        fun strs(key: String): List<String> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
        }
        return Phone(
            id = o.optString("id"), name = o.optString("name"), brand = o.optString("brand"),
            year = o.optInt("year"), display = o.optString("display"),
            chipset = o.optString("chipset"), ram = o.optString("ram"),
            storage = o.optString("storage"), cameraMain = o.optString("cameraMain"),
            cameraUltra = o.optString("cameraUltra"), cameraTele = o.optString("cameraTele"),
            selfie = o.optString("selfie"), batteryMah = o.optInt("batteryMah"),
            charging = o.optString("charging"), os = o.optString("os"),
            weightG = o.optInt("weightG"), score = o.optInt("score"),
            cameraScore = o.optInt("cameraScore"), displayScore = o.optInt("displayScore"),
            batteryScore = o.optInt("batteryScore"), perfScore = o.optInt("perfScore"),
            priceUsd = o.optDouble("priceUsd"), pros = strs("pros"), cons = strs("cons"),
            upcoming = o.optBoolean("upcoming"), expected = o.optString("expected"),
            imageUrl = o.optString("imageUrl").ifBlank { null },
            extra = o.optJSONObject("extra")?.let { e ->
                e.keys().asSequence().associateWith { e.optString(it) }
                    .filterValues { it.isNotBlank() }
            } ?: emptyMap(),
        )
    }

    fun encodePhones(phones: Collection<Phone>): String {
        val arr = JSONArray()
        phones.take(MAX_SAVED).forEach { arr.put(encodePhone(it)) }
        return arr.toString()
    }

    fun decodePhones(raw: String?): List<Phone> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { decodePhone(it) }
            }.filter { it.id.isNotBlank() }
        } catch (_: Exception) { emptyList() }
    }
}

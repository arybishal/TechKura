package com.arybishal.techkura.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** One exact online-shopping offer. Prices come ONLY from noon.com
 *  (UAE) and amazon.ae — never estimated, converted or invented. */
data class StoreOffer(
    val store: String, // "noon" | "Amazon.ae"
    val title: String,
    val priceAed: Double,
    val url: String,
    val checkedAt: Long,
) {
    val priceText: String get() = "AED ${"%,.0f".format(priceAed)}"
}

object StorePrice {
    const val CACHE_TTL_MS = 6L * 3600 * 1000

    fun noonSearchUrl(query: String): String =
        "https://www.noon.com/uae-en/search/?q=" +
            URLEncoder.encode(query, "UTF-8").replace("+", "%20")

    /**
     * noon's public catalog JSON API (the same one noon.com search
     * uses). Geolocates to UAE/AED for UAE networks. Primary noon
     * route since v1.3.0 — the HTML search page is JS/bot-walled.
     */
    fun noonApiUrl(query: String): String =
        "https://www.noon.com/_vs/nc/mp-customer-catalog-api/api/v3/u/search?q=" +
            URLEncoder.encode(query, "UTF-8").replace("+", "%20")

    fun amazonSearchUrl(query: String): String =
        "https://www.amazon.ae/s?k=" +
            URLEncoder.encode(query, "UTF-8").replace("+", "+")

    fun queryFor(phone: Phone): String {
        val storage = storageGb(phone.storage)?.let { " ${it}GB" } ?: ""
        return phone.name + storage
    }

    fun storageGb(text: String): Int? =
        Regex("""(\d+)\s*(?:GB|gb)""").find(text)?.groupValues?.get(1)?.toIntOrNull()

    // ---- Matching: right model + variant, never an accessory ----

    private val accessoryWords = listOf(
        "case", "cover", "charger", "cable", "protector", "screen guard",
        "strap", "band", "holder", "mount", "adapter", "earbuds", "headphone",
        "stylus pen", "replacement", "battery for", "lens guard", "skin",
        "wallet", "pouch", "sleeve", "dock", "stand for",
    )

    private fun tokens(text: String): List<String> =
        text.lowercase().replace(Regex("[^a-z0-9]+"), " ")
            .split(" ").filter { it.isNotBlank() }

    /**
     * Match score of a store listing title against the phone.
     * Negative = reject (accessory / wrong model). Model-number and
     * variant tokens (ultra/pro/max/plus/fe/lite) must agree, and a
     * stated storage size must not contradict the phone's variant.
     */
    fun matchScore(phone: Phone, title: String): Int {
        val t = title.lowercase()
        if (accessoryWords.any { it in t }) return -100
        val phoneTokens = tokens(phone.name)
        val titleTokens = tokens(title).toSet()
        var score = 0
        for (tok in phoneTokens) {
            when {
                tok in titleTokens -> score += if (tok.any { it.isDigit() }) 4 else 2
                tok.any { it.isDigit() } -> return -100 // wrong model number
                tok in listOf("ultra", "pro", "max", "plus", "fe", "lite", "mini", "fold", "flip") ->
                    return -100 // wrong variant
                else -> score -= 1
            }
        }
        // Extra variant words in the listing that the phone does not have.
        for (variant in listOf("ultra", "pro", "max", "plus", "lite", "mini")) {
            if (variant in titleTokens && variant !in phoneTokens) score -= 6
        }
        val wantGb = storageGb(phone.storage)
        val titleGb = storageGb(title)
        if (wantGb != null && titleGb != null) {
            score += if (wantGb == titleGb) 5 else -8
        }
        return score
    }

    /** Best-matching offer per store; null when nothing matches safely. */
    fun bestPerStore(phone: Phone, offers: List<StoreOffer>): List<StoreOffer> =
        offers.groupBy { it.store }.values.mapNotNull { storeOffers ->
            storeOffers
                .map { it to matchScore(phone, it.title) }
                .filter { it.second >= 4 }
                .sortedWith(compareByDescending<Pair<StoreOffer, Int>> { it.second }
                    .thenBy { it.first.priceAed })
                .firstOrNull()?.first
        }.sortedBy { it.priceAed }

    // ---- amazon.ae search HTML parser ----

    fun parseAmazon(html: String, nowMs: Long): List<StoreOffer> {
        val out = mutableListOf<StoreOffer>()
        // Each result block starts with data-asin="XXXXXXXXXX"
        val blocks = Regex("""data-asin="([A-Z0-9]{10})"""")
            .findAll(html).toList()
        for ((index, match) in blocks.withIndex()) {
            val asin = match.groupValues[1]
            val start = match.range.first
            val end = blocks.getOrNull(index + 1)?.range?.first ?: html.length
            val block = html.substring(start, minOf(end, start + 12000))
            val title = Regex("""<h2[^>]*>.*?<span[^>]*>(.*?)</span>""",
                RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)
                ?: Regex("""aria-label="([^"]{10,})"""").find(block)?.groupValues?.get(1)
                ?: continue
            val cleanTitle = Rss.cleanText(title)?.takeIf { it.length >= 8 } ?: continue
            val price = Regex("""a-offscreen">\s*(?:AED|د\.إ)?\s*([\d,]+(?:\.\d{1,2})?)""")
                .find(block)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
                ?: run {
                    val whole = Regex("""a-price-whole">([\d,]+)""")
                        .find(block)?.groupValues?.get(1)?.replace(",", "")
                    val frac = Regex("""a-price-fraction">(\d+)""")
                        .find(block)?.groupValues?.get(1) ?: "0"
                    whole?.let { "$it.$frac".toDoubleOrNull() }
                }
                ?: continue
            if (price < 50 || price > 30000) continue
            out += StoreOffer(
                store = "Amazon.ae", title = cleanTitle, priceAed = price,
                url = "https://www.amazon.ae/dp/$asin", checkedAt = nowMs,
            )
        }
        return out.distinctBy { it.url }
    }

    // ---- noon parser: catalog JSON, __NEXT_DATA__, or product HTML ----

    fun parseNoon(raw: String, nowMs: Long): List<StoreOffer> {
        val jsonText = extractNextData(raw) ?: raw.trim()
        val fromJson = try {
            val root: Any = if (jsonText.startsWith("[")) JSONArray(jsonText)
                else JSONObject(jsonText)
            val offers = mutableListOf<StoreOffer>()
            walkJson(root) { obj -> noonOfferFrom(obj, nowMs)?.let { offers += it } }
            offers
        } catch (_: Exception) { emptyList() }
        if (fromJson.isNotEmpty()) return fromJson.distinctBy { it.url + it.title }
        return parseNoonHtml(raw, nowMs)
    }

    private fun extractNextData(html: String): String? =
        Regex("""<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""",
            RegexOption.DOT_MATCHES_ALL).find(html)?.groupValues?.get(1)?.trim()

    private fun walkJson(node: Any?, visit: (JSONObject) -> Unit) {
        when (node) {
            is JSONObject -> {
                visit(node)
                node.keys().forEach { key -> walkJson(node.opt(key), visit) }
            }
            is JSONArray -> for (i in 0 until node.length()) walkJson(node.opt(i), visit)
        }
    }

    private fun noonOfferFrom(obj: JSONObject, nowMs: Long): StoreOffer? {
        val rawName = listOf("name", "title", "product_name", "productName")
            .firstNotNullOfOrNull { key ->
                obj.optString(key).takeIf { it.length >= 10 }
            } ?: return null
        val brand = obj.optString("brand").trim()
        val name = if (brand.isNotBlank() &&
            !rawName.startsWith(brand, ignoreCase = true)) "$brand $rawName"
            else rawName
        val price = listOf("sale_price", "salePrice", "price", "now_price", "offer_price")
            .firstNotNullOfOrNull { key ->
                when (val v = obj.opt(key)) {
                    is Number -> v.toDouble()
                    is String -> v.replace(Regex("[^0-9.]"), "").toDoubleOrNull()
                    is JSONObject -> listOf("value", "amount", "sale_price", "price")
                        .firstNotNullOfOrNull { inner ->
                            (v.opt(inner) as? Number)?.toDouble()
                        }
                    else -> null
                }?.takeIf { it in 50.0..30000.0 }
            } ?: return null
        val slug = listOf("url", "slug", "canonical_url", "link")
            .firstNotNullOfOrNull { key -> obj.optString(key).takeIf { it.isNotBlank() } }
        val urlSlug = obj.optString("url_slug").ifBlank { obj.optString("urlSlug") }
        val sku = obj.optString("sku").ifBlank { obj.optString("id") }
        val url = when {
            // Catalog API shape: https://www.noon.com/uae-en/{url_slug}/{sku}/p/
            urlSlug.isNotBlank() && sku.isNotBlank() ->
                "https://www.noon.com/uae-en/$urlSlug/$sku/p/"
            slug == null && sku.isBlank() -> return null
            slug != null && slug.startsWith("http") -> slug
            slug != null -> "https://www.noon.com" +
                if (slug.startsWith("/")) slug else "/uae-en/$slug"
            else -> "https://www.noon.com/uae-en/search/?q=" +
                URLEncoder.encode(name, "UTF-8")
        }
        return StoreOffer("noon", name.trim(), price, url, nowMs)
    }

    private fun parseNoonHtml(html: String, nowMs: Long): List<StoreOffer> {
        val out = mutableListOf<StoreOffer>()
        // Product anchors: /uae-en/<slug>/.../p/ with a nearby AED price.
        val anchors = Regex("""href="(/uae-en/[^"]+/p/[^"]*)"""").findAll(html).toList()
        for ((index, match) in anchors.withIndex()) {
            val start = match.range.first
            val end = anchors.getOrNull(index + 1)?.range?.first ?: html.length
            val block = html.substring(start, minOf(end, start + 6000))
            val title = Regex("""(?:title|alt)="([^"]{10,})"""")
                .find(block)?.groupValues?.get(1)?.let { Rss.decodeEntities(it) }
                ?: continue
            val price = Regex("""(?:AED|د\.إ)\s*([\d,]+(?:\.\d{1,2})?)""")
                .find(block)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
                ?: continue
            if (price < 50 || price > 30000) continue
            out += StoreOffer(
                store = "noon", title = title.trim(), priceAed = price,
                url = "https://www.noon.com" + match.groupValues[1],
                checkedAt = nowMs,
            )
        }
        return out.distinctBy { it.url }
    }

    // ---- WebView DOM extractor results (JSON from evaluateJavascript) ----

    /**
     * Parse the JSON array produced by the in-app WebView DOM
     * extractors: [{"title":..,"price":..,"url":..}, ...]. Used when
     * plain HTTP is bot-blocked (amazon.ae) or the noon API fails.
     * Pure/testable; invalid rows are dropped, never guessed.
     */
    fun parseDomOffers(json: String?, store: String, nowMs: Long): List<StoreOffer> {
        if (json.isNullOrBlank() || json == "null") return emptyList()
        // evaluateJavascript returns a JSON-encoded string; decode it
        // properly when present, else treat input as raw JSON.
        val text = try {
            (org.json.JSONTokener(json.trim()).nextValue() as? String)
                ?: json.trim()
        } catch (_: Exception) { json.trim() }
        return try {
            val arr = JSONArray(text)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val title = o.optString("title").trim()
                val price = when (val v = o.opt("price")) {
                    is Number -> v.toDouble()
                    is String -> v.replace(Regex("[^0-9.]"), "").toDoubleOrNull()
                    else -> null
                } ?: return@mapNotNull null
                val url = o.optString("url").trim()
                if (title.length < 8 || price !in 50.0..30000.0 ||
                    !url.startsWith("https://")) null
                else StoreOffer(store, title, price, url, nowMs)
            }.distinctBy { it.url + it.title }
        } catch (_: Exception) { emptyList() }
    }

    /** JS run inside the hidden WebView on an amazon.ae search page. */
    val AMAZON_DOM_JS: String = """
        (function(){try{
          var out=[];
          var cards=document.querySelectorAll(
            'div[data-component-type="s-search-result"]');
          cards.forEach(function(c){
            var t=c.querySelector('h2 span')||c.querySelector('h2');
            var p=c.querySelector('.a-price .a-offscreen')||
                  c.querySelector('.a-offscreen');
            var a=c.querySelector('h2 a')||c.querySelector('a.a-link-normal');
            if(!t||!p) return;
            var price=parseFloat(p.textContent.replace(/[^0-9.]/g,''));
            var href=a?a.href:'';
            if(t.textContent.trim().length>=8&&price>0&&href)
              out.push({title:t.textContent.trim(),price:price,url:href});
          });
          return JSON.stringify(out.slice(0,30));
        }catch(e){return '[]';}})()
    """.trimIndent()

    /** JS run inside the hidden WebView on a noon search page. */
    val NOON_DOM_JS: String = """
        (function(){try{
          var out=[];var seen={};
          document.querySelectorAll('a[href*="/p/"]').forEach(function(a){
            var href=a.href; if(seen[href]) return;
            var box=a;
            for(var i=0;i<5&&box.parentElement;i++){
              box=box.parentElement;
              if(/AED|د\.إ/.test(box.textContent||'')) break;
            }
            var text=(box.textContent||'').replace(/\s+/g,' ');
            var m=text.match(/(?:AED|د\.إ)\s*([0-9,]+(?:\.[0-9]{1,2})?)/);
            if(!m) return;
            var img=a.querySelector('img')||box.querySelector('img');
            var title=(img&&(img.alt||img.title))||a.getAttribute('title')||'';
            title=title.trim();
            if(title.length<8) return;
            seen[href]=1;
            out.push({title:title,
              price:parseFloat(m[1].replace(/,/g,'')),
              url:href});
          });
          return JSON.stringify(out.slice(0,30));
        }catch(e){return '[]';}})()
    """.trimIndent()

    // ---- Live fetch (blocking; call off-main) ----

    /** noon via its public catalog JSON API. Empty = blocked/none. */
    fun fetchNoonApi(phone: Phone): List<StoreOffer> {
        val raw = Net.get(
            noonApiUrl(queryFor(phone)), 20000,
            headers = mapOf(
                "Accept" to "application/json",
                "Accept-Language" to "en-AE,en;q=0.9",
            ),
        ) ?: return emptyList()
        return parseNoon(raw, System.currentTimeMillis())
    }

    /** noon via the HTML search page (fallback route). */
    fun fetchNoonHtml(phone: Phone): List<StoreOffer> {
        val raw = Net.get(noonSearchUrl(queryFor(phone)), 20000)
            ?: return emptyList()
        return parseNoon(raw, System.currentTimeMillis())
    }

    /** amazon.ae via plain HTTP search HTML (often bot-blocked). */
    fun fetchAmazonHtml(phone: Phone): List<StoreOffer> {
        val html = Net.get(amazonSearchUrl(queryFor(phone)), 20000)
            ?: return emptyList()
        return parseAmazon(html, System.currentTimeMillis())
    }

    /**
     * Exact offers from noon + amazon.ae only, plain-HTTP routes:
     * noon catalog API first, then noon HTML, plus amazon.ae HTML.
     * The WebView fallback (WebPriceFetcher) covers stores still
     * missing after this. Empty = unavailable; caller must show
     * "Price unavailable" + store links, never an estimate.
     */
    fun fetchOffers(phone: Phone): List<StoreOffer> {
        if (phone.upcoming) return emptyList()
        val offers = mutableListOf<StoreOffer>()
        offers += fetchNoonApi(phone)
        if (offers.none { it.store == "noon" }) offers += fetchNoonHtml(phone)
        offers += fetchAmazonHtml(phone)
        return bestPerStore(phone, offers)
    }

    // ---- Cache codec (last known real offers, with check time) ----

    fun encodeOffers(map: Map<String, List<StoreOffer>>): String {
        val obj = JSONObject()
        map.forEach { (phoneId, offers) ->
            obj.put(phoneId, JSONArray().apply {
                offers.forEach { o ->
                    put(JSONObject().apply {
                        put("store", o.store); put("title", o.title)
                        put("price", o.priceAed); put("url", o.url)
                        put("checkedAt", o.checkedAt)
                    })
                }
            })
        }
        return obj.toString()
    }

    fun decodeOffers(raw: String?): Map<String, List<StoreOffer>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val out = mutableMapOf<String, List<StoreOffer>>()
            obj.keys().forEach { phoneId ->
                val arr = obj.optJSONArray(phoneId) ?: return@forEach
                out[phoneId] = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val price = o.optDouble("price")
                    if (price <= 0) null else StoreOffer(
                        o.optString("store"), o.optString("title"), price,
                        o.optString("url"), o.optLong("checkedAt"),
                    )
                }
            }
            out
        } catch (_: Exception) { emptyMap() }
    }
}

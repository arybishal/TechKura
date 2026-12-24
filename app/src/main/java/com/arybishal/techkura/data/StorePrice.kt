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

/** Per-store outcome of a price check, shown in phone detail so a
 *  screenshot tells us WHY a price is missing (blocked vs no match). */
data class StoreStatus(
    val store: String,
    val state: String, // found | no match | blocked | timeout | error
    val detail: String,
    val at: Long,
) {
    val label: String get() = "$store: $state" +
        if (detail.isNotBlank()) " ($detail)" else ""
}

data class PriceResult(
    val offers: List<StoreOffer>,
    val statuses: List<StoreStatus>,
)

object StorePrice {
    const val CACHE_TTL_MS = 6L * 3600 * 1000
    /** Unavailable/missing-store phones are retried after this, not
     *  negative-cached for the whole session (v1.4.5 fix). */
    const val RETRY_MS = 30L * 60 * 1000
    private const val TIMEOUT_MS = 12000

    fun noonSearchUrl(query: String): String =
        "https://www.noon.com/uae-en/search/?q=" +
            URLEncoder.encode(query, "UTF-8").replace("+", "%20")

    /**
     * noon's public catalog JSON API (the same one noon.com search
     * uses). x-mp-country/x-locale pin it to UAE/AED English even
     * when IP geolocation guesses wrong.
     */
    fun noonApiUrl(query: String): String =
        "https://www.noon.com/_vs/nc/mp-customer-catalog-api/api/v3/u/search?q=" +
            URLEncoder.encode(query, "UTF-8").replace("+", "%20")

    fun amazonSearchUrl(query: String): String =
        "https://www.amazon.ae/s?k=" +
            URLEncoder.encode(query, "UTF-8").replace("+", "+")

    fun queryFor(phone: Phone): String = queriesFor(phone).first()

    /**
     * Search variants, best first. The old single query always
     * appended storage ("Galaxy S25 Ultra 256GB"), which narrows
     * store search to variant/accessory listings; brand+model and
     * plain model find the phone itself.
     */
    fun queriesFor(phone: Phone): List<String> {
        val storage = storageGb(phone.storage)?.let { " ${it}GB" } ?: ""
        val brandName = if (phone.name.contains(phone.brand, ignoreCase = true))
            phone.name else "${phone.brand} ${phone.name}"
        return listOf(
            brandName,
            phone.name,
            phone.name + storage,
            brandName + storage,
        ).map { it.replace(Regex("\\s+"), " ").trim() }.distinct()
    }

    fun storageGb(text: String): Int? =
        Regex("""(\d+)\s*(?:GB|gb)""").find(text)?.groupValues?.get(1)?.toIntOrNull()

    /** Storage sizes stated in a listing title, in GB. RAM sizes are
     *  excluded — noon/Amazon titles say "12GB RAM 256GB", and the
     *  old parser read 12GB as storage and rejected the real phone. */
    fun storageCandidatesGb(title: String): List<Int> {
        val out = mutableListOf<Int>()
        for (m in Regex("""(\d+)\s*(GB|TB)\b""", RegexOption.IGNORE_CASE)
            .findAll(title)) {
            val after = title.substring(m.range.last + 1).take(8).lowercase()
            val before = title.substring(maxOf(0, m.range.first - 8),
                m.range.first).lowercase()
            // "12GB RAM" (label after) or "RAM: 12GB" (label before,
            // but not "...GB RAM 256GB" where RAM labels the 12GB).
            val beforeTrim = before.trim()
            if (after.trimStart().startsWith("ram") ||
                (beforeTrim.endsWith("ram") &&
                    !beforeTrim.endsWith("gb ram"))) continue
            val v = m.groupValues[1].toIntOrNull() ?: continue
            val gb = if (m.groupValues[2].equals("TB", true)) v * 1024 else v
            if (gb >= 32) out += gb
        }
        return out.distinct()
    }

    private fun storageRangeGb(text: String): IntRange? {
        val vals = Regex("""(\d+)\s*(GB|TB)""", RegexOption.IGNORE_CASE)
            .findAll(text).mapNotNull { m ->
                val v = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                if (m.groupValues[2].equals("TB", true)) v * 1024 else v
            }.filter { it >= 32 }.toList()
        if (vals.isEmpty()) return null
        return vals.min()..vals.max()
    }

    // ---- Matching: right model + variant, never an accessory ----

    private val accessoryWords = listOf(
        "case", "cover", "charger", "cable", "protector", "screen guard",
        "tempered glass", "strap", "band", "holder", "mount", "adapter",
        "earbuds", "headphone", "stylus pen", "replacement", "battery for",
        "lens guard", "skin", "wallet", "pouch", "sleeve", "dock",
        "stand for", "refurbished", "renewed", "pre owned",
        "screen protector", "camera lens protector", "back cover",
    )

    private val variantWords = listOf(
        "ultra", "pro", "max", "plus", "fe", "lite", "mini", "fold",
        "flip", "xl", "air", "edge",
    )

    /**
     * Tokens with letter/digit boundaries split, so "Fold7" ==
     * "Fold 7", "S25" == "S 25", "GT7" == "GT 7", "Pro+" == "Pro Plus".
     * The old exact-token match rejected all of those spellings.
     */
    fun tokens(text: String): List<String> =
        text.lowercase().replace("+", " plus ")
            .replace(Regex("([a-z])([0-9])"), "$1 $2")
            .replace(Regex("([0-9])([a-z])"), "$1 $2")
            .replace(Regex("[^a-z0-9]+"), " ")
            .split(" ").filter { it.isNotBlank() }

    /**
     * Match score of a store listing title against the phone.
     * Negative = reject (accessory / wrong model / wrong variant).
     */
    fun matchScore(phone: Phone, title: String): Int {
        val padded = " " + tokens(title).joinToString(" ") + " "
        if (accessoryWords.any { " $it " in padded })
            return -100
        val phoneTokens = tokens(phone.name)
        val titleTokens = tokens(title).toSet()
        var score = 0
        var nameHits = 0
        for (tok in phoneTokens) {
            when {
                tok.any { it.isDigit() } ->
                    if (tok in titleTokens) score += 4 else return -100
                tok in variantWords ->
                    if (tok in titleTokens) score += 3 else return -100
                tok in titleTokens -> { score += 2; nameHits++ }
                else -> score -= 1
            }
        }
        if (nameHits == 0 && phoneTokens.any { !it.any { c -> c.isDigit() } &&
                it !in variantWords }) return -100
        // A variant word in the listing the phone does not have means
        // a different model (Galaxy S25 vs S25 Ultra, Pixel 10 vs Pro).
        for (variant in variantWords) {
            if (variant in titleTokens && variant !in phoneTokens) return -100
        }
        // Storage: exact base variant best, any in-range variant is a
        // real exact price for that variant (title shows which).
        val range = storageRangeGb(phone.storage)
        val candidates = storageCandidatesGb(title)
        if (range != null && candidates.isNotEmpty()) {
            score += when {
                candidates.any { it == range.first } -> 6
                candidates.any { it in range } -> 4
                else -> -2
            }
        }
        return score
    }

    /** Price sanity vs the phone's class: kills accessory-priced and
     *  bundle-priced listings that slip past title matching. Wide
     *  band — this only rejects the obviously wrong. */
    fun priceSane(phone: Phone, priceAed: Double): Boolean {
        if (priceAed < 100 || priceAed > 20000) return false
        if (phone.priceUsd <= 0) return true
        val expected = phone.priceUsd * 3.67
        return priceAed in expected * 0.28..expected * 2.8
    }

    /** Best-matching offer per store; null when nothing matches safely. */
    fun bestPerStore(phone: Phone, offers: List<StoreOffer>): List<StoreOffer> =
        offers.groupBy { it.store }.values.mapNotNull { storeOffers ->
            storeOffers
                .filter { priceSane(phone, it.priceAed) }
                .map { it to matchScore(phone, it.title) }
                .filter { it.second >= 4 }
                .sortedWith(compareByDescending<Pair<StoreOffer, Int>> { it.second }
                    .thenBy { it.first.priceAed })
                .firstOrNull()?.first
        }.sortedBy { it.priceAed }

    fun isBlockedPage(html: String): Boolean {
        val h = html.lowercase()
        return "captcha" in h || "robot check" in h ||
            "enter the characters you see" in h ||
            "automated access" in h || "are you a robot" in h ||
            "verify you are human" in h || "unusual traffic" in h
    }

    // ---- amazon.ae search HTML parser ----

    fun parseAmazon(html: String, nowMs: Long): List<StoreOffer> {
        val out = mutableListOf<StoreOffer>()
        val blocks = Regex("""data-asin="([A-Z0-9]{10})"""")
            .findAll(html).toList()
        for ((index, match) in blocks.withIndex()) {
            val asin = match.groupValues[1]
            val start = match.range.first
            val end = blocks.getOrNull(index + 1)?.range?.first ?: html.length
            val block = html.substring(start, minOf(end, start + 16000))
            val title = Regex("""<h2[^>]*aria-label="([^"]{10,})"""")
                    .find(block)?.groupValues?.get(1)
                ?: Regex("""<h2[^>]*>(?:(?!</h2>).)*?<span[^>]*>(.*?)</span>""",
                    RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)
                ?: Regex("""aria-label="([^"]{10,})"""").find(block)?.groupValues?.get(1)
                ?: Regex("""<span class="a-size-[^"]*"[^>]*>([^<]{10,})</span>""")
                    .find(block)?.groupValues?.get(1)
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
        // Catalog hits carry sku + url (slug); require one of them so
        // nested spec/rating objects with a name+price don't leak in.
        val sku = obj.optString("sku").ifBlank { obj.optString("catalog_sku") }
        val slugField = obj.optString("url").ifBlank {
            obj.optString("url_slug").ifBlank { obj.optString("urlSlug") } }
        if (sku.isBlank() && slugField.isBlank()) return null
        if (obj.has("is_buyable") && !obj.optBoolean("is_buyable", true)) return null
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
        val url = when {
            slugField.startsWith("http") -> slugField
            // Catalog API: url = slug, product = /uae-en/{slug}/{sku}/p/
            slugField.isNotBlank() && sku.isNotBlank() &&
                !slugField.startsWith("/") ->
                "https://www.noon.com/uae-en/$slugField/$sku/p/"
            slugField.startsWith("/") -> "https://www.noon.com$slugField"
            slugField.isNotBlank() -> "https://www.noon.com/uae-en/$slugField"
            else -> "https://www.noon.com/uae-en/search/?q=" +
                URLEncoder.encode(name, "UTF-8")
        }
        return StoreOffer("noon", name.trim(), price, url, nowMs)
    }

    private fun parseNoonHtml(html: String, nowMs: Long): List<StoreOffer> {
        val out = mutableListOf<StoreOffer>()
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

    /** DOM result: offers + whether the store showed a bot wall. */
    fun parseDomResult(json: String?, store: String, nowMs: Long):
            Pair<List<StoreOffer>, Boolean> {
        if (json.isNullOrBlank() || json == "null") return emptyList<StoreOffer>() to false
        val text = try {
            (org.json.JSONTokener(json.trim()).nextValue() as? String)
                ?: json.trim()
        } catch (_: Exception) { json.trim() }
        return try {
            val arr: JSONArray
            var blocked = false
            if (text.trimStart().startsWith("{")) {
                val obj = JSONObject(text)
                blocked = obj.optBoolean("blocked", false)
                arr = obj.optJSONArray("offers") ?: JSONArray()
            } else arr = JSONArray(text)
            val offers = (0 until arr.length()).mapNotNull { i ->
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
            offers to blocked
        } catch (_: Exception) { emptyList<StoreOffer>() to false }
    }

    fun parseDomOffers(json: String?, store: String, nowMs: Long): List<StoreOffer> =
        parseDomResult(json, store, nowMs).first

    private val CONSENT_JS = """
        try{
          var b=document.querySelector('#sp-cc-accept')||
            document.querySelector('input[name="accept"]');
          if(b) b.click();
          document.querySelectorAll('button').forEach(function(x){
            var t=(x.textContent||'').trim().toLowerCase();
            if(t==='accept'||t==='accept cookies'||t==='agree'||
               t==='got it'||t==='allow all') x.click();
          });
        }catch(e){}
    """.trimIndent()

    private val BLOCKED_JS = """
        var pageText=(document.body?document.body.innerText:'').toLowerCase();
        var blocked=/captcha|robot check|enter the characters|automated access|are you a robot|verify you are human|unusual traffic/.test(pageText);
    """.trimIndent()

    /** JS run inside the hidden WebView on an amazon.ae search page. */
    val AMAZON_DOM_JS: String = """
        (function(){try{
          $CONSENT_JS
          $BLOCKED_JS
          var out=[];
          var cards=document.querySelectorAll(
            'div[data-component-type="s-search-result"], div.s-result-item[data-asin]');
          cards.forEach(function(c){
            var t=c.querySelector('h2 span')||c.querySelector('h2')||
                  c.querySelector('[data-cy="title-recipe"] span')||
                  c.querySelector('.a-size-medium')||
                  c.querySelector('.a-size-base-plus');
            var title=t?(t.getAttribute('aria-label')||t.textContent||'').trim():'';
            if(!title){var h=c.querySelector('h2');
              title=h?(h.getAttribute('aria-label')||'').trim():'';}
            var p=c.querySelector('.a-price .a-offscreen')||
                  c.querySelector('[data-cy="price-recipe"] .a-offscreen')||
                  c.querySelector('.a-offscreen');
            var a=c.querySelector('h2 a')||c.querySelector('a.a-link-normal');
            if(!title||!p) return;
            var price=parseFloat(p.textContent.replace(/[^0-9.]/g,''));
            var href=a?a.href:'';
            if(title.length>=8&&price>0&&href)
              out.push({title:title,price:price,url:href});
          });
          return JSON.stringify({blocked:blocked,offers:out.slice(0,40)});
        }catch(e){return '{"blocked":false,"offers":[]}';}})()
    """.trimIndent()

    /** JS run inside the hidden WebView on a noon search page. */
    val NOON_DOM_JS: String = """
        (function(){try{
          $CONSENT_JS
          $BLOCKED_JS
          var out=[];var seen={};
          document.querySelectorAll('a[href*="/p/"]').forEach(function(a){
            var href=a.href; if(seen[href]) return;
            var box=a;
            for(var i=0;i<6&&box.parentElement;i++){
              box=box.parentElement;
              if(/AED|د\.إ/.test(box.textContent||'')) break;
            }
            var text=(box.textContent||'').replace(/\s+/g,' ');
            var m=text.match(/(?:AED|د\.إ)\s*([0-9,]+(?:\.[0-9]{1,2})?)/);
            if(!m) return;
            var img=a.querySelector('img')||box.querySelector('img');
            var title=(img&&(img.alt||img.title))||a.getAttribute('title')||'';
            title=title.trim();
            if(title.length<12){
              var lines=(box.innerText||'').split('\n')
                .map(function(s){return s.trim();})
                .filter(function(s){return s.length>=15&&
                  !/^(AED|د\.إ|[0-9.,]+|express|free delivery)/i.test(s);});
              lines.sort(function(x,y){return y.length-x.length;});
              if(lines.length) title=lines[0];
            }
            if(title.length<8) return;
            seen[href]=1;
            out.push({title:title,
              price:parseFloat(m[1].replace(/,/g,'')),
              url:href});
          });
          return JSON.stringify({blocked:blocked,offers:out.slice(0,40)});
        }catch(e){return '{"blocked":false,"offers":[]}';}})()
    """.trimIndent()

    // ---- Live fetch with per-store diagnostics (blocking; off-main) ----

    private fun statusOf(store: String, res: Net.Result, body: String?,
                         offers: List<StoreOffer>, matched: Boolean): StoreStatus {
        val now = System.currentTimeMillis()
        return when {
            matched -> StoreStatus(store, "found", "", now)
            body != null && isBlockedPage(body) ->
                StoreStatus(store, "blocked", "bot check", now)
            res.error == "timeout" -> StoreStatus(store, "timeout", "", now)
            res.code in listOf(401, 403, 429, 503) ->
                StoreStatus(store, "blocked", "HTTP ${res.code}", now)
            body == null -> StoreStatus(store, "error",
                res.error ?: "no response", now)
            offers.isEmpty() -> StoreStatus(store, "no match", "0 listings", now)
            else -> StoreStatus(store, "no match",
                "${offers.size} listings, none matched", now)
        }
    }

    private val rank = mapOf("found" to 4, "no match" to 3,
        "blocked" to 2, "timeout" to 1, "error" to 0)
    fun betterStatus(a: StoreStatus?, b: StoreStatus): StoreStatus =
        if (a == null || (rank[b.state] ?: 0) >= (rank[a.state] ?: 0)) b else a

    /** noon: catalog API per query variant, then search-page HTML. */
    fun fetchNoonDetailed(phone: Phone): Pair<List<StoreOffer>, StoreStatus> {
        var best: StoreStatus? = null
        var sawBody = false
        for (query in queriesFor(phone)) {
            val res = Net.getDetailed(noonApiUrl(query), TIMEOUT_MS, headers = mapOf(
                "Accept" to "application/json",
                "Accept-Language" to "en-AE,en;q=0.9",
                "x-mp-country" to "ae",
                "x-locale" to "en-ae",
            ))
            val offers = res.body?.let { parseNoon(it, System.currentTimeMillis()) }
                ?: emptyList()
            if (res.body != null) sawBody = true
            val matched = bestPerStore(phone, offers)
                .any { it.store == "noon" }
            best = betterStatus(best, statusOf("noon", res, res.body, offers, matched))
            if (matched) return offers to best!!
            // Blocked/timed out: more query variants won't help this route.
            if (res.body == null) break
        }
        // HTML search page (__NEXT_DATA__ / product anchors) fallback.
        val res = Net.getDetailed(noonSearchUrl(queryFor(phone)), TIMEOUT_MS)
        val offers = res.body?.let { parseNoon(it, System.currentTimeMillis()) }
            ?: emptyList()
        val matched = bestPerStore(phone, offers).any { it.store == "noon" }
        best = betterStatus(best, statusOf("noon", res, res.body, offers, matched))
        if (matched || !sawBody) return offers to best!!
        return offers to best!!
    }

    /** amazon.ae plain HTTP per query variant (often bot-blocked). */
    fun fetchAmazonDetailed(phone: Phone): Pair<List<StoreOffer>, StoreStatus> {
        var best: StoreStatus? = null
        var lastOffers = emptyList<StoreOffer>()
        for (query in queriesFor(phone)) {
            val res = Net.getDetailed(amazonSearchUrl(query), TIMEOUT_MS)
            val offers = res.body?.let { parseAmazon(it, System.currentTimeMillis()) }
                ?: emptyList()
            lastOffers = offers
            val matched = bestPerStore(phone, offers)
                .any { it.store == "Amazon.ae" }
            best = betterStatus(best,
                statusOf("Amazon.ae", res, res.body, offers, matched))
            if (matched) return offers to best!!
            if (res.body == null || isBlockedPage(res.body)) break
        }
        return lastOffers to best!!
    }

    /**
     * Exact offers + per-store status, plain-HTTP routes only.
     * WebView fallback (WebPriceFetcher) covers missing stores.
     */
    fun fetchOffersDetailed(phone: Phone): PriceResult {
        if (phone.upcoming) return PriceResult(emptyList(), emptyList())
        val (noonOffers, noonStatus) = fetchNoonDetailed(phone)
        val (amazonOffers, amazonStatus) = fetchAmazonDetailed(phone)
        val offers = bestPerStore(phone, noonOffers + amazonOffers)
        fun finalize(status: StoreStatus): StoreStatus {
            val offer = offers.firstOrNull { it.store == status.store }
            return if (offer != null) StoreStatus(status.store, "found",
                offer.priceText, System.currentTimeMillis()) else status
        }
        return PriceResult(offers, listOf(finalize(noonStatus),
            finalize(amazonStatus)))
    }

    fun fetchOffers(phone: Phone): List<StoreOffer> =
        fetchOffersDetailed(phone).offers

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

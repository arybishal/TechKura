package com.arybishal.techkura.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Exact-price fallback through a real (hidden) WebView.
 *
 * amazon.ae bot-blocks plain HTTP from the app, and noon's HTML
 * search is JS-walled, so when the plain routes (noon catalog API,
 * noon/amazon HTML) miss a store, this loads the store search page
 * in a hidden WebView — real browser UA (no "; wv" marker), cookies
 * and JavaScript — waits for results to render, then extracts
 * title/price/link per result card from the DOM.
 *
 * Fetches are serialized (one WebView at a time) and time-boxed.
 * Still only noon.com + amazon.ae, still exact prices or nothing.
 */
object WebPriceFetcher {
    private val mutex = Mutex()
    private const val PAGE_TIMEOUT_MS = 45_000L
    private const val POLL_MS = 800L

    /**
     * Best exact offers + per-store status: plain routes first,
     * WebView fallback (2 query variants, scroll + long poll) only
     * for stores still missing.
     */
    suspend fun fetchOffers(context: Context, phone: Phone): PriceResult {
        if (phone.upcoming) return PriceResult(emptyList(), emptyList())
        val plain = withContext(Dispatchers.IO) {
            try { StorePrice.fetchOffersDetailed(phone) }
            catch (_: Exception) { PriceResult(emptyList(), emptyList()) }
        }
        val statuses = plain.statuses.associateBy { it.store }.toMutableMap()
        val missing = listOf("noon", "Amazon.ae").filter { store ->
            plain.offers.none { it.store == store } }
        if (missing.isEmpty()) return plain
        val extra = mutableListOf<StoreOffer>()
        mutex.withLock {
            for (store in missing) {
                val js = if (store == "Amazon.ae") StorePrice.AMAZON_DOM_JS
                    else StorePrice.NOON_DOM_JS
                var storeStatus: StoreStatus? = statuses[store]
                for (query in StorePrice.queriesFor(phone).take(2)) {
                    val url = if (store == "Amazon.ae")
                        StorePrice.amazonSearchUrl(query)
                        else StorePrice.noonSearchUrl(query)
                    val (offers, blocked) = fetchViaWebView(context, url, js, store)
                    extra += offers
                    val matched = StorePrice.bestPerStore(phone, offers)
                        .any { it.store == store }
                    val now = System.currentTimeMillis()
                    val st = when {
                        matched -> StoreStatus(store, "found", "", now)
                        blocked -> StoreStatus(store, "blocked", "bot check", now)
                        offers.isEmpty() -> StoreStatus(store, "no match",
                            "0 listings", now)
                        else -> StoreStatus(store, "no match",
                            "${offers.size} listings, none matched", now)
                    }
                    storeStatus = StorePrice.betterStatus(storeStatus, st)
                    if (matched || blocked) break
                }
                storeStatus?.let { statuses[store] = it }
            }
        }
        val offers = StorePrice.bestPerStore(phone, plain.offers + extra)
        val finalStatuses = listOf("noon", "Amazon.ae").map { store ->
            val offer = offers.firstOrNull { it.store == store }
            val st = statuses[store] ?: StoreStatus(store, "error",
                "not checked", System.currentTimeMillis())
            if (offer != null) StoreStatus(store, "found", offer.priceText,
                System.currentTimeMillis()) else st
        }
        return PriceResult(offers, finalStatuses)
    }

    /** Load [url] hidden, poll [js] until offers render or timeout. */
    private suspend fun fetchViaWebView(
        context: Context, url: String, js: String, store: String,
    ): Pair<List<StoreOffer>, Boolean> {
        val raw = withTimeoutOrNull(PAGE_TIMEOUT_MS) {
            withContext(Dispatchers.Main) { loadAndExtract(context, url, js) }
        } ?: return emptyList<StoreOffer>() to false
        return StorePrice.parseDomResult(raw, store, System.currentTimeMillis())
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun loadAndExtract(
        context: Context, url: String, js: String,
    ): String? = suspendCancellableCoroutine { cont ->
        val handler = Handler(Looper.getMainLooper())
        var webView: WebView? = null
        var finished = false
        fun finish(result: String?) {
            if (finished) return
            finished = true
            handler.removeCallbacksAndMessages(null)
            try {
                webView?.stopLoading()
                webView?.destroy()
            } catch (_: Exception) { }
            if (cont.isActive) cont.resume(result)
        }
        cont.invokeOnCancellation {
            handler.post { finish(null) }
        }
        try {
            val wv = WebView(context.applicationContext)
            webView = wv
            wv.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                blockNetworkImage = false
                useWideViewPort = true
                loadWithOverviewMode = true
                databaseEnabled = true
                // Real Chrome-mobile UA without the WebView marker.
                userAgentString = userAgentString
                    .replace("; wv", "")
                    .replace(Regex("Version/[0-9.]+ "), "")
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
            // Hidden but laid out, so lazy result cards still render.
            wv.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(
                    1080, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(
                    2400, android.view.View.MeasureSpec.EXACTLY),
            )
            wv.layout(0, 0, 1080, 2400)
            var polls = 0
            var pollStarted = false
            fun poll() {
                if (finished) return
                polls++
                try {
                    // Scroll so lazy result cards render.
                    wv.evaluateJavascript(
                        "window.scrollBy(0, Math.floor(window.innerHeight*0.9));",
                        null)
                    wv.evaluateJavascript(js) { value ->
                        val (offers, blocked) = StorePrice.parseDomResult(
                            value, "poll", System.currentTimeMillis())
                        when {
                            blocked -> finish(value)
                            offers.size >= 8 && polls >= 4 -> finish(value)
                            polls >= 30 -> finish(value)
                            else -> handler.postDelayed({ poll() }, POLL_MS)
                        }
                    }
                } catch (_: Exception) {
                    if (polls >= 30) finish(null)
                    else handler.postDelayed({ poll() }, POLL_MS)
                }
            }
            fun startPoll() {
                if (pollStarted) return
                pollStarted = true
                poll()
            }
            wv.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, pageUrl: String?) {
                    handler.postDelayed({ startPoll() }, 600)
                }
                override fun onReceivedError(
                    view: WebView?, request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        handler.postDelayed({ startPoll() }, 600)
                    }
                }
            }
            wv.loadUrl(url, mapOf("Accept-Language" to "en-AE,en;q=0.9"))
            // Safety net even if onPageFinished never fires.
            handler.postDelayed({ startPoll() }, 8_000)
        } catch (_: Exception) {
            finish(null)
        }
    }
}

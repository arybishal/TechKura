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
    private const val PAGE_TIMEOUT_MS = 25_000L
    private const val POLL_MS = 900L

    /**
     * Best exact offers for [phone]: plain routes first, WebView
     * fallback only for stores still missing. Call from any
     * dispatcher; WebView work hops to main internally.
     */
    suspend fun fetchOffers(context: Context, phone: Phone): List<StoreOffer> {
        if (phone.upcoming) return emptyList()
        val plain = withContext(Dispatchers.IO) {
            try { StorePrice.fetchOffers(phone) } catch (_: Exception) { emptyList() }
        }
        val haveNoon = plain.any { it.store == "noon" }
        val haveAmazon = plain.any { it.store == "Amazon.ae" }
        if (haveNoon && haveAmazon) return plain
        val query = StorePrice.queryFor(phone)
        val extra = mutableListOf<StoreOffer>()
        mutex.withLock {
            if (!haveAmazon) {
                extra += fetchViaWebView(
                    context, StorePrice.amazonSearchUrl(query),
                    StorePrice.AMAZON_DOM_JS, "Amazon.ae")
            }
            if (!haveNoon) {
                extra += fetchViaWebView(
                    context, StorePrice.noonSearchUrl(query),
                    StorePrice.NOON_DOM_JS, "noon")
            }
        }
        if (extra.isEmpty()) return plain
        return StorePrice.bestPerStore(phone, plain + extra)
    }

    /** Load [url] hidden, poll [js] until it yields offers or timeout. */
    private suspend fun fetchViaWebView(
        context: Context, url: String, js: String, store: String,
    ): List<StoreOffer> {
        val raw = withTimeoutOrNull(PAGE_TIMEOUT_MS) {
            withContext(Dispatchers.Main) { loadAndExtract(context, url, js) }
        } ?: return emptyList()
        return StorePrice.parseDomOffers(raw, store, System.currentTimeMillis())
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
                loadsImagesAutomatically = false
                blockNetworkImage = true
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
                    wv.evaluateJavascript(js) { value ->
                        val offers = StorePrice.parseDomOffers(
                            value, "poll", System.currentTimeMillis())
                        when {
                            offers.isNotEmpty() -> finish(value)
                            polls >= 18 -> finish(value)
                            else -> handler.postDelayed({ poll() }, POLL_MS)
                        }
                    }
                } catch (_: Exception) {
                    if (polls >= 18) finish(null)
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

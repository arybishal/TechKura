package com.arybishal.techkura.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** One recorded price check for a My Devices phone. */
data class PricePoint(
    val amount: Long, val currency: String, val source: String,
    val checkedAt: Long, val live: Boolean,
    val url: String = "", val title: String = "",
)

/** A favorite device being price-watched, with its check history. */
data class MyDevice(
    val phone: Phone,
    val countryCode: String,
    val history: List<PricePoint> = emptyList(),
    /** Last check attempt time, even when no price was available. */
    val lastCheckedAt: Long = 0,
) {
    val latest: PricePoint? get() = history.maxByOrNull { it.checkedAt }
    fun latestFor(store: String): PricePoint? =
        history.filter { it.source == store }.maxByOrNull { it.checkedAt }
}

object PriceWatch {
    const val MAX_DEVICES = 20
    const val MAX_HISTORY = 60
    const val CHANGE_THRESHOLD_PERCENT = 1.0

    enum class Direction { DROPPED, ROSE, SAME }

    data class Change(val direction: Direction, val percent: Double, val old: Long, val new: Long)

    /**
     * Notify-worthy change: at least AED 20, or at least 1% with at
     * least AED 5 — so real drops alert without tiny noise.
     */
    fun detectChange(oldAmount: Long, newAmount: Long): Change {
        if (oldAmount <= 0 || newAmount <= 0) return Change(Direction.SAME, 0.0, oldAmount, newAmount)
        val diff = newAmount - oldAmount
        val pct = diff * 100.0 / oldAmount
        val notable = abs(diff) >= 20 || (abs(pct) >= CHANGE_THRESHOLD_PERCENT && abs(diff) >= 5)
        val dir = when {
            !notable -> Direction.SAME
            diff < 0 -> Direction.DROPPED
            else -> Direction.ROSE
        }
        return Change(dir, abs(pct), oldAmount, newAmount)
    }

    fun addPoint(device: MyDevice, point: PricePoint): MyDevice =
        device.copy(history = (device.history + point)
            .sortedByDescending { it.checkedAt }.take(MAX_HISTORY))

    fun addDevice(list: List<MyDevice>, device: MyDevice): List<MyDevice> =
        (listOf(device) + list.filterNot { it.phone.id == device.phone.id })
            .take(MAX_DEVICES)

    /**
     * Exact price check from noon.com (UAE) + amazon.ae ONLY.
     * Returns one point per store with a safely matched listing;
     * empty = unavailable/blocked — caller keeps the last known real
     * price and shows store links, never an estimate.
     */
    fun checkOffers(phone: Phone): List<PricePoint> =
        pointsFrom(StorePrice.fetchOffers(phone))

    fun pointsFrom(offers: List<StoreOffer>): List<PricePoint> =
        offers.map { offer ->
            PricePoint(
                amount = Math.round(offer.priceAed),
                currency = "AED",
                source = offer.store,
                checkedAt = offer.checkedAt,
                live = true,
                url = offer.url,
                title = offer.title,
            )
        }

    // ---- Codec (offline persistence) ----

    fun encode(list: List<MyDevice>): String {
        val arr = JSONArray()
        list.take(MAX_DEVICES).forEach { d ->
            arr.put(JSONObject().apply {
                put("phone", ComparisonStore.encodePhone(d.phone))
                put("country", d.countryCode)
                put("lastCheckedAt", d.lastCheckedAt)
                put("history", JSONArray().apply {
                    d.history.take(MAX_HISTORY).forEach { p ->
                        put(JSONObject().apply {
                            put("amount", p.amount); put("currency", p.currency)
                            put("source", p.source); put("checkedAt", p.checkedAt)
                            put("live", p.live)
                        })
                    }
                })
            })
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<MyDevice> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val phone = o.optJSONObject("phone")?.let { ComparisonStore.decodePhone(it) }
                    ?: return@mapNotNull null
                val histArr = o.optJSONArray("history") ?: JSONArray()
                val history = (0 until histArr.length()).mapNotNull { j ->
                    val p = histArr.optJSONObject(j) ?: return@mapNotNull null
                    PricePoint(p.optLong("amount"), p.optString("currency"),
                        p.optString("source"), p.optLong("checkedAt"), p.optBoolean("live"),
                        p.optString("url"), p.optString("title"))
                }.filter {
                    // Only exact noon / Amazon.ae points are real history;
                    // older estimated/converted points are dropped.
                    it.live && (it.source == "noon" || it.source == "Amazon.ae")
                }.sortedByDescending { it.checkedAt }.take(MAX_HISTORY)
                MyDevice(phone, o.optString("country", "AE"), history,
                    o.optLong("lastCheckedAt"))
            }.take(MAX_DEVICES)
        } catch (_: Exception) { emptyList() }
    }
}

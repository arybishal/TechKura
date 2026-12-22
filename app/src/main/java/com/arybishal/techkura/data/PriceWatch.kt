package com.arybishal.techkura.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** One recorded price check for a My Devices phone. */
data class PricePoint(
    val amount: Long, val currency: String, val source: String,
    val checkedAt: Long, val live: Boolean,
)

/** A favorite device being price-watched, with its check history. */
data class MyDevice(
    val phone: Phone,
    val countryCode: String,
    val history: List<PricePoint> = emptyList(),
) {
    val latest: PricePoint? get() = history.maxByOrNull { it.checkedAt }
}

object PriceWatch {
    const val MAX_DEVICES = 20
    const val MAX_HISTORY = 60
    const val CHANGE_THRESHOLD_PERCENT = 1.0

    enum class Direction { DROPPED, ROSE, SAME }

    data class Change(val direction: Direction, val percent: Double, val old: Long, val new: Long)

    /** Notify-worthy change only at >=1% (either direction) to avoid noise. */
    fun detectChange(oldAmount: Long, newAmount: Long): Change {
        if (oldAmount <= 0 || newAmount <= 0) return Change(Direction.SAME, 0.0, oldAmount, newAmount)
        val pct = (newAmount - oldAmount) * 100.0 / oldAmount
        val dir = when {
            pct <= -CHANGE_THRESHOLD_PERCENT -> Direction.DROPPED
            pct >= CHANGE_THRESHOLD_PERCENT -> Direction.ROSE
            else -> Direction.SAME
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
     * Live price check. Verified 2026-12-22: retailer search pages are
     * bot-checked/JS-only (Amazon.ae 503, Noon timeout, Daraz no prices in
     * HTML), while GSMArena spec pages fetch fine and carry a Price row.
     * So live = GSMArena USD price converted to the selected country,
     * labeled with source + time. If that fails, fall back to the built-in
     * estimate, labeled as estimate — never presented as live.
     */
    fun checkPrice(phone: Phone, country: Country): PricePoint {
        val now = System.currentTimeMillis()
        val liveUsd = fetchLiveUsd(phone)
        return if (liveUsd != null && liveUsd > 0) {
            PricePoint(
                amount = Countries.convert(liveUsd, country),
                currency = country.currency,
                source = "GSMArena live price, converted to ${country.name}",
                checkedAt = now, live = true,
            )
        } else {
            PricePoint(
                amount = if (phone.priceUsd > 0) Countries.convert(phone.priceUsd, country) else 0,
                currency = country.currency,
                source = "Estimate (live price unavailable)",
                checkedAt = now, live = false,
            )
        }
    }

    fun fetchLiveUsd(phone: Phone): Double? {
        // Web-fetched phones know their spec page; built-ins search by name.
        val fetched = if (phone.isWebFetched) {
            val slug = phone.id.removePrefix("web:")
            val html = Net.get("https://www.gsmarena.com/$slug.php", 20000) ?: return null
            WebPhone.parseSpecPage(html, "https://www.gsmarena.com/$slug.php")
        } else {
            WebPhone.fetch(phone.name)
        }
        return fetched?.priceUsd?.takeIf { it > 0 }
    }

    // ---- Codec (offline persistence) ----

    fun encode(list: List<MyDevice>): String {
        val arr = JSONArray()
        list.take(MAX_DEVICES).forEach { d ->
            arr.put(JSONObject().apply {
                put("phone", ComparisonStore.encodePhone(d.phone))
                put("country", d.countryCode)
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
                        p.optString("source"), p.optLong("checkedAt"), p.optBoolean("live"))
                }.sortedByDescending { it.checkedAt }.take(MAX_HISTORY)
                MyDevice(phone, o.optString("country", "AE"), history)
            }.take(MAX_DEVICES)
        } catch (_: Exception) { emptyList() }
    }
}

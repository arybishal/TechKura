package com.arybishal.techkura.data

data class Country(
    val code: String, val name: String, val currency: String, val symbol: String,
    /** Approx retail conversion from USD incl. local taxes/markup (estimate). */
    val rateFromUsd: Double, val stores: List<String>,
)

object Countries {
    val all = listOf(
        Country("NP", "Nepal", "NPR", "Rs.", 148.0, listOf("Daraz Nepal", "Oliz Store", "Fatafat Sewa", "Mobile Pasal")),
        Country("AE", "UAE", "AED", "AED", 3.85, listOf("Amazon.ae", "Noon", "Sharaf DG", "Jumbo")),
        Country("IN", "India", "INR", "₹", 90.0, listOf("Amazon.in", "Flipkart", "Croma", "Reliance Digital")),
        Country("QA", "Qatar", "QAR", "QAR", 3.85, listOf("Jarir Bookstore", "Al Anees", "Starlink", "Lulu Qatar")),
        Country("SA", "Saudi Arabia", "SAR", "SAR", 3.95, listOf("Amazon.sa", "Noon SA", "Jarir", "Extra")),
        Country("MY", "Malaysia", "MYR", "RM", 4.65, listOf("Shopee MY", "Lazada MY", "SenQ", "Machines")),
    )
    fun byCode(code: String): Country = all.firstOrNull { it.code == code } ?: all[1]

    /** Round to a believable retail figure for the currency size. */
    fun convert(usd: Double, c: Country): Long {
        val raw = usd * c.rateFromUsd
        val step = when {
            raw >= 50000 -> 500.0
            raw >= 10000 -> 100.0
            raw >= 1000 -> 10.0
            else -> 1.0
        }
        return (Math.round(raw / step) * step).toLong()
    }

    fun format(amount: Long, c: Country): String {
        val grouped = "%,d".format(amount)
        return if (c.symbol.length <= 2) "${c.symbol}$grouped" else "${c.symbol} $grouped"
    }

    fun priceOf(phone: Phone, c: Country): Long = convert(phone.priceUsd, c)
    fun priceText(phone: Phone, c: Country): String = format(priceOf(phone, c), c)
}

data class NewsSource(val id: String, val name: String, val feedUrl: String, val category: String)

object Sources {
    val all = listOf(
        NewsSource("gsmarena", "GSMArena", "https://www.gsmarena.com/rss-news-reviews.php", "Phones"),
        NewsSource("aa", "Android Authority", "https://www.androidauthority.com/feed/", "Android"),
        NewsSource("g360", "Gadgets 360", "https://feeds.feedburner.com/gadgets360-latest", "Gadgets"),
        NewsSource("verge", "The Verge", "https://www.theverge.com/rss/index.xml", "Tech"),
        NewsSource("tc", "TechCrunch", "https://techcrunch.com/feed/", "AI"),
        NewsSource("9to5", "9to5Google", "https://9to5google.com/feed/", "Android"),
    )
}

data class NewsItem(
    val id: String, val title: String, val summary: String, val body: String,
    val imageUrl: String?, val link: String, val sourceName: String,
    val category: String, val publishedAt: Long,
)

data class Phone(
    val id: String, val name: String, val brand: String, val year: Int,
    val display: String, val chipset: String, val ram: String, val storage: String,
    val cameraMain: String, val cameraUltra: String, val cameraTele: String, val selfie: String,
    val batteryMah: Int, val charging: String, val os: String, val weightG: Int,
    val score: Int, val cameraScore: Int, val displayScore: Int, val batteryScore: Int, val perfScore: Int,
    val priceUsd: Double, val pros: List<String>, val cons: List<String>,
    val upcoming: Boolean = false, val expected: String = "",
    val imageUrl: String? = null,
) {
    val dealPercent: Int get() = 5 + (id.hashCode().mod(16)) // 5..20% seeded deal
    val oldPriceUsd: Double get() = priceUsd * 100.0 / (100 - dealPercent)
}

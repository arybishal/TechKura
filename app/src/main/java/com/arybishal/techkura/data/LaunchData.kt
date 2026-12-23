package com.arybishal.techkura.data

/**
 * Upcoming launches + recently launched in China.
 *
 * Curated snapshot dated 23 Dec 2026 (sources: GSMArena upcoming /
 * news, brand teasers and leak reports). Rumored features are
 * labelled Rumored in the UI and are NOT confirmed specs; expected
 * windows can slip. Live rumour headlines from the news feed are
 * shown alongside in the app. China prices are the China launch
 * price in CNY, labelled as such — never converted or estimated.
 */
data class ChinaLaunch(
    val name: String,
    val brand: String,
    val launched: String,
    val keySpecs: String,
    val chinaPriceCny: Int?,
    val globalNote: String,
)

object LaunchData {
    const val CURATED_DATE = "23 Dec 2026"

    val chinaRecent: List<ChinaLaunch> = listOf(
        ChinaLaunch("Xiaomi 17 Pro Max", "Xiaomi", "Sep 2025 · China",
            "Snapdragon 8 Elite Gen 5 · 6.9\" 120Hz · rear secondary display · 7500mAh · Leica 50MP triple",
            5999, "Global launch expected later; Pro models may stay China-only"),
        ChinaLaunch("Xiaomi 17", "Xiaomi", "Sep 2025 · China",
            "Snapdragon 8 Elite Gen 5 · 6.3\" 120Hz · 7000mAh · Leica 50MP triple",
            4499, "Global version expected"),
        ChinaLaunch("Redmi K90 Pro Max", "Redmi", "Oct 2025 · China",
            "Snapdragon 8 Elite Gen 5 · 6.9\" 120Hz · 7560mAh · 50MP 5x periscope · Bose speakers",
            3999, "May launch globally as Poco F8 Ultra"),
        ChinaLaunch("Vivo X300 Pro", "Vivo", "Oct 2025 · China",
            "Dimensity 9500 · 6.78\" 120Hz · 6510mAh · Zeiss 200MP telephoto",
            5299, "Global launch announced"),
        ChinaLaunch("Vivo X300", "Vivo", "Oct 2025 · China",
            "Dimensity 9500 · 6.31\" 120Hz · 6040mAh · Zeiss 200MP main",
            4399, "Global launch announced"),
        ChinaLaunch("iQOO 15", "iQOO", "Oct 2025 · China",
            "Snapdragon 8 Elite Gen 5 · 6.85\" 144Hz · 7000mAh · 100W charging",
            4199, "Global / India launch followed"),
        ChinaLaunch("Oppo Find X9 Pro", "Oppo", "Oct 2025 · China",
            "Dimensity 9500 · 6.78\" 120Hz · 7500mAh · Hasselblad 200MP telephoto",
            5299, "Global launch announced"),
        ChinaLaunch("Oppo Find X9", "Oppo", "Oct 2025 · China",
            "Dimensity 9500 · 6.59\" 120Hz · 7025mAh · Hasselblad 50MP triple",
            4399, "Global launch announced"),
        ChinaLaunch("OnePlus 15", "OnePlus", "Oct 2025 · China",
            "Snapdragon 8 Elite Gen 5 · 6.78\" 165Hz · 7300mAh · 120W charging",
            3999, "Global launch followed"),
        ChinaLaunch("Honor Magic8 Pro", "Honor", "Oct 2025 · China",
            "Snapdragon 8 Elite Gen 5 · 6.71\" 120Hz · 7200mAh · 200MP telephoto",
            5699, "Global launch expected"),
        ChinaLaunch("Honor Magic8", "Honor", "Oct 2025 · China",
            "Snapdragon 8 Elite Gen 5 · 6.58\" 120Hz · 7000mAh · 50MP triple",
            4499, "Global launch expected"),
        ChinaLaunch("Huawei Mate 80 Pro", "Huawei", "Nov 2025 · China",
            "Kirin 9030 · 6.75\" 120Hz · 5750mAh · 50MP variable aperture · HarmonyOS",
            5999, "China-first; global availability limited, no Google services"),
        ChinaLaunch("Realme GT8 Pro", "Realme", "Oct 2025 · China",
            "Snapdragon 8 Elite Gen 5 · 6.79\" 144Hz · 7000mAh · Ricoh 200MP telephoto",
            3999, "Global launch expected"),
    )

    /** Rumored-feature lines for upcoming phones, by phone id. */
    val rumoredFeatures: Map<String, List<String>> = mapOf(
        "s26u" to listOf(
            "Rumored: Privacy Display that limits side viewing angles",
            "Rumored: 60W wired charging, larger vapour chamber",
            "Rumored: Snapdragon 8 Elite Gen 5, 200MP main camera",
        ),
        "s26" to listOf(
            "Rumored: bigger 6.3\" display, 4300mAh battery",
            "Rumored: Exynos 2600 / Snapdragon 8 Elite Gen 5 by region",
        ),
        "s26p" to listOf(
            "Rumored: slimmer body, 4900mAh battery",
            "Rumored: 50MP triple camera carried over",
        ),
        "zfold8" to listOf(
            "Rumored: wider cover screen, crease-less inner display",
            "Rumored: 200MP main camera, bigger battery",
        ),
        "zflip8" to listOf(
            "Rumored: larger cover display, 50MP main camera",
            "Rumored: Exynos 2600 chip",
        ),
        "ip18pm" to listOf(
            "Rumored: under-display Face ID, smaller Dynamic Island",
            "Rumored: variable-aperture 48MP main camera",
            "Rumored: A20 Pro on 2nm, bigger battery",
        ),
        "ip18p" to listOf(
            "Rumored: under-display Face ID",
            "Rumored: A20 Pro, variable-aperture camera",
        ),
        "ipfold" to listOf(
            "Rumored: Apple's first foldable, ~7.8\" inner display",
            "Rumored: crease-free hinge, Touch ID in power button",
            "Rumored: price around $2,000",
        ),
        "mi17u" to listOf(
            "Rumored: Leica 200MP telephoto with continuous zoom",
            "Rumored: Snapdragon 8 Elite Gen 5, 6000mAh+ battery",
        ),
        "px11p" to listOf(
            "Rumored: Tensor G6 built by TSMC",
            "Rumored: brighter LTPO display, Qi2 magnets",
        ),
        "op15t" to listOf(
            "Rumored: compact 6.3\" flagship body",
            "Rumored: Snapdragon 8 Elite Gen 5, big battery",
        ),
        "honor_m8u" to listOf(
            "Rumored: 200MP telephoto, 7000mAh+ battery",
            "Rumored: Snapdragon 8 Elite Gen 5",
        ),
        "nothing4" to listOf(
            "Rumored: Glyph Matrix display returns, bigger",
            "Rumored: Snapdragon 8-series chip, periscope camera",
        ),
        "poco_f8u" to listOf(
            "Rumored: Snapdragon 8 Elite Gen 5 gaming focus",
            "Rumored: 7500mAh battery, Bose-tuned speakers",
        ),
    )

    fun rumoredFor(phone: Phone): List<String> =
        rumoredFeatures[phone.id] ?: phone.pros
}

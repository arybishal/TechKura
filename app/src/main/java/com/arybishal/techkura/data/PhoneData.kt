package com.arybishal.techkura.data

/**
 * Built-in phone database (seeded, Dec 2026). Specs/scores are curated
 * approximations for comparison; country prices are converted estimates
 * shown with store names + last-updated label in the UI.
 */
object PhoneData {
    private fun p(
        id: String, name: String, brand: String, year: Int, display: String, chipset: String,
        ram: String, storage: String, main: String, ultra: String, tele: String, selfie: String,
        battery: Int, charging: String, os: String, weight: Int,
        score: Int, cam: Int, disp: Int, batt: Int, perf: Int, usd: Double,
        pros: List<String>, cons: List<String>, upcoming: Boolean = false, expected: String = "",
    ) = Phone(id, name, brand, year, display, chipset, ram, storage, main, ultra, tele, selfie,
        battery, charging, os, weight, score, cam, disp, batt, perf, usd, pros, cons, upcoming, expected)

    val all: List<Phone> = listOf(
        p("s25u", "Galaxy S25 Ultra", "Samsung", 2025, "6.9\" QHD+ AMOLED 120Hz", "Snapdragon 8 Elite", "12GB", "256GB–1TB",
            "200MP f/1.7 OIS", "50MP ultrawide", "50MP 5x + 10MP 3x", "12MP", 5000, "45W wired, 15W wireless", "Android 15, One UI 7", 218,
            94, 93, 95, 88, 96, 1299.0, listOf("Best zoom versatility", "S Pen built in", "7 years updates"), listOf("Expensive", "Slow 45W charging")),
        p("ip17pm", "iPhone 17 Pro Max", "Apple", 2025, "6.9\" LTPO OLED 120Hz", "Apple A19 Pro", "12GB", "256GB–2TB",
            "48MP f/1.8 OIS", "48MP ultrawide", "48MP 8x tele", "18MP Center Stage", 5088, "40W wired, 25W MagSafe", "iOS 26", 233,
            95, 95, 96, 92, 97, 1199.0, listOf("Top video quality", "Huge battery life", "Brightest display"), listOf("Heavy", "No USB-C fast data on base cable")),
        p("ip17", "iPhone 17", "Apple", 2025, "6.3\" LTPO OLED 120Hz", "Apple A19", "8GB", "256GB–512GB",
            "48MP f/1.6 OIS", "48MP ultrawide", "—", "18MP Center Stage", 3692, "40W wired, 25W MagSafe", "iOS 26", 177,
            90, 88, 93, 80, 92, 799.0, listOf("120Hz finally standard", "Great cameras", "Light body"), listOf("No telephoto", "USB 2.0 speed")),
        p("px10p", "Pixel 10 Pro", "Google", 2025, "6.3\" LTPO OLED 120Hz", "Tensor G5", "16GB", "128GB–1TB",
            "50MP f/1.7 OIS", "48MP ultrawide", "48MP 5x tele", "42MP", 4870, "30W wired, 15W Qi2", "Android 16", 207,
            91, 94, 92, 84, 85, 999.0, listOf("Best still photos", "Smartest AI features", "7 years updates"), listOf("Tensor slower for gaming", "Slow charging")),
        p("px10", "Pixel 10", "Google", 2025, "6.3\" OLED 120Hz", "Tensor G5", "12GB", "128GB–256GB",
            "48MP f/1.7 OIS", "13MP ultrawide", "10.8MP 5x tele", "10.5MP", 4970, "30W wired, 15W Qi2", "Android 16", 204,
            87, 89, 88, 86, 84, 799.0, listOf("Telephoto at this price", "Clean Android", "Great value"), listOf("Thick bezels", "Average ultrawide")),
        p("mi15u", "Xiaomi 15 Ultra", "Xiaomi", 2025, "6.73\" QHD+ AMOLED 120Hz", "Snapdragon 8 Elite", "16GB", "512GB–1TB",
            "50MP 1-inch f/1.6", "50MP ultrawide", "200MP 4.3x tele", "32MP", 5410, "90W wired, 80W wireless", "Android 15, HyperOS 2", 226,
            93, 96, 94, 87, 96, 1199.0, listOf("Leica camera system", "Huge telephoto sensor", "Fast charging"), listOf("Heavy camera bump", "Software bloat")),
        p("op13", "OnePlus 13", "OnePlus", 2025, "6.82\" QHD+ AMOLED 120Hz", "Snapdragon 8 Elite", "12–16GB", "256GB–512GB",
            "50MP f/1.6 OIS", "50MP ultrawide", "50MP 3x tele", "32MP", 6000, "100W wired, 50W wireless", "Android 15, OxygenOS 15", 213,
            92, 89, 94, 93, 96, 899.0, listOf("6000mAh + 100W", "Flagship speed, lower price", "Great display"), listOf("Cameras behind rivals", "USB 3.2 only on top model")),
        p("vivox200p", "Vivo X200 Pro", "Vivo", 2024, "6.78\" AMOLED 120Hz", "Dimensity 9400", "16GB", "512GB–1TB",
            "50MP f/1.6 OIS", "50MP ultrawide", "200MP 3.7x tele", "32MP", 6000, "90W wired, 30W wireless", "Android 15, Funtouch 15", 228,
            92, 95, 92, 94, 94, 1099.0, listOf("Amazing telephoto", "6000mAh battery", "Zeiss colours"), listOf("Limited availability", "Curved screen")),
        p("honor_m7p", "Honor Magic7 Pro", "Honor", 2025, "6.8\" AMOLED 120Hz", "Snapdragon 8 Elite", "12–16GB", "256GB–1TB",
            "50MP f/1.4–2.0 OIS", "50MP ultrawide", "200MP 3x tele", "50MP + 3D ToF", 5850, "100W wired, 80W wireless", "Android 15, MagicOS 9", 223,
            91, 92, 93, 92, 96, 1099.0, listOf("Face unlock 3D", "Big battery, fast charge", "Bright display"), listOf("Software updates slower", "Heavy")),
        p("nothing3", "Nothing Phone (3)", "Nothing", 2025, "6.67\" AMOLED 120Hz", "Snapdragon 8s Gen 4", "12–16GB", "256GB–512GB",
            "50MP f/1.7 OIS", "50MP ultrawide", "50MP 3x periscope", "50MP", 5150, "65W wired, 15W wireless", "Android 15, Nothing OS 3", 218,
            86, 85, 90, 88, 89, 799.0, listOf("Unique Glyph design", "Clean software", "Periscope camera"), listOf("Chip not full flagship", "Price jumped")),
        p("s25", "Galaxy S25", "Samsung", 2025, "6.2\" AMOLED 120Hz", "Snapdragon 8 Elite", "12GB", "128GB–512GB",
            "50MP f/1.8 OIS", "12MP ultrawide", "10MP 3x tele", "12MP", 4000, "25W wired, 15W wireless", "Android 15, One UI 7", 162,
            88, 87, 91, 78, 95, 799.0, listOf("Compact flagship", "Fast chip", "7 years updates"), listOf("Small battery", "25W charging")),
        p("zfold7", "Galaxy Z Fold7", "Samsung", 2025, "8.0\" foldable AMOLED 120Hz", "Snapdragon 8 Elite", "12–16GB", "256GB–1TB",
            "200MP f/1.7 OIS", "12MP ultrawide", "10MP 3x tele", "10MP", 4400, "25W wired, 15W wireless", "Android 16, One UI 8", 215,
            90, 89, 94, 76, 95, 1999.0, listOf("Thinnest Fold yet", "Huge inner screen", "200MP camera"), listOf("Very expensive", "No S Pen support")),
        p("redmi_n14p", "Redmi Note 14 Pro+", "Xiaomi", 2025, "6.67\" AMOLED 120Hz", "Dimensity 7300 Ultra", "8–12GB", "256GB–512GB",
            "200MP f/1.7 OIS", "8MP ultrawide", "50MP 2.5x tele", "20MP", 5110, "120W wired", "Android 14, HyperOS", 205,
            82, 82, 88, 87, 78, 399.0, listOf("120W charging", "200MP camera", "IP68"), listOf("Weak ultrawide", "Ads in software")),
        p("poco_x7p", "Poco X7 Pro", "Poco", 2025, "6.67\" AMOLED 120Hz", "Dimensity 8400 Ultra", "8–12GB", "256GB–512GB",
            "50MP f/1.5 OIS", "8MP ultrawide", "—", "20MP", 6000, "90W wired", "Android 15, HyperOS 2", 195,
            84, 78, 89, 94, 90, 329.0, listOf("Gaming speed for price", "6000mAh + 90W", "IP68"), listOf("Average cameras", "No wireless charging")),
        p("galaxy_a56", "Galaxy A56", "Samsung", 2025, "6.7\" AMOLED 120Hz", "Exynos 1580", "8–12GB", "128GB–256GB",
            "50MP f/1.8 OIS", "12MP ultrawide", "5MP macro", "12MP", 5000, "45W wired", "Android 15, One UI 7", 198,
            83, 82, 89, 88, 80, 499.0, listOf("6 years updates", "Metal frame, IP67", "Good display"), listOf("No telephoto", "Exynos gaming heat")),
        p("iphone16e", "iPhone 16e", "Apple", 2025, "6.1\" OLED 60Hz", "Apple A18", "8GB", "128GB–512GB",
            "48MP f/1.6 OIS", "—", "—", "12MP", 4005, "20W wired, 7.5W Qi", "iOS 18", 167,
            82, 80, 82, 85, 90, 599.0, listOf("Cheapest new iPhone", "Great battery", "Apple Intelligence"), listOf("60Hz screen", "Single camera, notch")),
        p("realme_gt7", "Realme GT 7", "Realme", 2025, "6.78\" AMOLED 120Hz", "Dimensity 9400e", "12–16GB", "256GB–512GB",
            "50MP f/1.8 OIS", "8MP ultrawide", "50MP 2x tele", "32MP", 7000, "120W wired", "Android 15, Realme UI 6", 206,
            87, 83, 91, 97, 93, 549.0, listOf("7000mAh battery", "120W charging", "Flagship speed"), listOf("Weak ultrawide", "Software bloat")),
        p("iqoo13", "iQOO 13", "iQOO", 2024, "6.82\" AMOLED 144Hz", "Snapdragon 8 Elite", "12–16GB", "256GB–1TB",
            "50MP f/1.9 OIS", "50MP ultrawide", "50MP 2x tele", "32MP", 6150, "120W wired", "Android 15, Funtouch 15", 207,
            89, 85, 93, 94, 96, 749.0, listOf("Gaming beast", "6150mAh + 120W", "144Hz display"), listOf("Cameras mid-tier", "Design plain")),
        p("moto_edge60p", "Motorola Edge 60 Pro", "Motorola", 2025, "6.7\" pOLED 120Hz", "Dimensity 8350", "8–12GB", "256GB–512GB",
            "50MP f/1.8 OIS", "50MP ultrawide", "10MP 3x tele", "50MP", 6000, "90W wired, 15W wireless", "Android 15", 186,
            85, 84, 90, 93, 85, 449.0, listOf("6000mAh, light body", "Clean Android", "Good cameras"), listOf("Update policy short", "Curved edges")),
        p("infinix_n50p", "Infinix Note 50 Pro", "Infinix", 2025, "6.78\" AMOLED 144Hz", "Helio G100", "8–12GB", "256GB", 
            "50MP f/1.9 OIS", "8MP ultrawide", "—", "32MP", 5200, "90W wired, 30W wireless", "Android 15, XOS 15", 198,
            78, 76, 87, 88, 72, 279.0, listOf("Wireless charging cheap", "144Hz AMOLED", "Metal frame"), listOf("Chip is budget", "Software ads")),
        // Latest launched Android flagships (China Oct 2025, global
        // followed) — in Phones list so UAE prices fetch for them too.
        p("op15", "OnePlus 15", "OnePlus", 2025, "6.78\" AMOLED 165Hz", "Snapdragon 8 Elite Gen 5", "12–16GB", "256GB–512GB",
            "50MP OIS", "50MP ultrawide", "50MP 3.5x tele", "32MP", 7300, "120W wired, 50W wireless", "Android 16, OxygenOS 16", 211,
            92, 88, 94, 97, 98, 899.0, listOf("7300mAh + 120W", "165Hz display", "Flagship speed"), listOf("Camera sensors smaller", "No alert slider")),
        p("mi17", "Xiaomi 17", "Xiaomi", 2025, "6.3\" AMOLED 120Hz", "Snapdragon 8 Elite Gen 5", "12–16GB", "256GB–512GB",
            "50MP Leica OIS", "50MP ultrawide", "50MP tele", "50MP", 7000, "100W wired, 50W wireless", "Android 16, HyperOS 3", 191,
            91, 92, 93, 97, 98, 799.0, listOf("7000mAh compact flagship", "Leica cameras"), listOf("Global version later", "Software bloat")),
        p("vivox300p", "Vivo X300 Pro", "Vivo", 2025, "6.78\" AMOLED 120Hz", "Dimensity 9500", "16GB", "256GB–512GB",
            "50MP Zeiss OIS", "50MP ultrawide", "200MP Zeiss tele", "50MP", 6510, "90W wired, 40W wireless", "Android 16, OriginOS 6", 226,
            93, 96, 94, 93, 97, 1099.0, listOf("200MP Zeiss telephoto", "6510mAh battery"), listOf("Limited availability", "Curved screen")),
        p("findx9p", "Oppo Find X9 Pro", "Oppo", 2025, "6.78\" AMOLED 120Hz", "Dimensity 9500", "16GB", "256GB–512GB",
            "50MP Hasselblad OIS", "50MP ultrawide", "200MP Hasselblad tele", "50MP", 7500, "80W wired, 50W wireless", "Android 16, ColorOS 16", 224,
            93, 95, 94, 97, 97, 1099.0, listOf("7500mAh battery", "200MP Hasselblad tele"), listOf("Expensive", "Software bloat")),
        p("iqoo15", "iQOO 15", "iQOO", 2025, "6.85\" AMOLED 144Hz", "Snapdragon 8 Elite Gen 5", "12–16GB", "256GB–1TB",
            "50MP OIS", "50MP ultrawide", "50MP 3x tele", "32MP", 7000, "100W wired, 40W wireless", "Android 16, OriginOS 6", 220,
            91, 87, 94, 96, 98, 749.0, listOf("Gaming flagship speed", "7000mAh + 100W"), listOf("Cameras mid-tier", "Design plain")),
        p("honor_m8p", "Honor Magic8 Pro", "Honor", 2025, "6.71\" AMOLED 120Hz", "Snapdragon 8 Elite Gen 5", "12–16GB", "256GB–1TB",
            "50MP OIS", "50MP ultrawide", "200MP tele", "50MP + 3D ToF", 7200, "100W wired, 80W wireless", "Android 16, MagicOS 10", 213,
            92, 93, 94, 96, 98, 1099.0, listOf("7200mAh battery", "200MP telephoto", "3D face unlock"), listOf("Software updates slower", "Expensive")),
        p("realme_gt8p", "Realme GT8 Pro", "Realme", 2025, "6.79\" AMOLED 144Hz", "Snapdragon 8 Elite Gen 5", "12–16GB", "256GB–512GB",
            "50MP Ricoh OIS", "50MP ultrawide", "200MP Ricoh tele", "32MP", 7000, "120W wired, 50W wireless", "Android 16, Realme UI 7", 214,
            90, 92, 94, 96, 98, 749.0, listOf("7000mAh + 120W", "200MP Ricoh tele"), listOf("Software bloat", "Limited availability")),
        // Upcoming / rumoured (curated 23 Dec 2026; rumored features
        // in LaunchData, labelled Rumored in UI — not confirmed specs)
        p("s26u", "Galaxy S26 Ultra", "Samsung", 2026, "6.9\" QHD+ AMOLED 120Hz (expected)", "Snapdragon 8 Elite Gen 5 (expected)", "12–16GB", "256GB–1TB",
            "200MP (expected)", "50MP ultrawide", "50MP 5x tele", "12MP", 5000, "60W wired (rumoured)", "Android 16, One UI 8.5", 214,
            95, 94, 96, 89, 98, 1299.0, listOf("Privacy display rumoured", "Faster charging expected"), listOf("Not launched yet"), upcoming = true, expected = "Expected Feb 2026"),
        p("s26", "Galaxy S26", "Samsung", 2026, "6.3\" AMOLED 120Hz (expected)", "Exynos 2600 / Snapdragon 8 Elite Gen 5 (expected)", "12GB", "128GB–512GB",
            "50MP (expected)", "12MP ultrawide", "10MP 3x tele", "12MP", 4300, "25W wired (expected)", "Android 16, One UI 8.5", 167,
            89, 87, 92, 82, 96, 799.0, listOf("Bigger display + battery rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected Feb 2026"),
        p("s26p", "Galaxy S26+", "Samsung", 2026, "6.7\" QHD+ AMOLED 120Hz (expected)", "Exynos 2600 / Snapdragon 8 Elite Gen 5 (expected)", "12GB", "256GB–512GB",
            "50MP (expected)", "12MP ultrawide", "10MP 3x tele", "12MP", 4900, "45W wired (expected)", "Android 16, One UI 8.5", 190,
            90, 88, 94, 86, 96, 999.0, listOf("Slimmer body rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected Feb 2026"),
        p("mi17u", "Xiaomi 17 Ultra", "Xiaomi", 2026, "6.8\" AMOLED 120Hz (expected)", "Snapdragon 8 Elite Gen 5 (expected)", "16GB", "512GB–1TB",
            "50MP 1-inch Leica (expected)", "50MP ultrawide", "200MP tele (rumoured)", "32MP", 6000, "100W wired (expected)", "Android 16, HyperOS 3", 224,
            94, 97, 95, 92, 98, 1299.0, listOf("Leica continuous-zoom telephoto rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected Dec 2025 – Jan 2026"),
        p("op15t", "OnePlus 15T", "OnePlus", 2026, "6.3\" AMOLED 120Hz (expected)", "Snapdragon 8 Elite Gen 5 (expected)", "12–16GB", "256GB–512GB",
            "50MP (expected)", "50MP ultrawide", "50MP tele (rumoured)", "32MP", 6500, "100W wired (expected)", "Android 16, OxygenOS 16", 190,
            90, 87, 92, 93, 97, 699.0, listOf("Compact flagship rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected early 2026"),
        p("honor_m8u", "Honor Magic8 Ultra", "Honor", 2026, "6.8\" AMOLED 120Hz (expected)", "Snapdragon 8 Elite Gen 5 (expected)", "16GB", "512GB–1TB",
            "50MP (expected)", "50MP ultrawide", "200MP tele (rumoured)", "50MP + 3D ToF", 7000, "100W wired (expected)", "Android 16, MagicOS 10", 225,
            93, 94, 94, 95, 98, 1299.0, listOf("200MP telephoto rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected early 2026"),
        p("poco_f8u", "Poco F8 Ultra", "Poco", 2026, "6.9\" AMOLED 120Hz (expected)", "Snapdragon 8 Elite Gen 5 (expected)", "12–16GB", "256GB–512GB",
            "50MP (expected)", "50MP ultrawide", "50MP 5x tele (rumoured)", "32MP", 7560, "100W wired (expected)", "Android 16, HyperOS 3", 218,
            90, 86, 93, 96, 98, 599.0, listOf("Gaming flagship value expected"), listOf("Not launched yet"), upcoming = true, expected = "Expected early 2026"),
        p("nothing4", "Nothing Phone (4)", "Nothing", 2026, "6.7\" AMOLED 120Hz (expected)", "Snapdragon 8s Gen 5 (expected)", "12–16GB", "256GB–512GB",
            "50MP (expected)", "50MP ultrawide", "50MP periscope (rumoured)", "50MP", 5500, "65W wired (expected)", "Android 16, Nothing OS 4", 215,
            87, 86, 91, 90, 91, 799.0, listOf("Glyph Matrix returns rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected mid 2026"),
        p("zfold8", "Galaxy Z Fold8", "Samsung", 2026, "8.0\" foldable AMOLED 120Hz (expected)", "Snapdragon 8 Elite Gen 5 (expected)", "12–16GB", "256GB–1TB",
            "200MP (expected)", "12MP ultrawide", "10MP 3x tele", "10MP", 5000, "45W wired (rumoured)", "Android 17, One UI 9", 210,
            91, 90, 95, 82, 97, 1999.0, listOf("Crease-less display rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected Jul 2026"),
        p("zflip8", "Galaxy Z Flip8", "Samsung", 2026, "6.9\" foldable AMOLED 120Hz (expected)", "Exynos 2600 (expected)", "12GB", "256GB–512GB",
            "50MP (expected)", "12MP ultrawide", "—", "10MP", 4500, "25W wired (expected)", "Android 17, One UI 9", 180,
            87, 85, 92, 80, 93, 1099.0, listOf("Bigger cover screen rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected Jul 2026"),
        p("px11p", "Pixel 11 Pro", "Google", 2026, "6.3\" LTPO OLED 120Hz (expected)", "Tensor G6 (expected)", "16GB", "128GB–1TB",
            "50MP (expected)", "48MP ultrawide", "48MP 5x tele", "42MP", 5000, "30W wired, Qi2 (expected)", "Android 17", 205,
            92, 95, 93, 86, 88, 999.0, listOf("Tensor G6 by TSMC rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected Aug 2026"),
        p("ip18p", "iPhone 18 Pro", "Apple", 2026, "6.3\" LTPO OLED 120Hz (expected)", "Apple A20 Pro (expected)", "12GB", "256GB–1TB",
            "48MP variable aperture (rumoured)", "48MP ultrawide", "48MP tele", "18MP", 4200, "40W wired (expected)", "iOS 27", 205,
            95, 95, 96, 88, 98, 1099.0, listOf("Under-display Face ID rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected Sep 2026"),
        p("ip18pm", "iPhone 18 Pro Max", "Apple", 2026, "6.9\" LTPO OLED 120Hz (expected)", "Apple A20 Pro (expected)", "12GB", "256GB–2TB",
            "48MP variable aperture (rumoured)", "48MP ultrawide", "48MP tele", "18MP", 5200, "40W wired (expected)", "iOS 27", 230,
            96, 96, 96, 93, 98, 1199.0, listOf("Under-display Face ID rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected Sep 2026"),
        p("ipfold", "iPhone Fold", "Apple", 2026, "7.8\" foldable OLED (rumoured)", "Apple A20 Pro (expected)", "12GB", "256GB–1TB",
            "48MP dual (rumoured)", "—", "—", "18MP", 5400, "40W wired (expected)", "iOS 27", 260,
            93, 90, 95, 85, 98, 1999.0, listOf("Apple's first foldable rumoured"), listOf("Not launched yet"), upcoming = true, expected = "Expected Sep 2026 (rumoured)"),
    )

    /** Extra full-info fields derived from the curated strings above plus a
     *  small verified table. Anything not known stays absent -> UI "—". */
    private val knownExtra: Map<String, Map<String, String>> = mapOf(
        // Verified from the live GSMArena spec page on 2026-12-22.
        "s25u" to mapOf(
            "dimensions" to "162.8 x 77.6 x 8.2 mm",
            "build" to "Glass front (Gorilla Armor 2), glass back (Gorilla Glass Victus 2), titanium frame",
            "ipRating" to "IP68 dust tight and water resistant (1.5m, 30 min)",
            "sim" to "Nano-SIM + eSIM (max 2 at a time)",
            "displayResolution" to "1440 x 3120 pixels (~498 ppi)",
            "brightness" to "2600 nits (peak)",
            "protection" to "Corning Gorilla Armor 2, DX anti-reflective coating",
            "cpu" to "Octa-core (2x4.47 GHz Oryon V2 + 6x3.53 GHz Oryon V2)",
            "gpu" to "Adreno 830",
            "cardSlot" to "No",
            "video" to "8K@24/30fps, 4K@30/60/120fps, 10-bit HDR",
            "batteryType" to "Li-Ion 5000 mAh",
            "network" to "GSM / CDMA / HSPA / EVDO / LTE / 5G",
            "wifi" to "Wi-Fi 802.11 a/b/g/n/ac/6e/7, tri-band",
            "bluetooth" to "5.4, A2DP, LE",
            "nfc" to "Yes",
            "usb" to "USB Type-C 3.2, DisplayPort 1.2, OTG",
            "jack" to "No",
            "speakers" to "Yes, with stereo speakers",
            "updates" to "7 major OS updates",
        ),
    )

    private fun enrich(phone: Phone): Phone {
        val extra = mutableMapOf<String, String>()
        Regex("""(\d{2,3})Hz""").find(phone.display)
            ?.let { extra["refreshRate"] = "${it.groupValues[1]}Hz" }
        when {
            "QHD" in phone.display -> extra["displayResolution"] = "QHD+"
            "FHD" in phone.display -> extra["displayResolution"] = "FHD+"
        }
        Regex("""([\d.]+W[^,]*(?:wireless|MagSafe|Qi)[^,]*)""", RegexOption.IGNORE_CASE)
            .find(phone.charging)?.let { extra["wirelessCharging"] = it.groupValues[1].trim() }
        phone.pros.firstOrNull { it.contains("years updates", true) }
            ?.let { extra["updates"] = it }
        (phone.pros + phone.cons).firstNotNullOfOrNull {
            Regex("""IP\d{2}""").find(it)?.value
        }?.let { extra["ipRating"] = it }
        extra.putAll(knownExtra[phone.id] ?: emptyMap())
        return phone.copy(extra = extra)
    }

    val enriched: List<Phone> by lazy { all.map { enrich(it) } }

    fun byId(id: String): Phone? = enriched.firstOrNull { it.id == id }
    val brands: List<String> get() = all.map { it.brand }.distinct().sorted()
}

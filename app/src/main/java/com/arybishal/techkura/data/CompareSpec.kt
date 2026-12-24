package com.arybishal.techkura.data

/**
 * Full device-information compare: grouped sections/rows at GSMArena depth
 * (structure reference only; TechKura's own UI). Winner marks on numeric
 * rows only, and only when both sides have real data. Unknown = "—".
 */
object CompareSpec {
    data class Row(val label: String, val va: String, val vb: String, val winner: Int = 0)
    data class Section(val title: String, val rows: List<Row>)

    private fun num(s: String, regex: Regex): Double? =
        regex.find(s)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()

    private fun higher(a: Double?, b: Double?): Int = when {
        a == null || b == null || a == b -> 0
        a > b -> 1
        else -> 2
    }
    private fun lower(a: Double?, b: Double?): Int = when {
        a == null || b == null || a == b -> 0
        a < b -> 1
        else -> 2
    }
    private fun scoreWinner(a: Int, b: Int): Int =
        if (a <= 0 || b <= 0 || a == b) 0 else if (a > b) 1 else 2
    private fun scoreText(s: Int): String = if (s > 0) "$s" else "—"

    fun sections(a: Phone, b: Phone, priceA: String, priceB: String): List<Section> {
        fun row(label: String, va: String, vb: String, winner: Int = 0) =
            Row(label, va.ifBlank { "—" }, vb.ifBlank { "—" }, winner)
        fun extra(label: String, key: String) = row(label, a.spec(key), b.spec(key))
        val mp = Regex("""(\d+(?:\.\d+)?)\s*MP""")
        val hz = Regex("""(\d{2,3})\s*Hz""")
        val nits = Regex("""(\d{3,5})\s*nits""")
        val watts = Regex("""(\d+(?:\.\d+)?)\s*W""")
        val inches = Regex("""(\d+(?:\.\d+)?)\s*(?:"|inches|inch)""")
        val ramGb = Regex("""(\d+)\s*GB""")
        fun storageGb(s: String): Double? =
            Regex("""(\d+(?:\.\d+)?)\s*(TB|GB)""").findAll(s).maxOfOrNull {
                val v = it.groupValues[1].toDouble()
                if (it.groupValues[2] == "TB") v * 1024 else v
            }
        return normalize(listOf(
            Section("Scores", listOf(
                row("Overall score", scoreText(a.score), scoreText(b.score), scoreWinner(a.score, b.score)),
                row("Camera score", scoreText(a.cameraScore), scoreText(b.cameraScore), scoreWinner(a.cameraScore, b.cameraScore)),
                row("Display score", scoreText(a.displayScore), scoreText(b.displayScore), scoreWinner(a.displayScore, b.displayScore)),
                row("Performance score", scoreText(a.perfScore), scoreText(b.perfScore), scoreWinner(a.perfScore, b.perfScore)),
                row("Battery score", scoreText(a.batteryScore), scoreText(b.batteryScore), scoreWinner(a.batteryScore, b.batteryScore)),
            )),
            Section("Network", listOf(
                extra("Technology", "network"),
                extra("5G bands", "bands5g"),
            )),
            Section("Launch", listOf(
                row("Announced", a.spec("announced").takeIf { it != "—" } ?: a.year.toString(),
                    b.spec("announced").takeIf { it != "—" } ?: b.year.toString()),
                row("Status", a.spec("status").takeIf { it != "—" }
                        ?: if (a.upcoming) a.expected else "Available",
                    b.spec("status").takeIf { it != "—" }
                        ?: if (b.upcoming) b.expected else "Available"),
            )),
            Section("Body", listOf(
                extra("Dimensions", "dimensions"),
                row("Weight", if (a.weightG > 0) "${a.weightG} g" else "—",
                    if (b.weightG > 0) "${b.weightG} g" else "—",
                    lower(a.weightG.takeIf { it > 0 }?.toDouble(),
                        b.weightG.takeIf { it > 0 }?.toDouble())),
                extra("Build", "build"),
                extra("SIM", "sim"),
                extra("IP rating", "ipRating"),
            )),
            Section("Display", listOf(
                row("Type / size", a.display, b.display,
                    higher(num(a.display, inches), num(b.display, inches))),
                extra("Resolution", "displayResolution"),
                row("Refresh rate", a.spec("refreshRate"), b.spec("refreshRate"),
                    higher(num(a.spec("refreshRate") + a.display, hz),
                        num(b.spec("refreshRate") + b.display, hz))),
                row("Brightness", a.spec("brightness"), b.spec("brightness"),
                    higher(num(a.spec("brightness"), nits), num(b.spec("brightness"), nits))),
                extra("Protection", "protection"),
            )),
            Section("Platform", listOf(
                row("OS", a.os, b.os),
                extra("Software updates", "updates"),
                row("Chipset", a.chipset, b.chipset),
                extra("CPU", "cpu"),
                extra("GPU", "gpu"),
            )),
            Section("Memory", listOf(
                extra("Card slot", "cardSlot"),
                row("RAM", a.ram, b.ram,
                    higher(ramGb.findAll(a.ram).maxOfOrNull { it.groupValues[1].toDouble() },
                        ramGb.findAll(b.ram).maxOfOrNull { it.groupValues[1].toDouble() })),
                row("Storage", a.storage, b.storage,
                    higher(storageGb(a.storage), storageGb(b.storage))),
            )),
            Section("Main Camera", listOf(
                row("Main", a.cameraMain, b.cameraMain,
                    higher(num(a.cameraMain, mp), num(b.cameraMain, mp))),
                row("Ultrawide", a.cameraUltra, b.cameraUltra,
                    higher(num(a.cameraUltra, mp), num(b.cameraUltra, mp))),
                row("Telephoto", a.cameraTele, b.cameraTele,
                    higher(num(a.cameraTele, mp), num(b.cameraTele, mp))),
                extra("Features", "cameraFeatures"),
                extra("Video", "video"),
            )),
            Section("Selfie Camera", listOf(
                row("Selfie", a.selfie, b.selfie,
                    higher(num(a.selfie, mp), num(b.selfie, mp))),
                extra("Video", "selfieVideo"),
            )),
            Section("Sound", listOf(
                extra("Loudspeaker", "speakers"),
                extra("3.5mm jack", "jack"),
            )),
            Section("Comms", listOf(
                extra("WLAN", "wifi"),
                extra("Bluetooth", "bluetooth"),
                extra("Positioning", "positioning"),
                extra("NFC", "nfc"),
                extra("Radio", "radio"),
                extra("USB", "usb"),
            )),
            Section("Features", listOf(
                extra("Sensors", "sensors"),
            )),
            Section("Battery", listOf(
                row("Capacity", if (a.batteryMah > 0) "${a.batteryMah} mAh" else "—",
                    if (b.batteryMah > 0) "${b.batteryMah} mAh" else "—",
                    higher(a.batteryMah.takeIf { it > 0 }?.toDouble(),
                        b.batteryMah.takeIf { it > 0 }?.toDouble())),
                extra("Type", "batteryType"),
                row("Charging", a.charging, b.charging,
                    higher(num(a.charging, watts), num(b.charging, watts))),
                extra("Wireless charging", "wirelessCharging"),
            )),
            Section("Misc", listOf(
                extra("Colors", "colors"),
                // Exact noon / Amazon.ae AED price only; winner only
                // when both sides have a real store price.
                row("Price (noon / Amazon.ae)", priceA, priceB,
                    lower(
                        Regex("AED\\s*([\\d,]+)").find(priceA)
                            ?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull(),
                        Regex("AED\\s*([\\d,]+)").find(priceB)
                            ?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull(),
                    )),
            )),
        ))
    }


    private fun clean(v: String): String =
        v.replace(Regex("\\s+"), " ").trim().ifBlank { "\u2014" }

    /**
     * Data hygiene for the grid (v1.4.4): merge sections that share a
     * title (parser duplicates), drop rows with no label or no data on
     * either side, de-duplicate repeated labels inside a section
     * (keeping the first row that has real data), collapse stray
     * whitespace/newlines in values, drop empty sections.
     */
    fun normalize(sections: List<Section>): List<Section> {
        val titles = LinkedHashMap<String, String>()
        val merged = LinkedHashMap<String, MutableList<Row>>()
        for (s in sections) {
            val title = s.title.replace(Regex("\\s+"), " ").trim()
            if (title.isBlank()) continue
            titles.putIfAbsent(title.lowercase(), title)
            merged.getOrPut(title.lowercase()) { mutableListOf() } += s.rows
        }
        return merged.entries.mapNotNull { (key, rows) ->
            val byLabel = LinkedHashMap<String, Row>()
            for (r in rows) {
                val label = r.label.replace(Regex("\\s+"), " ").trim()
                val va = clean(r.va); val vb = clean(r.vb)
                if (label.isBlank()) continue
                if (va == "\u2014" && vb == "\u2014") continue
                val row = Row(label, va, vb, r.winner)
                val prev = byLabel[label.lowercase()]
                if (prev == null ||
                    (prev.va == "\u2014" && prev.vb == "\u2014")) {
                    byLabel[label.lowercase()] = row
                }
            }
            if (byLabel.isEmpty()) null
            else Section(titles[key] ?: key,
                byLabel.values.toList())
        }
    }

    /** Rows where the two phones actually differ (for Differences-only view). */
    fun differences(sections: List<Section>): List<Section> =
        normalize(sections).map { s -> s.copy(rows = s.rows.filter { it.va != it.vb }) }
            .filter { it.rows.isNotEmpty() }
}

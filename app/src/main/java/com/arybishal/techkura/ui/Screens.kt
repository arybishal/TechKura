package com.arybishal.techkura.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.arybishal.techkura.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.pow

private fun todayLabel(): String =
    SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date())

@Composable
fun PhonesScreen(state: AppState, deviceSpecMode: Boolean = false) {
    var query by remember { mutableStateOf(state.phonesQuery) }
    var brand by remember { mutableStateOf(state.phonesBrand) }
    var sort by remember { mutableStateOf(state.phonesSort) }
    var fetching by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // Built-in + web-fetched phones, both cached on-device for offline use.
    val allPhones = remember(state.webPhones) {
        PhoneData.enriched + state.webPhones.values
    }
    val brands = remember(allPhones) {
        listOf("All") + allPhones.map { it.brand }.distinct().sorted()
    }
    // Remembered so scrolling / price landings don't rebuild the list
    // every frame (Phones glitch fix). Price sorts re-run when the
    // offers of listed phones change.
    val priceKey = if (sort.startsWith("Price")) {
        allPhones.joinToString(",") {
            "${it.id}:${state.storePrices[it.id]?.minOfOrNull { o -> o.priceAed } ?: ""}"
        }
    } else ""
    val list = remember(allPhones, brand, query, sort, priceKey) {
        val filtered = allPhones.filter {
            (brand == "All" || it.brand == brand) &&
                (query.isBlank() || it.name.contains(query, true) ||
                    it.brand.contains(query, true) ||
                    it.chipset.contains(query, true))
        }
        when (sort) {
            "Price ↑" -> filtered.sortedBy {
                state.bestOffer(it)?.priceAed ?: Double.MAX_VALUE }
            "Price ↓" -> filtered.sortedByDescending {
                state.bestOffer(it)?.priceAed ?: 0.0 }
            "Camera" -> filtered.sortedByDescending { it.cameraScore }
            "Battery" -> filtered.sortedByDescending { it.batteryMah }
            else -> filtered.sortedByDescending { it.score }
        }
    }
    // Auto-fetch exact prices for ALL phones in the list, progressive
    // (v1.4.5: was top-24 only, latest phones below never fetched).
    val listIds = remember(list) { list.map { it.id } }
    LaunchedEffect(listIds) { state.ensurePrices(list) }
    Column(Modifier.fillMaxSize()) {
        if (deviceSpecMode) ScreenTopBar(state, "Device Specification")
        OutlinedTextField(
            value = query, onValueChange = { query = it; state.phonesQuery = it; fetchError = null },
            placeholder = { Text("Search phones, brands, chips…") },
            leadingIcon = { Icon(Icons.Search, null, tint = TK.Muted) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TK.Navy, unfocusedBorderColor = TK.Hairline,
                focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
            shape = RoundedCornerShape(10.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(brands) { b ->
                val sel = b == brand
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (sel) TK.Navy else Color.White)
                    .clickable { brand = b; state.phonesBrand = b }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(b, color = if (sel) Color.White else TK.Ink, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("Score", "Camera", "Battery", "Price ↑", "Price ↓")) { s ->
                val sel = s == sort
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (sel) TK.Red else TK.ChipBg)
                    .clickable { sort = s; state.phonesSort = s }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(s, color = if (sel) Color.White else TK.Ink, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text("${list.size} phones · exact prices from noon / Amazon.ae (AED) · " +
            "specs saved offline",
            style = MaterialTheme.typography.bodySmall, color = TK.Muted,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        if (query.isNotBlank()) {
            Button(onClick = {
                fetching = true; fetchError = null
                scope.launch {
                    val phone = withContext(Dispatchers.IO) { WebPhone.fetch(query) }
                    fetching = false
                    if (phone != null) {
                        state.rememberWebPhone(phone)
                        state.push(Overlay.PhoneDetail(phone.id))
                    } else {
                        fetchError = "Couldn't fetch \"$query\" from the web. " +
                            "Check the name and internet, then try again."
                    }
                }
            }, enabled = !fetching,
                colors = ButtonDefaults.buttonColors(containerColor = TK.Red),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(46.dp)) {
                Text(if (fetching) "Fetching live data…" else "Fetch \"$query\" from web")
            }
            fetchError?.let {
                Text(it, color = TK.Red, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
        }
        LazyColumn(Modifier.fillMaxSize(),
            state = if (deviceSpecMode) state.specsList else state.phonesList) {
            if (query.isBlank() && brand == "All") {
                item(key = "upcoming") { UpcomingLaunchesSection(state) }
                item(key = "china") { ChinaLaunchesSection(state) }
                item(key = "all-phones") { SectionHeader("All Phones") }
            }
            items(list, key = { it.id }, contentType = { "phone" }) { phone ->
                PhoneRow(state, phone)
            }
        }
    }
}

@Composable
fun PhoneRow(state: AppState, phone: Phone) {
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().background(Color.White)
        .clickable { state.push(Overlay.PhoneDetail(phone.id)) }
        .padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (phone.imageUrl != null) {
            NetImage(phone.imageUrl, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)))
        } else {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(TK.ChipBg),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Phone, null, tint = TK.Navy, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EllipsisText(phone.name, MaterialTheme.typography.titleMedium, 1)
                if (phone.upcoming) {
                    Spacer(Modifier.width(8.dp))
                    Text("SOON", style = MaterialTheme.typography.labelSmall, color = TK.Red)
                }
            }
            Text("${phone.display} · ${phone.chipset}", style = MaterialTheme.typography.bodySmall,
                color = TK.Muted, maxLines = 1)
            Text("${phone.cameraMain} · ${phone.batteryMah}mAh",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(24.dp)) {
                Text(phonePriceText(state, phone), color = TK.Red,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Spacer(Modifier.width(10.dp))
                val inCompare = phone.id in state.compareIds
                Text(if (inCompare) "✓ Comparing" else "+ Compare",
                    color = if (inCompare) TK.Green else TK.Navy,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clickable { state.toggleCompare(phone.id) }.padding(4.dp))
                Spacer(Modifier.width(6.dp))
                if (!phone.upcoming && state.bestOffer(phone) == null &&
                    phone.id !in state.priceLoadingIds) {
                    Text("↻ Refresh price", color = TK.Navy,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clickable {
                            scope.launch {
                                state.ensurePrices(listOf(phone), force = true)
                            }
                        }.padding(4.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (phone.id in state.watchIds) "★ Watching" else "☆ Watch",
                    color = if (phone.id in state.watchIds) TK.Amber else TK.Muted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clickable { state.toggleWatch(phone.id) }.padding(4.dp))
            }
        }
        if (phone.score > 0) ScoreBadge(phone.score)
    }
    Hairline()
}

@Composable
fun SpecRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TK.Muted,
            modifier = Modifier.width(130.dp))
        SelectionContainer(Modifier.weight(1f)) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = TK.Ink)
        }
    }
    Hairline()
}

@Composable
fun PhoneDetailScreen(state: AppState, id: String) {
    val phone = state.phoneById(id) ?: run { state.popOverlay(); return }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(phone.id) { state.ensurePrices(listOf(phone)) }
    Column(Modifier.fillMaxSize().background(TK.Bg)) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.popOverlay() }) { Icon(Icons.Back, "Back", tint = TK.Ink) }
            Text(phone.brand, style = MaterialTheme.typography.titleSmall, color = TK.Navy,
                modifier = Modifier.weight(1f))
            IconButton(onClick = { state.toggleWatch(phone.id) }) {
                Icon(Icons.Bell, "Watch price", tint = if (phone.id in state.watchIds) TK.Red else TK.Muted)
            }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT,
                        "${phone.name} — ${phonePriceText(state, phone)} (TechKura)")
                }
                context.startActivity(Intent.createChooser(send, "Share phone"))
            }) { Icon(Icons.Share, "Share", tint = TK.Muted) }
        }
        Hairline()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(Modifier.background(Color.White).padding(18.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text("${phone.brand.uppercase()} · ${phone.year}${if (phone.upcoming) " · " + phone.expected.uppercase() else ""}",
                            style = MaterialTheme.typography.labelSmall, color = TK.Red)
                        Spacer(Modifier.height(6.dp))
                        Text(phone.name, style = MaterialTheme.typography.headlineMedium, color = TK.Ink)
                        Spacer(Modifier.height(6.dp))
                        Text(phonePriceText(state, phone), color = TK.Red,
                            style = MaterialTheme.typography.titleLarge)
                        Text(priceCheckedLabel(state, phone) +
                            if (phone.isWebFetched) " · specs fetched from web, saved offline" else "",
                            style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    }
                    if (phone.imageUrl != null) {
                        NetImage(phone.imageUrl,
                            Modifier.size(92.dp).clip(RoundedCornerShape(10.dp)))
                        Spacer(Modifier.width(12.dp))
                    }
                    if (phone.score > 0) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ScoreBadge(phone.score)
                            Text("SCORE", style = MaterialTheme.typography.labelSmall, color = TK.Muted)
                        }
                    }
                }
                if (phone.score > 0) {
                    Spacer(Modifier.height(16.dp))
                    ScoreBar("Camera", phone.cameraScore)
                    Spacer(Modifier.height(10.dp))
                    ScoreBar("Display", phone.displayScore)
                    Spacer(Modifier.height(10.dp))
                    ScoreBar("Performance", phone.perfScore)
                    Spacer(Modifier.height(10.dp))
                    ScoreBar("Battery", phone.batteryScore)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = {
                        // Jump into Compare with this phone preselected.
                        state.compareIds = listOf(phone.id) +
                            state.compareIds.filter { it != phone.id }.take(1)
                        state.goTab(Tab.Compare)
                    }, colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                        shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Compare")
                    }
                    OutlinedButton(onClick = { state.addMyDevice(phone) },
                        shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f).height(48.dp)) {
                        Text(
                            if (state.myDevices.any { it.phone.id == phone.id })
                                "In My Devices ✓" else "Add to My Devices",
                            color = TK.Navy)
                    }
                }
            }
            if (phone.upcoming) {
                SectionHeader("Rumored Features — Not Confirmed")
                Column(Modifier.background(Color.White).padding(16.dp)) {
                    LaunchData.rumoredFor(phone).forEach { line ->
                        Text("•  ${line.removePrefix("Rumored: ")}",
                            color = TK.Ink,
                            style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                    }
                    Text("Expected: ${phone.expected} · curated " +
                        "${LaunchData.CURATED_DATE} from GSMArena upcoming / " +
                        "leak reports. Specs below are expected, not final.",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
            }
            SectionHeader("Pros & Cons")
            Column(Modifier.background(Color.White).padding(16.dp)) {
                phone.pros.forEach { Text("✓  $it", color = TK.Green, style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(6.dp))
                phone.cons.forEach { Text("✕  $it", color = TK.Red, style = MaterialTheme.typography.bodyMedium) }
            }
            SectionHeader("Exact Price — noon / Amazon.ae")
            Column(Modifier.background(Color.White)) {
                val offers = state.storePrices[phone.id].orEmpty()
                    .sortedBy { it.priceAed }
                if (phone.upcoming) {
                    Text("Not launched yet (${phone.expected}). Exact noon / " +
                        "Amazon.ae price will appear here after launch — " +
                        "no estimated price is shown.",
                        color = TK.Muted, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp))
                } else if (offers.isEmpty()) {
                    val attempt = state.priceAttemptAt[phone.id] ?: 0L
                    Text(
                        if (phone.id in state.priceLoadingIds)
                            "Checking noon + Amazon.ae now…"
                        else "Price unavailable" +
                            if (attempt > 0) " — checked " + SimpleDateFormat(
                                "d MMM HH:mm", Locale.ENGLISH).format(Date(attempt)) +
                                ", still not found. Tap Refresh price to force-check online."
                            else " — tap Refresh price to force-check noon + Amazon.ae online." +
                                " TechKura shows only exact store prices, never estimates.",
                        color = TK.Muted, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp))
                } else {
                    offers.forEach { offer ->
                        Row(Modifier.fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(offer.store, style = MaterialTheme.typography.titleSmall,
                                    color = TK.Ink)
                                EllipsisText(offer.title,
                                    MaterialTheme.typography.bodySmall, 2, TK.Muted)
                                Text("Checked " + SimpleDateFormat(
                                    "d MMM HH:mm", Locale.ENGLISH)
                                    .format(Date(offer.checkedAt)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TK.Muted)
                            }
                            Text(offer.priceText, fontWeight = FontWeight.ExtraBold,
                                color = TK.Red)
                            Spacer(Modifier.width(12.dp))
                            Button(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                    Uri.parse(offer.url)))
                            }, colors = ButtonDefaults.buttonColors(containerColor = TK.Red),
                                shape = RoundedCornerShape(8.dp)) { Text("Buy") }
                        }
                        Hairline()
                    }
                }
                // Price-check debug line: per-store outcome + time, so a
                // screenshot shows blocked vs no-match vs found.
                val statuses = state.priceStatus[phone.id].orEmpty()
                if (!phone.upcoming && statuses.isNotEmpty()) {
                    val attempt = state.priceAttemptAt[phone.id] ?: 0L
                    SelectionContainer {
                        Text(
                            "Price check · " +
                                statuses.joinToString(" · ") { it.label } +
                                if (attempt > 0) " · " + SimpleDateFormat(
                                    "d MMM HH:mm", Locale.ENGLISH)
                                    .format(Date(attempt)) else "",
                            color = TK.Muted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(
                                horizontal = 16.dp, vertical = 4.dp))
                    }
                }
                if (!phone.upcoming) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                                StorePrice.noonSearchUrl(StorePrice.queryFor(phone)))))
                        }, shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)) {
                            Text("Search noon", color = TK.Navy)
                        }
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                                StorePrice.amazonSearchUrl(StorePrice.queryFor(phone)))))
                        }, shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)) {
                            Text("Search Amazon.ae", color = TK.Navy)
                        }
                        OutlinedButton(onClick = {
                            scope.launch { state.ensurePrices(listOf(phone), force = true) }
                        }, enabled = phone.id !in state.priceLoadingIds,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)) {
                            Text(if (phone.id in state.priceLoadingIds)
                                    "Checking…" else "↻ Refresh price",
                                color = TK.Navy)
                        }
                    }
                }
            }
            SectionHeader("Device Specification — Full")
            SpecSections(
                CompareSpec.sections(phone, phone,
                    phonePriceText(state, phone), phonePriceText(state, phone)),
                phone.name, null)
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
fun DealsScreen(state: AppState) {
    val context = LocalContext.current
    val phones = PhoneData.enriched.filter { !it.upcoming }
    LaunchedEffect(Unit) { state.ensurePrices(phones) }
    val priced = phones.mapNotNull { phone ->
        state.bestOffer(phone)?.let { phone to it }
    }.sortedBy { it.second.priceAed }
    LazyColumn(Modifier.fillMaxSize(), state = state.dealsList) {
        item { SectionHeader("Exact Prices — noon / Amazon.ae") }
        if (state.pricesLoading) {
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = TK.Navy,
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Checking exact prices on noon / Amazon.ae…",
                        color = TK.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (priced.isEmpty() && !state.pricesLoading) {
            item {
                Text("Price unavailable right now — noon / Amazon.ae could " +
                    "not be checked. Open a phone and tap Search noon / " +
                    "Search Amazon.ae. No estimated prices are shown.",
                    color = TK.Muted, modifier = Modifier.padding(16.dp))
            }
        }
        items(priced, key = { it.first.id }) { (phone, offer) ->
            Row(Modifier.fillMaxWidth().background(Color.White)
                .clickable { state.push(Overlay.PhoneDetail(phone.id)) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(phone.name, style = MaterialTheme.typography.titleMedium,
                        color = TK.Ink)
                    Text("${offer.store} · checked " + SimpleDateFormat(
                        "d MMM HH:mm", Locale.ENGLISH).format(Date(offer.checkedAt)),
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    Text(offer.priceText, color = TK.Red,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleMedium)
                }
                Button(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW,
                        Uri.parse(offer.url)))
                }, colors = ButtonDefaults.buttonColors(containerColor = TK.Red),
                    shape = RoundedCornerShape(8.dp)) { Text("Buy") }
                Text(if (phone.id in state.watchIds) "★" else "☆",
                    color = if (phone.id in state.watchIds) TK.Amber else TK.Muted,
                    modifier = Modifier.clickable { state.toggleWatch(phone.id) }
                        .padding(8.dp))
            }
            Hairline()
        }
        item { Calculators(state) }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

@Composable
fun Calculators(state: AppState) {
    val country = state.country
    var price by remember(country.code) { mutableStateOf("") }
    var months by remember { mutableStateOf("12") }
    var rate by remember { mutableStateOf("0") }
    var abroadUsd by remember { mutableStateOf("") }
    Column {
        SectionHeader("EMI Calculator")
        Column(Modifier.background(Color.White).padding(16.dp)) {
            CalcField("Phone price (${country.currency})", price) { price = it }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { CalcField("Months", months) { months = it } }
                Box(Modifier.weight(1f)) { CalcField("Interest % / year", rate) { rate = it } }
            }
            val p = price.toDoubleOrNull() ?: 0.0
            val n = months.toIntOrNull()?.coerceIn(1, 60) ?: 12
            val r = (rate.toDoubleOrNull() ?: 0.0) / 100.0 / 12.0
            val emi = if (p <= 0) 0.0 else if (r == 0.0) p / n
                else p * r * (1 + r).pow(n) / ((1 + r).pow(n) - 1)
            if (p > 0) {
                Spacer(Modifier.height(8.dp))
                Text("Monthly EMI: ${country.symbol} ${"%,.0f".format(emi)} × $n months",
                    fontWeight = FontWeight.ExtraBold, color = TK.Navy,
                    style = MaterialTheme.typography.titleMedium)
                Text("Total payable: ${country.symbol} ${"%,.0f".format(emi * n)}",
                    style = MaterialTheme.typography.bodySmall, color = TK.Muted)
            }
        }
        SectionHeader("Bring to Nepal — Customs Estimate")
        Column(Modifier.background(Color.White).padding(16.dp)) {
            CalcField("Phone price abroad (USD)", abroadUsd) { abroadUsd = it }
            val usd = abroadUsd.toDoubleOrNull() ?: 0.0
            if (usd > 0) {
                val nepal = Countries.byCode("NP")
                val baseNpr = usd * 133.0 // approx market conversion, not retail markup
                val duty = baseNpr * 0.05
                val vat = (baseNpr + duty) * 0.13
                val total = baseNpr + duty + vat
                Spacer(Modifier.height(8.dp))
                Text("Phone value: ${Countries.format(baseNpr.toLong(), nepal)}", color = TK.Ink)
                Text("Customs duty (~5%): ${Countries.format(duty.toLong(), nepal)}", color = TK.Ink)
                Text("VAT (13%): ${Countries.format(vat.toLong(), nepal)}", color = TK.Ink)
                Text("Estimated total: ${Countries.format(total.toLong(), nepal)}",
                    fontWeight = FontWeight.ExtraBold, color = TK.Navy,
                    style = MaterialTheme.typography.titleMedium)
                Text("Estimate only — one phone for personal use may be duty-free within allowance; " +
                    "rules change, confirm at customs.",
                    style = MaterialTheme.typography.bodySmall, color = TK.Muted)
            }
        }
        SectionHeader("Currency Quick Convert")
        Column(Modifier.background(Color.White).padding(16.dp)) {
            var usdText by remember { mutableStateOf("100") }
            CalcField("Amount (USD)", usdText) { usdText = it }
            val usd = usdText.toDoubleOrNull() ?: 0.0
            Countries.all.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(c.name, color = TK.Ink, modifier = Modifier.weight(1f))
                    Text(Countries.format(Countries.convert(usd, c), c),
                        fontWeight = if (c.code == country.code) FontWeight.ExtraBold else FontWeight.Normal,
                        color = if (c.code == country.code) TK.Red else TK.Ink)
                }
            }
            Text("Approximate conversion rates — not store prices.",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
        }
    }
}

@Composable
fun CalcField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.filter { ch -> ch.isDigit() || ch == '.' }) },
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = TK.Navy, unfocusedBorderColor = TK.Hairline),
        shape = RoundedCornerShape(10.dp),
    )
}

@Composable
fun FinderScreen(state: AppState) {
    var budgetAed by remember { mutableFloatStateOf(3000f) }
    LaunchedEffect(Unit) {
        state.ensurePrices(PhoneData.enriched.filter { !it.upcoming })
    }
    var priority by remember { mutableStateOf("Overall") }
    val priorities = listOf("Overall", "Camera", "Battery", "Performance", "Display")
    fun scoreOf(p: Phone) = when (priority) {
        "Camera" -> p.cameraScore; "Battery" -> p.batteryScore
        "Performance" -> p.perfScore; "Display" -> p.displayScore; else -> p.score
    }
    val results = PhoneData.enriched.filter { phone ->
        !phone.upcoming &&
            (state.bestOffer(phone)?.priceAed ?: Double.MAX_VALUE) <= budgetAed
    }.sortedByDescending { scoreOf(it) }.take(8)
    Column(Modifier.fillMaxSize().background(TK.Bg)) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.popOverlay() }) { Icon(Icons.Back, "Back", tint = TK.Ink) }
            Text("AI Phone Finder", style = MaterialTheme.typography.titleLarge, color = TK.Ink)
        }
        Hairline()
        Column(Modifier.background(Color.White).padding(16.dp)) {
            Text("Budget: up to AED ${"%,.0f".format(budgetAed)} (exact noon / Amazon.ae prices)",
                style = MaterialTheme.typography.titleMedium, color = TK.Ink)
            Slider(value = budgetAed, onValueChange = { budgetAed = it },
                valueRange = 500f..6000f, steps = 55,
                colors = SliderDefaults.colors(thumbColor = TK.Red, activeTrackColor = TK.Navy))
            Text("What matters most?", style = MaterialTheme.typography.titleSmall, color = TK.Ink)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(priorities) { pr ->
                    val sel = pr == priority
                    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (sel) TK.Navy else TK.ChipBg)
                        .clickable { priority = pr }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                        Text(pr, color = if (sel) Color.White else TK.Ink,
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Ranked by $priority score. Only phones with an exact " +
                "noon / Amazon.ae price inside your budget are shown" +
                if (state.pricesLoading) " · checking prices…" else ".",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
        }
        LazyColumn(Modifier.fillMaxSize(), state = state.finderList) {
            if (results.isEmpty()) item {
                Text("No phones with a confirmed noon / Amazon.ae price in " +
                    "this budget yet. Increase the budget or wait for the price check.",
                    color = TK.Muted, modifier = Modifier.padding(20.dp))
            }
            items(results, key = { it.id }) { phone -> PhoneRow(state, phone) }
        }
    }
}

@Composable
fun SavedScreen(state: AppState) {
    val savedNews = state.news.filter { it.id in state.savedIds }
    val watched = PhoneData.enriched.filter { it.id in state.watchIds }
    LazyColumn(Modifier.fillMaxSize(), state = state.savedList) {
        item { ScreenTopBar(state, "Saved") }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                listOf(
                    Triple("My Devices", "${state.myDevices.size} devices · price watch + alerts",
                        Icons.Phone) to { state.push(Overlay.MyDevices) },
                    Triple("Saved Comparisons", "${state.savedComparisons.size} saved · viewable offline",
                        Icons.Compare) to { state.goTab(Tab.Compare) },
                    Triple("Notifications", "${state.unreadAlerts} unread",
                        Icons.Bell) to { state.push(Overlay.Notifications) },
                    Triple("Settings", "Country, updates, offline data, recent features",
                        Icons.Settings) to { state.push(Overlay.Settings) },
                ).forEach { (info, action) ->
                    val (title, sub, icon) = info
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(10.dp)).background(Color.White)
                        .clickable { action() }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = TK.Navy)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                        }
                        Text("›", color = TK.Muted)
                    }
                }
            }
        }
        item { SectionHeader("Price Watchlist") }
        if (watched.isEmpty()) item {
            Text("No phones watched yet. Tap ☆ Watch on any phone to track its price here.",
                color = TK.Muted, modifier = Modifier.padding(horizontal = 16.dp))
        }
        items(watched, key = { it.id }) { phone -> PhoneRow(state, phone) }
        item { SectionHeader("Saved Articles") }
        if (savedNews.isEmpty()) item {
            Text("No saved articles yet. Tap the bookmark icon inside any article.",
                color = TK.Muted, modifier = Modifier.padding(horizontal = 16.dp))
        }
        items(savedNews, key = { it.id }) { item -> NewsRow(state, item) }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

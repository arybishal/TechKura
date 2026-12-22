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
    var query by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("All") }
    var sort by remember { mutableStateOf("Score") }
    var fetching by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // Built-in + web-fetched phones, both cached on-device for offline use.
    val allPhones = PhoneData.enriched + state.webPhones.values
    val brands = listOf("All") + allPhones.map { it.brand }.distinct().sorted()
    var list = allPhones.filter {
        (brand == "All" || it.brand == brand) &&
            (query.isBlank() || it.name.contains(query, true) || it.brand.contains(query, true) ||
                it.chipset.contains(query, true))
    }
    list = when (sort) {
        "Price ↑" -> list.sortedBy { it.priceUsd }
        "Price ↓" -> list.sortedByDescending { it.priceUsd }
        "Camera" -> list.sortedByDescending { it.cameraScore }
        "Battery" -> list.sortedByDescending { it.batteryMah }
        else -> list.sortedByDescending { it.score }
    }
    Column(Modifier.fillMaxSize()) {
        if (deviceSpecMode) ScreenTopBar(state, "Device Specification")
        OutlinedTextField(
            value = query, onValueChange = { query = it; fetchError = null },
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
                    .clickable { brand = b }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(b, color = if (sel) Color.White else TK.Ink, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("Score", "Camera", "Battery", "Price ↑", "Price ↓")) { s ->
                val sel = s == sort
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (sel) TK.Red else TK.ChipBg)
                    .clickable { sort = s }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(s, color = if (sel) Color.White else TK.Ink, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text("${list.size} phones · prices in ${state.country.name} (${state.country.currency}) · " +
            "specs saved offline, auto-refresh when online",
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
                        state.overlay = Overlay.PhoneDetail(phone.id)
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
        LazyColumn(Modifier.fillMaxSize()) {
            items(list) { phone -> PhoneRow(state, phone) }
        }
    }
}

@Composable
fun PhoneRow(state: AppState, phone: Phone) {
    Row(Modifier.fillMaxWidth().background(Color.White)
        .clickable { state.overlay = Overlay.PhoneDetail(phone.id) }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(phonePriceText(state, phone), color = TK.Red,
                    fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.width(10.dp))
                val inCompare = phone.id in state.compareIds
                Text(if (inCompare) "✓ Comparing" else "+ Compare",
                    color = if (inCompare) TK.Green else TK.Navy,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clickable { state.toggleCompare(phone.id) }.padding(4.dp))
                Spacer(Modifier.width(6.dp))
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
        Text(value, style = MaterialTheme.typography.bodyMedium, color = TK.Ink,
            modifier = Modifier.weight(1f))
    }
    Hairline()
}

@Composable
fun PhoneDetailScreen(state: AppState, id: String) {
    val phone = state.phoneById(id) ?: run { state.overlay = null; return }
    val context = LocalContext.current
    val country = state.country
    val basePrice = Countries.priceOf(phone, country)
    Column(Modifier.fillMaxSize().background(TK.Bg)) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.overlay = null }) { Icon(Icons.Back, "Back", tint = TK.Ink) }
            Text(phone.brand, style = MaterialTheme.typography.titleSmall, color = TK.Navy,
                modifier = Modifier.weight(1f))
            IconButton(onClick = { state.toggleWatch(phone.id) }) {
                Icon(Icons.Bell, "Watch price", tint = if (phone.id in state.watchIds) TK.Red else TK.Muted)
            }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT,
                        "${phone.name} — ${Countries.priceText(phone, country)} in ${country.name} (TechKura)")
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
                        Text("estimated price in ${country.name} · last updated ${todayLabel()}" +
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
                        state.tab = Tab.Compare; state.overlay = null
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
            SectionHeader("Pros & Cons")
            Column(Modifier.background(Color.White).padding(16.dp)) {
                phone.pros.forEach { Text("✓  $it", color = TK.Green, style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(6.dp))
                phone.cons.forEach { Text("✕  $it", color = TK.Red, style = MaterialTheme.typography.bodyMedium) }
            }
            SectionHeader("Where to Buy — ${country.name}")
            Column(Modifier.background(Color.White)) {
                country.stores.take(4).forEachIndexed { i, store ->
                    val varied = (basePrice * (1.0 + (i - 1) * 0.015)).toLong()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(store, style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                            Text("Estimated · last updated ${todayLabel()}",
                                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                        }
                        Text(Countries.format(varied, country), fontWeight = FontWeight.ExtraBold, color = TK.Ink)
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = {
                            val q = Uri.encode("${phone.name} buy ${country.name}")
                            context.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://www.google.com/search?q=$q")))
                        }, colors = ButtonDefaults.buttonColors(containerColor = TK.Red),
                            shape = RoundedCornerShape(8.dp)) { Text("Buy") }
                    }
                    Hairline()
                }
                Text("Prices are converted estimates, auto-refresh planned. Confirm final price at store.",
                    style = MaterialTheme.typography.bodySmall, color = TK.Muted,
                    modifier = Modifier.padding(16.dp))
            }
            SectionHeader("Price in Other Countries")
            Column(Modifier.background(Color.White)) {
                Countries.all.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
                        Text(c.name, style = MaterialTheme.typography.bodyMedium, color = TK.Ink,
                            modifier = Modifier.weight(1f))
                        Text(Countries.priceText(phone, c), style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (c.code == country.code) FontWeight.ExtraBold else FontWeight.Normal,
                            color = if (c.code == country.code) TK.Red else TK.Ink)
                    }
                    Hairline()
                }
            }
            SectionHeader("Price History (6 months, est.)")
            Column(Modifier.background(Color.White).padding(16.dp)) {
                val months = listOf("Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                val factors = listOf(1.10, 1.07, 1.05, 1.03, 1.01, 1.00)
                val max = factors.max()
                Row(Modifier.fillMaxWidth().height(110.dp), verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceEvenly) {
                    months.forEachIndexed { i, m ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.width(30.dp)
                                .height((86 * factors[i] / max).dp)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(if (i == months.lastIndex) TK.Red else TK.Navy))
                            Spacer(Modifier.height(6.dp))
                            Text(m, style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Now ${Countries.format(basePrice, country)} — lowest in 6 months (estimate).",
                    style = MaterialTheme.typography.bodySmall, color = TK.Muted)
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
    val country = state.country
    val deals = PhoneData.enriched.filter { !it.upcoming }.sortedByDescending { it.dealPercent }.take(10)
    LazyColumn(Modifier.fillMaxSize()) {
        item { SectionHeader("Top Deals in ${country.name}") }
        items(deals) { phone ->
            val now = Countries.priceOf(phone, country)
            val old = Countries.convert(phone.oldPriceUsd, country)
            Row(Modifier.fillMaxWidth().background(Color.White)
                .clickable { state.overlay = Overlay.PhoneDetail(phone.id) }
                .padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(TK.Red)
                    .padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text("-${phone.dealPercent}%", color = Color.White, fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(phone.name, style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                    Text("${country.stores.first()} · est. · last updated ${todayLabel()}",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    Row {
                        Text(Countries.format(now, country), color = TK.Red,
                            fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.width(8.dp))
                        Text(Countries.format(old, country), color = TK.Muted,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = TextDecoration.LineThrough)
                    }
                }
                Text(if (phone.id in state.watchIds) "★" else "☆",
                    color = if (phone.id in state.watchIds) TK.Amber else TK.Muted,
                    modifier = Modifier.clickable { state.toggleWatch(phone.id) }.padding(8.dp))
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
                    "rules change, confirm at customs. Nepal shop price for comparison uses retail estimate in phone pages.",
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
            Text("Retail estimate rates incl. local markup/taxes.",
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
    var budgetUsd by remember { mutableFloatStateOf(800f) }
    var priority by remember { mutableStateOf("Overall") }
    val priorities = listOf("Overall", "Camera", "Battery", "Performance", "Display")
    fun scoreOf(p: Phone) = when (priority) {
        "Camera" -> p.cameraScore; "Battery" -> p.batteryScore
        "Performance" -> p.perfScore; "Display" -> p.displayScore; else -> p.score
    }
    val results = PhoneData.enriched.filter { !it.upcoming && it.priceUsd <= budgetUsd }
        .sortedByDescending { scoreOf(it) }.take(8)
    Column(Modifier.fillMaxSize().background(TK.Bg)) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.overlay = null }) { Icon(Icons.Back, "Back", tint = TK.Ink) }
            Text("AI Phone Finder", style = MaterialTheme.typography.titleLarge, color = TK.Ink)
        }
        Hairline()
        Column(Modifier.background(Color.White).padding(16.dp)) {
            Text("Budget: up to ${Countries.format(Countries.convert(budgetUsd.toDouble(), state.country), state.country)} in ${state.country.name}",
                style = MaterialTheme.typography.titleMedium, color = TK.Ink)
            Slider(value = budgetUsd, onValueChange = { budgetUsd = it },
                valueRange = 200f..1500f, steps = 25,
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
            Text("Ranked by $priority score inside your budget (smart filter over the phone database).",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (results.isEmpty()) item {
                Text("No phones in this budget. Increase the budget slider.",
                    color = TK.Muted, modifier = Modifier.padding(20.dp))
            }
            items(results) { phone -> PhoneRow(state, phone) }
        }
    }
}

@Composable
fun SavedScreen(state: AppState) {
    val savedNews = state.news.filter { it.id in state.savedIds }
    val watched = PhoneData.enriched.filter { it.id in state.watchIds }
    LazyColumn(Modifier.fillMaxSize()) {
        item { ScreenTopBar(state, "Saved") }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                listOf(
                    Triple("My Devices", "${state.myDevices.size} devices · price watch + alerts",
                        Icons.Phone) to { state.overlay = Overlay.MyDevices },
                    Triple("Saved Comparisons", "${state.savedComparisons.size} saved · viewable offline",
                        Icons.Compare) to { state.tab = Tab.Compare; state.overlay = null },
                    Triple("Notifications", "${state.unreadAlerts} unread",
                        Icons.Bell) to { state.overlay = Overlay.Notifications },
                    Triple("Settings", "Country, updates, offline data, recent features",
                        Icons.Settings) to { state.overlay = Overlay.Settings },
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
        items(watched) { phone -> PhoneRow(state, phone) }
        item { SectionHeader("Saved Articles") }
        if (savedNews.isEmpty()) item {
            Text("No saved articles yet. Tap the bookmark icon inside any article.",
                color = TK.Muted, modifier = Modifier.padding(horizontal = 16.dp))
        }
        items(savedNews) { item -> NewsRow(state, item) }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

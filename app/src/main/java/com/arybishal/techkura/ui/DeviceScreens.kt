package com.arybishal.techkura.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arybishal.techkura.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Exact noon / Amazon.ae price only — never an estimate. */
fun phonePriceText(state: AppState, phone: Phone): String {
    if (phone.upcoming) return "Not launched yet"
    val best = state.bestOffer(phone)
    return when {
        best != null -> "${best.priceText} · ${best.store}"
        phone.id in state.priceLoadingIds -> "Checking price…"
        else -> "Price unavailable"
    }
}

fun priceCheckedLabel(state: AppState, phone: Phone): String {
    val checked = state.storePrices[phone.id]?.maxOfOrNull { it.checkedAt } ?: 0L
    return if (checked > 0) "noon / Amazon.ae · checked " +
        SimpleDateFormat("d MMM HH:mm", Locale.ENGLISH).format(Date(checked))
    else "Check noon / Amazon.ae for the exact price"
}

@Composable
fun ScreenTopBar(state: AppState, title: String, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().background(Color.White)
        .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { state.popOverlay() }) { Icon(Icons.Back, "Back", tint = TK.Ink) }
        Text(title, style = MaterialTheme.typography.titleLarge, color = TK.Ink,
            modifier = Modifier.weight(1f))
        actions()
    }
    Hairline()
}

/** Search built-in phones first; fetch live from the web if not listed. */
@Composable
fun PhoneSearchDialog(
    state: AppState,
    title: String,
    onDismiss: () -> Unit,
    onPick: (Phone) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var fetching by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val builtIn = remember(query, state.webPhones) {
        val all = PhoneData.enriched + state.webPhones.values
        if (query.isBlank()) all
        else all.filter {
            it.name.contains(query, true) || it.brand.contains(query, true) ||
                it.chipset.contains(query, true)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it; fetchError = null },
                    placeholder = { Text("Type phone name…") },
                    leadingIcon = { Icon(Icons.Search, null, tint = TK.Muted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TK.Navy, unfocusedBorderColor = TK.Hairline,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                )
                Spacer(Modifier.height(8.dp))
                if (query.isNotBlank()) {
                    Button(
                        onClick = {
                            fetching = true; fetchError = null
                            scope.launch {
                                val phone = withContext(Dispatchers.IO) {
                                    WebPhone.fetch(query)
                                }
                                fetching = false
                                if (phone != null) {
                                    state.rememberWebPhone(phone)
                                    onPick(phone)
                                } else {
                                    fetchError = "Couldn't fetch \"$query\" from the web. " +
                                        "Check the name and internet, then try again."
                                }
                            }
                        },
                        enabled = !fetching,
                        colors = ButtonDefaults.buttonColors(containerColor = TK.Red),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) {
                        Text(if (fetching) "Fetching live data…" else "Fetch \"$query\" from web")
                    }
                    fetchError?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = TK.Red, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(4.dp))
                }
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(builtIn) { phone ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(phone) }
                            .padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(phone.name, color = TK.Ink,
                                    style = MaterialTheme.typography.titleSmall)
                                Text(
                                    (if (phone.isWebFetched) "Fetched from web · " else "") +
                                        phonePriceText(state, phone),
                                    color = TK.Muted,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            if (phone.score > 0) ScoreBadge(phone.score)
                        }
                        Hairline()
                    }
                    if (builtIn.isEmpty()) {
                        item {
                            Text("Not in the built-in list. Use Fetch from web above.",
                                color = TK.Muted, modifier = Modifier.padding(vertical = 12.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TK.Muted) }
        },
        containerColor = Color.White,
    )
}

@Composable
fun CompareHeaderCard(state: AppState, phone: Phone?, onSearch: () -> Unit) {
    Column(Modifier.fillMaxWidth().fillMaxHeight().clip(RoundedCornerShape(10.dp))
        .background(Color.White).clickable { onSearch() }
        .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (phone?.imageUrl != null) {
            NetImage(phone.imageUrl, Modifier.size(84.dp).clip(RoundedCornerShape(8.dp)))
        } else {
            Box(Modifier.size(84.dp).clip(RoundedCornerShape(8.dp)).background(TK.ChipBg),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Phone, null, tint = TK.Navy, modifier = Modifier.size(38.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(phone?.name ?: "Pick phone", style = MaterialTheme.typography.titleSmall,
            color = TK.Ink, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(3.dp))
        Text(phone?.let { phonePriceText(state, it) } ?: "Tap to search",
            color = TK.Red, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
        if (phone != null && phone.score > 0) {
            Spacer(Modifier.height(6.dp)); ScoreBadge(phone.score)
        }
        if (phone?.isWebFetched == true) {
            Spacer(Modifier.height(4.dp))
            Text("Live data \u00b7 fetched from web", color = TK.Green,
                textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Search, null, tint = TK.Navy, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Search / swap", color = TK.Navy, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium)
        }
    }
}

/**
 * Spec table as a fixed grid. v1.4.4 rebuild: the old rows put a
 * SelectionContainer as a weighted Row child; it measured its text
 * unbounded, so long values ate the label column, the two phones'
 * values ran together with no gap, and rows left huge blank space
 * (user video 2026-12-24). Now: one SelectionContainer around the
 * whole table (text still selectable), plain weighted cells with
 * padding + vertical dividers, row height = tallest cell only.
 * Columns: label 28% | phone A 36% | phone B 36%
 * (single-phone sheet: label 34% | value 66%).
 */
@Composable
private fun SpecCell(text: String, modifier: Modifier, color: Color,
                     bold: Boolean = false) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color,
        fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal,
        modifier = modifier.padding(horizontal = 10.dp, vertical = 9.dp))
}

@Composable
private fun SpecDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(TK.Hairline))
}

/** Column header row aligned to the same grid as the spec rows. */
@Composable
fun SpecTableHeader(nameA: String, nameB: String?) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(TK.ChipBg)) {
        Box(Modifier.weight(if (nameB == null) 0.34f else 0.28f))
        SpecDivider()
        SpecCell(nameA, Modifier.weight(if (nameB == null) 0.66f else 0.36f),
            TK.Navy, bold = true)
        if (nameB != null) {
            SpecDivider()
            SpecCell(nameB, Modifier.weight(0.36f), TK.Navy, bold = true)
        }
    }
    Hairline()
}

@Composable
fun SpecSections(sections: List<CompareSpec.Section>, nameA: String, nameB: String?) {
    val clean = remember(sections) { CompareSpec.normalize(sections) }
    var collapsed by remember { mutableStateOf<Set<String>>(emptySet()) }
    SelectionContainer {
        Column {
            clean.forEach { section ->
                Row(Modifier.fillMaxWidth().background(TK.ChipBg)
                    .clickable {
                        collapsed = if (section.title in collapsed)
                            collapsed - section.title else collapsed + section.title
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(section.title.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = TK.Navy, modifier = Modifier.weight(1f))
                    Text(if (section.title in collapsed) "\u25b8" else "\u25be",
                        color = TK.Navy)
                }
                if (section.title !in collapsed) {
                    section.rows.forEachIndexed { i, r ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                            .background(if (i % 2 == 0) Color.White
                                        else Color(0xFFF7F9FB))) {
                            SpecCell(r.label,
                                Modifier.weight(if (nameB == null) 0.34f else 0.28f),
                                TK.Muted, bold = true)
                            SpecDivider()
                            SpecCell((if (r.winner == 1) "\u2713 " else "") + r.va,
                                Modifier.weight(if (nameB == null) 0.66f else 0.36f),
                                if (r.winner == 1) TK.Green else TK.Ink,
                                bold = r.winner == 1)
                            if (nameB != null) {
                                SpecDivider()
                                SpecCell((if (r.winner == 2) "\u2713 " else "") + r.vb,
                                    Modifier.weight(0.36f),
                                    if (r.winner == 2) TK.Green else TK.Ink,
                                    bold = r.winner == 2)
                            }
                        }
                        Hairline()
                    }
                }
            }
        }
    }
}

@Composable
fun CompareScreen(state: AppState) {
    var cameraMode by remember { mutableStateOf(false) }
    var differencesOnly by remember { mutableStateOf(false) }
    var pickingSlot by remember { mutableStateOf<Int?>(null) }
    val a = state.compareIds.getOrNull(0)?.let { state.phoneById(it) }
    val b = state.compareIds.getOrNull(1)?.let { state.phoneById(it) }
    LaunchedEffect(a?.id, b?.id) {
        state.ensurePrices(listOfNotNull(a, b))
    }
    Column(Modifier.fillMaxSize().verticalScroll(state.compareScroll)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                CompareHeaderCard(state, a) { pickingSlot = 0 } }
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(TK.Navy)
                .clickable {
                    if (state.compareIds.size == 2)
                        state.compareIds = listOf(state.compareIds[1], state.compareIds[0])
                }, contentAlignment = Alignment.Center) {
                Text("⇄", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                CompareHeaderCard(state, b) { pickingSlot = 1 } }
        }
        Row(Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "Full Compare", true to "Camera").forEach { (mode, label) ->
                val sel = cameraMode == mode
                Box(Modifier.clip(RoundedCornerShape(20.dp))
                    .background(if (sel) TK.Navy else Color.White)
                    .clickable { cameraMode = mode }
                    .padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(label, color = if (sel) Color.White else TK.Ink,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
            Box(Modifier.clip(RoundedCornerShape(20.dp))
                .background(if (differencesOnly) TK.Red else Color.White)
                .clickable { differencesOnly = !differencesOnly }
                .padding(horizontal = 16.dp, vertical = 9.dp)) {
                Text(if (differencesOnly) "Differences only ✓" else "Differences only",
                    color = if (differencesOnly) Color.White else TK.Ink,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (a == null || b == null) {
            Text("Search any two phones above — built-in or fetched live from the web.",
                color = TK.Muted, modifier = Modifier.padding(16.dp))
        } else {
            if (a.score > 0 && b.score > 0 && !cameraMode) {
                val winner = if (a.score >= b.score) a else b
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(10.dp)).background(TK.Navy).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Check, null, tint = Color.White)
                    Spacer(Modifier.width(10.dp))
                    Text("Overall winner: ${winner.name} (${winner.score} vs " +
                        "${if (winner == a) b.score else a.score})",
                        color = Color.White, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(14.dp))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    val saved = SavedComparison(
                        id = "cmp-${System.currentTimeMillis()}",
                        savedAt = System.currentTimeMillis(), a = a, b = b)
                    state.savedComparisons = state.prefs.saveComparison(saved)
                    state.toast = "Comparison saved for offline viewing"
                }, colors = ButtonDefaults.buttonColors(containerColor = TK.Red),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(46.dp)) {
                    Text("Save comparison offline")
                }
            }
            Spacer(Modifier.height(14.dp))
            var sections = CompareSpec.sections(
                a, b, phonePriceText(state, a), phonePriceText(state, b))
            if (cameraMode) sections = sections.filter {
                it.title in listOf("Main Camera", "Selfie Camera", "Scores")
            }
            if (differencesOnly) sections = CompareSpec.differences(sections)
            SpecTableHeader(a.name, b.name)
            SpecSections(sections, a.name, b.name)
        }
        if (state.savedComparisons.isNotEmpty()) {
            SectionHeader("Saved Comparisons (offline)")
            Column(Modifier.background(Color.White)) {
                state.savedComparisons.forEach { cmp ->
                    Row(Modifier.fillMaxWidth()
                        .clickable { state.push(Overlay.SavedComparisonView(cmp)) }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${cmp.a.name} vs ${cmp.b.name}",
                                style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                            Text("Saved " + SimpleDateFormat("d MMM yyyy HH:mm", Locale.ENGLISH)
                                .format(Date(cmp.savedAt)) + " · viewable offline",
                                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                        }
                        Text("›", color = TK.Muted, fontSize = 20.sp)
                    }
                    Hairline()
                }
            }
        }
        Spacer(Modifier.height(30.dp))
    }
    pickingSlot?.let { slot ->
        PhoneSearchDialog(state, "Search phone ${slot + 1}",
            onDismiss = { pickingSlot = null }) { phone ->
            val ids = state.compareIds.toMutableList()
            while (ids.size < 2) ids.add(phone.id)
            ids[slot] = phone.id
            state.compareIds = ids
            pickingSlot = null
        }
    }
}

@Composable
fun SavedComparisonScreen(state: AppState, cmp: SavedComparison) {
    Column(Modifier.fillMaxSize().background(TK.Bg)) {
        ScreenTopBar(state, "Saved Comparison") {
            TextButton(onClick = {
                state.savedComparisons = state.prefs.deleteComparison(cmp.id)
                state.popOverlay()
                state.toast = "Saved comparison deleted"
            }) { Text("Delete", color = TK.Red) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text("${cmp.a.name} vs ${cmp.b.name}",
                style = MaterialTheme.typography.titleLarge, color = TK.Ink,
                modifier = Modifier.padding(16.dp))
            Text("Saved " + SimpleDateFormat("d MMM yyyy HH:mm", Locale.ENGLISH)
                .format(Date(cmp.savedAt)) + " · full spec snapshot, works offline",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted,
                modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(12.dp))
            SpecTableHeader(cmp.a.name, cmp.b.name)
            SpecSections(
                CompareSpec.sections(cmp.a, cmp.b,
                    phonePriceText(state, cmp.a), phonePriceText(state, cmp.b)),
                cmp.a.name, cmp.b.name)
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
fun MyDevicesScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { }
    Column(Modifier.fillMaxSize().background(TK.Bg)) {
        ScreenTopBar(state, "My Devices")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 33 && !Notify.hasPermission(context)) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    adding = true
                }, colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(46.dp)) {
                    Text("+ Add device")
                }
                OutlinedButton(onClick = {
                    checking = true
                    scope.launch {
                        withContext(Dispatchers.IO) { runPriceChecks(context, force = true) }
                        state.refreshMyDevices(); state.refreshAlerts()
                        state.storePrices.clear()
                        state.storePrices.putAll(state.prefs.storeOffers())
                        checking = false
                        state.toast = "Prices checked"
                    }
                }, shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(46.dp)) {
                    Text(if (checking) "Checking…" else "Check prices now", color = TK.Navy)
                }
            }
            Text("Exact prices from noon.com + Amazon.ae (AED) · checked on " +
                "open + about every 6 hours · alert on AED 20+ / 1%+ change",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted,
                modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(10.dp))
            if (state.myDevices.isEmpty()) {
                Text("No devices yet. Add your favorite phone to watch its price.",
                    color = TK.Muted, modifier = Modifier.padding(16.dp))
            }
            state.myDevices.forEach { device ->
                val latest = device.latest
                val storeOffers = state.storePrices[device.phone.id].orEmpty()
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Color.White).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (device.phone.imageUrl != null) {
                            NetImage(device.phone.imageUrl,
                                Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(device.phone.name,
                                style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                            Text(phonePriceText(state, device.phone),
                                color = TK.Red, fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleMedium)
                            Text(
                                when {
                                    device.lastCheckedAt > 0 ->
                                        "Last checked " + SimpleDateFormat(
                                            "d MMM HH:mm", Locale.ENGLISH)
                                            .format(Date(device.lastCheckedAt)) +
                                            if (storeOffers.isEmpty() && latest == null)
                                                " · price unavailable on noon / Amazon.ae"
                                            else ""
                                    latest != null ->
                                        "${latest.source} · " + SimpleDateFormat(
                                            "d MMM HH:mm", Locale.ENGLISH)
                                            .format(Date(latest.checkedAt))
                                    else -> "Not checked yet — tap Check prices now"
                                },
                                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                        }
                        TextButton(onClick = {
                            state.myDevices = state.myDevices
                                .filterNot { it.phone.id == device.phone.id }
                            state.prefs.saveMyDevices(state.myDevices)
                        }) { Text("Remove", color = TK.Red) }
                    }
                    if (device.history.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        Text("Price history", style = MaterialTheme.typography.labelMedium,
                            color = TK.Navy)
                        device.history.take(8).forEach { point ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(SimpleDateFormat("d MMM HH:mm", Locale.ENGLISH)
                                    .format(Date(point.checkedAt)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TK.Muted, modifier = Modifier.weight(1f))
                                Text(if (point.amount > 0)
                                        "AED ${"%,d".format(point.amount)}" else "—",
                                    style = MaterialTheme.typography.bodySmall, color = TK.Ink)
                                Spacer(Modifier.width(8.dp))
                                Text(point.source,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TK.Green)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            state.push(Overlay.PhoneDetail(device.phone.id))
                        }, shape = RoundedCornerShape(8.dp)) {
                            Text("Full specs", color = TK.Navy)
                        }
                        OutlinedButton(onClick = {
                            scope.launch {
                                state.ensurePrices(listOf(device.phone), force = true)
                                state.toast = if (state.bestOffer(device.phone) != null)
                                    "Price updated" else
                                    "Checked noon + Amazon.ae — still unavailable"
                            }
                        }, enabled = device.phone.id !in state.priceLoadingIds,
                            shape = RoundedCornerShape(8.dp)) {
                            Text(if (device.phone.id in state.priceLoadingIds)
                                    "Checking…" else "↻ Refresh price",
                                color = TK.Navy)
                        }
                        OutlinedButton(onClick = {
                            state.compareIds = listOf(device.phone.id) +
                                state.compareIds.filter { it != device.phone.id }.take(1)
                            state.goTab(Tab.Compare)
                        }, shape = RoundedCornerShape(8.dp)) {
                            Text("Compare", color = TK.Navy)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val noonOffer = storeOffers.firstOrNull { it.store == "noon" }
                        val amazonOffer = storeOffers.firstOrNull { it.store == "Amazon.ae" }
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                                noonOffer?.url ?: StorePrice.noonSearchUrl(
                                    StorePrice.queryFor(device.phone)))))
                        }, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                if (noonOffer != null) "noon · ${noonOffer.priceText}"
                                else "Search noon", color = TK.Navy)
                        }
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                                amazonOffer?.url ?: StorePrice.amazonSearchUrl(
                                    StorePrice.queryFor(device.phone)))))
                        }, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                if (amazonOffer != null)
                                    "Amazon.ae · ${amazonOffer.priceText}"
                                else "Search Amazon.ae", color = TK.Navy)
                        }
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
    if (adding) {
        PhoneSearchDialog(state, "Add device",
            onDismiss = { adding = false }) { phone ->
            state.addMyDevice(phone)
            adding = false
            scope.launch {
                withContext(Dispatchers.IO) { runPriceChecks(context, force = true) }
                state.refreshMyDevices(); state.refreshAlerts()
                state.storePrices.clear()
                state.storePrices.putAll(state.prefs.storeOffers())
            }
        }
    }
}

@Composable
fun NotificationsScreen(state: AppState) {
    Column(Modifier.fillMaxSize().background(TK.Bg)) {
        ScreenTopBar(state, "Notifications") {
            TextButton(onClick = {
                state.alerts = state.alerts.map { it.copy(read = true) }
                state.prefs.saveAlerts(state.alerts)
            }) { Text("Mark all read", color = TK.Navy) }
            TextButton(onClick = {
                state.alerts = emptyList()
                state.prefs.saveAlerts(emptyList())
            }) { Text("Clear", color = TK.Red) }
        }
        if (state.alerts.isEmpty()) {
            Text("No notifications yet. Latest news, price changes, AI model " +
                "launches, upcoming phones and app updates will appear here.",
                color = TK.Muted, modifier = Modifier.padding(24.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), state = state.notificationsList) {
            items(state.alerts) { alert ->
                val icon = when (alert.type) {
                    "price" -> Icons.Tag
                    "update" -> Icons.Refresh
                    "ai" -> Icons.Spark
                    "news" -> Icons.News
                    else -> Icons.Phone
                }
                Row(Modifier.fillMaxWidth()
                    .background(if (alert.read) Color.White else TK.ChipBg)
                    .clickable {
                        state.alerts = state.alerts.map {
                            if (it.id == alert.id) it.copy(read = true) else it
                        }
                        state.prefs.saveAlerts(state.alerts)
                        when (alert.type) {
                            "price" -> state.push(Overlay.MyDevices)
                            "update" -> state.push(Overlay.Settings)
                            "ai", "news" -> state.news.firstOrNull { it.id == alert.targetId }
                                ?.let { state.push(Overlay.Article(it)) }
                                ?: run {
                                    state.goTab(
                                        if (alert.type == "ai") Tab.AI else Tab.News)
                                }
                            else -> state.push(Overlay.PhoneDetail(alert.targetId))
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (alert.read) TK.ChipBg else TK.Navy),
                        contentAlignment = Alignment.Center) {
                        Icon(icon, null,
                            tint = if (alert.read) TK.Navy else Color.White,
                            modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(alert.title, style = MaterialTheme.typography.titleSmall,
                            color = TK.Ink,
                            fontWeight = if (alert.read) FontWeight.Normal
                                else FontWeight.ExtraBold)
                        if (alert.body.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            EllipsisText(alert.body,
                                MaterialTheme.typography.bodySmall, 3, TK.Muted)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(timeAgo(alert.createdAt),
                            style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    }
                    if (!alert.read) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp))
                            .background(TK.Red))
                    }
                }
                Hairline()
            }
        }
    }
}

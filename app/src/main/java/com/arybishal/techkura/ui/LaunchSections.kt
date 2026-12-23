package com.arybishal.techkura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arybishal.techkura.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Upcoming launches (10-15 devices, rumored features labelled) and
 * recently launched in China. Curated snapshot + live rumour
 * headlines from the news feed; tap opens detail/spec/compare.
 */

@Composable
fun UpcomingLaunchesSection(state: AppState) {
    val upcoming = remember { PhoneData.enriched.filter { it.upcoming } }
    SectionHeader("Upcoming Launches · ${upcoming.size} devices")
    Text("Rumored features — not confirmed · curated ${LaunchData.CURATED_DATE}",
        style = MaterialTheme.typography.bodySmall, color = TK.Muted,
        modifier = Modifier.padding(horizontal = 16.dp))
    Spacer(Modifier.height(8.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(upcoming, key = { it.id }) { phone ->
            Column(Modifier.width(230.dp).clip(RoundedCornerShape(10.dp))
                .background(Color.White)
                .clickable { state.push(Overlay.PhoneDetail(phone.id)) }
                .padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(phone.brand.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = TK.Muted, modifier = Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(TK.Red)
                        .padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text("RUMORED", color = Color.White,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(6.dp))
                EllipsisText(phone.name, MaterialTheme.typography.titleMedium, 1)
                Text(phone.expected, style = MaterialTheme.typography.bodySmall,
                    color = TK.Red, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                LaunchData.rumoredFor(phone).take(3).forEach { line ->
                    EllipsisText("• ${line.removePrefix("Rumored: ")}",
                        MaterialTheme.typography.bodySmall, 2, TK.Muted)
                    Spacer(Modifier.height(2.dp))
                }
                Spacer(Modifier.height(4.dp))
                Text("Specs + compare ›", color = TK.Navy,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    // Live rumour headlines from the fetched news feed.
    val rumourNews = remember(state.news) {
        state.news.filter { item ->
            val t = item.title.lowercase()
            listOf("leak", "rumor", "rumour", "upcoming", "launch date",
                "expected to launch", "tipped").any { it in t }
        }.take(3)
    }
    if (rumourNews.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Column(Modifier.background(Color.White)) {
            rumourNews.forEach { item ->
                Row(Modifier.fillMaxWidth()
                    .clickable { state.push(Overlay.Article(item)) }
                    .padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Column(Modifier.weight(1f)) {
                        EllipsisText(item.title,
                            MaterialTheme.typography.bodyMedium, 2)
                        Text("${item.sourceName} · ${timeAgo(item.publishedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TK.Muted)
                    }
                    Text("Read article ›", color = TK.Red, style = MaterialTheme.typography.labelMedium)
                }
                Hairline()
            }
        }
    }
}

@Composable
fun ChinaLaunchesSection(state: AppState) {
    var selected by remember { mutableStateOf<ChinaLaunch?>(null) }
    SectionHeader("Recently Launched in China")
    Text("China launch price in CNY · global availability as noted · " +
        "curated ${LaunchData.CURATED_DATE}",
        style = MaterialTheme.typography.bodySmall, color = TK.Muted,
        modifier = Modifier.padding(horizontal = 16.dp))
    Spacer(Modifier.height(8.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(LaunchData.chinaRecent, key = { it.name }) { launch ->
            Column(Modifier.width(230.dp).clip(RoundedCornerShape(10.dp))
                .background(Color.White)
                .clickable { selected = launch }
                .padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(launch.brand.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = TK.Muted, modifier = Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(TK.Navy)
                        .padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text("CHINA", color = Color.White,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(6.dp))
                EllipsisText(launch.name, MaterialTheme.typography.titleMedium, 1)
                Text(launch.launched, style = MaterialTheme.typography.bodySmall,
                    color = TK.Muted)
                Spacer(Modifier.height(6.dp))
                EllipsisText(launch.keySpecs,
                    MaterialTheme.typography.bodySmall, 3, TK.Muted)
                Spacer(Modifier.height(6.dp))
                if (launch.chinaPriceCny != null) {
                    Text("¥${"%,d".format(launch.chinaPriceCny)} in China",
                        color = TK.Red, fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleSmall)
                }
                EllipsisText(launch.globalNote,
                    MaterialTheme.typography.bodySmall, 2, TK.Muted)
            }
        }
    }
    selected?.let { launch ->
        ChinaLaunchDialog(state, launch) { selected = null }
    }
}

@Composable
private fun ChinaLaunchDialog(
    state: AppState, launch: ChinaLaunch, onDismiss: () -> Unit,
) {
    var fetching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(launch.name) },
        text = {
            Column {
                Text(launch.launched, color = TK.Muted,
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Text(launch.keySpecs, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                if (launch.chinaPriceCny != null) {
                    Text("China launch price: ¥${"%,d".format(launch.chinaPriceCny)}",
                        color = TK.Red, fontWeight = FontWeight.ExtraBold)
                    Text("Exact UAE price appears in the app only when " +
                        "noon / Amazon.ae lists it.",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    Spacer(Modifier.height(8.dp))
                }
                Text(launch.globalNote, style = MaterialTheme.typography.bodyMedium)
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = TK.Red,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                fetching = true; error = null
                scope.launch {
                    val phone = withContext(Dispatchers.IO) {
                        WebPhone.fetch(launch.name)
                    }
                    fetching = false
                    if (phone != null) {
                        state.rememberWebPhone(phone)
                        onDismiss()
                        state.push(Overlay.PhoneDetail(phone.id))
                    } else {
                        error = "Couldn't fetch full specs right now. " +
                            "Check internet and try again."
                    }
                }
            }, enabled = !fetching,
                colors = ButtonDefaults.buttonColors(containerColor = TK.Navy)) {
                Text(if (fetching) "Fetching…" else "Full specs + compare")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = TK.Muted) }
        },
        containerColor = Color.White,
    )
}

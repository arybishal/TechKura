package com.arybishal.techkura.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arybishal.techkura.data.AppsFeed

/**
 * Apps tab (v2.1.0): trending / new / open-source / useful apps and
 * app blogs, all fetched live by AppsFeed — no hardcoded list.
 * Actions live on the card front as icons (save / share / get app),
 * never buried in a menu (user rule 2026-12-26).
 */
@Composable
fun AppsScreen(state: AppState, onRefresh: () -> Unit) {
    var section by remember { mutableStateOf(state.appsSection) }
    val chips = listOf("All") + AppsFeed.sections
    val entries = remember(state.apps, section) {
        AppsFeed.inSection(state.apps, section)
    }
    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(chips) { chip ->
                val sel = chip == section
                Box(Modifier.clip(RoundedCornerShape(20.dp))
                    .background(if (sel) TK.Navy else Color.White)
                    .clickable { section = chip; state.appsSection = chip }
                    .padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(chip, color = if (sel) Color.White else TK.Ink,
                        style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
        if (state.loadingApps) LinearProgressIndicator(Modifier.fillMaxWidth(), color = TK.Red)
        LazyColumn(Modifier.fillMaxSize(), state = state.appsList) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(10.dp)).background(TK.Navy).padding(16.dp)) {
                    Text("APPS DISCOVERY", style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB9C9DA))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Trending, new and open-source Android apps — " +
                            "found live from GitHub, Product Hunt, APKMirror, " +
                            "F-Droid and app blogs.",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${state.apps.size} apps & stories · last updated " +
                            timeAgo(state.prefs.lastAppsRefresh).ifBlank { "—" } +
                            " · works offline from cache",
                        color = Color(0xFFB9C9DA),
                        style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
            }
            if (entries.isEmpty() && !state.loadingApps) {
                item {
                    Column(Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No apps here yet. Connect once and TechKura " +
                            "will fetch the latest trending apps.",
                            color = TK.Muted)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onRefresh,
                            colors = ButtonDefaults.buttonColors(containerColor = TK.Navy)) {
                            Text("Refresh apps")
                        }
                    }
                }
            }
            items(entries, key = { it.id }) { entry -> AppCard(state, entry) }
            item {
                Text("Sources: GitHub (real star counts), Product Hunt, " +
                    "APKMirror, F-Droid, It's FOSS, Android Police, " +
                    "9to5Google, Android Authority, XDA, Beebom, " +
                    "Guiding Tech, Droid Life, Android Central, " +
                    "TechCrunch Apps, How-To Geek, MakeUseOf, gHacks, " +
                    "Hacker News, Google News. No fake ratings or downloads.",
                    style = MaterialTheme.typography.bodySmall, color = TK.Muted,
                    modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
fun AppCard(state: AppState, entry: AppsFeed.AppEntry) {
    val context = LocalContext.current
    val saved = entry.id in state.savedIds
    Row(Modifier.fillMaxWidth().background(Color.White)
        .clickable { state.push(Overlay.Article(entry.toNewsItem())) }
        .padding(horizontal = 16.dp, vertical = 14.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(entry.sourceName.uppercase(),
                    style = MaterialTheme.typography.labelSmall, color = TK.Red)
                entry.badges.forEach { badge ->
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(4.dp))
                        .background(if (badge == "OPEN SOURCE") TK.Green else TK.Red)
                        .padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(badge, color = Color.White,
                            style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            EllipsisText(entry.title, MaterialTheme.typography.titleMedium, 3)
            if (entry.summary.isNotBlank() &&
                !entry.title.contains(entry.summary.take(40))) {
                Spacer(Modifier.height(4.dp))
                EllipsisText(entry.summary, MaterialTheme.typography.bodySmall, 3, TK.Muted)
            }
            Spacer(Modifier.height(6.dp))
            Text(timeAgo(entry.publishedAt) +
                if (entry.sections.isNotEmpty())
                    " · " + entry.sections.joinToString(" · ") else "",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
            Spacer(Modifier.height(10.dp))
            // Front actions: read / save / share / get — icons on the
            // card itself, no tap-through menus.
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(TK.Navy)
                    .clickable { state.push(Overlay.Article(entry.toNewsItem())) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text("Read ›", color = Color.White,
                        style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                FrontIconButton(Icons.Bookmark, if (saved) "Saved" else "Save",
                    tint = if (saved) TK.Red else TK.Navy) {
                    state.toggleSaved(entry.id)
                    state.toast = if (saved) "Removed from Saved" else "Saved"
                }
                FrontIconButton(Icons.Share, "Share", tint = TK.Navy) {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${entry.title}\n${entry.link}")
                    }
                    context.startActivity(Intent.createChooser(send, "Share app"))
                }
                if (entry.getLink != null) {
                    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(TK.ChipBg)
                        .clickable {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(entry.getLink)))
                            } catch (_: Exception) {
                                state.toast = "Could not open link"
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Download, contentDescription = "Get app",
                                tint = TK.Navy, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(entry.getLabel ?: "Get app", color = TK.Navy,
                                style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
        if (entry.imageUrl != null) {
            Spacer(Modifier.width(12.dp))
            NetImage(entry.imageUrl, Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)))
        }
    }
    Hairline()
}

@Composable
private fun FrontIconButton(
    icon: ImageVector, label: String, tint: Color, onClick: () -> Unit,
) {
    Box(Modifier.size(38.dp).clip(RoundedCornerShape(19.dp)).background(TK.ChipBg)
        .clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = tint,
            modifier = Modifier.size(19.dp))
    }
}

/** Home strip: top trending apps with front actions + See all. */
@Composable
fun TrendingAppsSection(state: AppState) {
    val top = AppsFeed.inSection(state.apps, AppsFeed.TRENDING).take(5)
    if (top.isEmpty()) return
    SectionHeader("Trending Apps", "See all") { state.goTab(Tab.Apps) }
    top.forEach { entry -> AppCard(state, entry) }
}

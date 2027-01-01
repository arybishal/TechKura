package com.arybishal.techkura.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(state: AppState, onRefresh: () -> Unit) {
    var section by remember { mutableStateOf(state.appsSection) }
    val chips = listOf("All") + AppsFeed.sections
    val entries = remember(state.apps, section) {
        AppsFeed.inSection(state.apps, section)
    }
    Column(Modifier.fillMaxSize().padding(top = 130.dp)) {
        ChipScrollRow(chips, section) { chip -> section = chip; state.appsSection = chip }
        if (state.loadingApps) LinearProgressIndicator(Modifier.fillMaxWidth(), color = TK.Accent)
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = state.loadingApps, onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state.appsList, contentPadding = PaddingValues(bottom = Space.dockClearance)) {
            if (state.loadingApps && entries.isEmpty()) item { SkeletonList(5) }
            item {
                GlassCard(Modifier.fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("APPS DISCOVERY", style = MaterialTheme.typography.labelSmall,
                        color = TK.Accent)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Trending, new and open-source Android apps — " +
                            "found live from GitHub, Product Hunt, APKMirror, " +
                            "F-Droid and app blogs.",
                        color = TK.Ink,
                        style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${state.apps.size} apps & stories · last updated " +
                            timeAgo(state.prefs.lastAppsRefresh).ifBlank { "—" } +
                            " · works offline from cache" +
                            state.prefs.githubStatus.takeIf { it.isNotBlank() }
                                ?.let { "\n$it" }.orEmpty(),
                        color = TK.Muted,
                        style = MaterialTheme.typography.bodySmall)
                }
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
                            colors = ButtonDefaults.buttonColors(containerColor = TK.Accent)) {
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
}

@Composable
fun AppCard(state: AppState, entry: AppsFeed.AppEntry) {
    val context = LocalContext.current
    val saved = entry.id in state.savedIds
    GlassCard(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        onClick = { state.push(Overlay.Article(entry.toNewsItem())) },
    ) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Column(Modifier.weight(1f)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(entry.sourceName.uppercase(), maxLines = 1,
                    style = MaterialTheme.typography.labelSmall, color = TK.Accent)
                entry.badges.forEach { badge ->
                    Box(Modifier.clip(RoundedCornerShape(4.dp))
                        .background(if (badge == "OPEN SOURCE") TK.Green else TK.Accent)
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
                EllipsisText(displaySummary(entry.summary), MaterialTheme.typography.bodySmall, 3, TK.Muted)
            }
            Spacer(Modifier.height(6.dp))
            Text(timeAgo(entry.publishedAt) +
                if (entry.sections.isNotEmpty())
                    " · " + entry.sections.joinToString(" · ") else "",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
            Spacer(Modifier.height(10.dp))
            // Front actions: read / save / share / get — icons on the
            // card itself, no tap-through menus.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.heightIn(min = Space.touchTarget)
                    .clip(RoundedCornerShape(999.dp)).background(TK.Accent.copy(alpha = 0.88f))
                    .pressable { state.push(Overlay.Article(entry.toNewsItem())) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center) {
                    Text("Read", color = Color.White,
                        style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                FrontIconButton(Icons.Bookmark, if (saved) "Saved" else "Save",
                    tint = if (saved) TK.Accent else TK.Ink) {
                    state.toggleSavedWithUndo(entry.id)
                }
                FrontIconButton(Icons.Share, "Share", tint = TK.Ink) {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${entry.title}\n${entry.link}")
                    }
                    context.startActivity(Intent.createChooser(send, "Share app"))
                }
                if (entry.getLink != null) {
                    Box(Modifier.heightIn(min = Space.touchTarget)
                        .clip(RoundedCornerShape(999.dp))
                        .background(GlassTokens.GlassSurface.copy(alpha = GlassTokens.ChipAlpha))
                        .pressable {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(entry.getLink)))
                            } catch (_: Exception) {
                                state.toast = "Could not open link"
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Download, contentDescription = "Get app",
                                tint = TK.Accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(entry.getLabel ?: "Get app", color = TK.Accent,
                                style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
        if (entry.imageUrl != null) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
                .background(TK.ChipBg)) {
                NetImage(entry.imageUrl, Modifier.fillMaxSize())
            }
        }
    }
    }
}

@Composable
private fun FrontIconButton(
    icon: ImageVector, label: String, tint: Color, onClick: () -> Unit,
) {
    Box(Modifier.size(Space.touchTarget).pressable { onClick() },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp).clip(CircleShape)
            .background(GlassTokens.GlassSurface.copy(alpha = GlassTokens.ChipAlpha)),
            contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = tint,
                modifier = Modifier.size(18.dp))
        }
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

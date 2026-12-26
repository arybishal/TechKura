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
import com.arybishal.techkura.data.LaunchFeed
import com.arybishal.techkura.data.NewsItem

/**
 * Live launch sections (v2.0.0): built automatically from fetched
 * launch/rumour news (LaunchFeed), grouped by device, source + date
 * on every card, tap opens the full article. No hardcoded device
 * list — a phone leaves Upcoming by itself once launch news lands.
 */

@Composable
fun UpcomingLaunchesSection(state: AppState) {
    LaunchGroupSection(
        state = state,
        title = "Upcoming Launches · Live",
        groups = LaunchFeed.upcoming(state.launchGroups),
        badge = "UPCOMING",
        emptyText = "Searching live launch news… upcoming phones will " +
            "appear here automatically as leaks and teasers are reported.",
    )
}

@Composable
fun RecentlyLaunchedSection(state: AppState) {
    LaunchGroupSection(
        state = state,
        title = "Recently Launched · Live",
        groups = LaunchFeed.launched(state.launchGroups),
        badge = "LAUNCHED",
        emptyText = "Searching live launch news… newly launched phones " +
            "will appear here automatically.",
    )
}

@Composable
private fun LaunchGroupSection(
    state: AppState,
    title: String,
    groups: List<LaunchFeed.LaunchGroup>,
    badge: String,
    emptyText: String,
) {
    SectionHeader(title)
    val updated = state.prefs.lastLaunchRefresh
    Text(
        "Auto-found from live tech news" +
            if (updated > 0) " · updated ${timeAgo(updated)}" else " · updating…",
        style = MaterialTheme.typography.bodySmall, color = TK.Muted,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
    Spacer(Modifier.height(10.dp))
    if (groups.isEmpty()) {
        Text(
            emptyText, color = TK.Muted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        return
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(groups.take(14), key = { it.device + it.kind }) { group ->
            LaunchGroupCard(state, group, badge)
        }
    }
}

@Composable
private fun LaunchGroupCard(
    state: AppState,
    group: LaunchFeed.LaunchGroup,
    badge: String,
) {
    val latest = group.latest
    GlassCard(
        modifier = Modifier.width(240.dp),
        onClick = { state.push(Overlay.Article(latest)) },
    ) {
    Column(Modifier.fillMaxWidth().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(RoundedCornerShape(4.dp))
                    .background(if (badge == "LAUNCHED") TK.Green else TK.Accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(badge, color = Color.White,
                    style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "${group.stories.size} ${if (group.stories.size == 1) "story" else "stories"}",
                style = MaterialTheme.typography.labelSmall, color = TK.Muted,
            )
        }
        Spacer(Modifier.height(10.dp))
        if (latest.imageUrl != null) {
            NetImage(latest.imageUrl,
                Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp)))
            Spacer(Modifier.height(10.dp))
        }
        EllipsisText(group.device, MaterialTheme.typography.titleMedium, 2)
        Spacer(Modifier.height(4.dp))
        EllipsisText(latest.title, MaterialTheme.typography.bodySmall, 3, TK.Muted)
        Spacer(Modifier.height(8.dp))
        Text(
            "${latest.sourceName} · ${timeAgo(latest.publishedAt)}",
            style = MaterialTheme.typography.bodySmall, color = TK.Accent,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.clip(RoundedCornerShape(999.dp)).background(TK.Accent.copy(alpha = 0.88f))
                .clickable { state.push(Overlay.Article(latest)) }
                .padding(horizontal = 14.dp, vertical = 7.dp),
        ) {
            Text("Read article ›", color = Color.White,
                style = MaterialTheme.typography.labelMedium)
        }
        group.stories.drop(1).take(2).forEach { story: NewsItem ->
            Spacer(Modifier.height(8.dp))
            Hairline()
            Spacer(Modifier.height(8.dp))
            Column(Modifier.clickable { state.push(Overlay.Article(story)) }) {
                EllipsisText(story.title, MaterialTheme.typography.bodySmall, 2)
                Text(
                    "${story.sourceName} · ${timeAgo(story.publishedAt)}",
                    style = MaterialTheme.typography.labelSmall, color = TK.Muted,
                )
            }
        }
    }
    }
}

package com.arybishal.techkura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun SavedScreen(state: AppState) {
    val savedNews = state.news.filter { it.id in state.savedIds }
    val savedApps = state.apps.filter { it.id in state.savedIds }
    LazyColumn(Modifier.fillMaxSize(), state = state.savedList, contentPadding = PaddingValues(top = 130.dp, bottom = 96.dp)) {
        item { ScreenTopBar(state, "Saved") }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                listOf(
                    Triple("Notifications", "${state.unreadAlerts} unread",
                        Icons.Bell) to { state.push(Overlay.Notifications) },
                    Triple("Settings", "Topics, updates, offline data, recent features",
                        Icons.Settings) to { state.push(Overlay.Settings) },
                ).forEach { (info, action) ->
                    val (title, sub, icon) = info
                    GlassCard(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        onClick = action,
                    ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = TK.Accent)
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
        }
        if (savedApps.isNotEmpty()) {
            item { SectionHeader("Saved Apps") }
            items(savedApps, key = { it.id }) { entry -> AppCard(state, entry) }
        }
        item { SectionHeader("Saved Articles") }
        if (savedNews.isEmpty() && savedApps.isEmpty()) item {
            Text("Nothing saved yet. Tap the bookmark icon on any article or app card.",
                color = TK.Muted, modifier = Modifier.padding(horizontal = 16.dp))
        }
        items(savedNews, key = { it.id }) { item -> NewsRow(state, item) }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

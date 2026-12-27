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

@Composable
fun ScreenTopBar(state: AppState, title: String, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
        .glassTintBar(),
        verticalAlignment = Alignment.CenterVertically) {
        BarIconButton(Icons.Back, "Back") { state.popOverlay() }
        Text(title, style = MaterialTheme.typography.titleLarge, color = TK.Ink,
            modifier = Modifier.weight(1f))
        actions()
    }
}

/** Search built-in phones first; fetch live from the web if not listed. */
@Composable
fun NotificationsScreen(state: AppState) {
    // Opening the inbox clears the badge — unread must not grow forever.
    LaunchedEffect(Unit) {
        if (state.alerts.any { !it.read }) {
            state.alerts = state.alerts.map { it.copy(read = true) }
            state.prefs.saveAlerts(state.alerts)
        }
    }
    Column(Modifier.fillMaxSize().padding(top = 130.dp, bottom = 84.dp)) {
        ScreenTopBar(state, "Notifications") {
            TextButton(onClick = {
                state.alerts = state.alerts.map { it.copy(read = true) }
                state.prefs.saveAlerts(state.alerts)
            }) { Text("Mark all read", color = TK.Accent) }
            TextButton(onClick = {
                state.alerts = emptyList()
                state.prefs.saveAlerts(emptyList())
            }) { Text("Clear", color = TK.Accent) }
        }
        if (state.alerts.isEmpty()) {
            Text("No notifications yet. Latest news, AI model " +
                "launches, upcoming phones and app updates will appear here.",
                color = TK.Muted, modifier = Modifier.padding(24.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), state = state.notificationsList) {
            items(state.alerts) { alert ->
                val icon = when (alert.type) {
                    "launch" -> Icons.Phone
                    "update" -> Icons.Refresh
                    "ai" -> Icons.Spark
                    "news" -> Icons.News
                    else -> Icons.Phone
                }
                GlassCard(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    onClick = {
                        state.alerts = state.alerts.map {
                            if (it.id == alert.id) it.copy(read = true) else it
                        }
                        state.prefs.saveAlerts(state.alerts)
                        when (alert.type) {
                            "launch" -> state.goTab(Tab.Home)
                            "update" -> state.push(Overlay.Settings)
                            "ai", "news" -> state.news.firstOrNull { it.id == alert.targetId }
                                ?.let { state.push(Overlay.Article(it)) }
                                ?: run {
                                    state.goTab(
                                        if (alert.type == "ai") Tab.AI else Tab.News)
                                }
                            else -> state.goTab(Tab.Home)
                        }
                    },
                ) {
                Row(Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (alert.read) TK.Accent.copy(alpha = 0.10f)
                            else TK.Accent.copy(alpha = 0.88f)),
                        contentAlignment = Alignment.Center) {
                        Icon(icon, null,
                            tint = if (alert.read) TK.Accent else Color.White,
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
                            .background(TK.Accent))
                    }
                }
                }
            }
        }
    }
}

package com.arybishal.techkura.ui

import android.content.Intent
import android.widget.Toast
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.res.painterResource
import com.arybishal.techkura.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arybishal.techkura.BuildConfig
import com.arybishal.techkura.data.*
import com.arybishal.techkura.update.UpdateInfo
import com.arybishal.techkura.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Home), News("News", Icons.News),
    AI("AI", Icons.Spark), Apps("Apps", Icons.Apps),
    More("More", Icons.Settings)
}

sealed interface Overlay {
    data class Article(val item: NewsItem) : Overlay
    data object Settings : Overlay
    data object Saved : Overlay
    data object Notifications : Overlay
    data object Search : Overlay
    data object Voices : Overlay
}

class AppState(val prefs: Prefs) {
    var onboarded by mutableStateOf(prefs.onboarded)
    var interests by mutableStateOf(prefs.interests)
    var tab by mutableStateOf(Tab.Home)

    /** Navigation stack: back pops exactly one screen, never exits
     *  from a detail/reader/settings screen. */
    val overlayStack = mutableStateListOf<Overlay>()
    val overlay: Overlay? get() = overlayStack.lastOrNull()
    fun push(o: Overlay) { if (overlayStack.lastOrNull() != o) overlayStack.add(o) }
    fun popOverlay(): Boolean =
        if (overlayStack.isEmpty()) false
        else { overlayStack.removeAt(overlayStack.lastIndex); true }
    fun goTab(t: Tab) { tab = t; overlayStack.clear() }

    // Scroll + filter state lives here so returning from a detail
    // screen restores the exact position instead of jumping to top.
    val homeList = LazyListState()
    val aiList = LazyListState()
    val newsList = LazyListState()
    val appsList = LazyListState()
    val moreList = LazyListState()
    val notificationsList = LazyListState()
    val savedList = LazyListState()
    val searchList = LazyListState()
    val compareScroll = ScrollState(0)
    var newsCategory by mutableStateOf("All")
    var aiCategory by mutableStateOf("All")
    var appsSection by mutableStateOf("All")
    var news by mutableStateOf<List<NewsItem>>(emptyList())
    var loadingNews by mutableStateOf(System.currentTimeMillis() - prefs.lastNewsRefresh > 30L * 60 * 1000)
    var newsError by mutableStateOf<String?>(null)
    var savedIds by mutableStateOf(prefs.savedArticles())
    var updateInfo by mutableStateOf<UpdateInfo?>(null)
    /** "Update later" pressed: no re-ask this session, ask next open. */
    var updateDismissedThisSession by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)
    var reducedMotion by mutableStateOf(prefs.reducedMotion)
    var offlineProgress by mutableStateOf<Pair<Int, Int>?>(null)
    var toastActionLabel by mutableStateOf<String?>(null)
    var toastAction: (() -> Unit)? = null
    var glassEnabled by mutableStateOf(prefs.glassEnabled)
    var glassIntensity by mutableStateOf(prefs.glassIntensity)
    var offlineBodyIds by mutableStateOf<Set<String>>(emptySet())
    var offlineBytes by mutableLongStateOf(0L)
    var offlineImageCount by mutableIntStateOf(0)
    var prefetchingBodies by mutableStateOf(false)
    var alerts by mutableStateOf<List<AlertItem>>(emptyList())
    var launchGroups by mutableStateOf<List<LaunchFeed.LaunchGroup>>(emptyList())
    var apps by mutableStateOf<List<AppsFeed.AppEntry>>(emptyList())
    var loadingApps by mutableStateOf(false)
    val unreadAlerts: Int get() = Alerts.unreadCount(alerts)

    fun refreshAlerts() { alerts = prefs.alerts() }
    /** File IO + JSON parse of every cached body: IO thread only. */
    suspend fun refreshOfflineStats() {
        val (ids, bytes, imgs) = withContext(Dispatchers.IO) {
            Triple(prefs.cachedBodies().filterValues { ArticleExtract.isFull(it.body.length) }.keys,
                prefs.offlineCacheBytes(), prefs.cachedImageCount())
        }
        offlineBodyIds = ids; offlineBytes = bytes; offlineImageCount = imgs
    }

    fun updateInterests(v: Set<String>) { interests = v; prefs.interests = v }
    fun toggleSaved(id: String) { prefs.toggleSavedArticle(id); savedIds = prefs.savedArticles() }
    /** Save/unsave with an Undo toast (swipe + front icon share this). */
    fun toggleSavedWithUndo(id: String) {
        val wasSaved = id in savedIds
        toggleSaved(id)
        toast = if (wasSaved) "Removed from Saved" else "Saved for offline reading"
        toastActionLabel = "Undo"
        toastAction = { toggleSaved(id); toast = null; toastActionLabel = null }
    }
}

suspend fun fetchNews(state: AppState, context: android.content.Context? = null) = kotlinx.coroutines.coroutineScope {
    if (state.loadingNews && state.news.isNotEmpty()) return@coroutineScope
    // Cached content first (IO), so first frame/tab clicks never wait
    // on network or on parsing the cache on the main thread.
    if (state.news.isEmpty()) {
        val cached = withContext(Dispatchers.IO) {
            Triple(state.prefs.cachedNews(), state.prefs.cachedLaunchGroups(), state.prefs.cachedApps())
        }
        if (cached.first.isNotEmpty()) state.news = cached.first
        if (cached.second.isNotEmpty()) state.launchGroups = cached.second
        if (cached.third.isNotEmpty()) state.apps = cached.third
        launch { state.refreshOfflineStats() }
        launch { withContext(Dispatchers.IO) { state.prefs.alerts() }.let { state.alerts = it } }
    }
    state.loadingNews = true; state.newsError = null
    val before = state.news
    val merged = withContext(Dispatchers.IO) {
        try { OfflinePrefetch.fetchAndCacheNews(state.prefs) }
        catch (_: Exception) { before }
    }
    state.news = merged
    launch {
        val groups = withContext(Dispatchers.IO) {
            try { LaunchFeed.refresh(state.prefs) } catch (_: Exception) { state.launchGroups }
        }
        if (groups.isNotEmpty()) state.launchGroups = groups
    }
    launch { fetchApps(state) }
    if (merged.isEmpty()) {
        state.newsError = "Could not load live news. Check internet and pull refresh."
    }
    state.loadingNews = false
    generateNewsAlerts(state)
    // Prefetch AFTER UI settles; capped inside so it can never
    // saturate CPU/network while the user is navigating.
    launch { kotlinx.coroutines.delay(4000); prefetchArticleBodies(state) }
    // Periodic latest-news notifications, if due (background alarm is
    // the main path; this covers phones that deferred the alarm).
    if (context != null) {
        val added = withContext(Dispatchers.IO) {
            try { runNewsCheck(context) } catch (_: Exception) { emptyList() }
        }
        if (added.isNotEmpty()) {
            state.news = withContext(Dispatchers.IO) { state.prefs.cachedNews() }.ifEmpty { state.news }
            state.refreshAlerts()
            state.refreshOfflineStats()
        }
    }
}

/** Refresh Apps discovery (live sources, cached offline). Stale
 *  check lives in AppsFeed.refresh; force bypasses it. */
suspend fun fetchApps(state: AppState, force: Boolean = false) {
    if (state.loadingApps) return
    state.loadingApps = true
    try {
        val entries = withContext(Dispatchers.IO) {
            try { AppsFeed.refresh(state.prefs, force) }
            catch (_: Exception) { state.apps }
        }
        if (entries.isNotEmpty()) state.apps = entries
    } finally {
        state.loadingApps = false
    }
}

/** Inbox alerts from fresh news: AI model launches + upcoming phones.
 *  De-duplicated by key in storage, so re-refreshes never repeat them. */
suspend fun generateNewsAlerts(state: AppState) {
    val now = System.currentTimeMillis()
    val incoming = mutableListOf<AlertItem>()
    if (state.prefs.notifyAi) {
        state.news.filter { AiClassify.isAi(it) && AiClassify.isLaunch(it) }
            .filter { it.publishedAt >= now - 48L * 3600 * 1000 }
            .take(5)
            .forEach { item ->
                incoming += AlertItem(
                    id = "ai-${item.id}", key = "ai:${item.id}", type = "ai",
                    title = "AI model launch",
                    body = item.title,
                    createdAt = item.publishedAt, targetId = item.id,
                )
            }
    }
    LaunchFeed.upcoming(state.launchGroups).take(5).forEach { group ->
        incoming += AlertItem(
            id = "launch-${group.device}", key = "launch:${group.device.lowercase()}",
            type = "launch",
            title = "Upcoming: ${group.device}",
            body = group.latest.title,
            createdAt = group.latestAt, targetId = group.latest.id,
        )
    }
    if (state.prefs.notifyApps) {
        AppsFeed.inSection(state.apps, AppsFeed.TRENDING)
            .filter { it.publishedAt >= now - 72L * 3600 * 1000 }
            .take(3)
            .forEach { entry ->
                incoming += AlertItem(
                    id = "app-${entry.id}", key = "app:${entry.id}",
                    type = "app",
                    title = "Trending app",
                    body = entry.title,
                    createdAt = entry.publishedAt, targetId = entry.id,
                )
            }
    }
    if (incoming.isNotEmpty()) {
        withContext(Dispatchers.IO) { state.prefs.addAlerts(incoming) }
        state.refreshAlerts()
    }
}

/** Download full article text + images for every cached story so
 *  everything fetched once stays readable offline. Capped by
 *  NewsStore/ImageStore rules; runs quietly after each refresh. */
suspend fun prefetchArticleBodies(state: AppState) {
    if (state.prefetchingBodies) return
    state.prefetchingBodies = true
    try {
        withContext(Dispatchers.IO) {
            OfflinePrefetch.prefetchBodiesAndImages(state.prefs, state.news) { done, total ->
                state.offlineProgress = done to total
            }
        }
        state.refreshOfflineStats()
    } catch (_: Exception) {
    } finally {
        state.prefetchingBodies = false
    }
}

@Composable
fun TechKuraApp(open: String = "", articleId: String = "") {
    val context = LocalContext.current
    val state = remember {
        AppState(Prefs(context)).apply {
            when (open) {
                "notifications" -> push(Overlay.Notifications)
                "settings" -> push(Overlay.Settings)
                "article" -> news.firstOrNull { it.id == articleId }
                    ?.let { push(Overlay.Article(it)) }
                    ?: push(Overlay.Notifications)
            }
        }
    }
    var lastExitPress by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = state.onboarded) {
        when (BackNav.decide(
            overlayDepth = state.overlayStack.size,
            tabIsHome = state.tab == Tab.Home,
            lastExitPressMs = lastExitPress,
            nowMs = System.currentTimeMillis(),
        )) {
            BackNav.Action.POP_OVERLAY -> state.popOverlay()
            BackNav.Action.GO_HOME -> state.goTab(Tab.Home)
            BackNav.Action.CONFIRM_EXIT -> {
                lastExitPress = System.currentTimeMillis()
                state.toast = "Press back again to exit"
            }
            BackNav.Action.EXIT ->
                (context as? android.app.Activity)?.finish()
        }
    }
    val scope = rememberCoroutineScope()
    // Listen background playback: sync foreground service/media session.
    DisposableEffect(context) {
        VoicePlayer.onPlaybackChanged = { playState, title ->
            when (playState) {
                VoicePlayState.PLAYING, VoicePlayState.LOADING ->
                    ListenService.start(context, title)
                VoicePlayState.PAUSED -> ListenService.update(context)
                else -> ListenService.stop(context)
            }
        }
        onDispose { VoicePlayer.onPlaybackChanged = null }
    }
    // Frame watchdog (ANR fix): if glass blur/lens makes frames
    // consistently slow on this phone, degrade to tint glass.
    LaunchedEffect(state.glassEnabled) {
        if (!state.glassEnabled) return@LaunchedEffect
        var slow = 0; var last = 0L; var frames = 0
        while (!GlassPerf.degraded && frames < 600) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            if (last != 0L && now - last > 50_000_000L) slow++ // >50ms frame
            last = now; frames++
            if (frames > 120 && slow > 40) GlassPerf.degraded = true
        }
    }

    LaunchedEffect(state.onboarded) {
        if (state.onboarded) {
            launch { fetchNews(state, context) }
            if (state.prefs.autoCheckUpdate) {
                launch {
                    val info = Updater.check()
                    val showCard = info != null && Updater.shouldShowUpdate(
                        info.versionName, state.prefs.skippedUpdateVersion,
                        state.updateDismissedThisSession)
                    if (showCard) state.updateInfo = info
                    if (info != null && showCard && state.prefs.notifyUpdate) {
                        val alert = AlertItem(
                            id = "update-${info.versionName}",
                            key = "update:${info.versionName}",
                            type = "update",
                            title = "TechKura v${info.versionName} available",
                            body = info.features.take(3).joinToString(" · "),
                            createdAt = System.currentTimeMillis(),
                            targetId = info.versionName,
                        )
                        val added = withContext(Dispatchers.IO) {
                            state.prefs.addAlerts(listOf(alert))
                        }
                        added.forEach { Notify.post(context, it) }
                        state.refreshAlerts()
                    }
                }
            }
        }
    }

    TechKuraTheme(state.glassEnabled, state.glassIntensity, state.reducedMotion) {
        Surface(Modifier.fillMaxSize(), color = TK.Bg) {
            if (!state.onboarded) {
                Onboarding(state)
            } else {
                // Liquid Glass topology (crash-safe): ONLY the screen
                // content is recorded; glass masthead + floating dock
                // are siblings ABOVE it (the two real-blur surfaces).
val backdrop = rememberGlassBackdrop()
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().recordGlassContent(backdrop)) {
                        when (val ov = state.overlay) {
                            is Overlay.Article -> ArticleScreen(state, ov.item)
                            Overlay.Settings -> SettingsScreen(state)
                            Overlay.Saved -> SavedScreen(state)
                            Overlay.Notifications -> NotificationsScreen(state)
                            Overlay.Search -> SearchScreen(state)
                            Overlay.Voices -> VoicesScreen(state)
                            null -> when (state.tab) {
                                Tab.Home -> HomeScreen(state) { scope.launch { fetchNews(state, context) } }
                                Tab.AI -> AiScreen(state) { scope.launch { fetchNews(state, context) } }
                                Tab.News -> NewsScreen(state) { scope.launch { fetchNews(state, context) } }
                                Tab.Apps -> AppsScreen(state) { scope.launch { fetchApps(state, force = true) } }
                                Tab.More -> MoreScreen(state)
                            }
                        }
                    }
                    Masthead(state, backdrop,
                        onRefresh = { scope.launch { fetchNews(state, context) } })
                    BottomNav(state, backdrop)
                }
            }
            state.updateInfo?.let { info -> UpdatePopup(state, info) }
            state.toast?.let { msg ->
                LaunchedEffect(msg) {
                    kotlinx.coroutines.delay(4200)
                    state.toast = null; state.toastActionLabel = null; state.toastAction = null
                }
                Box(Modifier.fillMaxSize().padding(bottom = 104.dp), contentAlignment = Alignment.BottomCenter) {
                    GlassPanel(shape = RoundedCornerShape(999.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
                            Text(msg, color = TK.Ink, style = MaterialTheme.typography.bodyMedium)
                            val label = state.toastActionLabel
                            val action = state.toastAction
                            if (label != null && action != null) {
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.heightIn(min = Space.touchTarget)
                                    .pressable { action() }
                                    .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center) {
                                    Text(label, color = TK.Accent,
                                        style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Light editorial masthead (v1.2.0 redesign): white background,
 * high-contrast ink text, logo + search + bell clear at a glance,
 * live-launches pill + date/offline strip below, thin red rule.
 * The old dark navy bar made text hard to read on device.
 */
@Composable
fun Masthead(state: AppState, backdrop: GlassBackdrop, onRefresh: () -> Unit) {
    // Floating glass masthead: sibling ABOVE the recorded content,
    // real backdrop blur + lens edge bend (kit tokens).
    Column(
        Modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .glassSurface(backdrop, RoundedCornerShape(26.dp))
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo_symbol), contentDescription = "TechKura logo",
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text("TechKura", color = TK.Ink, fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, lineHeight = 23.sp)
                Text("TECH \u00b7 AI \u00b7 APPS \u00b7 LAUNCHES", color = TK.Muted,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp, letterSpacing = 0.3.sp),
                    maxLines = 1, softWrap = false)
            }
            BarIconButton(Icons.Search, "Search news", size = 42.dp) { state.push(Overlay.Search) }
            BarIconButton(Icons.Bell, "Notifications", badge = state.unreadAlerts, size = 42.dp) {
                state.push(Overlay.Notifications)
            }
            BarIconButton(Icons.Refresh, "Refresh live data", size = 42.dp, onClick = onRefresh)
        }
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 10.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(999.dp))
                .background(TK.Accent.copy(alpha = 0.14f))
                .border(1.dp, TK.Accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                .clickable { state.goTab(Tab.Apps) }
                .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Apps, contentDescription = null, tint = TK.Accent,
                    modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Trending apps \u203a",
                    color = TK.Accent, style = MaterialTheme.typography.labelMedium,
                    maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.width(10.dp))
            val dateLabel = remember {
                java.text.SimpleDateFormat("EEE, d MMM", java.util.Locale.ENGLISH)
                    .format(java.util.Date())
            }
            val offlineAi = remember(state.news, state.offlineBodyIds) {
                state.news.count { it.id in state.offlineBodyIds && AiClassify.isAi(it) } }
            val offlineTech = (state.offlineBodyIds.size - offlineAi).coerceAtLeast(0)
            Text(
                "$dateLabel \u00b7 ${offlineTech + offlineAi} offline" +
                    when {
                        state.loadingNews -> " \u00b7 updating\u2026"
                        state.prefs.lastNewsRefresh > 0 ->
                            " \u00b7 updated ${timeAgo(state.prefs.lastNewsRefresh)}"
                        else -> ""
                    },
                color = TK.Muted, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, softWrap = false, modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Search cached news (works offline) + phones from the masthead. */
@Composable
fun SearchScreen(state: AppState) {
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val newsHits = remember(state.news, q) {
        if (q.isBlank()) emptyList() else state.news.filter {
            it.title.contains(q, true) || it.summary.contains(q, true) ||
                it.sourceName.contains(q, true) || it.category.contains(q, true)
        }.take(40)
    }
    val appHits = remember(state.apps, q) {
        if (q.isBlank()) emptyList() else state.apps.filter {
            it.title.contains(q, true) || it.summary.contains(q, true) ||
                it.sourceName.contains(q, true) ||
                it.sections.any { sec -> sec.contains(q, true) }
        }.take(30)
    }
    Column(Modifier.fillMaxSize().padding(top = 130.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BarIconButton(Icons.Back, "Back") { state.popOverlay() }
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search news, AI and apps…") },
                leadingIcon = { Icon(Icons.Search, null, tint = TK.Muted) },
                singleLine = true,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TK.Accent,
                    unfocusedBorderColor = GlassTokens.GlassBorder,
                    focusedContainerColor =
                        GlassTokens.GlassSurface.copy(alpha = GlassTokens.ChipAlpha),
                    unfocusedContainerColor =
                        GlassTokens.GlassSurface.copy(alpha = GlassTokens.ChipAlpha)),
                shape = RoundedCornerShape(999.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize(), state = state.searchList,
            contentPadding = PaddingValues(bottom = 96.dp)) {
            if (q.isBlank()) {
                item {
                    Text("Search ${state.news.size} saved stories — works offline too.", color = TK.Muted,
                        modifier = Modifier.padding(20.dp))
                }
            }
            if (appHits.isNotEmpty()) {
                item { SectionHeader("Apps") }
                items(appHits, key = { it.id }) { entry -> AppCard(state, entry) }
            }
            if (newsHits.isNotEmpty()) {
                item { SectionHeader("News") }
                items(newsHits) { item -> NewsRow(state, item) }
            }
            if (q.isNotBlank() && newsHits.isEmpty() && appHits.isEmpty()) {
                item {
                    Text("Nothing found for \"$q\" in saved stories.",
                        color = TK.Muted, modifier = Modifier.padding(20.dp))
                }
            }
        }
    }
}

@Composable
fun BottomNav(state: AppState, backdrop: GlassBackdrop) {
    // Floating glass dock: sibling ABOVE recorded content, real blur +
    // lens edge bend. Gesture physics (v2.3.0): 1:1 tracking while the
    // finger is down (NO spring trailing), release spring seeded by
    // position, flick velocity commits in flick direction, flick-back
    // cancels, rubber-band overshoot past first/last tab, haptic snap.
    val tabs = Tab.entries
    val selIndex = tabs.indexOf(state.tab).coerceAtLeast(0)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var dockWidthPx by remember { mutableStateOf(1f) }
    val haptic = rememberHaptic()
    val reduced = LocalReducedMotion.current
    val animated by androidx.compose.animation.core.animateFloatAsState(
        targetValue = selIndex.toFloat(),
        animationSpec = if (reduced) androidx.compose.animation.core.tween(0)
            else androidx.compose.animation.core.spring(
                dampingRatio = 0.75f, stiffness = 420f),
        label = "dockIndicator")
    // While dragging the indicator IS the finger position (1:1).
    val indicator = dragFraction ?: animated
    fun fractionAt(xPx: Float): Float {
        val itemW = dockWidthPx / tabs.size
        val raw = xPx / itemW - 0.5f
        val max = (tabs.size - 1).toFloat()
        // Rubber-band: progressive resistance past the ends.
        return when {
            raw < 0f -> raw * 0.35f
            raw > max -> max + (raw - max) * 0.35f
            else -> raw
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .heightIn(min = 60.dp)
                .glassSurface(backdrop, RoundedCornerShape(999.dp))
                .onSizeChanged {
                    dockWidthPx = it.width.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(tabs.size) {
                    val tracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            tracker.resetTracking()
                            tracker.addPosition(
                                System.nanoTime() / 1_000_000, it)
                            dragFraction = fractionAt(it.x)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            tracker.addPosition(
                                change.uptimeMillis, change.position)
                            dragFraction = fractionAt(change.position.x)
                        },
                        onDragEnd = {
                            val velocity = try {
                                tracker.calculateVelocity().x
                            } catch (_: Exception) { 0f }
                            val current = dragFraction ?: selIndex.toFloat()
                            val target = when {
                                velocity > Motion.DOCK_FLICK_VELOCITY ->
                                    (kotlin.math.floor(current).toInt() + 1)
                                velocity < -Motion.DOCK_FLICK_VELOCITY ->
                                    kotlin.math.ceil(current).toInt() - 1
                                else -> kotlin.math.round(current).toInt()
                            }.coerceIn(0, tabs.size - 1)
                            dragFraction = null
                            if (target != selIndex) haptic()
                            state.goTab(tabs[target])
                        },
                        onDragCancel = { dragFraction = null },
                    )
                }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val itemW = maxWidth / tabs.size
            val density = androidx.compose.ui.platform.LocalDensity.current
            Box(
                Modifier.graphicsLayer {
                        translationX = with(density) {
                            (itemW * indicator + 5.dp).toPx()
                        }
                    }
                    .width(itemW - 10.dp).height(44.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(TK.Accent.copy(alpha = GlassTokens.SelectedAlpha),
                        RoundedCornerShape(999.dp))
                    .border(1.dp, TK.Accent.copy(alpha = 0.35f),
                        RoundedCornerShape(999.dp)))
            Row(Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { i, t ->
                    val sel = (dragFraction?.let {
                        kotlin.math.round(it).toInt() } ?: selIndex) == i &&
                        state.overlay == null
                    Column(
                        Modifier.weight(1f).heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .semantics {
                                contentDescription = t.label
                                selected = sel
                            }
                            .pressable { state.goTab(t) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(t.icon, contentDescription = null,
                            tint = if (sel) TK.Accent else Color(0xFF3A3A3C),
                            modifier = Modifier.size(24.dp))
                        Text(t.label,
                            color = if (sel) TK.Accent else Color(0xFF3A3A3C),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (sel) FontWeight.SemiBold
                                else FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
fun Onboarding(state: AppState) {
    var page by remember { mutableIntStateOf(0) }
    BackHandler(enabled = page > 0) { page-- }
    var picked by remember { mutableStateOf(state.interests) }
    val slides = listOf(
        Triple("Tech & AI News", "Live headlines from GSMArena, Android Authority, Gadgets 360, The Verge and more — full articles readable inside the app.", Icons.News),
        Triple("AI Updates Daily", "Model launches, research and tools from OpenAI, DeepMind, Hugging Face and many more AI sources.", Icons.Spark),
        Triple("Live Phone Launches", "Upcoming and just-launched phones found automatically from live tech news — never an outdated list.", Icons.Phone),
        Triple("Trending Apps", "New, trending and open-source Android apps found live from GitHub, Product Hunt, F-Droid and app blogs.", Icons.Apps),
    )
    fun finish() {
        state.updateInterests(picked)
        state.prefs.onboarded = true
        state.onboarded = true
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
        .padding(horizontal = 24.dp)) {
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
        .padding(top = 24.dp, bottom = 16.dp)) {
        Image(painterResource(R.drawable.logo_full), contentDescription = "TechKura logo",
            modifier = Modifier.size(120.dp).clip(RoundedCornerShape(20.dp)))
        Spacer(Modifier.height(20.dp))
        if (page < slides.size) {
            val (title, body, icon) = slides[page]
            GlassCard(shape = RoundedCornerShape(24.dp)) {
                Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = TK.Accent,
                        modifier = Modifier.size(42.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = TK.Ink)
            Spacer(Modifier.height(12.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge, color = TK.Muted)
        } else {
            Text("What do you follow?", style = MaterialTheme.typography.headlineMedium, color = TK.Ink)
            Spacer(Modifier.height(8.dp))
            Text("Pick your topics. TechKura will surface these first. You can change them anytime in Settings.",
                style = MaterialTheme.typography.bodyLarge, color = TK.Muted)
            Spacer(Modifier.height(20.dp))
            listOf("Phone launches", "AI models", "Android", "Apps", "Reviews", "Gadgets").forEach { topic ->
                val sel = topic in picked
                GlassCard(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    shape = RoundedCornerShape(20.dp),
                    onClick = { picked = if (sel) picked - topic else picked + topic },
                ) {
                    Row(Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(topic, style = MaterialTheme.typography.titleMedium,
                            color = TK.Ink, modifier = Modifier.weight(1f))
                        if (sel) Icon(Icons.Check, null, tint = TK.Accent)
                    }
                }
            }
        }
      }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
            repeat(slides.size + 1) { i ->
                Box(Modifier.padding(horizontal = 3.dp).size(width = if (i == page) 22.dp else 8.dp, height = 8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(if (i == page) TK.Accent else TK.Hairline))
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton(
                text = "Skip",
                primary = false,
                modifier = Modifier.heightIn(min = 54.dp).widthIn(min = 104.dp),
                onClick = { finish() },
            )
            GlassButton(
                text = if (page < slides.size) "Next" else "Get started",
                primary = true,
                modifier = Modifier.weight(1f).heightIn(min = 54.dp),
                onClick = { if (page < slides.size) page++ else finish() },
            )
        }
    }
}

@Composable
fun NewsRow(state: AppState, item: NewsItem, showThumb: Boolean = true) {
    // Swipe right to save/unsave with Undo toast (v2.3.0); card
    // follows the finger 1:1 and springs back on release.
    var swipeX by remember(item.id) { mutableFloatStateOf(0f) }
    val haptic = rememberHaptic()
    Box(Modifier.fillMaxWidth()
        .graphicsLayer { translationX = swipeX }
        .pointerInput(item.id) {
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, dragAmount ->
                    // Only claim clearly-horizontal rightward swipes so
                    // vertical scrolling and dock drags stay untouched.
                    if (swipeX > 0f || dragAmount > 6f) {
                        change.consume()
                        swipeX = (swipeX + dragAmount).coerceIn(0f, 220f)
                    }
                },
                onDragEnd = {
                    if (swipeX > 160f) {
                        haptic()
                        state.toggleSavedWithUndo(item.id)
                    }
                    swipeX = 0f
                },
                onDragCancel = { swipeX = 0f },
            )
        }) {
    GlassCard(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        onClick = { state.push(Overlay.Article(item)) },
    ) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Column(Modifier.weight(1f)) {
            Text("${item.category.uppercase()} · ${item.sourceName.uppercase()}",
                style = MaterialTheme.typography.labelSmall, color = TK.Accent)
            Spacer(Modifier.height(4.dp))
            EllipsisText(item.title, MaterialTheme.typography.titleMedium, 3)
            if (item.summary.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                EllipsisText(remember(item.id) { displaySummary(item.summary) }, MaterialTheme.typography.bodySmall, 2, TK.Muted)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(timeAgo(item.publishedAt), style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                if (remember(item.id) { AiClassify.isLaunch(item) }) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(TK.Accent)
                        .padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text("MODEL LAUNCH", color = Color.White,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (item.id in state.offlineBodyIds) {
                    Spacer(Modifier.width(8.dp))
                    Text("Offline ready", style = MaterialTheme.typography.labelSmall,
                        color = TK.Green)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.heightIn(min = Space.touchTarget)
                    .pressable { state.push(Overlay.Article(item)) }
                    .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.CenterStart) {
                    Text("Read \u203a", color = TK.Accent,
                        style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.weight(1f))
                val ctx = LocalContext.current
                val saved = item.id in state.savedIds
                Box(Modifier.size(Space.touchTarget)
                    .pressable { state.toggleSavedWithUndo(item.id) },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(999.dp))
                        .background(TK.Accent.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Bookmark, contentDescription = if (saved) "Saved, tap to remove" else "Save article",
                            tint = if (saved) TK.Accent else TK.Ink, modifier = Modifier.size(18.dp))
                    }
                }
                Box(Modifier.size(Space.touchTarget)
                    .pressable {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.link}")
                        }
                        ctx.startActivity(Intent.createChooser(send, "Share article"))
                    }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(999.dp))
                        .background(TK.Accent.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Share, contentDescription = "Share article",
                            tint = TK.Ink, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (showThumb && item.imageUrl != null) {
            Spacer(Modifier.width(12.dp))
            // Reserved 84dp media slot: card height never jumps when
            // the photo arrives (layout-shift rule).
            Box(Modifier.size(84.dp).clip(RoundedCornerShape(16.dp))
                .background(TK.ChipBg)) {
                NetImage(item.imageUrl, Modifier.fillMaxSize(), showPlaceholder = false)
            }
        }
    }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullRefresh(state: AppState, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = state.loadingNews,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) { content() }
}

@Composable
fun HomeScreen(state: AppState, onRefresh: () -> Unit) {
    val news = state.news
    // Computed ONCE per news list, never per item/recomposition
    // (digest-in-filter was O(n^2) classification on the main thread).
    val hero = remember(news) {
        news.firstOrNull { !it.imageUrl.isNullOrBlank() && !AiClassify.isAi(it) }
            ?: news.firstOrNull { !it.imageUrl.isNullOrBlank() } ?: news.firstOrNull() }
    val digest = remember(news) { AiClassify.todayDigest(news) }
    val topAi = remember(digest, hero) { digest.topStories.firstOrNull { it.id != hero?.id } }
    val latest = remember(news, hero, topAi) {
        news.filter { it.id != hero?.id && it.id != topAi?.id }.take(12) }
    PullRefresh(state, onRefresh) {
    LazyColumn(Modifier.fillMaxSize(), state = state.homeList, contentPadding = PaddingValues(top = Space.mastheadClearance, bottom = Space.dockClearance)) {
        item {
            if (state.loadingNews && news.isEmpty()) SkeletonList(4)
            state.newsError?.let { err ->
                Column(Modifier.fillMaxWidth().background(Color.White).padding(20.dp)) {
                    Text(err, color = TK.Ink)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(containerColor = TK.Accent)) {
                        Text("Retry")
                    }
                }
            }
            hero?.let { hero ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    onClick = { state.push(Overlay.Article(hero)) },
                ) {
                Column(Modifier.fillMaxWidth()) {
                    if (!hero.imageUrl.isNullOrBlank()) NetImage(hero.imageUrl, Modifier.fillMaxWidth().height(220.dp), showPlaceholder = false, zoom = 1.28f, alignment = Alignment.TopCenter)
                    Column(Modifier.padding(16.dp)) {
                        Text("TOP STORY · ${hero.sourceName.uppercase()}",
                            style = MaterialTheme.typography.labelSmall, color = TK.Accent)
                        Spacer(Modifier.height(6.dp))
                        Text(hero.title, style = MaterialTheme.typography.titleLarge, color = TK.Ink)
                        if (hero.summary.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            EllipsisText(displaySummary(hero.summary), MaterialTheme.typography.bodyMedium, 3, TK.Muted)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(timeAgo(hero.publishedAt), style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.clip(RoundedCornerShape(999.dp))
                                .background(TK.Accent.copy(alpha = 0.88f))
                                .clickable { state.push(Overlay.Article(hero)) }
                                .padding(horizontal = 14.dp, vertical = 7.dp)) {
                                Text("Read \u203a", color = Color.White,
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                }
            }
        }
        item {
            if (topAi != null) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    onClick = { state.goTab(Tab.AI) },
                ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("TODAY IN AI" +
                        if (digest.totalToday > 0) " · ${digest.totalToday} STORIES" else "",
                        style = MaterialTheme.typography.labelSmall, color = TK.Accent)
                    Spacer(Modifier.height(6.dp))
                    EllipsisText(topAi.title, MaterialTheme.typography.titleMedium, 2)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.clip(RoundedCornerShape(999.dp))
                        .background(TK.Accent.copy(alpha = 0.88f))
                        .clickable { state.push(Overlay.Article(topAi)) }
                        .padding(horizontal = 14.dp, vertical = 7.dp)) {
                        Text("Read \u203a", color = Color.White,
                            style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Model launches, research, tools — A-to-Z AI updates ›",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                }
            }
        }
        item { UpcomingLaunchesSection(state) }
        item { RecentlyLaunchedSection(state) }
        item { TrendingAppsSection(state) }
        item { SectionHeader("Latest News", "See all") { state.goTab(Tab.News) } }
        items(latest, key = { it.id }) { item -> NewsRow(state, item) }
        item {
            Text("Live data · last updated ${timeAgo(state.prefs.lastNewsRefresh).ifBlank { "—" }}",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted,
                modifier = Modifier.padding(16.dp))
        }
    }
    }
}

@Composable
fun NewsScreen(state: AppState, onRefresh: () -> Unit) {
    var category by remember { mutableStateOf(state.newsCategory) }
    val cats = listOf("All", "AI", "Phones", "Android", "Reviews", "Gadgets", "Tech")
    val filtered = remember(state.news, category) { when (category) {
        "All" -> state.news.filter { !AiClassify.isAi(it) }
        "AI" -> state.news.filter { AiClassify.isAi(it) }
        else -> state.news.filter { it.category == category }
    } }
    Column(Modifier.fillMaxSize().padding(top = 130.dp)) {
        ChipScrollRow(cats, category) { cat -> category = cat; state.newsCategory = cat }
        if (state.loadingNews) LinearProgressIndicator(Modifier.fillMaxWidth(), color = TK.Accent)
        if (filtered.isEmpty() && !state.loadingNews) {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No stories in this category yet.", color = TK.Muted)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(containerColor = TK.Accent)) {
                    Text("Refresh live data")
                }
            }
        }
        PullRefresh(state, onRefresh) {
        LazyColumn(Modifier.fillMaxSize(), state = state.newsList, contentPadding = PaddingValues(bottom = Space.dockClearance)) {
            if (state.loadingNews && filtered.isEmpty()) item { SkeletonList(5) }
            items(filtered, key = { it.id }) { item -> NewsRow(state, item) }
        }
        }
    }
}

@Composable
fun ArticleScreen(state: AppState, item: NewsItem) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val cached = remember(item.id) { state.prefs.cachedBody(item.id) }
    var savedAt by remember(item.id) { mutableStateOf(cached?.savedAt ?: 0L) }
    var paragraphs by remember(item.id) {
        mutableStateOf(
            when {
                cached != null -> cached.body.split("\n\n").filter { it.isNotBlank() }
                item.body.length > 400 -> item.body.split("\n\n").filter { it.isNotBlank() }
                item.summary.isNotBlank() -> listOf(displaySummary(item.summary))
                else -> emptyList()
            }
        )
    }
    var heroImage by remember(item.id) { mutableStateOf(item.imageUrl) }
    val initialChars = paragraphs.sumOf { it.length }
    var loading by remember(item.id) {
        mutableStateOf(initialChars < ArticleExtract.FULL_MIN_CHARS)
    }
    var loadFailed by remember(item.id) { mutableStateOf(false) }
    var retryTick by remember(item.id) { mutableStateOf(0) }
    var fontScale by remember { mutableFloatStateOf(state.prefs.readerFontScale) }
    val readerScroll = rememberScrollState()
    // Resume reading position (v2.3.0).
    LaunchedEffect(item.id) {
        val pos = state.prefs.readerPosition(item.id)
        if (pos > 0) readerScroll.scrollTo(pos)
    }
    DisposableEffect(item.id) {
        onDispose { state.prefs.saveReaderPosition(item.id, readerScroll.value) }
    }
    val scope = rememberCoroutineScope()
    // A cached/feed description is NOT the full article: whenever the
    // text on hand is short, fetch the original page and extract full.
    LaunchedEffect(item.id, retryTick) {
        if (paragraphs.sumOf { it.length } < ArticleExtract.FULL_MIN_CHARS) {
            loading = true; loadFailed = false
            val fetched = withContext(Dispatchers.IO) {
                ArticleExtract.fetchFull(item.link)
            }
            withContext(Dispatchers.IO) {
                state.prefs.recordExtraction(
                    ArticleExtract.domainOf(item.link),
                    fetched != null && ArticleExtract.isFull(fetched.charCount),
                    fetched?.charCount ?: 0)
            }
            if (fetched != null) {
                val res = fetched
                if (res.charCount > paragraphs.sumOf { it.length }) {
                    paragraphs = res.paragraphs
                    withContext(Dispatchers.IO) {
                        state.prefs.saveBody(item.id, res.paragraphs.joinToString("\n\n"))
                    }
                    savedAt = System.currentTimeMillis()
                    state.refreshOfflineStats()
                } else if (res.paragraphs.isEmpty()) {
                    loadFailed = true
                }
                if (heroImage == null) heroImage = res.imageUrl
            } else {
                loadFailed = true
            }
            loading = false
        }
    }
    Column(Modifier.fillMaxSize().padding(top = 130.dp, bottom = 84.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .glassTintBar(),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.popOverlay() }) { Icon(Icons.Back, "Back", tint = TK.Ink) }
            Text(item.sourceName, style = MaterialTheme.typography.titleSmall, color = TK.Accent,
                modifier = Modifier.weight(1f))
            IconButton(onClick = { state.toggleSavedWithUndo(item.id) }) {
                Icon(Icons.Bookmark, "Save", tint = if (item.id in state.savedIds) TK.Accent else TK.Muted)
            }
            // Reader text size A- / A+ (front controls, persisted).
            Box(Modifier.size(Space.touchTarget).pressable {
                    fontScale = (fontScale - 0.15f).coerceAtLeast(0.85f)
                    state.prefs.readerFontScale = fontScale
                }, contentAlignment = Alignment.Center) {
                Text("A-", color = TK.Muted, style = MaterialTheme.typography.labelLarge)
            }
            Box(Modifier.size(Space.touchTarget).pressable {
                    fontScale = (fontScale + 0.15f).coerceAtMost(1.4f)
                    state.prefs.readerFontScale = fontScale
                }, contentAlignment = Alignment.Center) {
                Text("A+", color = TK.Muted, style = MaterialTheme.typography.titleMedium)
            }
            IconButton(onClick = {
                clipboard.setText(AnnotatedString(
                    ArticleCopy.build(item.title, paragraphs, item.sourceName, item.link)))
                Toast.makeText(context, "Article copied", Toast.LENGTH_SHORT).show()
            }) { Icon(Icons.Copy, "Copy article", tint = TK.Muted) }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.link}")
                }
                context.startActivity(Intent.createChooser(send, "Share article"))
            }) { Icon(Icons.Share, "Share", tint = TK.Muted) }
        }
        ListenBar(state, item.title, paragraphs)
        Column(Modifier.fillMaxSize().verticalScroll(readerScroll),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (!heroImage.isNullOrBlank()) NetImage(heroImage, Modifier.fillMaxWidth().height(230.dp), showPlaceholder = false, zoom = 1.28f, alignment = Alignment.TopCenter)
            SelectionContainer {
            // Max reading measure 680dp (tablet/LDPlayer lines stay readable).
            Column(Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(18.dp)) {
                Text("${item.category.uppercase()} · ${item.sourceName.uppercase()} · ${timeAgo(item.publishedAt).uppercase()}",
                    style = MaterialTheme.typography.labelSmall, color = TK.Accent)
                Spacer(Modifier.height(8.dp))
                Text(item.title, style = MaterialTheme.typography.headlineMedium, color = TK.Ink)
                if (savedAt > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text("Offline ready · saved " +
                        java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH)
                            .format(java.util.Date(savedAt)),
                        style = MaterialTheme.typography.labelMedium, color = TK.Green)
                }
                Spacer(Modifier.height(14.dp))
                if (loading) {
                    Text("Loading full article…", color = TK.Muted,
                        style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    if (paragraphs.isEmpty()) SkeletonList(3)
                    Spacer(Modifier.height(14.dp))
                }
                if (paragraphs.sumOf { it.length } < ArticleExtract.FULL_MIN_CHARS &&
                    paragraphs.isNotEmpty()) {
                    Text("SUMMARY — full article " +
                        if (loading) "loading below…" else "could not be loaded yet",
                        style = MaterialTheme.typography.labelSmall, color = TK.Accent)
                    Spacer(Modifier.height(8.dp))
                    if (!loading) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { retryTick++ }) {
                            Text("Retry full article", color = TK.Accent) }
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link)))
                        }) { Text("Open original", color = TK.Accent) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                paragraphs.forEachIndexed { paraIndex, para ->
                    when {
                        para.startsWith("[img]") -> {
                            NetImage(para.removePrefix("[img]"),
                                Modifier.fillMaxWidth().height(210.dp)
                                    .clip(RoundedCornerShape(10.dp)))
                            Spacer(Modifier.height(14.dp))
                        }
                        para.startsWith("## ") -> {
                            Text(para.removePrefix("## "),
                                style = MaterialTheme.typography.titleLarge,
                                color = TK.Ink)
                            Spacer(Modifier.height(10.dp))
                        }
                        else -> {
                            val speaking = VoicePlayer.currentParagraph == paraIndex &&
                                (VoicePlayer.state == VoicePlayState.PLAYING ||
                                    VoicePlayer.state == VoicePlayState.PAUSED)
                            Text(para, style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = (16f * fontScale).sp,
                                    lineHeight = (25f * fontScale).sp),
                                color = TK.Ink,
                                modifier = if (speaking) Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(TK.Accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                else Modifier)
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }
                if (!loading &&
                    paragraphs.sumOf { it.length } < ArticleExtract.FULL_MIN_CHARS) {
                    OutlinedButton(onClick = { retryTick++ }) {
                        Text("Retry loading full article", color = TK.Accent)
                    }
                    Spacer(Modifier.height(14.dp))
                }
                if (!loading && loadFailed) {
                    Text(
                        if (paragraphs.isEmpty())
                            "This story is not saved offline yet and could not be " +
                                "loaded now. Connect to the internet once and it " +
                                "will be saved for offline reading."
                        else
                            "Showing the saved summary. Full text is not saved " +
                                "offline yet — connect once to save it.",
                        color = TK.Muted, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(14.dp))
                }
                Hairline()
                Spacer(Modifier.height(14.dp))
                Text("Source: ${item.sourceName}", style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(
                            ArticleCopy.build(item.title, paragraphs,
                                item.sourceName, item.link)))
                        Toast.makeText(context, "Article copied",
                            Toast.LENGTH_SHORT).show()
                    }) { Text("Copy article", color = TK.Accent) }
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link)))
                    }) { Text("Open original article", color = TK.Accent) }
                }
                Spacer(Modifier.height(30.dp))
            }
            }
        }
    }
}

@Composable
fun AiScreen(state: AppState, onRefresh: () -> Unit) {
    var category by remember { mutableStateOf(state.aiCategory) }
    val aiNews = remember(state.news) {
        state.news.filter { AiClassify.isAi(it) }
            .sortedByDescending { it.publishedAt }
    }
    val digest = remember(state.news) { AiClassify.todayDigest(state.news) }
    val filtered = if (category == "All") aiNews
        else aiNews.filter { AiClassify.category(it) == category }
    Column(Modifier.fillMaxSize().padding(top = 130.dp)) {
        ChipScrollRow(AiClassify.categories, category) { cat -> category = cat; state.aiCategory = cat }
        if (state.loadingNews) LinearProgressIndicator(Modifier.fillMaxWidth(), color = TK.Accent)
        PullRefresh(state, onRefresh) {
        LazyColumn(Modifier.fillMaxSize(), state = state.aiList, contentPadding = PaddingValues(bottom = Space.dockClearance)) {
            if (state.loadingNews && aiNews.isEmpty()) item { SkeletonList(5) }
            if (category == "All") {
                item {
                    SelectionContainer {
                    GlassCard(Modifier.fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("TODAY IN AI", style = MaterialTheme.typography.labelSmall,
                            color = TK.Accent)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (digest.totalToday > 0)
                                "${digest.totalToday} AI stories today · " +
                                    "${digest.launchesToday.size} model launch" +
                                    if (digest.launchesToday.size == 1) "" else "es"
                            else "Latest AI updates from the last 24 hours",
                            color = TK.Ink,
                            style = MaterialTheme.typography.titleMedium)
                        if (digest.byCategory.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(digest.byCategory.entries
                                .sortedByDescending { it.value }
                                .joinToString("  ·  ") { "${it.key} ${it.value}" },
                                color = TK.Muted,
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (digest.sourcesToday.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("Sources: ${digest.sourcesToday.joinToString(", ")}",
                                color = TK.Muted,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (digest.launchesToday.isNotEmpty()) {
                    item { SectionHeader("Model Launches") }
                    items(digest.launchesToday) { item -> NewsRow(state, item) }
                }
                if (digest.topStories.isNotEmpty()) {
                    item { SectionHeader("Top AI Stories") }
                    items(digest.topStories) { item -> NewsRow(state, item) }
                }
                item { SectionHeader("All AI Updates") }
            }
            if (filtered.isEmpty() && !state.loadingNews) {
                item {
                    Column(Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No AI stories here yet.", color = TK.Muted)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onRefresh,
                            colors = ButtonDefaults.buttonColors(containerColor = TK.Accent)) {
                            Text("Refresh live data")
                        }
                    }
                }
            }
            items(
                if (category == "All") filtered.filter { item ->
                    item.id !in digest.topStories.map { it.id } &&
                        item.id !in digest.launchesToday.map { it.id }
                } else filtered,
                key = { it.id }) { item -> NewsRow(state, item) }
            item {
                Text("AI sources: ${Sources.ai.joinToString(", ") { it.name }} · " +
                    "latest 30 days only · readable offline",
                    style = MaterialTheme.typography.bodySmall, color = TK.Muted,
                    modifier = Modifier.padding(16.dp))
            }
        }
        }
    }
}

@Composable
fun MoreScreen(state: AppState) {
    fun menuRow(title: String, sub: String, icon: ImageVector, action: () -> Unit) =
        Triple(title, sub, icon) to action
    val rows = listOf(
        menuRow("Notifications", "${state.unreadAlerts} unread · news, launches, updates",
            Icons.Bell) { state.push(Overlay.Notifications) },
        menuRow("Saved", "Saved articles, viewable offline",
            Icons.Bookmark) { state.push(Overlay.Saved) },
        menuRow("Listen Voices", "Sample Google Indian, Kokoro, Piper \u2014 pick your voice",
            Icons.Speaker) { state.push(Overlay.Voices) },
        menuRow("Settings", "Topics, updates, offline data, recent features",
            Icons.Settings) { state.push(Overlay.Settings) },
    )
    LazyColumn(Modifier.fillMaxSize(), state = state.moreList, contentPadding = PaddingValues(top = 130.dp, bottom = 96.dp)) {
        item { SectionHeader("More") }
        item {
            val scope = rememberCoroutineScope()
            var checking by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                @Composable
                fun shortcut(label: String, icon: ImageVector, action: () -> Unit) {
                    GlassCard(modifier = Modifier.weight(1f), onClick = action) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(icon, contentDescription = label, tint = TK.Accent,
                                modifier = Modifier.size(24.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(label, style = MaterialTheme.typography.labelMedium,
                                color = TK.Ink, maxLines = 1, softWrap = false)
                        }
                    }
                }
                shortcut("Search", Icons.Search) { state.push(Overlay.Search) }
                shortcut("Voices", Icons.Speaker) { state.push(Overlay.Voices) }
                shortcut(if (checking) "Checking" else "Update", Icons.Refresh) {
                    if (!checking) { checking = true; scope.launch {
                        val info = Updater.check(); checking = false
                        if (info != null) state.updateInfo = info
                        else state.toast = "You are on the latest version."
                    } }
                }
                GlassCard(modifier = Modifier.weight(1f)) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        GlassSwitch(state.glassEnabled, { v ->
                            state.glassEnabled = v; state.prefs.glassEnabled = v
                        }, "Liquid Glass on or off")
                        Spacer(Modifier.height(4.dp))
                        Text("Glass", style = MaterialTheme.typography.labelMedium,
                            color = TK.Ink, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        items(rows) { (info, action) ->
            val (title, sub, icon) = info
            GlassCard(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                onClick = action,
            ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(TK.Accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = TK.Accent, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                Text("›", color = TK.Muted, fontSize = 22.sp)
            }
            }
        }
        item {
            val offAi = state.news.count { it.id in state.offlineBodyIds && AiClassify.isAi(it) }
            Text("TechKura ${BuildConfig.VERSION_NAME} · live data · " +
                "${(state.offlineBodyIds.size - offAi).coerceAtLeast(0)} tech + $offAi AI articles saved offline (full text)",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted,
                modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
fun SettingsScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var checkMsg by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 130.dp, bottom = 96.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .glassTintBar(),
            verticalAlignment = Alignment.CenterVertically) {
            BarIconButton(Icons.Back, "Back") { state.popOverlay() }
            Text("Settings", style = MaterialTheme.typography.titleLarge, color = TK.Ink)
        }
        SectionHeader("Liquid Glass")
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Liquid Glass", style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                        Text("Translucent glass bars, cards and chips (Android 12+ blur)",
                            style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    }
                    GlassSwitch(state.glassEnabled, { v ->
                        state.glassEnabled = v; state.prefs.glassEnabled = v
                    }, "Liquid Glass on or off")
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Glass intensity", style = MaterialTheme.typography.titleSmall,
                        color = TK.Ink, modifier = Modifier.weight(1f))
                    Text("${"%.1f".format(state.glassIntensity)}x",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                GlassSlider(
                    value = state.glassIntensity,
                    onValueChange = { v ->
                        state.glassIntensity = v; state.prefs.glassIntensity = v
                    },
                    valueRange = 0.4f..1.6f,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Reduce motion", style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                        Text("No press/dock animation (system animator-off also counts)",
                            style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    }
                    GlassSwitch(state.reducedMotion, { v ->
                        state.reducedMotion = v; state.prefs.reducedMotion = v
                    }, "Reduce motion")
                }
                if (GlassPerf.degraded) {
                    Spacer(Modifier.height(8.dp))
                    Text("Glass watchdog: blur degraded to tint on this phone to keep scrolling smooth.",
                        style = MaterialTheme.typography.bodySmall, color = TK.Amber)
                }
            }
        }
        SectionHeader("Your Topics")
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Column(Modifier.fillMaxWidth()) {
            listOf("Phone launches", "AI models", "Android", "Apps", "Reviews", "Gadgets").forEach { topic ->
                val sel = topic in state.interests
                Row(Modifier.fillMaxWidth().clickable {
                        state.updateInterests(
                            if (sel) state.interests - topic else state.interests + topic)
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(topic, style = MaterialTheme.typography.titleMedium,
                        color = TK.Ink, modifier = Modifier.weight(1f))
                    if (sel) Icon(Icons.Check, null, tint = TK.Accent)
                }
                Hairline()
            }
        }
        }
        SectionHeader("Listen Voices")
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().clickable { state.push(Overlay.Voices) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("News reading voice", style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                    Text("Google Indian English, Kokoro offline, Piper offline \u2014 sample and pick",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                Text("\u203a", color = TK.Muted, style = MaterialTheme.typography.titleLarge)
            }
            Hairline()
        }
        }
        SectionHeader("Update")
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("TechKura ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                    Text("Personal build · same-key updates install over the old app",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                Button(onClick = {
                    checking = true; checkMsg = null
                    scope.launch {
                        val info = Updater.check()
                        checking = false
                        if (info != null) state.updateInfo = info
                        else checkMsg = "You are on the latest version."
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = TK.Accent),
                    shape = RoundedCornerShape(8.dp)) {
                    Text(if (checking) "Checking…" else "Check for updates")
                }
            }
            checkMsg?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = TK.Muted)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Auto-check on open", style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                    Text("Show update popup with Recent features when a new version is available",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                var auto by remember { mutableStateOf(state.prefs.autoCheckUpdate) }
                GlassSwitch(auto, { auto = it; state.prefs.autoCheckUpdate = it },
                    "Auto-check on open")
            }
        }
        }
        SectionHeader("Recent Features")
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Updater.recentFeatures.forEach { f ->
                Row(Modifier.padding(vertical = 5.dp)) {
                    Text("•  ", color = TK.Accent, fontWeight = FontWeight.Bold)
                    Text(f, style = MaterialTheme.typography.bodyMedium, color = TK.Ink)
                }
            }
        }
        }
        SectionHeader("Notifications")
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
            @Composable
            fun toggleRow(title: String, sub: String, get: () -> Boolean, set: (Boolean) -> Unit) {
                var on by remember { mutableStateOf(get()) }
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    }
                    GlassSwitch(on, { on = it; set(it) }, title)
                }
            }
            val settingsContext = LocalContext.current
            val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
            ) { }
            fun askNotifPermission() {
                if (android.os.Build.VERSION.SDK_INT >= 33 &&
                    !Notify.hasPermission(settingsContext)) {
                    notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            toggleRow("Latest news alerts",
                "Up to 5 newest important tech + AI stories each check",
                { state.prefs.notifyNews },
                {
                    state.prefs.notifyNews = it
                    if (it) askNotifPermission()
                    Notify.scheduleNewsChecks(settingsContext)
                })
            var newsHours by remember { mutableIntStateOf(state.prefs.newsNotifyHours) }
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("News check every", style = MaterialTheme.typography.titleSmall,
                        color = TK.Ink)
                    Text("Quiet at night (11pm-7am): inbox only, no buzz",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                listOf(2 to "2h", 3 to "3h", 0 to "Off").forEach { (hours, label) ->
                    val sel = newsHours == hours
                    Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (sel) TK.Accent.copy(alpha = 0.88f) else GlassTokens.GlassSurface.copy(alpha = GlassTokens.ChipAlpha))
                        .clickable {
                            newsHours = hours
                            state.prefs.newsNotifyHours = hours
                            if (hours > 0) askNotifPermission()
                            Notify.scheduleNewsChecks(settingsContext)
                        }
                        .padding(horizontal = 13.dp, vertical = 7.dp)) {
                        Text(label, color = if (sel) Color.White else TK.Ink,
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            toggleRow("AI launch alerts", "New AI model launches in your inbox",
                { state.prefs.notifyAi }, { state.prefs.notifyAi = it })
            toggleRow("Trending apps alerts", "New trending apps in your inbox (off by default)",
                { state.prefs.notifyApps }, { state.prefs.notifyApps = it })
            toggleRow("App update alerts", "When a new TechKura version is available",
                { state.prefs.notifyUpdate }, { state.prefs.notifyUpdate = it })
            Text("Inbox (bell icon) records alerts even if system notifications are off.",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
        }
        }
        SectionHeader("Offline Data")
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
            val offlineAi = state.news.count {
                it.id in state.offlineBodyIds && AiClassify.isAi(it)
            }
            val offlineTech = state.offlineBodyIds.size - offlineAi
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("$offlineTech tech + $offlineAi AI articles saved offline",
                        style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                    Text("Target 300 + 300 · latest 45 days · full text + " +
                        "${state.offlineImageCount} images saved · " +
                        "using ${"%.1f".format(state.offlineBytes / 1024.0 / 1024.0)} MB",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { state.prefs.clearOfflineData() }
                        state.news = emptyList()
                        state.refreshOfflineStats()
                        state.toast = "Offline data cleared"
                    }
                }, shape = RoundedCornerShape(8.dp)) {
                    Text("Clear", color = TK.Accent)
                }
            }
        }
        }
        SectionHeader("Diagnostics")
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                val progress = state.offlineProgress
                Text(
                    if (state.prefetchingBodies && progress != null)
                        "Offline fill: ${progress.first} full articles of ${progress.second} stories…"
                    else "Offline fill: ${state.offlineBodyIds.size} full articles saved",
                    style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                if (state.prefetchingBodies && progress != null && progress.second > 0) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress.first.toFloat() / progress.second },
                        modifier = Modifier.fillMaxWidth(), color = TK.Accent)
                }
                Spacer(Modifier.height(10.dp))
                Text("Last news check: " +
                    timeAgo(state.prefs.lastNewsNotifyCheck).ifBlank { "not yet" } +
                    " · last refresh " + timeAgo(state.prefs.lastNewsRefresh).ifBlank { "—" },
                    style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                val gh = state.prefs.githubStatus
                if (gh.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(gh, style = MaterialTheme.typography.bodySmall, color = TK.Amber)
                }
                Spacer(Modifier.height(12.dp))
                Text("Full-article extraction by source", style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                val board = remember { state.prefs.extractionScoreboard().take(8) }
                if (board.isEmpty()) {
                    Text("No extraction attempts recorded yet.",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                } else board.forEach { (domain, full, short) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(domain, style = MaterialTheme.typography.bodySmall,
                            color = TK.Ink, modifier = Modifier.weight(1f), maxLines = 1)
                        Text("$full full · $short short",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum"), color = TK.Muted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Crash / hang log", style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                val diagContext = LocalContext.current
                var crashTick by remember { mutableIntStateOf(0) }
                val crashRaw = remember(crashTick) { CrashLog.read(diagContext) }
                SelectionContainer {
                    Text(if (crashRaw.isBlank()) "No crashes recorded on this phone."
                         else crashRaw.take(1600),
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                if (crashRaw.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        CrashLog.clear(diagContext); crashTick++
                    }, shape = RoundedCornerShape(8.dp)) {
                        Text("Clear crash log", color = TK.Accent)
                    }
                }
            }
        }
        SectionHeader("About Data")
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("News and blogs are live data from public tech sources, " +
                "refreshed on open and saved for offline reading. Upcoming " +
                "and recently launched phones are found automatically from " +
                "live launch news and grouped by device, with source and " +
                "date on every card. Apps are found live from GitHub, " +
                "Product Hunt, APKMirror, F-Droid and app blogs — " +
                "trending, new, open-source and useful picks, cached " +
                "offline with last-updated.",
                style = MaterialTheme.typography.bodyMedium, color = TK.Muted)
        }
        }
        Spacer(Modifier.height(30.dp))
    }
}

/**
 * Update card (v2.1.0): bottom-sheet style, anchored to the bottom
 * on every screen size. Layout rules so nothing ever clips:
 *  - sheet width = screen width (capped 560dp on tablets), height
 *    capped at 86% of the screen via BoxWithConstraints;
 *  - features list is the only scrolling part (weight + height cap),
 *    title/progress/buttons always stay visible;
 *  - buttons are stacked full-width (Update now), then Later and
 *    Skip this version share a row with equal weight and wrapping
 *    centred text — labels never squeeze or truncate, even at
 *    large font scales;
 *  - navigation-bar padding keeps it clear of the gesture bar.
 * "Update later" dismisses for this session only (re-asks next
 * open); "Skip this version" persists per version in Prefs.
 */
@Composable
fun UpdatePopup(state: AppState, info: UpdateInfo) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(-1) }
    var downloadedBytes by remember { mutableStateOf(0L) }
    var status by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var waitingPermission by remember { mutableStateOf(false) }

    fun dismissLater() {
        if (downloading) return
        state.updateDismissedThisSession = true
        state.updateInfo = null
    }
    fun skipVersion() {
        if (downloading) return
        state.prefs.skippedUpdateVersion = info.versionName
        state.updateInfo = null
        state.toast = "v${info.versionName} skipped — manual check in Settings still works"
    }
    fun startDownload() {
        if (downloading) return
        downloading = true; progress = -1; downloadedBytes = 0L
        status = null; isError = false
        scope.launch {
            val result = Updater.downloadAndInstall(context, info) { pct, bytes ->
                progress = pct; downloadedBytes = bytes
            }
            downloading = false
            if (result.success) {
                state.toast = result.message
                state.updateInfo = null
            } else {
                status = result.message; isError = true
            }
        }
    }
    fun updateNow() {
        if (!Updater.canInstall(context)) {
            waitingPermission = true
            status = "Android needs your permission first: allow TechKura to " +
                "install updates on the next screen. Download starts automatically when you come back."
            isError = false
            if (!Updater.openInstallPermissionSettings(context)) {
                waitingPermission = false
                status = "Could not open install-permission settings. Use Download in browser."
                isError = true
            }
        } else startDownload()
    }

    // Auto-resume: user returns from "Allow install" settings -> start download.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && waitingPermission) {
                if (Updater.canInstall(context)) {
                    waitingPermission = false
                    startDownload()
                } else {
                    status = "Permission still off. Tap Allow install and turn on " +
                        "\"Allow from this source\" for TechKura, or use Download in browser."
                    isError = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    BackHandler(enabled = !downloading) { dismissLater() }

    var sheetDragY by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sheetMaxHeight = maxHeight * 0.86f
        // Scrim alpha follows drag progress; tap outside = Update later.
        val scrimAlpha = (0.4f * (1f - (sheetDragY / 600f).coerceIn(0f, 1f)))
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha))
            .clickable(enabled = !downloading) { dismissLater() })
        Column(
            Modifier.align(Alignment.BottomCenter)
                .graphicsLayer { translationY = sheetDragY }
                .pointerInput(downloading) {
                    if (downloading) return@pointerInput
                    val tracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = { tracker.resetTracking() },
                        onVerticalDrag = { change, dragAmount ->
                            // Only downward sheet drags; upward rubber-bands.
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            sheetDragY = if (sheetDragY + dragAmount < 0f)
                                (sheetDragY + dragAmount) * 0.35f
                            else sheetDragY + dragAmount
                        },
                        onDragEnd = {
                            val velocity = try { tracker.calculateVelocity().y }
                                catch (_: Exception) { 0f }
                            if (sheetDragY > 220f ||
                                velocity > Motion.SHEET_DISMISS_VELOCITY) dismissLater()
                            sheetDragY = 0f
                        },
                        onDragCancel = { sheetDragY = 0f },
                    )
                }
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .heightIn(max = sheetMaxHeight)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(GlassTokens.GlassSurface.copy(alpha = GlassTokens.DialogAlpha))
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            // Drag handle
            Box(Modifier.align(Alignment.CenterHorizontally)
                .size(width = 44.dp, height = 5.dp)
                .clip(RoundedCornerShape(3.dp)).background(TK.Hairline))
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
                    .background(TK.Accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Download, contentDescription = null, tint = TK.Accent,
                        modifier = Modifier.size(25.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Update available",
                        style = MaterialTheme.typography.titleLarge, color = TK.Ink)
                    Text("TechKura v${info.versionName} · you have v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium, color = TK.Muted)
                }
                Box(Modifier.clip(RoundedCornerShape(999.dp)).background(TK.Accent.copy(alpha = 0.88f))
                    .padding(horizontal = 9.dp, vertical = 4.dp)) {
                    Text("v${info.versionName}", color = Color.White,
                        style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("What's new", style = MaterialTheme.typography.titleSmall, color = TK.Accent)
            Spacer(Modifier.height(8.dp))
            // Only this list scrolls; everything else stays pinned.
            Column(
                Modifier.fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 300.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(GlassTokens.GlassSurface.copy(alpha = GlassTokens.CardAlpha))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (info.features.isEmpty()) {
                    Text("New version available.",
                        style = MaterialTheme.typography.bodyMedium, color = TK.Ink)
                }
                info.features.forEach { f ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text("•  ", color = TK.Accent, fontWeight = FontWeight.Bold)
                        Text(f, style = MaterialTheme.typography.bodyMedium,
                            color = TK.Ink, modifier = Modifier.weight(1f))
                    }
                }
            }
            if (downloading) {
                Spacer(Modifier.height(14.dp))
                if (progress >= 0) {
                    LinearProgressIndicator(progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(), color = TK.Accent)
                    Spacer(Modifier.height(6.dp))
                    Text("Downloading update… $progress% (${"%.1f".format(downloadedBytes / 1048576.0)} MB)",
                        style = MaterialTheme.typography.bodyMedium, color = TK.Ink)
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = TK.Accent)
                    Spacer(Modifier.height(6.dp))
                    Text("Downloading update… ${"%.1f".format(downloadedBytes / 1048576.0)} MB",
                        style = MaterialTheme.typography.bodyMedium, color = TK.Ink)
                }
            }
            status?.let { msg ->
                Spacer(Modifier.height(12.dp))
                Text(msg, style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) TK.Red else TK.Muted)
            }
            Spacer(Modifier.height(16.dp))
            // Full-width stacked primary action — never squeezed.
            GlassButton(
                text = when {
                    downloading -> "Downloading\u2026"
                    waitingPermission -> "Allow install"
                    else -> "Update now"
                },
                onClick = { updateNow() }, enabled = !downloading,
                primary = true,
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            )
            Spacer(Modifier.height(10.dp))
            // Equal-weight secondary row; labels wrap, never truncate.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = "Update later",
                    onClick = { dismissLater() }, enabled = !downloading,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                )
                GlassButton(
                    text = "Skip this version",
                    onClick = { skipVersion() }, enabled = !downloading,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                )
            }
            TextButton(
                onClick = {
                    if (!Updater.openInBrowser(context, info))
                        state.toast = "Could not open browser."
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            ) {
                Text("Download in browser", color = TK.Accent,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

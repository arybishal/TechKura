package com.arybishal.techkura.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import com.arybishal.techkura.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
    Home("Home", Icons.Home), News("News", Icons.News), Phones("Phones", Icons.Phone),
    Compare("Compare", Icons.Compare), Deals("Deals", Icons.Tag), Saved("Saved", Icons.Bookmark)
}

sealed interface Overlay {
    data class Article(val item: NewsItem) : Overlay
    data class PhoneDetail(val id: String) : Overlay
    data object Finder : Overlay
    data object Settings : Overlay
}

class AppState(val prefs: Prefs) {
    var onboarded by mutableStateOf(prefs.onboarded)
    var country by mutableStateOf(Countries.byCode(prefs.countryCode))
    var tab by mutableStateOf(Tab.Home)
    var overlay by mutableStateOf<Overlay?>(null)
    var news by mutableStateOf<List<NewsItem>>(prefs.cachedNews())
    var loadingNews by mutableStateOf(false)
    var newsError by mutableStateOf<String?>(null)
    var savedIds by mutableStateOf(prefs.savedArticles())
    var watchIds by mutableStateOf(prefs.watchlist())
    var compareIds by mutableStateOf<List<String>>(listOf("s25u", "ip17pm"))
    var updateInfo by mutableStateOf<UpdateInfo?>(null)
    var toast by mutableStateOf<String?>(null)

    fun updateCountry(c: Country) { country = c; prefs.countryCode = c.code }
    fun toggleSaved(id: String) { prefs.toggleSavedArticle(id); savedIds = prefs.savedArticles() }
    fun toggleWatch(id: String) { prefs.toggleWatch(id); watchIds = prefs.watchlist() }
    fun toggleCompare(id: String) {
        compareIds = when {
            id in compareIds -> compareIds - id
            compareIds.size >= 2 -> listOf(compareIds[1], id)
            else -> compareIds + id
        }
    }
}

suspend fun fetchNews(state: AppState) {
    state.loadingNews = true; state.newsError = null
    val results = withContext(Dispatchers.IO) {
        kotlinx.coroutines.coroutineScope {
            Sources.all.map { src ->
                async {
                    val xml = Net.get(src.feedUrl) ?: return@async emptyList()
                    try { Rss.parse(xml, src) } catch (_: Exception) { emptyList() }
                }
            }.awaitAll().flatten()
        }
    }
    if (results.isNotEmpty()) {
        val merged = results.distinctBy { it.title.lowercase().take(80) }
            .sortedByDescending { it.publishedAt }
        state.news = merged
        state.prefs.cacheNews(merged)
        state.prefs.lastNewsRefresh = System.currentTimeMillis()
    } else if (state.news.isEmpty()) {
        state.newsError = "Could not load live news. Check internet and pull refresh."
    }
    state.loadingNews = false
}

@Composable
fun TechKuraApp() {
    val context = LocalContext.current
    val state = remember { AppState(Prefs(context)) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(state.onboarded) {
        if (state.onboarded) {
            launch { fetchNews(state) }
            if (state.prefs.autoCheckUpdate) {
                launch { state.updateInfo = Updater.check() }
            }
        }
    }

    TechKuraTheme {
        Surface(Modifier.fillMaxSize(), color = TK.Bg) {
            if (!state.onboarded) {
                Onboarding(state)
            } else {
                Column(Modifier.fillMaxSize()) {
                    Masthead(state, onRefresh = { scope.launch { fetchNews(state) } })
                    Box(Modifier.weight(1f)) {
                        when (val ov = state.overlay) {
                            is Overlay.Article -> ArticleScreen(state, ov.item)
                            is Overlay.PhoneDetail -> PhoneDetailScreen(state, ov.id)
                            Overlay.Finder -> FinderScreen(state)
                            Overlay.Settings -> SettingsScreen(state)
                            null -> when (state.tab) {
                                Tab.Home -> HomeScreen(state) { scope.launch { fetchNews(state) } }
                                Tab.News -> NewsScreen(state) { scope.launch { fetchNews(state) } }
                                Tab.Phones -> PhonesScreen(state)
                                Tab.Compare -> CompareScreen(state)
                                Tab.Deals -> DealsScreen(state)
                                Tab.Saved -> SavedScreen(state)
                            }
                        }
                    }
                    BottomNav(state)
                }
            }
            state.updateInfo?.let { info -> UpdatePopup(state, info) }
            state.toast?.let { msg ->
                LaunchedEffect(msg) { kotlinx.coroutines.delay(2600); state.toast = null }
                Box(Modifier.fillMaxSize().padding(bottom = 84.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(TK.Ink)
                        .padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(msg, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun Masthead(state: AppState, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(TK.Navy).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo_symbol), contentDescription = "TechKura logo",
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("TechKura", color = Color.White, fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                Text("TECH · AI · PHONES · PRICES", color = Color(0xFFB9C9DA),
                    style = MaterialTheme.typography.labelSmall)
            }
            Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF1B3D61))
                .clickable { state.overlay = Overlay.Settings }
                .padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text("${state.country.name} · ${state.country.currency}", color = Color.White,
                    style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Refresh, contentDescription = "Refresh live data", tint = Color.White)
            }
            IconButton(onClick = { state.overlay = Overlay.Settings }) {
                Icon(Icons.Settings, contentDescription = "Settings", tint = Color.White)
            }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(TK.Red))
    }
}

@Composable
fun BottomNav(state: AppState) {
    Column(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding()) {
        Hairline()
        Row(Modifier.fillMaxWidth()) {
            Tab.entries.forEach { t ->
                val sel = state.tab == t && state.overlay == null
                Column(Modifier.weight(1f).clickable { state.tab = t; state.overlay = null }
                    .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(t.icon, contentDescription = t.label,
                        tint = if (sel) TK.Red else TK.Muted, modifier = Modifier.size(23.dp))
                    Text(t.label, color = if (sel) TK.Red else TK.Muted,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun Onboarding(state: AppState) {
    var page by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf(state.country) }
    val slides = listOf(
        Triple("Tech & AI News", "Live headlines from GSMArena, Android Authority, Gadgets 360, The Verge and more — full articles readable inside the app.", Icons.News),
        Triple("Compare Phones & Cameras", "Full specs, scores and side-by-side comparison with clear winner marks, including camera comparison.", Icons.Compare),
        Triple("Prices in Your Country", "See where to buy and at what price in your country, with deals, EMI and customs calculators.", Icons.Tag),
    )
    Column(Modifier.fillMaxSize().background(Color.White).statusBarsPadding().navigationBarsPadding()
        .padding(24.dp)) {
        Image(painterResource(R.drawable.logo_full), contentDescription = "TechKura logo",
            modifier = Modifier.size(150.dp).clip(RoundedCornerShape(20.dp)))
        Spacer(Modifier.height(28.dp))
        if (page < 3) {
            val (title, body, icon) = slides[page]
            Box(Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)).background(TK.ChipBg),
                contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = TK.Navy, modifier = Modifier.size(42.dp))
            }
            Spacer(Modifier.height(24.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium, color = TK.Ink)
            Spacer(Modifier.height(12.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge, color = TK.Muted)
        } else {
            Text("Choose your country", style = MaterialTheme.typography.headlineMedium, color = TK.Ink)
            Spacer(Modifier.height(8.dp))
            Text("Prices and stores will use this country. You can change it anytime in Settings.",
                style = MaterialTheme.typography.bodyLarge, color = TK.Muted)
            Spacer(Modifier.height(20.dp))
            Countries.all.forEach { c ->
                val sel = picked.code == c.code
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (sel) TK.ChipBg else Color.White)
                    .clickable { picked = c }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name, style = MaterialTheme.typography.titleMedium,
                        color = TK.Ink, modifier = Modifier.weight(1f))
                    Text(c.currency, color = TK.Muted, style = MaterialTheme.typography.bodyMedium)
                    if (sel) { Spacer(Modifier.width(10.dp)); Icon(Icons.Check, null, tint = TK.Red) }
                }
                Hairline()
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            repeat(4) { i ->
                Box(Modifier.padding(horizontal = 3.dp).size(width = if (i == page) 22.dp else 8.dp, height = 8.dp)
                    .clip(RoundedCornerShape(4.dp)).background(if (i == page) TK.Red else TK.Hairline))
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (page < 3) {
                TextButton(onClick = { page = 3 }) { Text("Skip", color = TK.Muted) }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    if (page < 3) page++
                    else {
                        state.updateCountry(picked)
                        state.prefs.onboarded = true
                        state.onboarded = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(50.dp).widthIn(min = 150.dp),
            ) { Text(if (page < 3) "Next" else "Get Started", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun NewsRow(state: AppState, item: NewsItem, showThumb: Boolean = true) {
    Row(Modifier.fillMaxWidth().background(Color.White)
        .clickable { state.overlay = Overlay.Article(item) }
        .padding(horizontal = 16.dp, vertical = 14.dp)) {
        Column(Modifier.weight(1f)) {
            Text("${item.category.uppercase()} · ${item.sourceName.uppercase()}",
                style = MaterialTheme.typography.labelSmall, color = TK.Red)
            Spacer(Modifier.height(4.dp))
            EllipsisText(item.title, MaterialTheme.typography.titleMedium, 3)
            if (item.summary.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                EllipsisText(item.summary, MaterialTheme.typography.bodySmall, 2, TK.Muted)
            }
            Spacer(Modifier.height(6.dp))
            Text(timeAgo(item.publishedAt), style = MaterialTheme.typography.bodySmall, color = TK.Muted)
        }
        if (showThumb && item.imageUrl != null) {
            Spacer(Modifier.width(12.dp))
            NetImage(item.imageUrl, Modifier.size(92.dp).clip(RoundedCornerShape(8.dp)))
        }
    }
    Hairline()
}

@Composable
fun HomeScreen(state: AppState, onRefresh: () -> Unit) {
    val news = state.news
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            if (state.loadingNews && news.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = TK.Navy)
                        Spacer(Modifier.height(12.dp))
                        Text("Loading live data…", color = TK.Muted)
                    }
                }
            }
            state.newsError?.let { err ->
                Column(Modifier.fillMaxWidth().background(Color.White).padding(20.dp)) {
                    Text(err, color = TK.Ink)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(containerColor = TK.Navy)) {
                        Text("Retry")
                    }
                }
            }
            news.firstOrNull()?.let { hero ->
                Column(Modifier.fillMaxWidth().background(Color.White)
                    .clickable { state.overlay = Overlay.Article(hero) }) {
                    NetImage(hero.imageUrl, Modifier.fillMaxWidth().height(220.dp))
                    Column(Modifier.padding(16.dp)) {
                        Text("TOP STORY · ${hero.sourceName.uppercase()}",
                            style = MaterialTheme.typography.labelSmall, color = TK.Red)
                        Spacer(Modifier.height(6.dp))
                        Text(hero.title, style = MaterialTheme.typography.titleLarge, color = TK.Ink)
                        if (hero.summary.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            EllipsisText(hero.summary, MaterialTheme.typography.bodyMedium, 3, TK.Muted)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(timeAgo(hero.publishedAt), style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    }
                }
                Hairline()
            }
        }
        item {
            // AI Phone Finder banner
            Row(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(10.dp))
                .background(TK.Navy).clickable { state.overlay = Overlay.Finder }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Spark, null, tint = Color.White, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI Phone Finder", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text("Budget + priority bata best phone chhanus", color = Color(0xFFB9C9DA),
                        style = MaterialTheme.typography.bodySmall)
                }
                Text("›", color = Color.White, fontSize = 26.sp)
            }
        }
        item { SectionHeader("Trending Phones", "See all") { state.tab = Tab.Phones } }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(PhoneData.all.filter { !it.upcoming }.sortedByDescending { it.score }.take(8)) { phone ->
                    PhoneCard(state, phone)
                }
            }
        }
        item { SectionHeader("Upcoming Launches") }
        item {
            Column(Modifier.background(Color.White)) {
                PhoneData.all.filter { it.upcoming }.forEach { phone ->
                    Row(Modifier.fillMaxWidth().clickable { state.overlay = Overlay.PhoneDetail(phone.id) }
                        .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(phone.name, style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                            Text("${phone.expected} · est. ${Countries.priceText(phone, state.country)}",
                                style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                        }
                        Text("SOON", style = MaterialTheme.typography.labelSmall, color = TK.Red)
                    }
                    Hairline()
                }
            }
        }
        item { SectionHeader("Latest News", "See all") { state.tab = Tab.News } }
        items(news.drop(1).take(12)) { item -> NewsRow(state, item) }
        item {
            Text("Live data · last updated ${timeAgo(state.prefs.lastNewsRefresh).ifBlank { "—" }}",
                style = MaterialTheme.typography.bodySmall, color = TK.Muted,
                modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
fun PhoneCard(state: AppState, phone: Phone) {
    Column(Modifier.width(168.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)
        .clickable { state.overlay = Overlay.PhoneDetail(phone.id) }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(phone.brand.uppercase(), style = MaterialTheme.typography.labelSmall,
                color = TK.Muted, modifier = Modifier.weight(1f))
            ScoreBadge(phone.score)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(74.dp).clip(RoundedCornerShape(8.dp)).background(TK.ChipBg),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Phone, null, tint = TK.Navy, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(10.dp))
        EllipsisText(phone.name, MaterialTheme.typography.titleSmall, 2)
        Text(phone.chipset, style = MaterialTheme.typography.bodySmall, color = TK.Muted, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(Countries.priceText(phone, state.country), color = TK.Red,
            fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
        Text("in ${state.country.name}", style = MaterialTheme.typography.bodySmall, color = TK.Muted)
    }
}

@Composable
fun NewsScreen(state: AppState, onRefresh: () -> Unit) {
    var category by remember { mutableStateOf("All") }
    val cats = listOf("All", "AI", "Phones", "Android", "Reviews", "Gadgets", "Tech")
    val filtered = if (category == "All") state.news else state.news.filter { it.category == category }
    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cats) { cat ->
                val sel = cat == category
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (sel) TK.Navy else Color.White)
                    .clickable { category = cat }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(cat, color = if (sel) Color.White else TK.Ink,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (state.loadingNews) LinearProgressIndicator(Modifier.fillMaxWidth(), color = TK.Red)
        if (filtered.isEmpty() && !state.loadingNews) {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No stories in this category yet.", color = TK.Muted)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(containerColor = TK.Navy)) {
                    Text("Refresh live data")
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(filtered) { item -> NewsRow(state, item) }
        }
    }
}

@Composable
fun ArticleScreen(state: AppState, item: NewsItem) {
    val context = LocalContext.current
    var paragraphs by remember(item.id) {
        mutableStateOf(
            when {
                item.body.length > 400 -> item.body.split("\n\n").filter { it.isNotBlank() }
                item.summary.isNotBlank() -> listOf(item.summary)
                else -> emptyList()
            }
        )
    }
    var heroImage by remember(item.id) { mutableStateOf(item.imageUrl) }
    var loading by remember(item.id) { mutableStateOf(item.body.length <= 400) }
    LaunchedEffect(item.id) {
        if (item.body.length <= 400) {
            val html = withContext(Dispatchers.IO) { Net.get(item.link, 20000) }
            if (html != null) {
                val res = withContext(Dispatchers.Default) { ArticleExtract.extract(html) }
                if (res.paragraphs.isNotEmpty()) paragraphs = res.paragraphs
                if (heroImage == null) heroImage = res.imageUrl
            }
            loading = false
        }
    }
    Column(Modifier.fillMaxSize().background(Color.White)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.overlay = null }) { Icon(Icons.Back, "Back", tint = TK.Ink) }
            Text(item.sourceName, style = MaterialTheme.typography.titleSmall, color = TK.Navy,
                modifier = Modifier.weight(1f))
            IconButton(onClick = { state.toggleSaved(item.id) }) {
                Icon(Icons.Bookmark, "Save", tint = if (item.id in state.savedIds) TK.Red else TK.Muted)
            }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.link}")
                }
                context.startActivity(Intent.createChooser(send, "Share article"))
            }) { Icon(Icons.Share, "Share", tint = TK.Muted) }
        }
        Hairline()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            NetImage(heroImage, Modifier.fillMaxWidth().height(230.dp))
            Column(Modifier.padding(18.dp)) {
                Text("${item.category.uppercase()} · ${item.sourceName.uppercase()} · ${timeAgo(item.publishedAt).uppercase()}",
                    style = MaterialTheme.typography.labelSmall, color = TK.Red)
                Spacer(Modifier.height(8.dp))
                Text(item.title, style = MaterialTheme.typography.headlineMedium, color = TK.Ink)
                Spacer(Modifier.height(14.dp))
                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = TK.Navy, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Loading full article…", color = TK.Muted)
                    }
                    Spacer(Modifier.height(14.dp))
                }
                paragraphs.forEach { para ->
                    Text(para, style = MaterialTheme.typography.bodyLarge, color = TK.Ink)
                    Spacer(Modifier.height(14.dp))
                }
                if (!loading && paragraphs.isEmpty()) {
                    Text("Full text could not be loaded here. Open the original article below.",
                        color = TK.Muted, style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(14.dp))
                }
                Hairline()
                Spacer(Modifier.height(14.dp))
                Text("Source: ${item.sourceName}", style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link)))
                }) { Text("Open original article", color = TK.Navy) }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

@Composable
fun SettingsScreen(state: AppState) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var checkMsg by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(TK.Bg).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.overlay = null }) { Icon(Icons.Back, "Back", tint = TK.Ink) }
            Text("Settings", style = MaterialTheme.typography.titleLarge, color = TK.Ink)
        }
        Hairline()
        SectionHeader("Country & Prices")
        Column(Modifier.background(Color.White)) {
            Countries.all.forEach { c ->
                val sel = state.country.code == c.code
                Row(Modifier.fillMaxWidth().clickable { state.updateCountry(c); state.toast = "Country: ${c.name} (${c.currency})" }
                    .padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                        Text("Prices in ${c.currency} · ${c.stores.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    }
                    if (sel) Icon(Icons.Check, null, tint = TK.Red)
                }
                Hairline()
            }
        }
        SectionHeader("Update")
        Column(Modifier.background(Color.White).padding(16.dp)) {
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
                }, colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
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
                Switch(checked = auto, onCheckedChange = { auto = it; state.prefs.autoCheckUpdate = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = TK.Navy))
            }
        }
        SectionHeader("Recent Features")
        Column(Modifier.background(Color.White).padding(16.dp)) {
            Updater.recentFeatures.forEach { f ->
                Row(Modifier.padding(vertical = 5.dp)) {
                    Text("•  ", color = TK.Red, fontWeight = FontWeight.Bold)
                    Text(f, style = MaterialTheme.typography.bodyMedium, color = TK.Ink)
                }
            }
        }
        SectionHeader("About Data")
        Column(Modifier.background(Color.White).padding(16.dp)) {
            Text("News is live data from public tech sources, refreshed on open. " +
                "Phone specs and scores are a built-in database. Country prices are estimates " +
                "converted per country with store names and a last-updated label — always confirm " +
                "the final price at the store before buying.",
                style = MaterialTheme.typography.bodyMedium, color = TK.Muted)
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
fun UpdatePopup(state: AppState, info: UpdateInfo) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { state.updateInfo = null },
        title = { Text("Update available — v${info.versionName}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Recent features:", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                info.features.forEach { f -> Text("•  $f", style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = {
            Button(onClick = {
                downloading = true
                scope.launch {
                    val ok = Updater.downloadAndInstall(context, info)
                    downloading = false
                    if (!ok) state.toast = "Update download failed. Try again later."
                    else state.updateInfo = null
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = TK.Navy)) {
                Text(if (downloading) "Downloading…" else "Update now")
            }
        },
        dismissButton = {
            TextButton(onClick = { state.updateInfo = null }) { Text("Later", color = TK.Muted) }
        },
        containerColor = Color.White,
    )
}

package com.arybishal.techkura.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arybishal.techkura.data.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// LRU bitmap cache (v2.3.0): evict oldest only, never clear-all
// (clear-all at >48 caused re-decode jank while scrolling).
private val bitmapCache = object :
    LinkedHashMap<String, androidx.compose.ui.graphics.ImageBitmap>(64, 0.75f, true) {
    override fun removeEldestEntry(
        eldest: MutableMap.MutableEntry<String, androidx.compose.ui.graphics.ImageBitmap>?,
    ): Boolean = size > 48
}
@Synchronized private fun bitmapGet(url: String) = bitmapCache[url]
@Synchronized private fun bitmapPut(url: String, bmp: androidx.compose.ui.graphics.ImageBitmap) {
    bitmapCache[url] = bmp
}

/** Decode with downsampling so big hero images cannot OOM the app. */
private fun decodeSampled(bytes: ByteArray): androidx.compose.ui.graphics.ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 720 || bounds.outHeight / sample > 720) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}

/**
 * Image with offline disk cache: prefetched images render with no
 * network at all; a network load also saves the file for next time.
 */
@Composable
fun NetImage(url: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop, showPlaceholder: Boolean = true, zoom: Float = 1.16f, alignment: Alignment = Alignment.Center) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var bmp by remember(url) { mutableStateOf(url?.let { bitmapGet(it) }) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank() || bmp != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            try {
                val prefs = com.arybishal.techkura.data.Prefs(context)
                val cachedFile = prefs.cachedImageFile(url)
                val bytes = if (cachedFile != null) {
                    try { cachedFile.readBytes() } catch (_: Exception) { null }
                } else {
                    Net.getBytes(url, com.arybishal.techkura.data.ImageStore.MAX_IMAGE_BYTES, 12000)
                        ?.also { prefs.saveImage(url, it) }
                }
                bytes?.let { decodeSampled(it) }
            } catch (_: Exception) { null }
        }
        if (loaded != null) { bitmapPut(url, loaded); bmp = loaded }
    }
    val b = bmp
    if (b != null) {
        Box(modifier.clip(RoundedCornerShape(0.dp))) {
            Image(b, contentDescription = null,
                modifier = Modifier.matchParentSize().graphicsLayer {
                    scaleX = zoom; scaleY = zoom
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                        0.5f, if (alignment == Alignment.TopCenter) 0f else 0.5f)
                },
                contentScale = ContentScale.Crop, alignment = alignment)
        }
    } else if (showPlaceholder) {
        Box(modifier.background(TK.ChipBg), contentAlignment = Alignment.Center) {
            Text("TK", color = TK.Accent, fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 18.dp).clip(RoundedCornerShape(2.dp)).background(TK.Accent))
        Spacer(Modifier.width(8.dp))
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = TK.Ink,
            modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            // 48dp touch target, compact visual (v2.3.0).
            Box(Modifier.heightIn(min = Space.touchTarget)
                .pressable { onAction() }
                .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center) {
                Text(action, color = TK.Accent,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun Hairline() = HorizontalDivider(color = TK.Hairline, thickness = 1.dp)

@Composable
fun ScoreBar(label: String, score: Int, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TK.Muted, modifier = Modifier.weight(1f))
            Text("$score", style = MaterialTheme.typography.labelMedium, color = TK.Accent)
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(TK.ChipBg)) {
            Box(Modifier.fillMaxWidth((score / 100f).coerceIn(0f, 1f)).fillMaxHeight()
                .clip(RoundedCornerShape(3.dp)).background(if (score >= 90) TK.Green else TK.Accent))
        }
    }
}

@Composable
fun ScoreBadge(score: Int) {
    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(TK.Accent.copy(alpha = 0.88f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text("$score", color = Color.White, fontWeight = FontWeight.ExtraBold,
            style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun FilterChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { opt ->
            GlassChip(opt, opt == selected) { onSelect(opt) }
        }
    }
}

fun timeAgo(epochMs: Long): String {
    if (epochMs <= 0) return ""
    val diff = System.currentTimeMillis() - epochMs
    val mins = diff / 60000
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "${mins}m ago"
        mins < 60 * 24 -> "${mins / 60}h ago"
        mins < 60 * 24 * 7 -> "${mins / (60 * 24)}d ago"
        else -> java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH)
            .format(java.util.Date(epochMs))
    }
}

@Composable
fun EllipsisText(text: String, style: androidx.compose.ui.text.TextStyle, maxLines: Int, color: Color = TK.Ink) {
    Text(text, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** Cached summaries re-cleaned on display (v2.2.3) + quality gate
 *  (v2.3.0): broken fragments hide instead of showing. */
fun displaySummary(raw: String): String {
    val cleaned = com.arybishal.techkura.data.Rss.cleanSummary(raw)
    return if (com.arybishal.techkura.data.Rss.summaryUsable(cleaned)) cleaned else ""
}

/** Correct plurals for counts (break-ui): 1 story / 2 stories. */
fun plural(count: Int, one: String, many: String): String =
    "$count ${if (count == 1) one else many}"

/** Grouped/tabular count: 1234 -> 1.2k, 999 -> 999. */
fun compactCount(n: Int): String = when {
    n < 1000 -> "$n"
    n < 1_000_000 -> "%.1fk".format(n / 1000.0).replace(".0k", "k")
    else -> "%.1fM".format(n / 1_000_000.0).replace(".0M", "M")
}

/** Chip row that scrolls horizontally with a right fade + chevron hint. */
@Composable
fun ChipScrollRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options) { opt -> GlassChip(opt, opt == selected) { onSelect(opt) } }
        }
        Box(Modifier.align(Alignment.CenterEnd).width(44.dp).height(52.dp)
            .background(Brush.horizontalGradient(
                listOf(Color.Transparent, TK.Bg.copy(alpha = 0.92f)))),
            contentAlignment = Alignment.CenterEnd) {
            Text("›", color = TK.Muted, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 6.dp))
        }
    }
}

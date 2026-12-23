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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arybishal.techkura.data.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private val bitmapCache = ConcurrentHashMap<String, androidx.compose.ui.graphics.ImageBitmap>()

/** Decode with downsampling so big hero images cannot OOM the app. */
private fun decodeSampled(bytes: ByteArray): androidx.compose.ui.graphics.ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 1280 || bounds.outHeight / sample > 1280) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}

/**
 * Image with offline disk cache: prefetched images render with no
 * network at all; a network load also saves the file for next time.
 */
@Composable
fun NetImage(url: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var bmp by remember(url) { mutableStateOf(url?.let { bitmapCache[it] }) }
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
        if (loaded != null) {
            if (bitmapCache.size > 120) bitmapCache.clear()
            bitmapCache[url] = loaded; bmp = loaded
        }
    }
    val b = bmp
    if (b != null) {
        Image(b, contentDescription = null, modifier = modifier, contentScale = contentScale)
    } else {
        Box(modifier.background(TK.ChipBg), contentAlignment = Alignment.Center) {
            Text("TK", color = TK.Navy, fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 4.dp, height = 18.dp).background(TK.Red))
        Spacer(Modifier.width(8.dp))
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = TK.Navy,
            modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(action, color = TK.Red, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable { onAction() }.padding(4.dp))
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
            Text("$score", style = MaterialTheme.typography.labelMedium, color = TK.Navy)
        }
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(TK.ChipBg)) {
            Box(Modifier.fillMaxWidth((score / 100f).coerceIn(0f, 1f)).fillMaxHeight()
                .clip(RoundedCornerShape(3.dp)).background(if (score >= 90) TK.Green else TK.Navy))
        }
    }
}

@Composable
fun ScoreBadge(score: Int) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(TK.Navy).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text("$score", color = Color.White, fontWeight = FontWeight.ExtraBold,
            style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
fun FilterChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { opt ->
            val sel = opt == selected
            Box(Modifier.clip(RoundedCornerShape(20.dp))
                .background(if (sel) TK.Navy else TK.Card)
                .clickable { onSelect(opt) }
                .padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(opt, color = if (sel) Color.White else TK.Ink,
                    style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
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

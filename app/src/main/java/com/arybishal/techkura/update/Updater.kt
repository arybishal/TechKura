package com.arybishal.techkura.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.arybishal.techkura.BuildConfig
import com.arybishal.techkura.data.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val versionName: String, val features: List<String>, val apkUrl: String)

/**
 * In-app update via GitHub Releases of arybishal/TechKura.
 * Checks the latest-release API, reads Recent features from the release
 * notes (bullet lines) and downloads the TechKura.apk asset.
 * Downloaded APK is verified: same package + same signing certificate.
 */
object Updater {
    const val MANIFEST_URL = "https://api.github.com/repos/arybishal/TechKura/releases/latest"

    val recentFeatures = listOf(         "v2.3.1: audio/Listen feature removed completely — smaller, lighter app; downloaded voice packs deleted on upgrade",         "Plain icons: no circle background/border on masthead, card and More icons (48dp tap area kept)",
        "v2.3.0: press feedback, 1:1 dock drag with flick switch, pull-to-refresh, swipe-to-save with Undo, skeletons",
        "Reader A-/A+ text size + resume position",
        "Settings Diagnostics: offline fill progress, extraction scoreboard, GitHub limit status, crash/hang log",
        "Dedupe across tabs, broken summaries hidden, 48dp targets, Reduce motion, smaller APK, memory body index",
        "v2.2.5: hang/ANR fix \u2014 cache loads off main thread, prefetch capped, glass frame watchdog auto-degrades to tint if slow",
        "Top spacing fixed: chips/content clear below glass masthead on every tab, no overlap or ghost text",
        "Faster navigation: digest/filters computed once, smaller image decode, cheaper glass blur, refresh debounce",
        "Offline fills steadily (newest 80 per run), Apps refresh every 30 min, model-launch detection stricter",
        "v2.2.4: onboarding fixed \u2014 Skip and Next on every slide, big Get started button on the last slide, always visible",
        "v2.2.3: transparent iPhone glass \u2014 no solid white behind masthead/dock, content scrolls under, lens bend + specular rim",
        "Full articles only: stronger extraction (JSON-LD, readability, AMP, embedded JSON), Offline ready only when full text cached",
        "Badge migration clears old unread, cap 20, only last-24h unread counts; duplicate story across tabs removed",
        "Front save/share icons on news cards, compact masthead, More shortcuts, chip fade hint, cleaner summaries/thumbnails",
        "v2.2.2: notification badge fixed \u2014 opening Notifications clears it, inbox capped and de-duplicated",
        "Cards are clean solid white glass, masthead subtitle fits on one line, thumbnails no longer clipped",
        "Today in AI counts the last 24 hours; Apps action row fits one line; broken summary fragments cleaned",
        "Stronger Liquid Glass lens bend, drag-slide bottom dock, spring glass toggles in Settings",
        "v2.2.1: layout fixes \u2014 Apps badges and GitHub button no longer clipped, cards clean white glass",
        "Masthead no longer covers filter chips; Home hero picks a story with a photo, no big TK placeholder",
        "Duplicate stories removed: Today in AI and AI lists no longer repeat the top story",
        "v2.2.0: Liquid Glass everywhere \u2014 floating glass dock and masthead with real blur and lens edge bend",
        "Glass cards, chips, search, dialogs and update sheet in translucent glass; blue accent, red logo",
        "Settings: Liquid Glass on/off and intensity slider; older Android gets translucent fallback automatically",
        "v2.1.0: new Apps tab \u2014 trending, new, open-source and useful Android apps, found live",
        "Apps automation: GitHub, Product Hunt, APKMirror, F-Droid and app blogs searched on open and in background, cached offline",
        "App cards with front save/share/get-app icons, badges, source and date; search and Saved include apps",
        "Update card on open: version + features with Update now, Update later and Skip this version",
        "v2.0.0: pricing removed completely \u2014 TechKura is now Home, News and AI only",
        "Phones and Compare tabs removed \u2014 fully news and blogs focused",
        "Upcoming Launches are automatic: live tech news searched for leaks, rumours and teasers, grouped by phone",
        "Recently Launched is automatic too \u2014 no outdated coming-soon list ever",
        "AI tab now pulls 21 verified AI sources: OpenAI, DeepMind, Hugging Face, Wired AI, MarkTechPost, Unite.AI, Synced and more",
        "Full articles fixed: stronger extraction plus AMP fallback, stories open complete instead of summaries",
        
        "Offline 300 tech + 300 AI full articles with images, copyable text",
        "Latest-news notifications every 2h/3h with quiet hours",
    )

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val raw = Net.get(MANIFEST_URL) ?: return@withContext null
        parseRelease(raw, BuildConfig.VERSION_NAME)
    }

    /** Parse a GitHub latest-release API response. Null if not newer / no APK asset. */
    fun parseRelease(raw: String, localVersion: String): UpdateInfo? {
        return try {
            val json = JSONObject(raw)
            if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
            val version = json.optString("tag_name").removePrefix("v").trim()
            if (version.isBlank() || !isNewer(version, localVersion)) return null
            val assets = json.optJSONArray("assets") ?: return null
            var apkUrl = ""
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                val url = a.optString("browser_download_url").trim()
                if (!url.startsWith("https://")) continue
                if (name.equals("TechKura.apk", true)) { apkUrl = url; break }
                if (apkUrl.isBlank() && name.endsWith(".apk", true)) apkUrl = url
            }
            if (apkUrl.isBlank()) return null
            val feats = json.optString("body").lines()
                .map { it.trim() }
                .filter { it.startsWith("- ") || it.startsWith("* ") || it.startsWith("• ") }
                .map { it.drop(2).trim() }
                .filter { it.isNotBlank() }
                .take(12)
            UpdateInfo(version, feats.ifEmpty { listOf("New version available") }, apkUrl)
        } catch (_: Exception) { null }
    }

    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }; val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    /** Null = OK; otherwise the specific reason the APK was rejected. */
    fun verifyApkDetailed(context: Context, file: File): String? {
        return try {
            val pm = context.packageManager
            val flags = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
                ?: return "Downloaded file is not a valid app package."
            if (archive.packageName != context.packageName)
                return "Downloaded package (${archive.packageName}) does not match TechKura."
            val installed = pm.getPackageInfo(context.packageName, flags)
            fun certs(info: android.content.pm.PackageInfo): Set<String> {
                val si = info.signingInfo ?: return emptySet()
                // Archive info sometimes leaves apkContentsSigners empty on
                // some Android versions; history carries the same cert.
                val signers = si.apkContentsSigners?.takeIf { it.isNotEmpty() }
                    ?: si.signingCertificateHistory ?: return emptySet()
                return signers.map {
                    java.security.MessageDigest.getInstance("SHA-256")
                        .digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }
                }.toSet()
            }
            val a = certs(archive); val b = certs(installed)
            when {
                a.isEmpty() -> "Could not read the downloaded app's signature."
                b.isEmpty() -> "Could not read the installed app's signature."
                a.intersect(b).isEmpty() -> "Signature mismatch — update not trusted, install cancelled."
                else -> null
            }
        } catch (e: Exception) { "Signature check failed: ${e.message ?: e.javaClass.simpleName}" }
    }

    fun verifyApkSignature(context: Context, file: File): Boolean =
        verifyApkDetailed(context, file) == null

    /** True when Android lets TechKura itself start an install (unknown-sources). */
    fun canInstall(context: Context): Boolean =
        try { context.packageManager.canRequestPackageInstalls() } catch (_: Exception) { false }

    /** Opens Android's "Allow TechKura to install apps" settings screen. */
    fun openInstallPermissionSettings(context: Context): Boolean = try {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent); true
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        } catch (_: Exception) { false }
    }

    /** Fallback: hand the APK link to the browser. */
    fun openInBrowser(context: Context, info: UpdateInfo): Boolean = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Exception) { false }

    // ---- pure helpers (unit-tested) ----

    /** Auto-check card visibility: hidden for a skipped version and
     *  after "Update later" in this session (re-asks next open);
     *  a manual Settings check always shows it. */
    fun shouldShowUpdate(
        versionName: String, skippedVersion: String,
        dismissedThisSession: Boolean, manual: Boolean = false,
    ): Boolean = manual ||
        (versionName != skippedVersion && !dismissedThisSession)

    fun isRedirect(code: Int): Boolean = code in intArrayOf(301, 302, 303, 307, 308)

    /** Resolve a redirect Location (absolute or relative) against the current URL. */
    fun resolveRedirect(current: String, location: String?): String? {
        val loc = location?.trim().orEmpty()
        if (loc.isBlank()) return null
        return try { URL(URL(current), loc).toString() } catch (_: Exception) { null }
    }

    fun httpErrorMessage(code: Int): String = when (code) {
        403 -> "Download blocked by server (HTTP 403). Try Download in browser."
        404 -> "Update file not found on server (HTTP 404)."
        429 -> "Server rate limit (HTTP 429). Wait a few minutes and retry."
        in 500..599 -> "Server error (HTTP $code). Try again later."
        else -> "Download failed (HTTP $code)."
    }

    /** -1 when total size is unknown. */
    fun progressPercent(downloaded: Long, total: Long): Int =
        if (total <= 0) -1 else ((downloaded * 100) / total).toInt().coerceIn(0, 100)

    data class DownloadResult(val success: Boolean, val message: String)

    /**
     * Download with manual redirect handling (GitHub 302 -> release assets),
     * progress callback (percent -1 = unknown, bytes so far) and a specific
     * message for every failure stage — never a silent generic failure.
     */
    suspend fun downloadAndInstall(
        context: Context, info: UpdateInfo,
        onProgress: (percent: Int, bytes: Long) -> Unit = { _, _ -> },
    ): DownloadResult = withContext(Dispatchers.IO) {
        if (!canInstall(context)) return@withContext DownloadResult(false,
            "Install permission needed: allow TechKura to install updates, then tap Update now again.")
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "TechKura-${info.versionName}.apk")
        try {
            var url = info.apkUrl
            var conn: HttpURLConnection? = null
            var hops = 0
            while (true) {
                val c = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20000; readTimeout = 90000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "TechKura/${BuildConfig.VERSION_NAME} (Android)")
                    setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                }
                val code = c.responseCode
                if (isRedirect(code)) {
                    val next = resolveRedirect(url, c.getHeaderField("Location"))
                    c.disconnect()
                    if (next == null || !next.startsWith("https://"))
                        return@withContext DownloadResult(false, "Download redirect was invalid (HTTP $code). Try Download in browser.")
                    if (++hops > 5)
                        return@withContext DownloadResult(false, "Too many download redirects. Try Download in browser.")
                    url = next; continue
                }
                if (code !in 200..299) {
                    c.disconnect()
                    return@withContext DownloadResult(false, httpErrorMessage(code))
                }
                conn = c; break
            }
            val total = conn!!.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); downloaded += n
                        withContext(Dispatchers.Main) { onProgress(progressPercent(downloaded, total), downloaded) }
                    }
                }
            }
            conn.disconnect()
            if (total > 0 && downloaded < total)
                return@withContext DownloadResult(false,
                    "Download incomplete ($downloaded of $total bytes). Check connection and retry.")
            if (file.length() < 100_000)
                return@withContext DownloadResult(false,
                    "Downloaded file too small (${file.length()} bytes) — not a valid update. Retry or use Download in browser.")
            if (file.length() > 300_000_000)
                return@withContext DownloadResult(false, "Downloaded file is unexpectedly large. Install cancelled.")
            verifyApkDetailed(context, file)?.let { reason ->
                file.delete(); return@withContext DownloadResult(false, reason)
            }
            val uri = FileProvider.getUriForFile(context, "com.arybishal.techkura.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                withContext(Dispatchers.Main) { context.startActivity(intent) }
            } catch (e: Exception) {
                return@withContext DownloadResult(false,
                    "Could not open the installer: ${e.message ?: e.javaClass.simpleName}. Use Download in browser.")
            }
            DownloadResult(true, "Installer opened — tap Install to finish updating.")
        } catch (e: java.net.UnknownHostException) {
            DownloadResult(false, "No internet connection (host not reachable). Retry when online.")
        } catch (e: java.net.SocketTimeoutException) {
            DownloadResult(false, "Download timed out. Check connection and retry.")
        } catch (e: Exception) {
            DownloadResult(false, "Download failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }
}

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

    val recentFeatures = listOf(        "UAE prices fixed: latest Android phones added, noon/Amazon.ae matching rebuilt (v1.4.5)",        "Price check status in phone detail: found / no match / blocked per store",
        "Compare table fixed: proper 3-column grid, values no longer run together (v1.4.4)",
        "Compare sections de-duplicated, blank rows removed, header cards aligned",
        "Voice pack extraction fixed for real: missing helper libraries now linked into the app (v1.4.3)",
        "Voice download crash fixed: pack installs, auto-selects, no app close (v1.4.2)", "Voice download resumes if interrupted; errors shown in Voices, never crash",
        "Voice select fixed: tap card or Use this voice, download auto-selects, selection saved (v1.4.1)", "Listen button fixed: full width, one line, no clipping; selected voice shown", "Listen to news: 3 voices to sample and pick — Google Indian English, Kokoro offline, Piper offline (v1.4.0)",         "Reader Listen button: play/pause/stop, speed 0.75x-1.5x, paragraph highlight, works offline",                           
        "Voice packs download in app (Kokoro ~334 MB, Piper ~64 MB) with progress and delete; then fully offline",
        "Read article button on every news card (Home, News, AI, search, rumours)",
        "Full articles fixed: original page fetched, complete text/headings/images (v1.3.1)",
        "Refresh price button force-checks noon + Amazon.ae online when price unavailable", "Copy any news: long-press to select headline/body text, Copy button in reader", "Exact prices only from noon.com and Amazon.ae, auto-fetched for the phones list",
        "Upcoming Launches 14 devices + Recently Launched in China 13 devices", "Offline raised: 300 tech + 300 AI stories with full text and images",
        
        
        
        
        
        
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

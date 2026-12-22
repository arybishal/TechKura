package com.arybishal.techkura.update

import android.content.Context
import android.content.Intent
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

    val recentFeatures = listOf(
        "New AI section: Today in AI, model launches, research, tools, policy (v1.1.0)",
        "Offline reading: 150 tech + 150 AI articles saved, latest 30 days only",
        "Device Specification: full 15-section spec sheets, works offline",
        "Compare any phone: search or fetch live from web, differences-only, save offline",
        "My Devices: price watch with history and drop/increase alerts",
        "Notifications inbox: price, AI launch, upcoming phone and update alerts",
        "Live tech & AI news with full in-app article reader",
        "Country-wise prices with stores (Nepal, UAE, India, Qatar, Saudi Arabia, Malaysia)",
        "Deals, EMI & customs calculators, AI Phone Finder",
        "Auto update check on open with Recent features popup",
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

    fun verifyApkSignature(context: Context, file: File): Boolean {
        return try {
            val pm = context.packageManager
            val flags = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: return false
            if (archive.packageName != context.packageName) return false
            val installed = pm.getPackageInfo(context.packageName, flags)
            fun certs(info: android.content.pm.PackageInfo): Set<String> =
                info.signingInfo?.apkContentsSigners?.map {
                    java.security.MessageDigest.getInstance("SHA-256")
                        .digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }
                }?.toSet() ?: emptySet()
            val a = certs(archive); val b = certs(installed)
            a.isNotEmpty() && a == b
        } catch (_: Exception) { false }
    }

    suspend fun downloadAndInstall(context: Context, info: UpdateInfo): Boolean = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val file = File(dir, "TechKura-${info.versionName}.apk")
            val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000; readTimeout = 90000
                setRequestProperty("User-Agent", "TechKura/${BuildConfig.VERSION_NAME}")
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) return@withContext false
            conn.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
            if (file.length() < 100_000 || file.length() > 300_000_000) return@withContext false
            if (!verifyApkSignature(context, file)) { file.delete(); return@withContext false }
            val uri = FileProvider.getUriForFile(context, "com.arybishal.techkura.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) { context.startActivity(intent) }
            true
        } catch (_: Exception) { false }
    }
}

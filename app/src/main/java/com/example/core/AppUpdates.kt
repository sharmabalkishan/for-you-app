package com.example.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class AvailableUpdate(val versionCode: Long, val versionName: String, val apkUrl: String, val size: Long, val sha256: String)

object AppUpdates {
    private const val REPO = "sharmabalkishan/for-you-app"
    private const val CERT = "84c1f15953e00a3bb785bfdd0b9454664820f309ff4ef89024b83de16be66e84"
    private const val MAX_APK_BYTES = 200L * 1024 * 1024

    @Suppress("DEPRECATION")
    private fun installed(context: Context): PackageInfo =
        context.packageManager.getPackageInfo(context.packageName, signingFlags())

    @Suppress("DEPRECATION")
    private fun signingFlags(): Int = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun code(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    fun currentVersion(context: Context): String = installed(context).versionName.orEmpty()

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }

    @Suppress("DEPRECATION")
    private fun signer(info: PackageInfo): String? {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures?.singleOrNull()?.let { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }
    }

    private fun connection(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "ForYou-Android-Updater")
    }

    suspend fun check(context: Context): AvailableUpdate? = withContext(Dispatchers.IO) {
        val conn = connection("https://api.github.com/repos/$REPO/releases/latest")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (conn.responseCode == 404) return@withContext null
            check(conn.responseCode == 200) { "Could not check updates (HTTP ${conn.responseCode})." }
            val release = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) return@withContext null
            val tag = release.optString("tag_name")
            val version = tag.removePrefix("for-you-v").toLongOrNull() ?: return@withContext null
            if (tag != "for-you-v$version" || version <= code(installed(context))) return@withContext null
            val assetName = "ForYou-v$version.apk"
            val assets = release.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name") != assetName) continue
                val size = asset.optLong("size")
                val sha = asset.optString("digest").removePrefix("sha256:").lowercase(Locale.ROOT)
                val url = "https://github.com/$REPO/releases/download/$tag/$assetName"
                check(asset.optString("browser_download_url") == url && size in 1..MAX_APK_BYTES) { "Invalid update metadata." }
                return@withContext AvailableUpdate(version, release.optString("name").ifBlank { tag }, url, size, sha.takeIf { it.matches(Regex("[0-9a-f]{64}")) }.orEmpty())
            }
            error("The published update APK is missing.")
        } finally {
            conn.disconnect()
        }
    }

    suspend fun download(context: Context, update: AvailableUpdate, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "app_updates").apply { mkdirs() }
        val apk = File(dir, "ForYou-v${update.versionCode}.apk")
        val partial = File(dir, "${apk.name}.part.apk")
        val conn = connection(update.apkUrl)
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            check(update.apkUrl == "https://github.com/$REPO/releases/download/for-you-v${update.versionCode}/ForYou-v${update.versionCode}.apk")
            check(conn.responseCode == 200) { "Download failed (HTTP ${conn.responseCode})." }
            check(conn.url.protocol == "https") { "Insecure download rejected." }
            var total = 0L
            var reported = -1
            conn.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= update.size && total <= MAX_APK_BYTES) { "Update file is larger than expected." }
                        digest.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                        val percent = (total * 100 / update.size).toInt()
                        if (percent != reported) {
                            reported = percent
                            withContext(Dispatchers.Main) { onProgress(percent / 100f) }
                        }
                    }
                }
            }
            check(total == update.size) { "Incomplete update download." }
            check(update.sha256.isEmpty() || hex(digest.digest()) == update.sha256) { "Update checksum mismatch." }
            verify(context, partial, update.versionCode)
            if (apk.exists()) apk.delete()
            check(partial.renameTo(apk)) { "Could not save update APK." }
            apk
        } finally {
            partial.delete()
            conn.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    fun verify(context: Context, apk: File, version: Long) {
        val current = installed(context)
        val candidate = context.packageManager.getPackageArchiveInfo(apk.absolutePath, signingFlags())
            ?: error("Invalid Android update APK.")
        check(candidate.packageName == context.packageName) { "This is not a For You update." }
        check(version == code(candidate) && version > code(current)) { "Update version is invalid or not newer." }
        check(signer(current) == CERT && signer(candidate) == CERT) { "Update signing certificate does not match. Your existing app is safe." }
    }

    fun install(context: Context, apk: File, version: Long) {
        verify(context, apk, version)
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }
}

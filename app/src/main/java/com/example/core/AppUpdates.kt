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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class AvailableUpdate(val versionCode: Long, val versionName: String, val apkUrl: String, val size: Long, val etag: String?)

object AppUpdates {
    private val downloadGate = Mutex()
    private const val CERT = "84c1f15953e00a3bb785bfdd0b9454664820f309ff4ef89024b83de16be66e84"

    @Suppress("DEPRECATION")
    private fun installed(context: Context): PackageInfo =
        context.packageManager.getPackageInfo(context.packageName, signingFlags())

    @Suppress("DEPRECATION")
    private fun signingFlags(): Int = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun code(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    fun currentVersion(context: Context): String = installed(context).versionName.orEmpty()
    fun currentVersionCode(context: Context): Long = code(installed(context))

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }

    @Suppress("DEPRECATION")
    private fun signer(info: PackageInfo): String? {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures?.singleOrNull()?.let { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }
    }

    private fun connection(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
        instanceFollowRedirects = false
        useCaches = false
        setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0")
        setRequestProperty("Accept-Encoding", "identity")
        setRequestProperty("User-Agent", "ForYou-Android-Updater")
    }

    /** Launch checks only read metadata; the user explicitly starts the APK transfer. */
    suspend fun check(context: Context): AvailableUpdate? = withContext(Dispatchers.IO) {
        val info = installed(context)
        val page = connection(WebsiteUpdatePolicy.PAGE_URL)
        val version = try {
            page.setRequestProperty("Accept", "text/html")
            check(page.responseCode == 200) { "Could not check the For You website (HTTP ${page.responseCode})." }
            check(page.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) == "text/html") {
                "The update website returned an unexpected response."
            }
            val bytes = ByteArrayOutputStream()
            page.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    check(bytes.size() + n <= WebsiteUpdatePolicy.MAX_PAGE_BYTES) { "Update page is too large." }
                    bytes.write(buffer, 0, n)
                }
            }
            WebsiteUpdatePolicy.parsePage(bytes.toString("UTF-8"))
        } finally {
            page.disconnect()
        }
        // A website that is publishing an older test build must not downgrade this device.
        if (!WebsiteUpdatePolicy.isNewer(version, code(info))) return@withContext null
        val metadata = connection(WebsiteUpdatePolicy.APK_URL)
        metadata.requestMethod = "HEAD"
        try {
            check(metadata.responseCode == 200) { "Update file is not available on the website (HTTP ${metadata.responseCode})." }
            val asset = WebsiteUpdatePolicy.asset(version.code, metadata.contentType,
                metadata.getHeaderField("Content-Length"), metadata.getHeaderField("ETag"))
            AvailableUpdate(version.code, version.name, WebsiteUpdatePolicy.APK_URL, asset.size, asset.etag)
        } finally {
            metadata.disconnect()
        }
    }

    suspend fun download(context: Context, update: AvailableUpdate, onProgress: (Float) -> Unit): File = downloadGate.withLock { withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "app_updates").apply { mkdirs() }
        val apk = File(dir, "ForYou-v${update.versionCode}.apk")
        val partial = File(dir, "${apk.name}.part.apk")
        check(update.apkUrl == WebsiteUpdatePolicy.APK_URL) { "Unofficial update URL rejected." }
        val current = installed(context)
        check(update.versionCode > code(current) && signer(current) == CERT) { "This update cannot be applied to your installed app." }
        val conn = connection(WebsiteUpdatePolicy.APK_URL)
        update.etag?.let { conn.setRequestProperty("If-Match", it) }
        try {
            check(conn.responseCode == 200) { "Download failed (HTTP ${conn.responseCode})." }
            WebsiteUpdatePolicy.verifyDownload(WebsiteUpdatePolicy.Asset(update.size, update.etag),
                WebsiteUpdatePolicy.asset(update.versionCode, conn.contentType,
                    conn.getHeaderField("Content-Length"), conn.getHeaderField("ETag")))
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
                        check(total <= update.size && total <= WebsiteUpdatePolicy.MAX_APK_BYTES) { "Update file is larger than expected." }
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
            verify(context, partial, update.versionCode)
            if (apk.exists()) apk.delete()
            check(partial.renameTo(apk)) { "Could not save update APK." }
            apk
        } finally {
            partial.delete()
            conn.disconnect()
        }
    } }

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

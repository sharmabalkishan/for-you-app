package com.example.core

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import com.example.ui.theme.AppAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Public presentation settings only; owner credentials never travel to the social APK. */
data class OwnerAppSettings(
    val revision: Int = 0,
    val notice: String = "",
    val defaultTheme: String = "soft_love",
    val startupUpdateEnabled: Boolean = true
)

object OwnerAppControl {
    private const val ENDPOINT = "https://jazewxhaendzxqqnnxyb.supabase.co/rest/v1/fy_native_public_config?id=eq.1&select=revision,notice,default_theme,startup_update_enabled"
    private const val PUBLISHABLE_KEY = "sb_publishable_FvmW77yf0CThwSspVQ-S0w_ogPyCyea"
    val state = mutableStateOf(OwnerAppSettings())
    private var lastAttempt = -60_000L
    private var fetching = false
    private val themes = setOf("soft_love", "lavender", "ocean", "sage", "peach", "classic")

    internal fun validate(revision: Int, notice: String, theme: String, startup: Boolean): OwnerAppSettings? {
        if (revision < 0 || notice.length > 240 || theme !in themes) return null
        return OwnerAppSettings(revision, notice.trim(), theme, startup)
    }

    internal fun parse(raw: String): OwnerAppSettings? = runCatching {
        val rows = JSONArray(raw)
        if (rows.length() != 1) return null
        val o: JSONObject = rows.getJSONObject(0)
        if (o.opt("startup_update_enabled") !is Boolean || o.opt("notice") !is String ||
            o.opt("default_theme") !is String || o.opt("revision") !is Number) return null
        validate(o.getInt("revision"), o.getString("notice"), o.getString("default_theme"), o.getBoolean("startup_update_enabled"))
    }.getOrNull()

    /** Call from the foreground main thread. Failure never blocks existing app/session. */
    suspend fun refresh(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (fetching || now - lastAttempt < 60_000L) return
        lastAttempt = now
        fetching = true
        try {
            val next = withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    conn = URL(ENDPOINT).openConnection() as HttpURLConnection
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 5_000
                    conn.readTimeout = 5_000
                    conn.requestMethod = "GET"
                    conn.setRequestProperty("apikey", PUBLISHABLE_KEY)
                    conn.setRequestProperty("Accept", "application/json")
                    if (conn.responseCode != 200) return@withContext null
                    val data = ByteArrayOutputStream()
                    conn.inputStream.use { input ->
                        val buf = ByteArray(1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            if (data.size() + n > 8192) return@withContext null
                            data.write(buf, 0, n)
                        }
                    }
                    parse(data.toString("UTF-8"))
                } catch (_: java.io.IOException) {
                    null
                } finally {
                    conn?.disconnect()
                }
            }
            if (next != null && next.revision >= state.value.revision) {
                state.value = next
                AppAppearance.applyOwnerDefault(context, next.defaultTheme)
            }
        } finally {
            fetching = false
        }
    }
}

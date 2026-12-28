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
data class OwnerCustomTheme(val id: String, val name: String, val background: String, val card: String, val accent: String, val ink: String, val tint: String)

data class OwnerAppSettings(
    val revision: Int = 0,
    val notice: String = "",
    val defaultTheme: String = "soft_love",
    val startupUpdateEnabled: Boolean = true,
    val customThemes: List<OwnerCustomTheme> = emptyList(),
    val brandName: String = "For You",
    val brandBio: String = "Love, friendship & moments — softly shared",
    val brandLogo: String = ""
)

object OwnerAppControl {
    private const val ENDPOINT = "https://jazewxhaendzxqqnnxyb.supabase.co/rest/v1/fy_native_public_config?id=eq.1&select=revision,notice,default_theme,startup_update_enabled,custom_themes,brand_name,brand_bio,brand_logo"
    private const val PUBLISHABLE_KEY = "sb_publishable_FvmW77yf0CThwSspVQ-S0w_ogPyCyea"
    val state = mutableStateOf(OwnerAppSettings())
    private var lastAttempt = -60_000L
    private var fetching = false
    private val themes = setOf("soft_love", "lavender", "ocean", "sage", "peach", "classic")

    private val hex = Regex("^#[0-9A-Fa-f]{6}$")
    private fun lum(c: String): Double {
        val rgb = listOf(1,3,5).map { c.substring(it,it+2).toInt(16) / 255.0 }.map {
            if (it <= .04045) it / 12.92 else Math.pow((it + .055) / 1.055, 2.4)
        }
        return .2126 * rgb[0] + .7152 * rgb[1] + .0722 * rgb[2]
    }
    private fun contrast(a: String,b: String): Double {
        val x=lum(a);val y=lum(b);return (maxOf(x,y)+.05)/(minOf(x,y)+.05)
    }
    private fun validTheme(t: OwnerCustomTheme): Boolean =
        t.id.matches(Regex("custom_[a-z0-9]{8,20}")) && t.name.isNotBlank() && t.name.length <= 26 &&
        listOf(t.background,t.card,t.accent,t.ink,t.tint).all { hex.matches(it) } &&
        contrast(t.ink,t.background)>=4.5 && contrast(t.ink,t.card)>=4.5 &&
        contrast("#FFFFFF",t.accent)>=4.5 && contrast(t.accent,t.card)>=4.5
    internal fun validate(revision: Int, notice: String, theme: String, startup: Boolean,
                          custom: List<OwnerCustomTheme> = emptyList(), brandName: String = "For You",
                          brandBio: String = "Love, friendship & moments — softly shared", brandLogo: String = ""): OwnerAppSettings? {
        if (revision < 0 || notice.length > 240 || custom.size > 6 || custom.any { !validTheme(it) } ||
            custom.map { it.id }.toSet().size != custom.size || theme !in (themes + custom.map { it.id }) ||
            brandName.isBlank() || brandName.length > 28 || brandBio.length > 120 || brandLogo.length > 100000 ||
            (brandLogo.isNotEmpty() && !brandLogo.matches(Regex("data:image/jpeg;base64,[A-Za-z0-9+/]+={0,2}")))) return null
        return OwnerAppSettings(revision, notice.trim(), theme, startup, custom, brandName.trim(),brandBio.trim(),brandLogo)
    }

    internal fun parse(raw: String): OwnerAppSettings? = runCatching {
        val rows = JSONArray(raw)
        if (rows.length() != 1) return null
        val o: JSONObject = rows.getJSONObject(0)
        if (o.opt("startup_update_enabled") !is Boolean || o.opt("notice") !is String ||
            o.opt("default_theme") !is String || o.opt("revision") !is Number) return null
        val array=o.optJSONArray("custom_themes") ?: JSONArray()
        if(array.length()>6)return null
        val custom=(0 until array.length()).map { i ->
            val t=array.getJSONObject(i)
            OwnerCustomTheme(t.getString("id"),t.getString("name"),t.getString("background"),t.getString("card"),t.getString("accent"),t.getString("ink"),t.getString("tint"))
        }
        validate(o.getInt("revision"), o.getString("notice"), o.getString("default_theme"), o.getBoolean("startup_update_enabled"),
            custom,o.optString("brand_name","For You"),o.optString("brand_bio","Love, friendship & moments — softly shared"),o.optString("brand_logo",""))
    }.getOrNull()

    fun restore(context: Context) {
        val raw=context.getSharedPreferences("foryou_public_design",Context.MODE_PRIVATE).getString("json",null) ?: return
        if(raw.length>120000)return
        val cached=parse(raw) ?: return
        state.value=cached
        AppAppearance.applyOwnerDesign(context,cached.defaultTheme,cached.customThemes)
    }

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
                            if (data.size() + n > 120000) return@withContext null
                            data.write(buf, 0, n)
                        }
                    }
                    val raw=data.toString("UTF-8")
                    parse(raw)?.let { it to raw }
                } catch (_: java.io.IOException) {
                    null
                } finally {
                    conn?.disconnect()
                }
            }
            if (next != null && next.first.revision >= state.value.revision) {
                state.value = next.first
                AppAppearance.applyOwnerDesign(context, next.first.defaultTheme, next.first.customThemes)
                context.getSharedPreferences("foryou_public_design",Context.MODE_PRIVATE).edit().putString("json",next.second).apply()
            }
        } finally {
            fetching = false
        }
    }
}

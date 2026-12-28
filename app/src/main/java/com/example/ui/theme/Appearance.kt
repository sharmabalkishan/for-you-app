package com.example.ui.theme

import android.content.Context
import com.example.core.OwnerCustomTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

data class AppearancePalette(
    val background: Color,
    val card: Color,
    val primary: Color,
    val accent: Color,
    val tint: Color,
    val ink: Color,
    val muted: Color,
    val border: Color,
    val variant: Color
)

/** Stable preference IDs: independent of login, social data and each conversation's chat theme. */
enum class AppearanceTheme(val id: String, val label: String, val palette: AppearancePalette) {
    SOFT_LOVE("soft_love", "Soft Love", AppearancePalette(
        SoftLoveBackground, SoftLoveCard, SoftLovePrimaryPink, SoftLoveDeepPink,
        SoftLoveLightPink, SoftLoveDarkText, SoftLoveSecondaryText, SoftLoveBorder, SoftLoveSurfaceVariant)),
    LAVENDER("lavender", "Lavender Dream", AppearancePalette(
        Color(0xFFF2EDFC), Color(0xFFFCFAFF), Color(0xFF7355B1), Color(0xFF604296),
        Color(0xFFE6DAFC), Color(0xFF302448), Color(0xFF675877), Color(0xFFDCCEF1), Color(0xFFEDE5FA))),
    OCEAN("ocean", "Ocean Blue", AppearancePalette(
        Color(0xFFE9F5FA), Color(0xFFF8FCFF), Color(0xFF176D91), Color(0xFF125777),
        Color(0xFFCFEAF5), Color(0xFF173B4B), Color(0xFF4C6B79), Color(0xFFC4DEE8), Color(0xFFDEF1F7))),
    SAGE("sage", "Sage Garden", AppearancePalette(
        Color(0xFFEAF3EB), Color(0xFFFAFDF9), Color(0xFF39734F), Color(0xFF2F6145),
        Color(0xFFD3E8D6), Color(0xFF223D2C), Color(0xFF506B58), Color(0xFFC6DCC9), Color(0xFFDFEEE1))),
    PEACH("peach", "Peach Sunset", AppearancePalette(
        Color(0xFFFFEFE6), Color(0xFFFFFBF7), Color(0xFFA84C34), Color(0xFF8A3F2B),
        Color(0xFFFFDCCD), Color(0xFF4D2D25), Color(0xFF785B50), Color(0xFFF1CFC0), Color(0xFFFCE4D8))),
    CLASSIC("classic", "Classic Pearl", AppearancePalette(
        Color(0xFFF0F3F6), Color(0xFFFCFDFE), Color(0xFF4B596C), Color(0xFF384659),
        Color(0xFFDDE4EC), Color(0xFF253244), Color(0xFF5B6877), Color(0xFFD3DCE5), Color(0xFFE7EDF3)));

    companion object {
        fun fromId(id: String?): AppearanceTheme = entries.firstOrNull { it.id == id } ?: SOFT_LOVE
    }
}

data class AppearanceChoice(val id: String, val label: String, val palette: AppearancePalette)

/** User preferences and remote design are independent from chat palettes and private data. */
object AppAppearance {
    private const val PREFS = "foryou_appearance"
    private const val KEY = "app_theme_id"
    private val userPreference = mutableStateOf<String?>(null)
    private val ownerDefault = mutableStateOf(AppearanceTheme.SOFT_LOVE.id)
    private val remote = mutableStateOf<List<AppearanceChoice>>(emptyList())
    val choices: List<AppearanceChoice> get() = AppearanceTheme.entries.map { AppearanceChoice(it.id,it.label,it.palette) } + remote.value
    val selectedId: String get() {
        val ids=choices.map { it.id }
        return userPreference.value?.takeIf { it in ids } ?: ownerDefault.value.takeIf { it in ids } ?: AppearanceTheme.SOFT_LOVE.id
    }
    // Legacy call sites compare against Soft Love; custom colors use the chosen palette.
    val selected: AppearanceTheme get() = AppearanceTheme.entries.firstOrNull { it.id == selectedId } ?: AppearanceTheme.CLASSIC
    val palette: AppearancePalette get() = choices.first { it.id == selectedId }.palette
    fun restore(context: Context) {
        userPreference.value=context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY,null)
    }
    private fun c(hex:String)=Color(0xFF000000L or hex.removePrefix("#").toLong(16))
    fun applyOwnerDesign(context: Context, id: String, themes: List<OwnerCustomTheme>) {
        remote.value=themes.map { t ->
            val background=c(t.background);val card=c(t.card);val accent=c(t.accent);val tint=c(t.tint);val ink=c(t.ink)
            AppearanceChoice(t.id,t.name,AppearancePalette(background,card,accent,accent,tint,ink,ink,tint,tint))
        }
        ownerDefault.value=id
        userPreference.value=context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY,null)
    }
    fun applyOwnerDefault(context: Context,id: String) = applyOwnerDesign(context,id,emptyList())
    fun select(context: Context, theme: AppearanceTheme) = select(context,theme.id)
    fun select(context: Context, id: String) {
        if (choices.none { it.id==id }) return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY,id).apply()
        userPreference.value=id
    }
    fun resetToOwnerDefault(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        userPreference.value=null
    }
    fun backgroundFor(original: Color) = if (selectedId == AppearanceTheme.SOFT_LOVE.id) original else palette.background
    fun surfaceFor(original: Color) = if (selectedId == AppearanceTheme.SOFT_LOVE.id) original else palette.card
    fun accentFor(original: Color) = if (selectedId == AppearanceTheme.SOFT_LOVE.id) original else palette.accent
    fun inkFor(original: Color) = if (selectedId == AppearanceTheme.SOFT_LOVE.id) original else palette.ink
    fun mutedFor(original: Color) = if (selectedId == AppearanceTheme.SOFT_LOVE.id) original else palette.muted
    fun borderFor(original: Color) = if (selectedId == AppearanceTheme.SOFT_LOVE.id) original else palette.border
    fun tintFor(original: Color) = if (selectedId == AppearanceTheme.SOFT_LOVE.id) original else palette.tint
}

val AppearanceBackground get() = AppAppearance.palette.background
val AppearanceCard get() = AppAppearance.palette.card
val AppearancePrimaryPink get() = AppAppearance.palette.primary
val AppearanceDeepPink get() = AppAppearance.palette.accent
val AppearanceLightPink get() = AppAppearance.palette.tint
val AppearanceDarkText get() = AppAppearance.palette.ink
val AppearanceSecondaryText get() = AppAppearance.palette.muted
val AppearanceBorder get() = AppAppearance.palette.border
val AppearanceSurfaceVariant get() = AppAppearance.palette.variant
val AppearanceGradient get() = Brush.linearGradient(listOf(AppearancePrimaryPink, AppearanceDeepPink))
val AppearanceBgGradient get() = Brush.verticalGradient(listOf(AppearanceCard, AppearanceBackground, AppearanceSurfaceVariant))

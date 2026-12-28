package com.example.ui.theme

import android.content.Context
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

/** Only appearance observes this state. Existing chat palettes and call screens keep their own colors. */
object AppAppearance {
    private const val PREFS = "foryou_appearance"
    private const val KEY = "app_theme_id"
    private val selection = mutableStateOf(AppearanceTheme.SOFT_LOVE)
    val selected: AppearanceTheme get() = selection.value
    val palette: AppearancePalette get() = selected.palette

    fun restore(context: Context) {
        selection.value = AppearanceTheme.fromId(context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
    }

    /** The operator only changes the default, never a user's saved personal choice. */
    fun applyOwnerDefault(context: Context, id: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY)) selection.value = AppearanceTheme.fromId(id)
    }

    fun select(context: Context, theme: AppearanceTheme) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, theme.id).apply()
        selection.value = theme
    }

    // The default theme retains the existing bespoke feed, profile and inbox colors.
    fun backgroundFor(original: Color) = if (selected == AppearanceTheme.SOFT_LOVE) original else palette.background
    fun surfaceFor(original: Color) = if (selected == AppearanceTheme.SOFT_LOVE) original else palette.card
    fun accentFor(original: Color) = if (selected == AppearanceTheme.SOFT_LOVE) original else palette.accent
    fun inkFor(original: Color) = if (selected == AppearanceTheme.SOFT_LOVE) original else palette.ink
    fun mutedFor(original: Color) = if (selected == AppearanceTheme.SOFT_LOVE) original else palette.muted
    fun borderFor(original: Color) = if (selected == AppearanceTheme.SOFT_LOVE) original else palette.border
    fun tintFor(original: Color) = if (selected == AppearanceTheme.SOFT_LOVE) original else palette.tint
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

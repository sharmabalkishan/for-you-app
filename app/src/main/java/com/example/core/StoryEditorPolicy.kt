package com.example.core

/** Canvas tools are explicit and can only open when they apply to the current media. */
object StoryEditorPolicy {
    private val basePanels = listOf("text", "draw", "tone", "media", "privacy")
    fun panels(video: Boolean): List<String> =
        if (video) listOf("text", "draw", "tone", "trim", "sound", "media", "privacy") else basePanels
    fun initialPanel(textMode: Boolean, hasMedia: Boolean, repost: Boolean): String =
        when {
            textMode -> "text"
            hasMedia || repost -> ""
            else -> "media"
        }
    fun toggle(current: String, requested: String, video: Boolean): String =
        if (requested !in panels(video) || requested == current) "" else requested
    fun label(panel: String): String = when (panel) {
        "text" -> "Text"
        "draw" -> "Drawing"
        "tone" -> "Color effects"
        "trim" -> "Clip trim"
        "sound" -> "Soundtrack"
        "media" -> "Media & quality"
        "privacy" -> "Audience & privacy"
        else -> "Edit"
    }
}

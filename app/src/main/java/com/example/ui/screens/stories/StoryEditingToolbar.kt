package com.example.ui.screens.stories

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.StoryEditorPolicy

/** The tool strip changes the contextual controls without leaving the creation canvas. */
@Composable internal fun StoryEditingToolbar(
    panel: String, video: Boolean, enabled: Boolean,
    onSelect: (String) -> Unit, onStickers: () -> Unit
) {
    val labels = mapOf("text" to "Aa", "draw" to "Draw", "tone" to "Tones",
        "trim" to "Trim", "sound" to "Sound", "media" to "Media", "privacy" to "Privacy")
    val colors = FilterChipDefaults.filterChipColors(
        containerColor = Color(0xFF30313B), labelColor = Color.White,
        selectedContainerColor = Color(0xFFFFB5CE), selectedLabelColor = Color(0xFF23151C)
    )
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StoryEditorPolicy.panels(video).forEach { tool ->
            FilterChip(selected=panel==tool,onClick={onSelect(tool)},enabled=enabled,
                label={Text(labels.getValue(tool))},colors=colors,
                modifier=Modifier.testTag("story_tool_"+tool))
            if(tool=="text") FilterChip(selected=false,onClick=onStickers,enabled=enabled,
                label={Text("Stickers")},colors=colors,modifier=Modifier.testTag("story_tool_stickers"))
        }
    }
}

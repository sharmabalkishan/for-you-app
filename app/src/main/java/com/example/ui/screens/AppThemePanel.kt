package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppAppearance
import com.example.ui.theme.AppearanceTheme

@Composable
fun AppThemePanel() {
    val context = LocalContext.current
    val selected = AppAppearance.selectedId
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppAppearance.choices.chunked(2).forEach { themes ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                themes.forEach { theme ->
                    val palette = theme.palette
                    val active = selected == theme.id
                    Surface(
                        modifier = Modifier.weight(1f).testTag("app_theme_" + theme.id)
                            .selectable(selected = active, role = Role.RadioButton,
                                onClick = { AppAppearance.select(context, theme.id) }),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.card,
                        border = androidx.compose.foundation.BorderStroke(
                            if (active) 2.dp else 1.dp, if (active) palette.accent else palette.border)
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(palette.background, palette.tint, palette.accent).forEach { swatch ->
                                        Box(Modifier.size(16.dp).background(swatch, CircleShape)
                                            .border(1.dp, palette.border, CircleShape))
                                    }
                                }
                                RadioButton(selected = active, onClick = null,
                                    colors = androidx.compose.material3.RadioButtonDefaults.colors(
                                        selectedColor = palette.accent, unselectedColor = palette.muted))
                            }
                            Text(theme.label, color = palette.ink, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (themes.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    androidx.compose.material3.TextButton(onClick = { AppAppearance.resetToOwnerDefault(context) }) { Text("Use app default theme") }
    Text("Applies immediately and stays selected on this phone.", style = MaterialTheme.typography.bodySmall)
}

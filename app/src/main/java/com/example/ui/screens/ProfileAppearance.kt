package com.example.ui.screens

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.ProfileAppearancePolicy

private fun prefs(context: Context) = context.getSharedPreferences("profile_appearance", Context.MODE_PRIVATE)
private fun key(uid: String) = "palette_$uid"

@Composable internal fun rememberProfileAppearance(uid: String): ProfileAppearancePolicy {
    val context = LocalContext.current
    val preferences = remember(context) { prefs(context) }
    var appearance by remember(preferences, uid) {
        mutableStateOf(ProfileAppearancePolicy.fromStored(preferences.getString(key(uid), null)))
    }
    DisposableEffect(preferences, uid) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { stored, changed ->
            if (changed == key(uid)) appearance = ProfileAppearancePolicy.fromStored(stored.getString(key(uid), null))
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return appearance
}

@Composable internal fun ProfileAppearanceContent(uid: String) {
    val context = LocalContext.current
    val selected = rememberProfileAppearance(uid)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Choose your profile colors", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("These colors change profile screens for this account on this device. They do not change your public profile for other people.")
        ProfileAppearancePolicy.entries.forEach { option ->
            val accent = Color(option.accent)
            Surface(color = Color(option.background), shape = RoundedCornerShape(20.dp),
                border = BorderStroke(if (selected == option) 2.dp else 1.dp, accent),
                modifier = Modifier.fillMaxWidth().selectable(
                    selected = selected == option,
                    role = Role.RadioButton,
                    onClick = { prefs(context).edit().putString(key(uid), option.name).apply() },
                )) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(34.dp).background(accent, CircleShape))
                        Column(Modifier.weight(1f)) {
                            Text(option.title, color = Color(option.ink), fontWeight = FontWeight.Bold)
                            Text(if (selected == option) "Selected" else "Tap to apply", color = accent)
                        }
                        RadioButton(selected = selected == option, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = accent, unselectedColor = accent))
                    }
                    Surface(color = Color(option.tint), shape = RoundedCornerShape(12.dp)) {
                        Text("Your profile • Posts • Followers", Modifier.padding(12.dp), color = Color(option.ink))
                    }
                }
            }
        }
    }
}

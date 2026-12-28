package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Face3
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.SocialRepository
import com.example.ui.components.ForYouBrandLogo
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.theme.AppearanceBorder as SoftLoveBorder
import com.example.ui.theme.AppearanceDarkText as SoftLoveDarkText
import com.example.ui.theme.AppearanceDeepPink as SoftLoveDeepPink
import com.example.ui.theme.AppearanceLightPink as SoftLoveLightPink
import com.example.ui.theme.AppearancePrimaryPink as SoftLovePrimaryPink
import com.example.ui.theme.AppearanceSecondaryText as SoftLoveSecondaryText
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun ProfileSetupScreen(
    socialRepo: SocialRepository,
    onCompleted: () -> Unit
) {
    val authUser = Firebase.auth.currentUser
    val scope = rememberCoroutineScope()

    var fullName by remember { mutableStateOf(authUser?.displayName.orEmpty()) }
    var username by remember {
        mutableStateOf(
            authUser?.email?.substringBefore("@")
                ?.lowercase()
                ?.replace(Regex("[^a-z0-9._]"), "")
                .orEmpty()
        )
    }
    var gender by remember { mutableStateOf("Boy") }
    var bio by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_romantic_couple),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x88FFF1F5), Color(0xBBFFF1F5))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                shape = RoundedCornerShape(28.dp),
                color = Color.White,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, SoftLoveBorder)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ForYouBrandLogo(compact = true)
                    Text(
                        text = "Personalize Your Space",
                        style = MaterialTheme.typography.headlineLarge,
                        color = SoftLoveDarkText
                    )
                    Text(
                        text = "Your name & gender personalize your profile, Friend Code, and AI friends Sanvi & Jordan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLoveSecondaryText
                    )

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SoftLoveDeepPink,
                        unfocusedBorderColor = SoftLoveBorder,
                        focusedLabelColor = SoftLoveDeepPink,
                        cursorColor = SoftLoveDeepPink
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Full Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_name_input")
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.lowercase().replace(" ", "") },
                        label = { Text("Username") },
                        prefix = { Text("@") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_username_input")
                    )

                    Text(
                        text = "Select Gender (for personalized voice)",
                        style = MaterialTheme.typography.titleSmall,
                        color = SoftLoveDarkText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        listOf("Boy" to "Female Indian voice", "Girl" to "Male Indian voice").forEach { (option, hint) ->
                            val selected = gender == option
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("setup_gender_${option.lowercase()}")
                                    .clickable { gender = option },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) SoftLoveLightPink else Color.White,
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) SoftLoveDeepPink else SoftLoveBorder
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = if (option == "Boy") Icons.Filled.Face else Icons.Filled.Face3,
                                        contentDescription = option,
                                        tint = if (selected) SoftLoveDeepPink else SoftLoveSecondaryText
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = option,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) SoftLoveDeepPink else SoftLoveDarkText
                                    )
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftLoveSecondaryText
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text("Bio (optional)") },
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("City / Location (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg.orEmpty(),
                            color = SoftLoveDeepPink,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    PrimaryGradientButton(
                        text = if (isSaving) "Creating Your Space..." else "Start Exploring For You",
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_complete_button"),
                        onClick = {
                            if (fullName.trim().isBlank()) {
                                errorMsg = "Please enter your full name."
                                return@PrimaryGradientButton
                            }
                            isSaving = true
                            errorMsg = null
                            scope.launch {
                                val res = socialRepo.completeInitialProfile(
                                    fullName = fullName,
                                    username = username.ifBlank { fullName.lowercase().replace(" ", "") },
                                    gender = gender,
                                    bio = bio,
                                    location = location,
                                    maritalStatus = "Single",
                                    dateOfBirth = "",
                                    photoUrl = authUser?.photoUrl?.toString().orEmpty()
                                )
                                isSaving = false
                                res.onSuccess { onCompleted() }
                                    .onFailure { errorMsg = it.localizedMessage ?: "Failed to save profile." }
                            }
                        }
                    )
                }
            }
        }
    }
}

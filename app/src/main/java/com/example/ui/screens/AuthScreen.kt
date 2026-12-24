package com.example.ui.screens

import android.util.Patterns
import android.widget.Toast
import java.util.Locale
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.repository.sendPasswordResetEmail
import com.example.data.repository.signInWithEmail
import com.example.data.repository.signUpWithEmail
import com.example.ui.components.ForYouBrandLogo
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveGradient
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch

private enum class AuthTab { SIGN_IN, CREATE_ACCOUNT }

private fun normalizeEmail(email: String): String =
    email.trim().lowercase(Locale.ROOT)

private fun isValidEmail(email: String): Boolean {
    val normalized = normalizeEmail(email)
    return normalized.isNotEmpty() && Patterns.EMAIL_ADDRESS.matcher(normalized).matches()
}

private fun sanitizeUsername(input: String): String =
    input.trim().lowercase().replace(Regex("[^a-z0-9._]"), "")

@Composable
fun AuthScreen(
    initialReferralCode: String = "",
    onAuthSuccess: () -> Unit,
    onAccountCreationInProgress: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var activeTab by rememberSaveable { mutableStateOf(AuthTab.SIGN_IN) }

    // Sign In fields
    var signInEmail by rememberSaveable { mutableStateOf("") }
    var signInPassword by rememberSaveable { mutableStateOf("") }
    var signInPasswordVisible by remember { mutableStateOf(false) }

    // Create Account fields
    var fullName by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var signUpEmail by rememberSaveable { mutableStateOf("") }
    var signUpPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var referralCode by rememberSaveable { mutableStateOf(initialReferralCode) }
    LaunchedEffect(initialReferralCode) {
        if (initialReferralCode.isNotBlank()) {
            referralCode = initialReferralCode.uppercase(Locale.ROOT).take(24)
            activeTab = AuthTab.CREATE_ACCOUNT
        }
    }
    var signUpPasswordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    // Forgot Password dialog
    var showResetDialog by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }
    var resetDialogError by remember { mutableStateOf<String?>(null) }
    var isSendingReset by remember { mutableStateOf(false) }

    fun clearFeedback() {
        errorMessage = null
        successMessage = null
    }

    fun submitSignIn() {
        focusManager.clearFocus()
        clearFeedback()
        val email = signInEmail.trim()
        when {
            !isValidEmail(email) -> errorMessage = "Please enter a valid email address."
            signInPassword.length < 6 -> errorMessage = "Password must be at least 6 characters."
            else -> {
                isLoading = true
                scope.launch {
                    val result = signInWithEmail(email, signInPassword)
                    isLoading = false
                    result.fold(
                        onSuccess = { onAuthSuccess() },
                        onFailure = { errorMessage = it.message ?: "Sign in failed. Please try again." }
                    )
                }
            }
        }
    }

    fun submitSignUp() {
        focusManager.clearFocus()
        clearFeedback()
        val cleanName = fullName.trim()
        val cleanUser = sanitizeUsername(username)
        val email = signUpEmail.trim()
        when {
            cleanName.isBlank() -> errorMessage = "Please enter your full name."
            cleanUser.length < 2 -> errorMessage = "Username must be at least 2 characters (letters, numbers, . or _)."
            !isValidEmail(email) -> errorMessage = "Please enter a valid email address."
            signUpPassword.length < 6 -> errorMessage = "Password must be at least 6 characters."
            signUpPassword != confirmPassword -> errorMessage = "Passwords do not match."
            else -> {
                isLoading = true
                onAccountCreationInProgress(true)
                scope.launch {
                    val result = signUpWithEmail(
                        context = context,
                        fullName = cleanName,
                        username = cleanUser,
                        email = email,
                        password = signUpPassword,
                        referralCode = referralCode
                    )
                    isLoading = false
                    result.fold(
                        onSuccess = {
                            onAccountCreationInProgress(false)
                            onAuthSuccess()
                        },
                        onFailure = {
                            onAccountCreationInProgress(false)
                            errorMessage = it.message ?: "Could not create account. Please try again."
                        }
                    )
                }
            }
        }
    }

    fun triggerPasswordReset(targetEmail: String, fromDialog: Boolean = false) {
        clearFeedback()
        resetDialogError = null
        val normalizedEmail = normalizeEmail(targetEmail)
        if (!isValidEmail(normalizedEmail)) {
            val msg = "Please enter a valid email address to reset your password."
            if (fromDialog) {
                resetDialogError = msg
            } else {
                errorMessage = msg
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            return
        }
        isSendingReset = true
        sendPasswordResetEmail(
            rawEmail = normalizedEmail,
            onSuccess = { sentTo ->
                showResetDialog = false
                resetDialogError = null
                val msg = "Password reset email sent to $sentTo. Please check your inbox and spam folder."
                successMessage = msg
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            },
            onError = { realError ->
                if (fromDialog) {
                    resetDialogError = realError
                } else {
                    errorMessage = realError
                }
                Toast.makeText(context, realError, Toast.LENGTH_LONG).show()
            },
            onComplete = {
                isSendingReset = false
            }
        )
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SoftLoveDeepPink,
        unfocusedBorderColor = SoftLoveBorder,
        focusedLabelColor = SoftLoveDeepPink,
        unfocusedLabelColor = SoftLoveSecondaryText,
        cursorColor = SoftLoveDeepPink,
        focusedLeadingIconColor = SoftLoveDeepPink,
        unfocusedLeadingIconColor = SoftLoveSecondaryText,
        focusedTextColor = SoftLoveDarkText,
        unfocusedTextColor = SoftLoveDarkText,
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color(0xFFFFFAFC)
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_romantic_couple),
            contentDescription = "Romantic moonlight couple illustration",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x33462638),
                            Color(0x66FFF1F5),
                            Color(0x44462638)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 430.dp),
                shape = RoundedCornerShape(28.dp),
                color = Color.White.copy(alpha = 0.94f),
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, SoftLoveBorder)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ForYouBrandLogo()
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (activeTab == AuthTab.SIGN_IN) "Welcome Back" else "Join FOR YOU",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = SoftLoveDarkText,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (activeTab == AuthTab.SIGN_IN) {
                            "Sign in to chat, share Shayari & play live games."
                        } else {
                            "Create your account and meet friends, Sanvi & Jordan."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLoveSecondaryText,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // Two-tab mode switcher: Sign In | Create Account
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SoftLoveLightPink.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, SoftLoveBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AuthModeTab(
                                label = "Sign In",
                                selected = activeTab == AuthTab.SIGN_IN,
                                enabled = !isLoading,
                                onClick = {
                                    activeTab = AuthTab.SIGN_IN
                                    clearFeedback()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_tab_sign_in")
                            )
                            AuthModeTab(
                                label = "Create Account",
                                selected = activeTab == AuthTab.CREATE_ACCOUNT,
                                enabled = !isLoading,
                                onClick = {
                                    activeTab = AuthTab.CREATE_ACCOUNT
                                    clearFeedback()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_tab_sign_up")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "auth_tab_transition"
                    ) { tab ->
                        if (tab == AuthTab.SIGN_IN) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = signInEmail,
                                    onValueChange = {
                                        signInEmail = it
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("Email") },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_email_input")
                                )

                                OutlinedTextField(
                                    value = signInPassword,
                                    onValueChange = {
                                        signInPassword = it
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("Password") },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { signInPasswordVisible = !signInPasswordVisible },
                                            modifier = Modifier.testTag("auth_toggle_password")
                                        ) {
                                            Icon(
                                                imageVector = if (signInPasswordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                contentDescription = if (signInPasswordVisible) "Hide password" else "Show password",
                                                tint = SoftLoveSecondaryText
                                            )
                                        }
                                    },
                                    visualTransformation = if (signInPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { submitSignIn() }),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_password_input")
                                )

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    TextButton(
                                        onClick = {
                                            val normalized = normalizeEmail(signInEmail)
                                            signInEmail = normalized
                                            if (isValidEmail(normalized)) {
                                                triggerPasswordReset(normalized, fromDialog = false)
                                            } else {
                                                resetEmail = normalized
                                                resetDialogError = null
                                                showResetDialog = true
                                            }
                                        },
                                        enabled = !isLoading && !isSendingReset,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .testTag("auth_forgot_password_button")
                                    ) {
                                        Text(
                                            text = if (isSendingReset) "Sending..." else "Forgot Password?",
                                            color = SoftLoveDeepPink,
                                            fontWeight = FontWeight.Medium,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }

                                AuthGradientSubmitButton(
                                    text = "Sign In",
                                    isLoading = isLoading,
                                    onClick = { submitSignIn() },
                                    modifier = Modifier.testTag("auth_sign_in_button")
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = fullName,
                                    onValueChange = {
                                        fullName = it
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("Full Name") },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Words,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_full_name_input")
                                )

                                OutlinedTextField(
                                    value = username,
                                    onValueChange = {
                                        username = it
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("Username") },
                                    supportingText = {
                                        Text(
                                            text = "Letters, numbers, dots or underscores",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SoftLoveSecondaryText
                                        )
                                    },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Ascii,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_username_input")
                                )

                                OutlinedTextField(
                                    value = referralCode,
                                    onValueChange = { referralCode = it.uppercase(Locale.ROOT).take(24) },
                                    label = { Text("Referral Code (optional)") },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Characters,
                                        keyboardType = KeyboardType.Ascii,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_referral_code_input")
                                )

                                OutlinedTextField(
                                    value = signUpEmail,
                                    onValueChange = {
                                        signUpEmail = it
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("Email") },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_signup_email_input")
                                )

                                OutlinedTextField(
                                    value = signUpPassword,
                                    onValueChange = {
                                        signUpPassword = it
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("Password (min 6 chars)") },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { signUpPasswordVisible = !signUpPasswordVisible },
                                            modifier = Modifier.testTag("auth_toggle_signup_password")
                                        ) {
                                            Icon(
                                                imageVector = if (signUpPasswordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                contentDescription = if (signUpPasswordVisible) "Hide password" else "Show password",
                                                tint = SoftLoveSecondaryText
                                            )
                                        }
                                    },
                                    visualTransformation = if (signUpPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Next
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_signup_password_input")
                                )

                                OutlinedTextField(
                                    value = confirmPassword,
                                    onValueChange = {
                                        confirmPassword = it
                                        if (errorMessage != null) errorMessage = null
                                    },
                                    label = { Text("Confirm Password") },
                                    singleLine = true,
                                    enabled = !isLoading,
                                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { confirmPasswordVisible = !confirmPasswordVisible },
                                            modifier = Modifier.testTag("auth_toggle_confirm_password")
                                        ) {
                                            Icon(
                                                imageVector = if (confirmPasswordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                contentDescription = if (confirmPasswordVisible) "Hide confirm password" else "Show confirm password",
                                                tint = SoftLoveSecondaryText
                                            )
                                        }
                                    },
                                    visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { submitSignUp() }),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_confirm_password_input")
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                AuthGradientSubmitButton(
                                    text = "Sign Up",
                                    isLoading = isLoading,
                                    onClick = { submitSignUp() },
                                    modifier = Modifier.testTag("auth_sign_up_button")
                                )
                            }
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFE5EC),
                            border = BorderStroke(1.dp, SoftLoveDeepPink.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                color = SoftLoveDeepPink,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    if (!successMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFE8F8F0),
                            border = BorderStroke(1.dp, Color(0xFF4CAF7D).copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF1B6B46),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = successMessage.orEmpty(),
                                    color = Color(0xFF1B6B46),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = SoftLoveDeepPink,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Secured by Firebase Authentication",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLoveSecondaryText
                        )
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isSendingReset) {
                    showResetDialog = false
                    resetDialogError = null
                }
            },
            containerColor = Color.White,
            title = { Text("Reset Password", color = SoftLoveDarkText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your email address and we'll send you a password reset link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLoveSecondaryText
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = {
                            resetEmail = it
                            if (resetDialogError != null) resetDialogError = null
                        },
                        label = { Text("Email") },
                        singleLine = true,
                        enabled = !isSendingReset,
                        isError = resetDialogError != null,
                        leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { triggerPasswordReset(resetEmail, fromDialog = true) }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_reset_email_input")
                    )
                    if (!resetDialogError.isNullOrBlank()) {
                        Text(
                            text = resetDialogError.orEmpty(),
                            color = SoftLoveDeepPink,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { triggerPasswordReset(resetEmail, fromDialog = true) },
                    enabled = !isSendingReset,
                    modifier = Modifier.testTag("auth_send_reset_button")
                ) {
                    Text(
                        text = if (isSendingReset) "Sending..." else "Send Link",
                        color = SoftLoveDeepPink,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        resetDialogError = null
                    },
                    enabled = !isSendingReset
                ) {
                    Text("Cancel", color = SoftLoveSecondaryText)
                }
            }
        )
    }
}

@Composable
private fun AuthModeTab(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) SoftLoveDeepPink else SoftLoveSecondaryText,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}

@Composable
private fun AuthGradientSubmitButton(
    text: String,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = !isLoading,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(SoftLoveGradient),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = text,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

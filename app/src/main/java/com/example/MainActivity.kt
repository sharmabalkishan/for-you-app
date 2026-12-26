package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import android.view.SoundEffectConstants
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import com.example.core.ForYouMessagingService
import com.example.core.VoiceGreetingManager
import com.example.core.configureAppCheck
import com.example.core.getAppCheckDebugSecret
import com.example.ui.ForYouAppRoot
import com.example.ui.theme.ForYouTheme
import com.google.firebase.appcheck.FirebaseAppCheck

data class LaunchDeepLink(
    val chatId: String = "",
    val otherUid: String = "",
    val postId: String = "",
    val acceptCallId: String = "",
    val nonce: Long = System.currentTimeMillis(),
    val storyId: String = "",
    val profileUid:String=""
)

class MainActivity : ComponentActivity() {
    companion object { private const val REQUEST_POST_NOTIFICATIONS = 4102 }
    private lateinit var voiceManager: VoiceGreetingManager
    private val deepLinkState = mutableStateOf<LaunchDeepLink?>(null)
    private val debugTokenState = mutableStateOf<String?>(null)
    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        if (auth.currentUser != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                ForYouMessagingService.syncFcmToken(applicationContext)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Initialize App Check strictly before any Firebase API calls or UI rendering.
        configureAppCheck(this)
        // Register the current installation's FCM token whenever a user is signed in.
        // This also covers existing installs where onNewToken() does not fire again.
        FirebaseAuth.getInstance().addAuthStateListener(authStateListener)
        if (BuildConfig.DEBUG) {
            // Trigger debug attestation so Firebase's generated debug secret is persisted.
            FirebaseAppCheck.getInstance().getToken(true).addOnCompleteListener {
                debugTokenState.value = getAppCheckDebugSecret(this)
            }
        }
        ForYouMessagingService.ensureChannels(this)
        requestChatNotificationPermissionIfNeeded()
        handleIncomingIntent(intent)
        voiceManager = VoiceGreetingManager(this)
        enableEdgeToEdge()
        setContent {
            val rootView = LocalView.current
            ForYouTheme {
                // Listen during the initial pointer pass without consuming events, so every
                // screen/control keeps its normal click, scroll, and gesture behaviour.
                Box(
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxSize()
                        .pointerInput(rootView) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { change ->
                                        if (change.pressed && !change.previousPressed) {
                                            rootView.playSoundEffect(SoundEffectConstants.CLICK)
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    ForYouAppRoot(
                        voiceManager = voiceManager,
                        deepLink = deepLinkState.value,
                        onConsumeDeepLink = { deepLinkState.value = null }
                    )
                    debugTokenState.value?.let { token ->
                        AlertDialog(
                            onDismissRequest = { debugTokenState.value = null },
                            title = { Text("Register this Firebase debug token") },
                            text = {
                                androidx.compose.foundation.layout.Column {
                                    Text("Copy this value and add it in Firebase App Check > Manage debug tokens.")
                                    SelectionContainer { Text(token) }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { debugTokenState.value = null }) {
                                    Text("Done")
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun requestChatNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_POST_NOTIFICATIONS
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        val recipient = intent.getStringExtra(ForYouMessagingService.EXTRA_NOTIFICATION_RECIPIENT)
        if (!recipient.isNullOrBlank() && FirebaseAuth.getInstance().currentUser?.uid != recipient) return
        val chatId = intent.getStringExtra(ForYouMessagingService.EXTRA_OPEN_CHAT_ID).orEmpty()
        val otherUid = intent.getStringExtra(ForYouMessagingService.EXTRA_OPEN_OTHER_UID).orEmpty()
        val acceptCallId = intent.getStringExtra(ForYouMessagingService.EXTRA_ACCEPT_CALL_ID).orEmpty()
        val postId = intent.data?.toString()?.let { com.example.core.PostLinks.parse(it) }.orEmpty()
        val storyId = intent.data?.let { uri ->
            when {
                uri.scheme == "foryou" && uri.host == "story" && uri.pathSegments.size == 1 -> uri.pathSegments[0]
                uri.scheme == "https" && uri.host == "for-you-f6027.web.app" && uri.pathSegments.size == 2 && uri.pathSegments[0] == "story" -> uri.pathSegments[1]
                else -> ""
            }.takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,128}")) }
        }.orEmpty()
        val profileUid=intent.data?.toString()?.let{com.example.core.ProfileLinks.parse(it)}.orEmpty()
        if (chatId.isNotBlank() || postId.isNotBlank() || acceptCallId.isNotBlank() || storyId.isNotBlank() || profileUid.isNotBlank()) {
            deepLinkState.value = LaunchDeepLink(
                chatId = chatId,
                otherUid = otherUid,
                postId = postId,
                acceptCallId = acceptCallId,
                storyId = storyId,
                profileUid=profileUid
            )
        }
    }

    override fun onDestroy() {
        FirebaseAuth.getInstance().removeAuthStateListener(authStateListener)
        super.onDestroy()
        if (::voiceManager.isInitialized) {
            voiceManager.shutdown()
        }
    }
}

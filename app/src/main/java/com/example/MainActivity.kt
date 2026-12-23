package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.example.core.ForYouMessagingService
import com.example.core.VoiceGreetingManager
import com.example.core.configureAppCheck
import com.example.ui.ForYouAppRoot
import com.example.ui.theme.ForYouTheme

data class LaunchDeepLink(
    val chatId: String = "",
    val otherUid: String = "",
    val nonce: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {
    private lateinit var voiceManager: VoiceGreetingManager
    private val deepLinkState = mutableStateOf<LaunchDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Initialize App Check strictly before any Firebase API calls or UI rendering.
        configureAppCheck(this, intent)
        ForYouMessagingService.ensureChannels(this)
        handleIncomingIntent(intent)
        voiceManager = VoiceGreetingManager(this)
        enableEdgeToEdge()
        setContent {
            ForYouTheme {
                ForYouAppRoot(
                    voiceManager = voiceManager,
                    deepLink = deepLinkState.value,
                    onConsumeDeepLink = { deepLinkState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        val chatId = intent.getStringExtra(ForYouMessagingService.EXTRA_OPEN_CHAT_ID).orEmpty()
        val otherUid = intent.getStringExtra(ForYouMessagingService.EXTRA_OPEN_OTHER_UID).orEmpty()
        if (chatId.isNotBlank()) {
            deepLinkState.value = LaunchDeepLink(chatId = chatId, otherUid = otherUid)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::voiceManager.isInitialized) {
            voiceManager.shutdown()
        }
    }
}

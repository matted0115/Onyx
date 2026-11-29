package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.ChatViewModel
import com.example.ui.OnyxApp
import com.example.ui.theme.OnyxTheme

class MainActivity : ComponentActivity() {

    private val chatViewModel: ChatViewModel by viewModels()
    private var launchThreadId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        launchThreadId = intent?.getStringExtra("open_thread_id")

        // Pure AMOLED dark edge-to-edge system bars for Android 15 / One UI 7.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            OnyxTheme {
                OnyxApp(
                    viewModel = chatViewModel,
                    initialThreadId = launchThreadId
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!intent.getStringExtra("FIREBASE_APPCHECK_DEBUG_TOKEN").isNullOrEmpty()) {
            configureAppCheck(this, intent)
        }
        val threadId = intent.getStringExtra("open_thread_id")
        if (!threadId.isNullOrBlank()) {
            launchThreadId = threadId
            chatViewModel.selectThread(threadId)
        }
    }

    override fun onStart() {
        super.onStart()
        chatViewModel.setAppForeground(true)
    }

    override fun onStop() {
        super.onStop()
        chatViewModel.setAppForeground(false)
    }
}

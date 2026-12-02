package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ai.GenerationCoordinator
import com.example.ui.ChatViewModel
import com.example.ui.OnyxApp
import com.example.ui.theme.OnyxTheme

class MainActivity : ComponentActivity() {

    private val chatViewModel: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            OnyxTheme {
                OnyxApp(viewModel = chatViewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        GenerationCoordinator.getInstance(applicationContext).setAppInForeground(true)
    }

    override fun onStop() {
        GenerationCoordinator.getInstance(applicationContext).setAppInForeground(false)
        super.onStop()
    }
}

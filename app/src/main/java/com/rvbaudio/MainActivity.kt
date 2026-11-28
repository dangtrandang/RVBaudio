package com.rvbaudio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.rvbaudio.app.navigation.RvbAudioRoot
import com.rvbaudio.app.theme.RvbAudioTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as RvbAudioApp).appContainer
        setContent {
            RvbAudioTheme {
                RvbAudioRoot(appContainer = appContainer)
            }
        }
    }
}

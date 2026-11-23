package com.example.mimoai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.mimoai.ui.VideoScreen
import com.example.mimoai.ui.theme.MimoAITheme

/**
 * Checkpoint 2 MimoAI: CameraX frontale integrata, con sola registrazione MP4.
 * Nessuna feature di Content, Device, Network o benchmark.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MimoAITheme {
                VideoScreen()
            }
        }
    }
}

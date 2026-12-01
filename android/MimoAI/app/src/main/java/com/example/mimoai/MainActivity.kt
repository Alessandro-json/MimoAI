package com.example.mimoai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.mimoai.ui.VideoScreen
import com.example.mimoai.ui.theme.MimoAITheme

/**
 * Checkpoint 5 MimoAI: flusso di gioco CameraX + Edge + Content Block.
 * Device/Network monitoring e benchmark non sono ancora presenti.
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

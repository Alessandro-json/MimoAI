package com.example.mimoai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.mimoai.ui.VideoScreen
import com.example.mimoai.ui.theme.MimoAITheme

/**
 * Prima versione MimoAI: registrazione di un video tramite
 * l'app Fotocamera di Android, senza monitoraggio o analisi.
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

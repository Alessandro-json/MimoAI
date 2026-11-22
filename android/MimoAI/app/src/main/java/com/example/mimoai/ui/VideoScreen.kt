package com.example.mimoai.ui


import android.net.Uri

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height

import androidx.compose.material3.Button
import androidx.compose.material3.Text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

import com.example.mimoai.util.VideoFileManager


@Composable
fun VideoScreen() {

    // Ci serve per accedere a funzionalità Android
    // come cacheDir, packageName, ecc.
    val context = LocalContext.current


    // Uri che abbiamo preparato
    // per il prossimo video.
    var pendingVideoUri by remember {
        mutableStateOf<Uri?>(null)
    }


    // Uri dell'ultimo video
    // registrato correttamente.
    var capturedVideoUri by remember {
        mutableStateOf<Uri?>(null)
    }


    val videoLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CaptureVideo()
        ) { success ->

            if (success) {

                capturedVideoUri =
                    pendingVideoUri
            }
        }


    Column(
        modifier = Modifier.fillMaxSize(),

        horizontalAlignment =
            Alignment.CenterHorizontally,

        verticalArrangement =
            Arrangement.Center
    ) {

        Text(
            text = "MimoAI"
        )


        Spacer(
            modifier = Modifier.height(24.dp)
        )


        Button(
            onClick = {

                // 1. Creiamo un posto
                // dove salvare il video.
                val uri =
                    VideoFileManager.createVideoUri(
                        context
                    )


                // 2. Lo ricordiamo
                pendingVideoUri = uri


                // 3. Apriamo la fotocamera
                // dicendole:
                //
                // "salva il video qui"
                videoLauncher.launch(uri)
            }
        ) {

            Text(
                text = "Registra video"
            )
        }


        Spacer(
            modifier = Modifier.height(24.dp)
        )


        if (capturedVideoUri != null) {

            Text(
                text = "Video registrato ✅"
            )

            Text(
                text = capturedVideoUri.toString()
            )
        }
    }
}
package com.example.mimoai.ui


import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size

import androidx.compose.material3.Button
import androidx.compose.material3.Text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp


@Composable
fun CameraScreen() {

    // La foto attualmente scattata.
    // All'inizio non esiste, quindi è null.
    var capturedImage by remember {
        mutableStateOf<Bitmap?>(null)
    }


    // Launcher che apre l'app Fotocamera.
    // Quando l'utente scatta una foto,
    // Android ci restituisce una Bitmap.
    val cameraLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicturePreview()
        ) { bitmap ->

            // Se è stata scattata una foto,
            // la salviamo nello state.
            capturedImage = bitmap
        }


    Column(
        modifier = Modifier.fillMaxSize(),

        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        Text(
            text = "MimoAI"
        )

        Spacer(
            modifier = Modifier.height(24.dp)
        )


        Button(
            onClick = {

                // Apre la fotocamera
                cameraLauncher.launch(null)
            }
        ) {

            Text(
                text = "Scatta una foto"
            )
        }


        Spacer(
            modifier = Modifier.height(24.dp)
        )


        // Mostriamo l'immagine solamente
        // se l'utente ne ha scattata una.
        capturedImage?.let { bitmap ->

            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Foto scattata",

                modifier = Modifier.size(300.dp),

                contentScale = ContentScale.Crop
            )
        }
    }
}
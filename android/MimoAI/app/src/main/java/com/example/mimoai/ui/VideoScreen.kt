package com.example.mimoai.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.mimoai.camera.CameraXController
import com.example.mimoai.content.ContentReport
import com.example.mimoai.network.EdgeApiClient
import com.example.mimoai.util.VideoFileManager
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Checkpoint 4: CameraX + Edge MP4 + Content Block originale. */
@Composable
fun VideoScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) {
        context.getSharedPreferences("mimoai_edge", android.content.Context.MODE_PRIVATE)
    }
    var edgeUrl by remember {
        mutableStateOf(preferences.getString("base_url", "https://flap-underpay-factual.ngrok-free.dev") ?: "https://flap-underpay-factual.ngrok-free.dev")
    }
    var targetAction by remember {
        mutableStateOf(preferences.getString("target", "playing guitar") ?: "playing guitar")
    }
    var edgeBusy by remember { mutableStateOf(false) }
    var edgeResult by remember { mutableStateOf("") }
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraReady by remember { mutableStateOf(false) }
    var controller by remember { mutableStateOf<CameraXController?>(null) }
    var recording by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var savedFile by remember { mutableStateOf<File?>(null) }
    var contentReport by remember { mutableStateOf<ContentReport?>(null) }
    var status by remember { mutableStateOf("Inizializzazione fotocamera...") }

    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (!granted) status = "Autorizza l'uso della fotocamera per registrare"
    }

    LaunchedEffect(Unit) {
        if (!permissionGranted) requestPermission.launch(Manifest.permission.CAMERA)
    }

    DisposableEffect(permissionGranted, lifecycleOwner, previewView) {
        val camera = if (permissionGranted) {
            cameraReady = false
            status = "Apertura fotocamera frontale..."
            CameraXController(context, lifecycleOwner, previewView).also { instance ->
                controller = instance
                instance.startCamera(
                    onReady = {
                        cameraReady = true
                        status = "Fotocamera frontale pronta"
                    },
                    onError = { message ->
                        cameraReady = false
                        status = message
                    }
                )
            }
        } else {
            cameraReady = false
            null
        }

        onDispose {
            camera?.close()
            if (controller === camera) controller = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "MimoAI", style = MaterialTheme.typography.headlineMedium)
        Text(text = "Camera frontale", style = MaterialTheme.typography.bodyMedium)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (permissionGranted) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text("Permesso fotocamera richiesto", color = Color.White)
            }

            if (recording) {
                Text(
                    text = "● REC",
                    color = Color.Red,
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                )
            }
        }

        Text(text = status, style = MaterialTheme.typography.bodySmall)

        if (!permissionGranted) {
            Button(onClick = {
                requestPermission.launch(Manifest.permission.CAMERA)
            }) { Text("Concedi permesso") }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    enabled = cameraReady && !recording && !busy && !edgeBusy,
                    onClick = {
                        val camera = controller ?: return@Button
                        try {
                            val newFile = VideoFileManager.createVideoFile(context)
                            savedFile = null
                            contentReport = null
                            edgeResult = ""
                            busy = true
                            status = "Avvio registrazione..."
                            camera.startRecording(
                                file = newFile,
                                onStarted = {
                                    recording = true
                                    busy = false
                                    status = "Registrazione in corso"
                                },
                                onSaved = { file ->
                                    recording = false
                                    busy = false
                                    savedFile = file
                                    status = "Video registrato correttamente"
                                },
                                onError = { message ->
                                    recording = false
                                    busy = false
                                    status = message
                                },
                                onContentReport = { report ->
                                    contentReport = report
                                }
                            )
                        } catch (e: Exception) {
                            recording = false
                            busy = false
                            status = "Errore: ${e.message ?: "salvataggio video"}"
                        }
                    }
                ) { Text("Registra") }

                Button(
                    enabled = recording && !busy,
                    onClick = {
                        busy = true
                        status = "Salvataggio MP4..."
                        controller?.stopRecording()
                    }
                ) { Text("Termina") }
            }
        }

        savedFile?.let { file ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Salvato: ${file.name} (${String.format(Locale.US, "%.1f", file.length() / 1024.0 / 1024.0)} MB)",
                style = MaterialTheme.typography.bodySmall
            )
        }

        contentReport?.let { report ->
            Text(text = "Content Block", style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Frame analizzati: ${report.frameCount} | " +
                    "Tempo medio: ${String.format(Locale.US, "%.2f", report.meanTotalMs)} ms | " +
                    "P95: ${String.format(Locale.US, "%.2f", report.p95TotalMs)} ms",
                style = MaterialTheme.typography.bodySmall
            )
            Text(text = "CSV: ${report.csv.absolutePath}", style = MaterialTheme.typography.bodySmall)
            Text(text = "Summary: ${report.summary.absolutePath}", style = MaterialTheme.typography.bodySmall)
        }

        Text(text = "Connessione Edge", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = edgeUrl,
            onValueChange = { value ->
                edgeUrl = value
                preferences.edit().putString("base_url", value).apply()
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !edgeBusy,
            label = { Text("URL base Edge (HTTPS)") },
            placeholder = { Text("https://nome-tunnel.ngrok-free.app") },
            singleLine = true
        )
        OutlinedTextField(
            value = targetAction,
            onValueChange = { value ->
                targetAction = value
                preferences.edit().putString("target", value).apply()
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !edgeBusy,
            label = { Text("Azione target") },
            singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                enabled = !edgeBusy && !recording && edgeUrl.isNotBlank(),
                onClick = {
                    edgeBusy = true
                    edgeResult = "Verifica connessione..."
                    scope.launch {
                        try {
                            edgeResult = "Edge raggiungibile: ${EdgeApiClient.checkHealth(edgeUrl)}"
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            edgeResult = "Errore connessione: ${e.message ?: "server non raggiungibile"}"
                        } finally {
                            edgeBusy = false
                        }
                    }
                }
            ) { Text("Test Edge") }

            Button(
                enabled = !edgeBusy && !recording && !busy &&
                    savedFile != null && edgeUrl.isNotBlank() && targetAction.isNotBlank(),
                onClick = {
                    val videoFile = savedFile ?: return@Button
                    edgeBusy = true
                    edgeResult = "Invio MP4 all'Edge..."
                    scope.launch {
                        try {
                            val result = EdgeApiClient.uploadVideo(
                                baseUrl = edgeUrl,
                                videoFile = videoFile,
                                target = targetAction
                            )
                            edgeResult = "Risposta Edge: ${result.take(2500)}"
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            edgeResult = "Errore invio: ${e.message ?: "richiesta fallita"}"
                        } finally {
                            edgeBusy = false
                        }
                    }
                }
            ) { Text("Invia all'Edge") }
        }
        if (edgeResult.isNotBlank()) {
            Text(text = edgeResult, style = MaterialTheme.typography.bodySmall)
        }
    }
}

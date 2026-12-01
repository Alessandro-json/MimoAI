package com.example.mimoai.ui

import android.Manifest
import android.content.Context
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEFAULT_EDGE_URL = "https://flap-underpay-factual.ngrok-free.dev"
private const val FALLBACK_TARGET = "playing guitar"
private const val RECORDING_SECONDS = 15

/**
 * Checkpoint 5: flusso di gioco MimoAI della versione avanzata.
 * Nuova azione da Edge -> countdown 3,2,1 -> CameraX 15 s -> MP4 -> Edge.
 * Il Content Block del checkpoint 4 continua a funzionare invariato.
 */
@Composable
fun VideoScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) {
        context.getSharedPreferences("mimoai_edge", Context.MODE_PRIVATE)
    }
    var edgeUrl by remember {
        mutableStateOf(preferences.getString("base_url", DEFAULT_EDGE_URL) ?: DEFAULT_EDGE_URL)
    }

    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    var cameraPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraController by remember { mutableStateOf<CameraXController?>(null) }

    var currentTarget by remember { mutableStateOf<String?>(FALLBACK_TARGET) }
    var isTargetFallback by remember { mutableStateOf(true) }
    var isLoadingTarget by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    var isStartingRecording by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var isStopping by remember { mutableStateOf(false) }
    var recordingSecondsRemaining by remember { mutableStateOf<Int?>(null) }
    var isUploading by remember { mutableStateOf(false) }
    var savedFile by remember { mutableStateOf<File?>(null) }
    var contentReport by remember { mutableStateOf<ContentReport?>(null) }
    var serverResponse by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Inizializzazione fotocamera...") }

    // Il timer viene cancellato alla chiusura o quando CameraX finalizza il file.
    val recordingTimer = remember { mutableStateOf<Job?>(null) }
    val countdownTimer = remember { mutableStateOf<Job?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        cameraPermissionGranted = granted
        if (!granted) errorMessage = "È necessario autorizzare la fotocamera"
    }

    fun loadNewTarget() {
        if (isLoadingTarget || countdown != null || isStartingRecording ||
            isRecording || isStopping || isUploading
        ) return

        isLoadingTarget = true
        errorMessage = null
        serverResponse = null
        val requestedUrl = edgeUrl.trim()
        scope.launch {
            try {
                currentTarget = EdgeApiClient.getRandomTarget(requestedUrl)
                isTargetFallback = false
                status = "Nuova azione disponibile"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Come nella versione avanzata in test offline, consentiamo
                // comunque di provare il gioco quando ngrok non è attivo.
                if (currentTarget == null) {
                    currentTarget = FALLBACK_TARGET
                    isTargetFallback = true
                }
                errorMessage = "Target Edge non disponibile: ${e.message ?: "connessione fallita"}. " +
                    "Puoi usare il target visualizzato per una prova locale."
            } finally {
                isLoadingTarget = false
            }
        }
    }

    fun uploadVideo(videoFile: File, target: String) {
        isUploading = true
        serverResponse = null
        val urlForAttempt = edgeUrl.trim()
        scope.launch {
            try {
                serverResponse = EdgeApiClient.uploadVideo(
                    baseUrl = urlForAttempt,
                    videoFile = videoFile,
                    target = target
                )
                status = "Risultato Edge ricevuto"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = "Video salvato, ma invio Edge fallito: ${e.message ?: "errore di rete"}"
                status = "Video salvato sul dispositivo"
            } finally {
                isUploading = false
            }
        }
    }

    fun startAttempt() {
        val targetForAttempt = currentTarget ?: return
        val controller = cameraController ?: return
        if (!cameraPermissionGranted || !cameraReady || isLoadingTarget ||
            countdown != null || isStartingRecording || isRecording || isStopping || isUploading
        ) return

        savedFile = null
        contentReport = null
        serverResponse = null
        errorMessage = null
        status = "Preparati a mimare l'azione!"

        countdownTimer.value?.cancel()
        countdownTimer.value = scope.launch {
            try {
                for (value in 3 downTo 1) {
                    countdown = value
                    delay(1_000L)
                }
                countdown = null
                if (!cameraPermissionGranted || !cameraReady) {
                    errorMessage = "Fotocamera non disponibile"
                    return@launch
                }

                val output = try {
                    VideoFileManager.createVideoFile(context)
                } catch (e: Exception) {
                    errorMessage = "Impossibile creare MP4: ${e.message ?: "errore"}"
                    return@launch
                }

                isStartingRecording = true
                status = "Avvio registrazione..."
                controller.startRecording(
                    file = output,
                    onStarted = {
                        isStartingRecording = false
                        isRecording = true
                        isStopping = false
                        recordingSecondsRemaining = RECORDING_SECONDS
                        status = "Registrazione in corso"

                        recordingTimer.value?.cancel()
                        recordingTimer.value = scope.launch {
                            for (remaining in RECORDING_SECONDS downTo 1) {
                                recordingSecondsRemaining = remaining
                                delay(1_000L)
                            }
                            recordingSecondsRemaining = 0
                            isStopping = true
                            status = "Salvataggio MP4..."
                            controller.stopRecording()
                        }
                    },
                    onSaved = { file ->
                        recordingTimer.value?.cancel()
                        recordingTimer.value = null
                        isRecording = false
                        isStartingRecording = false
                        isStopping = false
                        recordingSecondsRemaining = null
                        savedFile = file
                        status = "MP4 registrato: ${file.name}"
                        uploadVideo(file, targetForAttempt)
                    },
                    onError = { message ->
                        recordingTimer.value?.cancel()
                        recordingTimer.value = null
                        isRecording = false
                        isStartingRecording = false
                        isStopping = false
                        recordingSecondsRemaining = null
                        errorMessage = message
                        status = "Errore durante la registrazione"
                    },
                    onContentReport = { report ->
                        contentReport = report
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                countdown = null
                isStartingRecording = false
                recordingSecondsRemaining = null
                errorMessage = "Impossibile avviare: ${e.message ?: "errore"}"
            } finally {
                countdown = null
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!cameraPermissionGranted) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
        loadNewTarget()
    }

    DisposableEffect(cameraPermissionGranted, lifecycleOwner, previewView) {
        val controller = if (cameraPermissionGranted) {
            cameraReady = false
            CameraXController(context, lifecycleOwner, previewView).also { cam ->
                cameraController = cam
                cam.startCamera(
                    onReady = {
                        cameraReady = true
                        status = "Fotocamera frontale pronta"
                    },
                    onError = { message ->
                        cameraReady = false
                        errorMessage = message
                    }
                )
            }
        } else {
            cameraReady = false
            null
        }
        onDispose {
            countdownTimer.value?.cancel()
            recordingTimer.value?.cancel()
            controller?.close()
            if (cameraController === controller) cameraController = null
            cameraReady = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("MimoAI", style = MaterialTheme.typography.headlineMedium)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("MIMA:", style = MaterialTheme.typography.titleMedium)
                if (isLoadingTarget) CircularProgressIndicator()
                Text(
                    text = currentTarget?.replace("_", " ")?.uppercase(Locale.ROOT)
                        ?: "NESSUNA AZIONE DISPONIBILE",
                    fontSize = 24.sp,
                    textAlign = TextAlign.Center
                )
                if (isTargetFallback) {
                    Text("Target di prova (Edge non ancora collegato)",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)
                .aspectRatio(9f / 16f).background(Color.Black, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (cameraPermissionGranted) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            } else {
                Text("Concedi il permesso fotocamera", color = Color.White)
            }
            countdown?.let { value ->
                Text(
                    value.toString(), fontSize = 80.sp, color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            if (isRecording || isStopping) {
                Text(
                    "● REC  ${recordingSecondsRemaining ?: 0}s",
                    color = Color.Red, fontSize = 22.sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(16.dp)
                )
            }
        }

        Text(status, style = MaterialTheme.typography.bodySmall)
        if (!cameraPermissionGranted) {
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                Text("Concedi permesso")
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    enabled = cameraReady && currentTarget != null && !isLoadingTarget &&
                        countdown == null && !isStartingRecording && !isRecording &&
                        !isStopping && !isUploading,
                    onClick = { startAttempt() }
                ) { Text("Registra") }
                Button(
                    enabled = countdown == null && !isStartingRecording && !isRecording &&
                        !isStopping && !isUploading && !isLoadingTarget,
                    onClick = { loadNewTarget() }
                ) { Text("Nuova azione") }
            }
        }

        savedFile?.let { file ->
            Text(
                "Video salvato: ${file.name} (%.1f MB)".format(
                    Locale.US, file.length() / 1024.0 / 1024.0
                ),
                style = MaterialTheme.typography.bodySmall
            )
        }

        contentReport?.let { report ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("CONTENT BLOCK", style = MaterialTheme.typography.titleMedium)
                    Text("Frame analizzati: ${report.frameCount}")
                    Text("Tempo medio/frame: %.2f ms".format(Locale.US, report.meanTotalMs))
                    Text("P95/frame: %.2f ms".format(Locale.US, report.p95TotalMs))
                    Text("CSV: ${report.csv.absolutePath}")
                    Text("Summary: ${report.summary.absolutePath}")
                }
            }
        }

        if (isUploading) {
            CircularProgressIndicator()
            Text("Invio all'Edge e inferenza in corso...")
        }
        serverResponse?.let { response ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("RISULTATO EDGE", style = MaterialTheme.typography.titleMedium)
                    Text(response)
                }
            }
        }
        errorMessage?.let { error ->
            Text("Errore: $error", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
        }

        // Il vecchio endpoint Edge è un tunnel ngrok e può non essere più attivo.
        // Manteniamo il campo modificabile ereditato dal Checkpoint 4.
        OutlinedTextField(
            value = edgeUrl,
            onValueChange = { value ->
                edgeUrl = value
                preferences.edit().putString("base_url", value).apply()
            },
            label = { Text("URL base Edge (HTTPS)") },
            singleLine = true,
            enabled = countdown == null && !isStartingRecording && !isRecording &&
                !isStopping && !isUploading && !isLoadingTarget,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

package com.example.mimoai.camera

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File

/**
 * Checkpoint 2: sola CameraX frontale (preview + registrazione MP4).
 * Nessun ImageAnalysis, Content Block, profiler o networking.
 *
 * Tutte le operazioni vengono invocate dal main thread Android.
 */
class CameraXController(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val previewView: PreviewView
) {
    private var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var closed = false

    fun startCamera(onReady: () -> Unit, onError: (String) -> Unit) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (closed) return@addListener

            try {
                val cameraProvider = providerFuture.get()
                if (!cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    onError("Fotocamera frontale non disponibile sul dispositivo")
                    return@addListener
                }

                val newPreview = Preview.Builder().build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }

                // HD preferita, SD/FHD disponibili come fallback.
                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.fromOrderedList(
                            listOf(Quality.HD, Quality.SD, Quality.FHD),
                            FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
                        )
                    )
                    .build()
                val newVideoCapture = VideoCapture.withOutput(recorder)

                // Non serve un ImageAnalysis: la camera è usata soltanto per registrare.
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    newPreview,
                    newVideoCapture
                )

                provider = cameraProvider
                preview = newPreview
                videoCapture = newVideoCapture
                onReady()
            } catch (e: Exception) {
                Log.e("MimoAI.CameraX", "Impossibile avviare CameraX", e)
                onError("Errore fotocamera: ${e.message ?: e.javaClass.simpleName}")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun startRecording(
        file: File,
        onStarted: () -> Unit,
        onSaved: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        if (closed) {
            onError("La fotocamera è stata chiusa")
            return
        }
        if (activeRecording != null) {
            onError("Una registrazione è già in corso")
            return
        }
        val capture = videoCapture
        if (capture == null) {
            onError("Fotocamera non ancora pronta")
            return
        }

        try {
            val output = FileOutputOptions.Builder(file).build()
            // Registriamo senza audio: nessun permesso RECORD_AUDIO richiesto.
            activeRecording = capture.output
                .prepareRecording(context, output)
                .start(ContextCompat.getMainExecutor(context)) { event ->
                    when (event) {
                        is VideoRecordEvent.Start -> {
                            if (!closed) onStarted()
                        }
                        is VideoRecordEvent.Finalize -> {
                            activeRecording = null
                            if (closed) return@start

                            if (event.hasError()) {
                                file.delete()
                                onError("Errore nella registrazione: ${event.error}")
                            } else if (!file.exists() || file.length() == 0L) {
                                file.delete()
                                onError("Il video registrato è vuoto")
                            } else {
                                onSaved(file)
                            }
                        }
                    }
                }
        } catch (e: Exception) {
            activeRecording = null
            file.delete()
            Log.e("MimoAI.CameraX", "Impossibile registrare", e)
            onError("Errore durante l'avvio: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun stopRecording() {
        // Il file è pronto soltanto al successivo VideoRecordEvent.Finalize.
        activeRecording?.stop()
    }

    fun close() {
        if (closed) return
        closed = true
        activeRecording?.close()
        activeRecording = null
        try {
            val attached = listOfNotNull(preview, videoCapture)
            if (attached.isNotEmpty()) provider?.unbind(*attached.toTypedArray())
        } catch (e: Exception) {
            Log.w("MimoAI.CameraX", "Errore in rilascio CameraX", e)
        }
        videoCapture = null
        preview = null
        provider = null
    }
}

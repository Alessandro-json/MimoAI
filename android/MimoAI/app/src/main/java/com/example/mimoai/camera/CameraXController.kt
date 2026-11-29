package com.example.mimoai.camera

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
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
import com.example.mimoai.content.ContentAnalyzer
import com.example.mimoai.content.ContentReport
import org.opencv.android.OpenCVLoader
import java.io.File
import java.util.concurrent.Executors

/**
 * Checkpoint 4: CameraX frontale + registrazione MP4 + Content Block originale.
 * Nessun Device/Network Monitor, benchmark, FrameSelectionPolicy o Cloud JPEG.
 * L'analisi dei frame avviene a circa 5 FPS mentre si registra.
 */
class CameraXController(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val previewView: PreviewView
) {
    private var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var activeRecording: Recording? = null
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private val contentAnalyzer = ContentAnalyzer(context)
    private var closed = false

    fun startCamera(onReady: () -> Unit, onError: (String) -> Unit) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (closed) return@addListener
            try {
                check(OpenCVLoader.initLocal()) {
                    "OpenCV non disponibile sul dispositivo"
                }
                val cameraProvider = providerFuture.get()
                if (!cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    onError("Fotocamera frontale non disponibile")
                    return@addListener
                }

                val newPreview = Preview.Builder().build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }
                val newAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                newAnalysis.setAnalyzer(analysisExecutor, contentAnalyzer)

                // L'unico cambiamento CameraX rispetto al checkpoint precedente:
                // il binding include ImageAnalysis oltre a Preview e VideoCapture.
                // Proviamo HD e, se il telefono non supporta i 3 use case, SD.
                var selected: VideoCapture<Recorder>? = null
                var lastError: Exception? = null
                for (quality in listOf(Quality.HD, Quality.SD)) {
                    val capture = VideoCapture.withOutput(
                        Recorder.Builder()
                            .setQualitySelector(QualitySelector.from(quality))
                            .build()
                    )
                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_FRONT_CAMERA,
                            newPreview,
                            capture,
                            newAnalysis
                        )
                        selected = capture
                        break
                    } catch (e: Exception) {
                        lastError = e
                        Log.w("MimoAI.CameraX", "Video+Analysis non supportati a $quality", e)
                    }
                }

                if (selected == null) {
                    newAnalysis.clearAnalyzer()
                    throw IllegalStateException(
                        "Preview + VideoCapture + ImageAnalysis non supportati",
                        lastError
                    )
                }
                provider = cameraProvider
                preview = newPreview
                videoCapture = selected
                imageAnalysis = newAnalysis
                onReady()
            } catch (e: Exception) {
                Log.e("MimoAI.CameraX", "Errore avvio fotocamera e analyzer", e)
                onError("Errore fotocamera: ${e.message ?: e.javaClass.simpleName}")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun startRecording(
        file: File,
        onStarted: () -> Unit,
        onSaved: (File) -> Unit,
        onError: (String) -> Unit,
        onContentReport: (ContentReport?) -> Unit = {}
    ) {
        if (closed || activeRecording != null) {
            onError("Fotocamera chiusa o registrazione già in corso")
            return
        }
        val capture = videoCapture
        if (capture == null) {
            onError("Fotocamera non ancora pronta")
            return
        }
        try {
            val output = FileOutputOptions.Builder(file).build()
            activeRecording = capture.output
                .prepareRecording(context, output) // Audio disabilitato
                .start(ContextCompat.getMainExecutor(context)) { event ->
                    when (event) {
                        is VideoRecordEvent.Start -> {
                            if (closed) return@start
                            // Tutti gli accessi a ContentAnalyzer avvengono sullo stesso executor.
                            analysisExecutor.execute { contentAnalyzer.beginSession() }
                            onStarted()
                        }
                        is VideoRecordEvent.Finalize -> {
                            activeRecording = null
                            if (closed) return@start

                            // Il report è creato solo al termine della registrazione.
                            // Viene accodato DOPO gli eventuali frame ancora in analisi.
                            analysisExecutor.execute {
                                val report = try {
                                    contentAnalyzer.endSession()
                                } catch (e: Exception) {
                                    Log.e("MimoAI.Content", "Impossibile creare il report", e)
                                    null
                                }
                                ContextCompat.getMainExecutor(context).execute {
                                    if (!closed) onContentReport(report)
                                }
                            }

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
            Log.e("MimoAI.CameraX", "Errore registrazione", e)
            onError("Errore durante l'avvio: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun stopRecording() {
        // Il file è pronto solo al VideoRecordEvent.Finalize.
        activeRecording?.stop()
    }

    fun close() {
        if (closed) return
        closed = true
        activeRecording?.close()
        activeRecording = null
        imageAnalysis?.clearAnalyzer()
        // Una sola coda per concludere/discartare sessione senza race sull'estrattore.
        analysisExecutor.execute { contentAnalyzer.discardSession() }
        analysisExecutor.shutdown()
        try {
            val attached = listOfNotNull(preview, videoCapture, imageAnalysis)
            if (attached.isNotEmpty()) provider?.unbind(*attached.toTypedArray())
        } catch (e: Exception) {
            Log.w("MimoAI.CameraX", "Errore rilascio CameraX", e)
        }
        imageAnalysis = null
        videoCapture = null
        preview = null
        provider = null
    }
}

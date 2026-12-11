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

import androidx.camera.core.ImageAnalysis
import java.util.concurrent.Executors
import org.opencv.android.OpenCVLoader

import com.example.mimoai.content.ContentAnalyzer
import com.example.mimoai.content.ContentReport

import androidx.camera.view.PreviewView

import androidx.core.content.ContextCompat

import androidx.lifecycle.LifecycleOwner

import java.io.File


class CameraXController(

    private val context: Context,

    private val lifecycleOwner: LifecycleOwner,

    private val previewView: PreviewView

) {


    /*
     * Questo sarà il componente CameraX
     * responsabile della registrazione video.
     */
    private var videoCapture:
            VideoCapture<Recorder>? = null


    /*
     * Riferimento alla registrazione
     * attualmente attiva.
     *
     * null = non stiamo registrando.
     */
    private var activeRecording:
            Recording? = null

    // Thread dedicato all'analisi dei frame
    private val analysisExecutor =
        Executors.newSingleThreadExecutor()

    // Il nostro Content Block
    private val contentAnalyzer =
        ContentAnalyzer(context)

    private var imageAnalysis: ImageAnalysis? = null

    fun startCamera(

        onReady: () -> Unit,

        onError: (String) -> Unit

    ) {


        /*
         * ProcessCameraProvider è l'oggetto
         * che ci permette di ottenere e
         * configurare le fotocamere.
         */

        val cameraProviderFuture =
            ProcessCameraProvider.getInstance(
                context
            )


        cameraProviderFuture.addListener(

            {

                try {
                    check(OpenCVLoader.initLocal()) {
                        "Errore durante l'inizializzazione di OpenCV"
                    }

                    val cameraProvider =
                        cameraProviderFuture.get()


                    /*
                     * PREVIEW
                     *
                     * Questo è il flusso video
                     * che vediamo sullo schermo.
                     */

                    val preview =
                        Preview.Builder()
                            .build()


                    preview.surfaceProvider =
                        previewView.surfaceProvider



                    /*
                     * QUALITÀ VIDEO
                     *
                     * Proviamo prima Full HD.
                     *
                     * Se il dispositivo non la
                     * supporta, CameraX può
                     * scendere ad HD o SD.
                     */

                    val qualitySelector =
                        QualitySelector.fromOrderedList(

                            listOf(
                                Quality.FHD,
                                Quality.HD,
                                Quality.SD
                            ),

                            FallbackStrategy
                                .higherQualityOrLowerThan(
                                    Quality.FHD
                                )
                        )



                    /*
                     * RECORDER
                     *
                     * È il componente che
                     * codifica effettivamente
                     * il video.
                     */

                    val recorder =
                        Recorder.Builder()

                            .setQualitySelector(
                                qualitySelector
                            )

                            .build()



                    /*
                     * VideoCapture rappresenta
                     * il "caso d'uso" CameraX
                     * della registrazione video.
                     */

                    val newVideoCapture =
                        VideoCapture.withOutput(
                            recorder
                        )

                    val newImageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(
                            ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                        )
                        .setOutputImageFormat(
                            ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888
                        )
                        .build()

                    newImageAnalysis.setAnalyzer(
                        analysisExecutor,
                        contentAnalyzer
                    )



                    /*
                     * Eliminiamo eventuali
                     * binding precedenti.
                     */

                    cameraProvider.unbindAll()



                    /*
                     * IMPORTANTISSIMO:
                     *
                     * scegliamo esplicitamente
                     * la CAMERA FRONTALE.
                     */

                    val cameraSelector =
                        CameraSelector
                            .DEFAULT_FRONT_CAMERA



                    /*
                     * Leghiamo:
                     *
                     * - camera frontale
                     * - preview
                     * - registrazione video
                     *
                     * al lifecycle della schermata.
                     */


                    val videoCandidates = listOf(
                        "FHD" to newVideoCapture,

                        "HD" to VideoCapture.withOutput(
                            Recorder.Builder()
                                .setQualitySelector(
                                    QualitySelector.from(Quality.HD)
                                )
                                .build()
                        ),

                        "SD" to VideoCapture.withOutput(
                            Recorder.Builder()
                                .setQualitySelector(
                                    QualitySelector.from(Quality.SD)
                                )
                                .build()
                        )
                    )

                    var selected: VideoCapture<Recorder>? = null
                    var bindingException: Exception? = null

                    for ((qualityName, candidate) in videoCandidates) {
                        try {
                            cameraProvider.unbindAll()

                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                cameraSelector,
                                preview,
                                candidate,
                                newImageAnalysis
                            )

                            selected = candidate

                            Log.i(
                                "MimoAI",
                                "CameraX: $qualityName + ImageAnalysis attivi"
                            )

                            break

                        } catch (e: Exception) {
                            bindingException = e

                            Log.w(
                                "MimoAI",
                                "Qualità $qualityName non supportata",
                                e
                            )
                        }
                    }

                    videoCapture = selected
                        ?: throw IllegalStateException(
                            "Preview + VideoCapture + ImageAnalysis non supportati",
                            bindingException
                        )

                    imageAnalysis = newImageAnalysis




                    /*
                     * Conserviamo VideoCapture
                     * perché ci servirà quando
                     * premiamo Registra.
                     */

                    videoCapture =
                        newVideoCapture


                    Log.d(
                        "MimoAI",
                        "CameraX front camera ready"
                    )


                    onReady()


                } catch (
                    exception: Exception
                ) {

                    Log.e(
                        "MimoAI",
                        "CameraX initialization failed",
                        exception
                    )


                    onError(
                        exception.message
                            ?: "Camera initialization error"
                    )
                }
            },

            /*
             * L'operazione di binding della
             * fotocamera deve avvenire sul
             * main thread Android.
             */

            ContextCompat.getMainExecutor(
                context
            )
        )
    }



    fun startRecording(

        file: File,

        onStarted: () -> Unit,

        onCompleted: (File) -> Unit,

        onError: (String) -> Unit,

        onContentReport: (ContentReport?) -> Unit = {}

    ) {


        /*
         * Non vogliamo iniziare due
         * registrazioni contemporaneamente.
         */

        if (activeRecording != null) {

            onError(
                "A recording is already active"
            )

            return
        }



        /*
         * Verifichiamo che CameraX
         * sia stato inizializzato.
         */

        val capture =
            videoCapture


        if (capture == null) {

            onError(
                "Camera is not ready yet"
            )

            return
        }



        /*
         * Diciamo a CameraX:
         *
         * salva il video in questo File.
         */

        val outputOptions =
            FileOutputOptions
                .Builder(file)
                .build()



        /*
         * prepareRecording prepara la
         * futura registrazione.
         *
         * Ancora NON sta registrando.
         */

        val pendingRecording =
            capture.output
                .prepareRecording(
                    context,
                    outputOptions
                )



        /*
         * start() avvia davvero
         * la registrazione.
         */

        activeRecording =
            pendingRecording.start(

                ContextCompat.getMainExecutor(
                    context
                )

            ) { event ->


                when (event) {


                    /*
                     * CameraX ci comunica che
                     * la registrazione è partita.
                     */

                    is VideoRecordEvent.Start -> {

                        Log.d(
                            "MimoAI",
                            "CameraX recording started"
                        )

                        analysisExecutor.execute {
                            contentAnalyzer.beginSession()
                        }

                        onStarted()
                    }



                    /*
                     * Finalize arriva quando
                     * la registrazione è terminata.
                     */

                    is VideoRecordEvent.Finalize -> {


                        analysisExecutor.execute {

                            val report = try {
                                contentAnalyzer.endSession()
                            } catch (e: Exception) {
                                Log.e(
                                    "MimoAI.Content",
                                    "Errore nel salvataggio del report",
                                    e
                                )
                                null
                            }

                            ContextCompat.getMainExecutor(context).execute {
                                onContentReport(report)
                            }
                        }



                        activeRecording =
                            null


                        if (
                            event.hasError()
                        ) {

                            Log.e(
                                "MimoAI",
                                "Video recording error: ${event.error}"
                            )


                            /*
                             * Se il file è corrotto/
                             * incompleto lo eliminiamo.
                             */

                            if (file.exists()) {

                                file.delete()
                            }


                            onError(
                                "Video recording error: ${event.error}"
                            )


                        } else {


                            Log.d(
                                "MimoAI",
                                "Video saved: ${file.absolutePath}"
                            )


                            Log.d(
                                "MimoAI",
                                "Video size: ${file.length()} bytes"
                            )


                            /*
                             * Il file MP4 è ora
                             * completo e possiamo
                             * mandarlo all'edge.
                             */

                            onCompleted(
                                file
                            )
                        }
                    }
                }
            }
    }



    fun stopRecording() {


        Log.d(
            "MimoAI",
            "Stopping CameraX recording"
        )


        /*
         * stop() non ci restituisce
         * immediatamente il file.
         *
         * Dopo lo stop CameraX invierà
         * VideoRecordEvent.Finalize.
         */

        activeRecording?.stop()
    }



    fun close() {
        activeRecording?.close()
        activeRecording = null

        imageAnalysis?.clearAnalyzer()

        analysisExecutor.execute {
            contentAnalyzer.discardSession()
        }

        analysisExecutor.shutdown()
    }
}
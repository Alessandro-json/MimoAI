package com.example.mimoai.ui


import android.Manifest
import android.content.pm.PackageManager
import android.util.Log

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.camera.view.PreviewView

import com.example.mimoai.content.ContentReport
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

import androidx.core.content.ContextCompat

import androidx.lifecycle.compose.LocalLifecycleOwner

import com.example.mimoai.camera.CameraXController
import com.example.mimoai.network.EdgeApiClient
import com.example.mimoai.util.VideoFileManager

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import java.io.File

import android.net.Uri
import com.example.mimoai.CodecBenchmark
import com.example.mimoai.loadCenterFrames
private const val OFFLINE_CONTENT_TEST = true
@Composable
fun VideoScreen() {


    val context =
        LocalContext.current


    val lifecycleOwner =
        LocalLifecycleOwner.current


    val coroutineScope =
        rememberCoroutineScope()


    val scrollState =
        rememberScrollState()



    /*
     * ==============================
     * CAMERAX PREVIEW
     * ==============================
     */
    val previewView =

        remember {

            PreviewView(
                context
            ).apply {

                scaleType =
                    PreviewView.ScaleType.FILL_CENTER
            }
        }



    val cameraController =

        remember(
            context,
            lifecycleOwner,
            previewView
        ) {

            CameraXController(

                context =
                    context,

                lifecycleOwner =
                    lifecycleOwner,

                previewView =
                    previewView
            )
        }



    /*
     * ==============================
     * CAMERA PERMISSION
     * ==============================
     */
    var hasCameraPermission by remember {

        mutableStateOf(

            ContextCompat.checkSelfPermission(

                context,

                Manifest.permission.CAMERA

            ) == PackageManager.PERMISSION_GRANTED
        )
    }



    /*
     * ==============================
     * UI STATE
     * ==============================
     */

    var isCameraReady by remember {
        mutableStateOf(false)
    }


    /*
     * Target Kinetics corrente.
     */
    var currentTarget by remember {
        mutableStateOf<String?>(null)
    }


    /*
     * Stiamo caricando un nuovo target?
     */
    var isLoadingTarget by remember {
        mutableStateOf(false)
    }


    /*
     * Countdown:
     *
     * null = nessun countdown
     * 3 / 2 / 1 = valore mostrato
     */
    var countdown by remember {
        mutableStateOf<Int?>(null)
    }


    /*
     * Registrazione CameraX attiva?
     */
    var isRecording by remember {
        mutableStateOf(false)
    }

    var contentReport by remember {
        mutableStateOf<ContentReport?>(null)
    }


    /*
     * Secondi rimanenti.
     */
    var recordingSecondsRemaining by remember {
        mutableStateOf<Int?>(null)
    }


    /*
     * Upload / inference in corso.
     */
    var isUploading by remember {
        mutableStateOf(false)
    }


    /*
     * Risposta JSON dell'edge.
     */
    var serverResponse by remember {
        mutableStateOf<String?>(null)
    }


    /*
     * Eventuale errore.
     */
    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }



    /*
     * ==============================
     * CAMERA PERMISSION LAUNCHER
     * ==============================
     */
    val cameraPermissionLauncher =

        rememberLauncherForActivityResult(

            contract =
                ActivityResultContracts.RequestPermission()

        ) { granted ->


            hasCameraPermission =
                granted


            if (!granted) {

                errorMessage =
                    "Permesso fotocamera negato"
            }
        }



    /*
     * ==============================
     * FUNZIONE: CARICA TARGET
     * ==============================
     */
    fun loadNewTarget() {


        if (
            isLoadingTarget ||
            isRecording ||
            countdown != null ||
            isUploading
        ) {

            return
        }
        if (OFFLINE_CONTENT_TEST) {
            currentTarget = "playing guitar"
            errorMessage = null
            isLoadingTarget = false
            return
        }


        isLoadingTarget =
            true


        errorMessage =
            null


        coroutineScope.launch {


            try {


                val target =
                    EdgeApiClient
                        .getRandomTarget()


                currentTarget =
                    target


                Log.d(
                    "MimoAI",
                    "New target: $target"
                )


            } catch (
                exception: Exception
            ) {


                Log.e(
                    "MimoAI",
                    "Failed to obtain random target",
                    exception
                )


                errorMessage =
                    exception.message
                        ?: "Errore caricamento target"


            } finally {


                isLoadingTarget =
                    false
            }
        }
    }



    /*
     * ==============================
     * UPLOAD VIDEO
     * ==============================
     */
    fun uploadVideo(

        videoFile: File,

        target: String

    ) {


        isUploading =
            true


        serverResponse =
            null


        errorMessage =
            null


        coroutineScope.launch {


            try {


                Log.d(
                    "MimoAI",
                    "Starting video upload"
                )


                Log.d(
                    "MimoAI",
                    "Target: $target"
                )


                Log.d(
                    "MimoAI",
                    "Video: ${videoFile.absolutePath}"
                )


                val response =

                    EdgeApiClient
                        .uploadVideo(

                            videoFile =
                                videoFile,

                            target =
                                target
                        )


                serverResponse =
                    response


            } catch (
                exception: Exception
            ) {


                Log.e(
                    "MimoAI",
                    "Upload failed",
                    exception
                )


                errorMessage =
                    exception.message
                        ?: "Errore upload"


            } finally {


                isUploading =
                    false
            }
        }
    }



    /*
     * ==============================
     * START ATTEMPT
     * ==============================
     *
     * Countdown:
     *
     * 3
     * 2
     * 1
     *
     * poi registrazione 15 secondi.
     */
    fun startAttempt() {


        val targetForAttempt =
            currentTarget
                ?: return


        /*
         * Evitiamo doppie pressioni.
         */
        if (
            countdown != null ||
            isRecording ||
            isUploading
        ) {

            return
        }


        serverResponse =
            null


        errorMessage =
            null

        contentReport = null


        coroutineScope.launch {


            /*
             * ==========================
             * COUNTDOWN
             * ==========================
             */
            for (
            value in 3 downTo 1
            ) {


                countdown =
                    value


                delay(
                    1000
                )
            }


            countdown =
                null



            /*
             * ==========================
             * CREA FILE MP4
             * ==========================
             */
            val videoFile =

                VideoFileManager
                    .createVideoFile(
                        context
                    )


            Log.d(
                "MimoAI",
                "New video file: ${videoFile.absolutePath}"
            )



            /*
             * ==========================
             * START CAMERAX
             * ==========================
             */
            cameraController
                .startRecording(


                    file =
                        videoFile,


                    /*
                     * CameraX ci conferma
                     * che la registrazione
                     * è realmente partita.
                     */
                    onStarted = {


                        isRecording =
                            true


                        recordingSecondsRemaining =
                            15


                        /*
                         * Timer automatico
                         * dei 15 secondi.
                         */
                        coroutineScope.launch {


                            for (
                            second in 15 downTo 1
                            ) {


                                recordingSecondsRemaining =
                                    second


                                delay(
                                    1000
                                )
                            }


                            /*
                             * Dopo 15 secondi
                             * fermiamo automaticamente
                             * CameraX.
                             */
                            recordingSecondsRemaining =
                                0


                            Log.d(
                                "MimoAI",
                                "15 seconds reached. Stopping recording."
                            )


                            cameraController
                                .stopRecording()
                        }
                    },


                    /*
                     * Questo callback arriva
                     * SOLO dopo Finalize.
                     *
                     * Quindi l'MP4 è completo.
                     */

                    onCompleted = { completedFile ->

                        isRecording = false
                        recordingSecondsRemaining = null

                        Log.d(
                            "MimoAI",
                            "Recording completed"
                        )

                        // ======================================
                        // CODEC BENCHMARK
                        // ======================================

                        Thread {
                            try {
                                Log.i(
                                    "MIMO_CODEC",
                                    "Starting codec benchmark..."
                                )

                                // 1. Extract 16 central frames
                                val frames = loadCenterFrames(
                                    context,
                                    Uri.fromFile(completedFile)
                                )

                                Log.i(
                                    "MIMO_CODEC",
                                    "Frames extracted: ${frames.size}"
                                )

                                // 2. JPEG vs H.264
                                val results = CodecBenchmark.run(
                                    context = context,
                                    frames = frames,
                                    repetitions = 7
                                )

                                // 3. Print results
                                results.forEach { result ->

                                    Log.i(
                                        "MIMO_CODEC",
                                        "${result.method} | " +
                                                "${result.medianMs} ms | " +
                                                "${result.medianKB} KB | " +
                                                "Encoder: ${result.encoder} | " +
                                                "Hardware: ${result.hardware}"
                                    )
                                }

                                Log.i(
                                    "MIMO_CODEC",
                                    "Benchmark completed!"
                                )

                            } catch (e: Exception) {

                                Log.e(
                                    "MIMO_CODEC",
                                    "Benchmark failed",
                                    e
                                )
                            }

                        }.start()

                        // ======================================
                        // EXISTING APPLICATION BEHAVIOR
                        // ======================================

                        if (OFFLINE_CONTENT_TEST) {

                            Log.d(
                                "MimoAI",
                                "Test offline: video salvato, upload disabilitato"
                            )

                        } else {

                            uploadVideo(
                                videoFile = completedFile,
                                target = targetForAttempt
                            )
                        }
                    },



                    onError = {
                            error ->


                        isRecording =
                            false


                        recordingSecondsRemaining =
                            null


                        errorMessage =
                            error

                        },

                    onContentReport = { report ->
                        contentReport = report
                    }

                )
        }
    }



    /*
     * ==============================
     * INITIAL SETUP
     * ==============================
     */

    LaunchedEffect(Unit) {


        /*
         * Permesso camera.
         */
        if (!hasCameraPermission) {


            cameraPermissionLauncher
                .launch(
                    Manifest.permission.CAMERA
                )
        }


        /*
         * Target casuale iniziale.
         */
        loadNewTarget()
    }



    /*
     * Quando abbiamo il permesso,
     * inizializziamo CameraX.
     */
    LaunchedEffect(
        hasCameraPermission
    ) {


        if (
            hasCameraPermission
        ) {


            cameraController
                .startCamera(


                    onReady = {


                        isCameraReady =
                            true


                        errorMessage =
                            null
                    },


                    onError = {
                            error ->


                        isCameraReady =
                            false


                        errorMessage =
                            error
                    }
                )
        }
    }



    /*
     * Pulizia CameraX
     * quando usciamo dalla schermata.
     */
    DisposableEffect(Unit) {


        onDispose {


            cameraController
                .close()
        }
    }



    /*
     * ==============================
     * UI
     * ==============================
     */
    Column(

        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(
                    scrollState
                ),

        horizontalAlignment =
            Alignment.CenterHorizontally

    ) {



        /*
         * ==========================
         * TARGET
         * ==========================
         */
        Card(

            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        16.dp
                    )

        ) {


            Column(

                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            18.dp
                        ),

                horizontalAlignment =
                    Alignment.CenterHorizontally
            ) {


                Text(
                    text =
                        "MIMA:"
                )


                Spacer(
                    modifier =
                        Modifier.height(
                            8.dp
                        )
                )


                when {


                    isLoadingTarget -> {


                        CircularProgressIndicator()
                    }


                    currentTarget != null -> {


                        Text(

                            text =
                                currentTarget!!
                                    .replace(
                                        "_",
                                        " "
                                    )
                                    .uppercase(),

                            fontSize =
                                24.sp,

                            textAlign =
                                TextAlign.Center
                        )
                    }


                    else -> {


                        Text(
                            text =
                                "Nessuna azione disponibile"
                        )
                    }
                }
            }
        }



        /*
         * ==========================
         * CAMERA PREVIEW
         * ==========================
         */
        Box(

            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        9f / 16f
                    )

        ) {


            if (
                hasCameraPermission
            ) {


                AndroidView(

                    factory = {

                        previewView
                    },

                    modifier =
                        Modifier.fillMaxSize()
                )


            } else {


                Text(

                    text =
                        "Permesso fotocamera necessario",

                    modifier =
                        Modifier.align(
                            Alignment.Center
                        )
                )
            }



            /*
             * ==========================
             * COUNTDOWN 3 / 2 / 1
             * ==========================
             */
            countdown?.let {
                    value ->


                Text(

                    text =
                        value.toString(),

                    fontSize =
                        80.sp,

                    modifier =
                        Modifier.align(
                            Alignment.Center
                        )
                )
            }



            /*
             * ==========================
             * TIMER REGISTRAZIONE
             * ==========================
             */
            if (
                isRecording
            ) {


                Text(

                    text =
                        "REC  ${recordingSecondsRemaining ?: 15}s",

                    fontSize =
                        22.sp,

                    modifier =
                        Modifier
                            .align(
                                Alignment.TopCenter
                            )
                            .padding(
                                16.dp
                            )
                )
            }
        }



        /*
         * ==========================
         * CONTROLLI
         * ==========================
         */
        Column(

            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(
                        20.dp
                    ),

            horizontalAlignment =
                Alignment.CenterHorizontally,

            verticalArrangement =
                Arrangement.Center

        ) {



            /*
             * REGISTRA
             */
            Button(

                enabled =
                    isCameraReady &&
                            currentTarget != null &&
                            countdown == null &&
                            !isRecording &&
                            !isUploading &&
                            !isLoadingTarget,

                onClick = {

                    startAttempt()
                }

            ) {


                Text(
                    text =
                        "Registra"
                )
            }



            Spacer(

                modifier =
                    Modifier.height(
                        12.dp
                    )
            )



            /*
             * NUOVA AZIONE
             */
            Button(

                enabled =
                    countdown == null &&
                            !isRecording &&
                            !isUploading &&
                            !isLoadingTarget,

                onClick = {

                    loadNewTarget()
                }

            ) {


                Text(
                    text =
                        "Nuova azione"
                )
            }



            Spacer(

                modifier =
                    Modifier.height(
                        20.dp
                    )
            )



            /*
             * ==========================
             * UPLOAD / INFERENCE
             * ==========================
             */


            contentReport?.let { report ->

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text("CONTENT BLOCK - Benchmark")

                        Text(
                            "Frame analizzati: ${report.frameCount}"
                        )

                        Text(
                            "Tempo medio/frame: %.2f ms".format(
                                java.util.Locale.US,
                                report.meanTotalMs
                            )
                        )

                        Text(
                            "P95/frame: %.2f ms".format(
                                java.util.Locale.US,
                                report.p95TotalMs
                            )
                        )

                        Text(
                            "CSV: ${report.csv.absolutePath}"
                        )

                        Text(
                            "Summary: ${report.summary.absolutePath}"
                        )
                    }
                }

                Spacer(
                    modifier = Modifier.height(16.dp)
                )
            }


            if (
                isUploading
            ) {


                CircularProgressIndicator()


                Spacer(

                    modifier =
                        Modifier.height(
                            12.dp
                        )
                )


                Text(
                    text =
                        "Invio all'edge e inference..."
                )


                Spacer(

                    modifier =
                        Modifier.height(
                            24.dp
                        )
                )
            }



            /*
             * ==========================
             * RISPOSTA EDGE
             * ==========================
             */
            serverResponse?.let {
                    response ->


                Text(
                    text =
                        "RISULTATO EDGE"
                )


                Spacer(

                    modifier =
                        Modifier.height(
                            12.dp
                        )
                )


                Text(

                    text =
                        response,

                    modifier =
                        Modifier.fillMaxWidth()
                )


                Spacer(

                    modifier =
                        Modifier.height(
                            40.dp
                        )
                )
            }



            /*
             * ==========================
             * ERRORI
             * ==========================
             */
            errorMessage?.let {
                    error ->


                Text(
                    text =
                        "ERRORE"
                )


                Spacer(

                    modifier =
                        Modifier.height(
                            8.dp
                        )
                )


                Text(
                    text =
                        error
                )


                Spacer(

                    modifier =
                        Modifier.height(
                            40.dp
                        )
                )
            }
        }
    }
}
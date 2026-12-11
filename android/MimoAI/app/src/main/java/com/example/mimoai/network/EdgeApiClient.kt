package com.example.mimoai.network


import android.util.Log

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

import org.json.JSONObject

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit


object EdgeApiClient {


    /*
     * IMPORTANTE:
     *
     * Questo deve essere l'URL ngrok
     * ATTUALMENTE stampato da Colab.
     *
     * NON mettere /predict alla fine.
     */
    private const val BASE_URL =
        "https://flap-underpay-factual.ngrok-free.dev"



    /*
     * Client HTTP utilizzato
     * da tutta l'app.
     */
    private val client =

        OkHttpClient.Builder()

            .connectTimeout(
                30,
                TimeUnit.SECONDS
            )

            .writeTimeout(
                120,
                TimeUnit.SECONDS
            )

            .readTimeout(
                120,
                TimeUnit.SECONDS
            )

            .callTimeout(
                180,
                TimeUnit.SECONDS
            )

            .build()



    /*
     * ==============================
     * GET RANDOM TARGET
     * ==============================
     *
     * Chiede al server una classe
     * casuale tra le 400 di Kinetics.
     */
    suspend fun getRandomTarget(): String {


        return withContext(
            Dispatchers.IO
        ) {


            val request =

                Request.Builder()

                    .url(
                        "$BASE_URL/random-target"
                    )

                    .header(
                        "ngrok-skip-browser-warning",
                        "true"
                    )

                    .get()

                    .build()



            Log.d(
                "MimoAI",
                "GET $BASE_URL/random-target"
            )



            client
                .newCall(
                    request
                )
                .execute()
                .use { response ->


                    val responseText =
                        response.body.string()


                    Log.d(
                        "MimoAI",
                        "Random target HTTP ${response.code}"
                    )


                    Log.d(
                        "MimoAI",
                        "Random target response: $responseText"
                    )


                    if (
                        !response.isSuccessful
                    ) {

                        throw IOException(
                            "HTTP ${response.code}: $responseText"
                        )
                    }


                    /*
                     * FastAPI restituisce:
                     *
                     * {
                     *   "target": "playing guitar"
                     * }
                     */

                    val json =
                        JSONObject(
                            responseText
                        )


                    json.getString(
                        "target"
                    )
                }
        }
    }



    /*
     * ==============================
     * UPLOAD VIDEO
     * ==============================
     *
     * Ora riceve:
     *
     * - file MP4
     * - target
     *
     * e manda entrambi a FastAPI.
     */
    suspend fun uploadVideo(

        videoFile: File,

        target: String

    ): String {


        return withContext(
            Dispatchers.IO
        ) {


            /*
             * Trasformiamo il file MP4
             * in RequestBody HTTP.
             */
            val videoBody =

                videoFile.asRequestBody(
                    "video/mp4".toMediaType()
                )



            /*
             * Costruiamo:
             *
             * multipart/form-data
             *
             * video  = video_x.mp4
             * target = "playing guitar"
             */
            val multipartBody =

                MultipartBody.Builder()

                    .setType(
                        MultipartBody.FORM
                    )


                    /*
                     * Campo testuale.
                     */
                    .addFormDataPart(
                        "target",
                        target
                    )


                    /*
                     * Campo file.
                     */
                    .addFormDataPart(

                        "video",

                        videoFile.name,

                        videoBody
                    )

                    .build()



            val request =

                Request.Builder()

                    .url(
                        "$BASE_URL/predict"
                    )

                    .header(
                        "ngrok-skip-browser-warning",
                        "true"
                    )

                    .post(
                        multipartBody
                    )

                    .build()



            Log.d(
                "MimoAI",
                "POST $BASE_URL/predict"
            )


            Log.d(
                "MimoAI",
                "Target: $target"
            )


            Log.d(
                "MimoAI",
                "Uploading ${videoFile.length()} bytes"
            )



            client
                .newCall(
                    request
                )
                .execute()
                .use { response ->


                    val responseText =
                        response.body.string()


                    Log.d(
                        "MimoAI",
                        "HTTP status = ${response.code}"
                    )


                    Log.d(
                        "MimoAI",
                        "HTTP body = $responseText"
                    )


                    if (
                        !response.isSuccessful
                    ) {

                        throw IOException(
                            "HTTP ${response.code}: $responseText"
                        )
                    }


                    responseText
                }
        }
    }
}
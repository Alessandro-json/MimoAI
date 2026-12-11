
package com.example.mimoai.network

import android.os.SystemClock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import okhttp3.OkHttpClient
import okhttp3.Request

import org.json.JSONObject

import java.io.IOException
import java.util.concurrent.TimeUnit


// Risultato di una misurazione del server.
data class EndpointProbe(

    val timestampMs: Long,

    val url: String,

    val available: Boolean,

    val httpResponseMs: Double?,

    val httpStatus: Int?,

    val error: String?
)


class EndpointMonitor {

    // Client HTTP dedicato alle misurazioni.
    private val client = OkHttpClient.Builder()

        .connectTimeout(5, TimeUnit.SECONDS)

        .readTimeout(5, TimeUnit.SECONDS)

        .callTimeout(10, TimeUnit.SECONDS)

        .retryOnConnectionFailure(false)

        .build()


    suspend fun probeCloud(): EndpointProbe {

        // Le richieste di rete non devono bloccare la UI.
        return withContext(Dispatchers.IO) {

            val url =
                EndpointConfig.CLOUD_BASE_URL.trimEnd('/') +
                        EndpointConfig.HEALTH_PATH

            val timestamp = System.currentTimeMillis()

            // Prepariamo GET /health.
            val request = Request.Builder()
                .url(url)

                // Evita la pagina di avviso di ngrok.
                .header(
                    "ngrok-skip-browser-warning",
                    "true"
                )

                .header("Cache-Control", "no-cache")

                .get()
                .build()

            // Avvio del cronometro.
            val startNs =
                SystemClock.elapsedRealtimeNanos()

            try {

                client.newCall(request)
                    .execute()
                    .use { response ->

                        // Leggiamo anche la piccola risposta.
                        val bodyText =
                            response.body?.string().orEmpty()

                        // Fine del cronometro.
                        val endNs =
                            SystemClock.elapsedRealtimeNanos()

                        val elapsedMs =
                            (endNs - startNs) / 1_000_000.0

                        // Verifichiamo che risponda davvero
                        // FastAPI, non una pagina ngrok.
                        val validHealth = runCatching {
                            JSONObject(bodyText)
                                .optString("status") == "ok"
                        }.getOrDefault(false)

                        val available =
                            response.isSuccessful && validHealth

                        EndpointProbe(
                            timestampMs = timestamp,
                            url = url,
                            available = available,
                            httpResponseMs = elapsedMs,
                            httpStatus = response.code,
                            error = when {
                                available -> null

                                !response.isSuccessful ->
                                    "HTTP ${response.code}"

                                else ->
                                    "Risposta /health non valida"
                            }
                        )
                    }

            } catch (e: IOException) {

                EndpointProbe(
                    timestampMs = timestamp,
                    url = url,
                    available = false,
                    httpResponseMs = null,
                    httpStatus = null,
                    error = e.message
                        ?: e.javaClass.simpleName
                )
            }
        }
    }
}

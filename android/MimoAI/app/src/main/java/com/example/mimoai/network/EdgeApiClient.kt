package com.example.mimoai.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Client per il vecchio backend Edge/ngrok di MimoAI.
 * Contratto: GET /health, POST /predict multipart con "video" (MP4) e "target".
 * Nessun Content Block, Device/Network Monitor, JPEG benchmark o Cloud Run.
 * Gli URL sono forniti dall'utente nella UI: non si incorpora un tunnel ngrok scaduto.
 */
object EdgeApiClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .build()

    /** Rimuove slash finali e rifiuta endpoint in chiaro o con path /predict. */
    private fun normalizedUrl(baseUrl: String): String {
        val raw = baseUrl.trim().trimEnd('/')
        val parsed = raw.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Inserisci un URL Edge valido (https://...)")

        require(parsed.isHttps) { "È richiesto un endpoint HTTPS (ad es. ngrok)" }
        require(parsed.username.isEmpty() && parsed.password.isEmpty()) {
            "Non inserire credenziali nell'URL"
        }
        require(parsed.query == null && parsed.fragment == null) {
            "Usa solo l'URL base, senza query o fragment"
        }
        require(!parsed.encodedPath.endsWith("/predict") && !parsed.encodedPath.endsWith("/health")) {
            "Inserisci l'URL base, senza /predict o /health"
        }
        return raw
    }

    suspend fun checkHealth(baseUrl: String): String = withContext(Dispatchers.IO) {
        val url = normalizedUrl(baseUrl)
        val request = Request.Builder()
            .url("$url/health")
            .header("ngrok-skip-browser-warning", "true")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val result = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("GET /health: HTTP ${response.code}: ${result.take(400)}")
            }
            result.ifBlank { "Server raggiungibile (HTTP ${response.code})" }
        }
    }

    suspend fun uploadVideo(
        baseUrl: String,
        videoFile: File,
        target: String
    ): String = withContext(Dispatchers.IO) {
        val url = normalizedUrl(baseUrl)
        require(videoFile.isFile && videoFile.length() > 0) {
            "Il video MP4 non esiste oppure è vuoto"
        }
        require(target.isNotBlank()) { "Inserisci l'azione target" }

        // I campi sono quelli del precedente backend Edge (non dell'API Cloud JPEG).
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("target", target.trim())
            .addFormDataPart(
                "video",
                videoFile.name,
                videoFile.asRequestBody("video/mp4".toMediaType())
            )
            .build()

        val request = Request.Builder()
            .url("$url/predict")
            .header("ngrok-skip-browser-warning", "true")
            .post(multipart)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val result = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("POST /predict: HTTP ${response.code}: ${result.take(500)}")
            }
            result.ifBlank { "Video inviato (HTTP ${response.code}, risposta vuota)" }
        }
    }
}

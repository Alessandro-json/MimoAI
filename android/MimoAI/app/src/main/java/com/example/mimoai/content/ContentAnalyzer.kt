
package com.example.mimoai.content

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

class ContentAnalyzer(
    private val context: Context
) : ImageAnalysis.Analyzer {

    private val extractor = ContentFeatureExtractor(
        ContentConfig.MAX_IMAGE_SIDE
    )

    private val samples = mutableListOf<ContentSample>()

    private val sampleIntervalNs =
        1_000_000_000L / ContentConfig.ANALYSIS_FPS

    private var lastTimestamp = Long.MIN_VALUE
    private var recording = false

    fun beginSession() {
        extractor.reset()
        samples.clear()
        lastTimestamp = Long.MIN_VALUE
        recording = true

        Log.d(TAG, "Content Block avviato")
    }

    override fun analyze(image: ImageProxy) {
        try {
            if (!recording) return

            val timestamp = image.imageInfo.timestamp

            // Campionamento a circa 5 FPS
            if (
                lastTimestamp != Long.MIN_VALUE &&
                timestamp - lastTimestamp < sampleIntervalNs
            ) {
                return
            }

            lastTimestamp = timestamp

            val start = SystemClock.elapsedRealtimeNanos()

            val result = extractor.extract(image)

            val totalMs =
                (SystemClock.elapsedRealtimeNanos() - start) /
                        1_000_000.0

            val sample = result.copy(
                timingsMs = result.timingsMs +
                        ("total" to totalMs)
            )

            samples.add(sample)

            Log.d(
                TAG,
                "Frame ${samples.size}: " +
                        "Content Block = %.3f ms".format(
                            java.util.Locale.US, totalMs
                        )
            )

        } catch (e: Exception) {
            Log.e(TAG, "Errore Content Block", e)

        } finally {
            // Fondamentale: libera il frame CameraX
            image.close()
        }
    }

    fun endSession(): ContentReport? {
        recording = false
        extractor.reset()

        if (samples.isEmpty()) {
            Log.w(TAG, "Nessun frame analizzato")
            return null
        }

        val report = ContentProfileWriter.save(
            context, samples
        )

        Log.i(
            TAG,
            "CSV: ${report.csv.absolutePath}"
        )

        Log.i(
            TAG,
            "Summary: ${report.summary.absolutePath}"
        )

        samples.clear()
        return report
    }

    fun discardSession() {
        recording = false
        extractor.reset()
        samples.clear()
    }

    companion object {
        const val TAG = "MimoAI.Content"
    }
}

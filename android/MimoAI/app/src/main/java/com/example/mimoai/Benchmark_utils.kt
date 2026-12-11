
package com.example.mimoai // Usa il package reale del progetto

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever

fun loadCenterFrames(
    context: Context,
    uri: Uri
): List<Bitmap> {

    val retriever = MediaMetadataRetriever()

    try {
        retriever.setDataSource(context, uri)

        val durationMs = retriever.extractMetadata(
            MediaMetadataRetriever.METADATA_KEY_DURATION
        )!!.toLong()

        require(durationMs > 0) { "Video vuoto" }

        val durationUs = durationMs * 1000
        val stepUs = 4_000_000L / 30L

        val spanUs = 15 * stepUs
        val startUs = maxOf(
            0L, (durationUs - spanUs) / 2
        )

        return (0 until 16).map { i ->

            val timestamp = (
                    startUs + i * stepUs
                    ).coerceAtMost(durationUs - 1)

            val frame = retriever.getFrameAtTime(
                timestamp,
                MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: error("Frame $i non disponibile")

            Bitmap.createScaledBitmap(
                frame, 224, 224, true
            )
        }

    } finally {
        retriever.release()
    }
}

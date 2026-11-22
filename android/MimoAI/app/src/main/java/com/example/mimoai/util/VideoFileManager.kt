package com.example.mimoai.util

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Salva i video nella cache privata dell'app e restituisce un content:// URI. */
object VideoFileManager {

    fun createVideoFile(context: Context): File {
        val videoDirectory = File(context.cacheDir, "videos")
        check(videoDirectory.exists() || videoDirectory.mkdirs()) {
            "Impossibile creare la cartella dei video"
        }

        return File(
            videoDirectory,
            "video_${System.currentTimeMillis()}.mp4"
        ).apply {
            check(createNewFile()) { "Impossibile creare il file video" }
        }
    }

    fun createVideoUri(context: Context): Uri {
        val file = createVideoFile(context)
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }
}

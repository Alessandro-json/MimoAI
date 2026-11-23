package com.example.mimoai.util

import android.content.Context
import android.os.Environment
import java.io.File

/** Crea un file MP4 nell'area persistente privata dell'app (nessun permesso storage). */
object VideoFileManager {
    fun createVideoFile(context: Context): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: context.filesDir
        val directory = File(base, "MimoAI")
        check(directory.exists() || directory.mkdirs()) {
            "Impossibile creare la cartella dei video"
        }
        return File.createTempFile("mimoai_", ".mp4", directory)
    }
}

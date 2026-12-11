package com.example.mimoai.util


import android.content.Context

import java.io.File


object VideoFileManager {


    fun createVideoFile(
        context: Context
    ): File {


        // Cartella privata:
        //
        // cache/videos/
        //
        // Essendo privata di MimoAI
        // non servono permessi storage.

        val videoDirectory =
            File(
                context.cacheDir,
                "videos"
            )


        // Se la cartella non esiste,
        // la creiamo.

        if (!videoDirectory.exists()) {

            videoDirectory.mkdirs()
        }


        // Creiamo un nome univoco
        // usando il timestamp corrente.

        val videoFile =
            File(
                videoDirectory,
                "video_${System.currentTimeMillis()}.mp4"
            )


        return videoFile
    }
}

package com.example.mimoai // Sostituisci con il package reale

import android.content.Context
import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.SystemClock
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

object CodecBenchmark {

    private const val TAG = "MIMO_CODEC"
    private const val MIME = "video/avc"
    private const val WIDTH = 224
    private const val HEIGHT = 224
    private const val FPS = 8

    data class Result(
        val method: String,
        val encoder: String,
        val hardware: Boolean?,
        val medianMs: Double,
        val medianKB: Double
    )

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2]
        else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
    }

    private fun findEncoder(): MediaCodecInfo? {
        val candidates = MediaCodecList(
            MediaCodecList.REGULAR_CODECS
        ).codecInfos.filter { info ->

            if (!info.isEncoder ||
                !info.supportedTypes.any {
                    it.equals(MIME, ignoreCase = true)
                }
            ) return@filter false

            val caps = info.getCapabilitiesForType(MIME)

            caps.colorFormats.contains(
                MediaCodecInfo.CodecCapabilities
                    .COLOR_FormatYUV420Flexible
            ) && (
                    caps.videoCapabilities
                        ?.areSizeAndRateSupported(
                            WIDTH, HEIGHT, FPS.toDouble()
                        ) == true
                    )
        }

        return candidates.firstOrNull {
            Build.VERSION.SDK_INT >= 29 &&
                    it.isHardwareAccelerated
        } ?: candidates.firstOrNull()
    }

    // ======================================
    // JPEG
    // ======================================

    private fun encodeJpeg(
        frames: List<Bitmap>,
        quality: Int
    ): Long {
        var bytes = 0L

        for (frame in frames) {
            val stream = ByteArrayOutputStream()

            check(
                frame.compress(
                    Bitmap.CompressFormat.JPEG,
                    quality,
                    stream
                )
            )

            bytes += stream.size()
        }

        return bytes
    }

    // ======================================
    // RGB -> YUV420
    // ======================================

    private fun fillYuv(
        image: Image,
        bitmap: Bitmap
    ) {
        require(image.width == WIDTH)
        require(image.height == HEIGHT)

        val pixels = IntArray(WIDTH * HEIGHT)

        bitmap.getPixels(
            pixels, 0, WIDTH,
            0, 0, WIDTH, HEIGHT
        )

        val planes = image.planes

        fun put(
            plane: Image.Plane,
            x: Int,
            y: Int,
            value: Int
        ) {
            val offset =
                y * plane.rowStride +
                        x * plane.pixelStride

            plane.buffer.put(
                offset,
                value.coerceIn(0, 255).toByte()
            )
        }

        for (y in 0 until HEIGHT step 2) {
            for (x in 0 until WIDTH step 2) {

                var uSum = 0
                var vSum = 0

                for (dy in 0..1) {
                    for (dx in 0..1) {

                        val pixel = pixels[
                            (y + dy) * WIDTH + x + dx
                        ]

                        val r = (pixel shr 16) and 255
                        val g = (pixel shr 8) and 255
                        val b = pixel and 255

                        val yy = (
                                ((66*r + 129*g + 25*b + 128)
                                        shr 8) + 16
                                )

                        val uu = (
                                ((-38*r - 74*g + 112*b + 128)
                                        shr 8) + 128
                                )

                        val vv = (
                                ((112*r - 94*g - 18*b + 128)
                                        shr 8) + 128
                                )

                        put(
                            planes[0],
                            x + dx,
                            y + dy,
                            yy
                        )

                        uSum += uu
                        vSum += vv
                    }
                }

                put(
                    planes[1], x / 2, y / 2,
                    uSum / 4
                )

                put(
                    planes[2], x / 2, y / 2,
                    vSum / 4
                )
            }
        }
    }

    // ======================================
    // H264 -> MP4
    // ======================================

    private fun encodeH264(
        context: Context,
        frames: List<Bitmap>,
        bitrate: Int,
        encoderInfo: MediaCodecInfo
    ): Long {

        val outputFile = File(
            context.cacheDir,
            "mimo_benchmark_$bitrate.mp4"
        )

        outputFile.delete()

        val format = MediaFormat.createVideoFormat(
            MIME, WIDTH, HEIGHT
        ).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities
                    .COLOR_FormatYUV420Flexible
            )
        }

        val codec = MediaCodec.createByCodecName(
            encoderInfo.name
        )

        val muxer = MediaMuxer(
            outputFile.absolutePath,
            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
        )

        var codecStarted = false
        var muxerStarted = false

        try {
            codec.configure(
                format, null, null,
                MediaCodec.CONFIGURE_FLAG_ENCODE
            )

            codec.start()
            codecStarted = true

            val bufferInfo = MediaCodec.BufferInfo()

            var nextInput = 0
            var inputEnded = false
            var outputEnded = false
            var trackIndex = -1
            var writtenFrames = 0

            val deadline =
                SystemClock.elapsedRealtime() + 30000

            while (!outputEnded) {

                check(SystemClock.elapsedRealtime() < deadline) {
                    "Timeout H.264"
                }

                // Feed an input frame
                if (!inputEnded) {

                    val inputIndex =
                        codec.dequeueInputBuffer(10000L)

                    if (inputIndex >= 0) {

                        val ptsUs =
                            nextInput * 1_000_000L / FPS

                        if (nextInput < frames.size) {

                            val image = codec.getInputImage(
                                inputIndex
                            ) ?: error(
                                "Input YUV Image non disponibile"
                            )

                            try {
                                fillYuv(image, frames[nextInput])
                            } finally {
                                image.close()
                            }

                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                WIDTH * HEIGHT * 3 / 2,
                                ptsUs,
                                0
                            )

                            nextInput++

                        } else {

                            codec.queueInputBuffer(
                                inputIndex,
                                0, 0, ptsUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )

                            inputEnded = true
                        }
                    }
                }

                // Drain encoded output
                val outputIndex = codec.dequeueOutputBuffer(
                    bufferInfo, 10000L
                )

                when (outputIndex) {

                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        trackIndex = muxer.addTrack(
                            codec.outputFormat
                        )
                        muxer.start()
                        muxerStarted = true
                    }

                    else -> if (outputIndex >= 0) {

                        if (
                            bufferInfo.size > 0 &&
                            (bufferInfo.flags and
                                    MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            check(muxerStarted)

                            val buffer = codec.getOutputBuffer(
                                outputIndex
                            ) ?: error("Output buffer nullo")

                            buffer.position(bufferInfo.offset)
                            buffer.limit(
                                bufferInfo.offset + bufferInfo.size
                            )

                            muxer.writeSampleData(
                                trackIndex,
                                buffer,
                                bufferInfo
                            )

                            writtenFrames++
                        }

                        outputEnded =
                            (bufferInfo.flags and
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0

                        codec.releaseOutputBuffer(
                            outputIndex, false
                        )
                    }
                }
            }

            check(writtenFrames == frames.size) {
                "Attesi ${frames.size} frame, prodotti $writtenFrames"
            }

        } finally {

            if (codecStarted) {
                runCatching { codec.stop() }
            }
            codec.release()

            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            muxer.release()
        }

        val bytes = outputFile.length()

        check(bytes > 0) {
            "MP4 vuoto"
        }

        outputFile.delete()

        return bytes
    }

    // ======================================
    // BENCHMARK
    // ======================================

    fun run(
        context: Context,
        frames: List<Bitmap>,
        repetitions: Int = 7
    ): List<Result> {

        require(frames.size == 16)
        require(repetitions >= 1)

        frames.forEach {
            require(
                it.width == WIDTH &&
                        it.height == HEIGHT
            )
        }

        val encoderInfo = findEncoder()

        val hardware = encoderInfo?.let {
            if (Build.VERSION.SDK_INT >= 29)
                it.isHardwareAccelerated
            else null
        }

        Log.i(TAG, "Device: ${Build.MODEL}")
        Log.i(
            TAG,
            "H264 encoder: ${encoderInfo?.name ?: "NON DISPONIBILE"}"
        )
        Log.i(TAG, "Hardware: $hardware")

        val results = mutableListOf<Result>()

        fun measure(
            name: String,
            encoder: String,
            isHardware: Boolean?,
            operation: () -> Long
        ) {
            // Warm-up, excluded from results
            operation()

            val times = mutableListOf<Double>()
            val sizes = mutableListOf<Double>()

            repeat(repetitions) {

                val start =
                    SystemClock.elapsedRealtimeNanos()

                val bytes = operation()

                val elapsedMs =
                    (SystemClock.elapsedRealtimeNanos()
                            - start) / 1_000_000.0

                times.add(elapsedMs)
                sizes.add(bytes / 1024.0)
            }

            val result = Result(
                name,
                encoder,
                isHardware,
                median(times),
                median(sizes)
            )

            results.add(result)

            Log.i(
                TAG,
                String.format(
                    Locale.US,
                    "%s | %.2f ms | %.2f KB | %s",
                    result.method,
                    result.medianMs,
                    result.medianKB,
                    result.encoder
                )
            )
        }

        measure("JPEG_Q85", "Bitmap.compress", null) {
            encodeJpeg(frames, 85)
        }

        measure("JPEG_Q95", "Bitmap.compress", null) {
            encodeJpeg(frames, 95)
        }

        if (encoderInfo != null) {

            for (bitrate in listOf(300_000, 600_000)) {

                try {
                    measure(
                        "H264_${bitrate / 1000}kbps",
                        encoderInfo.name,
                        hardware
                    ) {
                        encodeH264(
                            context, frames,
                            bitrate, encoderInfo
                        )
                    }
                } catch (e: Exception) {
                    Log.e(
                        TAG,
                        "H264 $bitrate non riuscito",
                        e
                    )
                }
            }
        }

        return results
    }
}

package com.example.mimoai.content

import androidx.camera.core.ImageProxy
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import org.opencv.video.Video
import kotlin.math.*
import org.opencv.core.MatOfDouble

import java.util.ArrayDeque

class ContentFeatureExtractor(
    private val maxSide: Int = 320
) {

    private var previousGray: Mat? = null
    private var previousTimestampNs: Long = 0L

    // Una osservazione di movimento con timestamp
    private data class MotionObservation(
        val timestampNs: Long,
        val activity: Mat
    )

    // Conserva solo le osservazioni recenti
    private val motionHistory =
        ArrayDeque<MotionObservation>()

    // Somma delle maschere di attività nella finestra
    private var motionAccumulator: Mat? = null

    // Vera heatmap normalizzata in [0, 1]
    private var motionHeatmap: Mat? = null

    private fun clearMotionHistory() {

        while (motionHistory.isNotEmpty()) {
            motionHistory.removeFirst().activity.release()
        }

        motionAccumulator?.release()
        motionAccumulator = null

        motionHeatmap?.release()
        motionHeatmap = null
    }

    fun reset() {

        previousGray?.release()
        previousGray = null

        previousTimestampNs = 0L

        clearMotionHistory()
    }

    // Restituisce una copia della heatmap corrente.
// Chi la utilizza deve liberarla con release().
// Da richiamare sul thread dell'analizzatore.
    fun getMotionHeatmapSnapshot(): Mat? {
        return motionHeatmap?.clone()
    }


    fun extract(image: ImageProxy): ContentSample {

        val timer = ContentTiming()
        val values = linkedMapOf<String, Double>()

        val grayOriginal = Mat()
        val gray = Mat()
        val gx = Mat()
        val gy = Mat()
        val magnitude = Mat()
        val angles = Mat()
        val laplace = Mat()
        val mean = MatOfDouble()
        val stddev = MatOfDouble()
        val darkMask = Mat()
        val brightMask = Mat()
        val edgeMask = Mat()
        val anglesMask = Mat()
        val hist = Mat()
        val diff = Mat()
        val signedNow = Mat()
        val signedPrev = Mat()
        val signedDiff = Mat()
        val motionMask = Mat()

        try {

            // 1. Lettura del piano Y
            timer.measure("y_copy") {
                val plane = image.planes[0]
                val width = image.width
                val height = image.height
                val stride = plane.rowStride
                val pixelStride = plane.pixelStride
                val src = plane.buffer.duplicate()

                val pixels = ByteArray(width * height)

                if (pixelStride == 1) {
                    for (r in 0 until height) {
                        src.position(r * stride)
                        src.get(pixels, r * width, width)
                    }
                } else {
                    for (r in 0 until height) {
                        for (c in 0 until width) {
                            pixels[r * width + c] =
                                src.get(r * stride + c * pixelStride)
                        }
                    }
                }

                grayOriginal.create(
                    height, width, CvType.CV_8UC1
                )
                grayOriginal.put(0, 0, pixels)
            }

            // 2. Ridimensionamento
            timer.measure("resize") {
                val scale = min(
                    1.0,
                    maxSide.toDouble() /
                            max(image.width, image.height)
                )
                val w = max(
                    1, (image.width * scale).roundToInt()
                )
                val h = max(
                    1, (image.height * scale).roundToInt()
                )

                Imgproc.resize(
                    grayOriginal, gray,
                    Size(w.toDouble(), h.toDouble()),
                    0.0, 0.0, Imgproc.INTER_AREA
                )
            }

            val pixelCount =
                gray.total().toDouble().coerceAtLeast(1.0)

            // 3. Brightness e contrasto
            timer.measure("brightness_contrast") {
                Core.meanStdDev(gray, mean, stddev)

                values["brightness"] =
                    mean.get(0, 0)[0] / 255.0

                values["contrast_std"] =
                    stddev.get(0, 0)[0] / 255.0
            }

            // 4. Exposure clipping
            timer.measure("exposure_clipping") {
                Imgproc.threshold(
                    gray, darkMask, 20.0, 255.0,
                    Imgproc.THRESH_BINARY_INV
                )
                Imgproc.threshold(
                    gray, brightMask, 235.0, 255.0,
                    Imgproc.THRESH_BINARY
                )

                values["dark_fraction"] =
                    Core.countNonZero(darkMask) / pixelCount

                values["bright_fraction"] =
                    Core.countNonZero(brightMask) / pixelCount
            }

            // 5. Blur: varianza Laplaciano
            timer.measure("blur_laplacian") {
                Imgproc.Laplacian(
                    gray, laplace, CvType.CV_32F
                )
                Core.meanStdDev(laplace, mean, stddev)

                val sd = stddev.get(0, 0)[0]
                values["blur_variance"] = sd * sd
            }

            // 6. Gradienti Sobel
            timer.measure("sobel") {
                Imgproc.Sobel(
                    gray, gx, CvType.CV_32F, 1, 0, 3
                )
                Imgproc.Sobel(
                    gray, gy, CvType.CV_32F, 0, 1, 3
                )
                Core.magnitude(gx, gy, magnitude)
            }

            // 7. Spatial Information
            timer.measure("spatial_information") {
                Core.meanStdDev(magnitude, mean, stddev)

                values["spatial_information"] =
                    stddev.get(0, 0)[0]
            }

            // 8. Edge density
            timer.measure("edge_density") {
                Imgproc.threshold(
                    magnitude, edgeMask,
                    80.0, 255.0,
                    Imgproc.THRESH_BINARY
                )
                values["edge_density"] =
                    Core.countNonZero(edgeMask) / pixelCount
            }

            // 9. Entropia orientamento gradienti
            timer.measure("gradient_orientation_entropy") {
                Core.phase(gx, gy, angles, true)

                edgeMask.convertTo(
                    anglesMask, CvType.CV_8UC1
                )

                val channels = MatOfInt(0)
                val bins = MatOfInt(12)
                val ranges = MatOfFloat(0f, 360f)

                try {
                    Imgproc.calcHist(
                        listOf(angles),
                        channels,
                        anglesMask,
                        hist,
                        bins,
                        ranges
                    )
                    values["gradient_orientation_entropy"] =
                        entropyFromHist(hist)
                } finally {
                    channels.release()
                    bins.release()
                    ranges.release()
                }
            }

            // Feature temporali: servono almeno due frame
            val prev = previousGray

            if (
                prev != null &&
                prev.size() == gray.size()
            ) {

                // 10. Frame differencing
                timer.measure("frame_difference") {
                    Core.absdiff(gray, prev, diff)

                    values["mean_abs_frame_diff"] =
                        Core.mean(diff).`val`[0] / 255.0
                }

                // 11. Temporal Information
                timer.measure("temporal_information") {
                    gray.convertTo(
                        signedNow, CvType.CV_32F
                    )
                    prev.convertTo(
                        signedPrev, CvType.CV_32F
                    )
                    Core.subtract(
                        signedNow, signedPrev, signedDiff
                    )
                    Core.meanStdDev(
                        signedDiff, mean, stddev
                    )

                    values["temporal_information"] =
                        stddev.get(0, 0)[0]
                }

                // 12. Motion mask
                timer.measure("motion_mask") {
                    Imgproc.threshold(
                        diff, motionMask,
                        20.0, 255.0,
                        Imgproc.THRESH_BINARY
                    )

                    val kernel =
                        Imgproc.getStructuringElement(
                            Imgproc.MORPH_RECT,
                            Size(3.0, 3.0)
                        )

                    try {
                        Imgproc.morphologyEx(
                            motionMask,
                            motionMask,
                            Imgproc.MORPH_OPEN,
                            kernel
                        )
                    } finally {
                        kernel.release()
                    }

                    values["motion_area_ratio"] =
                        Core.countNonZero(motionMask) /
                                pixelCount
                }

                // 13. Motion heatmap cumulativa

                timer.measure("motion_heatmap") {

                    // 1. Inizializziamo lo stato, se necessario
                    if (
                        motionAccumulator == null ||
                        motionAccumulator!!.size() != gray.size()
                    ) {
                        clearMotionHistory()

                        motionAccumulator = Mat.zeros(
                            gray.size(),
                            CvType.CV_32FC1
                        )

                        motionHeatmap = Mat()
                    }

                    val accumulator =
                        requireNotNull(motionAccumulator)

                    val heatmap =
                        requireNotNull(motionHeatmap)

                    // 2. Convertiamo la maschera 0/255 in 0.0/1.0
                    val currentActivity = Mat()

                    try {
                        motionMask.convertTo(
                            currentActivity,
                            CvType.CV_32FC1,
                            1.0 / 255.0
                        )

                        // Incrementiamo il conteggio dei pixel attivi
                        Core.add(
                            accumulator,
                            currentActivity,
                            accumulator
                        )

                        // Conserviamo la maschera e il suo timestamp
                        motionHistory.addLast(
                            MotionObservation(
                                image.imageInfo.timestamp,
                                currentActivity.clone()
                            )
                        )
                    } finally {
                        currentActivity.release()
                    }

                    // 3. Eliminiamo osservazioni più vecchie di 2 secondi
                    val windowNs =
                        ContentConfig.MOTION_WINDOW_SECONDS *
                                1_000_000_000L

                    val cutoff =
                        image.imageInfo.timestamp - windowNs

                    while (
                        motionHistory.isNotEmpty() &&
                        motionHistory.peekFirst().timestampNs < cutoff
                    ) {
                        val old = motionHistory.removeFirst()

                        Core.subtract(
                            accumulator,
                            old.activity,
                            accumulator
                        )

                        old.activity.release()
                    }

                    // 4. Normalizziamo i conteggi in frequenze [0,1]
                    val observationCount = motionHistory.size

                    accumulator.convertTo(
                        heatmap,
                        CvType.CV_32FC1,
                        1.0 / observationCount
                    )

                    values["motion_window_samples"] =
                        observationCount.toDouble()

                    // 5. Frequenza media di attività dell'intera immagine
                    values["motion_frequency_mean"] =
                        Core.mean(heatmap).`val`[0]

                    // 6. Area attiva in almeno metà delle osservazioni
                    val frequentMask = Mat()

                    try {
                        Imgproc.threshold(
                            heatmap,
                            frequentMask,
                            0.4999,
                            1.0,
                            Imgproc.THRESH_BINARY
                        )

                        values["motion_frequent_area_ratio"] =
                            Core.countNonZero(frequentMask) / pixelCount

                    } finally {
                        frequentMask.release()
                    }

                    // 7. Centroide pesato della heatmap
                    val heatMoments = Imgproc.moments(heatmap, false)

                    if (heatMoments.m00 > 1e-6) {
                        values["motion_heatmap_centroid_x"] =
                            (heatMoments.m10 / heatMoments.m00) /
                                    heatmap.cols()

                        values["motion_heatmap_centroid_y"] =
                            (heatMoments.m01 / heatMoments.m00) /
                                    heatmap.rows()
                    }

                    // 8. Attività media per ciascuna zona 3x3
                    val grid = ContentConfig.MOTION_GRID_SIZE

                    for (r in 0 until grid) {
                        for (c in 0 until grid) {

                            val x0 = c * heatmap.cols() / grid
                            val x1 = (c + 1) * heatmap.cols() / grid

                            val y0 = r * heatmap.rows() / grid
                            val y1 = (r + 1) * heatmap.rows() / grid

                            val region = heatmap.submat(
                                y0, y1, x0, x1
                            )

                            try {
                                values["motion_grid_${r}_${c}"] =
                                    Core.mean(region).`val`[0]
                            } finally {
                                region.release()
                            }
                        }
                    }
                }


                // 14. Sparse optical flow
                if (
                    ContentConfig.ENABLE_SPARSE_OPTICAL_FLOW
                ) {

                    val corners = MatOfPoint()
                    val before = MatOfPoint2f()
                    val after = MatOfPoint2f()
                    val status = MatOfByte()
                    val errors = MatOfFloat()

                    try {
                        timer.measure("corner_detection") {
                            Imgproc.goodFeaturesToTrack(
                                prev,
                                corners,
                                120,
                                0.01,
                                7.0
                            )

                            val points = corners.toArray()
                            before.fromArray(*points)

                            values["corner_count"] =
                                points.size.toDouble()
                        }

                        if (!before.empty()) {

                            timer.measure("sparse_optical_flow") {
                                Video.calcOpticalFlowPyrLK(
                                    prev,
                                    gray,
                                    before,
                                    after,
                                    status,
                                    errors
                                )
                            }

                            // 15. Statistiche optical flow

                            timer.measure("flow_statistics") {

                                val p0 = before.toArray()
                                val p1 = after.toArray()
                                val valid = status.toArray()

                                val dt = (
                                        (image.imageInfo.timestamp -
                                                previousTimestampNs) / 1e9
                                        ).coerceAtLeast(0.001)

                                // Punti che Lucas-Kanade ha tracciato
                                var tracked = 0

                                // Punti che superano la soglia di movimento
                                var moving = 0

                                var sumSpeed = 0.0
                                var sumSpeedSq = 0.0

                                val directionBins = IntArray(12)

                                val count = min(
                                    p0.size,
                                    min(p1.size, valid.size)
                                )

                                for (i in 0 until count) {

                                    // Escludiamo i tracking falliti
                                    if (valid[i].toInt() == 0) {
                                        continue
                                    }

                                    val dx = p1[i].x - p0[i].x
                                    val dy = p1[i].y - p0[i].y

                                    if (!dx.isFinite() || !dy.isFinite()) {
                                        continue
                                    }

                                    tracked++

                                    // Spostamento in pixel tra i due frame
                                    val displacement = hypot(dx, dy)

                                    // Escludiamo i micromovimenti
                                    if (
                                        displacement <
                                        ContentConfig.MIN_FLOW_DISPLACEMENT_PX
                                    ) {
                                        continue
                                    }

                                    // Da questo punto il movimento è significativo
                                    moving++

                                    // Velocità apparente in pixel al secondo
                                    val speed = displacement / dt

                                    sumSpeed += speed
                                    sumSpeedSq += speed * speed

                                    // Calcolo della direzione
                                    val angle =
                                        (atan2(dy, dx) + Math.PI) /
                                                (2.0 * Math.PI)

                                    val bin =
                                        (angle * 12.0)
                                            .toInt()
                                            .coerceIn(0, 11)

                                    directionBins[bin]++
                                }

                                // Affidabilità del tracking
                                values["tracked_points_ratio"] =
                                    tracked.toDouble() /
                                            p0.size.coerceAtLeast(1)

                                // Quantità di movimento significativo
                                values["moving_point_count"] =
                                    moving.toDouble()

                                values["moving_points_ratio"] =
                                    moving.toDouble() /
                                            tracked.coerceAtLeast(1)

                                // Magnitudine e variabilità dei soli vettori
                                // che superano la soglia
                                if (moving > 0) {

                                    val avgSpeed = sumSpeed / moving

                                    values["flow_mean_magnitude"] =
                                        avgSpeed

                                    values["flow_magnitude_std"] =
                                        sqrt(
                                            max(
                                                0.0,
                                                sumSpeedSq / moving -
                                                        avgSpeed * avgSpeed
                                            )
                                        )

                                } else {

                                    values["flow_mean_magnitude"] = 0.0
                                    values["flow_magnitude_std"] = 0.0
                                }

                                // L'entropia è significativa soltanto
                                // se abbiamo abbastanza vettori in movimento
                                if (
                                    moving >= ContentConfig.MIN_DIRECTION_VECTORS
                                ) {
                                    values["flow_direction_entropy"] =
                                        histogramEntropy(directionBins)
                                }
                            }

                        }
                    } finally {
                        corners.release()
                        before.release()
                        after.release()
                        status.release()
                        errors.release()
                    }
                }
            }

            // Conserviamo il frame per il confronto successivo
            previousGray?.release()
            previousGray = gray.clone()
            previousTimestampNs =
                image.imageInfo.timestamp

            return ContentSample(
                frameTimestampNs =
                    image.imageInfo.timestamp,
                inputWidth = image.width,
                inputHeight = image.height,
                processedWidth = gray.cols(),
                processedHeight = gray.rows(),
                timingsMs = timer.snapshot(),
                features = values.toMap()
            )

        } finally {
            listOf(
                grayOriginal, gray, gx, gy,
                magnitude, angles, laplace,
                mean, stddev, darkMask, brightMask,
                edgeMask, anglesMask, hist, diff,
                signedNow, signedPrev, signedDiff,
                motionMask
            ).forEach { it.release() }
        }
    }

    private fun entropyFromHist(hist: Mat): Double {
        if (hist.empty()) return 0.0

        val values = DoubleArray(hist.rows()) {
            hist.get(it, 0)?.get(0) ?: 0.0
        }

        val total = values.sum()
        if (total <= 0.0) return 0.0

        return -values.filter { it > 0.0 }.sumOf {
            val p = it / total
            p * ln(p)
        }
    }

    private fun histogramEntropy(
        counts: IntArray
    ): Double {
        val total = counts.sum().toDouble()
        if (total <= 0.0) return 0.0

        return -counts.filter { it > 0 }.sumOf {
            val p = it / total
            p * ln(p)
        }
    }
}

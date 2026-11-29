
package com.example.mimoai.content

import android.os.SystemClock

class ContentTiming {

    private val stageMs = linkedMapOf<String, Double>()

    inline fun <T> measure(
        stage: String,
        block: () -> T
    ): T {
        val start = SystemClock.elapsedRealtimeNanos()

        return try {
            block()
        } finally {
            val elapsed =
                (SystemClock.elapsedRealtimeNanos() - start) /
                        1_000_000.0

            add(stage, elapsed)
        }
    }

    @PublishedApi
    internal fun add(stage: String, ms: Double) {
        stageMs[stage] = (stageMs[stage] ?: 0.0) + ms
    }

    fun snapshot(): Map<String, Double> = stageMs.toMap()
}

data class ContentSample(
    val frameTimestampNs: Long,
    val inputWidth: Int,
    val inputHeight: Int,
    val processedWidth: Int,
    val processedHeight: Int,
    val timingsMs: Map<String, Double>,
    val features: Map<String, Double>
)

object ContentMetrics {

    val stages = listOf(
        "y_copy",
        "resize",
        "brightness_contrast",
        "exposure_clipping",
        "blur_laplacian",
        "sobel",
        "spatial_information",
        "edge_density",
        "gradient_orientation_entropy",
        "frame_difference",
        "temporal_information",
        "motion_mask",
        "motion_heatmap",
        "corner_detection",
        "sparse_optical_flow",
        "flow_statistics",
        "total"
    )


    val features = listOf(
        "brightness",
        "contrast_std",
        "dark_fraction",
        "bright_fraction",
        "blur_variance",
        "spatial_information",
        "edge_density",
        "gradient_orientation_entropy",

        // Temporal features
        "temporal_information",
        "mean_abs_frame_diff",
        "motion_area_ratio",
        "motion_centroid_x",
        "motion_centroid_y",

        // Progressive motion heatmap
        "motion_window_samples",
        "motion_frequency_mean",
        "motion_frequent_area_ratio",
        "motion_heatmap_centroid_x",
        "motion_heatmap_centroid_y",

        // Sparse optical flow
        "corner_count",
        "tracked_points_ratio",
        "moving_point_count",
        "moving_points_ratio",
        "flow_mean_magnitude",
        "flow_magnitude_std",
        "flow_direction_entropy"
    ) + (0 until ContentConfig.MOTION_GRID_SIZE).flatMap { r ->
        (0 until ContentConfig.MOTION_GRID_SIZE).map { c ->
            "motion_grid_${r}_${c}"
        }
    }

}

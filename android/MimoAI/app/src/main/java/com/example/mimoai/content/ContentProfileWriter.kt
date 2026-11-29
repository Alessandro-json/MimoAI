
package com.example.mimoai.content

import android.content.Context
import java.io.File
import java.util.Locale
import kotlin.math.ceil

data class ContentReport(
    val frameCount: Int,
    val csv: File,
    val summary: File,
    val meanTotalMs: Double,
    val p95TotalMs: Double
)

object ContentProfileWriter {

    fun save(
        context: Context,
        samples: List<ContentSample>
    ): ContentReport {

        val dir = File(
            context.getExternalFilesDir(null)
                ?: context.filesDir,
            "content_profiles"
        )

        check(dir.exists() || dir.mkdirs())

        val prefix =
            "content_${System.currentTimeMillis()}"

        val csv = File(dir, "$prefix.csv")
        val summary =
            File(dir, "${prefix}_summary.txt")

        val firstTimestamp =
            samples.first().frameTimestampNs

        // Una riga per ogni frame analizzato
        csv.bufferedWriter().use { writer ->

            val columns = listOf(
                "sample",
                "elapsed_camera_ms",
                "input_width",
                "input_height",
                "processed_width",
                "processed_height"
            ) +
                    ContentMetrics.stages.map {
                        "t_${it}_ms"
                    } +
                    ContentMetrics.features

            writer.appendLine(
                columns.joinToString(",")
            )

            samples.forEachIndexed { index, sample ->

                val row = mutableListOf<String>()

                row += index.toString()
                row += format(
                    (sample.frameTimestampNs -
                            firstTimestamp) / 1e6
                )
                row += sample.inputWidth.toString()
                row += sample.inputHeight.toString()
                row += sample.processedWidth.toString()
                row += sample.processedHeight.toString()

                for (stage in ContentMetrics.stages) {
                    row += sample.timingsMs[stage]
                        ?.let(::format) ?: ""
                }

                for (feature in ContentMetrics.features) {
                    row += sample.features[feature]
                        ?.let(::format) ?: ""
                }

                writer.appendLine(
                    row.joinToString(",")
                )
            }
        }

        val totals = samples.mapNotNull {
            it.timingsMs["total"]
        }

        val lines = mutableListOf<String>()

        lines += "MimoAI Content Block Benchmark"
        lines += "Frame analizzati: ${samples.size}"
        lines += "Tempi in millisecondi (wall-clock)"
        lines += ""
        lines += "STAGE | COUNT | MEAN | MEDIAN | P95"

        for (stage in ContentMetrics.stages) {

            val values = samples.mapNotNull {
                it.timingsMs[stage]
            }

            if (values.isEmpty()) continue

            lines += String.format(
                Locale.US,
                "%s | %d | %.3f | %.3f | %.3f",
                stage,
                values.size,
                values.average(),
                percentile(values, 0.50),
                percentile(values, 0.95)
            )
        }

        summary.writeText(
            lines.joinToString("\n") + "\n"
        )

        return ContentReport(
            frameCount = samples.size,
            csv = csv,
            summary = summary,
            meanTotalMs =
                if (totals.isEmpty()) 0.0
                else totals.average(),
            p95TotalMs = percentile(totals, 0.95)
        )
    }

    private fun percentile(
        values: List<Double>,
        q: Double
    ): Double {
        if (values.isEmpty()) return 0.0

        val sorted = values.sorted()
        val index = (
                ceil(q * sorted.size).toInt() - 1
                ).coerceIn(0, sorted.lastIndex)

        return sorted[index]
    }

    private fun format(value: Double): String =
        String.format(Locale.US, "%.5f", value)
}

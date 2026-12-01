package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.TelemetryMonoFontFamily
import java.util.Locale

data class WaveformTrace(
    val label: String,
    val color: Color,
    val samples: List<Float>,
    val visible: Boolean = true
)

/**
 * Multi-channel real-time oscilloscope waveform canvas for 50 Hz sensor streams.
 */
@Composable
fun TelemetryWaveformCanvas(
    traces: List<WaveformTrace>,
    yMin: Float,
    yMax: Float,
    unitSuffix: String,
    emptyMessage: String,
    modifier: Modifier = Modifier,
    height: Dp = 172.dp,
    capacity: Int = 150
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val zeroLineColor = MaterialTheme.colorScheme.outline
    val surfaceBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val hasData = traces.any { it.visible && it.samples.size >= 2 }

    val safeMin = if (yMax - yMin < 0.001f) yMin - 1f else yMin
    val safeMax = if (yMax - yMin < 0.001f) yMax + 1f else yMax
    val midVal = (safeMin + safeMax) / 2f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceBg)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        if (!hasData) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                // Y-axis tick labels
                Column(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .height(height - 16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = formatAxisTick(safeMax, unitSuffix),
                        fontFamily = TelemetryMonoFontFamily,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatAxisTick(midVal, unitSuffix),
                        fontFamily = TelemetryMonoFontFamily,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatAxisTick(safeMin, unitSuffix),
                        fontFamily = TelemetryMonoFontFamily,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    val w = size.width
                    val h = size.height
                    val range = safeMax - safeMin
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    // Horizontal grid lines (0%, 25%, 50%, 75%, 100%)
                    for (step in 0..4) {
                        val y = h * (step / 4f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f,
                            pathEffect = if (step == 0 || step == 4) null else dash
                        )
                    }

                    // Highlight 0 line when bipolar
                    if (safeMin < 0f && safeMax > 0f) {
                        val zeroY = h - ((0f - safeMin) / range) * h
                        drawLine(
                            color = zeroLineColor,
                            start = Offset(0f, zeroY),
                            end = Offset(w, zeroY),
                            strokeWidth = 1.4f
                        )
                    }

                    // Draw each visible trace right-aligned to the newest sample
                    traces.forEach { trace ->
                        if (!trace.visible || trace.samples.size < 2) return@forEach
                        val samples = trace.samples
                        val count = samples.size
                        val stepX = w / (capacity - 1).coerceAtLeast(1)
                        val startX = w - (count - 1) * stepX
                        val path = Path()
                        samples.forEachIndexed { idx, value ->
                            val x = startX + idx * stepX
                            val norm = ((value - safeMin) / range).coerceIn(0f, 1f)
                            val y = h - norm * h
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = trace.color,
                            style = Stroke(
                                width = 2.4f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }
    }
}

private fun formatAxisTick(value: Float, unit: String): String {
    val num = if (kotlin.math.abs(value) >= 100f || value == 0f) {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.1f", value)
    }
    return "$num$unit"
}

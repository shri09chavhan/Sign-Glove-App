package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.TelemetryColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive robotic glove diagram rendered on Compose Canvas.
 * Visually articulates all 5 fingers based on normalized flex bend [0f..1f]
 * and renders glowing hardware nodes for IMU1 (0x68 dorsum) and IMU2 (0x69 wrist).
 */
@Composable
fun HandFlexVisualizer(
    normalizedBends: List<Float>,
    imu1Ok: Boolean,
    imu2Ok: Boolean,
    isStreaming: Boolean,
    contentDesc: String,
    modifier: Modifier = Modifier
) {
    val animatedBends = List(5) { idx ->
        val target = normalizedBends.getOrElse(idx) { 0f }.coerceIn(0f, 1f)
        val animated by animateFloatAsState(
            targetValue = target,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "finger_bend_$idx"
        )
        animated
    }

    val palmFill = MaterialTheme.colorScheme.surfaceContainerHigh
    val palmStroke = MaterialTheme.colorScheme.outline
    val primaryGlow = MaterialTheme.colorScheme.primary
    val imuOkColor = MaterialTheme.colorScheme.secondary
    val imuFaultColor = MaterialTheme.colorScheme.error
    val idleNodeColor = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(212.dp)
            .semantics { contentDescription = contentDesc }
    ) {
        val cx = size.width * 0.5f
        val baseY = size.height * 0.84f
        val scale = minOf(size.width / 320f, size.height / 210f)

        // Subtle radial telemetry halo behind hand
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = if (isStreaming) 0.16f else 0.06f),
                    Color.Transparent
                ),
                center = Offset(cx, size.height * 0.50f),
                radius = 128f * scale
            ),
            radius = 128f * scale,
            center = Offset(cx, size.height * 0.50f)
        )

        // Wrist cuff (IMU2 0x69 site)
        val wristW = 68f * scale
        val wristH = 28f * scale
        val wristTopLeft = Offset(cx - wristW / 2f, baseY - 10f * scale)
        drawRoundRect(
            color = palmFill,
            topLeft = wristTopLeft,
            size = Size(wristW, wristH),
            cornerRadius = CornerRadius(8f * scale, 8f * scale)
        )
        drawRoundRect(
            color = palmStroke,
            topLeft = wristTopLeft,
            size = Size(wristW, wristH),
            cornerRadius = CornerRadius(8f * scale, 8f * scale),
            style = Stroke(width = 1.6f * scale)
        )

        // Palm pentagon/trapezoid silhouette
        val palmPath = Path().apply {
            moveTo(cx - 34f * scale, baseY - 8f * scale)
            lineTo(cx - 48f * scale, baseY - 46f * scale)
            lineTo(cx - 40f * scale, baseY - 90f * scale)
            lineTo(cx + 42f * scale, baseY - 82f * scale)
            lineTo(cx + 38f * scale, baseY - 36f * scale)
            lineTo(cx + 34f * scale, baseY - 8f * scale)
            close()
        }
        drawPath(path = palmPath, color = palmFill)
        drawPath(
            path = palmPath,
            color = palmStroke,
            style = Stroke(width = 1.8f * scale, join = StrokeJoin.Round)
        )

        // 5 Finger kinematic chains: Thumb (0), Index (1), Middle (2), Ring (3), Pinky (4)
        val fingerSpecs = listOf(
            FingerSpec(
                base = Offset(cx - 46f * scale, baseY - 44f * scale),
                baseAngleDeg = -132f,
                len1 = 30f * scale,
                len2 = 25f * scale,
                width = 12.5f * scale,
                color = TelemetryColors.FlexThumb
            ),
            FingerSpec(
                base = Offset(cx - 34f * scale, baseY - 88f * scale),
                baseAngleDeg = -98f,
                len1 = 42f * scale,
                len2 = 34f * scale,
                width = 11.5f * scale,
                color = TelemetryColors.FlexIndex
            ),
            FingerSpec(
                base = Offset(cx - 10f * scale, baseY - 91f * scale),
                baseAngleDeg = -90f,
                len1 = 47f * scale,
                len2 = 37f * scale,
                width = 12f * scale,
                color = TelemetryColors.FlexMiddle
            ),
            FingerSpec(
                base = Offset(cx + 15f * scale, baseY - 88f * scale),
                baseAngleDeg = -82f,
                len1 = 42f * scale,
                len2 = 34f * scale,
                width = 11.5f * scale,
                color = TelemetryColors.FlexRing
            ),
            FingerSpec(
                base = Offset(cx + 38f * scale, baseY - 80f * scale),
                baseAngleDeg = -72f,
                len1 = 34f * scale,
                len2 = 27f * scale,
                width = 10.5f * scale,
                color = TelemetryColors.FlexPinky
            )
        )

        fingerSpecs.forEachIndexed { idx, spec ->
            drawArticulatedFinger(
                spec = spec,
                bend = animatedBends[idx],
                shellColor = palmFill,
                outlineColor = palmStroke,
                scale = scale
            )
        }

        // IMU1 (0x68) dorsal hand chip indicator
        val imu1Center = Offset(cx, baseY - 50f * scale)
        val imu1Color = when {
            !isStreaming && !imu1Ok -> idleNodeColor
            imu1Ok -> imuOkColor
            else -> imuFaultColor
        }
        drawImuChip(center = imu1Center, color = imu1Color, scale = scale)

        // IMU2 (0x69) wrist chip indicator
        val imu2Center = Offset(cx, baseY + 4f * scale)
        val imu2Color = when {
            !isStreaming && !imu2Ok -> idleNodeColor
            imu2Ok -> imuOkColor
            else -> imuFaultColor
        }
        drawImuChip(center = imu2Center, color = imu2Color, scale = scale)
    }
}

private data class FingerSpec(
    val base: Offset,
    val baseAngleDeg: Float,
    val len1: Float,
    val len2: Float,
    val width: Float,
    val color: Color
)

private fun DrawScope.drawArticulatedFinger(
    spec: FingerSpec,
    bend: Float,
    shellColor: Color,
    outlineColor: Color,
    scale: Float
) {
    // Foreshorten + curl slightly inward as bend increases from 0 -> 1
    val rad1 = Math.toRadians(spec.baseAngleDeg.toDouble())
    val seg1Len = spec.len1 * (1f - 0.28f * bend)
    val mid = Offset(
        x = spec.base.x + (cos(rad1) * seg1Len).toFloat(),
        y = spec.base.y + (sin(rad1) * seg1Len).toFloat()
    )

    val curlDeg = if (spec.baseAngleDeg < -110f) bend * 38f else bend * 22f
    val rad2 = Math.toRadians((spec.baseAngleDeg + curlDeg).toDouble())
    val seg2Len = spec.len2 * (1f - 0.50f * bend)
    val tip = Offset(
        x = mid.x + (cos(rad2) * seg2Len).toFloat(),
        y = mid.y + (sin(rad2) * seg2Len).toFloat()
    )

    // Outer glove finger silhouette
    drawLine(
        color = outlineColor,
        start = spec.base,
        end = mid,
        strokeWidth = spec.width + 2.4f * scale,
        cap = StrokeCap.Round
    )
    drawLine(
        color = outlineColor,
        start = mid,
        end = tip,
        strokeWidth = spec.width * 0.9f + 2.4f * scale,
        cap = StrokeCap.Round
    )
    drawLine(
        color = shellColor,
        start = spec.base,
        end = mid,
        strokeWidth = spec.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = shellColor,
        start = mid,
        end = tip,
        strokeWidth = spec.width * 0.9f,
        cap = StrokeCap.Round
    )

    // Flex sensor glowing trace
    val traceAlpha = 0.35f + 0.65f * bend
    val traceWidth = (3.2f + 2.0f * bend) * scale
    drawLine(
        color = spec.color.copy(alpha = traceAlpha),
        start = spec.base,
        end = mid,
        strokeWidth = traceWidth,
        cap = StrokeCap.Round
    )
    drawLine(
        color = spec.color.copy(alpha = traceAlpha),
        start = mid,
        end = tip,
        strokeWidth = traceWidth * 0.85f,
        cap = StrokeCap.Round
    )

    // Knuckle + fingertip telemetry dots
    drawCircle(
        color = spec.color.copy(alpha = 0.85f),
        radius = 3.2f * scale,
        center = mid
    )
    drawCircle(
        color = spec.color,
        radius = (3.6f + 1.5f * bend) * scale,
        center = tip
    )
}

private fun DrawScope.drawImuChip(center: Offset, color: Color, scale: Float) {
    val boxSize = 18f * scale
    val topLeft = Offset(center.x - boxSize / 2f, center.y - boxSize / 2f)
    drawRoundRect(
        color = color.copy(alpha = 0.18f),
        topLeft = Offset(topLeft.x - 3f * scale, topLeft.y - 3f * scale),
        size = Size(boxSize + 6f * scale, boxSize + 6f * scale),
        cornerRadius = CornerRadius(6f * scale, 6f * scale)
    )
    drawRoundRect(
        color = color,
        topLeft = topLeft,
        size = Size(boxSize, boxSize),
        cornerRadius = CornerRadius(4f * scale, 4f * scale),
        style = Stroke(width = 1.8f * scale)
    )
    drawCircle(
        color = color,
        radius = 3.2f * scale,
        center = center
    )
}

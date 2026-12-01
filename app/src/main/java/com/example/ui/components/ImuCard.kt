package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ble.ImuReading
import com.example.ui.theme.TelemetryColors
import com.example.ui.theme.TelemetryMonoFontFamily
import java.util.Locale

@Composable
fun ImuTelemetryCard(
    title: String,
    subtitle: String,
    i2cAddress: String,
    reading: ImuReading?,
    isHealthy: Boolean?,
    showRawLsb: Boolean,
    modifier: Modifier = Modifier
) {
    val statusColor = when (isHealthy) {
        true -> MaterialTheme.colorScheme.secondary
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusText = when (isHealthy) {
        true -> "$i2cAddress OK"
        false -> "$i2cAddress FAULT"
        null -> "$i2cAddress IDLE"
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(statusColor.copy(alpha = 0.14f))
                        .border(1.dp, statusColor.copy(alpha = 0.4f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ImuAttitudeDial(
                    pitchDeg = reading?.pitchDeg ?: 0f,
                    rollDeg = reading?.rollDeg ?: 0f,
                    active = reading != null && isHealthy != false,
                    modifier = Modifier.size(84.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AxisGroupRow(
                        groupLabel = if (showRawLsb) "ACCEL (RAW LSB)" else "ACCEL (±4g)",
                        xVal = reading?.let {
                            if (showRawLsb) it.axRaw.toString() else fmtSigned(it.axG, 2)
                        } ?: "—",
                        yVal = reading?.let {
                            if (showRawLsb) it.ayRaw.toString() else fmtSigned(it.ayG, 2)
                        } ?: "—",
                        zVal = reading?.let {
                            if (showRawLsb) it.azRaw.toString() else fmtSigned(it.azG, 2)
                        } ?: "—"
                    )

                    AxisGroupRow(
                        groupLabel = if (showRawLsb) "GYRO (RAW LSB)" else "GYRO (±500°/s)",
                        xVal = reading?.let {
                            if (showRawLsb) it.gxRaw.toString() else fmtSigned(it.gxDps, 1)
                        } ?: "—",
                        yVal = reading?.let {
                            if (showRawLsb) it.gyRaw.toString() else fmtSigned(it.gyDps, 1)
                        } ?: "—",
                        zVal = reading?.let {
                            if (showRawLsb) it.gzRaw.toString() else fmtSigned(it.gzDps, 1)
                        } ?: "—"
                    )
                }
            }

            if (reading != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "PITCH ${fmtSigned(reading.pitchDeg, 1)}°",
                        fontFamily = TelemetryMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "ROLL ${fmtSigned(reading.rollDeg, 1)}°",
                        fontFamily = TelemetryMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "|A| ${String.format(Locale.US, "%.2f", reading.accelMagnitudeG)}g",
                        fontFamily = TelemetryMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun AxisGroupRow(
    groupLabel: String,
    xVal: String,
    yVal: String,
    zVal: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = groupLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AxisPill("X", xVal, TelemetryColors.AxisX, Modifier.weight(1f))
            AxisPill("Y", yVal, TelemetryColors.AxisY, Modifier.weight(1f))
            AxisPill("Z", zVal, TelemetryColors.AxisZ, Modifier.weight(1f))
        }
    }
}

@Composable
private fun AxisPill(
    axis: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = axis,
            fontFamily = TelemetryMonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        Text(
            text = value,
            fontFamily = TelemetryMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun ImuAttitudeDial(
    pitchDeg: Float,
    rollDeg: Float,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val ringColor = MaterialTheme.colorScheme.outline
    val horizonColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val accentDot = MaterialTheme.colorScheme.tertiary
    val desc = stringResource(R.string.cd_imu_horizon)

    Canvas(
        modifier = modifier.semantics { contentDescription = desc }
    ) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        drawCircle(color = bgColor, radius = radius, center = center)
        drawCircle(
            color = ringColor,
            radius = radius - 1.5f,
            center = center,
            style = Stroke(width = 2f)
        )

        // Crosshair ticks
        val tickLen = radius * 0.16f
        drawLine(ringColor, Offset(center.x, 3f), Offset(center.x, 3f + tickLen), strokeWidth = 1.5f)
        drawLine(ringColor, Offset(center.x, size.height - 3f), Offset(center.x, size.height - 3f - tickLen), strokeWidth = 1.5f)
        drawLine(ringColor, Offset(3f, center.y), Offset(3f + tickLen, center.y), strokeWidth = 1.5f)
        drawLine(ringColor, Offset(size.width - 3f, center.y), Offset(size.width - 3f - tickLen, center.y), strokeWidth = 1.5f)

        // Pitch vertical shift clamped inside dial
        val pitchOffset = (pitchDeg.coerceIn(-60f, 60f) / 60f) * (radius * 0.45f)

        rotate(degrees = -rollDeg.coerceIn(-180f, 180f), pivot = center) {
            val lineHalf = radius * 0.68f
            drawLine(
                color = horizonColor,
                start = Offset(center.x - lineHalf, center.y + pitchOffset),
                end = Offset(center.x + lineHalf, center.y + pitchOffset),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
            // Small nose vector perpendicular to horizon
            drawLine(
                color = horizonColor.copy(alpha = 0.7f),
                start = Offset(center.x, center.y + pitchOffset),
                end = Offset(center.x, center.y + pitchOffset - radius * 0.24f),
                strokeWidth = 2.2f,
                cap = StrokeCap.Round
            )
        }

        // Fixed center aircraft/glove reticle dot
        drawCircle(color = accentDot, radius = 3.5f, center = center)
    }
}

private fun fmtSigned(value: Float, decimals: Int): String =
    String.format(Locale.US, "%+.${decimals}f", value)

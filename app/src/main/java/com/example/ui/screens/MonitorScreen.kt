package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ble.BleConnectionState
import com.example.ble.SignGloveContract
import com.example.ui.SignGloveUiState
import com.example.ui.components.HandFlexVisualizer
import com.example.ui.components.ImuTelemetryCard
import com.example.ui.theme.TelemetryColors
import com.example.ui.theme.TelemetryMonoFontFamily
import java.util.Locale

@Composable
fun MonitorScreen(
    state: SignGloveUiState,
    onOpenScannerAndScan: () -> Unit,
    onStartStream: () -> Unit,
    onStopStream: () -> Unit,
    onDisconnect: () -> Unit,
    onToggleRawLsb: () -> Unit,
    onCaptureFlat: () -> Unit,
    onCaptureBent: () -> Unit,
    onResetCalibration: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sensor = state.latestSensor
    val status = state.latestStatus
    val normalizedBends = List(5) { idx ->
        val mv = sensor?.flexMv?.getOrNull(idx) ?: 0
        if (sensor == null) 0f else state.flexCalibration.normalizedBend(idx, mv)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "connection_hero") {
                ConnectionControlCard(
                    state = state,
                    onOpenScannerAndScan = onOpenScannerAndScan,
                    onStartStream = onStartStream,
                    onStopStream = onStopStream,
                    onDisconnect = onDisconnect
                )
            }

            item(key = "flex_card") {
                FlexSensorsCard(
                    state = state,
                    normalizedBends = normalizedBends,
                    onCaptureFlat = onCaptureFlat,
                    onCaptureBent = onCaptureBent,
                    onResetCalibration = onResetCalibration
                )
            }

            item(key = "imu_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Dual MPU6050 IMUs",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "I2C 400 kHz · ±4g accel · ±500°/s gyro · DLPF 21 Hz",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    FilterChip(
                        selected = state.showRawLsb,
                        onClick = onToggleRawLsb,
                        label = {
                            Text(
                                text = if (state.showRawLsb) "Raw LSB" else "g / °/s",
                                fontFamily = TelemetryMonoFontFamily,
                                fontSize = 11.sp
                            )
                        },
                        modifier = Modifier.testTag("toggle_raw_lsb_chip")
                    )
                }
            }

            item(key = "imu_cards") {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val sideBySide = maxWidth >= 620.dp
                    if (sideBySide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ImuTelemetryCard(
                                title = "IMU 1 · Hand",
                                subtitle = "Dorsal orientation",
                                i2cAddress = "0x68",
                                reading = sensor?.imu1,
                                isHealthy = status?.imu1Ok,
                                showRawLsb = state.showRawLsb,
                                modifier = Modifier.weight(1f)
                            )
                            ImuTelemetryCard(
                                title = "IMU 2 · Wrist",
                                subtitle = "Forearm reference",
                                i2cAddress = "0x69",
                                reading = sensor?.imu2,
                                isHealthy = status?.imu2Ok,
                                showRawLsb = state.showRawLsb,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ImuTelemetryCard(
                                title = "IMU 1 · Hand",
                                subtitle = "Dorsal orientation",
                                i2cAddress = "0x68",
                                reading = sensor?.imu1,
                                isHealthy = status?.imu1Ok,
                                showRawLsb = state.showRawLsb
                            )
                            ImuTelemetryCard(
                                title = "IMU 2 · Wrist",
                                subtitle = "Forearm reference",
                                i2cAddress = "0x69",
                                reading = sensor?.imu2,
                                isHealthy = status?.imu2Ok,
                                showRawLsb = state.showRawLsb
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ConnectionControlCard(
    state: SignGloveUiState,
    onOpenScannerAndScan: () -> Unit,
    onStartStream: () -> Unit,
    onStopStream: () -> Unit,
    onDisconnect: () -> Unit
) {
    val accent = when {
        state.isStreaming -> MaterialTheme.colorScheme.secondary
        state.isConnected -> MaterialTheme.colorScheme.primary
        state.connectionState != BleConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = accent.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.large
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        when (state.connectionState) {
                            BleConnectionState.CONNECTING,
                            BleConnectionState.DISCOVERING_SERVICES -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.4.dp,
                                    color = accent
                                )
                            }

                            BleConnectionState.CONNECTED -> {
                                Icon(
                                    imageVector = Icons.Filled.BluetoothConnected,
                                    contentDescription = stringResource(R.string.cd_bluetooth_icon),
                                    tint = accent
                                )
                            }

                            BleConnectionState.DISCONNECTED -> {
                                Icon(
                                    imageVector = Icons.Filled.BluetoothDisabled,
                                    contentDescription = stringResource(R.string.cd_bluetooth_icon),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Column {
                        Text(
                            text = state.connectedDeviceName ?: "SignGlove Not Connected",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when (state.connectionState) {
                                BleConnectionState.DISCONNECTED ->
                                    "ESP32-C3 Contract C1.0 · 5 Flex + 2 MPU6050"
                                BleConnectionState.CONNECTING ->
                                    "Establishing BLE GATT link..."
                                BleConnectionState.DISCOVERING_SERVICES ->
                                    "Negotiating MTU 247 & C1.0 services..."
                                BleConnectionState.CONNECTED -> {
                                    val mode = state.latestStatus?.modeLabel ?: "READY"
                                    val fw = state.latestStatus?.firmwareVersion ?: "C1.0"
                                    "$mode · FW $fw · MTU ${state.linkMetrics.negotiatedMtu}"
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (state.isConnected) {
                // Live Link Metrics Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricChip(
                        label = "RATE",
                        value = "${String.format(Locale.US, "%.0f", state.linkMetrics.packetRateHz)} Hz",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricChip(
                        label = "SEQ",
                        value = state.linkMetrics.lastSeq?.let { "#$it" } ?: "—",
                        accent = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    MetricChip(
                        label = "LOST",
                        value = state.linkMetrics.droppedPackets.toString(),
                        accent = if (state.linkMetrics.droppedPackets > 0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier.weight(1f)
                    )
                    MetricChip(
                        label = "RSSI",
                        value = state.linkMetrics.rssiDbm?.let { "$it dBm" } ?: "—",
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Stream Control Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.isStreaming) {
                        Button(
                            onClick = onStopStream,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("stop_stream_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_stop_stream))
                        }
                    } else {
                        Button(
                            onClick = onStartStream,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("start_stream_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_start_stream))
                        }
                    }

                    OutlinedButton(
                        onClick = onDisconnect,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("disconnect_button")
                    ) {
                        Text(stringResource(R.string.action_disconnect))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onOpenScannerAndScan,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("scan_for_glove_button")
                    ) {
                        Icon(Icons.Filled.BluetoothSearching, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scan & Connect SignGlove")
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.sp
        )
        Text(
            text = value,
            fontFamily = TelemetryMonoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun FlexSensorsCard(
    state: SignGloveUiState,
    normalizedBends: List<Float>,
    onCaptureFlat: () -> Unit,
    onCaptureBent: () -> Unit,
    onResetCalibration: () -> Unit
) {
    val sensor = state.latestSensor
    val cal = state.flexCalibration
    val isCalibrated = cal.hasFlatCapture || cal.hasBentCapture

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "5-Channel Flex Array",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "ESP32-C3 12-bit ADC · GPIO 0–4 · 11 dB attenuation",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isCalibrated) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isCalibrated) "CALIBRATED" else "0–3300 mV",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCalibrated) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HandFlexVisualizer(
                normalizedBends = normalizedBends,
                imu1Ok = state.latestStatus?.imu1Ok == true,
                imu2Ok = state.latestStatus?.imu2Ok == true,
                isStreaming = state.isStreaming,
                contentDesc = stringResource(R.string.cd_hand_visualizer)
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in 0 until 5) {
                    val mv = sensor?.flexMv?.getOrNull(i)
                    val bend = normalizedBends[i]
                    val color = TelemetryColors.FlexChannels[i]
                    FlexChannelRow(
                        fingerName = SignGloveContract.FINGER_LABELS[i],
                        pinLabel = SignGloveContract.FINGER_PINS[i],
                        millivolts = mv,
                        normalized = bend,
                        accent = color
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Quick Calibration Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onCaptureFlat,
                    enabled = sensor != null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("capture_flat_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Flat 0%", maxLines = 1)
                }

                FilledTonalButton(
                    onClick = onCaptureBent,
                    enabled = sensor != null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("capture_bent_button")
                ) {
                    Text("Fist 100%", maxLines = 1)
                }

                TextButton(
                    onClick = onResetCalibration,
                    enabled = isCalibrated,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("reset_calibration_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Reset")
                }
            }
        }
    }
}

@Composable
private fun FlexChannelRow(
    fingerName: String,
    pinLabel: String,
    millivolts: Int?,
    normalized: Float,
    accent: Color
) {
    val pct = (normalized * 100f).toInt().coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = fingerName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = pinLabel,
                    fontFamily = TelemetryMonoFontFamily,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = millivolts?.let { "$it mV" } ?: "— mV",
                    fontFamily = TelemetryMonoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (millivolts != null) "$pct%" else "—%",
                    fontFamily = TelemetryMonoFontFamily,
                    fontSize = 11.sp,
                    color = accent,
                    modifier = Modifier.width(36.dp)
                )
            }
        }

        // Custom sleek progress meter track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = normalized.coerceIn(0.01f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(accent.copy(alpha = 0.65f), accent)
                        )
                    )
            )
        }
    }
}

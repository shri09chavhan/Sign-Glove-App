package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ble.BleConnectionState
import com.example.ble.DiscoveredDevice
import com.example.ble.SignGloveContract
import com.example.ui.SignGloveUiState
import com.example.ui.theme.TelemetryMonoFontFamily
import java.util.Locale

@Composable
fun DeviceScreen(
    state: SignGloveUiState,
    onRequestPermissions: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onToggleFilterSignGloveOnly: () -> Unit,
    onConnect: (DiscoveredDevice) -> Unit,
    onDisconnect: () -> Unit,
    onStartStream: () -> Unit,
    onStopStream: () -> Unit,
    onPollStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleDevices = state.filteredDevices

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
            // Readiness / Permission Guard Card
            if (!state.bluetoothSupported || !state.hasPermissions || !state.bluetoothEnabled) {
                item(key = "readiness_banner") {
                    BluetoothReadinessCard(
                        bluetoothSupported = state.bluetoothSupported,
                        hasPermissions = state.hasPermissions,
                        bluetoothEnabled = state.bluetoothEnabled,
                        onRequestPermissions = onRequestPermissions,
                        onRequestEnableBluetooth = onRequestEnableBluetooth
                    )
                }
            }

            // BLE Scanner Card
            item(key = "scanner_header") {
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "BLE Glove Scanner",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Looks for SignGlove-XXXX or service 7d5a0001",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (state.isScanning) {
                                OutlinedButton(
                                    onClick = onStopScan,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("stop_scan_button")
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_stop_scan))
                                }
                            } else {
                                Button(
                                    onClick = {
                                        if (!state.hasPermissions) {
                                            onRequestPermissions()
                                        } else if (!state.bluetoothEnabled) {
                                            onRequestEnableBluetooth()
                                        } else {
                                            onStartScan()
                                        }
                                    },
                                    enabled = state.bluetoothSupported,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("start_scan_button")
                                ) {
                                    Icon(Icons.Filled.BluetoothSearching, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_scan))
                                }
                            }
                        }

                        if (state.isScanning) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(50))
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Show SignGlove C1.0 devices only",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Switch(
                                checked = state.filterSignGloveOnly,
                                onCheckedChange = { onToggleFilterSignGloveOnly() },
                                modifier = Modifier.testTag("filter_signglove_switch")
                            )
                        }
                    }
                }
            }

            // Discovered Devices List
            if (visibleDevices.isEmpty()) {
                item(key = "empty_devices") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bluetooth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = if (state.isScanning) {
                                    "Searching for SignGlove-XXXX nearby..."
                                } else {
                                    "No SignGlove peripherals listed"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Power on your ESP32-C3 SuperMini and tap Scan. Toggle off the C1.0 filter if you want to inspect all nearby BLE devices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(visibleDevices, key = { it.address }) { device ->
                    val isThisConnected = state.connectedDeviceAddress == device.address &&
                        state.connectionState != BleConnectionState.DISCONNECTED
                    DiscoveredDeviceCard(
                        device = device,
                        isConnectedOrConnecting = isThisConnected,
                        onConnect = { onConnect(device) },
                        onDisconnect = onDisconnect
                    )
                }
            }

            // Firmware & Link Diagnostics Card
            item(key = "firmware_status_card") {
                FirmwareStatusCard(
                    state = state,
                    onStartStream = onStartStream,
                    onStopStream = onStopStream,
                    onPollStatus = onPollStatus
                )
            }

            // Raw Hex & C1.0 Contract Inspector
            item(key = "packet_inspector_card") {
                ContractPacketInspectorCard(state = state)
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun BluetoothReadinessCard(
    bluetoothSupported: Boolean,
    hasPermissions: Boolean,
    bluetoothEnabled: Boolean,
    onRequestPermissions: () -> Unit,
    onRequestEnableBluetooth: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (!bluetoothSupported) Icons.Filled.BluetoothDisabled else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = when {
                        !bluetoothSupported -> "Bluetooth LE Not Supported"
                        !hasPermissions -> "Bluetooth Permissions Needed"
                        else -> "Bluetooth Is Turned Off"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }

            Text(
                text = when {
                    !bluetoothSupported -> "This device does not expose a Bluetooth Low Energy radio."
                    !hasPermissions -> "Allow Bluetooth scan and connect access to discover and stream telemetry from your ESP32-C3 SignGlove."
                    else -> "Turn on Bluetooth so the app can discover SignGlove-XXXX."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )

            if (bluetoothSupported && !hasPermissions) {
                Button(
                    onClick = onRequestPermissions,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("grant_ble_permissions_button")
                ) {
                    Text(stringResource(R.string.action_grant_permissions))
                }
            } else if (bluetoothSupported && !bluetoothEnabled) {
                Button(
                    onClick = onRequestEnableBluetooth,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("enable_bluetooth_button")
                ) {
                    Text(stringResource(R.string.action_enable_bluetooth))
                }
            }
        }
    }
}

@Composable
private fun DiscoveredDeviceCard(
    device: DiscoveredDevice,
    isConnectedOrConnecting: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (device.isLikelySignGlove) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = MaterialTheme.shapes.medium
            ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (device.advertisesSignGloveService) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "C1.0",
                                fontFamily = TelemetryMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = device.address,
                        fontFamily = TelemetryMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.SignalCellularAlt,
                            contentDescription = stringResource(R.string.cd_signal_strength),
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "${device.rssi} dBm",
                            fontFamily = TelemetryMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isConnectedOrConnecting) {
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("disconnect_device_button")
                ) {
                    Text(stringResource(R.string.action_disconnect))
                }
            } else {
                FilledTonalButton(
                    onClick = onConnect,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("connect_device_button")
                ) {
                    Text(stringResource(R.string.action_connect))
                }
            }
        }
    }
}

@Composable
private fun FirmwareStatusCard(
    state: SignGloveUiState,
    onStartStream: () -> Unit,
    onStopStream: () -> Unit,
    onPollStatus: () -> Unit
) {
    val status = state.latestStatus
    val metrics = state.linkMetrics

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeveloperBoard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Hardware & StatusPacket (11 B)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            DiagnosticRow("Firmware", status?.firmwareVersion ?: "—")
            DiagnosticRow("Mode", status?.modeLabel ?: "—")
            DiagnosticRow(
                "IMU 1 (0x68)",
                status?.let { if (it.imu1Ok) "OK" else "NOT FOUND" } ?: "—",
                highlightOk = status?.imu1Ok
            )
            DiagnosticRow(
                "IMU 2 (0x69)",
                status?.let { if (it.imu2Ok) "OK" else "NOT FOUND" } ?: "—",
                highlightOk = status?.imu2Ok
            )
            DiagnosticRow(
                "Battery",
                status?.let {
                    if (it.hasBatteryReading) "${it.batteryMv} mV (${it.batteryPct}%)"
                    else "0 mV (USB / divider not wired)"
                } ?: "—"
            )
            DiagnosticRow(
                "BLE PCM Audio",
                status?.let {
                    if (it.hasAudioPlayback || state.audio.audioCharacteristicAvailable) {
                        "READY · ring free ${it.audioFree} B"
                    } else {
                        "Unavailable (C1.0)"
                    }
                } ?: if (state.audio.audioCharacteristicAvailable) "7d5a0005 detected" else "—",
                highlightOk = status?.hasAudioPlayback ?: state.audio.audioCharacteristicAvailable.takeIf { state.isConnected }
            )
            DiagnosticRow(
                "Capabilities",
                status?.let { "0x%02X · audio_free=${it.audioFree} B".format(it.caps) } ?: "—"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiagnosticRow("ATT MTU", "${metrics.negotiatedMtu} bytes (need >= 43)")
            DiagnosticRow("Packet Rate", "${String.format(Locale.US, "%.1f", metrics.packetRateHz)} Hz")
            DiagnosticRow("Packets Rx / Lost", "${metrics.totalPackets} / ${metrics.droppedPackets}")
            DiagnosticRow(
                "ESP32 Uptime (t_ms)",
                metrics.lastTimestampMs?.let { "$it ms" } ?: "—"
            )

            // Direct Control Opcode Triggers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onStartStream,
                    enabled = state.isConnected,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("opcode_start_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("01 32", fontFamily = TelemetryMonoFontFamily, fontSize = 12.sp)
                }
                FilledTonalButton(
                    onClick = onStopStream,
                    enabled = state.isConnected,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("opcode_stop_button")
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("02", fontFamily = TelemetryMonoFontFamily, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onPollStatus,
                    enabled = state.isConnected,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("opcode_status_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("40", fontFamily = TelemetryMonoFontFamily, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    highlightOk: Boolean? = null
) {
    val valueColor = when (highlightOk) {
        true -> MaterialTheme.colorScheme.secondary
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (highlightOk == true) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = valueColor
                )
            }
            Text(
                text = value,
                fontFamily = TelemetryMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = valueColor
            )
        }
    }
}

@Composable
private fun ContractPacketInspectorCard(state: SignGloveUiState) {
    val sensorHex = state.latestSensor?.rawBytes
        ?.takeIf { it.isNotEmpty() }
        ?.let { SignGloveContract.formatHex(it) }
        ?: "Waiting for 40-byte SENSOR notify (7d5a0002)..."

    val statusHex = state.latestStatus?.rawBytes
        ?.takeIf { it.isNotEmpty() }
        ?.let { SignGloveContract.formatHex(it) }
        ?: "Waiting for 11-byte STATUS notify (7d5a0004)..."

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Raw Wire Inspector (C1.1)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            HexBlock(title = "SENSOR (40 B · 7d5a0002)", hex = sensorHex)
            HexBlock(title = "STATUS (11 B · 7d5a0004)", hex = statusHex)

            Text(
                text = "Service: ${SignGloveContract.SERVICE_UUID}\nAudio TX: ${SignGloveContract.AUDIO_UUID} (4B seq + 16kHz PCM)",
                fontFamily = TelemetryMonoFontFamily,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HexBlock(title: String, hex: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .padding(10.dp)
        ) {
            Text(
                text = hex,
                fontFamily = TelemetryMonoFontFamily,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

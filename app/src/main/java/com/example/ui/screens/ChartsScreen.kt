package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ble.SignGloveContract
import com.example.ui.ImuChartMode
import com.example.ui.SignGloveUiState
import com.example.ui.SignGloveViewModel
import com.example.ui.components.TelemetryWaveformCanvas
import com.example.ui.components.WaveformTrace
import com.example.ui.theme.TelemetryColors
import com.example.ui.theme.TelemetryMonoFontFamily
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartsScreen(
    state: SignGloveUiState,
    onToggleFreeze: () -> Unit,
    onClearCharts: () -> Unit,
    onToggleAutoScaleFlex: () -> Unit,
    onToggleFlexChannel: (Int) -> Unit,
    onSetImu1Mode: (ImuChartMode) -> Unit,
    onSetImu2Mode: (ImuChartMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val history = state.chartHistory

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
            item(key = "chart_controls") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "50 Hz Oscilloscope",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (state.freezeCharts) {
                                "Paused · Inspecting frozen window"
                            } else {
                                "${String.format(Locale.US, "%.0f", state.linkMetrics.packetRateHz)} Hz · 3.0 s rolling window"
                            },
                            fontFamily = TelemetryMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onToggleFreeze,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("freeze_charts_button")
                        ) {
                            Icon(
                                imageVector = if (state.freezeCharts) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (state.freezeCharts) "Resume" else "Freeze")
                        }

                        OutlinedButton(
                            onClick = onClearCharts,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("clear_charts_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Flex Sensors Oscilloscope Card
            item(key = "flex_chart_card") {
                val flexTraces = List(5) { idx ->
                    WaveformTrace(
                        label = SignGloveContract.FINGER_LABELS[idx],
                        color = TelemetryColors.FlexChannels[idx],
                        samples = history.flexChannels.getOrElse(idx) { emptyList() },
                        visible = idx in state.visibleFlexChannels
                    )
                }

                val (flexMin, flexMax) = if (state.autoScaleFlexChart) {
                    val visibleVals = flexTraces
                        .filter { it.visible }
                        .flatMap { it.samples }
                    if (visibleVals.isEmpty()) {
                        0f to 3300f
                    } else {
                        val minV = visibleVals.min()
                        val maxV = visibleVals.max()
                        val pad = ((maxV - minV) * 0.15f).coerceAtLeast(80f)
                        (minV - pad).coerceAtLeast(0f) to (maxV + pad).coerceAtMost(3500f)
                    }
                } else {
                    0f to 3300f
                }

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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Flex Sensors (mV)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap finger chips to isolate channels",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            FilterChip(
                                selected = state.autoScaleFlexChart,
                                onClick = onToggleAutoScaleFlex,
                                label = {
                                    Text(
                                        text = if (state.autoScaleFlexChart) "Auto Y" else "0–3.3V",
                                        fontFamily = TelemetryMonoFontFamily,
                                        fontSize = 11.sp
                                    )
                                },
                                modifier = Modifier.testTag("flex_autoscale_chip")
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (idx in 0 until 5) {
                                val visible = idx in state.visibleFlexChannels
                                val color = TelemetryColors.FlexChannels[idx]
                                val latestMv = state.latestSensor?.flexMv?.getOrNull(idx)
                                FilterChip(
                                    selected = visible,
                                    onClick = { onToggleFlexChannel(idx) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (visible) color
                                                    else MaterialTheme.colorScheme.outline
                                                )
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (latestMv != null) {
                                                "${SignGloveContract.FINGER_LABELS[idx]} $latestMv"
                                            } else {
                                                SignGloveContract.FINGER_LABELS[idx]
                                            },
                                            fontFamily = TelemetryMonoFontFamily,
                                            fontSize = 11.sp
                                        )
                                    },
                                    modifier = Modifier.testTag("flex_chip_$idx")
                                )
                            }
                        }

                        TelemetryWaveformCanvas(
                            traces = flexTraces,
                            yMin = flexMin,
                            yMax = flexMax,
                            unitSuffix = "",
                            emptyMessage = "Connect SignGlove and start streaming to plot live 5-channel flex waveforms",
                            height = 196.dp,
                            capacity = SignGloveViewModel.CHART_CAPACITY
                        )
                    }
                }
            }

            // IMU 1 (0x68) Waveform Card
            item(key = "imu1_chart_card") {
                ImuWaveformCard(
                    title = "IMU 1 · Hand (0x68)",
                    mode = state.imu1ChartMode,
                    onModeChange = onSetImu1Mode,
                    accelSamples = history.imu1Accel,
                    gyroSamples = history.imu1Gyro,
                    tagPrefix = "imu1"
                )
            }

            // IMU 2 (0x69) Waveform Card
            item(key = "imu2_chart_card") {
                ImuWaveformCard(
                    title = "IMU 2 · Wrist (0x69)",
                    mode = state.imu2ChartMode,
                    onModeChange = onSetImu2Mode,
                    accelSamples = history.imu2Accel,
                    gyroSamples = history.imu2Gyro,
                    tagPrefix = "imu2"
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ImuWaveformCard(
    title: String,
    mode: ImuChartMode,
    onModeChange: (ImuChartMode) -> Unit,
    accelSamples: List<List<Float>>,
    gyroSamples: List<List<Float>>,
    tagPrefix: String
) {
    val activeData = if (mode == ImuChartMode.ACCEL) accelSamples else gyroSamples
    val traces = listOf(
        WaveformTrace("X", TelemetryColors.AxisX, activeData.getOrElse(0) { emptyList() }),
        WaveformTrace("Y", TelemetryColors.AxisY, activeData.getOrElse(1) { emptyList() }),
        WaveformTrace("Z", TelemetryColors.AxisZ, activeData.getOrElse(2) { emptyList() })
    )
    val yMin = if (mode == ImuChartMode.ACCEL) -4f else -500f
    val yMax = if (mode == ImuChartMode.ACCEL) 4f else 500f
    val unit = if (mode == ImuChartMode.ACCEL) "g" else "°"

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AxisLegendDot("X", TelemetryColors.AxisX)
                    AxisLegendDot("Y", TelemetryColors.AxisY)
                    AxisLegendDot("Z", TelemetryColors.AxisZ)
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == ImuChartMode.ACCEL,
                    onClick = { onModeChange(ImuChartMode.ACCEL) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("${tagPrefix}_accel_tab")
                ) {
                    Text("Accel (±4g)")
                }
                SegmentedButton(
                    selected = mode == ImuChartMode.GYRO,
                    onClick = { onModeChange(ImuChartMode.GYRO) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("${tagPrefix}_gyro_tab")
                ) {
                    Text("Gyro (±500°/s)")
                }
            }

            TelemetryWaveformCanvas(
                traces = traces,
                yMin = yMin,
                yMax = yMax,
                unitSuffix = unit,
                emptyMessage = "Awaiting ${title} packets...",
                height = 166.dp,
                capacity = SignGloveViewModel.CHART_CAPACITY
            )
        }
    }
}

@Composable
private fun AxisLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontFamily = TelemetryMonoFontFamily,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

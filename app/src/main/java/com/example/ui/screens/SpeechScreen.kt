package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.TestAudioPattern
import com.example.audio.TtsEngineState
import com.example.ble.SignGloveContract
import com.example.ui.AudioTransferPhase
import com.example.ui.SignGloveUiState
import com.example.ui.theme.TelemetryMonoFontFamily
import java.util.Locale

private val QuickPhrases = listOf(
    "Hello, how are you?",
    "Thank you",
    "Please help me",
    "Yes",
    "No",
    "I need water"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeechScreen(
    state: SignGloveUiState,
    onOpenScannerAndScan: () -> Unit,
    onTtsTextChange: (String) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeakToGlove: () -> Unit,
    onSelectTestPattern: (TestAudioPattern) -> Unit,
    onSendTestAudio: () -> Unit,
    onStopAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val audio = state.audio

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
            item(key = "audio_link_card") {
                AudioLinkStatusCard(
                    state = state,
                    onOpenScannerAndScan = onOpenScannerAndScan,
                    onStopAudio = onStopAudio
                )
            }

            item(key = "tts_card") {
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Text-to-Speech → ESP32",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Android TTS → 16 kHz mono PCM → MAX98357A",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            TtsStatePill(engineState = audio.ttsEngineState)
                        }

                        OutlinedTextField(
                            value = audio.ttsInputText,
                            onValueChange = onTtsTextChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tts_text_input"),
                            label = { Text("Enter text to speak on glove") },
                            placeholder = { Text("e.g., Hello, I am using SignGlove") },
                            minLines = 2,
                            maxLines = 4,
                            trailingIcon = {
                                if (audio.ttsInputText.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onTtsTextChange("") },
                                        modifier = Modifier.testTag("tts_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Clear,
                                            contentDescription = stringResource(R.string.cd_clear_tts_text)
                                        )
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (state.canSendBleAudio && !audio.isBusy && audio.ttsInputText.isNotBlank()) {
                                        onSpeakToGlove()
                                    }
                                }
                            )
                        )

                        // Quick phrase shortcuts for fast bench testing
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            QuickPhrases.forEachIndexed { idx, phrase ->
                                AssistChip(
                                    onClick = { onTtsTextChange(phrase) },
                                    label = { Text(phrase, style = MaterialTheme.typography.bodySmall) },
                                    modifier = Modifier.testTag("tts_preset_chip_$idx")
                                )
                            }
                        }

                        // Speech speed slider
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Speech Rate",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.2f", audio.speechRate)}×",
                                    fontFamily = TelemetryMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = audio.speechRate,
                                onValueChange = onSpeechRateChange,
                                valueRange = 0.75f..1.5f,
                                steps = 5,
                                modifier = Modifier.testTag("tts_rate_slider")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onSpeakToGlove,
                                enabled = state.canSendBleAudio &&
                                    !audio.isBusy &&
                                    audio.ttsInputText.isNotBlank() &&
                                    audio.ttsEngineState != TtsEngineState.UNAVAILABLE,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("tts_send_button")
                            ) {
                                if (audio.phase == AudioTransferPhase.SYNTHESIZING) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Filled.VolumeUp, contentDescription = null)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_speak_to_glove))
                            }

                            if (audio.isBusy) {
                                FilledTonalButton(
                                    onClick = onStopAudio,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("tts_stop_button")
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Stop")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "test_audio_card") {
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column {
                                Text(
                                    text = "Test Audio Generator",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Verify MAX98357A I2S speaker & BLE PCM link without TTS",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            TestAudioPattern.entries.forEachIndexed { index, pattern ->
                                SegmentedButton(
                                    selected = audio.selectedTestPattern == pattern,
                                    onClick = { onSelectTestPattern(pattern) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = TestAudioPattern.entries.size
                                    ),
                                    modifier = Modifier.testTag("test_pattern_${pattern.name.lowercase()}")
                                ) {
                                    Text(pattern.label, maxLines = 1)
                                }
                            }
                        }

                        Text(
                            text = audio.selectedTestPattern.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FilledTonalButton(
                            onClick = onSendTestAudio,
                            enabled = state.canSendBleAudio && !audio.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("test_audio_button")
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${stringResource(R.string.action_send_test_audio)} (${audio.selectedTestPattern.label})"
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
private fun AudioLinkStatusCard(
    state: SignGloveUiState,
    onOpenScannerAndScan: () -> Unit,
    onStopAudio: () -> Unit
) {
    val audio = state.audio
    val accent = when {
        audio.phase == AudioTransferPhase.STREAMING || audio.phase == AudioTransferPhase.DRAINING ->
            MaterialTheme.colorScheme.secondary
        state.canSendBleAudio -> MaterialTheme.colorScheme.primary
        state.isConnected -> MaterialTheme.colorScheme.tertiary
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
                        colors = listOf(accent.copy(alpha = 0.12f), Color.Transparent)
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            !state.isConnected -> "BLE Audio Disconnected"
                            !audio.audioCharacteristicAvailable -> "Firmware C1.0 Detected (No Audio)"
                            audio.phase == AudioTransferPhase.STREAMING -> "Streaming PCM to Speaker"
                            audio.phase == AudioTransferPhase.SYNTHESIZING -> "Preparing 16 kHz PCM…"
                            else -> "BLE Speech Ready (${state.connectedDeviceName ?: "SignGlove"})"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            !state.isConnected -> "Connect to SignGlove C1.1 (UUID 7d5a0005) to send speech"
                            !audio.audioCharacteristicAvailable -> "Flash C1.1 firmware with AUDIO_UUID 7d5a0005 to enable playback"
                            audio.activeLabel.isNotEmpty() -> audio.activeLabel
                            else -> {
                                val chunkBytes = SignGloveContract.computeAudioPcmChunkBytes(state.linkMetrics.negotiatedMtu)
                                "16 kHz mono 16-bit PCM · ${chunkBytes}B/pkt · WRITE_NR"
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (audio.isBusy) {
                    IconButton(
                        onClick = onStopAudio,
                        modifier = Modifier.testTag("audio_card_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.action_stop_audio),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Telemetry strip when connected
            if (state.isConnected) {
                val ringFree = state.latestStatus?.audioFree
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioStatPill(
                        label = "RING FREE",
                        value = ringFree?.let { "$it B" } ?: "—",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    AudioStatPill(
                        label = "PKTS TX",
                        value = if (audio.totalPackets > 0) "${audio.packetsSent}/${audio.totalPackets}" else "—",
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    AudioStatPill(
                        label = "CLIP",
                        value = if (audio.durationMs > 0) "${String.format(Locale.US, "%.1f", audio.durationMs / 1000f)}s" else "—",
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Live waveform preview + playhead bar when any clip has been prepared/streamed
            if (audio.waveformPreview.isNotEmpty()) {
                AudioEnvelopePreview(
                    peaks = audio.waveformPreview,
                    progress = audio.progress,
                    isStreaming = audio.phase == AudioTransferPhase.STREAMING
                )
                if (audio.sourceInfo.isNotEmpty()) {
                    Text(
                        text = audio.sourceInfo,
                        fontFamily = TelemetryMonoFontFamily,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (audio.phase == AudioTransferPhase.STREAMING) {
                LinearProgressIndicator(
                    progress = { audio.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                )
            } else if (audio.phase == AudioTransferPhase.SYNTHESIZING) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                )
            }

            if (!state.isConnected) {
                Button(
                    onClick = onOpenScannerAndScan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("speech_scan_connect_button")
                ) {
                    Icon(Icons.Filled.BluetoothSearching, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Scan & Connect SignGlove")
                }
            }
        }
    }
}

@Composable
private fun AudioEnvelopePreview(
    peaks: List<Float>,
    progress: Float,
    isStreaming: Boolean
) {
    val activeColor = MaterialTheme.colorScheme.secondary
    val pendingColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val bgColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val playheadColor = MaterialTheme.colorScheme.tertiary
    val desc = stringResource(R.string.cd_audio_waveform)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .semantics { contentDescription = desc }
    ) {
        if (peaks.isEmpty()) return@Canvas
        val barSlot = size.width / peaks.size
        val barWidth = (barSlot * 0.62f).coerceAtLeast(2f)
        val centerY = size.height / 2f
        val maxHalfH = size.height * 0.46f

        peaks.forEachIndexed { idx, peak ->
            val frac = idx.toFloat() / peaks.size.toFloat()
            val played = frac <= progress
            val halfH = (peak.coerceIn(0.06f, 1f) * maxHalfH).coerceAtLeast(2.5f)
            val x = idx * barSlot + (barSlot - barWidth) / 2f
            drawRoundRect(
                color = if (played) activeColor else pendingColor,
                topLeft = Offset(x, centerY - halfH),
                size = Size(barWidth, halfH * 2f),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }

        if (isStreaming) {
            val headX = (size.width * progress.coerceIn(0f, 1f))
            drawLine(
                color = playheadColor,
                start = Offset(headX, 0f),
                end = Offset(headX, size.height),
                strokeWidth = 2.5f
            )
        }
    }
}

@Composable
private fun AudioStatPill(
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
private fun TtsStatePill(engineState: TtsEngineState) {
    val (label, color) = when (engineState) {
        TtsEngineState.READY -> "TTS OK" to MaterialTheme.colorScheme.secondary
        TtsEngineState.INITIALIZING -> "INIT" to MaterialTheme.colorScheme.tertiary
        TtsEngineState.UNAVAILABLE -> "NO TTS" to MaterialTheme.colorScheme.error
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontFamily = TelemetryMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

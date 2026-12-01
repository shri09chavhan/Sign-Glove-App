package com.example.ui

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ble.BleConnectionState
import com.example.ui.screens.ChartsScreen
import com.example.ui.screens.DeviceScreen
import com.example.ui.screens.MonitorScreen
import com.example.ui.screens.SpeechScreen
import com.example.ui.theme.SignGloveTheme
import com.example.ui.theme.TelemetryMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignGloveApp(
    viewModel: SignGloveViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by rememberSaveable { mutableStateOf(AppTab.MONITOR) }
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh Bluetooth state whenever activity resumes (e.g., returning from BT Settings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshEnvironmentState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshEnvironmentState()
        if (results.values.all { it }) {
            viewModel.startScan()
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshEnvironmentState()
    }

    LaunchedEffect(uiState.bannerMessage) {
        val msg = uiState.bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBannerMessage()
    }

    if (currentTab != AppTab.MONITOR) {
        BackHandler {
            currentTab = AppTab.MONITOR
        }
    }

    SignGloveTheme(darkTheme = uiState.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                LiveStatusPill(state = uiState)
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = viewModel::toggleDarkTheme,
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.darkTheme) {
                                        Icons.Filled.LightMode
                                    } else {
                                        Icons.Filled.DarkMode
                                    },
                                    contentDescription = stringResource(R.string.cd_theme_toggle)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tabLabel(tab)
                                        )
                                    },
                                    label = { Text(tabLabel(tab)) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tabLabel(tab)
                                        )
                                    },
                                    label = { Text(tabLabel(tab)) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (currentTab) {
                            AppTab.MONITOR -> MonitorScreen(
                                state = uiState,
                                onOpenScannerAndScan = {
                                    currentTab = AppTab.DEVICE
                                    if (!uiState.hasPermissions) {
                                        permissionLauncher.launch(viewModel.requiredPermissions())
                                    } else if (!uiState.bluetoothEnabled) {
                                        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                    } else {
                                        viewModel.startScan()
                                    }
                                },
                                onStartStream = viewModel::startStream,
                                onStopStream = viewModel::stopStream,
                                onDisconnect = viewModel::disconnect,
                                onToggleRawLsb = viewModel::toggleRawLsb,
                                onCaptureFlat = viewModel::captureFlatHandBaseline,
                                onCaptureBent = viewModel::captureBentHandMax,
                                onResetCalibration = viewModel::resetFlexCalibration
                            )

                            AppTab.CHARTS -> ChartsScreen(
                                state = uiState,
                                onToggleFreeze = viewModel::toggleFreezeCharts,
                                onClearCharts = viewModel::clearCharts,
                                onToggleAutoScaleFlex = viewModel::toggleAutoScaleFlexChart,
                                onToggleFlexChannel = viewModel::toggleFlexChannelVisibility,
                                onSetImu1Mode = viewModel::setImu1ChartMode,
                                onSetImu2Mode = viewModel::setImu2ChartMode
                            )

                            AppTab.SPEECH -> SpeechScreen(
                                state = uiState,
                                onOpenScannerAndScan = {
                                    currentTab = AppTab.DEVICE
                                    if (!uiState.hasPermissions) {
                                        permissionLauncher.launch(viewModel.requiredPermissions())
                                    } else if (!uiState.bluetoothEnabled) {
                                        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                    } else {
                                        viewModel.startScan()
                                    }
                                },
                                onTtsTextChange = viewModel::updateTtsInputText,
                                onSpeechRateChange = viewModel::updateSpeechRate,
                                onSpeakToGlove = viewModel::speakTextToGlove,
                                onSelectTestPattern = viewModel::selectTestAudioPattern,
                                onSendTestAudio = viewModel::sendTestAudio,
                                onStopAudio = viewModel::stopAudioStream
                            )

                            AppTab.DEVICE -> DeviceScreen(
                                state = uiState,
                                onRequestPermissions = {
                                    permissionLauncher.launch(viewModel.requiredPermissions())
                                },
                                onRequestEnableBluetooth = {
                                    enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                },
                                onStartScan = viewModel::startScan,
                                onStopScan = viewModel::stopScan,
                                onToggleFilterSignGloveOnly = viewModel::toggleFilterSignGloveOnly,
                                onConnect = { device ->
                                    viewModel.connect(device)
                                    currentTab = AppTab.MONITOR
                                },
                                onDisconnect = viewModel::disconnect,
                                onStartStream = viewModel::startStream,
                                onStopStream = viewModel::stopStream,
                                onPollStatus = viewModel::pollStatus
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStatusPill(state: SignGloveUiState) {
    val (label, color) = when {
        state.isStreaming -> "LIVE" to MaterialTheme.colorScheme.secondary
        state.connectionState == BleConnectionState.CONNECTED -> "IDLE" to MaterialTheme.colorScheme.primary
        state.connectionState != BleConnectionState.DISCONNECTED -> "SYNC" to MaterialTheme.colorScheme.tertiary
        state.isScanning -> "SCAN" to MaterialTheme.colorScheme.primary
        else -> "OFFLINE" to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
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

@Composable
private fun tabLabel(tab: AppTab): String = when (tab) {
    AppTab.MONITOR -> stringResource(R.string.tab_monitor)
    AppTab.CHARTS -> stringResource(R.string.tab_charts)
    AppTab.SPEECH -> stringResource(R.string.tab_speech)
    AppTab.DEVICE -> stringResource(R.string.tab_device)
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.MONITOR -> if (selected) Icons.Filled.Sensors else Icons.Outlined.Sensors
    AppTab.CHARTS -> if (selected) Icons.Filled.ShowChart else Icons.Outlined.ShowChart
    AppTab.SPEECH -> if (selected) Icons.Filled.RecordVoiceOver else Icons.Outlined.RecordVoiceOver
    AppTab.DEVICE -> if (selected) Icons.Filled.Bluetooth else Icons.Outlined.Bluetooth
}

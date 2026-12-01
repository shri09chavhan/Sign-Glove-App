package com.example.ui

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ble.BleConnectionState
import com.example.ble.DiscoveredDevice
import com.example.ble.FlexCalibration
import com.example.ble.LinkMetrics
import com.example.ble.SensorPacket
import com.example.ble.SignGloveBleManager
import com.example.ble.SignGloveContract
import com.example.ble.StatusPacket
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AppTab {
    MONITOR,
    CHARTS,
    DEVICE
}

enum class ImuChartMode {
    ACCEL,
    GYRO
}

data class ChartHistorySnapshot(
    val flexChannels: List<List<Float>> = List(5) { emptyList() },
    val imu1Accel: List<List<Float>> = List(3) { emptyList() },
    val imu1Gyro: List<List<Float>> = List(3) { emptyList() },
    val imu2Accel: List<List<Float>> = List(3) { emptyList() },
    val imu2Gyro: List<List<Float>> = List(3) { emptyList() }
)

data class SignGloveUiState(
    val bluetoothSupported: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val hasPermissions: Boolean = false,
    val isScanning: Boolean = false,
    val filterSignGloveOnly: Boolean = true,
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
    val connectionState: BleConnectionState = BleConnectionState.DISCONNECTED,
    val connectedDeviceName: String? = null,
    val connectedDeviceAddress: String? = null,
    val latestSensor: SensorPacket? = null,
    val latestStatus: StatusPacket? = null,
    val linkMetrics: LinkMetrics = LinkMetrics(),
    val flexCalibration: FlexCalibration = FlexCalibration(),
    val showRawLsb: Boolean = false,
    val freezeCharts: Boolean = false,
    val autoScaleFlexChart: Boolean = false,
    val visibleFlexChannels: Set<Int> = setOf(0, 1, 2, 3, 4),
    val imu1ChartMode: ImuChartMode = ImuChartMode.ACCEL,
    val imu2ChartMode: ImuChartMode = ImuChartMode.ACCEL,
    val chartHistory: ChartHistorySnapshot = ChartHistorySnapshot(),
    val darkTheme: Boolean = true,
    val bannerMessage: String? = null
) {
    val isConnected: Boolean
        get() = connectionState == BleConnectionState.CONNECTED

    val isStreaming: Boolean
        get() = isConnected && (latestStatus?.isSigningMode == true || linkMetrics.packetRateHz > 1f)

    val filteredDevices: List<DiscoveredDevice>
        get() = if (filterSignGloveOnly) {
            discoveredDevices.filter { it.isLikelySignGlove }
        } else {
            discoveredDevices
        }
}

class SignGloveViewModel(application: Application) : AndroidViewModel(application) {

    private val bleManager = SignGloveBleManager(application.applicationContext)
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        SignGloveUiState(
            bluetoothSupported = bleManager.isBluetoothSupported(),
            bluetoothEnabled = bleManager.isBluetoothEnabled(),
            hasPermissions = bleManager.hasRequiredPermissions(),
            flexCalibration = loadCalibration(),
            darkTheme = prefs.getBoolean(KEY_DARK_THEME, true)
        )
    )
    val uiState: StateFlow<SignGloveUiState> = _uiState.asStateFlow()

    // Ring buffers (150 samples = 3.0s at 50 Hz)
    private val flexBuffers = List(5) { ArrayDeque<Float>(CHART_CAPACITY + 1) }
    private val imu1AccelBuffers = List(3) { ArrayDeque<Float>(CHART_CAPACITY + 1) }
    private val imu1GyroBuffers = List(3) { ArrayDeque<Float>(CHART_CAPACITY + 1) }
    private val imu2AccelBuffers = List(3) { ArrayDeque<Float>(CHART_CAPACITY + 1) }
    private val imu2GyroBuffers = List(3) { ArrayDeque<Float>(CHART_CAPACITY + 1) }

    // Link diagnostics trackers
    private val arrivalTimestampsMs = ArrayDeque<Long>(128)
    private var totalPackets = 0L
    private var droppedPackets = 0L
    private var lastSeq: Int? = null
    private var chartDirty = false

    init {
        observeBleFlows()
        startUiRefreshTicker()
    }

    fun requiredPermissions(): Array<String> = bleManager.requiredPermissions()

    fun refreshEnvironmentState() {
        _uiState.update {
            it.copy(
                bluetoothSupported = bleManager.isBluetoothSupported(),
                bluetoothEnabled = bleManager.isBluetoothEnabled(),
                hasPermissions = bleManager.hasRequiredPermissions()
            )
        }
    }

    fun startScan() {
        refreshEnvironmentState()
        bleManager.startScan()
    }

    fun stopScan() {
        bleManager.stopScan()
    }

    fun connect(device: DiscoveredDevice) {
        resetSessionTelemetry()
        bleManager.connect(device.address, device.name, autoStartStream = true)
    }

    fun disconnect() {
        bleManager.disconnect()
        resetSessionTelemetry()
    }

    fun startStream() {
        bleManager.startSensorStream(50)
    }

    fun stopStream() {
        bleManager.stopSensorStream()
    }

    fun pollStatus() {
        bleManager.requestStatus()
    }

    fun toggleFilterSignGloveOnly() {
        _uiState.update { it.copy(filterSignGloveOnly = !it.filterSignGloveOnly) }
    }

    fun toggleRawLsb() {
        _uiState.update { it.copy(showRawLsb = !it.showRawLsb) }
    }

    fun toggleFreezeCharts() {
        _uiState.update { it.copy(freezeCharts = !it.freezeCharts) }
    }

    fun toggleAutoScaleFlexChart() {
        _uiState.update { it.copy(autoScaleFlexChart = !it.autoScaleFlexChart) }
    }

    fun toggleFlexChannelVisibility(channelIndex: Int) {
        _uiState.update { state ->
            val current = state.visibleFlexChannels
            val updated = if (channelIndex in current && current.size > 1) {
                current - channelIndex
            } else {
                current + channelIndex
            }
            state.copy(visibleFlexChannels = updated)
        }
    }

    fun setImu1ChartMode(mode: ImuChartMode) {
        _uiState.update { it.copy(imu1ChartMode = mode) }
    }

    fun setImu2ChartMode(mode: ImuChartMode) {
        _uiState.update { it.copy(imu2ChartMode = mode) }
    }

    fun toggleDarkTheme() {
        val next = !_uiState.value.darkTheme
        prefs.edit().putBoolean(KEY_DARK_THEME, next).apply()
        _uiState.update { it.copy(darkTheme = next) }
    }

    fun clearBannerMessage() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    fun captureFlatHandBaseline() {
        val packet = _uiState.value.latestSensor ?: run {
            showBanner("Start streaming to capture flat-hand baseline")
            return
        }
        val updated = _uiState.value.flexCalibration.copy(
            flatMv = packet.flexMv,
            hasFlatCapture = true
        )
        saveCalibration(updated)
        _uiState.update { it.copy(flexCalibration = updated, bannerMessage = "Captured flat-hand baseline (0%)") }
    }

    fun captureBentHandMax() {
        val packet = _uiState.value.latestSensor ?: run {
            showBanner("Start streaming to capture closed-fist range")
            return
        }
        val updated = _uiState.value.flexCalibration.copy(
            bentMv = packet.flexMv,
            hasBentCapture = true
        )
        saveCalibration(updated)
        _uiState.update { it.copy(flexCalibration = updated, bannerMessage = "Captured closed-fist range (100%)") }
    }

    fun resetFlexCalibration() {
        val reset = FlexCalibration()
        saveCalibration(reset)
        _uiState.update { it.copy(flexCalibration = reset, bannerMessage = "Reset flex calibration to 0–3300 mV") }
    }

    fun clearCharts() {
        synchronized(this) {
            flexBuffers.forEach { it.clear() }
            imu1AccelBuffers.forEach { it.clear() }
            imu1GyroBuffers.forEach { it.clear() }
            imu2AccelBuffers.forEach { it.clear() }
            imu2GyroBuffers.forEach { it.clear() }
        }
        _uiState.update { it.copy(chartHistory = ChartHistorySnapshot()) }
    }

    private fun showBanner(message: String) {
        _uiState.update { it.copy(bannerMessage = message) }
    }

    private fun observeBleFlows() {
        viewModelScope.launch {
            bleManager.isScanning.collect { scanning ->
                _uiState.update { it.copy(isScanning = scanning) }
            }
        }
        viewModelScope.launch {
            bleManager.discoveredDevices.collect { devices ->
                _uiState.update { it.copy(discoveredDevices = devices) }
            }
        }
        viewModelScope.launch {
            bleManager.connectionState.collect { connState ->
                _uiState.update {
                    it.copy(
                        connectionState = connState,
                        connectedDeviceName = bleManager.connectedDeviceName.value,
                        connectedDeviceAddress = bleManager.connectedDeviceAddress.value
                    )
                }
            }
        }
        viewModelScope.launch {
            bleManager.negotiatedMtu.collect { mtu ->
                _uiState.update { it.copy(linkMetrics = it.linkMetrics.copy(negotiatedMtu = mtu)) }
            }
        }
        viewModelScope.launch {
            bleManager.rssiDbm.collect { rssi ->
                _uiState.update { it.copy(linkMetrics = it.linkMetrics.copy(rssiDbm = rssi)) }
            }
        }
        viewModelScope.launch {
            bleManager.statusPackets.collect { status ->
                _uiState.update { it.copy(latestStatus = status) }
            }
        }
        viewModelScope.launch {
            bleManager.events.collect { msg ->
                _uiState.update { it.copy(bannerMessage = msg) }
            }
        }
        viewModelScope.launch {
            bleManager.sensorPackets.collect { packet ->
                onSensorPacketReceived(packet)
            }
        }
    }

    private fun onSensorPacketReceived(packet: SensorPacket) {
        val now = SystemClock.elapsedRealtime()
        lastSeq?.let { prev ->
            droppedPackets += SignGloveContract.computeSeqGap(prev, packet.seq)
        }
        lastSeq = packet.seq
        totalPackets += 1

        arrivalTimestampsMs.addLast(now)
        val cutoff = now - 1000L
        while (arrivalTimestampsMs.isNotEmpty() && arrivalTimestampsMs.first() < cutoff) {
            arrivalTimestampsMs.removeFirst()
        }
        val measuredHz = arrivalTimestampsMs.size.toFloat()

        if (!_uiState.value.freezeCharts) {
            synchronized(this) {
                for (i in 0 until 5) {
                    pushRing(flexBuffers[i], packet.flexMv[i].toFloat())
                }
                pushRing(imu1AccelBuffers[0], packet.imu1.axG)
                pushRing(imu1AccelBuffers[1], packet.imu1.ayG)
                pushRing(imu1AccelBuffers[2], packet.imu1.azG)
                pushRing(imu1GyroBuffers[0], packet.imu1.gxDps)
                pushRing(imu1GyroBuffers[1], packet.imu1.gyDps)
                pushRing(imu1GyroBuffers[2], packet.imu1.gzDps)

                pushRing(imu2AccelBuffers[0], packet.imu2.axG)
                pushRing(imu2AccelBuffers[1], packet.imu2.ayG)
                pushRing(imu2AccelBuffers[2], packet.imu2.azG)
                pushRing(imu2GyroBuffers[0], packet.imu2.gxDps)
                pushRing(imu2GyroBuffers[1], packet.imu2.gyDps)
                pushRing(imu2GyroBuffers[2], packet.imu2.gzDps)
                chartDirty = true
            }
        }

        _uiState.update { state ->
            state.copy(
                latestSensor = packet,
                linkMetrics = state.linkMetrics.copy(
                    packetRateHz = measuredHz,
                    totalPackets = totalPackets,
                    droppedPackets = droppedPackets,
                    lastSeq = packet.seq,
                    lastTimestampMs = packet.timestampMs
                )
            )
        }
    }

    /**
     * Publishes immutable chart snapshots at ~25 FPS and decays measured Hz to 0 when stream pauses.
     */
    private fun startUiRefreshTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(40L)
                val now = SystemClock.elapsedRealtime()
                val cutoff = now - 1000L
                while (arrivalTimestampsMs.isNotEmpty() && arrivalTimestampsMs.first() < cutoff) {
                    arrivalTimestampsMs.removeFirst()
                }
                val currentHz = arrivalTimestampsMs.size.toFloat()

                val snapshot: ChartHistorySnapshot? = if (chartDirty) {
                    synchronized(this@SignGloveViewModel) {
                        chartDirty = false
                        ChartHistorySnapshot(
                            flexChannels = flexBuffers.map { it.toList() },
                            imu1Accel = imu1AccelBuffers.map { it.toList() },
                            imu1Gyro = imu1GyroBuffers.map { it.toList() },
                            imu2Accel = imu2AccelBuffers.map { it.toList() },
                            imu2Gyro = imu2GyroBuffers.map { it.toList() }
                        )
                    }
                } else {
                    null
                }

                _uiState.update { state ->
                    val rateChanged = state.linkMetrics.packetRateHz != currentHz
                    if (!rateChanged && snapshot == null) {
                        state
                    } else {
                        state.copy(
                            linkMetrics = state.linkMetrics.copy(packetRateHz = currentHz),
                            chartHistory = snapshot ?: state.chartHistory
                        )
                    }
                }
            }
        }
    }

    private fun resetSessionTelemetry() {
        arrivalTimestampsMs.clear()
        totalPackets = 0L
        droppedPackets = 0L
        lastSeq = null
        clearCharts()
        _uiState.update {
            it.copy(
                latestSensor = null,
                latestStatus = null,
                linkMetrics = LinkMetrics()
            )
        }
    }

    private fun pushRing(deque: ArrayDeque<Float>, value: Float) {
        if (deque.size >= CHART_CAPACITY) {
            deque.removeFirst()
        }
        deque.addLast(value)
    }

    private fun loadCalibration(): FlexCalibration {
        val hasFlat = prefs.getBoolean(KEY_HAS_FLAT, false)
        val hasBent = prefs.getBoolean(KEY_HAS_BENT, false)
        val flat = List(5) { idx -> prefs.getInt("flat_$idx", 0) }
        val bent = List(5) { idx -> prefs.getInt("bent_$idx", SignGloveContract.FLEX_ADC_MAX_MV) }
        return FlexCalibration(
            flatMv = flat,
            bentMv = bent,
            hasFlatCapture = hasFlat,
            hasBentCapture = hasBent
        )
    }

    private fun saveCalibration(calibration: FlexCalibration) {
        prefs.edit().apply {
            putBoolean(KEY_HAS_FLAT, calibration.hasFlatCapture)
            putBoolean(KEY_HAS_BENT, calibration.hasBentCapture)
            calibration.flatMv.forEachIndexed { idx, value -> putInt("flat_$idx", value) }
            calibration.bentMv.forEachIndexed { idx, value -> putInt("bent_$idx", value) }
            apply()
        }
    }

    override fun onCleared() {
        bleManager.release()
        super.onCleared()
    }

    companion object {
        private const val PREFS_NAME = "signglove_prefs"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_HAS_FLAT = "has_flat"
        private const val KEY_HAS_BENT = "has_bent"
        const val CHART_CAPACITY = 150
    }
}

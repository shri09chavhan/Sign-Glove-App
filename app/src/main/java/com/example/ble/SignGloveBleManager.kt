package com.example.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.ArrayDeque

/**
 * Production Android BLE Central manager for the ESP32-C3 SignGlove (Contract C1.0).
 * Handles runtime permission checks, BLE scanning, MTU 247 negotiation, serialized
 * GATT descriptor/characteristic operations, and API 24-36 compatibility.
 */
class SignGloveBleManager(private val context: Context) {

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val mainHandler = Handler(Looper.getMainLooper())
    private val gattQueueLock = Any()
    private val gattQueue = ArrayDeque<GattOperation>()
    private var gattOpInFlight = false

    private var activeGatt: BluetoothGatt? = null
    private var sensorChar: BluetoothGattCharacteristic? = null
    private var controlChar: BluetoothGattCharacteristic? = null
    private var statusChar: BluetoothGattCharacteristic? = null

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = _discoveredDevices.asStateFlow()

    private val _connectionState = MutableStateFlow(BleConnectionState.DISCONNECTED)
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    private val _connectedDeviceName = MutableStateFlow<String?>(null)
    val connectedDeviceName: StateFlow<String?> = _connectedDeviceName.asStateFlow()

    private val _connectedDeviceAddress = MutableStateFlow<String?>(null)
    val connectedDeviceAddress: StateFlow<String?> = _connectedDeviceAddress.asStateFlow()

    private val _negotiatedMtu = MutableStateFlow(23)
    val negotiatedMtu: StateFlow<Int> = _negotiatedMtu.asStateFlow()

    private val _rssiDbm = MutableStateFlow<Int?>(null)
    val rssiDbm: StateFlow<Int?> = _rssiDbm.asStateFlow()

    private val _sensorPackets = MutableSharedFlow<SensorPacket>(extraBufferCapacity = 64)
    val sensorPackets: SharedFlow<SensorPacket> = _sensorPackets.asSharedFlow()

    private val _statusPackets = MutableStateFlow<StatusPacket?>(null)
    val statusPackets: StateFlow<StatusPacket?> = _statusPackets.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val discoveredMap = LinkedHashMap<String, DiscoveredDevice>()
    private var autoStartOnConnect = true

    private val scanTimeoutRunnable = Runnable { stopScan() }
    private val rssiPollRunnable = object : Runnable {
        @SuppressLint("MissingPermission")
        override fun run() {
            if (_connectionState.value == BleConnectionState.CONNECTED && hasConnectPermission()) {
                try {
                    activeGatt?.readRemoteRssi()
                } catch (_: SecurityException) {
                    // Permission revoked mid-session
                }
                mainHandler.postDelayed(this, RSSI_POLL_INTERVAL_MS)
            }
        }
    }

    fun isBluetoothSupported(): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) &&
            bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun hasRequiredPermissions(): Boolean = requiredPermissions().all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun hasScanPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }

    fun hasConnectPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val recordName = result.scanRecord?.deviceName
            val deviceName = if (hasConnectPermission()) {
                try {
                    recordName ?: device.name
                } catch (_: SecurityException) {
                    recordName
                }
            } else {
                recordName
            }
            val displayName = deviceName?.takeIf { it.isNotBlank() } ?: "Unnamed BLE"
            val serviceUuids = result.scanRecord?.serviceUuids.orEmpty()
            val hasService = serviceUuids.any { it == ParcelUuid(SignGloveContract.SERVICE_UUID) }

            val entry = DiscoveredDevice(
                address = address,
                name = displayName,
                rssi = result.rssi,
                advertisesSignGloveService = hasService,
                lastSeenMs = SystemClock.elapsedRealtime()
            )
            synchronized(discoveredMap) {
                val existing = discoveredMap[address]
                discoveredMap[address] = if (existing != null) {
                    entry.copy(
                        name = if (entry.name == "Unnamed BLE") existing.name else entry.name,
                        advertisesSignGloveService =
                            existing.advertisesSignGloveService || entry.advertisesSignGloveService
                    )
                } else {
                    entry
                }
                _discoveredDevices.value = discoveredMap.values
                    .sortedWith(
                        compareByDescending<DiscoveredDevice> { it.isLikelySignGlove }
                            .thenByDescending { it.rssi }
                    )
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            _events.tryEmit("BLE scan failed (code $errorCode)")
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        if (!isBluetoothSupported()) {
            _events.tryEmit("Bluetooth LE is not supported on this device")
            return
        }
        if (!isBluetoothEnabled()) {
            _events.tryEmit("Turn on Bluetooth to scan for SignGlove")
            return
        }
        if (!hasScanPermission()) {
            _events.tryEmit("Bluetooth scan permission required")
            return
        }
        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner == null) {
            _events.tryEmit("BLE scanner unavailable")
            return
        }

        stopScan()
        synchronized(discoveredMap) {
            discoveredMap.clear()
            _discoveredDevices.value = emptyList()
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        try {
            scanner.startScan(null, settings, scanCallback)
            _isScanning.value = true
            mainHandler.removeCallbacks(scanTimeoutRunnable)
            mainHandler.postDelayed(scanTimeoutRunnable, SCAN_DURATION_MS)
        } catch (se: SecurityException) {
            _isScanning.value = false
            _events.tryEmit("Missing Bluetooth scan permission: ${se.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        mainHandler.removeCallbacks(scanTimeoutRunnable)
        if (!_isScanning.value) return
        _isScanning.value = false
        if (!hasScanPermission()) return
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
            // Safe cleanup if adapter turned off during scan
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String, displayName: String? = null, autoStartStream: Boolean = true) {
        if (!isBluetoothEnabled()) {
            _events.tryEmit("Bluetooth is turned off")
            return
        }
        if (!hasConnectPermission()) {
            _events.tryEmit("Bluetooth connect permission required")
            return
        }
        stopScan()
        disconnectInternal(emitEvent = false)

        val device = try {
            bluetoothAdapter?.getRemoteDevice(address)
        } catch (_: IllegalArgumentException) {
            null
        }
        if (device == null) {
            _events.tryEmit("Invalid Bluetooth device address")
            return
        }

        autoStartOnConnect = autoStartStream
        _connectedDeviceAddress.value = address
        _connectedDeviceName.value = displayName ?: address
        _connectionState.value = BleConnectionState.CONNECTING
        _negotiatedMtu.value = 23
        _rssiDbm.value = null
        _statusPackets.value = null

        try {
            activeGatt = device.connectGatt(
                context,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE
            )
        } catch (se: SecurityException) {
            _connectionState.value = BleConnectionState.DISCONNECTED
            _events.tryEmit("Bluetooth connect permission denied: ${se.message}")
        }
    }

    fun disconnect() {
        disconnectInternal(emitEvent = true)
    }

    @SuppressLint("MissingPermission")
    private fun disconnectInternal(emitEvent: Boolean) {
        mainHandler.removeCallbacks(rssiPollRunnable)
        clearGattQueue()
        val gatt = activeGatt
        activeGatt = null
        sensorChar = null
        controlChar = null
        statusChar = null

        if (gatt != null) {
            try {
                if (hasConnectPermission()) {
                    gatt.disconnect()
                    gatt.close()
                }
            } catch (_: Exception) {
                // Ignore disconnect errors on stale gatt
            }
        }
        val wasConnected = _connectionState.value != BleConnectionState.DISCONNECTED
        _connectionState.value = BleConnectionState.DISCONNECTED
        _connectedDeviceName.value = null
        _connectedDeviceAddress.value = null
        _negotiatedMtu.value = 23
        _rssiDbm.value = null
        _statusPackets.value = null
        if (emitEvent && wasConnected) {
            _events.tryEmit("Disconnected from SignGlove")
        }
    }

    fun startSensorStream(rateHz: Int = 50) {
        val control = controlChar
        if (_connectionState.value != BleConnectionState.CONNECTED || control == null) {
            _events.tryEmit("Connect to SignGlove before starting stream")
            return
        }
        enqueueGattOp(
            GattOperation.WriteCharacteristic(
                control,
                SignGloveContract.startSensorsCommand(rateHz)
            )
        )
    }

    fun stopSensorStream() {
        val control = controlChar ?: return
        if (_connectionState.value != BleConnectionState.CONNECTED) return
        enqueueGattOp(
            GattOperation.WriteCharacteristic(
                control,
                SignGloveContract.stopSensorsCommand()
            )
        )
    }

    fun requestStatus() {
        val control = controlChar ?: return
        if (_connectionState.value != BleConnectionState.CONNECTED) return
        enqueueGattOp(
            GattOperation.WriteCharacteristic(
                control,
                SignGloveContract.getStatusCommand()
            )
        )
    }

    fun release() {
        stopScan()
        disconnectInternal(emitEvent = false)
    }

    private val gattCallback = object : BluetoothGattCallback() {

        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (gatt != activeGatt) {
                try {
                    gatt.close()
                } catch (_: Exception) {
                }
                return
            }

            if (status != BluetoothGatt.GATT_SUCCESS) {
                _events.tryEmit("BLE link dropped (GATT status $status)")
                disconnectInternal(emitEvent = false)
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    _connectionState.value = BleConnectionState.DISCOVERING_SERVICES
                    if (!hasConnectPermission()) {
                        disconnectInternal(emitEvent = false)
                        return
                    }
                    try {
                        // Request 247-byte ATT MTU so 40-byte SensorPackets arrive intact.
                        val mtuRequested = gatt.requestMtu(SignGloveContract.REQUESTED_MTU)
                        if (!mtuRequested) {
                            gatt.discoverServices()
                        }
                    } catch (_: SecurityException) {
                        disconnectInternal(emitEvent = false)
                    }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    _events.tryEmit("SignGlove disconnected")
                    disconnectInternal(emitEvent = false)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (gatt != activeGatt) return
            _negotiatedMtu.value = mtu
            if (mtu < SignGloveContract.SENSOR_PACKET_BYTES + 3) {
                _events.tryEmit("Warning: ATT MTU is $mtu bytes (need >= 43 for C1.0 packets)")
            }
            if (hasConnectPermission()) {
                try {
                    gatt.discoverServices()
                } catch (_: SecurityException) {
                    disconnectInternal(emitEvent = false)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (gatt != activeGatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _events.tryEmit("Service discovery failed (status $status)")
                disconnectInternal(emitEvent = false)
                return
            }

            val service = gatt.getService(SignGloveContract.SERVICE_UUID)
            if (service == null) {
                _events.tryEmit("SignGlove C1.0 service (7d5a0001) not found on device")
                disconnectInternal(emitEvent = false)
                return
            }

            sensorChar = service.getCharacteristic(SignGloveContract.SENSOR_UUID)
            controlChar = service.getCharacteristic(SignGloveContract.CONTROL_UUID)
            statusChar = service.getCharacteristic(SignGloveContract.STATUS_UUID)

            if (sensorChar == null || controlChar == null || statusChar == null) {
                _events.tryEmit("Incomplete C1.0 characteristics on device")
                disconnectInternal(emitEvent = false)
                return
            }

            if (hasConnectPermission()) {
                try {
                    gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                } catch (_: SecurityException) {
                }
            }

            _connectionState.value = BleConnectionState.CONNECTED
            _events.tryEmit("Connected to ${_connectedDeviceName.value ?: "SignGlove"}")

            // Serialized GATT initialization: enable STATUS notify -> SENSOR notify -> GET_STATUS -> optional START
            statusChar?.let { enqueueGattOp(GattOperation.EnableNotify(it)) }
            sensorChar?.let { enqueueGattOp(GattOperation.EnableNotify(it)) }
            controlChar?.let { control ->
                enqueueGattOp(
                    GattOperation.WriteCharacteristic(
                        control,
                        SignGloveContract.getStatusCommand()
                    )
                )
                if (autoStartOnConnect) {
                    enqueueGattOp(
                        GattOperation.WriteCharacteristic(
                            control,
                            SignGloveContract.startSensorsCommand(50)
                        )
                    )
                }
            }

            mainHandler.removeCallbacks(rssiPollRunnable)
            mainHandler.post(rssiPollRunnable)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (gatt != activeGatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _events.tryEmit("Failed to enable notifications (status $status)")
            }
            onGattOpCompleted()
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (gatt != activeGatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _events.tryEmit("Control write failed (status $status)")
            }
            onGattOpCompleted()
        }

        // Android 13+ (API 33+)
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (gatt != activeGatt) return
            handleCharacteristicPayload(characteristic.uuid, value)
        }

        // Legacy API 24-32
        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (gatt != activeGatt) return
            val bytes = characteristic.value ?: return
            handleCharacteristicPayload(characteristic.uuid, bytes)
        }

        // Android 13+ (API 33+)
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            if (gatt != activeGatt) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                handleCharacteristicPayload(characteristic.uuid, value)
            }
            onGattOpCompleted()
        }

        // Legacy API 24-32
        @Deprecated("Deprecated in API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (gatt != activeGatt) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                characteristic.value?.let { handleCharacteristicPayload(characteristic.uuid, it) }
            }
            onGattOpCompleted()
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (gatt != activeGatt) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                _rssiDbm.value = rssi
            }
        }
    }

    private fun handleCharacteristicPayload(uuid: java.util.UUID, bytes: ByteArray) {
        when (uuid) {
            SignGloveContract.SENSOR_UUID -> {
                SignGloveContract.parseSensorPacket(bytes)?.let { packet ->
                    _sensorPackets.tryEmit(packet)
                }
            }

            SignGloveContract.STATUS_UUID -> {
                SignGloveContract.parseStatusPacket(bytes)?.let { status ->
                    _statusPackets.update { status }
                }
            }
        }
    }

    private sealed interface GattOperation {
        data class EnableNotify(val characteristic: BluetoothGattCharacteristic) : GattOperation
        data class WriteCharacteristic(
            val characteristic: BluetoothGattCharacteristic,
            val payload: ByteArray
        ) : GattOperation
    }

    private fun enqueueGattOp(op: GattOperation) {
        synchronized(gattQueueLock) {
            gattQueue.addLast(op)
            if (!gattOpInFlight) {
                drainNextGattOpLocked()
            }
        }
    }

    private fun onGattOpCompleted() {
        synchronized(gattQueueLock) {
            gattOpInFlight = false
            drainNextGattOpLocked()
        }
    }

    private fun clearGattQueue() {
        synchronized(gattQueueLock) {
            gattQueue.clear()
            gattOpInFlight = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun drainNextGattOpLocked() {
        val gatt = activeGatt ?: run {
            gattQueue.clear()
            gattOpInFlight = false
            return
        }
        if (!hasConnectPermission()) {
            gattQueue.clear()
            gattOpInFlight = false
            return
        }
        val next = gattQueue.pollFirst() ?: return
        gattOpInFlight = true

        val dispatched = when (next) {
            is GattOperation.EnableNotify -> {
                val okNotify = gatt.setCharacteristicNotification(next.characteristic, true)
                val cccd = next.characteristic.getDescriptor(SignGloveContract.CCCD_UUID)
                if (!okNotify || cccd == null) {
                    false
                } else {
                    writeDescriptorCompat(gatt, cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                }
            }

            is GattOperation.WriteCharacteristic -> {
                writeCharacteristicCompat(gatt, next.characteristic, next.payload)
            }
        }

        if (!dispatched) {
            gattOpInFlight = false
            drainNextGattOpLocked()
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun writeDescriptorCompat(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray
    ): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, value) == BluetoothGatt.GATT_SUCCESS
            } else {
                descriptor.value = value
                gatt.writeDescriptor(descriptor)
            }
        } catch (_: SecurityException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun writeCharacteristicCompat(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        payload: ByteArray
    ): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(
                    characteristic,
                    payload,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                ) == BluetoothGatt.GATT_SUCCESS
            } else {
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                characteristic.value = payload
                gatt.writeCharacteristic(characteristic)
            }
        } catch (_: SecurityException) {
            false
        }
    }

    companion object {
        private const val SCAN_DURATION_MS = 15_000L
        private const val RSSI_POLL_INTERVAL_MS = 2_500L
    }
}

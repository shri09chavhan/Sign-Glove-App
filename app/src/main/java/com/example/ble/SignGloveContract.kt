package com.example.ble

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * SignGlove BLE Protocol Contract C1.0 / C1.1.
 * Matches ESP32-C3 SuperMini / NimBLE-Arduino 2.x firmware verbatim.
 */
object SignGloveContract {
    val SERVICE_UUID: UUID = UUID.fromString("7d5a0001-3b6e-4f1a-9c2d-5e8a1b4c7f90")
    val SENSOR_UUID: UUID = UUID.fromString("7d5a0002-3b6e-4f1a-9c2d-5e8a1b4c7f90")
    val CONTROL_UUID: UUID = UUID.fromString("7d5a0003-3b6e-4f1a-9c2d-5e8a1b4c7f90")
    val STATUS_UUID: UUID = UUID.fromString("7d5a0004-3b6e-4f1a-9c2d-5e8a1b4c7f90")
    val AUDIO_UUID: UUID = UUID.fromString("7d5a0005-3b6e-4f1a-9c2d-5e8a1b4c7f90")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val DEVICE_NAME_PREFIX = "SignGlove"
    const val REQUESTED_MTU = 247
    const val SENSOR_PACKET_BYTES = 40
    const val STATUS_PACKET_BYTES = 11

    // C1.1 BLE PCM Audio constants (16 kHz mono signed 16-bit LE PCM)
    const val AUDIO_SAMPLE_RATE_HZ = 16_000
    const val AUDIO_BYTES_PER_SECOND = AUDIO_SAMPLE_RATE_HZ * 2
    const val AUDIO_HEADER_BYTES = 4
    // Capped at 240 B (<= 244 B ATT payload for ESP32 MTU 247) so Android 14+ larger MTUs never overrun BLE_ATT_PAYLOAD_MAX
    const val AUDIO_MAX_ATT_PAYLOAD_BYTES = 240

    // Control opcodes written to CONTROL_UUID
    const val OPCODE_START_SENSORS: Byte = 0x01
    const val OPCODE_STOP_SENSORS: Byte = 0x02
    const val OPCODE_GET_STATUS: Byte = 0x40
    const val OPCODE_AUDIO_START: Byte = 0x50
    const val OPCODE_AUDIO_STOP: Byte = 0x51
    const val DEFAULT_RATE_HZ_ARG: Byte = 0x32 // 50 Hz (matches firmware log "01 32")

    // MPU6050 scales configured in initImu():
    // Reg 0x1C = 0x08 -> AFS_SEL = 1 (+/- 4 g) -> 8192 LSB/g
    // Reg 0x1B = 0x08 -> FS_SEL  = 1 (+/- 500 deg/s) -> 65.5 LSB/(deg/s)
    const val ACCEL_LSB_PER_G = 8192f
    const val GYRO_LSB_PER_DPS = 65.5f
    const val FLEX_ADC_MAX_MV = 3300

    val FINGER_LABELS = listOf("Thumb", "Index", "Middle", "Ring", "Pinky")
    val FINGER_PINS = listOf("GPIO 0", "GPIO 1", "GPIO 2", "GPIO 3", "GPIO 4")

    fun startSensorsCommand(rateHz: Int = 50): ByteArray =
        byteArrayOf(OPCODE_START_SENSORS, rateHz.coerceIn(1, 255).toByte())

    fun stopSensorsCommand(): ByteArray = byteArrayOf(OPCODE_STOP_SENSORS)

    fun getStatusCommand(): ByteArray = byteArrayOf(OPCODE_GET_STATUS)

    fun audioStartCommand(): ByteArray = byteArrayOf(OPCODE_AUDIO_START)

    fun audioStopCommand(): ByteArray = byteArrayOf(OPCODE_AUDIO_STOP)

    /**
     * Computes maximum even PCM byte count per BLE AUDIO packet for the negotiated ATT MTU.
     * Guarantees: totalPacketBytes > 4, totalPacketBytes <= AUDIO_MAX_ATT_PAYLOAD_BYTES, and (pcmBytes & 1) == 0.
     */
    fun computeAudioPcmChunkBytes(negotiatedMtu: Int): Int {
        val maxPayload = minOf((negotiatedMtu - 3).coerceAtLeast(20), AUDIO_MAX_ATT_PAYLOAD_BYTES)
        val rawPcm = (maxPayload - AUDIO_HEADER_BYTES).coerceAtLeast(2)
        return rawPcm and 1.inv() // enforce even byte count (16-bit samples)
    }

    /**
     * Builds a C1.1 AUDIO characteristic payload:
     *   bytes 0..3: uint32_t seq (little-endian, strictly increasing)
     *   bytes 4..N: 16 kHz mono signed 16-bit LE PCM (even length)
     */
    fun buildAudioPacket(seq: Long, pcmData: ByteArray, offset: Int, length: Int): ByteArray {
        val evenLen = length and 1.inv()
        require(evenLen >= 2) { "Audio PCM slice must contain at least 1 sample (2 bytes)" }
        val packet = ByteArray(AUDIO_HEADER_BYTES + evenLen)
        packet[0] = (seq and 0xFF).toByte()
        packet[1] = ((seq ushr 8) and 0xFF).toByte()
        packet[2] = ((seq ushr 16) and 0xFF).toByte()
        packet[3] = ((seq ushr 24) and 0xFF).toByte()
        pcmData.copyInto(packet, destinationOffset = AUDIO_HEADER_BYTES, startIndex = offset, endIndex = offset + evenLen)
        return packet
    }

    /**
     * Decodes a packed 40-byte little-endian C1.0 SensorPacket:
     *   uint16_t seq
     *   uint32_t t_ms
     *   uint16_t flex_mv[5]
     *   int16_t  imu1[6]
     *   int16_t  imu2[6]
     */
    fun parseSensorPacket(bytes: ByteArray): SensorPacket? {
        if (bytes.size < SENSOR_PACKET_BYTES) return null
        val buf = ByteBuffer.wrap(bytes, 0, SENSOR_PACKET_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        val seq = buf.short.toInt() and 0xFFFF
        val timestampMs = buf.int.toLong() and 0xFFFFFFFFL
        val flexMv = List(5) { buf.short.toInt() and 0xFFFF }
        val imu1 = ImuReading(
            axRaw = buf.short.toInt(),
            ayRaw = buf.short.toInt(),
            azRaw = buf.short.toInt(),
            gxRaw = buf.short.toInt(),
            gyRaw = buf.short.toInt(),
            gzRaw = buf.short.toInt()
        )
        val imu2 = ImuReading(
            axRaw = buf.short.toInt(),
            ayRaw = buf.short.toInt(),
            azRaw = buf.short.toInt(),
            gxRaw = buf.short.toInt(),
            gyRaw = buf.short.toInt(),
            gzRaw = buf.short.toInt()
        )
        return SensorPacket(
            seq = seq,
            timestampMs = timestampMs,
            flexMv = flexMv,
            imu1 = imu1,
            imu2 = imu2,
            rawBytes = bytes.copyOf(SENSOR_PACKET_BYTES)
        )
    }

    /**
     * Decodes a packed 11-byte little-endian C1.0 StatusPacket:
     *   uint8_t  type        (0x01 = status)
     *   uint16_t battery_mv  (0 until battery divider connected)
     *   uint8_t  battery_pct
     *   uint8_t  mode        (0 IDLE, 1 SIGN)
     *   uint8_t  flags       (bit 0 IMU1 OK, bit 1 IMU2 OK)
     *   uint16_t audio_free
     *   uint8_t  fw_major
     *   uint8_t  fw_minor
     *   uint8_t  caps
     */
    fun parseStatusPacket(bytes: ByteArray): StatusPacket? {
        if (bytes.size < STATUS_PACKET_BYTES) return null
        val buf = ByteBuffer.wrap(bytes, 0, STATUS_PACKET_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        val type = buf.get().toInt() and 0xFF
        val batteryMv = buf.short.toInt() and 0xFFFF
        val batteryPct = buf.get().toInt() and 0xFF
        val mode = buf.get().toInt() and 0xFF
        val flags = buf.get().toInt() and 0xFF
        val audioFree = buf.short.toInt() and 0xFFFF
        val fwMajor = buf.get().toInt() and 0xFF
        val fwMinor = buf.get().toInt() and 0xFF
        val caps = buf.get().toInt() and 0xFF
        return StatusPacket(
            type = type,
            batteryMv = batteryMv,
            batteryPct = batteryPct,
            mode = mode,
            flags = flags,
            audioFree = audioFree,
            fwMajor = fwMajor,
            fwMinor = fwMinor,
            caps = caps,
            rawBytes = bytes.copyOf(STATUS_PACKET_BYTES)
        )
    }

    /**
     * Computes lost packets between two uint16 sequence numbers with 16-bit wraparound.
     */
    fun computeSeqGap(previousSeq: Int, currentSeq: Int): Int {
        val delta = (currentSeq - previousSeq) and 0xFFFF
        return if (delta <= 1) 0 else delta - 1
    }

    fun formatHex(bytes: ByteArray): String =
        bytes.joinToString(" ") { b -> "%02X".format(b.toInt() and 0xFF) }
}

data class ImuReading(
    val axRaw: Int = 0,
    val ayRaw: Int = 0,
    val azRaw: Int = 0,
    val gxRaw: Int = 0,
    val gyRaw: Int = 0,
    val gzRaw: Int = 0
) {
    val axG: Float get() = axRaw / SignGloveContract.ACCEL_LSB_PER_G
    val ayG: Float get() = ayRaw / SignGloveContract.ACCEL_LSB_PER_G
    val azG: Float get() = azRaw / SignGloveContract.ACCEL_LSB_PER_G

    val gxDps: Float get() = gxRaw / SignGloveContract.GYRO_LSB_PER_DPS
    val gyDps: Float get() = gyRaw / SignGloveContract.GYRO_LSB_PER_DPS
    val gzDps: Float get() = gzRaw / SignGloveContract.GYRO_LSB_PER_DPS

    val accelMagnitudeG: Float
        get() = sqrt(axG * axG + ayG * ayG + azG * azG)

    /** Estimated roll in degrees from accelerometer gravity vector. */
    val rollDeg: Float
        get() = Math.toDegrees(atan2(ayG.toDouble(), azG.toDouble())).toFloat()

    /** Estimated pitch in degrees from accelerometer gravity vector. */
    val pitchDeg: Float
        get() = Math.toDegrees(
            atan2((-axG).toDouble(), sqrt((ayG * ayG + azG * azG).toDouble()))
        ).toFloat()
}

data class SensorPacket(
    val seq: Int,
    val timestampMs: Long,
    val flexMv: List<Int>,
    val imu1: ImuReading,
    val imu2: ImuReading,
    val rawBytes: ByteArray = ByteArray(0)
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SensorPacket) return false
        return seq == other.seq &&
            timestampMs == other.timestampMs &&
            flexMv == other.flexMv &&
            imu1 == other.imu1 &&
            imu2 == other.imu2 &&
            rawBytes.contentEquals(other.rawBytes)
    }

    override fun hashCode(): Int {
        var result = seq
        result = 31 * result + timestampMs.hashCode()
        result = 31 * result + flexMv.hashCode()
        result = 31 * result + imu1.hashCode()
        result = 31 * result + imu2.hashCode()
        result = 31 * result + rawBytes.contentHashCode()
        return result
    }
}

data class StatusPacket(
    val type: Int,
    val batteryMv: Int,
    val batteryPct: Int,
    val mode: Int,
    val flags: Int,
    val audioFree: Int,
    val fwMajor: Int,
    val fwMinor: Int,
    val caps: Int,
    val rawBytes: ByteArray = ByteArray(0)
) {
    val isSigningMode: Boolean get() = mode == 1
    val modeLabel: String get() = when (mode) {
        0 -> "IDLE"
        1 -> "SIGN"
        else -> "MODE $mode"
    }
    val imu1Ok: Boolean get() = (flags and 0x01) != 0
    val imu2Ok: Boolean get() = (flags and 0x02) != 0
    val hasAudioPlayback: Boolean get() = (caps and 0x01) != 0
    val firmwareVersion: String get() = "v$fwMajor.$fwMinor"
    val hasBatteryReading: Boolean get() = batteryMv > 0

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StatusPacket) return false
        return type == other.type &&
            batteryMv == other.batteryMv &&
            batteryPct == other.batteryPct &&
            mode == other.mode &&
            flags == other.flags &&
            audioFree == other.audioFree &&
            fwMajor == other.fwMajor &&
            fwMinor == other.fwMinor &&
            caps == other.caps &&
            rawBytes.contentEquals(other.rawBytes)
    }

    override fun hashCode(): Int {
        var result = type
        result = 31 * result + batteryMv
        result = 31 * result + batteryPct
        result = 31 * result + mode
        result = 31 * result + flags
        result = 31 * result + audioFree
        result = 31 * result + fwMajor
        result = 31 * result + fwMinor
        result = 31 * result + caps
        result = 31 * result + rawBytes.contentHashCode()
        return result
    }
}

data class DiscoveredDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val advertisesSignGloveService: Boolean,
    val lastSeenMs: Long
) {
    val isLikelySignGlove: Boolean
        get() = advertisesSignGloveService ||
            name.startsWith(SignGloveContract.DEVICE_NAME_PREFIX, ignoreCase = true)
}

enum class BleConnectionState {
    DISCONNECTED,
    CONNECTING,
    DISCOVERING_SERVICES,
    CONNECTED
}

data class LinkMetrics(
    val packetRateHz: Float = 0f,
    val totalPackets: Long = 0L,
    val droppedPackets: Long = 0L,
    val negotiatedMtu: Int = 23,
    val rssiDbm: Int? = null,
    val lastSeq: Int? = null,
    val lastTimestampMs: Long? = null
)

data class FlexCalibration(
    val flatMv: List<Int> = List(5) { 0 },
    val bentMv: List<Int> = List(5) { SignGloveContract.FLEX_ADC_MAX_MV },
    val hasFlatCapture: Boolean = false,
    val hasBentCapture: Boolean = false
) {
    /**
     * Computes normalized bend fraction [0f..1f] for finger [index].
     * Works whether voltage rises OR falls on bend (depends on voltage divider polarity).
     */
    fun normalizedBend(index: Int, mv: Int): Float {
        val a = flatMv.getOrElse(index) { 0 }
        val b = bentMv.getOrElse(index) { SignGloveContract.FLEX_ADC_MAX_MV }
        val span = b - a
        if (kotlin.math.abs(span) < 20) {
            return (mv.toFloat() / SignGloveContract.FLEX_ADC_MAX_MV).coerceIn(0f, 1f)
        }
        return ((mv - a).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }
}

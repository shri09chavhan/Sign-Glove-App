package com.example

import com.example.ble.FlexCalibration
import com.example.ble.SignGloveContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SignGloveContractTest {

    @Test
    fun parseSensorPacket_decodesExact40ByteLittleEndianWireFormat() {
        val buf = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(65534.toShort())          // uint16 seq = 65534
        buf.putInt(0x000186A0)                 // uint32 t_ms = 100000
        // 5 flex channels in mV
        buf.putShort(410.toShort())
        buf.putShort(1250.toShort())
        buf.putShort(2100.toShort())
        buf.putShort(2950.toShort())
        buf.putShort(3290.toShort())
        // IMU1: ax=8192 (+1.0g), ay=-4096 (-0.5g), az=0, gx=655 (+10 dps), gy=-1310 (-20 dps), gz=0
        buf.putShort(8192.toShort())
        buf.putShort((-4096).toShort())
        buf.putShort(0.toShort())
        buf.putShort(655.toShort())
        buf.putShort((-1310).toShort())
        buf.putShort(0.toShort())
        // IMU2: ax=0, ay=0, az=-8192 (-1.0g), gx=0, gy=0, gz=3275 (+50 dps)
        buf.putShort(0.toShort())
        buf.putShort(0.toShort())
        buf.putShort((-8192).toShort())
        buf.putShort(0.toShort())
        buf.putShort(0.toShort())
        buf.putShort(3275.toShort())

        val packet = SignGloveContract.parseSensorPacket(buf.array())
        assertNotNull(packet)
        packet!!

        assertEquals(65534, packet.seq)
        assertEquals(100000L, packet.timestampMs)
        assertEquals(listOf(410, 1250, 2100, 2950, 3290), packet.flexMv)

        assertEquals(1.0f, packet.imu1.axG, 0.001f)
        assertEquals(-0.5f, packet.imu1.ayG, 0.001f)
        assertEquals(10.0f, packet.imu1.gxDps, 0.01f)
        assertEquals(-20.0f, packet.imu1.gyDps, 0.01f)

        assertEquals(-1.0f, packet.imu2.azG, 0.001f)
        assertEquals(50.0f, packet.imu2.gzDps, 0.01f)
    }

    @Test
    fun parseSensorPacket_rejectsTruncatedPayload() {
        assertNull(SignGloveContract.parseSensorPacket(ByteArray(20)))
    }

    @Test
    fun parseStatusPacket_decodesExact11ByteLittleEndianWireFormat() {
        val buf = ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0x01)                  // type
        buf.putShort(3950.toShort())   // battery_mv
        buf.put(84.toByte())           // battery_pct
        buf.put(1.toByte())            // mode = SIGN
        buf.put(0x01.toByte())         // flags: IMU1 OK, IMU2 NOT FOUND
        buf.putShort(0.toShort())      // audio_free
        buf.put(1.toByte())            // fw_major
        buf.put(0.toByte())            // fw_minor
        buf.put(0.toByte())            // caps

        val status = SignGloveContract.parseStatusPacket(buf.array())
        assertNotNull(status)
        status!!

        assertEquals(1, status.type)
        assertEquals(3950, status.batteryMv)
        assertEquals(84, status.batteryPct)
        assertTrue(status.isSigningMode)
        assertTrue(status.imu1Ok)
        assertFalse(status.imu2Ok)
        assertEquals("v1.0", status.firmwareVersion)
    }

    @Test
    fun computeSeqGap_handlesUint16WrapAround() {
        assertEquals(0, SignGloveContract.computeSeqGap(10, 11))
        assertEquals(0, SignGloveContract.computeSeqGap(65535, 0))
        assertEquals(2, SignGloveContract.computeSeqGap(65534, 1))
        assertEquals(3, SignGloveContract.computeSeqGap(100, 104))
    }

    @Test
    fun flexCalibration_supportsBothRisingAndFallingVoltageDividers() {
        val rising = FlexCalibration(
            flatMv = listOf(1000, 1000, 1000, 1000, 1000),
            bentMv = listOf(2000, 2000, 2000, 2000, 2000),
            hasFlatCapture = true,
            hasBentCapture = true
        )
        assertEquals(0.5f, rising.normalizedBend(0, 1500), 0.001f)

        val falling = FlexCalibration(
            flatMv = listOf(2500, 2500, 2500, 2500, 2500),
            bentMv = listOf(1500, 1500, 1500, 1500, 1500),
            hasFlatCapture = true,
            hasBentCapture = true
        )
        assertEquals(0.5f, falling.normalizedBend(0, 2000), 0.001f)
    }
}

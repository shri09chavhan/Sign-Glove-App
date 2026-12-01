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

    @Test
    fun buildAudioPacket_encodesLittleEndianUint32SeqAndEvenPcmPayload() {
        val pcm = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66)
        val packet = SignGloveContract.buildAudioPacket(seq = 0x01020304L, pcmData = pcm, offset = 0, length = 6)

        assertEquals(10, packet.size)
        assertEquals(0x04.toByte(), packet[0])
        assertEquals(0x03.toByte(), packet[1])
        assertEquals(0x02.toByte(), packet[2])
        assertEquals(0x01.toByte(), packet[3])
        assertEquals(0x11.toByte(), packet[4])
        assertEquals(0x66.toByte(), packet[9])
    }

    @Test
    fun computeAudioPcmChunkBytes_respectsMtuAndEsp32CapAndEvenAlignment() {
        // Default 247 MTU -> max 240 B payload -> 236 B PCM (even)
        assertEquals(236, SignGloveContract.computeAudioPcmChunkBytes(247))
        // Android 14+ 517 MTU -> still capped at 240 B payload -> 236 B PCM
        assertEquals(236, SignGloveContract.computeAudioPcmChunkBytes(517))
        // Legacy 23 MTU -> 20 B payload -> 16 B PCM (even)
        assertEquals(16, SignGloveContract.computeAudioPcmChunkBytes(23))
        // Odd MTU -> still produces even PCM length
        assertEquals(0, SignGloveContract.computeAudioPcmChunkBytes(186) and 1)
    }

    @Test
    fun parseStatusPacket_decodesC11AudioCapabilitiesAndRingFree() {
        val buf = ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0x01)
        buf.putShort(0)
        buf.put(0)
        buf.put(1) // SIGN
        buf.put(3) // IMU1 + IMU2 OK
        buf.putShort(12288.toShort()) // audio_free
        buf.put(1) // fw_major
        buf.put(1) // fw_minor
        buf.put(1) // caps bit 0: BLE PCM playback available

        val status = SignGloveContract.parseStatusPacket(buf.array())
        assertNotNull(status)
        status!!
        assertEquals(12288, status.audioFree)
        assertEquals("v1.1", status.firmwareVersion)
        assertTrue(status.hasAudioPlayback)
    }

    @Test
    fun pcmAudioConverter_generatesValid16kMonoTestAudioAndConvertsStereoWav() {
        val chime = com.example.audio.PcmAudioConverter.generateTestAudio(
            com.example.audio.TestAudioPattern.CHIME
        )
        assertEquals(16_000, chime.sampleRateHz)
        assertEquals(0, chime.pcmBytes.size and 1)
        assertTrue(chime.durationMs in 950..1150)
        assertEquals(64, chime.waveformPreview.size)

        // Build a synthetic 32 kHz stereo 16-bit PCM WAV (3200 frames = 100 ms)
        val srcRate = 32_000
        val frames = 3_200
        val dataBytes = frames * 2 * 2
        val wav = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray(Charsets.US_ASCII))
        wav.putInt(36 + dataBytes)
        wav.put("WAVE".toByteArray(Charsets.US_ASCII))
        wav.put("fmt ".toByteArray(Charsets.US_ASCII))
        wav.putInt(16)            // PCM fmt chunk size
        wav.putShort(1)           // PCM format
        wav.putShort(2)           // Stereo
        wav.putInt(srcRate)
        wav.putInt(srcRate * 4)   // Byte rate
        wav.putShort(4)           // Block align
        wav.putShort(16)          // Bits per sample
        wav.put("data".toByteArray(Charsets.US_ASCII))
        wav.putInt(dataBytes)
        for (i in 0 until frames) {
            val s = (kotlin.math.sin(2.0 * kotlin.math.PI * 440.0 * i / srcRate) * 16000.0).toInt().toShort()
            wav.putShort(s) // L
            wav.putShort(s) // R
        }

        val converted = com.example.audio.PcmAudioConverter.wavTo16kMonoPcm(wav.array(), "TestWav")
        assertEquals(16_000, converted.sampleRateHz)
        assertEquals(0, converted.pcmBytes.size and 1)
        // 100 ms at 16 kHz = ~1600 samples = ~3200 bytes
        assertTrue("Expected ~100ms duration, got ${converted.durationMs}ms", converted.durationMs in 85..115)
    }
}

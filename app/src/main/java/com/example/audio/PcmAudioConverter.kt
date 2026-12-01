package com.example.audio

import com.example.ble.SignGloveContract
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

enum class TestAudioPattern(val label: String, val description: String) {
    CHIME("Chime", "3-note ascending confirmation melody (1.1 s)"),
    TONE_440("440 Hz", "Pure 440 Hz sine reference tone (1.0 s)"),
    SWEEP("Sweep", "300–1800 Hz frequency sweep for speaker check (1.3 s)")
}

data class PreparedPcmAudio(
    val pcmBytes: ByteArray,
    val sampleRateHz: Int = SignGloveContract.AUDIO_SAMPLE_RATE_HZ,
    val durationMs: Int,
    val sourceInfo: String,
    val waveformPreview: List<Float>
) {
    val sampleCount: Int get() = pcmBytes.size / 2

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PreparedPcmAudio) return false
        return sampleRateHz == other.sampleRateHz &&
            durationMs == other.durationMs &&
            sourceInfo == other.sourceInfo &&
            waveformPreview == other.waveformPreview &&
            pcmBytes.contentEquals(other.pcmBytes)
    }

    override fun hashCode(): Int {
        var result = pcmBytes.contentHashCode()
        result = 31 * result + sampleRateHz
        result = 31 * result + durationMs
        result = 31 * result + sourceInfo.hashCode()
        result = 31 * result + waveformPreview.hashCode()
        return result
    }
}

/**
 * Pure-Kotlin PCM audio pipeline for ESP32-C3 C1.1 BLE speech streaming:
 * - Parses RIFF/WAVE files produced by Android TextToSpeech.synthesizeToFile()
 * - Downmixes stereo to mono and resamples any sample rate to 16,000 Hz signed 16-bit LE PCM
 * - Generates clean built-in test audio signals for MAX98357A speaker verification
 */
object PcmAudioConverter {

    const val TARGET_SAMPLE_RATE = SignGloveContract.AUDIO_SAMPLE_RATE_HZ

    /**
     * Parses a RIFF/WAVE byte array and converts it to 16 kHz mono signed 16-bit little-endian PCM.
     */
    fun wavTo16kMonoPcm(wavBytes: ByteArray, label: String = "TTS"): PreparedPcmAudio {
        require(wavBytes.size >= 44) { "WAV file too small (${wavBytes.size} bytes)" }
        val buf = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN)

        val riff = readFourCc(wavBytes, 0)
        val wave = readFourCc(wavBytes, 8)
        require(riff == "RIFF" && wave == "WAVE") { "Invalid WAV header ($riff/$wave)" }

        var audioFormat = -1
        var numChannels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0

        var pos = 12
        while (pos + 8 <= wavBytes.size) {
            val chunkId = readFourCc(wavBytes, pos)
            val chunkSize = buf.getInt(pos + 4)
            val chunkDataStart = pos + 8
            if (chunkSize < 0 || chunkDataStart > wavBytes.size) break

            when (chunkId) {
                "fmt " -> {
                    require(chunkSize >= 16 && chunkDataStart + 16 <= wavBytes.size) {
                        "Malformed WAV fmt chunk"
                    }
                    audioFormat = buf.getShort(chunkDataStart).toInt() and 0xFFFF
                    numChannels = buf.getShort(chunkDataStart + 2).toInt() and 0xFFFF
                    sampleRate = buf.getInt(chunkDataStart + 4)
                    bitsPerSample = buf.getShort(chunkDataStart + 14).toInt() and 0xFFFF
                }

                "data" -> {
                    dataOffset = chunkDataStart
                    dataSize = minOf(chunkSize, wavBytes.size - chunkDataStart)
                }
            }

            // RIFF chunks are word-aligned (padded to even byte boundary)
            val paddedSize = chunkSize + (chunkSize and 1)
            pos = chunkDataStart + paddedSize
        }

        require(audioFormat == 1 || audioFormat == 3) {
            "Unsupported WAV format code: $audioFormat (expected uncompressed PCM)"
        }
        require(numChannels in 1..2 && sampleRate > 0) {
            "Unsupported WAV channels=$numChannels rate=$sampleRate"
        }
        require(dataOffset >= 0 && dataSize > 0) { "WAV contains no audio data chunk" }

        val monoSamples = decodeToMonoShorts(
            bytes = wavBytes,
            offset = dataOffset,
            length = dataSize,
            audioFormat = audioFormat,
            numChannels = numChannels,
            bitsPerSample = bitsPerSample
        )
        val resampled = resampleLinear(monoSamples, sampleRate, TARGET_SAMPLE_RATE)
        val trimmed = trimSilence(resampled, padSamples = TARGET_SAMPLE_RATE / 25) // keep 40 ms margin
        val normalized = normalizeAndFade(trimmed, targetPeak = 27000)

        val pcmBytes = shortsToLittleEndianBytes(normalized)
        val durationMs = ((normalized.size * 1000L) / TARGET_SAMPLE_RATE).toInt()
        return PreparedPcmAudio(
            pcmBytes = pcmBytes,
            sampleRateHz = TARGET_SAMPLE_RATE,
            durationMs = durationMs,
            sourceInfo = "$label · ${sampleRate}Hz ${numChannels}ch → 16kHz mono",
            waveformPreview = computePreviewPeaks(normalized, buckets = 64)
        )
    }

    /**
     * Generates a clean 16 kHz mono signed 16-bit LE PCM test audio clip for ESP32-C3 / MAX98357A.
     */
    fun generateTestAudio(pattern: TestAudioPattern): PreparedPcmAudio {
        val samples = when (pattern) {
            TestAudioPattern.CHIME -> generateChimeSamples()
            TestAudioPattern.TONE_440 -> generateSineToneSamples(freqHz = 440.0, durationMs = 1000)
            TestAudioPattern.SWEEP -> generateSweepSamples(startHz = 300.0, endHz = 1800.0, durationMs = 1300)
        }
        val pcmBytes = shortsToLittleEndianBytes(samples)
        val durationMs = ((samples.size * 1000L) / TARGET_SAMPLE_RATE).toInt()
        return PreparedPcmAudio(
            pcmBytes = pcmBytes,
            sampleRateHz = TARGET_SAMPLE_RATE,
            durationMs = durationMs,
            sourceInfo = "Test Audio · ${pattern.label} · 16kHz mono PCM",
            waveformPreview = computePreviewPeaks(samples, buckets = 64)
        )
    }

    /**
     * Appends trailing silence (e.g. 200 ms) so ESP32's ring buffer & I2S DMA finish playing
     * the final syllable cleanly before AUDIO_STOP (0x51) mutes MAX98357A.
     */
    fun appendTrailingSilence(pcmBytes: ByteArray, silenceMs: Int = 200): ByteArray {
        val silenceSamples = (TARGET_SAMPLE_RATE * silenceMs) / 1000
        val silenceBytes = silenceSamples * 2
        val out = ByteArray(pcmBytes.size + silenceBytes)
        pcmBytes.copyInto(out)
        return out
    }

    private fun generateChimeSamples(): ShortArray {
        // Ascending C5 (523.25 Hz), E5 (659.25 Hz), G5 (783.99 Hz), C6 (1046.50 Hz)
        val notes = listOf(
            523.25 to 210,
            659.25 to 210,
            783.99 to 210,
            1046.50 to 420
        )
        val totalSamples = notes.sumOf { (_, ms) -> (TARGET_SAMPLE_RATE * ms) / 1000 }
        val out = ShortArray(totalSamples)
        var cursor = 0
        val peak = 22000.0

        for ((freq, ms) in notes) {
            val count = (TARGET_SAMPLE_RATE * ms) / 1000
            val attack = (TARGET_SAMPLE_RATE * 0.012).toInt().coerceAtLeast(1)
            val release = (TARGET_SAMPLE_RATE * 0.060).toInt().coerceAtLeast(1)
            for (i in 0 until count) {
                val t = i.toDouble() / TARGET_SAMPLE_RATE
                val attackEnv = if (i < attack) i.toDouble() / attack else 1.0
                val decayEnv = exp(-2.2 * t)
                val releaseEnv = if (i > count - release) {
                    (count - i).toDouble() / release
                } else {
                    1.0
                }
                val env = attackEnv * decayEnv * releaseEnv
                // Fundamental + gentle 2nd harmonic for warm clarity on small speakers
                val wave = 0.82 * sin(2.0 * PI * freq * t) + 0.18 * sin(2.0 * PI * (freq * 2.0) * t)
                out[cursor + i] = (wave * peak * env).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            cursor += count
        }
        return out
    }

    private fun generateSineToneSamples(freqHz: Double, durationMs: Int): ShortArray {
        val count = (TARGET_SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val fadeSamples = (TARGET_SAMPLE_RATE * 0.020).toInt().coerceAtLeast(1)
        val peak = 20000.0
        for (i in 0 until count) {
            val t = i.toDouble() / TARGET_SAMPLE_RATE
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > count - fadeSamples -> (count - i).toDouble() / fadeSamples
                else -> 1.0
            }
            out[i] = (sin(2.0 * PI * freqHz * t) * peak * env).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun generateSweepSamples(startHz: Double, endHz: Double, durationMs: Int): ShortArray {
        val count = (TARGET_SAMPLE_RATE * durationMs) / 1000
        val durationSec = durationMs / 1000.0
        val out = ShortArray(count)
        val fadeSamples = (TARGET_SAMPLE_RATE * 0.025).toInt().coerceAtLeast(1)
        val peak = 20000.0
        val chirpRate = (endHz - startHz) / durationSec
        for (i in 0 until count) {
            val t = i.toDouble() / TARGET_SAMPLE_RATE
            val phase = 2.0 * PI * (startHz * t + 0.5 * chirpRate * t * t)
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i > count - fadeSamples -> (count - i).toDouble() / fadeSamples
                else -> 1.0
            }
            out[i] = (sin(phase) * peak * env).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun decodeToMonoShorts(
        bytes: ByteArray,
        offset: Int,
        length: Int,
        audioFormat: Int,
        numChannels: Int,
        bitsPerSample: Int
    ): ShortArray {
        val bytesPerSample = bitsPerSample / 8
        require(bytesPerSample in listOf(1, 2, 4)) { "Unsupported WAV bit depth: $bitsPerSample" }
        val frameSize = bytesPerSample * numChannels
        val frameCount = length / frameSize
        val out = ShortArray(frameCount)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        for (frame in 0 until frameCount) {
            val base = offset + frame * frameSize
            var sum = 0
            for (ch in 0 until numChannels) {
                val samplePos = base + ch * bytesPerSample
                val sampleVal: Int = when {
                    audioFormat == 1 && bitsPerSample == 16 -> buf.getShort(samplePos).toInt()
                    audioFormat == 1 && bitsPerSample == 8 -> {
                        ((bytes[samplePos].toInt() and 0xFF) - 128) shl 8
                    }
                    audioFormat == 3 && bitsPerSample == 32 -> {
                        (buf.getFloat(samplePos).coerceIn(-1f, 1f) * 32767f).roundToInt()
                    }
                    else -> throw IllegalArgumentException(
                        "Unsupported WAV encoding: format=$audioFormat bits=$bitsPerSample"
                    )
                }
                sum += sampleVal
            }
            out[frame] = (sum / numChannels)
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    internal fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = ((input.size.toDouble() / ratio).roundToInt()).coerceAtLeast(1)
        val out = ShortArray(outLen)
        val maxIdx = input.size - 1

        // When downsampling, average a small anti-aliasing window around the source position
        val halfWin = if (ratio > 1.35) (ratio / 2.0).toInt().coerceAtLeast(1) else 0

        for (i in 0 until outLen) {
            val srcPos = i * ratio
            if (halfWin > 0) {
                val center = srcPos.roundToInt().coerceIn(0, maxIdx)
                val lo = (center - halfWin).coerceAtLeast(0)
                val hi = (center + halfWin).coerceAtMost(maxIdx)
                var acc = 0L
                for (k in lo..hi) acc += input[k].toLong()
                out[i] = (acc / (hi - lo + 1)).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            } else {
                val idx0 = srcPos.toInt().coerceIn(0, maxIdx)
                val idx1 = (idx0 + 1).coerceAtMost(maxIdx)
                val frac = srcPos - idx0
                val interpolated = input[idx0] * (1.0 - frac) + input[idx1] * frac
                out[i] = interpolated.roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        }
        return out
    }

    private fun trimSilence(samples: ShortArray, threshold: Int = 220, padSamples: Int = 640): ShortArray {
        if (samples.isEmpty()) return samples
        var first = 0
        while (first < samples.size && abs(samples[first].toInt()) < threshold) first++
        if (first >= samples.size) return samples // all quiet, keep as-is

        var last = samples.size - 1
        while (last > first && abs(samples[last].toInt()) < threshold) last--

        val start = (first - padSamples).coerceAtLeast(0)
        val end = (last + padSamples).coerceAtMost(samples.size - 1)
        return samples.copyOfRange(start, end + 1)
    }

    private fun normalizeAndFade(samples: ShortArray, targetPeak: Int): ShortArray {
        if (samples.isEmpty()) return samples
        var maxAbs = 0
        for (s in samples) {
            val a = abs(s.toInt())
            if (a > maxAbs) maxAbs = a
        }
        val gain = if (maxAbs > 500) {
            (targetPeak.toFloat() / maxAbs.toFloat()).coerceIn(0.6f, 2.8f)
        } else {
            1f
        }
        val fadeSamples = minOf(80, samples.size / 6) // ~5 ms fade at 16 kHz
        val out = ShortArray(samples.size)
        for (i in samples.indices) {
            val env = when {
                fadeSamples > 0 && i < fadeSamples -> i.toFloat() / fadeSamples
                fadeSamples > 0 && i >= samples.size - fadeSamples -> (samples.size - 1 - i).toFloat() / fadeSamples
                else -> 1f
            }
            out[i] = (samples[i] * gain * env).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    fun shortsToLittleEndianBytes(samples: ShortArray): ByteArray {
        val out = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val s = samples[i].toInt()
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s ushr 8) and 0xFF).toByte()
        }
        return out
    }

    fun computePreviewPeaks(samples: ShortArray, buckets: Int = 64): List<Float> {
        if (samples.isEmpty() || buckets <= 0) return List(buckets) { 0f }
        val step = (samples.size.toFloat() / buckets).coerceAtLeast(1f)
        return List(buckets) { b ->
            val start = (b * step).toInt().coerceIn(0, samples.size - 1)
            val end = ((b + 1) * step).toInt().coerceIn(start + 1, samples.size)
            var peak = 0
            for (i in start until end) {
                val a = abs(samples[i].toInt())
                if (a > peak) peak = a
            }
            (peak / 32768f).coerceIn(0f, 1f)
        }
    }

    private fun readFourCc(bytes: ByteArray, offset: Int): String =
        String(bytes, offset, 4, Charsets.US_ASCII)
}

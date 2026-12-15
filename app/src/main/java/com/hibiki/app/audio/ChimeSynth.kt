package com.hibiki.app.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Kotlin procedural PCM synthesizer and WAV encoder for Hibiki's Japanese Yo pentatonic scale.
 * Zero Android dependencies so all synthesis math runs directly on the JVM.
 */
object ChimeSynth {

    const val DEFAULT_SAMPLE_RATE = 44100
    const val BELL_DURATION_SEC = 0.85f
    const val WOOD_TAP_DURATION_SEC = 0.09f
    const val STONE_TOCK_DURATION_SEC = 0.11f
    const val GATE_SNAP_DURATION_SEC = 0.08f
    const val PORTAL_FIFTH_DURATION_SEC = 0.45f
    const val CLEAR_CHORD_DURATION_SEC = 1.15f

    fun expectedWavByteCount(
        durationSec: Float,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): Long {
        val sampleCount = (durationSec * sampleRate).roundToInt().coerceAtLeast(1)
        return 44L + sampleCount * 2L
    }

    /**
     * Japanese Yo pentatonic scale across two octaves (D4..B5).
     */
    val YO_PENTATONIC_HZ: FloatArray = floatArrayOf(
        293.66f, // D4
        329.63f, // E4
        392.00f, // G4
        440.00f, // A4
        493.88f, // B4
        587.33f, // D5
        659.25f, // E5
        783.99f, // G5
        880.00f, // A5
        987.77f, // B5
    )

    private data class Partial(
        val freqHz: Float,
        val amplitude: Float,
        val decayRate: Float,
    )

    /**
     * Returns the Yo pentatonic chime frequency for [hitIndex], clamping out-of-range indices safely.
     */
    fun chimeFrequencyForHit(hitIndex: Int): Float {
        val clamped = hitIndex.coerceIn(0, YO_PENTATONIC_HZ.lastIndex)
        return YO_PENTATONIC_HZ[clamped]
    }

    /**
     * Maps normalized horizontal position [xNorm] in [0, 1] to stereo `(left, right)` gains
     * comfortably centered within `[0.25f..1.0f]` so side hits remain audible in both ears.
     */
    fun stereoPanVolumes(xNorm: Float): Pair<Float, Float> {
        val x = if (xNorm.isNaN()) 0.5f else xNorm.coerceIn(0f, 1f)
        val left = 1.0f - 0.75f * x
        val right = 0.25f + 0.75f * x
        return left to right
    }

    /**
     * Synthesizes a warm bronze/glass Yo-scale chime using additive partials with an
     * inharmonic 4.2x shimmer partial and click-free attack/release ramps.
     */
    fun synthesizeBellPcm(
        freqHz: Float,
        durationSec: Float = BELL_DURATION_SEC,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): ShortArray {
        val partials = listOf(
            Partial(freqHz = freqHz, amplitude = 0.56f, decayRate = 4.2f),
            Partial(freqHz = freqHz * 2.0f, amplitude = 0.25f, decayRate = 7.5f),
            Partial(freqHz = freqHz * 3.0f, amplitude = 0.11f, decayRate = 11.5f),
            Partial(freqHz = freqHz * 4.2f, amplitude = 0.08f, decayRate = 18.0f),
        )
        return renderAdditive(
            partials = partials,
            durationSec = durationSec,
            sampleRate = sampleRate,
            attackSec = 0.003f,
            fadeOutSec = 0.030f,
            masterGain = 0.85f,
        )
    }

    /**
     * Synthesizes a crisp hinoki-wood wall bounce tap.
     */
    fun synthesizeWoodTapPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val partials = listOf(
            Partial(freqHz = 390f, amplitude = 0.55f, decayRate = 38f),
            Partial(freqHz = 610f, amplitude = 0.30f, decayRate = 52f),
            Partial(freqHz = 940f, amplitude = 0.15f, decayRate = 70f),
        )
        return renderAdditive(
            partials = partials,
            durationSec = WOOD_TAP_DURATION_SEC,
            sampleRate = sampleRate,
            attackSec = 0.0015f,
            fadeOutSec = 0.012f,
            masterGain = 0.75f,
        )
    }

    /**
     * Synthesizes a dense stone bumper tock.
     */
    fun synthesizeStoneTockPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val partials = listOf(
            Partial(freqHz = 215f, amplitude = 0.58f, decayRate = 26f),
            Partial(freqHz = 345f, amplitude = 0.28f, decayRate = 38f),
            Partial(freqHz = 520f, amplitude = 0.14f, decayRate = 54f),
        )
        return renderAdditive(
            partials = partials,
            durationSec = STONE_TOCK_DURATION_SEC,
            sampleRate = sampleRate,
            attackSec = 0.002f,
            fadeOutSec = 0.015f,
            masterGain = 0.80f,
        )
    }

    /**
     * Synthesizes a light bamboo gate snap/flick.
     */
    fun synthesizeGateSnapPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val partials = listOf(
            Partial(freqHz = 740f, amplitude = 0.45f, decayRate = 48f),
            Partial(freqHz = 1380f, amplitude = 0.35f, decayRate = 62f),
            Partial(freqHz = 2150f, amplitude = 0.20f, decayRate = 82f),
        )
        return renderAdditive(
            partials = partials,
            durationSec = GATE_SNAP_DURATION_SEC,
            sampleRate = sampleRate,
            attackSec = 0.001f,
            fadeOutSec = 0.010f,
            masterGain = 0.70f,
        )
    }

    /**
     * Synthesizes an open-fifth shimmer for portal warps (D4 + A4 + D5).
     */
    fun synthesizePortalFifthPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val partials = listOf(
            Partial(freqHz = 293.66f, amplitude = 0.40f, decayRate = 5.5f),
            Partial(freqHz = 440.00f, amplitude = 0.34f, decayRate = 6.2f),
            Partial(freqHz = 587.33f, amplitude = 0.18f, decayRate = 7.8f),
            Partial(freqHz = 880.00f, amplitude = 0.08f, decayRate = 10.5f),
        )
        return renderAdditive(
            partials = partials,
            durationSec = PORTAL_FIFTH_DURATION_SEC,
            sampleRate = sampleRate,
            attackSec = 0.006f,
            fadeOutSec = 0.030f,
            masterGain = 0.80f,
        )
    }

    /**
     * Synthesizes a warm Yo pentatonic chord when a room is cleared.
     */
    fun synthesizeClearChordPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val partials = listOf(
            Partial(freqHz = 293.66f, amplitude = 0.32f, decayRate = 2.6f), // D4
            Partial(freqHz = 440.00f, amplitude = 0.26f, decayRate = 2.9f), // A4
            Partial(freqHz = 587.33f, amplitude = 0.20f, decayRate = 3.4f), // D5
            Partial(freqHz = 659.25f, amplitude = 0.14f, decayRate = 3.8f), // E5
            Partial(freqHz = 880.00f, amplitude = 0.08f, decayRate = 4.6f), // A5
        )
        return renderAdditive(
            partials = partials,
            durationSec = CLEAR_CHORD_DURATION_SEC,
            sampleRate = sampleRate,
            attackSec = 0.010f,
            fadeOutSec = 0.060f,
            masterGain = 0.85f,
        )
    }

    /**
     * Encodes mono 16-bit PCM samples into a complete little-endian RIFF/WAVE byte array.
     */
    fun encodeWav(pcm: ShortArray, sampleRate: Int = DEFAULT_SAMPLE_RATE): ByteArray {
        val dataSize = pcm.size * 2
        val totalSize = 44 + dataSize
        val out = ByteArray(totalSize)

        // RIFF chunk descriptor
        writeAscii(out, 0, "RIFF")
        writeIntLE(out, 4, 36 + dataSize)
        writeAscii(out, 8, "WAVE")

        // fmt sub-chunk (16 bytes for PCM)
        writeAscii(out, 12, "fmt ")
        writeIntLE(out, 16, 16)
        writeShortLE(out, 20, 1) // AudioFormat = 1 (PCM)
        writeShortLE(out, 22, 1) // NumChannels = 1 (Mono)
        writeIntLE(out, 24, sampleRate)
        writeIntLE(out, 28, sampleRate * 2) // ByteRate = SampleRate * NumChannels * BitsPerSample/8
        writeShortLE(out, 32, 2) // BlockAlign = NumChannels * BitsPerSample/8
        writeShortLE(out, 34, 16) // BitsPerSample

        // data sub-chunk
        writeAscii(out, 36, "data")
        writeIntLE(out, 40, dataSize)

        var offset = 44
        for (sample in pcm) {
            val s = sample.toInt()
            out[offset] = (s and 0xFF).toByte()
            out[offset + 1] = ((s ushr 8) and 0xFF).toByte()
            offset += 2
        }
        return out
    }

    private fun renderAdditive(
        partials: List<Partial>,
        durationSec: Float,
        sampleRate: Int,
        attackSec: Float,
        fadeOutSec: Float,
        masterGain: Float,
    ): ShortArray {
        val sampleCount = (durationSec * sampleRate).roundToInt().coerceAtLeast(1)
        val out = ShortArray(sampleCount)
        val twoPi = 2.0 * PI
        val nyquist = sampleRate * 0.48f

        for (i in 0 until sampleCount) {
            val t = i.toFloat() / sampleRate
            val remaining = (sampleCount - 1 - i).toFloat() / sampleRate
            val attack = if (attackSec > 0f && t < attackSec) (t / attackSec).coerceIn(0f, 1f) else 1f
            val release = if (fadeOutSec > 0f && remaining < fadeOutSec) {
                (remaining / fadeOutSec).coerceIn(0f, 1f)
            } else {
                1f
            }

            var sum = 0.0
            for (partial in partials) {
                if (partial.freqHz >= nyquist) continue
                val decay = exp((-partial.decayRate * t).toDouble())
                sum += partial.amplitude * decay * sin(twoPi * partial.freqHz * t)
            }

            val scaled = (sum * attack * release * masterGain * Short.MAX_VALUE)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = scaled.toShort()
        }
        return out
    }

    private fun writeAscii(dst: ByteArray, offset: Int, text: String) {
        for (i in text.indices) {
            dst[offset + i] = text[i].code.toByte()
        }
    }

    private fun writeIntLE(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = (value and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        dst[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        dst[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = (value and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}

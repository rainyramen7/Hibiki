package com.hibiki.app.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Kotlin procedural PCM synthesizer and WAV encoder for Hibiki's 5 chapter acoustic voices,
 * resolving cadence chords, in-key physics percussion, and palm-mute damp.
 * Zero Android dependencies so all synthesis math runs directly on the JVM.
 */
object ChimeSynth {

    const val DEFAULT_SAMPLE_RATE = 44100

    const val KOTO_DURATION_SEC = 0.95f
    const val BOWL_DURATION_SEC = 1.10f
    const val BAMBOO_MARIMBA_DURATION_SEC = 0.65f
    const val CRYSTAL_BELL_DURATION_SEC = 1.05f
    const val ENSEMBLE_DURATION_SEC = 1.10f

    const val CLEAR_CHORD_DURATION_SEC = 1.55f

    const val WOOD_TAP_DURATION_SEC = 0.10f
    const val STONE_TOCK_DURATION_SEC = 0.13f
    const val BAMBOO_BREATH_DURATION_SEC = 0.26f
    const val BAMBOO_CLACK_DURATION_SEC = 0.08f
    const val PORTAL_SHIMMER_DURATION_SEC = 0.52f
    const val PALM_MUTE_DURATION_SEC = 0.12f

    private const val REF_D4_HZ = 293.66f
    private const val REF_D3_HZ = 146.83f

    fun chimeDurationFor(voice: ChapterVoice): Float = when (voice) {
        ChapterVoice.ANGLE -> KOTO_DURATION_SEC
        ChapterVoice.STONE -> BOWL_DURATION_SEC
        ChapterVoice.GATE -> BAMBOO_MARIMBA_DURATION_SEC
        ChapterVoice.FOLD -> CRYSTAL_BELL_DURATION_SEC
        ChapterVoice.RESONANCE -> ENSEMBLE_DURATION_SEC
    }

    fun expectedWavByteCount(
        durationSec: Float,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): Long {
        val sampleCount = (durationSec * sampleRate).roundToInt().coerceAtLeast(1)
        return 44L + sampleCount * 2L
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

    fun synthesizeChapterChimePcm(
        voice: ChapterVoice,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): ShortArray = when (voice) {
        ChapterVoice.ANGLE -> synthesizeKotoPcm(voice.refFreqHz, KOTO_DURATION_SEC, sampleRate)
        ChapterVoice.STONE -> synthesizeSingingBowlPcm(voice.refFreqHz, BOWL_DURATION_SEC, sampleRate)
        ChapterVoice.GATE -> synthesizeBambooMarimbaPcm(voice.refFreqHz, BAMBOO_MARIMBA_DURATION_SEC, sampleRate)
        ChapterVoice.FOLD -> synthesizeCrystalBellPcm(voice.refFreqHz, CRYSTAL_BELL_DURATION_SEC, sampleRate)
        ChapterVoice.RESONANCE -> synthesizeEnsembleChimePcm(voice.refFreqHz, ENSEMBLE_DURATION_SEC, sampleRate)
    }

    fun synthesizeChapterClearChordPcm(
        voice: ChapterVoice,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): ShortArray {
        val notes = when (voice) {
            ChapterVoice.ANGLE -> listOf(
                ChordNote(293.66f, 0.000f, 0.34f, 2.5f, overtoneRatio = 2.0f, overtoneAmp = 0.16f), // D4
                ChordNote(440.00f, 0.038f, 0.28f, 2.7f, overtoneRatio = 2.0f, overtoneAmp = 0.14f), // A4
                ChordNote(587.33f, 0.076f, 0.24f, 3.0f, overtoneRatio = 2.0f, overtoneAmp = 0.10f), // D5
                ChordNote(659.25f, 0.114f, 0.18f, 3.4f, overtoneRatio = 3.0f, overtoneAmp = 0.06f), // E5
            )
            ChapterVoice.STONE -> listOf(
                ChordNote(261.63f, 0.000f, 0.40f, 2.1f, overtoneRatio = 2.76f, overtoneAmp = 0.14f, beatHz = 2.2f), // C4
                ChordNote(392.00f, 0.042f, 0.32f, 2.3f, overtoneRatio = 2.76f, overtoneAmp = 0.11f, beatHz = 2.5f), // G4
                ChordNote(523.25f, 0.084f, 0.28f, 2.6f, overtoneRatio = 2.76f, overtoneAmp = 0.08f, beatHz = 2.0f), // C5
            )
            ChapterVoice.GATE -> listOf(
                ChordNote(329.63f, 0.000f, 0.38f, 2.8f, overtoneRatio = 3.0f, overtoneAmp = 0.12f), // E4
                ChordNote(493.88f, 0.036f, 0.32f, 3.0f, overtoneRatio = 3.0f, overtoneAmp = 0.10f), // B4
                ChordNote(659.25f, 0.072f, 0.28f, 3.3f, overtoneRatio = 2.0f, overtoneAmp = 0.10f), // E5
            )
            ChapterVoice.FOLD -> listOf(
                ChordNote(220.00f, 0.000f, 0.34f, 2.2f, overtoneRatio = 2.0f, overtoneAmp = 0.16f), // A3
                ChordNote(329.63f, 0.038f, 0.28f, 2.4f, overtoneRatio = 3.0f, overtoneAmp = 0.12f), // E4
                ChordNote(440.00f, 0.076f, 0.24f, 2.7f, overtoneRatio = 4.2f, overtoneAmp = 0.10f), // A4
                ChordNote(659.25f, 0.114f, 0.18f, 3.1f, overtoneRatio = 2.0f, overtoneAmp = 0.08f), // E5
            )
            ChapterVoice.RESONANCE -> listOf(
                ChordNote(293.66f, 0.000f, 0.32f, 2.1f, overtoneRatio = 2.0f, overtoneAmp = 0.16f, beatHz = 2.0f), // D4
                ChordNote(440.00f, 0.036f, 0.28f, 2.3f, overtoneRatio = 2.76f, overtoneAmp = 0.12f), // A4
                ChordNote(587.33f, 0.072f, 0.24f, 2.6f, overtoneRatio = 2.0f, overtoneAmp = 0.12f), // D5
                ChordNote(880.00f, 0.108f, 0.18f, 3.1f, overtoneRatio = 3.0f, overtoneAmp = 0.08f), // A5
            )
        }
        return renderArpeggiatedChord(
            notes = notes,
            durationSec = CLEAR_CHORD_DURATION_SEC,
            sampleRate = sampleRate,
            masterGain = 0.80f,
        )
    }

    /** Chapter I — Karplus-Strong plucked silk-string koto with warm hinoki body resonance. */
    fun synthesizeKotoPcm(
        freqHz: Float,
        durationSec: Float = KOTO_DURATION_SEC,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): ShortArray {
        val sampleCount = (durationSec * sampleRate).roundToInt().coerceAtLeast(1)
        val raw = DoubleArray(sampleCount)
        val ks = renderKarplusStrong(freqHz, sampleCount, sampleRate, damping = 0.9962, brightness = 0.52)
        val twoPi = 2.0 * PI

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            val body = 0.26 * exp(-4.8 * t) * sin(twoPi * freqHz * t) +
                0.10 * exp(-9.5 * t) * sin(twoPi * freqHz * 2.0 * t)
            raw[i] = 0.72 * ks[i] + body
        }
        return finalizePcm(raw, sampleRate, attackSec = 0.002f, fadeOutSec = 0.045f, targetPeak = 0.82f)
    }

    /** Chapter II — Resonant ceramic singing bowl with 2.76x modal partial and 2.4Hz shimmer. */
    fun synthesizeSingingBowlPcm(
        freqHz: Float,
        durationSec: Float = BOWL_DURATION_SEC,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): ShortArray {
        val sampleCount = (durationSec * sampleRate).roundToInt().coerceAtLeast(1)
        val raw = DoubleArray(sampleCount)
        val twoPi = 2.0 * PI
        val nyquist = sampleRate * 0.48

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            var s = 0.56 * exp(-2.7 * t) * sin(twoPi * freqHz * t)
            s += 0.16 * exp(-3.0 * t) * sin(twoPi * (freqHz + 2.4) * t)
            if (freqHz * 2.76 < nyquist) {
                s += 0.22 * exp(-5.2 * t) * sin(twoPi * freqHz * 2.76 * t)
            }
            if (freqHz * 5.40 < nyquist) {
                s += 0.08 * exp(-11.0 * t) * sin(twoPi * freqHz * 5.40 * t)
            }
            raw[i] = s
        }
        return finalizePcm(raw, sampleRate, attackSec = 0.014f, fadeOutSec = 0.060f, targetPeak = 0.80f)
    }

    /** Chapter III — Hollow bamboo marimba with crisp woody knock and focused fundamental. */
    fun synthesizeBambooMarimbaPcm(
        freqHz: Float,
        durationSec: Float = BAMBOO_MARIMBA_DURATION_SEC,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): ShortArray {
        val sampleCount = (durationSec * sampleRate).roundToInt().coerceAtLeast(1)
        val raw = DoubleArray(sampleCount)
        val twoPi = 2.0 * PI
        val nyquist = sampleRate * 0.48

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            var s = 0.72 * exp(-5.6 * t) * sin(twoPi * freqHz * t)
            if (freqHz * 3.0 < nyquist) {
                s += 0.18 * exp(-14.5 * t) * sin(twoPi * freqHz * 3.0 * t)
            }
            if (freqHz * 3.92 < nyquist) {
                s += 0.14 * exp(-52.0 * t) * sin(twoPi * freqHz * 3.92 * t)
            }
            raw[i] = s
        }
        return finalizePcm(raw, sampleRate, attackSec = 0.002f, fadeOutSec = 0.035f, targetPeak = 0.82f)
    }

    /** Chapter IV — Crystalline glass/bell harmonic with luminous high sparkle. */
    fun synthesizeCrystalBellPcm(
        freqHz: Float,
        durationSec: Float = CRYSTAL_BELL_DURATION_SEC,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): ShortArray {
        val sampleCount = (durationSec * sampleRate).roundToInt().coerceAtLeast(1)
        val raw = DoubleArray(sampleCount)
        val twoPi = 2.0 * PI
        val nyquist = sampleRate * 0.48

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            var s = 0.50 * exp(-3.2 * t) * sin(twoPi * freqHz * t)
            if (freqHz * 2.0 < nyquist) {
                s += 0.22 * exp(-5.2 * t) * sin(twoPi * freqHz * 2.0 * t)
                s += 0.08 * exp(-5.8 * t) * sin(twoPi * (freqHz * 2.0 + 1.6) * t)
            }
            if (freqHz * 3.0 < nyquist) {
                s += 0.12 * exp(-8.5 * t) * sin(twoPi * freqHz * 3.0 * t)
            }
            if (freqHz * 4.2 < nyquist) {
                s += 0.08 * exp(-13.5 * t) * sin(twoPi * freqHz * 4.2 * t)
            }
            raw[i] = s
        }
        return finalizePcm(raw, sampleRate, attackSec = 0.004f, fadeOutSec = 0.055f, targetPeak = 0.80f)
    }

    /** Chapter V — Layered ensemble blending koto pluck, singing-bowl warmth, and bell shimmer. */
    fun synthesizeEnsembleChimePcm(
        freqHz: Float,
        durationSec: Float = ENSEMBLE_DURATION_SEC,
        sampleRate: Int = DEFAULT_SAMPLE_RATE,
    ): ShortArray {
        val sampleCount = (durationSec * sampleRate).roundToInt().coerceAtLeast(1)
        val raw = DoubleArray(sampleCount)
        val ks = renderKarplusStrong(freqHz, sampleCount, sampleRate, damping = 0.9968, brightness = 0.48)
        val twoPi = 2.0 * PI
        val nyquist = sampleRate * 0.48

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            var bowl = 0.42 * exp(-2.9 * t) * sin(twoPi * freqHz * t) +
                0.12 * exp(-3.2 * t) * sin(twoPi * (freqHz + 2.2) * t)
            if (freqHz * 2.0 < nyquist) {
                bowl += 0.18 * exp(-5.6 * t) * sin(twoPi * freqHz * 2.0 * t)
            }
            if (freqHz * 3.0 < nyquist) {
                bowl += 0.09 * exp(-9.2 * t) * sin(twoPi * freqHz * 3.0 * t)
            }
            raw[i] = 0.44 * ks[i] + bowl
        }
        return finalizePcm(raw, sampleRate, attackSec = 0.003f, fadeOutSec = 0.055f, targetPeak = 0.82f)
    }

    /** Dry cedar wood wall bounce tap tuned to D4/A4 reference. */
    fun synthesizeWoodTapPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val partials = listOf(
            Partial(freqHz = REF_D4_HZ, amplitude = 0.52f, decayRate = 36f),
            Partial(freqHz = REF_D4_HZ * 1.498f, amplitude = 0.28f, decayRate = 48f),
            Partial(freqHz = REF_D4_HZ * 3.12f, amplitude = 0.20f, decayRate = 76f),
        )
        return renderAdditive(
            partials = partials,
            durationSec = WOOD_TAP_DURATION_SEC,
            sampleRate = sampleRate,
            attackSec = 0.0015f,
            fadeOutSec = 0.014f,
            masterGain = 0.74f,
        )
    }

    /** Hollow porcelain/ceramic stone bumper tock tuned to D4 reference. */
    fun synthesizeStoneTockPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val partials = listOf(
            Partial(freqHz = REF_D4_HZ, amplitude = 0.56f, decayRate = 24f),
            Partial(freqHz = REF_D4_HZ * 2.76f, amplitude = 0.28f, decayRate = 38f),
            Partial(freqHz = REF_D4_HZ * 4.10f, amplitude = 0.16f, decayRate = 62f),
        )
        return renderAdditive(
            partials = partials,
            durationSec = STONE_TOCK_DURATION_SEC,
            sampleRate = sampleRate,
            attackSec = 0.002f,
            fadeOutSec = 0.018f,
            masterGain = 0.78f,
        )
    }

    /** Soft breathy bamboo flute harmonic for one-way gate passes (D4 reference). */
    fun synthesizeBambooBreathPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val sampleCount = (BAMBOO_BREATH_DURATION_SEC * sampleRate).roundToInt().coerceAtLeast(1)
        val raw = DoubleArray(sampleCount)
        val twoPi = 2.0 * PI
        var rng = 0x5EED1234L
        var lpNoise = 0.0

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val white = (((rng ushr 33).toInt() and 0x7FFFFFFF) / 1073741824.0) - 1.0
            lpNoise = lpNoise * 0.86 + white * 0.14

            val tone = 0.62 * exp(-10.5 * t) * sin(twoPi * REF_D4_HZ * 2.0 * t) +
                0.20 * exp(-14.0 * t) * sin(twoPi * REF_D4_HZ * 3.0 * t)
            val breath = 0.28 * exp(-18.0 * t) * lpNoise
            raw[i] = tone + breath
        }
        return finalizePcm(raw, sampleRate, attackSec = 0.014f, fadeOutSec = 0.040f, targetPeak = 0.68f)
    }

    /** Crisp dry bamboo tube clack for gate bounces & switches (D4 reference). */
    fun synthesizeBambooClackPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val partials = listOf(
            Partial(freqHz = REF_D4_HZ * 2.0f, amplitude = 0.48f, decayRate = 48f),
            Partial(freqHz = REF_D4_HZ * 4.0f, amplitude = 0.32f, decayRate = 66f),
            Partial(freqHz = REF_D4_HZ * 6.3f, amplitude = 0.20f, decayRate = 92f),
        )
        return renderAdditive(
            partials = partials,
            durationSec = BAMBOO_CLACK_DURATION_SEC,
            sampleRate = sampleRate,
            attackSec = 0.001f,
            fadeOutSec = 0.012f,
            masterGain = 0.72f,
        )
    }

    /** Shimmering octave-fifth harmonic fold for portal warps (D4 reference). */
    fun synthesizePortalShimmerPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val partials = listOf(
            Partial(freqHz = REF_D4_HZ, amplitude = 0.34f, decayRate = 5.2f),
            Partial(freqHz = REF_D4_HZ * 1.498f, amplitude = 0.30f, decayRate = 5.8f),
            Partial(freqHz = REF_D4_HZ * 2.0f, amplitude = 0.24f, decayRate = 6.8f),
            Partial(freqHz = REF_D4_HZ * 3.0f, amplitude = 0.12f, decayRate = 9.0f),
        )
        return renderAdditive(
            partials = partials,
            durationSec = PORTAL_SHIMMER_DURATION_SEC,
            sampleRate = sampleRate,
            attackSec = 0.016f,
            fadeOutSec = 0.045f,
            masterGain = 0.78f,
        )
    }

    /** Whisper-soft damped koto-body palm mute for partial-hit misses and early aborts. */
    fun synthesizePalmMutePcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val sampleCount = (PALM_MUTE_DURATION_SEC * sampleRate).roundToInt().coerceAtLeast(1)
        val raw = DoubleArray(sampleCount)
        val twoPi = 2.0 * PI
        var rng = 0x2468ACE1L
        var lpNoise = 0.0

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val white = (((rng ushr 33).toInt() and 0x7FFFFFFF) / 1073741824.0) - 1.0
            lpNoise = lpNoise * 0.92 + white * 0.08

            val thump = 0.74 * exp(-34.0 * t) * sin(twoPi * REF_D3_HZ * t) +
                0.22 * exp(-46.0 * t) * sin(twoPi * REF_D3_HZ * 1.5 * t)
            val palmBrush = 0.30 * exp(-55.0 * t) * lpNoise
            raw[i] = thump + palmBrush
        }
        return finalizePcm(raw, sampleRate, attackSec = 0.005f, fadeOutSec = 0.025f, targetPeak = 0.62f)
    }

    /**
     * Encodes mono 16-bit PCM samples into a complete little-endian RIFF/WAVE byte array.
     */
    fun encodeWav(pcm: ShortArray, sampleRate: Int = DEFAULT_SAMPLE_RATE): ByteArray {
        val dataSize = pcm.size * 2
        val totalSize = 44 + dataSize
        val out = ByteArray(totalSize)

        writeAscii(out, 0, "RIFF")
        writeIntLE(out, 4, 36 + dataSize)
        writeAscii(out, 8, "WAVE")

        writeAscii(out, 12, "fmt ")
        writeIntLE(out, 16, 16)
        writeShortLE(out, 20, 1) // PCM
        writeShortLE(out, 22, 1) // Mono
        writeIntLE(out, 24, sampleRate)
        writeIntLE(out, 28, sampleRate * 2)
        writeShortLE(out, 32, 2)
        writeShortLE(out, 34, 16)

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

    private data class Partial(
        val freqHz: Float,
        val amplitude: Float,
        val decayRate: Float,
    )

    private data class ChordNote(
        val freqHz: Float,
        val delaySec: Float,
        val amplitude: Float,
        val decayRate: Float,
        val overtoneRatio: Float,
        val overtoneAmp: Float,
        val beatHz: Float = 0f,
    )

    private fun renderKarplusStrong(
        freqHz: Float,
        sampleCount: Int,
        sampleRate: Int,
        damping: Double,
        brightness: Double,
    ): DoubleArray {
        val exactPeriod = (sampleRate.toDouble() / freqHz.coerceAtLeast(55f)).coerceAtLeast(2.5)
        // Compensate for the +0.5-sample group/phase delay of the 0.5*(delayed + prevSample) averaging filter.
        val period = (exactPeriod - 0.5).coerceAtLeast(2.0)
        val delayInt = floor(period).toInt().coerceAtLeast(2)
        val frac = period - delayInt
        val ring = DoubleArray(delayInt + 1)

        // Deterministic silk-pluck excitation (warm filtered noise + fundamental seed)
        var rng = (freqHz * 1000f).toLong() * 2654435761L + 0x9E3779B9L
        var lp = 0.0
        val twoPi = 2.0 * PI
        for (i in ring.indices) {
            rng = rng * 6364136223846793005L + 1442695040888963407L
            val white = (((rng ushr 33).toInt() and 0x7FFFFFFF) / 1073741824.0) - 1.0
            lp = lp * (1.0 - brightness) + white * brightness
            val seedSine = 0.45 * sin(twoPi * i.toDouble() / exactPeriod)
            ring[i] = lp * 0.65 + seedSine
        }
        // Remove DC offset from initial buffer
        val mean = ring.sum() / ring.size
        for (i in ring.indices) ring[i] -= mean

        val out = DoubleArray(sampleCount)
        var writeIdx = 0
        var prevSample = 0.0
        val ringSize = ring.size
        for (i in 0 until sampleCount) {
            val readIdx0 = (writeIdx + ringSize - delayInt) % ringSize
            val readIdx1 = (readIdx0 + ringSize - 1) % ringSize
            val delayed = ring[readIdx0] * (1.0 - frac) + ring[readIdx1] * frac
            val filtered = damping * 0.5 * (delayed + prevSample)
            prevSample = delayed
            ring[writeIdx] = filtered
            out[i] = delayed
            writeIdx = (writeIdx + 1) % ringSize
        }
        return out
    }

    private fun renderArpeggiatedChord(
        notes: List<ChordNote>,
        durationSec: Float,
        sampleRate: Int,
        masterGain: Float,
    ): ShortArray {
        val sampleCount = (durationSec * sampleRate).roundToInt().coerceAtLeast(1)
        val raw = DoubleArray(sampleCount)
        val twoPi = 2.0 * PI
        val nyquist = sampleRate * 0.48
        val noteAttackSec = 0.012

        for (note in notes) {
            val startIdx = (note.delaySec * sampleRate).roundToInt().coerceIn(0, sampleCount - 1)
            val overtoneFreq = note.freqHz * note.overtoneRatio
            for (i in startIdx until sampleCount) {
                val localT = (i - startIdx).toDouble() / sampleRate
                val att = if (localT < noteAttackSec) localT / noteAttackSec else 1.0
                var s = note.amplitude * exp(-note.decayRate * localT) * sin(twoPi * note.freqHz * localT)
                if (note.beatHz > 0f) {
                    s += (note.amplitude * 0.22) * exp(-(note.decayRate + 0.3) * localT) *
                        sin(twoPi * (note.freqHz + note.beatHz) * localT)
                }
                if (overtoneFreq < nyquist) {
                    s += note.overtoneAmp * exp(-(note.decayRate * 1.9) * localT) *
                        sin(twoPi * overtoneFreq * localT)
                }
                raw[i] += s * att
            }
        }
        return finalizePcm(raw, sampleRate, attackSec = 0.008f, fadeOutSec = 0.090f, targetPeak = masterGain)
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
        val raw = DoubleArray(sampleCount)
        val twoPi = 2.0 * PI
        val nyquist = sampleRate * 0.48f

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            var sum = 0.0
            for (partial in partials) {
                if (partial.freqHz >= nyquist) continue
                sum += partial.amplitude * exp((-partial.decayRate * t)) * sin(twoPi * partial.freqHz * t)
            }
            raw[i] = sum
        }
        return finalizePcm(raw, sampleRate, attackSec, fadeOutSec, targetPeak = masterGain)
    }

    private fun finalizePcm(
        raw: DoubleArray,
        sampleRate: Int,
        attackSec: Float,
        fadeOutSec: Float,
        targetPeak: Float,
    ): ShortArray {
        val n = raw.size
        var maxAbs = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val remaining = (n - 1 - i).toFloat() / sampleRate
            val attack = if (attackSec > 0f && t < attackSec) (t / attackSec).coerceIn(0f, 1f) else 1f
            val release = if (fadeOutSec > 0f && remaining < fadeOutSec) {
                (remaining / fadeOutSec).coerceIn(0f, 1f)
            } else {
                1f
            }
            val shaped = raw[i] * attack * release
            raw[i] = shaped
            val a = abs(shaped)
            if (a > maxAbs) maxAbs = a
        }

        val norm = if (maxAbs > 1e-6) (targetPeak.coerceIn(0.1f, 0.92f) / maxAbs) else 0.0
        val out = ShortArray(n)
        val maxShort = Short.MAX_VALUE - 1
        for (i in 0 until n) {
            val scaled = (raw[i] * norm * maxShort)
                .roundToInt()
                .coerceIn(-maxShort, maxShort)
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

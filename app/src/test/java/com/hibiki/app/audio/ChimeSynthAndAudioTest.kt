package com.hibiki.app.audio

import com.hibiki.app.haptics.HapticsController
import com.hibiki.app.physics.PhysicsEvent
import com.hibiki.app.physics.Vec2
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChimeSynthAndAudioTest {

    @Test
    fun chimeFrequencyStepsThroughYoPentatonicAndClampsHighIndices() {
        val expected = floatArrayOf(
            293.66f,
            329.63f,
            392.00f,
            440.00f,
            493.88f,
            587.33f,
            659.25f,
            783.99f,
            880.00f,
            987.77f,
        )
        assertEquals(expected.size, ChimeSynth.YO_PENTATONIC_HZ.size)
        expected.forEachIndexed { index, freq ->
            assertEquals(freq, ChimeSynth.chimeFrequencyForHit(index), 0.01f)
        }
        assertEquals(293.66f, ChimeSynth.chimeFrequencyForHit(-1), 0.01f)
        assertEquals(293.66f, ChimeSynth.chimeFrequencyForHit(-100), 0.01f)
        assertEquals(987.77f, ChimeSynth.chimeFrequencyForHit(9), 0.01f)
        assertEquals(987.77f, ChimeSynth.chimeFrequencyForHit(15), 0.01f)
        assertEquals(987.77f, ChimeSynth.chimeFrequencyForHit(999), 0.01f)
    }

    @Test
    fun stereoPanVolumesStayWithinComfortBandForAllXInputs() {
        val (left0, right0) = ChimeSynth.stereoPanVolumes(0f)
        assertEquals(1.0f, left0, 0.001f)
        assertEquals(0.25f, right0, 0.001f)

        val (left1, right1) = ChimeSynth.stereoPanVolumes(1f)
        assertEquals(0.25f, left1, 0.001f)
        assertEquals(1.0f, right1, 0.001f)

        val (leftMid, rightMid) = ChimeSynth.stereoPanVolumes(0.5f)
        assertEquals(leftMid, rightMid, 0.001f)
        assertTrue("Expected center volume >= 0.6f, got $leftMid", leftMid >= 0.6f)
        assertTrue("Expected center volume <= 1.0f, got $leftMid", leftMid <= 1.0f)

        val (leftLow, rightLow) = ChimeSynth.stereoPanVolumes(-0.5f)
        assertEquals(1.0f, leftLow, 0.001f)
        assertEquals(0.25f, rightLow, 0.001f)

        val (leftHigh, rightHigh) = ChimeSynth.stereoPanVolumes(2.0f)
        assertEquals(0.25f, leftHigh, 0.001f)
        assertEquals(1.0f, rightHigh, 0.001f)
    }

    @Test
    fun wavEncodingProducesValidRiffHeaderAndNonSilentBoundedPcm() {
        val pcm = ChimeSynth.synthesizeBellPcm(440f)
        assertTrue("Bell PCM should be non-empty", pcm.isNotEmpty())

        val peak = pcm.maxOf { abs(it.toInt()) }
        assertTrue("Expected bell PCM peak > 5000, got $peak", peak > 5000)

        // Check attack and tail fade-out avoid clicks at endpoints.
        assertTrue("Expected start near zero, got ${pcm.first()}", abs(pcm.first().toInt()) < 50)
        val tailMax = pcm.takeLast(64).maxOf { abs(it.toInt()) }
        assertTrue("Expected tail near zero (no click), got max=$tailMax", tailMax < 150)

        val wav = ChimeSynth.encodeWav(pcm, sampleRate = 44100)
        assertEquals(44 + pcm.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

        assertEquals(wav.size - 8, readIntLE(wav, 4))
        assertEquals(16, readIntLE(wav, 16)) // PCM fmt chunk size
        assertEquals(1, readShortLE(wav, 20)) // PCM format
        assertEquals(1, readShortLE(wav, 22)) // Mono
        assertEquals(44100, readIntLE(wav, 24)) // Sample rate
        assertEquals(44100 * 2, readIntLE(wav, 28)) // Byte rate
        assertEquals(2, readShortLE(wav, 32)) // Block align
        assertEquals(16, readShortLE(wav, 34)) // Bits per sample
        assertEquals(pcm.size * 2, readIntLE(wav, 40)) // Data chunk size
    }

    @Test
    fun allEventTimbresSynthesizeCleanly() {
        val timbres = listOf(
            Triple("Bell440", ChimeSynth.BELL_DURATION_SEC, ChimeSynth.synthesizeBellPcm(440f)),
            Triple("WoodTap", ChimeSynth.WOOD_TAP_DURATION_SEC, ChimeSynth.synthesizeWoodTapPcm()),
            Triple("StoneTock", ChimeSynth.STONE_TOCK_DURATION_SEC, ChimeSynth.synthesizeStoneTockPcm()),
            Triple("GateSnap", ChimeSynth.GATE_SNAP_DURATION_SEC, ChimeSynth.synthesizeGateSnapPcm()),
            Triple("PortalFifth", ChimeSynth.PORTAL_FIFTH_DURATION_SEC, ChimeSynth.synthesizePortalFifthPcm()),
            Triple("ClearChord", ChimeSynth.CLEAR_CHORD_DURATION_SEC, ChimeSynth.synthesizeClearChordPcm()),
        )

        timbres.forEach { (name, durationSec, pcm) ->
            assertTrue("$name PCM must be non-empty", pcm.isNotEmpty())
            val peak = pcm.maxOf { abs(it.toInt()) }
            assertTrue("$name PCM must be non-silent (peak=$peak)", peak > 1000)
            val tailMax = pcm.takeLast(44).maxOf { abs(it.toInt()) }
            assertTrue("$name tail should decay near zero (tailMax=$tailMax)", tailMax < 250)

            val wav = ChimeSynth.encodeWav(pcm)
            assertEquals("$name WAV length mismatch", 44 + pcm.size * 2, wav.size)
            assertEquals(
                "$name expectedWavByteCount mismatch",
                ChimeSynth.expectedWavByteCount(durationSec),
                wav.size.toLong(),
            )
            assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        }
    }

    @Test
    fun soundMuteDoesNotDisableHapticsController() {
        val sound = FakeSoundPlayer()
        val haptics = FakeHapticsController()

        sound.enabled = false
        haptics.enabled = true

        val event = PhysicsEvent.ChimeHit(
            id = "c1",
            pos = Vec2(500f, 500f),
            hitIndex = 0,
            isFinal = true,
            xNorm = 0.5f,
        )
        sound.playEvent(event)
        haptics.onAimTick()
        haptics.onEvent(event)

        assertFalse(sound.enabled)
        assertTrue(haptics.enabled)
        assertEquals(0, sound.playedEvents.size)
        assertEquals(1, haptics.aimTickCount)
        assertEquals(listOf(event), haptics.handledEvents)

        // And muting haptics does not disable sound.
        sound.enabled = true
        haptics.enabled = false
        sound.playEvent(event)
        haptics.onAimTick()
        haptics.onEvent(event)

        assertTrue(sound.enabled)
        assertFalse(haptics.enabled)
        assertEquals(listOf(event), sound.playedEvents)
        assertEquals(1, haptics.aimTickCount)
        assertEquals(1, haptics.handledEvents.size)
    }

    private class FakeSoundPlayer : SoundPlayer {
        override var enabled: Boolean = true
        val playedEvents = mutableListOf<PhysicsEvent>()

        override fun playEvent(event: PhysicsEvent) {
            if (!enabled) return
            playedEvents.add(event)
        }

        override fun release() {
            playedEvents.clear()
        }
    }

    private class FakeHapticsController : HapticsController {
        override var enabled: Boolean = true
        var aimTickCount: Int = 0
        val handledEvents = mutableListOf<PhysicsEvent>()

        override fun onAimTick() {
            if (!enabled) return
            aimTickCount++
        }

        override fun onEvent(event: PhysicsEvent) {
            if (!enabled) return
            handledEvents.add(event)
        }
    }

    private fun readIntLE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun readShortLE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
}

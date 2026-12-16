package com.hibiki.app.audio

import com.hibiki.app.haptics.HapticsController
import com.hibiki.app.levels.RoomCatalog
import com.hibiki.app.physics.PhysicsEvent
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.Vec2
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChimeSynthAndAudioTest {

    @Test
    fun stereoPanVolumesStayWithinComfortBandForAllXInputsIncludingNonFinite() {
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

        val (leftNaN, rightNaN) = ChimeSynth.stereoPanVolumes(Float.NaN)
        assertEquals(leftMid, leftNaN, 0.001f)
        assertEquals(rightMid, rightNaN, 0.001f)

        val (leftNegInf, rightNegInf) = ChimeSynth.stereoPanVolumes(Float.NEGATIVE_INFINITY)
        assertEquals(1.0f, leftNegInf, 0.001f)
        assertEquals(0.25f, rightNegInf, 0.001f)

        val (leftPosInf, rightPosInf) = ChimeSynth.stereoPanVolumes(Float.POSITIVE_INFINITY)
        assertEquals(0.25f, leftPosInf, 0.001f)
        assertEquals(1.0f, rightPosInf, 0.001f)
    }

    @Test
    fun allFiveChapterVoicesAndResolvingChordsSynthesizeCleanly() {
        for (voice in ChapterVoice.entries) {
            val chimePcm = ChimeSynth.synthesizeChapterChimePcm(voice)
            assertCleanPcmAndWav(
                name = "Chime_${voice.id}",
                pcm = chimePcm,
                durationSec = ChimeSynth.chimeDurationFor(voice),
                minPeak = 4000,
            )

            val chordPcm = ChimeSynth.synthesizeChapterClearChordPcm(voice)
            assertCleanPcmAndWav(
                name = "ClearChord_${voice.id}",
                pcm = chordPcm,
                durationSec = ChimeSynth.CLEAR_CHORD_DURATION_SEC,
                minPeak = 4000,
            )
        }
    }

    @Test
    fun allSixPercussionAndPalmMuteTimbresSynthesizeCleanly() {
        val timbres = listOf(
            Triple("WoodTap", ChimeSynth.WOOD_TAP_DURATION_SEC, ChimeSynth.synthesizeWoodTapPcm()),
            Triple("StoneTock", ChimeSynth.STONE_TOCK_DURATION_SEC, ChimeSynth.synthesizeStoneTockPcm()),
            Triple("BambooBreath", ChimeSynth.BAMBOO_BREATH_DURATION_SEC, ChimeSynth.synthesizeBambooBreathPcm()),
            Triple("BambooClack", ChimeSynth.BAMBOO_CLACK_DURATION_SEC, ChimeSynth.synthesizeBambooClackPcm()),
            Triple("PortalShimmer", ChimeSynth.PORTAL_SHIMMER_DURATION_SEC, ChimeSynth.synthesizePortalShimmerPcm()),
            Triple("PalmMute", ChimeSynth.PALM_MUTE_DURATION_SEC, ChimeSynth.synthesizePalmMutePcm()),
        )

        timbres.forEach { (name, durationSec, pcm) ->
            assertCleanPcmAndWav(name = name, pcm = pcm, durationSec = durationSec, minPeak = 1500)
        }
    }

    @Test
    fun wavEncodingProducesValidRiffHeaderFields() {
        val pcm = ChimeSynth.synthesizeChapterChimePcm(ChapterVoice.FOLD)
        val wav = ChimeSynth.encodeWav(pcm, sampleRate = 44100)
        assertEquals(44 + pcm.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

        assertEquals(wav.size - 8, readIntLE(wav, 4))
        assertEquals(16, readIntLE(wav, 16))
        assertEquals(1, readShortLE(wav, 20))
        assertEquals(1, readShortLE(wav, 22))
        assertEquals(44100, readIntLE(wav, 24))
        assertEquals(44100 * 2, readIntLE(wav, 28))
        assertEquals(2, readShortLE(wav, 32))
        assertEquals(16, readShortLE(wav, 34))
        assertEquals(pcm.size * 2, readIntLE(wav, 40))
    }

    @Test
    fun soundMuteDoesNotDisableHapticsControllerAndTracksShotLifecycle() {
        val sound = FakeSoundPlayer()
        val haptics = FakeHapticsController()
        val room1 = RoomCatalog.roomById(1)

        sound.setRoom(room1)
        sound.enabled = false
        haptics.enabled = true

        val event = PhysicsEvent.ChimeHit(
            id = "c1",
            pos = Vec2(500f, 500f),
            hitIndex = 0,
            isFinal = false,
            xNorm = 0.5f,
        )
        sound.onShotStarted()
        sound.playEvent(event)
        sound.onShotReset(hadChimeHits = true)
        haptics.onAimTick()
        haptics.onEvent(event)

        assertFalse(sound.enabled)
        assertTrue(haptics.enabled)
        assertEquals(0, sound.playedEvents.size)
        assertEquals(0, sound.palmMuteCount)
        assertEquals(1, haptics.aimTickCount)
        assertEquals(listOf(event), haptics.handledEvents)

        sound.enabled = true
        haptics.enabled = false
        sound.onShotStarted()
        sound.playEvent(event)
        sound.onShotReset(hadChimeHits = true)
        haptics.onAimTick()
        haptics.onEvent(event)

        assertTrue(sound.enabled)
        assertFalse(haptics.enabled)
        assertEquals(listOf(event), sound.playedEvents)
        assertEquals(1, sound.palmMuteCount)
        assertEquals(1, haptics.aimTickCount)
        assertEquals(1, haptics.handledEvents.size)
    }

    private fun assertCleanPcmAndWav(
        name: String,
        pcm: ShortArray,
        durationSec: Float,
        minPeak: Int,
    ) {
        assertTrue("$name PCM must be non-empty", pcm.isNotEmpty())
        val peak = pcm.maxOf { abs(it.toInt()) }
        assertTrue("$name PCM must be non-silent (peak=$peak, expected > $minPeak)", peak > minPeak)
        assertTrue("$name PCM must not hard-clip (peak=$peak)", peak < Short.MAX_VALUE)

        val tailMax = pcm.takeLast(64).maxOf { abs(it.toInt()) }
        assertTrue("$name tail should decay near zero (tailMax=$tailMax)", tailMax < 450)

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

    private class FakeSoundPlayer : SoundPlayer {
        override var enabled: Boolean = true
        var activeRoom: Room? = null
        var shotStartCount: Int = 0
        var palmMuteCount: Int = 0
        val playedEvents = mutableListOf<PhysicsEvent>()

        override fun setRoom(room: Room) {
            activeRoom = room
        }

        override fun onShotStarted() {
            shotStartCount++
        }

        override fun onShotReset(hadChimeHits: Boolean) {
            if (!enabled || !hadChimeHits) return
            palmMuteCount++
        }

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

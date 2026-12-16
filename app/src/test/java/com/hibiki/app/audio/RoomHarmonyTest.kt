package com.hibiki.app.audio

import com.hibiki.app.levels.RoomCatalog
import com.hibiki.app.physics.ChimeTarget
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomHarmonyTest {

    @Test
    fun eachChapterMapsToItsExactJapaneseScaleAndRoot() {
        val expectedRoots = listOf(293.66f, 261.63f, 329.63f, 220.00f, 293.66f)
        assertEquals(5, ChapterVoice.entries.size)

        ChapterVoice.entries.forEachIndexed { idx, voice ->
            assertEquals(idx, voice.chapterIndex)
            assertEquals(expectedRoots[idx], voice.rootHz, 0.05f)
            assertEquals(9, voice.scaleHz.size)
            assertEquals(voice.scaleHz[0], voice.rootHz, 0.05f)
            assertEquals(voice.scaleHz[4], voice.refFreqHz, 0.01f)
            for (i in 1 until voice.scaleHz.size) {
                assertTrue(
                    "Voice ${voice.id} scale must be strictly ascending at index $i",
                    voice.scaleHz[i] > voice.scaleHz[i - 1],
                )
            }
        }

        assertEquals(ChapterVoice.ANGLE, ChapterVoice.forChapter(-1))
        assertEquals(ChapterVoice.ANGLE, ChapterVoice.forChapter(0))
        assertEquals(ChapterVoice.STONE, ChapterVoice.forChapter(1))
        assertEquals(ChapterVoice.GATE, ChapterVoice.forChapter(2))
        assertEquals(ChapterVoice.FOLD, ChapterVoice.forChapter(3))
        assertEquals(ChapterVoice.RESONANCE, ChapterVoice.forChapter(4))
        assertEquals(ChapterVoice.RESONANCE, ChapterVoice.forChapter(99))
    }

    @Test
    fun verticalPositionMapsBottomToLowAndTopToHighRegisterTiers() {
        val room = Room(
            id = 901,
            chapterIndex = 0,
            numberInChapter = 1,
            spawn = Vec2(500f, 1380f),
            chimes = listOf(
                ChimeTarget("low", Vec2(500f, 1300f)),
                ChimeTarget("mid", Vec2(500f, 750f)),
                ChimeTarget("high", Vec2(500f, 220f)),
            ),
        )
        val profile = RoomHarmony.resolve(room)
        val low = profile.chimePitches.getValue("low")
        val mid = profile.chimePitches.getValue("mid")
        val high = profile.chimePitches.getValue("high")

        assertEquals(RegisterTier.LOW, low.tier)
        assertEquals(RegisterTier.MID, mid.tier)
        assertEquals(RegisterTier.HIGH, high.tier)
        assertTrue(low.freqHz < mid.freqHz)
        assertTrue(mid.freqHz < high.freqHz)
    }

    @Test
    fun horizontalChimesAtSameHeightHarmonizeWithoutUnisonCollisions() {
        val room = Room(
            id = 902,
            chapterIndex = 1,
            numberInChapter = 1,
            spawn = Vec2(500f, 1300f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(200f, 750f)),
                ChimeTarget("c2", Vec2(400f, 750f)),
                ChimeTarget("c3", Vec2(600f, 750f)),
                ChimeTarget("c4", Vec2(800f, 750f)),
            ),
        )
        val profile = RoomHarmony.resolve(room)
        val indices = profile.chimePitches.values.map { it.scaleIndex }
        assertEquals("All 4 horizontal chimes must get distinct notes", 4, indices.toSet().size)
        assertTrue(indices.all { it in 0..8 })

        val c1 = profile.chimePitches.getValue("c1")
        val c2 = profile.chimePitches.getValue("c2")
        assertEquals("Second chime at same height should harmonize +2 degrees", c1.scaleIndex + 2, c2.scaleIndex)
    }

    @Test
    fun allFiftyCatalogRoomsHaveUniqueChimePitchesAndValidSoundPoolRates() {
        assertEquals(50, RoomCatalog.rooms.size)
        for (room in RoomCatalog.rooms) {
            val profile = RoomHarmony.resolve(room)
            assertEquals(ChapterVoice.forChapter(room.chapterIndex), profile.voice)
            assertEquals(room.chimes.size, profile.chimePitches.size)

            val uniqueIndices = profile.chimePitches.values.map { it.scaleIndex }.toSet()
            assertEquals(
                "Room ${room.id} has duplicate chime pitches: ${profile.chimePitches}",
                room.chimes.size,
                uniqueIndices.size,
            )

            for (pitch in profile.chimePitches.values) {
                assertTrue("Room ${room.id} scaleIndex out of bounds: $pitch", pitch.scaleIndex in 0..8)
                assertTrue(
                    "Room ${room.id} playbackRate ${pitch.playbackRate} outside [0.55, 1.95]",
                    pitch.playbackRate in 0.55f..1.95f,
                )
            }

            val voice = profile.voice
            for (b in 0..14) {
                assertTrue(RoomHarmony.wallBounceRate(voice, b) in 0.5f..2.0f)
                assertTrue(RoomHarmony.stoneBounceRate(voice, b) in 0.5f..2.0f)
            }
            assertTrue(RoomHarmony.gatePassRate(voice) in 0.5f..2.0f)
            assertTrue(RoomHarmony.gateBounceRate(voice) in 0.5f..2.0f)
            assertTrue(RoomHarmony.switchRate(voice) in 0.5f..2.0f)
            assertTrue(RoomHarmony.portalRate(voice) in 0.5f..2.0f)
        }
    }

    @Test
    fun extremeOrNaNChimeCoordinatesClampGracefully() {
        val room = Room(
            id = 903,
            chapterIndex = 3,
            numberInChapter = 1,
            spawn = Vec2(500f, 1300f),
            chimes = listOf(
                ChimeTarget("top", Vec2(500f, -500f)),
                ChimeTarget("bottom", Vec2(500f, 5000f)),
                ChimeTarget("nan", Vec2(500f, Float.NaN)),
            ),
        )
        val profile = RoomHarmony.resolve(room)
        assertEquals(3, profile.chimePitches.size)
        for (pitch in profile.chimePitches.values) {
            assertTrue(pitch.scaleIndex in 0..8)
            assertTrue(pitch.playbackRate.isFinite() && pitch.playbackRate in 0.55f..1.95f)
        }
    }

    @Test
    fun edgeRowSaturationAtTopAndBottomSpreadsWithinScaleBounds() {
        val topRoom = Room(
            id = 904,
            chapterIndex = 2,
            numberInChapter = 1,
            spawn = Vec2(500f, 1300f),
            chimes = (1..5).map { idx -> ChimeTarget("t$idx", Vec2(idx * 150f, 150f)) },
        )
        val topProfile = RoomHarmony.resolve(topRoom)
        val topIndices = topProfile.chimePitches.values.map { it.scaleIndex }
        assertEquals(5, topIndices.toSet().size)
        assertTrue(topIndices.all { it in 0..8 })

        val bottomRoom = Room(
            id = 905,
            chapterIndex = 0,
            numberInChapter = 1,
            spawn = Vec2(500f, 1300f),
            chimes = (1..5).map { idx -> ChimeTarget("b$idx", Vec2(idx * 150f, 1350f)) },
        )
        val bottomProfile = RoomHarmony.resolve(bottomRoom)
        val bottomIndices = bottomProfile.chimePitches.values.map { it.scaleIndex }
        assertEquals(5, bottomIndices.toSet().size)
        assertTrue(bottomIndices.all { it in 0..8 })
    }

    @Test
    fun catalogRoomsSpanAllThreeRegisterTiersAndVoicesProvideDisplaySubtitles() {
        for (voice in ChapterVoice.entries) {
            assertTrue(voice.instrumentName.isNotBlank())
            assertTrue(voice.scaleLabel.isNotBlank())
            assertEquals("${voice.instrumentName} · ${voice.scaleLabel}", voice.displaySubtitle)
        }
        val tiers = RoomCatalog.rooms.flatMap { room ->
            RoomHarmony.resolve(room).chimePitches.values.map { it.tier }
        }.toSet()
        assertEquals(RegisterTier.entries.toSet(), tiers)
    }
}

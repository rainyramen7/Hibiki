package com.hibiki.app.audio

import com.hibiki.app.physics.Room
import kotlin.math.roundToInt

/**
 * Subtle visual & acoustic register tier for a chime on the playfield.
 */
enum class RegisterTier {
    LOW,
    MID,
    HIGH,
}

/**
 * Five chapter-specific Japanese scales & acoustic identities.
 * Each scale spans 9 ascending notes (`0..8`) anchored at `refFreqHz = scaleHz[4]` so every note's
 * SoundPool playback rate stays cleanly within `[0.55f, 1.95f]`.
 */
enum class ChapterVoice(
    val chapterIndex: Int,
    val id: String,
    val instrumentName: String,
    val scaleLabel: String,
    val rootHz: Float,
    val scaleHz: FloatArray,
) {
    /** Chapter I — Angle: Yo pentatonic on D4 (plucked koto). */
    ANGLE(
        chapterIndex = 0,
        id = "angle",
        instrumentName = "Koto",
        scaleLabel = "D Yo",
        rootHz = 293.66f,
        scaleHz = floatArrayOf(
            293.66f, // D4
            329.63f, // E4
            392.00f, // G4
            440.00f, // A4
            493.88f, // B4
            587.33f, // D5
            659.25f, // E5
            783.99f, // G5
            880.00f, // A5
        ),
    ),

    /** Chapter II — Stone: Ritsu pentatonic on C4 (ceramic singing bowl). */
    STONE(
        chapterIndex = 1,
        id = "stone",
        instrumentName = "Singing Bowl",
        scaleLabel = "C Ritsu",
        rootHz = 261.63f,
        scaleHz = floatArrayOf(
            261.63f, // C4
            293.66f, // D4
            349.23f, // F4
            392.00f, // G4
            440.00f, // A4
            523.25f, // C5
            587.33f, // D5
            698.46f, // F5
            783.99f, // G5
        ),
    ),

    /** Chapter III — Gate: Insen pentatonic on E4 (bamboo marimba). */
    GATE(
        chapterIndex = 2,
        id = "gate",
        instrumentName = "Bamboo",
        scaleLabel = "E Insen",
        rootHz = 329.63f,
        scaleHz = floatArrayOf(
            329.63f, // E4
            349.23f, // F4
            440.00f, // A4
            493.88f, // B4
            587.33f, // D5
            659.25f, // E5
            698.46f, // F5
            880.00f, // A5
            987.77f, // B5
        ),
    ),

    /** Chapter IV — Fold: Hirajoshi on A3 (crystalline glass/bell). */
    FOLD(
        chapterIndex = 3,
        id = "fold",
        instrumentName = "Bell",
        scaleLabel = "A Hirajoshi",
        rootHz = 220.00f,
        scaleHz = floatArrayOf(
            220.00f, // A3
            246.94f, // B3
            261.63f, // C4
            329.63f, // E4
            349.23f, // F4
            440.00f, // A4
            493.88f, // B4
            523.25f, // C5
            659.25f, // E5
        ),
    ),

    /** Chapter V — Resonance: Full Yo ensemble on D4 (layered koto + bowl + bell). */
    RESONANCE(
        chapterIndex = 4,
        id = "resonance",
        instrumentName = "Ensemble",
        scaleLabel = "D Yo",
        rootHz = 293.66f,
        scaleHz = floatArrayOf(
            293.66f, // D4
            329.63f, // E4
            392.00f, // G4
            440.00f, // A4
            493.88f, // B4
            587.33f, // D5
            659.25f, // E5
            783.99f, // G5
            880.00f, // A5
        ),
    );

    val displaySubtitle: String
        get() = "$instrumentName · $scaleLabel"

    val refFreqHz: Float
        get() = scaleHz[4]

    val percussionRootRate: Float
        get() = (rootHz / BASE_PERCUSSION_REF_HZ).coerceIn(0.65f, 1.35f)

    companion object {
        private const val BASE_PERCUSSION_REF_HZ = 293.66f // D4

        fun forChapter(chapterIndex: Int): ChapterVoice {
            val clamped = chapterIndex.coerceIn(0, entries.lastIndex)
            return entries[clamped]
        }
    }
}

data class ChimePitch(
    val chimeId: String,
    val scaleIndex: Int,
    val freqHz: Float,
    val playbackRate: Float,
    val tier: RegisterTier,
)

data class RoomAcousticProfile(
    val voice: ChapterVoice,
    val chimePitches: Map<String, ChimePitch>,
)

/**
 * Pure-Kotlin spatial harmony resolver: maps each chime's vertical board position into its
 * chapter's 9-note Japanese scale, harmonizing same-height chimes across consonant intervals
 * and tuning percussion bounces into the chapter's root key.
 */
object RoomHarmony {

    // Calibrated to the 50-room chime vertical band (y in [120, 1090]) so rooms naturally span
    // Low / Mid / High registers and use each chapter's root note.
    private const val BOARD_LOW_Y = 1080f
    private const val BOARD_SPAN_Y = 920f
    private const val FIFTH_RATIO = 1.498f
    private const val LOW_ROOT_RATIO = 0.75f
    private const val MIN_CHIME_RATE = 0.55f
    private const val MAX_CHIME_RATE = 1.95f
    private const val MIN_POOL_RATE = 0.50f
    private const val MAX_POOL_RATE = 2.00f

    private val DEDUP_OFFSETS = intArrayOf(
        2, 1, -1, -2, 3, -3, 4, -4, 5, -5, 6, -6, 7, -7, 8, -8,
    )

    private val WALL_PATTERN = floatArrayOf(1.0f, FIFTH_RATIO, LOW_ROOT_RATIO)
    private val STONE_PATTERN = floatArrayOf(1.0f, FIFTH_RATIO)

    fun resolve(room: Room): RoomAcousticProfile {
        val voice = ChapterVoice.forChapter(room.chapterIndex)
        if (room.chimes.isEmpty()) {
            return RoomAcousticProfile(voice = voice, chimePitches = emptyMap())
        }

        // Process bottom-to-top (y descending), tie-breaking left-to-right (x ascending).
        val sorted = room.chimes.sortedWith(
            compareByDescending<com.hibiki.app.physics.ChimeTarget> {
                if (it.center.y.isFinite()) it.center.y else BOARD_LOW_Y * 0.5f
            }.thenBy {
                if (it.center.x.isFinite()) it.center.x else 0f
            },
        )

        val usedIndices = BooleanArray(voice.scaleHz.size)
        val result = LinkedHashMap<String, ChimePitch>(sorted.size)

        for (chime in sorted) {
            val y = if (chime.center.y.isFinite()) chime.center.y else BOARD_LOW_Y * 0.5f
            val heightNorm = ((BOARD_LOW_Y - y) / BOARD_SPAN_Y).coerceIn(0f, 1f)
            val rawIndex = (heightNorm * (voice.scaleHz.size - 1)).roundToInt()
                .coerceIn(0, voice.scaleHz.lastIndex)

            val scaleIndex = pickAvailableIndex(rawIndex, usedIndices)
            usedIndices[scaleIndex] = true

            val freqHz = voice.scaleHz[scaleIndex]
            val rate = (freqHz / voice.refFreqHz).coerceIn(MIN_CHIME_RATE, MAX_CHIME_RATE)
            val tier = when (scaleIndex) {
                in 0..2 -> RegisterTier.LOW
                in 3..5 -> RegisterTier.MID
                else -> RegisterTier.HIGH
            }
            result[chime.id] = ChimePitch(
                chimeId = chime.id,
                scaleIndex = scaleIndex,
                freqHz = freqHz,
                playbackRate = rate,
                tier = tier,
            )
        }

        return RoomAcousticProfile(voice = voice, chimePitches = result)
    }

    fun wallBounceRate(voice: ChapterVoice, bounceIndex: Int): Float {
        val step = WALL_PATTERN[(bounceIndex.coerceAtLeast(0)) % WALL_PATTERN.size]
        return (voice.percussionRootRate * step).coerceIn(MIN_POOL_RATE, MAX_POOL_RATE)
    }

    fun stoneBounceRate(voice: ChapterVoice, bounceIndex: Int): Float {
        val step = STONE_PATTERN[(bounceIndex.coerceAtLeast(0)) % STONE_PATTERN.size]
        return (voice.percussionRootRate * step).coerceIn(MIN_POOL_RATE, MAX_POOL_RATE)
    }

    fun gatePassRate(voice: ChapterVoice): Float =
        (voice.percussionRootRate * FIFTH_RATIO).coerceIn(MIN_POOL_RATE, MAX_POOL_RATE)

    fun gateBounceRate(voice: ChapterVoice): Float =
        voice.percussionRootRate.coerceIn(MIN_POOL_RATE, MAX_POOL_RATE)

    fun switchRate(voice: ChapterVoice): Float =
        (voice.percussionRootRate * FIFTH_RATIO).coerceIn(MIN_POOL_RATE, MAX_POOL_RATE)

    fun portalRate(voice: ChapterVoice): Float =
        voice.percussionRootRate.coerceIn(MIN_POOL_RATE, MAX_POOL_RATE)

    private fun pickAvailableIndex(rawIndex: Int, used: BooleanArray): Int {
        if (!used[rawIndex]) return rawIndex
        for (offset in DEDUP_OFFSETS) {
            val candidate = rawIndex + offset
            if (candidate in used.indices && !used[candidate]) {
                return candidate
            }
        }
        return rawIndex
    }
}

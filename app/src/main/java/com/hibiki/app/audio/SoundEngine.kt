package com.hibiki.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.hibiki.app.physics.PhysicsEvent
import com.hibiki.app.physics.Room
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Abstraction for Hibiki game audio playback so gameplay and tests remain decoupled from SoundPool.
 */
interface SoundPlayer {
    var enabled: Boolean
    fun setRoom(room: Room)
    fun onShotStarted()
    fun onShotReset(hadChimeHits: Boolean)
    fun playEvent(event: PhysicsEvent)
    fun release()
}

/**
 * Procedural [SoundPlayer] backed by a 12-stream [SoundPool].
 * Synthesizes 16 compact v2 WAV buffers (5 chapter voices, 5 resolving cadence chords, and
 * 6 in-key percussion/palm-mute accents) once into `context.cacheDir/hibiki_synth/` on an IO
 * coroutine and cleans up obsolete `v1_*.wav` files.
 */
class SoundEngine(context: Context) : SoundPlayer {

    private companion object {
        const val CACHE_SUBDIR = "hibiki_synth"
        const val SYNTH_VERSION = "v2"
        const val MAX_STREAMS = 12
        const val PALM_MUTE_FADE_STEPS = 6
        const val PALM_MUTE_STEP_MS = 26L
    }

    private enum class EffectKey {
        WOOD_TAP,
        STONE_TOCK,
        BAMBOO_BREATH,
        BAMBOO_CLACK,
        PORTAL_SHIMMER,
        PALM_MUTE,
    }

    private data class TrackedStream(
        val streamId: Int,
        val leftVol: Float,
        val rightVol: Float,
    )

    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val poolLock = Any()
    private val released = AtomicBoolean(false)

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val loadedIds = ConcurrentHashMap<Int, Boolean>()
    private val chapterChimeIds = AtomicIntegerArray(ChapterVoice.entries.size)
    private val chapterChordIds = AtomicIntegerArray(ChapterVoice.entries.size)
    private val effectSoundIds = ConcurrentHashMap<EffectKey, Int>()

    @Volatile
    private var activeProfile: RoomAcousticProfile = RoomAcousticProfile(
        voice = ChapterVoice.ANGLE,
        chimePitches = emptyMap(),
    )

    // Guarded by poolLock
    private val activeShotStreams = ArrayList<TrackedStream>(MAX_STREAMS)
    private var fadeJob: Job? = null
    private var wallBounceCount = 0
    private var stoneBounceCount = 0
    private var chimeHitsThisShot = 0

    @Volatile
    override var enabled: Boolean = true

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds[sampleId] = true
            }
        }
        scope.launch {
            prepareAndLoadSounds()
        }
    }

    override fun setRoom(room: Room) {
        activeProfile = RoomHarmony.resolve(room)
        synchronized(poolLock) {
            fadeJob?.cancel()
            fadeJob = null
            activeShotStreams.clear()
            wallBounceCount = 0
            stoneBounceCount = 0
            chimeHitsThisShot = 0
        }
    }

    override fun onShotStarted() {
        synchronized(poolLock) {
            fadeJob?.cancel()
            fadeJob = null
            activeShotStreams.clear()
            wallBounceCount = 0
            stoneBounceCount = 0
            chimeHitsThisShot = 0
        }
    }

    override fun onShotReset(hadChimeHits: Boolean) {
        if (!enabled || released.get()) {
            synchronized(poolLock) {
                fadeJob?.cancel()
                fadeJob = null
                activeShotStreams.clear()
                chimeHitsThisShot = 0
            }
            return
        }
        if (hadChimeHits) {
            triggerPalmMuteIfNeeded(forcePlayThump = true)
        }
    }

    override fun playEvent(event: PhysicsEvent) {
        if (!enabled || released.get()) return
        val profile = activeProfile
        val voice = profile.voice

        when (event) {
            is PhysicsEvent.WallBounce -> {
                val bounceIdx = synchronized(poolLock) { wallBounceCount++ }
                val rate = RoomHarmony.wallBounceRate(voice, bounceIdx)
                playEffect(EffectKey.WOOD_TAP, event.xNorm, gain = 0.58f, rate = rate)
            }

            is PhysicsEvent.StoneBounce -> {
                val bounceIdx = synchronized(poolLock) { stoneBounceCount++ }
                val rate = RoomHarmony.stoneBounceRate(voice, bounceIdx)
                playEffect(EffectKey.STONE_TOCK, event.xNorm, gain = 0.72f, rate = rate)
            }

            is PhysicsEvent.GatePass -> {
                playEffect(
                    EffectKey.BAMBOO_BREATH,
                    event.xNorm,
                    gain = 0.50f,
                    rate = RoomHarmony.gatePassRate(voice),
                )
            }

            is PhysicsEvent.GateBounce -> {
                playEffect(
                    EffectKey.BAMBOO_CLACK,
                    event.xNorm,
                    gain = 0.78f,
                    rate = RoomHarmony.gateBounceRate(voice),
                )
            }

            is PhysicsEvent.SwitchTriggered -> {
                playEffect(
                    EffectKey.BAMBOO_CLACK,
                    event.xNorm,
                    gain = 0.80f,
                    rate = RoomHarmony.switchRate(voice),
                )
            }

            is PhysicsEvent.PortalWarp -> {
                playEffect(
                    EffectKey.PORTAL_SHIMMER,
                    event.xNorm,
                    gain = 0.78f,
                    rate = RoomHarmony.portalRate(voice),
                )
            }

            is PhysicsEvent.ChimeHit -> {
                val pitch = profile.chimePitches[event.id]
                val rate = pitch?.playbackRate ?: fallbackRate(voice, event.hitIndex)
                val soundId = chapterChimeIds.get(voice.chapterIndex)
                playChimeAndTrack(soundId, event.xNorm, gain = 0.92f, rate = rate)
            }

            is PhysicsEvent.ShotEnded -> {
                if (event.cleared) {
                    synchronized(poolLock) {
                        fadeJob?.cancel()
                        fadeJob = null
                        activeShotStreams.clear()
                        chimeHitsThisShot = 0
                    }
                    val chordId = chapterChordIds.get(voice.chapterIndex)
                    playLoaded(chordId, xNorm = 0.5f, gain = 0.80f, rate = 1.0f)
                } else {
                    triggerPalmMuteIfNeeded(forcePlayThump = false)
                }
            }
        }
    }

    override fun release() {
        synchronized(poolLock) {
            if (released.compareAndSet(false, true)) {
                fadeJob?.cancel()
                fadeJob = null
                activeShotStreams.clear()
                scope.cancel()
                loadedIds.clear()
                effectSoundIds.clear()
                soundPool.release()
            }
        }
    }

    private fun triggerPalmMuteIfNeeded(forcePlayThump: Boolean) {
        val streamsToFade: List<TrackedStream>
        val shouldThump: Boolean
        synchronized(poolLock) {
            if (released.get()) return
            shouldThump = forcePlayThump || chimeHitsThisShot > 0
            streamsToFade = if (activeShotStreams.isNotEmpty()) {
                ArrayList(activeShotStreams)
            } else {
                emptyList()
            }
            activeShotStreams.clear()
            chimeHitsThisShot = 0
            fadeJob?.cancel()
            fadeJob = null
        }

        if (!shouldThump && streamsToFade.isEmpty()) return

        if (shouldThump) {
            playEffect(
                EffectKey.PALM_MUTE,
                xNorm = 0.5f,
                gain = 0.28f,
                rate = activeProfile.voice.percussionRootRate,
            )
        }

        if (streamsToFade.isEmpty()) return

        val job = scope.launch {
            for (step in 1..PALM_MUTE_FADE_STEPS) {
                delay(PALM_MUTE_STEP_MS)
                val factor = (PALM_MUTE_FADE_STEPS - step).toFloat() / PALM_MUTE_FADE_STEPS.toFloat()
                synchronized(poolLock) {
                    if (released.get()) return@launch
                    for (stream in streamsToFade) {
                        if (step < PALM_MUTE_FADE_STEPS) {
                            soundPool.setVolume(
                                stream.streamId,
                                stream.leftVol * factor,
                                stream.rightVol * factor,
                            )
                        } else {
                            soundPool.stop(stream.streamId)
                        }
                    }
                }
            }
        }
        synchronized(poolLock) {
            if (released.get()) {
                job.cancel()
            } else {
                fadeJob = job
            }
        }
    }

    private fun fallbackRate(voice: ChapterVoice, hitIndex: Int): Float {
        val idx = hitIndex.coerceIn(0, voice.scaleHz.lastIndex)
        return (voice.scaleHz[idx] / voice.refFreqHz).coerceIn(0.55f, 1.95f)
    }

    private fun prepareAndLoadSounds() {
        if (released.get()) return
        val cacheDir = File(appContext.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
        cleanupStaleCacheFiles(cacheDir)

        for (voice in ChapterVoice.entries) {
            if (released.get()) return
            val chimeBytes = ChimeSynth.expectedWavByteCount(ChimeSynth.chimeDurationFor(voice))
            val chimeFile = ensureWavFile(
                dir = cacheDir,
                fileName = "${SYNTH_VERSION}_chime_${voice.id}.wav",
                expectedBytes = chimeBytes,
            ) {
                ChimeSynth.encodeWav(ChimeSynth.synthesizeChapterChimePcm(voice))
            }
            synchronized(poolLock) {
                if (released.get()) return
                chapterChimeIds.set(voice.chapterIndex, soundPool.load(chimeFile.absolutePath, 1))
            }

            if (released.get()) return
            val chordBytes = ChimeSynth.expectedWavByteCount(ChimeSynth.CLEAR_CHORD_DURATION_SEC)
            val chordFile = ensureWavFile(
                dir = cacheDir,
                fileName = "${SYNTH_VERSION}_chord_${voice.id}.wav",
                expectedBytes = chordBytes,
            ) {
                ChimeSynth.encodeWav(ChimeSynth.synthesizeChapterClearChordPcm(voice))
            }
            synchronized(poolLock) {
                if (released.get()) return
                chapterChordIds.set(voice.chapterIndex, soundPool.load(chordFile.absolutePath, 1))
            }
        }

        val effects = listOf(
            Triple(EffectKey.WOOD_TAP, "${SYNTH_VERSION}_wood_tap.wav", ChimeSynth.WOOD_TAP_DURATION_SEC) to
                { ChimeSynth.synthesizeWoodTapPcm() },
            Triple(EffectKey.STONE_TOCK, "${SYNTH_VERSION}_stone_tock.wav", ChimeSynth.STONE_TOCK_DURATION_SEC) to
                { ChimeSynth.synthesizeStoneTockPcm() },
            Triple(EffectKey.BAMBOO_BREATH, "${SYNTH_VERSION}_bamboo_breath.wav", ChimeSynth.BAMBOO_BREATH_DURATION_SEC) to
                { ChimeSynth.synthesizeBambooBreathPcm() },
            Triple(EffectKey.BAMBOO_CLACK, "${SYNTH_VERSION}_bamboo_clack.wav", ChimeSynth.BAMBOO_CLACK_DURATION_SEC) to
                { ChimeSynth.synthesizeBambooClackPcm() },
            Triple(EffectKey.PORTAL_SHIMMER, "${SYNTH_VERSION}_portal_shimmer.wav", ChimeSynth.PORTAL_SHIMMER_DURATION_SEC) to
                { ChimeSynth.synthesizePortalShimmerPcm() },
            Triple(EffectKey.PALM_MUTE, "${SYNTH_VERSION}_palm_mute.wav", ChimeSynth.PALM_MUTE_DURATION_SEC) to
                { ChimeSynth.synthesizePalmMutePcm() },
        )

        for ((meta, synth) in effects) {
            if (released.get()) return
            val (key, fileName, durationSec) = meta
            val wavFile = ensureWavFile(
                dir = cacheDir,
                fileName = fileName,
                expectedBytes = ChimeSynth.expectedWavByteCount(durationSec),
            ) {
                ChimeSynth.encodeWav(synth())
            }
            synchronized(poolLock) {
                if (released.get()) return
                effectSoundIds[key] = soundPool.load(wavFile.absolutePath, 1)
            }
        }
    }

    private fun cleanupStaleCacheFiles(cacheDir: File) {
        cacheDir.listFiles()?.forEach { file ->
            if (file.isFile && !file.name.startsWith("${SYNTH_VERSION}_")) {
                file.delete()
            }
        }
    }

    private fun ensureWavFile(
        dir: File,
        fileName: String,
        expectedBytes: Long,
        generator: () -> ByteArray,
    ): File {
        val target = File(dir, fileName)
        if (isValidCachedWav(target, expectedBytes)) {
            return target
        }
        val bytes = generator()
        val tmp = File.createTempFile("$fileName.", ".tmp", dir)
        try {
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
            }
        } finally {
            if (tmp.exists()) {
                tmp.delete()
            }
        }
        return target
    }

    private fun isValidCachedWav(file: File, expectedBytes: Long): Boolean {
        if (!file.exists() || file.length() != expectedBytes || expectedBytes < 44L) {
            return false
        }
        return runCatching {
            val header = ByteArray(44)
            RandomAccessFile(file, "r").use { raf ->
                if (raf.read(header) != 44) return false
            }
            val riff = header[0] == 'R'.code.toByte() &&
                header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() &&
                header[3] == 'F'.code.toByte()
            val wave = header[8] == 'W'.code.toByte() &&
                header[9] == 'A'.code.toByte() &&
                header[10] == 'V'.code.toByte() &&
                header[11] == 'E'.code.toByte()
            val data = header[36] == 'd'.code.toByte() &&
                header[37] == 'a'.code.toByte() &&
                header[38] == 't'.code.toByte() &&
                header[39] == 'a'.code.toByte()
            val dataSize = ((header[40].toInt() and 0xFF) or
                ((header[41].toInt() and 0xFF) shl 8) or
                ((header[42].toInt() and 0xFF) shl 16) or
                ((header[43].toInt() and 0xFF) shl 24)).toLong()
            riff && wave && data && (44L + dataSize == expectedBytes)
        }.getOrDefault(false)
    }

    private fun playEffect(key: EffectKey, xNorm: Float, gain: Float, rate: Float = 1.0f) {
        val soundId = effectSoundIds[key] ?: return
        playLoaded(soundId, xNorm, gain, rate)
    }

    private fun playChimeAndTrack(soundId: Int, xNorm: Float, gain: Float, rate: Float) {
        if (soundId <= 0 || loadedIds[soundId] != true) return
        val (leftBase, rightBase) = ChimeSynth.stereoPanVolumes(xNorm)
        val left = (leftBase * gain).coerceIn(0f, 1f)
        val right = (rightBase * gain).coerceIn(0f, 1f)
        val clampedRate = rate.coerceIn(0.5f, 2.0f)
        synchronized(poolLock) {
            if (released.get()) return
            val streamId = soundPool.play(soundId, left, right, 1, 0, clampedRate)
            chimeHitsThisShot++
            if (streamId != 0) {
                if (activeShotStreams.size >= MAX_STREAMS) {
                    activeShotStreams.removeAt(0)
                }
                activeShotStreams.add(TrackedStream(streamId, left, right))
            }
        }
    }

    private fun playLoaded(soundId: Int, xNorm: Float, gain: Float, rate: Float = 1.0f) {
        if (soundId <= 0 || loadedIds[soundId] != true) return
        val (leftBase, rightBase) = ChimeSynth.stereoPanVolumes(xNorm)
        val left = (leftBase * gain).coerceIn(0f, 1f)
        val right = (rightBase * gain).coerceIn(0f, 1f)
        val clampedRate = rate.coerceIn(0.5f, 2.0f)
        synchronized(poolLock) {
            if (released.get()) return
            soundPool.play(soundId, left, right, 1, 0, clampedRate)
        }
    }
}

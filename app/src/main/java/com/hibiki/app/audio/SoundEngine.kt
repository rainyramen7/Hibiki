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
    fun onPause()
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
        const val PRIORITY_PERCUSSION = 1
        const val PRIORITY_ACCENT = 2
        const val PRIORITY_CHIME = 3
        const val PRIORITY_CLEAR_CHORD = 4
    }

    private enum class EffectKey(val priority: Int) {
        WOOD_TAP(PRIORITY_PERCUSSION),
        STONE_TOCK(PRIORITY_PERCUSSION),
        BAMBOO_BREATH(PRIORITY_ACCENT),
        BAMBOO_CLACK(PRIORITY_PERCUSSION),
        PORTAL_SHIMMER(PRIORITY_ACCENT),
        PALM_MUTE(PRIORITY_PERCUSSION),
    }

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
    private var wallBounceCount = 0
    private var stoneBounceCount = 0

    private val palmMute = PalmMuteController(
        scope = scope,
        lock = poolLock,
        maxStreams = MAX_STREAMS,
        fadeSteps = PALM_MUTE_FADE_STEPS,
        stepDelayMs = PALM_MUTE_STEP_MS,
        onSetVolume = { streamId, left, right -> soundPool.setVolume(streamId, left, right) },
        onStop = { streamId -> soundPool.stop(streamId) },
    )

    @Volatile
    private var _enabled: Boolean = true

    override var enabled: Boolean
        get() = _enabled
        set(value) {
            _enabled = value
            if (!value) {
                palmMute.stopAllForMute()
            }
        }

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds[sampleId] = true
            }
        }
        scope.launch {
            runCatching { prepareAndLoadSounds() }
        }
    }

    override fun setRoom(room: Room) {
        activeProfile = RoomHarmony.resolve(room)
        synchronized(poolLock) {
            wallBounceCount = 0
            stoneBounceCount = 0
            palmMute.onRoomChanged()
        }
    }

    override fun onShotStarted() {
        synchronized(poolLock) {
            wallBounceCount = 0
            stoneBounceCount = 0
            palmMute.onShotStarted()
        }
    }

    override fun onShotReset(hadChimeHits: Boolean) {
        if (!enabled || released.get()) {
            palmMute.stopAllForMute()
            return
        }
        if (hadChimeHits) {
            triggerPalmMuteIfNeeded(forcePlayThump = true)
        }
    }

    override fun onPause() {
        palmMute.stopAllForMute()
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
                    palmMute.onRoomCleared()
                    val chordId = chapterChordIds.get(voice.chapterIndex)
                    val chordStreamId = playLoaded(
                        soundId = chordId,
                        xNorm = 0.5f,
                        gain = 0.80f,
                        rate = 1.0f,
                        priority = PRIORITY_CLEAR_CHORD,
                    )
                    if (chordStreamId != 0) {
                        palmMute.trackClearChordStream(chordStreamId)
                    }
                } else {
                    triggerPalmMuteIfNeeded(forcePlayThump = false)
                }
            }
        }
    }

    override fun release() {
        synchronized(poolLock) {
            if (released.compareAndSet(false, true)) {
                palmMute.release()
                scope.cancel()
                loadedIds.clear()
                effectSoundIds.clear()
                soundPool.release()
            }
        }
    }

    private fun triggerPalmMuteIfNeeded(forcePlayThump: Boolean) {
        val shouldThump = palmMute.startPalmMute(forcePlayThump = forcePlayThump)
        if (shouldThump) {
            playEffect(
                EffectKey.PALM_MUTE,
                xNorm = 0.5f,
                gain = 0.28f,
                rate = activeProfile.voice.percussionRootRate,
            )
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

        // 1. Prioritize active room's chapter chime so the very first shot plays immediately.
        val priorityVoice = activeProfile.voice
        loadChapterChime(cacheDir, priorityVoice)

        // 2. Load all 6 compact percussion/accent WAVs (~53k samples total) before other chapters.
        val effects = listOf(
            Triple(EffectKey.WOOD_TAP, "${SYNTH_VERSION}_wood_tap.wav", ChimeSynth.WOOD_TAP_DURATION_SEC) to
                { ChimeSynth.synthesizeWoodTapPcm() },
            Triple(EffectKey.STONE_TOCK, "${SYNTH_VERSION}_stone_tock.wav", ChimeSynth.STONE_TOCK_DURATION_SEC) to
                { ChimeSynth.synthesizeStoneTockPcm() },
            Triple(EffectKey.BAMBOO_CLACK, "${SYNTH_VERSION}_bamboo_clack.wav", ChimeSynth.BAMBOO_CLACK_DURATION_SEC) to
                { ChimeSynth.synthesizeBambooClackPcm() },
            Triple(EffectKey.BAMBOO_BREATH, "${SYNTH_VERSION}_bamboo_breath.wav", ChimeSynth.BAMBOO_BREATH_DURATION_SEC) to
                { ChimeSynth.synthesizeBambooBreathPcm() },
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

        // 3. Load active chapter's resolving cadence chord.
        loadChapterChord(cacheDir, priorityVoice)

        // 4. Load remaining 4 chapters in background order.
        for (voice in ChapterVoice.entries) {
            if (voice == priorityVoice) continue
            loadChapterChime(cacheDir, voice)
            loadChapterChord(cacheDir, voice)
        }
    }

    private fun loadChapterChime(cacheDir: File, voice: ChapterVoice) {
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
    }

    private fun loadChapterChord(cacheDir: File, voice: ChapterVoice) {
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

    private fun cleanupStaleCacheFiles(cacheDir: File) {
        cacheDir.listFiles()?.forEach { file ->
            if (file.isFile && (!file.name.startsWith("${SYNTH_VERSION}_") || file.name.endsWith(".tmp"))) {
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
        if (!file.isFile || file.length() != expectedBytes || expectedBytes < 44L) {
            return false
        }
        return runCatching {
            val header = ByteArray(44)
            RandomAccessFile(file, "r").use { raf ->
                raf.readFully(header)
            }
            val riff = header[0] == 'R'.code.toByte() &&
                header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() &&
                header[3] == 'F'.code.toByte()
            val riffChunkSize = readUnsignedIntLE(header, 4)
            val wave = header[8] == 'W'.code.toByte() &&
                header[9] == 'A'.code.toByte() &&
                header[10] == 'V'.code.toByte() &&
                header[11] == 'E'.code.toByte()
            val data = header[36] == 'd'.code.toByte() &&
                header[37] == 'a'.code.toByte() &&
                header[38] == 't'.code.toByte() &&
                header[39] == 'a'.code.toByte()
            val dataSize = readUnsignedIntLE(header, 40)
            riff &&
                wave &&
                data &&
                (riffChunkSize == expectedBytes - 8L) &&
                (44L + dataSize == expectedBytes)
        }.getOrDefault(false)
    }

    private fun readUnsignedIntLE(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)).toLong() and 0xFFFFFFFFL

    private fun playEffect(key: EffectKey, xNorm: Float, gain: Float, rate: Float = 1.0f) {
        val soundId = effectSoundIds[key] ?: return
        playLoaded(soundId, xNorm, gain, rate, priority = key.priority)
    }

    private fun playChimeAndTrack(soundId: Int, xNorm: Float, gain: Float, rate: Float) {
        if (soundId <= 0 || loadedIds[soundId] != true) return
        val (leftBase, rightBase) = ChimeSynth.stereoPanVolumes(xNorm)
        val left = (leftBase * gain).coerceIn(0f, 1f)
        val right = (rightBase * gain).coerceIn(0f, 1f)
        val clampedRate = rate.coerceIn(0.5f, 2.0f)
        synchronized(poolLock) {
            if (released.get()) return
            val streamId = soundPool.play(soundId, left, right, PRIORITY_CHIME, 0, clampedRate)
            palmMute.trackChimeStream(streamId, left, right)
        }
    }

    private fun playLoaded(
        soundId: Int,
        xNorm: Float,
        gain: Float,
        rate: Float = 1.0f,
        priority: Int = PRIORITY_PERCUSSION,
    ): Int {
        if (soundId <= 0 || loadedIds[soundId] != true) return 0
        val (leftBase, rightBase) = ChimeSynth.stereoPanVolumes(xNorm)
        val left = (leftBase * gain).coerceIn(0f, 1f)
        val right = (rightBase * gain).coerceIn(0f, 1f)
        val clampedRate = rate.coerceIn(0.5f, 2.0f)
        return synchronized(poolLock) {
            if (released.get()) 0 else soundPool.play(soundId, left, right, priority, 0, clampedRate)
        }
    }
}

/**
 * Coordinates active chime streams, smooth palm-mute fade-outs, and immediate mute/retry
 * cancellation under a single lock with monotonic generation tokens to prevent fade races.
 */
internal class PalmMuteController(
    private val scope: CoroutineScope,
    private val lock: Any,
    private val maxStreams: Int,
    private val fadeSteps: Int,
    private val stepDelayMs: Long,
    private val onSetVolume: (streamId: Int, left: Float, right: Float) -> Unit,
    private val onStop: (streamId: Int) -> Unit,
) {
    private data class TrackedStream(
        val streamId: Int,
        val leftVol: Float,
        val rightVol: Float,
    )

    private val activeShotStreams = ArrayList<TrackedStream>(maxStreams)
    private val fadingStreams = ArrayList<TrackedStream>(maxStreams)
    private var lastChordStreamId: Int = 0
    private var chimeHitsThisShot: Int = 0
    private var fadeJob: Job? = null
    private var fadeGeneration: Long = 0L
    private var released: Boolean = false

    fun trackChimeStream(streamId: Int, leftVol: Float, rightVol: Float) {
        synchronized(lock) {
            if (released) return
            chimeHitsThisShot++
            if (streamId != 0) {
                if (activeShotStreams.size >= maxStreams) {
                    activeShotStreams.removeAt(0)
                }
                activeShotStreams.add(TrackedStream(streamId, leftVol, rightVol))
            }
        }
    }

    fun trackClearChordStream(streamId: Int) {
        synchronized(lock) {
            if (released) return
            lastChordStreamId = streamId
        }
    }

    fun onShotStarted() {
        synchronized(lock) {
            cancelAndStopFadingLocked()
            activeShotStreams.clear()
            chimeHitsThisShot = 0
        }
    }

    /**
     * Called on room change: stops any active mid-flight chimes and fading streams to prevent
     * cross-chapter clashes while leaving a freshly triggered clear chord tail intact.
     */
    fun onRoomChanged() {
        synchronized(lock) {
            cancelAndStopFadingLocked()
            if (!released) {
                for (stream in activeShotStreams) {
                    onStop(stream.streamId)
                }
            }
            activeShotStreams.clear()
            chimeHitsThisShot = 0
        }
    }

    fun onRoomCleared() {
        synchronized(lock) {
            cancelAndStopFadingLocked()
            activeShotStreams.clear()
            chimeHitsThisShot = 0
        }
    }

    fun stopAllForMute() {
        synchronized(lock) {
            cancelAndStopFadingLocked()
            if (!released) {
                for (stream in activeShotStreams) {
                    onStop(stream.streamId)
                }
                if (lastChordStreamId != 0) {
                    onStop(lastChordStreamId)
                }
            }
            activeShotStreams.clear()
            lastChordStreamId = 0
            chimeHitsThisShot = 0
        }
    }

    fun startPalmMute(forcePlayThump: Boolean): Boolean {
        synchronized(lock) {
            if (released) return false
            val shouldThump = forcePlayThump || chimeHitsThisShot > 0
            val toFade = ArrayList<TrackedStream>(activeShotStreams.size + fadingStreams.size)
            toFade.addAll(fadingStreams)
            toFade.addAll(activeShotStreams)
            activeShotStreams.clear()
            chimeHitsThisShot = 0

            fadeGeneration++
            fadeJob?.cancel()
            fadeJob = null
            fadingStreams.clear()

            if (toFade.isEmpty()) {
                return shouldThump
            }

            fadingStreams.addAll(toFade)
            val myGen = fadeGeneration
            fadeJob = scope.launch {
                for (step in 1..fadeSteps) {
                    delay(stepDelayMs)
                    val factor = (fadeSteps - step).toFloat() / fadeSteps.toFloat()
                    synchronized(lock) {
                        if (released || fadeGeneration != myGen) return@launch
                        for (stream in fadingStreams) {
                            if (step < fadeSteps) {
                                onSetVolume(
                                    stream.streamId,
                                    stream.leftVol * factor,
                                    stream.rightVol * factor,
                                )
                            } else {
                                onStop(stream.streamId)
                            }
                        }
                        if (step >= fadeSteps) {
                            fadingStreams.clear()
                            fadeJob = null
                        }
                    }
                }
            }
            return shouldThump
        }
    }

    fun release() {
        synchronized(lock) {
            released = true
            fadeGeneration++
            fadeJob?.cancel()
            fadeJob = null
            fadingStreams.clear()
            activeShotStreams.clear()
            lastChordStreamId = 0
            chimeHitsThisShot = 0
        }
    }

    private fun cancelAndStopFadingLocked() {
        fadeGeneration++
        fadeJob?.cancel()
        fadeJob = null
        if (!released) {
            for (stream in fadingStreams) {
                onStop(stream.streamId)
            }
        }
        fadingStreams.clear()
    }
}

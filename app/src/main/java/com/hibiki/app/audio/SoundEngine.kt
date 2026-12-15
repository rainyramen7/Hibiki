package com.hibiki.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.hibiki.app.physics.PhysicsEvent
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Abstraction for Hibiki game audio playback so gameplay and tests remain decoupled from SoundPool.
 */
interface SoundPlayer {
    var enabled: Boolean
    fun playEvent(event: PhysicsEvent)
    fun release()
}

/**
 * Procedural [SoundPlayer] backed by a 12-stream [SoundPool].
 * Synthesizes WAV buffers once into `context.cacheDir/hibiki_synth/` on an IO coroutine.
 */
class SoundEngine(context: Context) : SoundPlayer {

    private companion object {
        const val CACHE_SUBDIR = "hibiki_synth"
        const val SYNTH_VERSION = "v1"
        const val MAX_STREAMS = 12
    }

    private enum class SoundKey {
        WOOD_TAP,
        STONE_TOCK,
        GATE_SNAP,
        PORTAL_FIFTH,
        CLEAR_CHORD,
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
    private val bellSoundIds = AtomicIntegerArray(ChimeSynth.YO_PENTATONIC_HZ.size)
    private val effectSoundIds = ConcurrentHashMap<SoundKey, Int>()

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

    override fun playEvent(event: PhysicsEvent) {
        if (!enabled || released.get()) return

        when (event) {
            is PhysicsEvent.WallBounce ->
                playKey(SoundKey.WOOD_TAP, event.xNorm, gain = 0.65f)
            is PhysicsEvent.StoneBounce ->
                playKey(SoundKey.STONE_TOCK, event.xNorm, gain = 0.80f)
            is PhysicsEvent.GatePass ->
                playKey(SoundKey.GATE_SNAP, event.xNorm, gain = 0.45f, rate = 0.90f)
            is PhysicsEvent.GateBounce ->
                playKey(SoundKey.GATE_SNAP, event.xNorm, gain = 0.85f, rate = 1.0f)
            is PhysicsEvent.SwitchTriggered ->
                playKey(SoundKey.GATE_SNAP, event.xNorm, gain = 0.85f, rate = 1.35f)
            is PhysicsEvent.PortalWarp ->
                playKey(SoundKey.PORTAL_FIFTH, event.xNorm, gain = 0.85f)
            is PhysicsEvent.ChimeHit -> {
                val index = event.hitIndex.coerceIn(0, bellSoundIds.length() - 1)
                val soundId = bellSoundIds.get(index)
                playLoaded(soundId, event.xNorm, gain = 0.95f)
            }
            is PhysicsEvent.ShotEnded -> {
                if (event.cleared) {
                    playKey(SoundKey.CLEAR_CHORD, xNorm = 0.5f, gain = 0.85f)
                }
            }
        }
    }

    override fun release() {
        synchronized(poolLock) {
            if (released.compareAndSet(false, true)) {
                scope.cancel()
                loadedIds.clear()
                effectSoundIds.clear()
                soundPool.release()
            }
        }
    }

    private fun prepareAndLoadSounds() {
        if (released.get()) return
        val cacheDir = File(appContext.cacheDir, CACHE_SUBDIR).apply { mkdirs() }

        ChimeSynth.YO_PENTATONIC_HZ.forEachIndexed { index, freqHz ->
            if (released.get()) return
            val wavFile = ensureWavFile(cacheDir, "${SYNTH_VERSION}_bell_$index.wav") {
                ChimeSynth.encodeWav(ChimeSynth.synthesizeBellPcm(freqHz))
            }
            synchronized(poolLock) {
                if (released.get()) return
                bellSoundIds.set(index, soundPool.load(wavFile.absolutePath, 1))
            }
        }

        val effectGenerators = listOf(
            SoundKey.WOOD_TAP to { ChimeSynth.synthesizeWoodTapPcm() },
            SoundKey.STONE_TOCK to { ChimeSynth.synthesizeStoneTockPcm() },
            SoundKey.GATE_SNAP to { ChimeSynth.synthesizeGateSnapPcm() },
            SoundKey.PORTAL_FIFTH to { ChimeSynth.synthesizePortalFifthPcm() },
            SoundKey.CLEAR_CHORD to { ChimeSynth.synthesizeClearChordPcm() },
        )

        for ((key, synthesize) in effectGenerators) {
            if (released.get()) return
            val wavFile = ensureWavFile(cacheDir, "${SYNTH_VERSION}_${key.name.lowercase()}.wav") {
                ChimeSynth.encodeWav(synthesize())
            }
            synchronized(poolLock) {
                if (released.get()) return
                effectSoundIds[key] = soundPool.load(wavFile.absolutePath, 1)
            }
        }
    }

    private fun ensureWavFile(dir: File, fileName: String, produceWav: () -> ByteArray): File {
        val target = File(dir, fileName)
        if (target.exists() && target.length() > 44L) {
            return target
        }
        val tmp = File.createTempFile("$fileName.", ".tmp", dir)
        try {
            tmp.writeBytes(produceWav())
            if (!tmp.renameTo(target)) {
                if (!target.exists() || target.length() <= 44L) {
                    target.writeBytes(tmp.readBytes())
                }
            }
        } finally {
            tmp.delete()
        }
        return target
    }

    private fun playKey(key: SoundKey, xNorm: Float, gain: Float, rate: Float = 1.0f) {
        val soundId = effectSoundIds[key] ?: return
        playLoaded(soundId, xNorm, gain, rate)
    }

    private fun playLoaded(soundId: Int, xNorm: Float, gain: Float, rate: Float = 1.0f) {
        if (soundId <= 0 || loadedIds[soundId] != true) return
        val (leftPan, rightPan) = ChimeSynth.stereoPanVolumes(xNorm)
        val left = (leftPan * gain).coerceIn(0f, 1f)
        val right = (rightPan * gain).coerceIn(0f, 1f)
        synchronized(poolLock) {
            if (released.get()) return
            soundPool.play(
                soundId,
                left,
                right,
                /* priority = */ 1,
                /* loop = */ 0,
                rate,
            )
        }
    }
}

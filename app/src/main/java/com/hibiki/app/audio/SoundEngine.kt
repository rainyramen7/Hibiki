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
        val expectedBellBytes = ChimeSynth.expectedWavByteCount(ChimeSynth.BELL_DURATION_SEC)

        ChimeSynth.YO_PENTATONIC_HZ.forEachIndexed { index, freqHz ->
            if (released.get()) return
            val wavFile = ensureWavFile(
                dir = cacheDir,
                fileName = "${SYNTH_VERSION}_bell_$index.wav",
                expectedBytes = expectedBellBytes,
            ) {
                ChimeSynth.encodeWav(ChimeSynth.synthesizeBellPcm(freqHz))
            }
            synchronized(poolLock) {
                if (released.get()) return
                bellSoundIds.set(index, soundPool.load(wavFile.absolutePath, 1))
            }
        }

        val effectGenerators = listOf(
            Triple(SoundKey.WOOD_TAP, ChimeSynth.WOOD_TAP_DURATION_SEC) { ChimeSynth.synthesizeWoodTapPcm() },
            Triple(SoundKey.STONE_TOCK, ChimeSynth.STONE_TOCK_DURATION_SEC) { ChimeSynth.synthesizeStoneTockPcm() },
            Triple(SoundKey.GATE_SNAP, ChimeSynth.GATE_SNAP_DURATION_SEC) { ChimeSynth.synthesizeGateSnapPcm() },
            Triple(SoundKey.PORTAL_FIFTH, ChimeSynth.PORTAL_FIFTH_DURATION_SEC) { ChimeSynth.synthesizePortalFifthPcm() },
            Triple(SoundKey.CLEAR_CHORD, ChimeSynth.CLEAR_CHORD_DURATION_SEC) { ChimeSynth.synthesizeClearChordPcm() },
        )

        for ((key, durationSec, synthesize) in effectGenerators) {
            if (released.get()) return
            val wavFile = ensureWavFile(
                dir = cacheDir,
                fileName = "${SYNTH_VERSION}_${key.name.lowercase()}.wav",
                expectedBytes = ChimeSynth.expectedWavByteCount(durationSec),
            ) {
                ChimeSynth.encodeWav(synthesize())
            }
            synchronized(poolLock) {
                if (released.get()) return
                effectSoundIds[key] = soundPool.load(wavFile.absolutePath, 1)
            }
        }
    }

    private fun ensureWavFile(
        dir: File,
        fileName: String,
        expectedBytes: Long,
        produceWav: () -> ByteArray,
    ): File {
        val target = File(dir, fileName)
        if (isValidCachedWav(target, expectedBytes)) {
            return target
        }
        val wavBytes = produceWav()
        val exactBytes = wavBytes.size.toLong()
        val tmp = File.createTempFile("$fileName.", ".tmp", dir)
        try {
            tmp.writeBytes(wavBytes)
            if (tmp.length() == exactBytes) {
                if (target.exists() && !isValidCachedWav(target, exactBytes)) {
                    target.delete()
                }
                if (!tmp.renameTo(target) && !isValidCachedWav(target, exactBytes)) {
                    target.writeBytes(wavBytes)
                }
            }
        } finally {
            tmp.delete()
        }
        return target
    }

    private fun isValidCachedWav(file: File, expectedBytes: Long): Boolean {
        if (!file.isFile || file.length() != expectedBytes || expectedBytes < 44L) {
            return false
        }
        val header = ByteArray(44)
        val bytesRead = runCatching {
            file.inputStream().use { input ->
                var total = 0
                while (total < 44) {
                    val read = input.read(header, total, 44 - total)
                    if (read <= 0) break
                    total += read
                }
                total
            }
        }.getOrDefault(0)
        if (bytesRead != 44) return false
        if (header[0] != 'R'.code.toByte() ||
            header[1] != 'I'.code.toByte() ||
            header[2] != 'F'.code.toByte() ||
            header[3] != 'F'.code.toByte() ||
            header[8] != 'W'.code.toByte() ||
            header[9] != 'A'.code.toByte() ||
            header[10] != 'V'.code.toByte() ||
            header[11] != 'E'.code.toByte() ||
            header[36] != 'd'.code.toByte() ||
            header[37] != 'a'.code.toByte() ||
            header[38] != 't'.code.toByte() ||
            header[39] != 'a'.code.toByte()
        ) {
            return false
        }
        val riffSize = readIntLE(header, 4)
        val dataSize = readIntLE(header, 40)
        return riffSize + 8L == expectedBytes && dataSize + 44L == expectedBytes
    }

    private fun readIntLE(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)).toLong() and 0xFFFFFFFFL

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

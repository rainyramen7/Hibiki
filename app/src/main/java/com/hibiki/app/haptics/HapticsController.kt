package com.hibiki.app.haptics

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi
import com.hibiki.app.physics.PhysicsEvent

/**
 * Abstraction for Hibiki tactile feedback so audio mute and haptics mute stay strictly independent.
 */
interface HapticsController {
    var enabled: Boolean
    fun onAimTick()
    fun onEvent(event: PhysicsEvent)
}

/**
 * Pixel HD haptic controller:
 * - API 36+ (`Build.VERSION_CODES.BAKLAVA`) with `areEnvelopeEffectsSupported()`: uses
 *   `VibrationEffect.BasicEnvelopeBuilder` for sculpted frequency/sharpness envelopes.
 * - API 30–35: uses `VibrationEffect.Composition` primitives when supported by hardware.
 * - API 26–29 (and fallback): uses `VibrationEffect.createOneShot`.
 *
 * All [VibrationEffect] and [VibrationAttributes] instances are pre-built once at initialization
 * so 120Hz impacts and 3° aim ticks allocate zero objects at runtime.
 */
class AndroidHapticsController(context: Context) : HapticsController {

    private val vibrator: Vibrator? = resolveVibrator(context.applicationContext)
    private val hasVibrator: Boolean = vibrator?.hasVibrator() == true

    private val touchAttributes: Any? =
        if (hasVibrator && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33Haptics.createTouchAttributes()
        } else {
            null
        }

    private val aimTickEffect: VibrationEffect?
    private val wallEffect: VibrationEffect?
    private val stoneEffect: VibrationEffect?
    private val gatePassEffect: VibrationEffect?
    private val gateBounceEffect: VibrationEffect?
    private val switchEffect: VibrationEffect?
    private val portalEffect: VibrationEffect?
    private val chimeEffect: VibrationEffect?
    private val clearEffect: VibrationEffect?

    @Volatile
    override var enabled: Boolean = true

    private var lastAimTickElapsedMs: Long = 0L

    init {
        val vib = vibrator
        if (!hasVibrator || vib == null) {
            aimTickEffect = null
            wallEffect = null
            stoneEffect = null
            gatePassEffect = null
            gateBounceEffect = null
            switchEffect = null
            portalEffect = null
            chimeEffect = null
            clearEffect = null
        } else {
            aimTickEffect = buildAimTickEffect(vib)
            wallEffect = buildEventEffect(vib, EventKind.WALL)
            stoneEffect = buildEventEffect(vib, EventKind.STONE)
            gatePassEffect = buildEventEffect(vib, EventKind.GATE_PASS)
            gateBounceEffect = buildEventEffect(vib, EventKind.GATE_BOUNCE)
            switchEffect = buildEventEffect(vib, EventKind.SWITCH)
            portalEffect = buildEventEffect(vib, EventKind.PORTAL)
            chimeEffect = buildEventEffect(vib, EventKind.CHIME)
            clearEffect = buildEventEffect(vib, EventKind.CLEAR)
        }
    }

    override fun onAimTick() {
        if (!enabled || !hasVibrator) return
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - lastAimTickElapsedMs < AIM_TICK_COOLDOWN_MS) return
        lastAimTickElapsedMs = nowMs
        val vib = vibrator ?: return
        val effect = aimTickEffect ?: return
        dispatch(vib, effect)
    }

    override fun onEvent(event: PhysicsEvent) {
        if (!enabled || !hasVibrator) return
        val vib = vibrator ?: return
        val effect = when (event) {
            is PhysicsEvent.WallBounce -> wallEffect
            is PhysicsEvent.StoneBounce -> stoneEffect
            is PhysicsEvent.GatePass -> gatePassEffect
            is PhysicsEvent.GateBounce -> gateBounceEffect
            is PhysicsEvent.SwitchTriggered -> switchEffect
            is PhysicsEvent.PortalWarp -> portalEffect
            is PhysicsEvent.ChimeHit -> chimeEffect
            is PhysicsEvent.ShotEnded -> if (event.cleared) clearEffect else null
        } ?: return
        dispatch(vib, effect)
    }

    private enum class EventKind {
        WALL,
        STONE,
        GATE_PASS,
        GATE_BOUNCE,
        SWITCH,
        PORTAL,
        CHIME,
        CLEAR,
    }

    private fun buildAimTickEffect(vib: Vibrator): VibrationEffect = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK) ->
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.25f)
                .compose()

        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK) ->
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.25f)
                .compose()

        else ->
            VibrationEffect.createOneShot(8L, 45)
    }

    private fun buildEventEffect(vib: Vibrator, kind: EventKind): VibrationEffect = when {
        Build.VERSION.SDK_INT >= 36 && vib.areEnvelopeEffectsSupported() ->
            buildEnvelopeEffect(vib, kind)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            buildCompositionOrFallback(vib, kind)
        else ->
            buildOneShotEffect(kind)
    }

    @RequiresApi(36)
    private fun buildEnvelopeEffect(vib: Vibrator, kind: EventKind): VibrationEffect {
        val info = vib.envelopeEffectInfo
        val minPointMs = maxOf(20L, info.minControlPointDurationMillis)
        val maxPointMs = info.maxControlPointDurationMillis
            .takeIf { it >= minPointMs }
            ?: Long.MAX_VALUE

        return try {
            val builder = VibrationEffect.BasicEnvelopeBuilder()
            when (kind) {
                EventKind.WALL -> {
                    builder.setInitialSharpness(0.35f)
                        .addControlPoint(0.45f, 0.30f, 20L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.0f, 0.15f, 20L.coerceIn(minPointMs, maxPointMs))
                }

                EventKind.STONE -> {
                    builder.setInitialSharpness(0.20f)
                        .addControlPoint(0.70f, 0.25f, 20L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.0f, 0.10f, 25L.coerceIn(minPointMs, maxPointMs))
                }

                EventKind.GATE_PASS -> {
                    builder.setInitialSharpness(0.65f)
                        .addControlPoint(0.25f, 0.70f, 20L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.0f, 0.40f, 20L.coerceIn(minPointMs, maxPointMs))
                }

                EventKind.GATE_BOUNCE -> {
                    builder.setInitialSharpness(0.75f)
                        .addControlPoint(0.60f, 0.80f, 20L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.0f, 0.45f, 20L.coerceIn(minPointMs, maxPointMs))
                }

                EventKind.SWITCH -> {
                    builder.setInitialSharpness(0.85f)
                        .addControlPoint(0.65f, 0.90f, 20L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.0f, 0.50f, 20L.coerceIn(minPointMs, maxPointMs))
                }

                EventKind.PORTAL -> {
                    builder.setInitialSharpness(0.25f)
                        .addControlPoint(0.35f, 0.45f, 25L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.70f, 0.85f, 35L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.0f, 0.50f, 30L.coerceIn(minPointMs, maxPointMs))
                }

                EventKind.CHIME -> {
                    builder.setInitialSharpness(0.90f)
                        .addControlPoint(0.80f, 0.85f, 20L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.25f, 0.45f, 28L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.0f, 0.20f, 32L.coerceIn(minPointMs, maxPointMs))
                }

                EventKind.CLEAR -> {
                    builder.setInitialSharpness(0.30f)
                        .addControlPoint(0.55f, 0.50f, 40L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.85f, 0.75f, 60L.coerceIn(minPointMs, maxPointMs))
                        .addControlPoint(0.0f, 0.25f, 80L.coerceIn(minPointMs, maxPointMs))
                }
            }
            builder.build()
        } catch (_: IllegalArgumentException) {
            buildCompositionOrFallback(vib, kind)
        } catch (_: IllegalStateException) {
            buildCompositionOrFallback(vib, kind)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun buildCompositionOrFallback(vib: Vibrator, kind: EventKind): VibrationEffect {
        val supportsS = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        return when (kind) {
            EventKind.WALL -> {
                val primitive = if (supportsS) {
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                } else {
                    VibrationEffect.Composition.PRIMITIVE_TICK
                }
                composeOneIfSupported(vib, primitive, 0.45f) ?: buildOneShotEffect(kind)
            }

            EventKind.STONE -> {
                val primitive = if (supportsS) {
                    VibrationEffect.Composition.PRIMITIVE_THUD
                } else {
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                }
                composeOneIfSupported(vib, primitive, 0.70f) ?: buildOneShotEffect(kind)
            }

            EventKind.GATE_PASS ->
                composeOneIfSupported(vib, VibrationEffect.Composition.PRIMITIVE_TICK, 0.30f)
                    ?: buildOneShotEffect(kind)

            EventKind.GATE_BOUNCE ->
                composeOneIfSupported(vib, VibrationEffect.Composition.PRIMITIVE_CLICK, 0.65f)
                    ?: buildOneShotEffect(kind)

            EventKind.SWITCH ->
                composeOneIfSupported(vib, VibrationEffect.Composition.PRIMITIVE_CLICK, 0.75f)
                    ?: buildOneShotEffect(kind)

            EventKind.PORTAL ->
                composeOneIfSupported(vib, VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.65f)
                    ?: buildOneShotEffect(kind)

            EventKind.CHIME ->
                composeOneIfSupported(vib, VibrationEffect.Composition.PRIMITIVE_CLICK, 0.80f)
                    ?: buildOneShotEffect(kind)

            EventKind.CLEAR ->
                composeTwoIfSupported(
                    vib,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                    0.75f,
                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                    0.85f,
                ) ?: buildOneShotEffect(kind)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun composeOneIfSupported(
        vib: Vibrator,
        primitiveId: Int,
        scale: Float,
    ): VibrationEffect? {
        if (!isPrimitiveSupported(vib, primitiveId)) return null
        return VibrationEffect.startComposition()
            .addPrimitive(primitiveId, scale)
            .compose()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun composeTwoIfSupported(
        vib: Vibrator,
        firstId: Int,
        firstScale: Float,
        secondId: Int,
        secondScale: Float,
    ): VibrationEffect? {
        if (!isPrimitiveSupported(vib, firstId) || !isPrimitiveSupported(vib, secondId)) return null
        return VibrationEffect.startComposition()
            .addPrimitive(firstId, firstScale)
            .addPrimitive(secondId, secondScale)
            .compose()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun isPrimitiveSupported(vib: Vibrator, primitiveId: Int): Boolean = when (primitiveId) {
        VibrationEffect.Composition.PRIMITIVE_CLICK ->
            vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)

        VibrationEffect.Composition.PRIMITIVE_TICK ->
            vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)

        VibrationEffect.Composition.PRIMITIVE_QUICK_RISE ->
            vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE)

        VibrationEffect.Composition.PRIMITIVE_THUD ->
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD)

        VibrationEffect.Composition.PRIMITIVE_LOW_TICK ->
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)

        else -> false
    }

    private fun buildOneShotEffect(kind: EventKind): VibrationEffect = when (kind) {
        EventKind.WALL -> VibrationEffect.createOneShot(14L, 90)
        EventKind.STONE -> VibrationEffect.createOneShot(22L, 150)
        EventKind.GATE_PASS -> VibrationEffect.createOneShot(10L, 60)
        EventKind.GATE_BOUNCE -> VibrationEffect.createOneShot(16L, 130)
        EventKind.SWITCH -> VibrationEffect.createOneShot(18L, 150)
        EventKind.PORTAL -> VibrationEffect.createOneShot(32L, 165)
        EventKind.CHIME -> VibrationEffect.createOneShot(24L, 190)
        EventKind.CLEAR -> VibrationEffect.createOneShot(60L, 210)
    }

    private fun dispatch(vib: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && touchAttributes != null) {
            Api33Haptics.vibrate(vib, effect, touchAttributes)
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(effect)
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        val attributed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.createAttributionContext(ATTRIBUTION_TAG)
        } else {
            context
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = attributed.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            attributed.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object Api33Haptics {
        fun createTouchAttributes(): VibrationAttributes =
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)

        fun vibrate(vib: Vibrator, effect: VibrationEffect, attrs: Any) {
            vib.vibrate(effect, attrs as VibrationAttributes)
        }
    }

    companion object {
        private const val AIM_TICK_COOLDOWN_MS = 28L
        private const val ATTRIBUTION_TAG = "hibiki_gameplay"
    }
}

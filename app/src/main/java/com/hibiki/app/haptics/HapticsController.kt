package com.hibiki.app.haptics

import android.content.Context
import android.os.Build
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
 */
class AndroidHapticsController(context: Context) : HapticsController {

    private val vibrator: Vibrator? = resolveVibrator(context.applicationContext)

    @Volatile
    override var enabled: Boolean = true

    override fun onAimTick() {
        if (!enabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val effect = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK) ->
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.25f)
                    .compose()
            else ->
                VibrationEffect.createOneShot(8L, 45)
        }
        dispatch(vib, effect)
    }

    override fun onEvent(event: PhysicsEvent) {
        if (!enabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val effect = when {
            Build.VERSION.SDK_INT >= 36 && vib.areEnvelopeEffectsSupported() ->
                buildEnvelopeEffect(event)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                buildCompositionOrFallback(vib, event)
            else ->
                buildOneShotEffect(event)
        } ?: return

        dispatch(vib, effect)
    }

    @RequiresApi(36)
    private fun buildEnvelopeEffect(event: PhysicsEvent): VibrationEffect? {
        return when (event) {
            is PhysicsEvent.WallBounce ->
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.35f)
                    .addControlPoint(0.45f, 0.30f, 12L)
                    .addControlPoint(0.0f, 0.15f, 18L)
                    .build()

            is PhysicsEvent.StoneBounce ->
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.20f)
                    .addControlPoint(0.70f, 0.25f, 15L)
                    .addControlPoint(0.0f, 0.10f, 25L)
                    .build()

            is PhysicsEvent.GatePass ->
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.65f)
                    .addControlPoint(0.25f, 0.70f, 10L)
                    .addControlPoint(0.0f, 0.40f, 12L)
                    .build()

            is PhysicsEvent.GateBounce ->
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.75f)
                    .addControlPoint(0.60f, 0.80f, 12L)
                    .addControlPoint(0.0f, 0.45f, 16L)
                    .build()

            is PhysicsEvent.SwitchTriggered ->
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.85f)
                    .addControlPoint(0.65f, 0.90f, 14L)
                    .addControlPoint(0.0f, 0.50f, 18L)
                    .build()

            is PhysicsEvent.PortalWarp ->
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.25f)
                    .addControlPoint(0.35f, 0.45f, 25L)
                    .addControlPoint(0.70f, 0.85f, 35L)
                    .addControlPoint(0.0f, 0.50f, 30L)
                    .build()

            is PhysicsEvent.ChimeHit ->
                VibrationEffect.BasicEnvelopeBuilder()
                    .setInitialSharpness(0.90f)
                    .addControlPoint(0.80f, 0.85f, 14L)
                    .addControlPoint(0.25f, 0.45f, 28L)
                    .addControlPoint(0.0f, 0.20f, 32L)
                    .build()

            is PhysicsEvent.ShotEnded ->
                if (event.cleared) {
                    VibrationEffect.BasicEnvelopeBuilder()
                        .setInitialSharpness(0.30f)
                        .addControlPoint(0.55f, 0.50f, 40L)
                        .addControlPoint(0.85f, 0.75f, 60L)
                        .addControlPoint(0.0f, 0.25f, 80L)
                        .build()
                } else {
                    null
                }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun buildCompositionOrFallback(vib: Vibrator, event: PhysicsEvent): VibrationEffect? {
        val supportsS = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        return when (event) {
            is PhysicsEvent.WallBounce -> {
                val primitive = if (supportsS) {
                    VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                } else {
                    VibrationEffect.Composition.PRIMITIVE_TICK
                }
                composeIfSupported(vib, primitive to 0.45f) ?: buildOneShotEffect(event)
            }

            is PhysicsEvent.StoneBounce -> {
                val primitive = if (supportsS) {
                    VibrationEffect.Composition.PRIMITIVE_THUD
                } else {
                    VibrationEffect.Composition.PRIMITIVE_CLICK
                }
                composeIfSupported(vib, primitive to 0.70f) ?: buildOneShotEffect(event)
            }

            is PhysicsEvent.GatePass ->
                composeIfSupported(vib, VibrationEffect.Composition.PRIMITIVE_TICK to 0.30f)
                    ?: buildOneShotEffect(event)

            is PhysicsEvent.GateBounce ->
                composeIfSupported(vib, VibrationEffect.Composition.PRIMITIVE_CLICK to 0.65f)
                    ?: buildOneShotEffect(event)

            is PhysicsEvent.SwitchTriggered ->
                composeIfSupported(vib, VibrationEffect.Composition.PRIMITIVE_CLICK to 0.75f)
                    ?: buildOneShotEffect(event)

            is PhysicsEvent.PortalWarp ->
                composeIfSupported(
                    vib,
                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE to 0.65f,
                ) ?: buildOneShotEffect(event)

            is PhysicsEvent.ChimeHit ->
                composeIfSupported(
                    vib,
                    VibrationEffect.Composition.PRIMITIVE_CLICK to 0.80f,
                ) ?: buildOneShotEffect(event)

            is PhysicsEvent.ShotEnded ->
                if (event.cleared) {
                    composeIfSupported(
                        vib,
                        VibrationEffect.Composition.PRIMITIVE_QUICK_RISE to 0.75f,
                        VibrationEffect.Composition.PRIMITIVE_CLICK to 0.85f,
                    ) ?: buildOneShotEffect(event)
                } else {
                    null
                }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun composeIfSupported(
        vib: Vibrator,
        vararg primitives: Pair<Int, Float>,
    ): VibrationEffect? {
        val ids = IntArray(primitives.size) { primitives[it].first }
        if (!vib.areAllPrimitivesSupported(*ids)) return null
        val composition = VibrationEffect.startComposition()
        for ((primitiveId, scale) in primitives) {
            composition.addPrimitive(primitiveId, scale)
        }
        return composition.compose()
    }

    private fun buildOneShotEffect(event: PhysicsEvent): VibrationEffect? {
        return when (event) {
            is PhysicsEvent.WallBounce -> VibrationEffect.createOneShot(14L, 90)
            is PhysicsEvent.StoneBounce -> VibrationEffect.createOneShot(22L, 150)
            is PhysicsEvent.GatePass -> VibrationEffect.createOneShot(10L, 60)
            is PhysicsEvent.GateBounce -> VibrationEffect.createOneShot(16L, 130)
            is PhysicsEvent.SwitchTriggered -> VibrationEffect.createOneShot(18L, 150)
            is PhysicsEvent.PortalWarp -> VibrationEffect.createOneShot(32L, 165)
            is PhysicsEvent.ChimeHit -> VibrationEffect.createOneShot(24L, 190)
            is PhysicsEvent.ShotEnded ->
                if (event.cleared) VibrationEffect.createOneShot(60L, 210) else null
        }
    }

    private fun dispatch(vib: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH)
            vib.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(effect)
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}

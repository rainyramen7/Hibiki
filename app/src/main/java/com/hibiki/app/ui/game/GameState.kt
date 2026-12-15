package com.hibiki.app.ui.game

import com.hibiki.app.physics.AimPreview
import com.hibiki.app.physics.PhysicsEngine
import com.hibiki.app.physics.PhysicsEvent
import com.hibiki.app.physics.PuckState
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor

sealed interface PlayPhase {
    data object Idle : PlayPhase
    data class Aiming(
        val dragStartPx: Vec2,
        val dragCurrentPx: Vec2,
        val angleRad: Float?,
        val preview: AimPreview?,
        val lastTickBucket: Int?,
    ) : PlayPhase
    data class InFlight(val puck: PuckState, val trail: List<Vec2>) : PlayPhase
    data class Resetting(val fromPos: Vec2, val progress: Float) : PlayPhase
    data class Cleared(val elapsedSec: Float) : PlayPhase
}

enum class RippleKind {
    WALL,
    STONE,
    CHIME,
    PORTAL,
    CLEAR,
}

data class Ripple(
    val pos: Vec2,
    val ageSec: Float,
    val maxAgeSec: Float,
    val kind: RippleKind,
)

data class GameUiState(
    val room: Room,
    val phase: PlayPhase,
    val ghostPreview: AimPreview? = null,
    val ripples: List<Ripple> = emptyList(),
) {
    /**
     * True only during time-based animations (flight, reset, clear) or while ripples remain active
     * so static Idle and pointer-driven Aiming frames let LTPO displays drop refresh rate.
     */
    val isAnimationActive: Boolean
        get() = phase is PlayPhase.InFlight ||
            phase is PlayPhase.Resetting ||
            phase is PlayPhase.Cleared ||
            ripples.isNotEmpty()
}

data class ReduceResult(
    val state: GameUiState,
    val events: List<PhysicsEvent> = emptyList(),
    val aimTick: Boolean = false,
    val roomClearedId: Int? = null,
    val advanceToNextRoom: Boolean = false,
)

object GameReducer {

    private const val MAX_DT_SEC = 0.05f
    private const val RESET_DURATION_SEC = 0.20f
    private const val CLEAR_AUTO_ADVANCE_SEC = 0.95f
    private const val MAX_RIPPLES = 8
    private const val MAX_TRAIL_POINTS = 120
    private const val AIM_TICK_DEGREES = 1.5
    private const val AIM_CANCEL_RADIUS_DP = 18f
    private const val FINE_STEP_DP = 1.2f
    private const val COARSE_STEP_DP = 6.5f
    private const val FINE_DEG_PER_DP = 0.14f
    private const val COARSE_DEG_PER_DP = 0.78f
    private const val PULL_PRECISION_START_DP = 50f
    private const val PULL_PRECISION_FULL_DP = 160f
    private const val MIN_PULL_PRECISION_FACTOR = 0.60f

    fun loadRoom(room: Room): GameUiState = GameUiState(
        room = room,
        phase = PlayPhase.Idle,
        ghostPreview = null,
        ripples = emptyList(),
    )

    fun onDragStart(state: GameUiState, pointPx: Vec2): ReduceResult {
        if (!pointPx.x.isFinite() || !pointPx.y.isFinite()) {
            return ReduceResult(state)
        }
        return when (val phase = state.phase) {
            is PlayPhase.Idle -> ReduceResult(
                state = state.copy(
                    phase = PlayPhase.Aiming(
                        dragStartPx = pointPx,
                        dragCurrentPx = pointPx,
                        angleRad = null,
                        preview = null,
                        lastTickBucket = null,
                    ),
                ),
            )
            is PlayPhase.InFlight -> ReduceResult(
                state = state.copy(
                    phase = PlayPhase.Resetting(fromPos = phase.puck.pos, progress = 0f),
                ),
            )
            is PlayPhase.Cleared -> ReduceResult(
                state = state,
                advanceToNextRoom = true,
            )
            is PlayPhase.Aiming, is PlayPhase.Resetting -> ReduceResult(state)
        }
    }

    fun onDragMove(state: GameUiState, pointPx: Vec2, cancelRadiusPx: Float): ReduceResult {
        val phase = state.phase as? PlayPhase.Aiming ?: return ReduceResult(state)
        if (!pointPx.x.isFinite() || !pointPx.y.isFinite() || !cancelRadiusPx.isFinite()) {
            return ReduceResult(state)
        }

        val pull = phase.dragStartPx - pointPx
        val effectiveCancelRadius = cancelRadiusPx.coerceAtLeast(1e-3f)
        val pullLen = pull.length()
        if (pullLen < effectiveCancelRadius) {
            return ReduceResult(
                state = state.copy(
                    phase = phase.copy(
                        dragCurrentPx = pointPx,
                        angleRad = null,
                        preview = null,
                        lastTickBucket = null,
                    ),
                ),
                aimTick = false,
            )
        }

        val rawAngleRad = atan2(pull.y, pull.x)
        val prevAngleRad = phase.angleRad
        val angleRad = if (prevAngleRad == null) {
            rawAngleRad
        } else {
            val prevPull = phase.dragStartPx - phase.dragCurrentPx
            val prevLen = prevPull.length()
            if (prevLen < 1e-3f) {
                rawAngleRad
            } else {
                val rawDeltaRad = shortestAngleDelta(
                    from = atan2(prevPull.y, prevPull.x),
                    to = rawAngleRad,
                )
                val dpScale = (effectiveCancelRadius / AIM_CANCEL_RADIUS_DP).coerceAtLeast(1e-3f)
                val midRadiusPx = (prevLen + pullLen) * 0.5f
                val arcDispDp = (rawDeltaRad * midRadiusPx) / dpScale
                val stepDp = abs(arcDispDp)

                // Speed-adaptive vernier curve: silky fine control for slow micro-adjustments,
                // ramping smoothly up to brisk coarse sweeps when moving quickly.
                val speedT = smoothstep(FINE_STEP_DP, COARSE_STEP_DP, stepDp)
                val degPerDp = FINE_DEG_PER_DP + (COARSE_DEG_PER_DP - FINE_DEG_PER_DP) * speedT

                // Extra precision when pulling farther back from the anchor.
                val pullDp = pullLen / dpScale
                val pullT = smoothstep(PULL_PRECISION_START_DP, PULL_PRECISION_FULL_DP, pullDp)
                val pullFactor = 1f - (1f - MIN_PULL_PRECISION_FACTOR) * pullT

                val deltaRad = Math.toRadians((arcDispDp * degPerDp * pullFactor).toDouble()).toFloat()
                wrapAngleRad(prevAngleRad + deltaRad)
            }
        }

        val preview = PhysicsEngine.computeAimPreview(state.room, angleRad)
        val bucket = angleBucket(angleRad)
        val aimTick = bucket != phase.lastTickBucket

        return ReduceResult(
            state = state.copy(
                phase = phase.copy(
                    dragCurrentPx = pointPx,
                    angleRad = angleRad,
                    preview = preview,
                    lastTickBucket = bucket,
                ),
            ),
            aimTick = aimTick,
        )
    }

    fun onDragEnd(state: GameUiState): ReduceResult {
        val phase = state.phase as? PlayPhase.Aiming ?: return ReduceResult(state)
        val angleRad = phase.angleRad
        if (angleRad == null) {
            return ReduceResult(
                state = state.copy(phase = PlayPhase.Idle),
            )
        }

        val preview = phase.preview ?: PhysicsEngine.computeAimPreview(state.room, angleRad)
        val initialPuck = PhysicsEngine.initialState(state.room, angleRad)
        return ReduceResult(
            state = state.copy(
                phase = PlayPhase.InFlight(
                    puck = initialPuck,
                    trail = listOf(state.room.spawn),
                ),
                ghostPreview = preview,
            ),
        )
    }

    fun onFrame(state: GameUiState, dtSec: Float): ReduceResult {
        if (!dtSec.isFinite() || dtSec <= 0f) {
            return ReduceResult(state)
        }
        val dt = dtSec.coerceIn(0f, MAX_DT_SEC)
        val agedRipples = ageRipples(state.ripples, dt)

        return when (val phase = state.phase) {
            is PlayPhase.Idle, is PlayPhase.Aiming -> if (state.ripples.isEmpty() && agedRipples.isEmpty()) {
                ReduceResult(state)
            } else {
                ReduceResult(state = state.copy(ripples = agedRipples))
            }

            is PlayPhase.Resetting -> {
                val nextProgress = phase.progress + dt / RESET_DURATION_SEC
                val nextPhase = if (nextProgress >= 1f) {
                    PlayPhase.Idle
                } else {
                    phase.copy(progress = nextProgress)
                }
                ReduceResult(
                    state = state.copy(
                        phase = nextPhase,
                        ripples = agedRipples,
                    ),
                )
            }

            is PlayPhase.Cleared -> {
                val nextElapsed = phase.elapsedSec + dt
                ReduceResult(
                    state = state.copy(
                        phase = phase.copy(elapsedSec = nextElapsed),
                        ripples = agedRipples,
                    ),
                    advanceToNextRoom = nextElapsed >= CLEAR_AUTO_ADVANCE_SEC,
                )
            }

            is PlayPhase.InFlight -> stepInFlight(state, phase, dt, agedRipples)
        }
    }

    private fun ageRipples(ripples: List<Ripple>, dt: Float): List<Ripple> {
        if (ripples.isEmpty()) return emptyList()
        var aged: MutableList<Ripple>? = null
        for (ripple in ripples) {
            val nextAge = ripple.ageSec + dt
            if (nextAge < ripple.maxAgeSec) {
                if (aged == null) {
                    aged = ArrayList(ripples.size)
                }
                aged.add(ripple.copy(ageSec = nextAge))
            }
        }
        return aged ?: emptyList()
    }

    private fun stepInFlight(
        state: GameUiState,
        phase: PlayPhase.InFlight,
        dt: Float,
        agedRipples: List<Ripple>,
    ): ReduceResult {
        val output = PhysicsEngine.step(phase.puck, state.room, dt)
        val combinedRipples = mergeRipples(agedRipples, output.events, output.state.pos)

        return when {
            output.state.cleared -> ReduceResult(
                state = state.copy(
                    phase = PlayPhase.Cleared(elapsedSec = 0f),
                    ripples = combinedRipples,
                ),
                events = output.events,
                roomClearedId = state.room.id,
            )
            output.state.finished -> ReduceResult(
                state = state.copy(
                    phase = PlayPhase.Resetting(fromPos = output.state.pos, progress = 0f),
                    ripples = combinedRipples,
                ),
                events = output.events,
            )
            else -> {
                val nextTrail = appendTrail(phase.trail, output.pathPoints, output.state.pos)
                ReduceResult(
                    state = state.copy(
                        phase = PlayPhase.InFlight(puck = output.state, trail = nextTrail),
                        ripples = combinedRipples,
                    ),
                    events = output.events,
                )
            }
        }
    }

    private fun appendTrail(
        existing: List<Vec2>,
        pathPoints: List<Vec2>,
        currentPos: Vec2,
    ): List<Vec2> {
        var lastPt = existing.lastOrNull()
        var newCount = 0
        for (pt in pathPoints) {
            if (pt != lastPt) {
                newCount++
                lastPt = pt
            }
        }
        val addCurrent = currentPos != lastPt
        if (addCurrent) {
            newCount++
        }
        if (newCount == 0) return existing

        val total = existing.size + newCount
        val dropCount = (total - MAX_TRAIL_POINTS).coerceAtLeast(0)
        val out = ArrayList<Vec2>(total - dropCount)

        for (i in dropCount until existing.size) {
            out.add(existing[i])
        }

        var newSkip = (dropCount - existing.size).coerceAtLeast(0)
        var trackLast = existing.lastOrNull()
        for (pt in pathPoints) {
            if (pt != trackLast) {
                trackLast = pt
                if (newSkip > 0) {
                    newSkip--
                } else {
                    out.add(pt)
                }
            }
        }
        if (addCurrent && newSkip == 0) {
            out.add(currentPos)
        }
        return out
    }

    private fun mergeRipples(
        agedRipples: List<Ripple>,
        events: List<PhysicsEvent>,
        endPos: Vec2,
    ): List<Ripple> {
        if (events.isEmpty()) return agedRipples
        var added: MutableList<Ripple>? = null
        for (event in events) {
            added = appendEventRipples(added, event, endPos)
        }
        if (added == null) return agedRipples

        val total = agedRipples.size + added.size
        if (total <= MAX_RIPPLES) {
            if (agedRipples.isEmpty()) return added
            val out = ArrayList<Ripple>(total)
            out.addAll(agedRipples)
            out.addAll(added)
            return out
        }

        val skip = total - MAX_RIPPLES
        val out = ArrayList<Ripple>(MAX_RIPPLES)
        for (i in skip until agedRipples.size) {
            out.add(agedRipples[i])
        }
        val addedStart = (skip - agedRipples.size).coerceAtLeast(0)
        for (i in addedStart until added.size) {
            out.add(added[i])
        }
        return out
    }

    private fun appendEventRipples(
        dst: MutableList<Ripple>?,
        event: PhysicsEvent,
        endPos: Vec2,
    ): MutableList<Ripple>? {
        return when (event) {
            is PhysicsEvent.WallBounce ->
                (dst ?: ArrayList(2)).apply { add(Ripple(event.pos, 0f, 0.55f, RippleKind.WALL)) }
            is PhysicsEvent.GateBounce ->
                (dst ?: ArrayList(2)).apply { add(Ripple(event.pos, 0f, 0.55f, RippleKind.WALL)) }
            is PhysicsEvent.StoneBounce ->
                (dst ?: ArrayList(2)).apply { add(Ripple(event.pos, 0f, 0.60f, RippleKind.STONE)) }
            is PhysicsEvent.SwitchTriggered ->
                (dst ?: ArrayList(2)).apply { add(Ripple(event.pos, 0f, 0.60f, RippleKind.STONE)) }
            is PhysicsEvent.ChimeHit ->
                (dst ?: ArrayList(2)).apply {
                    add(Ripple(event.pos, 0f, if (event.isFinal) 0.90f else 0.75f, RippleKind.CHIME))
                }
            is PhysicsEvent.PortalWarp ->
                (dst ?: ArrayList(2)).apply {
                    add(Ripple(event.from, 0f, 0.65f, RippleKind.PORTAL))
                    add(Ripple(event.to, 0f, 0.65f, RippleKind.PORTAL))
                }
            is PhysicsEvent.ShotEnded ->
                if (event.cleared) {
                    (dst ?: ArrayList(2)).apply { add(Ripple(endPos, 0f, 0.95f, RippleKind.CLEAR)) }
                } else {
                    dst
                }
            is PhysicsEvent.GatePass -> dst
        }
    }

    private fun angleBucket(angleRad: Float): Int {
        val deg = ((Math.toDegrees(angleRad.toDouble()) % 360.0) + 360.0) % 360.0
        return floor(deg / AIM_TICK_DEGREES).toInt()
    }

    private fun shortestAngleDelta(from: Float, to: Float): Float {
        var delta = (to - from).toDouble()
        while (delta > PI) delta -= 2.0 * PI
        while (delta < -PI) delta += 2.0 * PI
        return delta.toFloat()
    }

    private fun wrapAngleRad(rad: Float): Float {
        var wrapped = rad.toDouble()
        while (wrapped > PI) wrapped -= 2.0 * PI
        while (wrapped <= -PI) wrapped += 2.0 * PI
        return wrapped.toFloat()
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

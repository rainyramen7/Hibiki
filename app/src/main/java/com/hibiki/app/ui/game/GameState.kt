package com.hibiki.app.ui.game

import com.hibiki.app.physics.AimPreview
import com.hibiki.app.physics.PhysicsEngine
import com.hibiki.app.physics.PhysicsEvent
import com.hibiki.app.physics.PuckState
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.Vec2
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
     * False only when idle with no active ripples so LTPO displays can drop refresh rate.
     */
    val isAnimationActive: Boolean
        get() = phase !is PlayPhase.Idle || ripples.isNotEmpty()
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
    private const val AIM_TICK_DEGREES = 3.0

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
        if (pull.length() < effectiveCancelRadius) {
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

        val angleRad = atan2(pull.y, pull.x)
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
        val agedRipples = state.ripples.mapNotNull { ripple ->
            val nextAge = ripple.ageSec + dt
            if (nextAge >= ripple.maxAgeSec) null else ripple.copy(ageSec = nextAge)
        }

        return when (val phase = state.phase) {
            is PlayPhase.Idle, is PlayPhase.Aiming -> ReduceResult(
                state = state.copy(ripples = agedRipples),
            )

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

    private fun stepInFlight(
        state: GameUiState,
        phase: PlayPhase.InFlight,
        dt: Float,
        agedRipples: List<Ripple>,
    ): ReduceResult {
        val output = PhysicsEngine.step(phase.puck, state.room, dt)
        val nextTrail = appendTrail(phase.trail, output.pathPoints, output.state.pos)
        val newRipples = output.events.flatMap { event -> eventToRipples(event, output.state.pos) }
        val combinedRipples = (agedRipples + newRipples).takeLast(MAX_RIPPLES)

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
            else -> ReduceResult(
                state = state.copy(
                    phase = PlayPhase.InFlight(puck = output.state, trail = nextTrail),
                    ripples = combinedRipples,
                ),
                events = output.events,
            )
        }
    }

    private fun appendTrail(
        existing: List<Vec2>,
        pathPoints: List<Vec2>,
        currentPos: Vec2,
    ): List<Vec2> {
        val combined = existing.toMutableList()
        for (pt in pathPoints) {
            if (combined.lastOrNull() != pt) {
                combined.add(pt)
            }
        }
        if (combined.lastOrNull() != currentPos) {
            combined.add(currentPos)
        }
        return if (combined.size > MAX_TRAIL_POINTS) {
            combined.takeLast(MAX_TRAIL_POINTS)
        } else {
            combined
        }
    }

    private fun eventToRipples(event: PhysicsEvent, endPos: Vec2): List<Ripple> = when (event) {
        is PhysicsEvent.WallBounce -> listOf(Ripple(event.pos, 0f, 0.55f, RippleKind.WALL))
        is PhysicsEvent.GateBounce -> listOf(Ripple(event.pos, 0f, 0.55f, RippleKind.WALL))
        is PhysicsEvent.StoneBounce -> listOf(Ripple(event.pos, 0f, 0.60f, RippleKind.STONE))
        is PhysicsEvent.SwitchTriggered -> listOf(Ripple(event.pos, 0f, 0.60f, RippleKind.STONE))
        is PhysicsEvent.ChimeHit -> listOf(
            Ripple(event.pos, 0f, if (event.isFinal) 0.90f else 0.75f, RippleKind.CHIME),
        )
        is PhysicsEvent.PortalWarp -> listOf(
            Ripple(event.from, 0f, 0.65f, RippleKind.PORTAL),
            Ripple(event.to, 0f, 0.65f, RippleKind.PORTAL),
        )
        is PhysicsEvent.ShotEnded -> if (event.cleared) {
            listOf(Ripple(endPos, 0f, 0.95f, RippleKind.CLEAR))
        } else {
            emptyList()
        }
        is PhysicsEvent.GatePass -> emptyList()
    }

    private fun angleBucket(angleRad: Float): Int {
        val deg = ((Math.toDegrees(angleRad.toDouble()) % 360.0) + 360.0) % 360.0
        return floor(deg / AIM_TICK_DEGREES).toInt()
    }
}

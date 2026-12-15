package com.hibiki.app.physics

import kotlin.math.sqrt

object PhysicsConstants {
    const val WORLD_WIDTH = 1000f
    const val WORLD_HEIGHT = 1500f
    const val PUCK_RADIUS = 18f
    const val CHIME_RADIUS = 34f
    const val SWITCH_RADIUS = 30f
    const val PORTAL_RADIUS = 32f
    const val LAUNCH_SPEED = 1350f
    const val MAX_BOUNCES = 14
    const val MAX_FLIGHT_SECONDS = 4.5f
    const val AIM_STUB_LENGTH = 280f
}

data class WallSegment(val a: Vec2, val b: Vec2)

data class StoneBumper(val center: Vec2, val radius: Float)

/**
 * One-way bamboo gate: puck passes cleanly when `vel.dot(passNormal) > 0f`, and reflects otherwise.
 */
data class OneWayGate(val a: Vec2, val b: Vec2, val passNormal: Vec2) {
    val length: Float
    val tangent: Vec2
    val unitPassNormal: Vec2
    val passPlaneNormal: Vec2

    init {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq >= 1e-8f) {
            val len = sqrt(lenSq)
            length = len
            tangent = Vec2(dx / len, dy / len)
        } else {
            length = 0f
            tangent = Vec2.ZERO
        }
        unitPassNormal = passNormal.normalized()
        val nRaw = Vec2(-tangent.y, tangent.x)
        passPlaneNormal = if (nRaw.dot(unitPassNormal) >= 0f) nRaw else -nRaw
    }
}

data class ToggleWall(val id: String, val a: Vec2, val b: Vec2, val initiallySolid: Boolean)

data class SwitchTrigger(val id: String, val center: Vec2, val targetWallIds: List<String>)

data class PortalPair(val id: String, val a: Vec2, val b: Vec2)

data class ChimeTarget(val id: String, val center: Vec2)

data class Room(
    val id: Int,
    val chapterIndex: Int,
    val numberInChapter: Int,
    val spawn: Vec2,
    val chimes: List<ChimeTarget>,
    val walls: List<WallSegment> = emptyList(),
    val stones: List<StoneBumper> = emptyList(),
    val gates: List<OneWayGate> = emptyList(),
    val toggleWalls: List<ToggleWall> = emptyList(),
    val switches: List<SwitchTrigger> = emptyList(),
    val portals: List<PortalPair> = emptyList(),
) {
    val initiallySolidToggleWallIds: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (toggleWalls.isEmpty()) {
            emptySet()
        } else {
            val ids = HashSet<String>(toggleWalls.size)
            for (wall in toggleWalls) {
                if (wall.initiallySolid) {
                    ids.add(wall.id)
                }
            }
            if (ids.isEmpty()) emptySet() else ids
        }
    }

    val uniqueChimeCount: Int by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (chimes.size <= 1) {
            chimes.size
        } else {
            val ids = HashSet<String>(chimes.size)
            for (chime in chimes) {
                ids.add(chime.id)
            }
            ids.size
        }
    }
}

data class PuckState(
    val pos: Vec2,
    val vel: Vec2,
    val bounces: Int,
    val elapsed: Float,
    val hitChimeIds: Set<String>,
    val toggledSwitchIds: Set<String>,
    val solidToggleWallIds: Set<String>,
    val portalCooldownId: String?,
    val finished: Boolean,
    val cleared: Boolean,
)

sealed interface PhysicsEvent {
    data class WallBounce(val pos: Vec2, val xNorm: Float) : PhysicsEvent
    data class StoneBounce(val pos: Vec2, val xNorm: Float) : PhysicsEvent
    data class GatePass(val pos: Vec2, val xNorm: Float) : PhysicsEvent
    data class GateBounce(val pos: Vec2, val xNorm: Float) : PhysicsEvent
    data class SwitchTriggered(val id: String, val pos: Vec2, val xNorm: Float) : PhysicsEvent
    data class PortalWarp(val pairId: String, val from: Vec2, val to: Vec2, val xNorm: Float) : PhysicsEvent
    data class ChimeHit(
        val id: String,
        val pos: Vec2,
        val hitIndex: Int,
        val isFinal: Boolean,
        val xNorm: Float,
    ) : PhysicsEvent
    data class ShotEnded(val cleared: Boolean) : PhysicsEvent
}

data class StepOutput(
    val state: PuckState,
    val events: List<PhysicsEvent>,
    val pathPoints: List<Vec2>,
)

data class AimPreview(
    val launchStart: Vec2,
    val firstImpact: Vec2,
    val postBounceEnd: Vec2?,
)

data class SimulationResult(
    val cleared: Boolean,
    val bounces: Int,
    val hitChimeIds: Set<String>,
    val events: List<PhysicsEvent>,
    val finalPos: Vec2,
)

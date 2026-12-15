package com.hibiki.app.physics

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Deterministic continuous swept-circle 2D physics solver shared between live playback,
 * aim preview rendering, and automated JVM level verification tests.
 */
object PhysicsEngine {

    private const val EPSILON = 0.25f
    private const val MAX_FRAME_SUBSTEPS = 16
    private const val MAX_PREVIEW_SUBSTEPS = 64
    private const val PORTAL_EXIT_CLEARANCE =
        PhysicsConstants.PORTAL_RADIUS + PhysicsConstants.PUCK_RADIUS + 8f

    private val boundaryWalls: List<WallSegment> = listOf(
        WallSegment(Vec2(0f, 0f), Vec2(PhysicsConstants.WORLD_WIDTH, 0f)),
        WallSegment(Vec2(PhysicsConstants.WORLD_WIDTH, 0f), Vec2(PhysicsConstants.WORLD_WIDTH, PhysicsConstants.WORLD_HEIGHT)),
        WallSegment(Vec2(PhysicsConstants.WORLD_WIDTH, PhysicsConstants.WORLD_HEIGHT), Vec2(0f, PhysicsConstants.WORLD_HEIGHT)),
        WallSegment(Vec2(0f, PhysicsConstants.WORLD_HEIGHT), Vec2(0f, 0f)),
    )

    private enum class SolidKind { WALL, STONE, GATE }

    private data class SolidHit(
        val t: Float,
        val normal: Vec2,
        val penetration: Float,
        val kind: SolidKind,
    )

    private data class SegmentHit(
        val t: Float,
        val normal: Vec2,
        val penetration: Float,
    )

    private data class SwitchHit(val t: Float, val trigger: SwitchTrigger)

    private data class PortalHit(val t: Float, val pair: PortalPair, val exitPos: Vec2)

    private data class TimedEvent(val t: Float, val event: PhysicsEvent)

    fun initialState(room: Room, angleRad: Float): PuckState = PuckState(
        pos = room.spawn,
        vel = Vec2.fromAngle(angleRad) * PhysicsConstants.LAUNCH_SPEED,
        bounces = 0,
        elapsed = 0f,
        hitChimeIds = emptySet(),
        toggledSwitchIds = emptySet(),
        solidToggleWallIds = room.initiallySolidToggleWallIds,
        portalCooldownId = null,
        finished = false,
        cleared = false,
    )

    fun step(state: PuckState, room: Room, dt: Float): StepOutput {
        if (state.finished || dt <= 0f) {
            return StepOutput(state, emptyList(), emptyList())
        }

        val maxAdvance = (PhysicsConstants.MAX_FLIGHT_SECONDS - state.elapsed).coerceAtLeast(0f)
        if (maxAdvance <= 1e-7f) {
            val endedState = state.copy(finished = true, cleared = false)
            return StepOutput(endedState, listOf(PhysicsEvent.ShotEnded(cleared = false)), emptyList())
        }

        val outcome = advance(
            initial = state,
            room = room,
            dt = min(dt, maxAdvance),
            maxSubsteps = MAX_FRAME_SUBSTEPS,
            stopAtFirstBounceOrPortal = false,
        )
        return StepOutput(outcome.state, outcome.events, outcome.pathPoints)
    }

    fun computeAimPreview(room: Room, angleRad: Float): AimPreview {
        val start = initialState(room, angleRad)
        val outcome = advance(
            initial = start,
            room = room,
            dt = PhysicsConstants.MAX_FLIGHT_SECONDS,
            maxSubsteps = MAX_PREVIEW_SUBSTEPS,
            stopAtFirstBounceOrPortal = true,
        )

        val bounce = outcome.firstBounce
        if (bounce != null) {
            val postBounceDir = outcome.state.vel.normalized()
            val stubStart = outcome.state.pos
            val stubDt = PhysicsConstants.AIM_STUB_LENGTH / PhysicsConstants.LAUNCH_SPEED
            val stubHit = findEarliestSolidBounce(
                pos = stubStart,
                vel = postBounceDir * PhysicsConstants.LAUNCH_SPEED,
                maxDt = stubDt,
                room = room,
                solidToggleWallIds = outcome.state.solidToggleWallIds,
            )
            val postBounceEnd = if (stubHit != null) {
                stubStart + postBounceDir * (stubHit.t * PhysicsConstants.LAUNCH_SPEED)
            } else {
                bounce.pos + postBounceDir * PhysicsConstants.AIM_STUB_LENGTH
            }
            return AimPreview(
                launchStart = room.spawn,
                firstImpact = bounce.pos,
                postBounceEnd = postBounceEnd,
            )
        }

        val portalFrom = outcome.firstPortalFrom
        if (portalFrom != null) {
            return AimPreview(
                launchStart = room.spawn,
                firstImpact = portalFrom,
                postBounceEnd = null,
            )
        }

        return AimPreview(
            launchStart = room.spawn,
            firstImpact = outcome.state.pos,
            postBounceEnd = null,
        )
    }

    fun simulateShot(room: Room, angleRad: Float, dt: Float = 1f / 120f): SimulationResult {
        require(dt > 0f) { "Simulation dt must be positive, got $dt" }
        var state = initialState(room, angleRad)
        val allEvents = mutableListOf<PhysicsEvent>()
        while (!state.finished) {
            val out = step(state, room, dt)
            allEvents.addAll(out.events)
            if (out.state == state) break
            state = out.state
        }
        return SimulationResult(
            cleared = state.cleared,
            bounces = state.bounces,
            hitChimeIds = state.hitChimeIds,
            events = allEvents,
            finalPos = state.pos,
        )
    }

    private data class AdvanceResult(
        val state: PuckState,
        val events: List<PhysicsEvent>,
        val pathPoints: List<Vec2>,
        val firstBounce: SolidHitWithPos? = null,
        val firstPortalFrom: Vec2? = null,
    )

    private data class SolidHitWithPos(val pos: Vec2, val hit: SolidHit)

    private fun advance(
        initial: PuckState,
        room: Room,
        dt: Float,
        maxSubsteps: Int,
        stopAtFirstBounceOrPortal: Boolean,
    ): AdvanceResult {
        var pos = initial.pos
        var vel = initial.vel
        var bounces = initial.bounces
        var elapsed = initial.elapsed
        var hitChimeIds: Set<String> = initial.hitChimeIds
        var hitChimeIdsMutable: MutableSet<String>? = null
        var toggledSwitchIds: Set<String> = initial.toggledSwitchIds
        var toggledSwitchIdsMutable: MutableSet<String>? = null
        var solidToggleWallIds: Set<String> = initial.solidToggleWallIds
        var solidToggleWallIdsMutable: MutableSet<String>? = null
        var portalCooldownId = initial.portalCooldownId
        var finished = initial.finished
        var cleared = initial.cleared

        val totalChimeCount = if (stopAtFirstBounceOrPortal) 0 else room.uniqueChimeCount
        var events: MutableList<PhysicsEvent>? = null
        var pathPoints: MutableList<Vec2>? = null

        var remainingDt = dt
        var substeps = 0

        fun addEvent(event: PhysicsEvent) {
            var list = events
            if (list == null) {
                list = ArrayList(2)
                events = list
            }
            list.add(event)
        }

        fun addPathPoint(point: Vec2) {
            var list = pathPoints
            if (list == null) {
                list = ArrayList(2)
                pathPoints = list
            }
            if (list.isEmpty() || list[list.size - 1] != point) {
                list.add(point)
            }
        }

        while (!finished && remainingDt > 1e-7f && substeps < maxSubsteps) {
            substeps++
            portalCooldownId = refreshPortalCooldown(pos, room, portalCooldownId)

            val bestBounce = findEarliestSolidBounce(pos, vel, remainingDt, room, solidToggleWallIds)
            val bestSwitch = findEarliestSwitch(pos, vel, remainingDt, room, toggledSwitchIds)
            val bestPortal = findEarliestPortal(pos, vel, remainingDt, room, portalCooldownId)

            val tBounce = bestBounce?.t ?: Float.POSITIVE_INFINITY
            val tSwitch = bestSwitch?.t ?: Float.POSITIVE_INFINITY
            val tPortal = bestPortal?.t ?: Float.POSITIVE_INFINITY

            val tNext = min(remainingDt, min(tBounce, min(tSwitch, tPortal)))

            // Sweep continuous chimes and gate passes over [0, tNext].
            var continuousEvents: MutableList<TimedEvent>? = null
            var clearTime = Float.POSITIVE_INFINITY
            var clearPos = pos

            if (!stopAtFirstBounceOrPortal && room.chimes.isNotEmpty()) {
                val chimeHits = collectChimeHits(pos, vel, tNext, room, hitChimeIds)
                for ((tHit, chime) in chimeHits) {
                    val mutableChimes = hitChimeIdsMutable ?: hitChimeIds.toMutableSet().also {
                        hitChimeIdsMutable = it
                        hitChimeIds = it
                    }
                    mutableChimes.add(chime.id)
                    val hitIndex = mutableChimes.size - 1
                    val isFinal = totalChimeCount > 0 && mutableChimes.size >= totalChimeCount
                    if (continuousEvents == null) continuousEvents = ArrayList(2)
                    continuousEvents.add(
                        TimedEvent(
                            tHit,
                            PhysicsEvent.ChimeHit(
                                id = chime.id,
                                pos = chime.center,
                                hitIndex = hitIndex,
                                isFinal = isFinal,
                                xNorm = xNorm(chime.center.x),
                            ),
                        ),
                    )
                    if (isFinal) {
                        clearTime = tHit
                        clearPos = pos + vel * tHit
                        break
                    }
                }
            }

            if (room.gates.isNotEmpty()) {
                val gateCheckLimit = if (clearTime.isFinite()) clearTime else tNext
                for (gate in room.gates) {
                    val tPass = findGatePassTime(pos, vel, gateCheckLimit, gate)
                    if (tPass != null) {
                        val passPos = pos + vel * tPass
                        if (continuousEvents == null) continuousEvents = ArrayList(2)
                        continuousEvents.add(
                            TimedEvent(
                                tPass,
                                PhysicsEvent.GatePass(pos = passPos, xNorm = xNorm(passPos.x)),
                            ),
                        )
                    }
                }
            }

            if (continuousEvents != null) {
                if (continuousEvents.size > 1) {
                    continuousEvents.sortBy { it.t }
                }
                for (item in continuousEvents) {
                    addEvent(item.event)
                }
            }

            if (clearTime.isFinite()) {
                pos = clearPos
                elapsed += clearTime
                addPathPoint(pos)
                finished = true
                cleared = true
                addEvent(PhysicsEvent.ShotEnded(cleared = true))
                break
            }

            // Advance to tNext.
            if (tNext > 0f) {
                pos += vel * tNext
                elapsed += tNext
                remainingDt -= tNext
                portalCooldownId = refreshPortalCooldown(pos, room, portalCooldownId)
            }

            val switchWins = bestSwitch != null && tSwitch <= tBounce && tSwitch <= tPortal
            val portalWins = !switchWins && bestPortal != null && tPortal <= tBounce
            val bounceWins = !switchWins && !portalWins && bestBounce != null

            when {
                switchWins -> {
                    val sw = bestSwitch!!.trigger
                    addPathPoint(pos)
                    val mutableSwitches = toggledSwitchIdsMutable ?: toggledSwitchIds.toMutableSet().also {
                        toggledSwitchIdsMutable = it
                        toggledSwitchIds = it
                    }
                    mutableSwitches.add(sw.id)

                    var newlySolidIds: MutableSet<String>? = null
                    if (sw.targetWallIds.isNotEmpty()) {
                        val mutableWalls = solidToggleWallIdsMutable ?: solidToggleWallIds.toMutableSet().also {
                            solidToggleWallIdsMutable = it
                            solidToggleWallIds = it
                        }
                        for (wallId in sw.targetWallIds) {
                            if (mutableWalls.contains(wallId)) {
                                mutableWalls.remove(wallId)
                            } else {
                                mutableWalls.add(wallId)
                                if (newlySolidIds == null) newlySolidIds = HashSet(sw.targetWallIds.size)
                                newlySolidIds.add(wallId)
                            }
                        }
                    }
                    addEvent(
                        PhysicsEvent.SwitchTriggered(
                            id = sw.id,
                            pos = sw.center,
                            xNorm = xNorm(sw.center.x),
                        ),
                    )
                    if (newlySolidIds != null) {
                        pos = depenetrateToggleWalls(pos, vel, room, newlySolidIds)
                        addPathPoint(pos)
                    }
                }

                portalWins -> {
                    val portal = bestPortal!!
                    val fromPos = pos
                    val toPos = portal.exitPos
                    addPathPoint(fromPos)
                    addPathPoint(toPos)
                    pos = toPos
                    portalCooldownId = portal.pair.id
                    addEvent(
                        PhysicsEvent.PortalWarp(
                            pairId = portal.pair.id,
                            from = fromPos,
                            to = toPos,
                            xNorm = xNorm(toPos.x),
                        ),
                    )
                    if (stopAtFirstBounceOrPortal) {
                        val previewState = PuckState(
                            pos = pos,
                            vel = vel,
                            bounces = bounces,
                            elapsed = elapsed,
                            hitChimeIds = hitChimeIds,
                            toggledSwitchIds = toggledSwitchIds,
                            solidToggleWallIds = solidToggleWallIds,
                            portalCooldownId = portalCooldownId,
                            finished = finished,
                            cleared = cleared,
                        )
                        return AdvanceResult(
                            state = previewState,
                            events = events ?: emptyList(),
                            pathPoints = pathPoints ?: emptyList(),
                            firstPortalFrom = fromPos,
                        )
                    }
                }

                bounceWins -> {
                    val hit = bestBounce!!
                    val impactPos = pos
                    addPathPoint(impactPos)
                    val xN = xNorm(impactPos.x)
                    val bounceEvent = when (hit.kind) {
                        SolidKind.WALL -> PhysicsEvent.WallBounce(impactPos, xN)
                        SolidKind.STONE -> PhysicsEvent.StoneBounce(impactPos, xN)
                        SolidKind.GATE -> PhysicsEvent.GateBounce(impactPos, xN)
                    }
                    addEvent(bounceEvent)

                    vel = vel.reflect(hit.normal).normalized() * PhysicsConstants.LAUNCH_SPEED
                    val pushDist = hit.penetration + EPSILON
                    pos = impactPos + hit.normal * pushDist
                    bounces++

                    if (stopAtFirstBounceOrPortal) {
                        val previewState = PuckState(
                            pos = pos,
                            vel = vel,
                            bounces = bounces,
                            elapsed = elapsed,
                            hitChimeIds = hitChimeIds,
                            toggledSwitchIds = toggledSwitchIds,
                            solidToggleWallIds = solidToggleWallIds,
                            portalCooldownId = portalCooldownId,
                            finished = finished,
                            cleared = cleared,
                        )
                        return AdvanceResult(
                            state = previewState,
                            events = events ?: emptyList(),
                            pathPoints = pathPoints ?: emptyList(),
                            firstBounce = SolidHitWithPos(impactPos, hit),
                        )
                    }

                    if (bounces >= PhysicsConstants.MAX_BOUNCES) {
                        finished = true
                        cleared = false
                        addPathPoint(pos)
                        addEvent(PhysicsEvent.ShotEnded(cleared = false))
                        break
                    }
                }

                else -> {
                    addPathPoint(pos)
                    break
                }
            }
        }

        if (!finished && elapsed >= PhysicsConstants.MAX_FLIGHT_SECONDS - 1e-6f) {
            finished = true
            cleared = false
            addEvent(PhysicsEvent.ShotEnded(cleared = false))
        }

        val finalState = PuckState(
            pos = pos,
            vel = vel,
            bounces = bounces,
            elapsed = elapsed,
            hitChimeIds = hitChimeIds,
            toggledSwitchIds = toggledSwitchIds,
            solidToggleWallIds = solidToggleWallIds,
            portalCooldownId = portalCooldownId,
            finished = finished,
            cleared = cleared,
        )
        return AdvanceResult(finalState, events ?: emptyList(), pathPoints ?: emptyList())
    }

    private fun refreshPortalCooldown(pos: Vec2, room: Room, cooldownId: String?): String? {
        if (cooldownId == null) return null
        val pair = room.portals.firstOrNull { it.id == cooldownId } ?: return null
        val distA = pos.distanceTo(pair.a)
        val distB = pos.distanceTo(pair.b)
        return if (min(distA, distB) > PORTAL_EXIT_CLEARANCE) null else cooldownId
    }

    private fun depenetrateToggleWalls(
        initialPos: Vec2,
        vel: Vec2,
        room: Room,
        newlySolidIds: Set<String>,
    ): Vec2 {
        var pos = initialPos
        for (tw in room.toggleWalls) {
            if (tw.id !in newlySolidIds) continue
            val seg = tw.b - tw.a
            val lenSq = seg.lengthSquared()
            if (lenSq < 1e-8f) {
                val delta = pos - tw.a
                val dist = delta.length()
                if (dist < PhysicsConstants.PUCK_RADIUS) {
                    val dir = if (dist > 1e-4f) delta / dist else (-vel).normalized()
                    pos = tw.a + dir * (PhysicsConstants.PUCK_RADIUS + EPSILON)
                }
                continue
            }
            val len = sqrt(lenSq)
            val tangent = seg / len
            val u = ((pos - tw.a).dot(tangent)).coerceIn(0f, len)
            val closest = tw.a + tangent * u
            val delta = pos - closest
            val dist = delta.length()
            if (dist < PhysicsConstants.PUCK_RADIUS) {
                val nRaw = Vec2(-tangent.y, tangent.x)
                val pushDir = if (dist > 1e-4f) {
                    delta / dist
                } else {
                    if (vel.dot(nRaw) <= 0f) nRaw else -nRaw
                }
                pos = closest + pushDir * (PhysicsConstants.PUCK_RADIUS + EPSILON)
            }
        }
        return pos
    }

    private fun findEarliestSolidBounce(
        pos: Vec2,
        vel: Vec2,
        maxDt: Float,
        room: Room,
        solidToggleWallIds: Set<String>,
    ): SolidHit? {
        var best: SolidHit? = null

        fun consider(candidate: SegmentHit?, kind: SolidKind) {
            if (candidate == null) return
            val current = best
            if (current != null) {
                val diff = candidate.t - current.t
                if (diff > 1e-5f) return
                // Tie-break at simultaneous impacts: prefer more head-on surface normal.
                if (diff >= -1e-5f && vel.dot(candidate.normal) >= vel.dot(current.normal)) return
            }
            best = SolidHit(candidate.t, candidate.normal, candidate.penetration, kind)
        }

        for (wall in boundaryWalls) {
            consider(sweepCircleVsSegment(pos, vel, maxDt, wall.a, wall.b, PhysicsConstants.PUCK_RADIUS), SolidKind.WALL)
        }
        for (wall in room.walls) {
            consider(sweepCircleVsSegment(pos, vel, maxDt, wall.a, wall.b, PhysicsConstants.PUCK_RADIUS), SolidKind.WALL)
        }
        for (tw in room.toggleWalls) {
            if (tw.id in solidToggleWallIds) {
                consider(sweepCircleVsSegment(pos, vel, maxDt, tw.a, tw.b, PhysicsConstants.PUCK_RADIUS), SolidKind.WALL)
            }
        }
        for (gate in room.gates) {
            if (vel.dot(gate.passNormal) <= 0f) {
                consider(sweepCircleVsSegment(pos, vel, maxDt, gate.a, gate.b, PhysicsConstants.PUCK_RADIUS), SolidKind.GATE)
            }
        }
        for (stone in room.stones) {
            val hit = sweepCircleVsCircle(
                pos = pos,
                vel = vel,
                maxDt = maxDt,
                center = stone.center,
                radius = PhysicsConstants.PUCK_RADIUS + stone.radius,
            )
            consider(hit, SolidKind.STONE)
        }

        return best
    }

    private fun findEarliestSwitch(
        pos: Vec2,
        vel: Vec2,
        maxDt: Float,
        room: Room,
        toggledSwitchIds: Set<String>,
    ): SwitchHit? {
        var best: SwitchHit? = null
        val triggerRadius = PhysicsConstants.PUCK_RADIUS + PhysicsConstants.SWITCH_RADIUS
        for (sw in room.switches) {
            if (sw.id in toggledSwitchIds) continue
            val t = sweepTriggerEntryTime(pos, vel, maxDt, sw.center, triggerRadius) ?: continue
            if (best == null || t < best.t) {
                best = SwitchHit(t, sw)
            }
        }
        return best
    }

    private fun findEarliestPortal(
        pos: Vec2,
        vel: Vec2,
        maxDt: Float,
        room: Room,
        portalCooldownId: String?,
    ): PortalHit? {
        var best: PortalHit? = null
        val triggerRadius = PhysicsConstants.PUCK_RADIUS + PhysicsConstants.PORTAL_RADIUS
        for (pair in room.portals) {
            if (pair.id == portalCooldownId) continue
            val tA = sweepTriggerEntryTime(pos, vel, maxDt, pair.a, triggerRadius)
            if (tA != null && (best == null || tA < best.t)) {
                best = PortalHit(tA, pair, pair.b)
            }
            val tB = sweepTriggerEntryTime(pos, vel, maxDt, pair.b, triggerRadius)
            if (tB != null && (best == null || tB < best.t)) {
                best = PortalHit(tB, pair, pair.a)
            }
        }
        return best
    }

    private fun collectChimeHits(
        pos: Vec2,
        vel: Vec2,
        maxDt: Float,
        room: Room,
        hitChimeIds: Set<String>,
    ): List<Pair<Float, ChimeTarget>> {
        val triggerRadius = PhysicsConstants.PUCK_RADIUS + PhysicsConstants.CHIME_RADIUS
        var hits: MutableList<Pair<Float, ChimeTarget>>? = null
        for (chime in room.chimes) {
            if (chime.id in hitChimeIds) continue
            val t = sweepTriggerEntryTime(pos, vel, maxDt, chime.center, triggerRadius) ?: continue
            if (hits == null) hits = ArrayList(2)
            hits.add(t to chime)
        }
        if (hits == null) return emptyList()
        if (hits.size > 1) {
            hits.sortBy { it.first }
        }
        return hits
    }

    private fun findGatePassTime(
        pos: Vec2,
        vel: Vec2,
        maxDt: Float,
        gate: OneWayGate,
    ): Float? {
        if (vel.dot(gate.passNormal) <= 0f) return null
        val len = gate.length
        if (len <= 0f) return null
        val nPlane = gate.passPlaneNormal

        val vn = vel.dot(nPlane)
        if (vn <= 1e-6f) return null
        val d0 = (pos.x - gate.a.x) * nPlane.x + (pos.y - gate.a.y) * nPlane.y
        val d1 = d0 + vn * maxDt
        if (d0 <= 0f && d1 > 0f) {
            val tCross = (-d0 / vn).coerceIn(0f, maxDt)
            val crossX = pos.x + vel.x * tCross
            val crossY = pos.y + vel.y * tCross
            val u = (crossX - gate.a.x) * gate.tangent.x + (crossY - gate.a.y) * gate.tangent.y
            if (u in 0f..len) {
                return tCross
            }
        }
        return null
    }

    private fun sweepCircleVsSegment(
        pos: Vec2,
        vel: Vec2,
        maxDt: Float,
        a: Vec2,
        b: Vec2,
        radius: Float,
    ): SegmentHit? {
        val px = pos.x.toDouble()
        val py = pos.y.toDouble()
        val vx = vel.x.toDouble()
        val vy = vel.y.toDouble()
        val ax = a.x.toDouble()
        val ay = a.y.toDouble()
        val bx = b.x.toDouble()
        val by = b.y.toDouble()
        val r = radius.toDouble()
        val dt = maxDt.toDouble()

        val sx = bx - ax
        val sy = by - ay
        val lenSq = sx * sx + sy * sy
        if (lenSq < 1e-10) {
            return sweepCircleVsCircle(pos, vel, maxDt, a, radius)
        }

        val len = sqrt(lenSq)
        val tx = sx / len
        val ty = sy / len
        val nxRaw = -ty
        val nyRaw = tx

        val dx = px - ax
        val dy = py - ay
        val u0 = dx * tx + dy * ty
        val uClamped = u0.coerceIn(0.0, len)
        val cx = ax + tx * uClamped
        val cy = ay + ty * uClamped
        val ox = px - cx
        val oy = py - cy
        val distSq = ox * ox + oy * oy

        if (distSq < r * r - 1e-7) {
            val dist = sqrt(distSq)
            val nx: Double
            val ny: Double
            if (dist > 1e-6) {
                nx = ox / dist
                ny = oy / dist
            } else {
                val vDotN = vx * nxRaw + vy * nyRaw
                if (vDotN <= 0.0) {
                    nx = nxRaw
                    ny = nyRaw
                } else {
                    nx = -nxRaw
                    ny = -nyRaw
                }
            }
            if (vx * nx + vy * ny < -1e-6) {
                return SegmentHit(
                    t = 0f,
                    normal = Vec2(nx.toFloat(), ny.toFloat()),
                    penetration = (r - dist).coerceAtLeast(0.0).toFloat(),
                )
            }
            return null
        }

        var best: SegmentHit? = null

        // 1. Parallel line body collision.
        val d0 = dx * nxRaw + dy * nyRaw
        val vn = vx * nxRaw + vy * nyRaw
        if (abs(d0) >= r - 1e-4) {
            val side = if (d0 >= 0.0) 1.0 else -1.0
            if (side * vn < -1e-9) {
                var t = (side * r - d0) / vn
                if (t < 0.0) t = 0.0
                if (t <= dt) {
                    val hx = px + vx * t
                    val hy = py + vy * t
                    val uHit = (hx - ax) * tx + (hy - ay) * ty
                    if (uHit >= -1e-5 && uHit <= len + 1e-5) {
                        best = SegmentHit(
                            t = t.toFloat(),
                            normal = Vec2((nxRaw * side).toFloat(), (nyRaw * side).toFloat()),
                            penetration = 0f,
                        )
                    }
                }
            }
        }

        // 2. Endpoint rounded caps (skip when parallel body hit already occurs at t == 0f).
        if (best == null || best.t > 0f) {
            val capA = sweepCircleVsCircle(pos, vel, maxDt, a, radius)
            if (capA != null && (best == null || capA.t < best.t)) {
                best = capA
            }
            val capB = sweepCircleVsCircle(pos, vel, maxDt, b, radius)
            if (capB != null && (best == null || capB.t < best.t)) {
                best = capB
            }
        }

        return best
    }

    private fun sweepCircleVsCircle(
        pos: Vec2,
        vel: Vec2,
        maxDt: Float,
        center: Vec2,
        radius: Float,
    ): SegmentHit? {
        val mx = (pos.x - center.x).toDouble()
        val my = (pos.y - center.y).toDouble()
        val vx = vel.x.toDouble()
        val vy = vel.y.toDouble()
        val r = radius.toDouble()
        val dt = maxDt.toDouble()

        val a = vx * vx + vy * vy
        if (a < 1e-12) return null

        val b = mx * vx + my * vy
        val c = mx * mx + my * my - r * r

        if (c <= 1e-6) {
            if (b < -1e-6) {
                val dist = sqrt(mx * mx + my * my)
                val normal = if (dist > 1e-6) {
                    Vec2((mx / dist).toFloat(), (my / dist).toFloat())
                } else {
                    (-vel).normalized()
                }
                return SegmentHit(
                    t = 0f,
                    normal = normal,
                    penetration = (r - dist).coerceAtLeast(0.0).toFloat(),
                )
            }
            return null
        }

        if (b >= 0.0) return null

        val disc = b * b - a * c
        val t: Double = if (disc >= 0.0) {
            ((-b - sqrt(disc)) / a).coerceAtLeast(0.0)
        } else {
            val tClosest = (-b / a).coerceIn(0.0, dt)
            val qx = mx + vx * tClosest
            val qy = my + vy * tClosest
            if (qx * qx + qy * qy <= r * r + 1e-6) tClosest else return null
        }

        if (t > dt) return null

        val hx = mx + vx * t
        val hy = my + vy * t
        val hLen = sqrt(hx * hx + hy * hy)
        val normal = if (hLen > 1e-6) {
            Vec2((hx / hLen).toFloat(), (hy / hLen).toFloat())
        } else {
            (-vel).normalized()
        }
        return SegmentHit(t = t.toFloat(), normal = normal, penetration = 0f)
    }

    private fun sweepTriggerEntryTime(
        pos: Vec2,
        vel: Vec2,
        maxDt: Float,
        center: Vec2,
        radius: Float,
    ): Float? {
        val mx = (pos.x - center.x).toDouble()
        val my = (pos.y - center.y).toDouble()
        val r = radius.toDouble()
        val c = mx * mx + my * my - r * r
        if (c <= 1e-6) return 0f

        val vx = vel.x.toDouble()
        val vy = vel.y.toDouble()
        val a = vx * vx + vy * vy
        if (a < 1e-12) return null

        val b = mx * vx + my * vy
        if (b >= 0.0) return null

        val dt = maxDt.toDouble()
        val disc = b * b - a * c
        if (disc >= 0.0) {
            val t = ((-b - sqrt(disc)) / a).coerceAtLeast(0.0)
            return if (t <= dt) t.toFloat() else null
        }

        val tClosest = (-b / a).coerceIn(0.0, dt)
        val qx = mx + vx * tClosest
        val qy = my + vy * tClosest
        return if (qx * qx + qy * qy <= r * r + 1e-6) tClosest.toFloat() else null
    }

    private fun xNorm(x: Float): Float = (x / PhysicsConstants.WORLD_WIDTH).coerceIn(0f, 1f)
}

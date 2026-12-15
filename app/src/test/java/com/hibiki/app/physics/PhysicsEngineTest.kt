package com.hibiki.app.physics

import kotlin.math.PI
import kotlin.math.atan2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhysicsEngineTest {

    @Test
    fun straightShotHitsChimeWithoutDeflecting() {
        val room = Room(
            id = 1,
            chapterIndex = 0,
            numberInChapter = 1,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 900f)),
                ChimeTarget("c2", Vec2(500f, 600f)),
            ),
        )

        val result = PhysicsEngine.simulateShot(room, (-PI / 2.0).toFloat())

        assertTrue(result.cleared)
        assertEquals(0, result.bounces)
        assertEquals(setOf("c1", "c2"), result.hitChimeIds)
        val chimeHits = result.events.filterIsInstance<PhysicsEvent.ChimeHit>()
        assertEquals(2, chimeHits.size)
        assertEquals("c1", chimeHits[0].id)
        assertEquals(0, chimeHits[0].hitIndex)
        assertFalse(chimeHits[0].isFinal)
        assertEquals("c2", chimeHits[1].id)
        assertEquals(1, chimeHits[1].hitIndex)
        assertTrue(chimeHits[1].isFinal)
        assertEquals(500f, result.finalPos.x, 0.5f)
        assertEquals(PhysicsEvent.ShotEnded(cleared = true), result.events.last())
    }

    @Test
    fun angledWallReflectsAndClearsChime() {
        val slashWallRoom = Room(
            id = 2,
            chapterIndex = 0,
            numberInChapter = 2,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(800f, 600f))),
            walls = listOf(WallSegment(Vec2(400f, 700f), Vec2(600f, 500f))),
        )

        val rightResult = PhysicsEngine.simulateShot(slashWallRoom, (-PI / 2.0).toFloat())
        assertTrue(rightResult.cleared)
        assertTrue(rightResult.bounces >= 1)
        assertTrue(rightResult.events.any { it is PhysicsEvent.WallBounce })

        val backslashWallRoom = Room(
            id = 20,
            chapterIndex = 0,
            numberInChapter = 2,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(200f, 600f))),
            walls = listOf(WallSegment(Vec2(400f, 500f), Vec2(600f, 700f))),
        )

        val leftResult = PhysicsEngine.simulateShot(backslashWallRoom, (-PI / 2.0).toFloat())
        assertTrue(leftResult.cleared)
        assertTrue(leftResult.bounces >= 1)
        assertTrue(leftResult.events.any { it is PhysicsEvent.WallBounce })
    }

    @Test
    fun stoneBumperDeflectsAlongCurvedNormal() {
        val room = Room(
            id = 3,
            chapterIndex = 1,
            numberInChapter = 1,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(250f, 936f))),
            stones = listOf(StoneBumper(Vec2(540f, 800f), radius = 50f)),
        )

        val result = PhysicsEngine.simulateShot(room, (-PI / 2.0).toFloat())

        assertTrue(result.cleared)
        assertTrue(result.bounces >= 1)
        assertTrue(result.events.any { it is PhysicsEvent.StoneBounce })
    }

    @Test
    fun oneWayGatePassesFromOpenSideAndReflectsFromBack() {
        val gate = OneWayGate(
            a = Vec2(300f, 800f),
            b = Vec2(700f, 800f),
            passNormal = Vec2(0f, -1f),
        )

        val openSideRoom = Room(
            id = 4,
            chapterIndex = 2,
            numberInChapter = 1,
            spawn = Vec2(500f, 1100f),
            chimes = listOf(ChimeTarget("c1", Vec2(500f, 600f))),
            gates = listOf(gate),
        )
        val openResult = PhysicsEngine.simulateShot(openSideRoom, (-PI / 2.0).toFloat())
        assertTrue(openResult.cleared)
        assertEquals(0, openResult.bounces)
        assertEquals(1, openResult.events.count { it is PhysicsEvent.GatePass })
        assertTrue(openResult.events.none { it is PhysicsEvent.GateBounce })

        val backSideRoom = Room(
            id = 5,
            chapterIndex = 2,
            numberInChapter = 2,
            spawn = Vec2(500f, 500f),
            chimes = listOf(ChimeTarget("c1", Vec2(500f, 1000f))),
            gates = listOf(gate),
        )
        val backResult = PhysicsEngine.simulateShot(backSideRoom, (PI / 2.0).toFloat())
        assertFalse(backResult.cleared)
        assertTrue(backResult.bounces >= 1)
        assertTrue(backResult.events.any { it is PhysicsEvent.GateBounce })
        assertTrue(backResult.events.none { it is PhysicsEvent.GatePass })
    }

    @Test
    fun inkSwitchTogglesLinkedWallMidShot() {
        val room = Room(
            id = 6,
            chapterIndex = 2,
            numberInChapter = 3,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(500f, 500f))),
            toggleWalls = listOf(
                ToggleWall(
                    id = "w1",
                    a = Vec2(350f, 700f),
                    b = Vec2(650f, 700f),
                    initiallySolid = true,
                ),
            ),
            switches = listOf(
                SwitchTrigger(
                    id = "sw1",
                    center = Vec2(500f, 1000f),
                    targetWallIds = listOf("w1"),
                ),
            ),
        )

        val result = PhysicsEngine.simulateShot(room, (-PI / 2.0).toFloat())

        assertTrue(result.cleared)
        assertEquals(0, result.bounces)
        assertTrue(result.events.any { it is PhysicsEvent.SwitchTriggered && it.id == "sw1" })
    }

    @Test
    fun portalPairTeleportsPreservingDirectionAndPreventsInfinitePingPong() {
        val room = Room(
            id = 7,
            chapterIndex = 3,
            numberInChapter = 1,
            spawn = Vec2(250f, 840f),
            chimes = listOf(ChimeTarget("c1", Vec2(100f, 200f))),
            walls = listOf(WallSegment(Vec2(870f, 700f), Vec2(870f, 1100f))),
            portals = listOf(PortalPair("p1", Vec2(500f, 900f), Vec2(800f, 900f))),
        )
        val aimAngle = atan2(60.0, 250.0).toFloat()

        // Step frame-by-frame across entry into A, warp to B, bounce at x=870, and return pass through B.
        var state = PhysicsEngine.initialState(room, aimAngle)
        val allEvents = mutableListOf<PhysicsEvent>()
        var sawWarp = false
        var velAfterWarp = Vec2.ZERO
        while (!state.finished) {
            val out = PhysicsEngine.step(state, room, 1f / 120f)
            state = out.state
            allEvents.addAll(out.events)
            for (ev in out.events) {
                if (ev is PhysicsEvent.PortalWarp && !sawWarp) {
                    sawWarp = true
                    velAfterWarp = state.vel
                }
            }
            assertFalse(state.pos.x.isNaN() || state.pos.y.isNaN())
            assertFalse(state.vel.x.isNaN() || state.vel.y.isNaN())
        }

        val warps = allEvents.filterIsInstance<PhysicsEvent.PortalWarp>()
        assertEquals(1, warps.size)
        assertEquals("p1", warps.first().pairId)
        val expectedDir = Vec2.fromAngle(aimAngle)
        val actualDir = velAfterWarp.normalized()
        assertEquals(expectedDir.x, actualDir.x, 1e-3f)
        assertEquals(expectedDir.y, actualDir.y, 1e-3f)
        assertTrue(state.finished)
        assertTrue(state.bounces <= PhysicsConstants.MAX_BOUNCES)
        assertTrue(state.elapsed <= PhysicsConstants.MAX_FLIGHT_SECONDS + 0.05f)
    }

    @Test
    fun acuteCornerVertexDoesNotTunnelOrHang() {
        val room = Room(
            id = 8,
            chapterIndex = 0,
            numberInChapter = 4,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(100f, 200f))),
            walls = listOf(
                WallSegment(Vec2(350f, 880f), Vec2(500f, 400f)),
                WallSegment(Vec2(650f, 880f), Vec2(500f, 400f)),
            ),
        )

        var state = PhysicsEngine.initialState(room, (-PI / 2.0).toFloat())
        var steps = 0
        while (!state.finished && steps < 1000) {
            val out = PhysicsEngine.step(state, room, 1f / 120f)
            state = out.state
            steps++
            assertFalse(state.pos.x.isNaN() || state.pos.y.isNaN())
            assertFalse(state.vel.x.isNaN() || state.vel.y.isNaN())
            assertTrue("x out of bounds: ${state.pos.x}", state.pos.x in 0f..PhysicsConstants.WORLD_WIDTH)
            assertTrue("y out of bounds: ${state.pos.y}", state.pos.y in 0f..PhysicsConstants.WORLD_HEIGHT)
        }

        assertTrue(state.finished)
        assertTrue(state.bounces >= 2)
        assertTrue(state.bounces <= PhysicsConstants.MAX_BOUNCES)
    }

    @Test
    fun toggleWallClosingOnOverlappingPuckDoesNotTrapOrProduceNaN() {
        // Switch at y=860 triggers when puck center reaches y=908 (8u from wall at y=900 -> overlapping).
        val partialOverlapRoom = Room(
            id = 9,
            chapterIndex = 2,
            numberInChapter = 4,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(100f, 200f))),
            toggleWalls = listOf(
                ToggleWall(
                    id = "tw1",
                    a = Vec2(350f, 900f),
                    b = Vec2(650f, 900f),
                    initiallySolid = false,
                ),
            ),
            switches = listOf(
                SwitchTrigger(
                    id = "sw1",
                    center = Vec2(500f, 860f),
                    targetWallIds = listOf("tw1"),
                ),
            ),
        )

        var state = PhysicsEngine.initialState(partialOverlapRoom, (-PI / 2.0).toFloat())
        val events = mutableListOf<PhysicsEvent>()
        var exitedWall = false
        while (!state.finished) {
            val out = PhysicsEngine.step(state, partialOverlapRoom, 1f / 120f)
            state = out.state
            events.addAll(out.events)
            assertTrue(state.pos.x.isFinite() && state.pos.y.isFinite())
            assertTrue(state.vel.x.isFinite() && state.vel.y.isFinite())
            if ("tw1" in state.solidToggleWallIds && kotlin.math.abs(state.pos.y - 900f) >= PhysicsConstants.PUCK_RADIUS) {
                exitedWall = true
            }
        }
        assertTrue(events.any { it is PhysicsEvent.SwitchTriggered })
        assertTrue(exitedWall)
        assertTrue(state.finished)
        assertTrue(state.bounces <= PhysicsConstants.MAX_BOUNCES)

        // Exact centerline overlap (puck center on y=900 when switch at y=852 triggers).
        val centerOverlapRoom = partialOverlapRoom.copy(
            switches = listOf(SwitchTrigger("sw1", Vec2(500f, 852f), listOf("tw1"))),
        )
        val centerResult = PhysicsEngine.simulateShot(centerOverlapRoom, (-PI / 2.0).toFloat())
        assertTrue(centerResult.finalPos.x.isFinite() && centerResult.finalPos.y.isFinite())
        assertTrue(centerResult.bounces <= PhysicsConstants.MAX_BOUNCES)
    }

    @Test
    fun shotTerminatesAtMaxBouncesOrMaxFlightSeconds() {
        val emptyTimeLimitRoom = Room(
            id = 10,
            chapterIndex = 0,
            numberInChapter = 5,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(100f, 100f))),
        )
        val timeResult = PhysicsEngine.simulateShot(emptyTimeLimitRoom, (-PI / 2.0).toFloat())
        assertFalse(timeResult.cleared)
        assertTrue(timeResult.bounces <= PhysicsConstants.MAX_BOUNCES)
        assertEquals(PhysicsEvent.ShotEnded(cleared = false), timeResult.events.last())

        var state = PhysicsEngine.initialState(emptyTimeLimitRoom, (-PI / 2.0).toFloat())
        while (!state.finished) {
            state = PhysicsEngine.step(state, emptyTimeLimitRoom, 1f / 120f).state
        }
        assertTrue(state.finished)
        assertFalse(state.cleared)
        assertTrue(state.elapsed <= PhysicsConstants.MAX_FLIGHT_SECONDS + 0.05f)

        val bounceCorridorRoom = Room(
            id = 11,
            chapterIndex = 0,
            numberInChapter = 6,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(100f, 100f))),
            walls = listOf(
                WallSegment(Vec2(450f, 200f), Vec2(450f, 1300f)),
                WallSegment(Vec2(550f, 200f), Vec2(550f, 1300f)),
            ),
        )
        val bounceResult = PhysicsEngine.simulateShot(bounceCorridorRoom, (-PI / 4.0).toFloat())
        assertFalse(bounceResult.cleared)
        assertEquals(PhysicsConstants.MAX_BOUNCES, bounceResult.bounces)
        assertEquals(PhysicsEvent.ShotEnded(cleared = false), bounceResult.events.last())
    }

    @Test
    fun aimPreviewMatchesFirstRealBouncePointAndStubLength() {
        val room = Room(
            id = 12,
            chapterIndex = 0,
            numberInChapter = 7,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(850f, 600f))),
            walls = listOf(WallSegment(Vec2(400f, 700f), Vec2(600f, 500f))),
        )
        val angle = (-PI / 2.0 + 0.08).toFloat()

        val preview = PhysicsEngine.computeAimPreview(room, angle)
        val sim = PhysicsEngine.simulateShot(room, angle)
        val firstBounce = sim.events.filterIsInstance<PhysicsEvent.WallBounce>().first()

        assertEquals(room.spawn, preview.launchStart)
        assertTrue(
            "Impact mismatch: preview=${preview.firstImpact}, sim=${firstBounce.pos}",
            preview.firstImpact.distanceTo(firstBounce.pos) <= 2f,
        )
        val stubEnd = preview.postBounceEnd
        assertNotNull(stubEnd)
        assertEquals(PhysicsConstants.AIM_STUB_LENGTH, preview.firstImpact.distanceTo(stubEnd!!), 0.5f)

        // Clipped stub case: vertical wall at x=620 stops the post-bounce stub short of 280f.
        val clippedRoom = room.copy(
            walls = room.walls + WallSegment(Vec2(620f, 400f), Vec2(620f, 800f)),
        )
        val clippedPreview = PhysicsEngine.computeAimPreview(clippedRoom, (-PI / 2.0).toFloat())
        val clippedEnd = clippedPreview.postBounceEnd
        assertNotNull(clippedEnd)
        assertTrue(clippedPreview.firstImpact.distanceTo(clippedEnd!!) < PhysicsConstants.AIM_STUB_LENGTH)
        assertEquals(620f - PhysicsConstants.PUCK_RADIUS, clippedEnd.x, 1f)
    }

    @Test
    fun simulationIsConsistentAcrossDifferentFrameRates() {
        val room = Room(
            id = 13,
            chapterIndex = 1,
            numberInChapter = 2,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(800f, 600f))),
            walls = listOf(WallSegment(Vec2(400f, 700f), Vec2(600f, 500f))),
        )
        val angle = (-PI / 2.0 + 0.05).toFloat()

        val sim120 = PhysicsEngine.simulateShot(room, angle, dt = 1f / 120f)
        val sim60 = PhysicsEngine.simulateShot(room, angle, dt = 1f / 60f)

        assertEquals(sim120.cleared, sim60.cleared)
        assertEquals(sim120.bounces, sim60.bounces)
        assertEquals(sim120.hitChimeIds, sim60.hitChimeIds)
        assertTrue(sim120.finalPos.distanceTo(sim60.finalPos) < 1f)
    }

    @Test
    fun aimPreviewAccountsForPreBounceSwitchAndStopsAtPortal() {
        val switchRoom = Room(
            id = 14,
            chapterIndex = 2,
            numberInChapter = 5,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(500f, 200f))),
            toggleWalls = listOf(ToggleWall("w1", Vec2(350f, 700f), Vec2(650f, 700f), initiallySolid = true)),
            switches = listOf(SwitchTrigger("sw1", Vec2(500f, 1000f), listOf("w1"))),
        )
        val switchPreview = PhysicsEngine.computeAimPreview(switchRoom, (-PI / 2.0).toFloat())
        // Opens w1 and continues all the way to the top outer boundary wall (y = PUCK_RADIUS = 18).
        assertEquals(PhysicsConstants.PUCK_RADIUS, switchPreview.firstImpact.y, 0.5f)

        val portalRoom = Room(
            id = 15,
            chapterIndex = 3,
            numberInChapter = 2,
            spawn = Vec2(500f, 1200f),
            chimes = listOf(ChimeTarget("c1", Vec2(200f, 300f))),
            portals = listOf(PortalPair("p1", Vec2(500f, 800f), Vec2(200f, 800f))),
        )
        val portalPreview = PhysicsEngine.computeAimPreview(portalRoom, (-PI / 2.0).toFloat())
        assertEquals(800f + PhysicsConstants.PUCK_RADIUS + PhysicsConstants.PORTAL_RADIUS, portalPreview.firstImpact.y, 0.5f)
        assertEquals(null, portalPreview.postBounceEnd)
    }
}

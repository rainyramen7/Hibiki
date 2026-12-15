package com.hibiki.app.levels

import com.hibiki.app.physics.PhysicsConstants
import com.hibiki.app.physics.PhysicsEngine
import com.hibiki.app.physics.PhysicsEvent
import com.hibiki.app.physics.Vec2
import kotlin.math.PI
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomVerificationTest {

    @Test
    fun catalogHasFiftyRoomsAcrossFiveNamedChapters() {
        assertEquals(5, RoomCatalog.chapters.size)
        assertEquals(50, RoomCatalog.rooms.size)
        assertEquals((1..50).toList(), RoomCatalog.rooms.map { it.id })

        val expectedChapters = listOf(
            Triple(0, "I", "Angle"),
            Triple(1, "II", "Stone"),
            Triple(2, "III", "Gate"),
            Triple(3, "IV", "Fold"),
            Triple(4, "V", "Resonance"),
        )
        expectedChapters.forEachIndexed { idx, (expectedIndex, expectedRoman, expectedName) ->
            val chapter = RoomCatalog.chapters[idx]
            assertEquals(expectedIndex, chapter.index)
            assertEquals(expectedRoman, chapter.romanNumeral)
            assertEquals(expectedName, chapter.name)
            val expectedRange = (idx * 10 + 1)..(idx * 10 + 10)
            assertEquals(expectedRange, chapter.roomIds)

            val chapterRooms = RoomCatalog.rooms.filter { it.chapterIndex == chapter.index }
            assertEquals(10, chapterRooms.size)
            assertEquals((1..10).toList(), chapterRooms.map { it.numberInChapter })
            assertEquals(expectedRange.toList(), chapterRooms.map { it.id })
        }

        assertEquals("I · 04", RoomCatalog.formatRoomLabel(RoomCatalog.roomById(4)))
        assertEquals("V · 10", RoomCatalog.formatRoomLabel(RoomCatalog.roomById(50)))
        assertEquals(2, RoomCatalog.nextRoomId(1))
        assertEquals(50, RoomCatalog.nextRoomId(49))
        assertNull(RoomCatalog.nextRoomId(50))
        assertNull(RoomCatalog.nextRoomId(0))
    }

    @Test
    fun unlockLogicAllowsClearedRoomsAndTwoRoomGraceWindow() {
        val emptyCleared = emptySet<Int>()
        assertTrue(RoomCatalog.isRoomUnlocked(1, emptyCleared))
        assertTrue(RoomCatalog.isRoomUnlocked(2, emptyCleared))
        assertTrue(RoomCatalog.isRoomUnlocked(3, emptyCleared))
        assertFalse(RoomCatalog.isRoomUnlocked(4, emptyCleared))
        assertFalse(RoomCatalog.isRoomUnlocked(0, emptyCleared))
        assertFalse(RoomCatalog.isRoomUnlocked(51, emptyCleared))

        val sequentialCleared = setOf(1, 2)
        for (id in 1..5) {
            assertTrue("Room $id should be unlocked when {1,2} cleared", RoomCatalog.isRoomUnlocked(id, sequentialCleared))
        }
        assertFalse(RoomCatalog.isRoomUnlocked(6, sequentialCleared))

        val skippedCleared = setOf(1, 3)
        for (id in 1..4) {
            assertTrue("Room $id should be unlocked when {1,3} cleared", RoomCatalog.isRoomUnlocked(id, skippedCleared))
        }
        assertFalse(RoomCatalog.isRoomUnlocked(5, skippedCleared))

        val jumpCleared = setOf(10)
        assertTrue(RoomCatalog.isRoomUnlocked(10, jumpCleared))
        assertTrue(RoomCatalog.isRoomUnlocked(3, jumpCleared))
        assertFalse(RoomCatalog.isRoomUnlocked(4, jumpCleared))
    }

    @Test
    fun allGeometryFitsWithinLogicalArenaWithMargin() {
        val margin = 20f
        for (room in RoomCatalog.rooms) {
            val tag = "Room ${room.id} (${RoomCatalog.formatRoomLabel(room)})"

            assertTrue("$tag must have 2..5 chimes, had ${room.chimes.size}", room.chimes.size in 2..5)
            assertEquals("$tag duplicate chime ids", room.chimes.size, room.chimes.map { it.id }.toSet().size)
            assertEquals("$tag duplicate toggleWall ids", room.toggleWalls.size, room.toggleWalls.map { it.id }.toSet().size)
            assertEquals("$tag duplicate switch ids", room.switches.size, room.switches.map { it.id }.toSet().size)
            assertEquals("$tag duplicate portal ids", room.portals.size, room.portals.map { it.id }.toSet().size)

            assertInBounds(room.spawn, PhysicsConstants.PUCK_RADIUS + 4f, "$tag spawn")

            for (chime in room.chimes) {
                assertInBounds(chime.center, PhysicsConstants.CHIME_RADIUS, "$tag chime ${chime.id}")
                assertTrue(
                    "$tag spawn overlaps chime ${chime.id}",
                    room.spawn.distanceTo(chime.center) >= PhysicsConstants.PUCK_RADIUS + PhysicsConstants.CHIME_RADIUS + 4f,
                )
                for ((wIdx, wall) in room.walls.withIndex()) {
                    assertTrue(
                        "$tag chime ${chime.id} overlaps wall $wIdx",
                        pointToSegmentDistance(chime.center, wall.a, wall.b) >= PhysicsConstants.CHIME_RADIUS + 2f,
                    )
                }
                for ((gIdx, gate) in room.gates.withIndex()) {
                    assertTrue(
                        "$tag chime ${chime.id} overlaps gate $gIdx",
                        pointToSegmentDistance(chime.center, gate.a, gate.b) >= PhysicsConstants.CHIME_RADIUS + 2f,
                    )
                }
                for (tw in room.toggleWalls) {
                    assertTrue(
                        "$tag chime ${chime.id} overlaps toggleWall ${tw.id}",
                        pointToSegmentDistance(chime.center, tw.a, tw.b) >= PhysicsConstants.CHIME_RADIUS + 2f,
                    )
                }
                for ((sIdx, stone) in room.stones.withIndex()) {
                    assertTrue(
                        "$tag chime ${chime.id} overlaps stone $sIdx",
                        chime.center.distanceTo(stone.center) >= PhysicsConstants.CHIME_RADIUS + stone.radius + 2f,
                    )
                }
            }

            for ((idx, stone) in room.stones.withIndex()) {
                assertTrue("$tag stone $idx radius must be positive", stone.radius > 0f)
                assertInBounds(stone.center, stone.radius, "$tag stone $idx")
                assertTrue(
                    "$tag spawn overlaps stone $idx",
                    room.spawn.distanceTo(stone.center) >= stone.radius + PhysicsConstants.PUCK_RADIUS + 4f,
                )
            }

            for ((idx, wall) in room.walls.withIndex()) {
                assertInBounds(wall.a, 0f, "$tag wall $idx a")
                assertInBounds(wall.b, 0f, "$tag wall $idx b")
                assertTrue("$tag wall $idx degenerate", wall.a.distanceTo(wall.b) > 1f)
                assertTrue(
                    "$tag spawn overlaps wall $idx",
                    pointToSegmentDistance(room.spawn, wall.a, wall.b) >= PhysicsConstants.PUCK_RADIUS + 4f,
                )
            }

            for ((idx, gate) in room.gates.withIndex()) {
                assertInBounds(gate.a, 0f, "$tag gate $idx a")
                assertInBounds(gate.b, 0f, "$tag gate $idx b")
                assertTrue("$tag gate $idx degenerate", gate.a.distanceTo(gate.b) > 1f)
                assertTrue("$tag gate $idx zero passNormal", gate.passNormal.lengthSquared() > 1e-4f)
                assertTrue(
                    "$tag spawn overlaps gate $idx",
                    pointToSegmentDistance(room.spawn, gate.a, gate.b) >= PhysicsConstants.PUCK_RADIUS + 4f,
                )
            }

            val toggleWallIds = room.toggleWalls.mapTo(HashSet()) { it.id }
            for (tw in room.toggleWalls) {
                assertInBounds(tw.a, 0f, "$tag toggleWall ${tw.id} a")
                assertInBounds(tw.b, 0f, "$tag toggleWall ${tw.id} b")
                assertTrue("$tag toggleWall ${tw.id} degenerate", tw.a.distanceTo(tw.b) > 1f)
                assertTrue(
                    "$tag spawn overlaps toggleWall ${tw.id}",
                    pointToSegmentDistance(room.spawn, tw.a, tw.b) >= PhysicsConstants.PUCK_RADIUS + 4f,
                )
            }

            for (sw in room.switches) {
                assertInBounds(sw.center, PhysicsConstants.SWITCH_RADIUS, "$tag switch ${sw.id}")
                assertTrue(
                    "$tag switch ${sw.id} should link 1..2 toggle walls, linked ${sw.targetWallIds.size}",
                    sw.targetWallIds.size in 1..2,
                )
                for (targetId in sw.targetWallIds) {
                    assertTrue("$tag switch ${sw.id} references unknown wall $targetId", targetId in toggleWallIds)
                }
                assertTrue(
                    "$tag spawn overlaps switch ${sw.id}",
                    room.spawn.distanceTo(sw.center) >= PhysicsConstants.PUCK_RADIUS + PhysicsConstants.SWITCH_RADIUS + 4f,
                )
            }

            for (portal in room.portals) {
                assertInBounds(portal.a, PhysicsConstants.PORTAL_RADIUS, "$tag portal ${portal.id} a")
                assertInBounds(portal.b, PhysicsConstants.PORTAL_RADIUS, "$tag portal ${portal.id} b")
                assertTrue(
                    "$tag portal ${portal.id} endpoints too close",
                    portal.a.distanceTo(portal.b) > (PhysicsConstants.PORTAL_RADIUS + PhysicsConstants.PUCK_RADIUS + margin) * 2f,
                )
                assertTrue(
                    "$tag spawn overlaps portal ${portal.id} a",
                    room.spawn.distanceTo(portal.a) >= PhysicsConstants.PUCK_RADIUS + PhysicsConstants.PORTAL_RADIUS + 4f,
                )
                assertTrue(
                    "$tag spawn overlaps portal ${portal.id} b",
                    room.spawn.distanceTo(portal.b) >= PhysicsConstants.PUCK_RADIUS + PhysicsConstants.PORTAL_RADIUS + 4f,
                )
            }
        }
    }

    @Test
    fun everyRoomHasGenerousContiguousWinningAngleBand() {
        val steps = 3600
        val stepDeg = 360f / steps
        val failures = mutableListOf<String>()

        for (room in RoomCatalog.rooms) {
            val tag = "Room ${room.id} (${RoomCatalog.formatRoomLabel(room)})"

            // Chapter-mechanic sanity checks.
            when (room.chapterIndex) {
                1 -> if (room.stones.isEmpty()) failures.add("$tag (Ch II) must contain stones")
                2 -> if (room.gates.isEmpty() && room.switches.isEmpty()) failures.add("$tag (Ch III) must contain gates or switches")
                3 -> if (room.portals.isEmpty()) failures.add("$tag (Ch IV) must contain portals")
                4 -> {
                    val mechanicKinds = listOf(
                        room.stones.isNotEmpty(),
                        room.gates.isNotEmpty() || room.switches.isNotEmpty(),
                        room.portals.isNotEmpty(),
                    ).count { it }
                    if (mechanicKinds < 2) failures.add("$tag (Ch V) must mix at least 2 chapter mechanics, found $mechanicKinds")
                }
            }

            val winning = BooleanArray(steps)
            var zeroBounceWinCount = 0
            var sawStone = false
            var sawGateOrSwitch = false
            var sawPortal = false

            for (i in 0 until steps) {
                val angleRad = ((i * stepDeg) * PI / 180.0).toFloat()
                val res = PhysicsEngine.simulateShot(room, angleRad)
                if (res.cleared) {
                    winning[i] = true
                    if (res.bounces == 0) {
                        zeroBounceWinCount++
                    }
                    if (res.events.any { it is PhysicsEvent.StoneBounce }) sawStone = true
                    if (res.events.any { it is PhysicsEvent.GatePass || it is PhysicsEvent.GateBounce || it is PhysicsEvent.SwitchTriggered }) {
                        sawGateOrSwitch = true
                    }
                    if (res.events.any { it is PhysicsEvent.PortalWarp }) sawPortal = true
                }
            }

            if (room.id >= 2 && zeroBounceWinCount > 0) {
                failures.add("$tag must NOT have any 0-bounce winning angle (found $zeroBounceWinCount)")
            }

            when (room.chapterIndex) {
                1 -> if (!sawStone) failures.add("$tag winning shots never bounce off a stone")
                2 -> if (!sawGateOrSwitch) failures.add("$tag winning shots never use a gate or switch")
                3 -> if (!sawPortal) failures.add("$tag winning shots never warp through a portal")
                4 -> {
                    val triggeredKinds = listOf(sawStone, sawGateOrSwitch, sawPortal).count { it }
                    if (triggeredKinds < 2) {
                        failures.add("$tag winning shots should exercise >= 2 chapter mechanics (triggered $triggeredKinds)")
                    }
                }
            }

            val maxBandDeg = longestContiguousBandDegrees(winning, stepDeg)
            val minRequiredDeg = if (room.id <= 20) 2.5f else 1.2f
            if (maxBandDeg < minRequiredDeg) {
                failures.add("$tag max winning band ${"%.1f".format(maxBandDeg)}° < required ${minRequiredDeg}°")
            }
        }

        assertTrue("Room verification failures:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    private fun assertInBounds(p: Vec2, pad: Float, label: String) {
        assertTrue("$label x=${p.x} out of bounds [$pad..${PhysicsConstants.WORLD_WIDTH - pad}]", p.x in pad..(PhysicsConstants.WORLD_WIDTH - pad))
        assertTrue("$label y=${p.y} out of bounds [$pad..${PhysicsConstants.WORLD_HEIGHT - pad}]", p.y in pad..(PhysicsConstants.WORLD_HEIGHT - pad))
    }

    private fun pointToSegmentDistance(p: Vec2, a: Vec2, b: Vec2): Float {
        val seg = b - a
        val lenSq = seg.lengthSquared()
        if (lenSq < 1e-8f) return p.distanceTo(a)
        val u = ((p - a).dot(seg) / lenSq).coerceIn(0f, 1f)
        val proj = a + seg * u
        return sqrt((p - proj).lengthSquared())
    }

    private fun longestContiguousBandDegrees(wins: BooleanArray, stepDeg: Float): Float {
        val n = wins.size
        val firstFalse = wins.indexOfFirst { !it }
        if (firstFalse == -1) return 360f
        if (wins.none { it }) return 0f

        var maxRun = 0
        var currentRun = 0
        for (offset in 1..n) {
            val idx = (firstFalse + offset) % n
            if (wins[idx]) {
                currentRun++
                if (currentRun > maxRun) {
                    maxRun = currentRun
                }
            } else {
                currentRun = 0
            }
        }
        return maxRun * stepDeg
    }
}

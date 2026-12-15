package com.hibiki.app.levels

import com.hibiki.app.physics.PhysicsConstants
import com.hibiki.app.physics.PhysicsEngine
import com.hibiki.app.physics.PhysicsEvent
import com.hibiki.app.physics.Room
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
        val failures = mutableListOf<String>()

        for (room in RoomCatalog.rooms) {
            val tag = "Room ${room.id} (${RoomCatalog.formatRoomLabel(room)})"

            if (room.chimes.size !in 2..5) failures.add("$tag must have 2..5 chimes, had ${room.chimes.size}")
            if (room.chimes.size != room.chimes.map { it.id }.toSet().size) failures.add("$tag duplicate chime ids")
            if (room.toggleWalls.size != room.toggleWalls.map { it.id }.toSet().size) failures.add("$tag duplicate toggleWall ids")
            if (room.switches.size != room.switches.map { it.id }.toSet().size) failures.add("$tag duplicate switch ids")
            if (room.portals.size != room.portals.map { it.id }.toSet().size) failures.add("$tag duplicate portal ids")

            checkInBounds(room.spawn, PhysicsConstants.PUCK_RADIUS + 4f, "$tag spawn", failures)
            checkCircleClearOfObstacles(
                center = room.spawn,
                radius = PhysicsConstants.PUCK_RADIUS,
                pad = 4f,
                label = "$tag spawn",
                room = room,
                failures = failures,
            )

            for (chime in room.chimes) {
                checkInBounds(chime.center, PhysicsConstants.CHIME_RADIUS, "$tag chime ${chime.id}", failures)
                checkCircleClearOfObstacles(
                    center = chime.center,
                    radius = PhysicsConstants.CHIME_RADIUS,
                    pad = 2f,
                    label = "$tag chime ${chime.id}",
                    room = room,
                    failures = failures,
                )
                if (room.spawn.distanceTo(chime.center) < PhysicsConstants.PUCK_RADIUS + PhysicsConstants.CHIME_RADIUS + 4f) {
                    failures.add("$tag spawn overlaps chime ${chime.id}")
                }
                for (sw in room.switches) {
                    if (chime.center.distanceTo(sw.center) < PhysicsConstants.CHIME_RADIUS + PhysicsConstants.SWITCH_RADIUS) {
                        failures.add("$tag chime ${chime.id} overlaps switch ${sw.id}")
                    }
                }
                for (portal in room.portals) {
                    if (chime.center.distanceTo(portal.a) < PhysicsConstants.CHIME_RADIUS + PhysicsConstants.PORTAL_RADIUS) {
                        failures.add("$tag chime ${chime.id} overlaps portal ${portal.id}.a")
                    }
                    if (chime.center.distanceTo(portal.b) < PhysicsConstants.CHIME_RADIUS + PhysicsConstants.PORTAL_RADIUS) {
                        failures.add("$tag chime ${chime.id} overlaps portal ${portal.id}.b")
                    }
                }
            }

            checkPairwiseMinDistance(
                items = room.chimes.map { it.id to it.center },
                minDist = PhysicsConstants.CHIME_RADIUS * 2f,
                kindLabel = "$tag chime",
                failures = failures,
            )

            for ((idx, stone) in room.stones.withIndex()) {
                if (stone.radius <= 0f) failures.add("$tag stone $idx radius must be positive")
                checkInBounds(stone.center, stone.radius, "$tag stone $idx", failures)
            }
            for (i in room.stones.indices) {
                for (j in i + 1 until room.stones.size) {
                    if (room.stones[i].center.distanceTo(room.stones[j].center) < room.stones[i].radius + room.stones[j].radius + 2f) {
                        failures.add("$tag stone $i overlaps stone $j")
                    }
                }
            }

            for ((idx, wall) in room.walls.withIndex()) {
                checkInBounds(wall.a, 0f, "$tag wall $idx a", failures)
                checkInBounds(wall.b, 0f, "$tag wall $idx b", failures)
                if (wall.a.distanceTo(wall.b) <= 1f) failures.add("$tag wall $idx degenerate")
            }

            for ((idx, gate) in room.gates.withIndex()) {
                checkInBounds(gate.a, 0f, "$tag gate $idx a", failures)
                checkInBounds(gate.b, 0f, "$tag gate $idx b", failures)
                if (gate.a.distanceTo(gate.b) <= 1f) failures.add("$tag gate $idx degenerate")
                if (gate.passNormal.lengthSquared() <= 1e-4f) failures.add("$tag gate $idx zero passNormal")
            }

            val toggleWallIds = room.toggleWalls.mapTo(HashSet()) { it.id }
            for (tw in room.toggleWalls) {
                checkInBounds(tw.a, 0f, "$tag toggleWall ${tw.id} a", failures)
                checkInBounds(tw.b, 0f, "$tag toggleWall ${tw.id} b", failures)
                if (tw.a.distanceTo(tw.b) <= 1f) failures.add("$tag toggleWall ${tw.id} degenerate")
            }

            for (sw in room.switches) {
                checkInBounds(sw.center, PhysicsConstants.SWITCH_RADIUS, "$tag switch ${sw.id}", failures)
                if (sw.targetWallIds.size !in 1..2) {
                    failures.add("$tag switch ${sw.id} should link 1..2 toggle walls, linked ${sw.targetWallIds.size}")
                }
                for (targetId in sw.targetWallIds) {
                    if (targetId !in toggleWallIds) failures.add("$tag switch ${sw.id} references unknown wall $targetId")
                }
                if (room.spawn.distanceTo(sw.center) < PhysicsConstants.PUCK_RADIUS + PhysicsConstants.SWITCH_RADIUS + 4f) {
                    failures.add("$tag spawn overlaps switch ${sw.id}")
                }
                checkCircleClearOfObstacles(
                    center = sw.center,
                    radius = PhysicsConstants.SWITCH_RADIUS,
                    pad = 2f,
                    label = "$tag switch ${sw.id}",
                    room = room,
                    failures = failures,
                )
                for (portal in room.portals) {
                    if (sw.center.distanceTo(portal.a) < PhysicsConstants.SWITCH_RADIUS + PhysicsConstants.PORTAL_RADIUS) {
                        failures.add("$tag switch ${sw.id} overlaps portal ${portal.id}.a")
                    }
                    if (sw.center.distanceTo(portal.b) < PhysicsConstants.SWITCH_RADIUS + PhysicsConstants.PORTAL_RADIUS) {
                        failures.add("$tag switch ${sw.id} overlaps portal ${portal.id}.b")
                    }
                }
            }

            checkPairwiseMinDistance(
                items = room.switches.map { it.id to it.center },
                minDist = PhysicsConstants.SWITCH_RADIUS * 2f,
                kindLabel = "$tag switch",
                failures = failures,
            )

            for (portal in room.portals) {
                checkInBounds(portal.a, PhysicsConstants.PORTAL_RADIUS, "$tag portal ${portal.id} a", failures)
                checkInBounds(portal.b, PhysicsConstants.PORTAL_RADIUS, "$tag portal ${portal.id} b", failures)
                if (portal.a.distanceTo(portal.b) <= (PhysicsConstants.PORTAL_RADIUS + PhysicsConstants.PUCK_RADIUS + margin) * 2f) {
                    failures.add("$tag portal ${portal.id} endpoints too close")
                }
                for ((endLabel, p) in listOf("a" to portal.a, "b" to portal.b)) {
                    if (room.spawn.distanceTo(p) < PhysicsConstants.PUCK_RADIUS + PhysicsConstants.PORTAL_RADIUS + 4f) {
                        failures.add("$tag spawn overlaps portal ${portal.id}.$endLabel")
                    }
                    checkCircleClearOfObstacles(
                        center = p,
                        radius = PhysicsConstants.PORTAL_RADIUS,
                        pad = 2f,
                        label = "$tag portal ${portal.id}.$endLabel",
                        room = room,
                        failures = failures,
                    )
                }
            }

            val portalEndpoints = room.portals.flatMap { listOf("${it.id}.a" to it.a, "${it.id}.b" to it.b) }
            checkPairwiseMinDistance(
                items = portalEndpoints,
                minDist = PhysicsConstants.PORTAL_RADIUS * 2f,
                kindLabel = "$tag portal",
                failures = failures,
            )
        }

        assertTrue("Geometry validation failures:\n${failures.joinToString("\n")}", failures.isEmpty())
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
            var maxStoneBounces = 0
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
                    val stoneBounces = res.events.count { it is PhysicsEvent.StoneBounce }
                    if (stoneBounces > 0) sawStone = true
                    if (stoneBounces > maxStoneBounces) maxStoneBounces = stoneBounces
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
                1 -> {
                    if (!sawStone) failures.add("$tag winning shots never bounce off a stone")
                    if (room.stones.size >= 2 && maxStoneBounces < 2) {
                        failures.add("$tag has ${room.stones.size} stones but winning shots only hit $maxStoneBounces")
                    }
                }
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

    private fun checkCircleClearOfObstacles(
        center: Vec2,
        radius: Float,
        pad: Float,
        label: String,
        room: Room,
        failures: MutableList<String>,
    ) {
        val segMinDist = radius + pad
        for ((wIdx, wall) in room.walls.withIndex()) {
            if (pointToSegmentDistance(center, wall.a, wall.b) < segMinDist) {
                failures.add("$label overlaps wall $wIdx")
            }
        }
        for ((gIdx, gate) in room.gates.withIndex()) {
            if (pointToSegmentDistance(center, gate.a, gate.b) < segMinDist) {
                failures.add("$label overlaps gate $gIdx")
            }
        }
        for (tw in room.toggleWalls) {
            if (pointToSegmentDistance(center, tw.a, tw.b) < segMinDist) {
                failures.add("$label overlaps toggleWall ${tw.id}")
            }
        }
        for ((sIdx, stone) in room.stones.withIndex()) {
            if (center.distanceTo(stone.center) < radius + stone.radius + pad) {
                failures.add("$label overlaps stone $sIdx")
            }
        }
    }

    private fun checkPairwiseMinDistance(
        items: List<Pair<String, Vec2>>,
        minDist: Float,
        kindLabel: String,
        failures: MutableList<String>,
    ) {
        for (i in items.indices) {
            for (j in i + 1 until items.size) {
                if (items[i].second.distanceTo(items[j].second) < minDist) {
                    failures.add("$kindLabel ${items[i].first} overlaps ${items[j].first}")
                }
            }
        }
    }

    private fun checkInBounds(p: Vec2, pad: Float, label: String, failures: MutableList<String>) {
        if (p.x !in pad..(PhysicsConstants.WORLD_WIDTH - pad)) {
            failures.add("$label x=${p.x} out of bounds [$pad..${PhysicsConstants.WORLD_WIDTH - pad}]")
        }
        if (p.y !in pad..(PhysicsConstants.WORLD_HEIGHT - pad)) {
            failures.add("$label y=${p.y} out of bounds [$pad..${PhysicsConstants.WORLD_HEIGHT - pad}]")
        }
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

package com.hibiki.app.ui.game

import com.hibiki.app.levels.RoomCatalog
import com.hibiki.app.physics.AimPreview
import com.hibiki.app.physics.PhysicsEngine
import com.hibiki.app.physics.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class GameReducerTest {

    private val room1 = RoomCatalog.roomById(1)

    @Test
    fun dragSmallerThanDeadZoneCancelsCleanlyWithoutFiringOrLosingGhost() {
        val existingGhost = AimPreview(
            launchStart = room1.spawn,
            firstImpact = Vec2(500f, 100f),
            postBounceEnd = Vec2(500f, 380f),
        )
        val initial = GameReducer.loadRoom(room1).copy(ghostPreview = existingGhost)

        val started = GameReducer.onDragStart(initial, Vec2(500f, 900f))
        assertTrue(started.state.phase is PlayPhase.Aiming)

        // 10px drag (< 18px cancelRadiusPx)
        val moved = GameReducer.onDragMove(started.state, Vec2(506f, 908f), cancelRadiusPx = 18f)
        val aiming = moved.state.phase as PlayPhase.Aiming
        assertNull(aiming.angleRad)
        assertNull(aiming.preview)
        assertFalse(moved.aimTick)

        val ended = GameReducer.onDragEnd(moved.state)
        assertEquals(PlayPhase.Idle, ended.state.phase)
        assertEquals(existingGhost, ended.state.ghostPreview)
        assertTrue(ended.events.isEmpty())
    }

    @Test
    fun validPullBackAimsOppositeToDragAndEmitsFineVernierAimTicks() {
        val initial = GameReducer.loadRoom(room1)
        val anchor = Vec2(500f, 800f)
        val started = GameReducer.onDragStart(initial, anchor)

        // Pull down-right (+100, +100) -> launch direction is up-left (-100, -100)
        val firstPull = GameReducer.onDragMove(started.state, anchor + Vec2(100f, 100f), cancelRadiusPx = 18f)
        val firstAiming = firstPull.state.phase as PlayPhase.Aiming
        val firstAngle = firstAiming.angleRad
        assertNotNull(firstAngle)
        assertNotNull(firstAiming.preview)
        assertTrue(firstAiming.preview!!.firstImpact.x < room1.spawn.x)
        assertTrue(firstAiming.preview!!.firstImpact.y < room1.spawn.y)

        // Small lateral 1dp micro-adjustment must produce a fine (< 0.5 deg) rotation
        val startAngleDeg = Math.toDegrees(firstAngle!!.toDouble())
        val tinyNudge = GameReducer.onDragMove(
            firstPull.state,
            anchor + Vec2(100.7f, 99.3f),
            cancelRadiusPx = 18f,
        )
        val nudgeAngleDeg = Math.toDegrees((tinyNudge.state.phase as PlayPhase.Aiming).angleRad!!.toDouble())
        val nudgeDeltaDeg = kotlin.math.abs(nudgeAngleDeg - startAngleDeg)
        assertTrue("Expected fine vernier nudge < 0.5 deg, got $nudgeDeltaDeg", nudgeDeltaDeg in 0.05..0.5)

        // Sweeping steadily past 2.0 deg must trigger an aim tick
        var current = tinyNudge.state
        var sawTick = false
        for (step in 1..20) {
            val res = GameReducer.onDragMove(
                current,
                anchor + Vec2(100.7f - step * 3f, 99.3f + step * 3f),
                cancelRadiusPx = 18f,
            )
            current = res.state
            if (res.aimTick) sawTick = true
        }
        assertTrue("Expected aimTick when sweeping past 2.0 deg bucket", sawTick)
    }

    @Test
    fun vernierGearingMovesSlowerForMicroAdjustmentsThanFastSweeps() {
        val initial = GameReducer.loadRoom(room1)
        val anchor = Vec2(500f, 800f)
        // Use Pixel-like density (3px/dp -> cancelRadiusPx = 54f)
        val cancelPx = 54f
        val start = GameReducer.onDragMove(
            GameReducer.onDragStart(initial, anchor).state,
            anchor + Vec2(0f, 150f), // 50dp straight down -> launch straight up (-90 deg)
            cancelRadiusPx = cancelPx,
        )
        val baseAngle = (start.state.phase as PlayPhase.Aiming).angleRad!!

        // 15dp total lateral travel in tiny 0.75dp slow steps (fine adjustment)
        var slowState = start.state
        for (i in 1..20) {
            slowState = GameReducer.onDragMove(
                slowState,
                anchor + Vec2(i * 2.25f, 150f),
                cancelRadiusPx = cancelPx,
            ).state
        }
        val slowDeltaDeg = kotlin.math.abs(
            Math.toDegrees(((slowState.phase as PlayPhase.Aiming).angleRad!! - baseAngle).toDouble()),
        )

        // Same 15dp total lateral travel in 3 brisk 5dp steps (coarse sweep)
        var fastState = start.state
        fastState = GameReducer.onDragMove(fastState, anchor + Vec2(15f, 150f), cancelRadiusPx = cancelPx).state
        fastState = GameReducer.onDragMove(fastState, anchor + Vec2(30f, 150f), cancelRadiusPx = cancelPx).state
        fastState = GameReducer.onDragMove(fastState, anchor + Vec2(45f, 150f), cancelRadiusPx = cancelPx).state
        val fastDeltaDeg = kotlin.math.abs(
            Math.toDegrees(((fastState.phase as PlayPhase.Aiming).angleRad!! - baseAngle).toDouble()),
        )

        assertTrue("Slow 15dp adjustment should stay fine (3..6 deg), got $slowDeltaDeg", slowDeltaDeg in 3.0..6.0)
        assertTrue(
            "Fast sweep ($fastDeltaDeg deg) should turn >2.5x faster than slow micro-adjust ($slowDeltaDeg deg)",
            fastDeltaDeg > slowDeltaDeg * 2.5,
        )
    }

    @Test
    fun tapMidFlightAbortsImmediatelyIntoSmoothReset() {
        val initial = GameReducer.loadRoom(room1)
        val anchor = Vec2(500f, 800f)
        val started = GameReducer.onDragStart(initial, anchor)
        // Pull down-right to shoot diagonally so it stays in flight
        val aimed = GameReducer.onDragMove(started.state, anchor + Vec2(80f, 140f), cancelRadiusPx = 18f)
        val launched = GameReducer.onDragEnd(aimed.state)
        assertTrue(launched.state.phase is PlayPhase.InFlight)
        assertNotNull(launched.state.ghostPreview)

        // Advance slightly into flight
        val flying = GameReducer.onFrame(launched.state, 0.04f)
        assertTrue(flying.state.phase is PlayPhase.InFlight)

        // Tap mid-flight -> aborts immediately into Resetting
        val aborted = GameReducer.onDragStart(flying.state, Vec2(300f, 700f))
        assertTrue(aborted.state.phase is PlayPhase.Resetting)

        // Advance 0.22f sec (in <= 0.05f steps) -> returns to Idle
        var current = aborted.state
        repeat(5) {
            current = GameReducer.onFrame(current, 0.044f).state
        }
        assertEquals(PlayPhase.Idle, current.phase)
    }

    @Test
    fun clearingRoomEmitsRoomClearedIdAndAutoAdvancesAfter950msOrImmediateTap() {
        val initial = GameReducer.loadRoom(room1)
        val anchor = Vec2(500f, 800f)
        val started = GameReducer.onDragStart(initial, anchor)
        // Pull straight down -> launches straight up (-PI/2) through all 3 chimes in Room 1
        val aimed = GameReducer.onDragMove(started.state, anchor + Vec2(0f, 150f), cancelRadiusPx = 18f)
        val launched = GameReducer.onDragEnd(aimed.state)

        var state = launched.state
        var clearedEventRoomId: Int? = null
        var steps = 0
        while (state.phase !is PlayPhase.Cleared && steps < 300) {
            val res = GameReducer.onFrame(state, 0.02f)
            if (res.roomClearedId != null) {
                clearedEventRoomId = res.roomClearedId
            }
            state = res.state
            steps++
        }

        assertTrue("Room 1 should clear on vertical shot", state.phase is PlayPhase.Cleared)
        assertEquals(1, clearedEventRoomId)

        // Tapping during Cleared immediately triggers advanceToNextRoom
        val tapped = GameReducer.onDragStart(state, Vec2(400f, 600f))
        assertTrue(tapped.advanceToNextRoom)

        // Auto-advances after 0.95f sec
        var autoState = state
        var autoAdvanced = false
        repeat(20) {
            val res = GameReducer.onFrame(autoState, 0.05f)
            autoState = res.state
            if (res.advanceToNextRoom) {
                autoAdvanced = true
            }
        }
        assertTrue(autoAdvanced)
    }

    @Test
    fun animationActiveFlagIsFalseWhenIdleOrAimingWithoutRipples() {
        val idle = GameReducer.loadRoom(room1)
        assertFalse(idle.isAnimationActive)

        val anchor = Vec2(500f, 800f)
        val aimingDeadzone = GameReducer.onDragStart(idle, anchor)
        assertTrue(aimingDeadzone.state.phase is PlayPhase.Aiming)
        assertFalse(aimingDeadzone.state.isAnimationActive)

        val aimingActive = GameReducer.onDragMove(
            aimingDeadzone.state,
            anchor + Vec2(0f, 150f),
            cancelRadiusPx = 18f,
        )
        assertTrue(aimingActive.state.phase is PlayPhase.Aiming)
        assertNotNull((aimingActive.state.phase as PlayPhase.Aiming).preview)
        assertFalse(aimingActive.state.isAnimationActive)

        val launched = GameReducer.onDragEnd(aimingActive.state)
        assertTrue(launched.state.phase is PlayPhase.InFlight)
        assertTrue(launched.state.isAnimationActive)

        val resetting = GameReducer.onDragStart(launched.state, anchor)
        assertTrue(resetting.state.phase is PlayPhase.Resetting)
        assertTrue(resetting.state.isAnimationActive)

        val cleared = idle.copy(phase = PlayPhase.Cleared(elapsedSec = 0f))
        assertTrue(cleared.isAnimationActive)

        // Cancel back to Idle without ripples -> animation inactive
        val cancelled = GameReducer.onDragEnd(aimingDeadzone.state)
        assertEquals(PlayPhase.Idle, cancelled.state.phase)
        assertFalse(cancelled.state.isAnimationActive)

        // Active ripple keeps animation active during Idle or Aiming until ripples expire
        val ripple = Ripple(pos = Vec2(260f, 500f), ageSec = 0f, maxAgeSec = 0.25f, kind = RippleKind.WALL)
        val withRipple = idle.copy(ripples = listOf(ripple))
        assertTrue(withRipple.isAnimationActive)

        val aimingWithRipple = aimingActive.state.copy(ripples = listOf(ripple))
        assertTrue(aimingWithRipple.isAnimationActive)

        // Advance past ripple maxAgeSec
        var afterRipples = withRipple
        repeat(6) {
            afterRipples = GameReducer.onFrame(afterRipples, 0.05f).state
        }
        assertTrue(afterRipples.ripples.isEmpty())
        assertFalse(afterRipples.isAnimationActive)
    }

    @Test
    fun rippleBufferCapsAtEightConcurrentRipples() {
        // Seed 7 long-lived ripples, then fire into the Room 1 corridor walls so multiple bounces occur
        val seededRipples = (1..7).map { i ->
            Ripple(
                pos = Vec2(100f * i, 200f),
                ageSec = 0.01f * i,
                maxAgeSec = 5.0f,
                kind = RippleKind.WALL,
            )
        }
        val oldestSeeded = seededRipples.first()
        val startPuck = PhysicsEngine.initialState(room1, -0.95f)
        var state = GameReducer.loadRoom(room1).copy(
            phase = PlayPhase.InFlight(puck = startPuck, trail = listOf(room1.spawn)),
            ripples = seededRipples,
        )

        var maxObserved = state.ripples.size
        var totalEvents = 0
        repeat(60) {
            val res = GameReducer.onFrame(state, 0.04f)
            state = res.state
            totalEvents += res.events.count { it !is com.hibiki.app.physics.PhysicsEvent.GatePass }
            assertTrue("Ripple count ${state.ripples.size} exceeded cap of 8", state.ripples.size <= 8)
            if (state.ripples.size > maxObserved) {
                maxObserved = state.ripples.size
            }
        }
        assertTrue("Expected multiple bounce/chime events, got $totalEvents", totalEvents >= 3)
        assertEquals(8, maxObserved)
        assertFalse(
            "Oldest seeded ripple should be evicted when buffer exceeds 8",
            state.ripples.any { it.pos == oldestSeeded.pos },
        )
    }

    @Test
    fun frameStepClampsLargeDtAndIgnoresInvalidDt() {
        val cleared = GameReducer.loadRoom(room1).copy(phase = PlayPhase.Cleared(elapsedSec = 0f))

        val nanResult = GameReducer.onFrame(cleared, Float.NaN)
        assertEquals(0f, (nanResult.state.phase as PlayPhase.Cleared).elapsedSec)

        val zeroResult = GameReducer.onFrame(cleared, 0f)
        assertEquals(0f, (zeroResult.state.phase as PlayPhase.Cleared).elapsedSec)

        val spiked = GameReducer.onFrame(cleared, 2.0f)
        assertEquals(0.05f, (spiked.state.phase as PlayPhase.Cleared).elapsedSec, 1e-6f)
        assertFalse(spiked.advanceToNextRoom)
    }
}

package com.hibiki.app.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.hibiki.app.physics.AimPreview
import com.hibiki.app.physics.ChimeTarget
import com.hibiki.app.physics.OneWayGate
import com.hibiki.app.physics.PhysicsConstants
import com.hibiki.app.physics.PortalPair
import com.hibiki.app.physics.StoneBumper
import com.hibiki.app.physics.SwitchTrigger
import com.hibiki.app.physics.ToggleWall
import com.hibiki.app.physics.Vec2
import com.hibiki.app.ui.shaders.HibikiShaders
import com.hibiki.app.ui.theme.HibikiPalette
import com.hibiki.app.ui.theme.LocalHibikiPalette
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val PORTAL_TRAIL_BREAK_DIST = 120f
private const val AIM_CANCEL_RADIUS_DP = 18f

private data class PlayfieldViewport(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float,
    val playWidth: Float,
    val playHeight: Float,
) {
    fun toScreen(world: Vec2): Offset = Offset(
        x = offsetX + world.x * scale,
        y = offsetY + world.y * scale,
    )
}

private class CanvasDrawCache {
    var lastScale: Float = -1f
    var ghostDash: PathEffect? = null
    var aimDash: PathEffect? = null
    var stubDash: PathEffect? = null
    var openToggleDash: PathEffect? = null
    val scratchPath = Path()

    fun ensureScale(scale: Float) {
        if (abs(scale - lastScale) < 1e-4f) return
        lastScale = scale
        ghostDash = PathEffect.dashPathEffect(floatArrayOf(10f * scale, 10f * scale), 0f)
        aimDash = PathEffect.dashPathEffect(floatArrayOf(14f * scale, 10f * scale), 0f)
        stubDash = PathEffect.dashPathEffect(floatArrayOf(9f * scale, 9f * scale), 0f)
        openToggleDash = PathEffect.dashPathEffect(floatArrayOf(12f * scale, 12f * scale), 0f)
    }
}

@Composable
fun HibikiCanvas(
    state: GameUiState,
    tiltProvider: () -> Vec2,
    onDragStart: (Vec2) -> Unit,
    onDragMove: (Vec2, Float) -> Unit,
    onDragEnd: () -> Unit,
    onFrame: (Float) -> Unit,
    modifier: Modifier = Modifier,
    paused: Boolean = false,
) {
    val palette = LocalHibikiPalette.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeDrawing = WindowInsets.safeDrawing

    val safeLeftPx = safeDrawing.getLeft(density, layoutDirection).toFloat()
    val safeRightPx = safeDrawing.getRight(density, layoutDirection).toFloat()
    val safeTopPx = safeDrawing.getTop(density).toFloat()
    val safeBottomPx = safeDrawing.getBottom(density).toFloat()

    val cancelRadiusPx = with(density) { AIM_CANCEL_RADIUS_DP.dp.toPx() }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentCancelRadiusPx by rememberUpdatedState(cancelRadiusPx)
    val currentOnFrame by rememberUpdatedState(onFrame)

    val paperShader = remember { HibikiShaders.createPaperInkShader() }
    val paperBrush = remember(paperShader) { paperShader?.let(::ShaderBrush) }
    val rippleShader = remember { HibikiShaders.createRippleShader() }
    val rippleBrush = remember(rippleShader) { rippleShader?.let(::ShaderBrush) }
    val drawCache = remember { CanvasDrawCache() }

    // LTPO 120Hz frame pacing: runs ONLY while aiming, in flight, resetting, clearing, or rippling.
    LaunchedEffect(state.isAnimationActive && !paused) {
        if (!state.isAnimationActive || paused) return@LaunchedEffect
        var lastFrameNanos = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { frameNanos ->
                val dtSec = (frameNanos - lastFrameNanos).coerceAtLeast(0L) / 1_000_000_000f
                lastFrameNanos = frameNanos
                if (dtSec > 0f) {
                    currentOnFrame(dtSec)
                }
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    down.consume()
                    val pointerId = down.id
                    val startPos = Vec2(down.position.x, down.position.y)
                    currentOnDragStart(startPos)
                    var cancelOnExit = true

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
                                if (!change.isConsumed) {
                                    change.consume()
                                    cancelOnExit = false
                                    currentOnDragEnd()
                                }
                                break
                            }
                            if (change.positionChanged() && !change.isConsumed) {
                                change.consume()
                                currentOnDragMove(
                                    Vec2(change.position.x, change.position.y),
                                    currentCancelRadiusPx,
                                )
                            }
                        }
                    } finally {
                        if (cancelOnExit) {
                            // Retract into dead zone so system cancel or coroutine exit never launches.
                            currentOnDragMove(startPos, currentCancelRadiusPx)
                            currentOnDragEnd()
                        }
                    }
                }
            },
    ) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val tilt = tiltProvider()
        val viewport = computeViewport(
            canvasSize = size,
            safeLeftPx = safeLeftPx,
            safeRightPx = safeRightPx,
            safeTopPx = safeTopPx,
            safeBottomPx = safeBottomPx,
        )
        drawCache.ensureScale(viewport.scale)

        val playTopLeft = Offset(viewport.offsetX, viewport.offsetY)
        val playSize = Size(viewport.playWidth, viewport.playHeight)
        val playCornerRadiusPx = 3.dp.toPx()

        // 1. Paper / Sumi background surface + playfield inset & frame
        if (
            paperShader != null &&
            paperBrush != null &&
            HibikiShaders.updatePaperInkShader(
                shader = paperShader,
                canvasSize = size,
                playfieldTopLeft = playTopLeft,
                playfieldSize = playSize,
                playfieldCornerRadiusPx = playCornerRadiusPx,
                tilt = tilt,
                palette = palette,
            )
        ) {
            drawRect(brush = paperBrush)
        } else {
            drawRect(color = palette.background)
            drawRoundRect(
                color = palette.playfield,
                topLeft = playTopLeft,
                size = playSize,
                cornerRadius = CornerRadius(playCornerRadiusPx),
            )
        }
        drawRoundRect(
            color = palette.playfieldBorder,
            topLeft = playTopLeft,
            size = playSize,
            cornerRadius = CornerRadius(playCornerRadiusPx),
            style = Stroke(width = 1.25.dp.toPx()),
        )

        // 2. Ink-in-water ripple overlay
        if (state.ripples.isNotEmpty()) {
            if (
                rippleShader != null &&
                rippleBrush != null &&
                HibikiShaders.updateRippleShader(
                    shader = rippleShader,
                    scale = viewport.scale,
                    offsetX = viewport.offsetX,
                    offsetY = viewport.offsetY,
                    ripples = state.ripples,
                    palette = palette,
                )
            ) {
                drawRect(brush = rippleBrush)
            } else {
                drawRipplesFallback(
                    ripples = state.ripples,
                    viewport = viewport,
                    palette = palette,
                )
            }
        }

        // 3. Previous-shot ghost trace
        state.ghostPreview?.let { ghost ->
            drawGhostPreview(
                preview = ghost,
                viewport = viewport,
                palette = palette,
                cache = drawCache,
            )
        }

        // 4. Active pull-back bowstring indicator & aim guide
        val aimingPhase = state.phase as? PlayPhase.Aiming
        if (aimingPhase != null) {
            drawPullBackIndicator(
                phase = aimingPhase,
                cancelRadiusPx = cancelRadiusPx,
                palette = palette,
            )
            aimingPhase.preview?.let { preview ->
                drawActiveAimPreview(
                    preview = preview,
                    viewport = viewport,
                    palette = palette,
                    cache = drawCache,
                )
            }
        }

        // 5. Room elements
        val room = state.room
        val activePuck = (state.phase as? PlayPhase.InFlight)?.puck
        val hitChimeIds: Set<String> = when (state.phase) {
            is PlayPhase.InFlight -> state.phase.puck.hitChimeIds
            is PlayPhase.Cleared -> room.chimes.mapTo(HashSet()) { it.id }
            else -> emptySet()
        }
        val solidToggleWallIds: Set<String> = activePuck?.solidToggleWallIds
            ?: room.toggleWalls.filter { it.initiallySolid }.mapTo(HashSet()) { it.id }
        val toggledSwitchIds: Set<String> = activePuck?.toggledSwitchIds ?: emptySet()

        for (toggleWall in room.toggleWalls) {
            drawToggleWall(
                wall = toggleWall,
                isSolid = toggleWall.id in solidToggleWallIds,
                viewport = viewport,
                palette = palette,
                cache = drawCache,
            )
        }

        for (gate in room.gates) {
            drawBambooGate(
                gate = gate,
                viewport = viewport,
                palette = palette,
                scratchPath = drawCache.scratchPath,
            )
        }

        val wallStrokePx = 10f * viewport.scale
        for (wall in room.walls) {
            drawLine(
                color = palette.ink,
                start = viewport.toScreen(wall.a),
                end = viewport.toScreen(wall.b),
                strokeWidth = wallStrokePx,
                cap = StrokeCap.Round,
            )
        }

        val switchPulse = activePuck?.elapsed ?: 0f
        for (sw in room.switches) {
            drawSwitchTrigger(
                sw = sw,
                isTriggered = sw.id in toggledSwitchIds,
                elapsedSec = switchPulse,
                viewport = viewport,
                palette = palette,
                scratchPath = drawCache.scratchPath,
            )
        }

        val showPortalPairIndex = room.portals.size > 1
        room.portals.forEachIndexed { index, pair ->
            val pairColor = if (index % 2 == 0) palette.portalIndigo else palette.portalVermilion
            val inCooldown = activePuck?.portalCooldownId == pair.id
            drawPortalPair(
                pair = pair,
                color = pairColor,
                inCooldown = inCooldown,
                pairIndex = if (showPortalPairIndex) index else -1,
                viewport = viewport,
            )
        }

        for (stone in room.stones) {
            drawStoneBumper(
                stone = stone,
                tilt = tilt,
                viewport = viewport,
                palette = palette,
            )
        }

        for (chime in room.chimes) {
            drawChimeRing(
                chime = chime,
                isLit = chime.id in hitChimeIds,
                tilt = tilt,
                viewport = viewport,
                palette = palette,
            )
        }

        // 6. Fading vermilion ink trail + vermilion hanko stamp puck
        if (state.phase is PlayPhase.InFlight) {
            drawInkTrail(
                trail = state.phase.trail,
                viewport = viewport,
                palette = palette,
            )
        }

        drawPuck(
            state = state,
            tilt = tilt,
            viewport = viewport,
            palette = palette,
        )
    }
}

private fun DrawScope.computeViewport(
    canvasSize: Size,
    safeLeftPx: Float,
    safeRightPx: Float,
    safeTopPx: Float,
    safeBottomPx: Float,
): PlayfieldViewport {
    val horizontalPad = 16.dp.toPx()
    val topPad = max(safeTopPx + 56.dp.toPx(), canvasSize.height * 0.085f)
    val bottomPad = min(safeBottomPx + 84.dp.toPx(), canvasSize.height * 0.18f)
        .coerceAtLeast(safeBottomPx + 8.dp.toPx())

    val availW = (canvasSize.width - safeLeftPx - safeRightPx - horizontalPad * 2f).coerceAtLeast(1f)
    val availH = (canvasSize.height - topPad - bottomPad).coerceAtLeast(1f)
    val scale = min(availW / PhysicsConstants.WORLD_WIDTH, availH / PhysicsConstants.WORLD_HEIGHT)
    val playW = PhysicsConstants.WORLD_WIDTH * scale
    val playH = PhysicsConstants.WORLD_HEIGHT * scale
    val offsetX = safeLeftPx + horizontalPad + (availW - playW) * 0.5f
    val offsetY = topPad + (availH - playH) * 0.28f

    return PlayfieldViewport(
        scale = scale,
        offsetX = offsetX,
        offsetY = offsetY,
        playWidth = playW,
        playHeight = playH,
    )
}

private fun DrawScope.drawRipplesFallback(
    ripples: List<Ripple>,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
) {
    val scale = viewport.scale
    for (ripple in ripples) {
        val p = (ripple.ageSec / ripple.maxAgeSec.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
        val inv = 1f - p
        val eased = 1f - inv * inv * inv
        val attack = (p / 0.06f).coerceIn(0f, 1f)
        val decay = inv * inv * attack

        val (maxRadiusUnits, maxAlpha, tint) = when (ripple.kind) {
            RippleKind.WALL -> Triple(95f, 0.30f, palette.ink)
            RippleKind.STONE -> Triple(120f, 0.36f, palette.ink)
            RippleKind.CHIME -> Triple(180f, 0.52f, palette.chimeLitGold)
            RippleKind.PORTAL -> Triple(150f, 0.48f, palette.portalIndigo)
            RippleKind.CLEAR -> Triple(420f, 0.44f, palette.chimeLitGold)
        }

        val center = viewport.toScreen(ripple.pos)
        val radius1 = maxRadiusUnits * scale * eased
        val width1 = (6f + 10f * p) * scale
        val alpha1 = (decay * maxAlpha).coerceIn(0f, 1f)
        if (radius1 > 0.5f && alpha1 > 0.005f) {
            drawCircle(
                color = tint.copy(alpha = alpha1),
                radius = radius1,
                center = center,
                style = Stroke(width = width1),
            )
            val radius2 = radius1 * 0.62f
            drawCircle(
                color = tint.copy(alpha = alpha1 * 0.45f),
                radius = radius2,
                center = center,
                style = Stroke(width = width1 * 0.72f),
            )
        }
    }
}

private fun DrawScope.drawGhostPreview(
    preview: AimPreview,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
    cache: CanvasDrawCache,
) {
    val start = viewport.toScreen(preview.launchStart)
    val impact = viewport.toScreen(preview.firstImpact)
    val scale = viewport.scale

    drawLine(
        color = palette.ghost.copy(alpha = 0.50f),
        start = start,
        end = impact,
        strokeWidth = 2.4f * scale,
        cap = StrokeCap.Round,
        pathEffect = cache.ghostDash,
    )
    drawCircle(
        color = palette.ghost.copy(alpha = 0.45f),
        radius = 5.5f * scale,
        center = impact,
        style = Stroke(width = 1.6f * scale),
    )
    preview.postBounceEnd?.let { stubEnd ->
        drawLine(
            color = palette.ghost.copy(alpha = 0.32f),
            start = impact,
            end = viewport.toScreen(stubEnd),
            strokeWidth = 2.0f * scale,
            cap = StrokeCap.Round,
            pathEffect = cache.stubDash,
        )
    }
}

private fun DrawScope.drawPullBackIndicator(
    phase: PlayPhase.Aiming,
    cancelRadiusPx: Float,
    palette: HibikiPalette,
) {
    val anchor = Offset(phase.dragStartPx.x, phase.dragStartPx.y)
    val current = Offset(phase.dragCurrentPx.x, phase.dragCurrentPx.y)
    val active = phase.angleRad != null
    val ringColor = if (active) palette.vermilion.copy(alpha = 0.24f) else palette.inkMuted.copy(alpha = 0.18f)

    drawCircle(
        color = ringColor,
        radius = cancelRadiusPx,
        center = anchor,
        style = Stroke(width = 1.1.dp.toPx()),
    )
    if (active) {
        drawLine(
            color = palette.vermilion.copy(alpha = 0.22f),
            start = anchor,
            end = current,
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = palette.vermilion.copy(alpha = 0.36f),
            radius = 3.5.dp.toPx(),
            center = current,
        )
    } else {
        drawCircle(
            color = palette.inkMuted.copy(alpha = 0.28f),
            radius = 2.5.dp.toPx(),
            center = current,
        )
    }
}

private fun DrawScope.drawActiveAimPreview(
    preview: AimPreview,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
    cache: CanvasDrawCache,
) {
    val start = viewport.toScreen(preview.launchStart)
    val impact = viewport.toScreen(preview.firstImpact)
    val scale = viewport.scale

    drawLine(
        color = palette.vermilion.copy(alpha = 0.88f),
        start = start,
        end = impact,
        strokeWidth = 3.2f * scale,
        cap = StrokeCap.Round,
        pathEffect = cache.aimDash,
    )
    drawCircle(
        color = palette.vermilion.copy(alpha = 0.82f),
        radius = 10f * scale,
        center = impact,
        style = Stroke(width = 2.5f * scale),
    )
    drawCircle(
        color = palette.vermilion.copy(alpha = 0.85f),
        radius = 3.2f * scale,
        center = impact,
    )
    preview.postBounceEnd?.let { stubEnd ->
        drawLine(
            color = palette.vermilion.copy(alpha = 0.56f),
            start = impact,
            end = viewport.toScreen(stubEnd),
            strokeWidth = 2.6f * scale,
            cap = StrokeCap.Round,
            pathEffect = cache.stubDash,
        )
    }
}

private fun DrawScope.drawToggleWall(
    wall: ToggleWall,
    isSolid: Boolean,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
    cache: CanvasDrawCache,
) {
    val a = viewport.toScreen(wall.a)
    val b = viewport.toScreen(wall.b)
    val scale = viewport.scale

    if (isSolid) {
        drawLine(
            color = palette.ink,
            start = a,
            end = b,
            strokeWidth = 10f * scale,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = palette.switchAccent,
            start = a,
            end = b,
            strokeWidth = 3.2f * scale,
            cap = StrokeCap.Round,
        )
        drawCircle(color = palette.switchAccent, radius = 5f * scale, center = a)
        drawCircle(color = palette.switchAccent, radius = 5f * scale, center = b)
    } else {
        drawLine(
            color = palette.switchAccent.copy(alpha = 0.62f),
            start = a,
            end = b,
            strokeWidth = 3.2f * scale,
            cap = StrokeCap.Round,
            pathEffect = cache.openToggleDash,
        )
        drawCircle(
            color = palette.switchAccent.copy(alpha = 0.68f),
            radius = 5f * scale,
            center = a,
            style = Stroke(width = 2f * scale),
        )
        drawCircle(
            color = palette.switchAccent.copy(alpha = 0.68f),
            radius = 5f * scale,
            center = b,
            style = Stroke(width = 2f * scale),
        )
    }
}

private fun DrawScope.drawBambooGate(
    gate: OneWayGate,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
    scratchPath: Path,
) {
    val seg = gate.b - gate.a
    val segLen = seg.length()
    if (segLen < 1e-3f) return

    val tangent = seg / segLen
    val passDir = gate.passNormal.normalized()
    val scale = viewport.scale

    val aScreen = viewport.toScreen(gate.a)
    val bScreen = viewport.toScreen(gate.b)

    // Solid rebound backing along the pass-side face (blocks return travel)
    val backOffset = Offset(passDir.x * 4f * scale, passDir.y * 4f * scale)
    drawLine(
        color = palette.ink.copy(alpha = 0.82f),
        start = aScreen + backOffset,
        end = bScreen + backOffset,
        strokeWidth = 4.2f * scale,
        cap = StrokeCap.Round,
    )

    // Main muted bamboo rail
    drawLine(
        color = palette.bambooGate,
        start = aScreen,
        end = bScreen,
        strokeWidth = 5.5f * scale,
        cap = StrokeCap.Round,
    )

    // Directional chevrons showing allowed passNormal direction
    val chevronCount = if (segLen >= 340f) 3 else 2
    val wing = 11f * scale
    val tipAdvance = 12f * scale
    val baseRetreat = -3f * scale
    val stroke = Stroke(width = 2.6f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)

    for (i in 1..chevronCount) {
        val frac = i.toFloat() / (chevronCount + 1).toFloat()
        val centerWorld = gate.a + seg * frac
        val c = viewport.toScreen(centerWorld)
        val tip = Offset(c.x + passDir.x * tipAdvance, c.y + passDir.y * tipAdvance)
        val left = Offset(
            c.x + passDir.x * baseRetreat - tangent.x * wing,
            c.y + passDir.y * baseRetreat - tangent.y * wing,
        )
        val right = Offset(
            c.x + passDir.x * baseRetreat + tangent.x * wing,
            c.y + passDir.y * baseRetreat + tangent.y * wing,
        )
        scratchPath.reset()
        scratchPath.moveTo(left.x, left.y)
        scratchPath.lineTo(tip.x, tip.y)
        scratchPath.lineTo(right.x, right.y)
        drawPath(
            path = scratchPath,
            color = palette.bambooGate,
            style = stroke,
        )
    }
}

private fun DrawScope.drawSwitchTrigger(
    sw: SwitchTrigger,
    isTriggered: Boolean,
    elapsedSec: Float,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
    scratchPath: Path,
) {
    val center = viewport.toScreen(sw.center)
    val scale = viewport.scale
    val r = PhysicsConstants.SWITCH_RADIUS * scale

    if (isTriggered) {
        val pulse = 0.5f + 0.5f * sin(elapsedSec * 7f)
        drawCircle(
            color = palette.switchAccent.copy(alpha = 0.14f + 0.08f * pulse),
            radius = r * (1.28f + 0.08f * pulse),
            center = center,
        )
    }

    drawCircle(
        color = palette.switchAccent.copy(alpha = if (isTriggered) 0.95f else 0.78f),
        radius = r,
        center = center,
        style = Stroke(width = (if (isTriggered) 3.8f else 3.0f) * scale),
    )

    // Inner rotated seal diamond
    val d = r * 0.44f
    scratchPath.reset()
    scratchPath.moveTo(center.x, center.y - d)
    scratchPath.lineTo(center.x + d, center.y)
    scratchPath.lineTo(center.x, center.y + d)
    scratchPath.lineTo(center.x - d, center.y)
    scratchPath.close()

    if (isTriggered) {
        drawPath(
            path = scratchPath,
            color = palette.switchAccent.copy(alpha = 0.42f),
        )
    }
    drawPath(
        path = scratchPath,
        color = palette.switchAccent,
        style = Stroke(width = 2.2f * scale, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawPortalPair(
    pair: PortalPair,
    color: Color,
    inCooldown: Boolean,
    pairIndex: Int,
    viewport: PlayfieldViewport,
) {
    drawSinglePortal(
        centerWorld = pair.a,
        color = color,
        inCooldown = inCooldown,
        pairIndex = pairIndex,
        viewport = viewport,
    )
    drawSinglePortal(
        centerWorld = pair.b,
        color = color,
        inCooldown = inCooldown,
        pairIndex = pairIndex,
        viewport = viewport,
    )
}

private fun DrawScope.drawSinglePortal(
    centerWorld: Vec2,
    color: Color,
    inCooldown: Boolean,
    pairIndex: Int,
    viewport: PlayfieldViewport,
) {
    val center = viewport.toScreen(centerWorld)
    val scale = viewport.scale
    val r = PhysicsConstants.PORTAL_RADIUS * scale
    val alpha = if (inCooldown) 0.50f else 0.90f

    drawCircle(
        color = color.copy(alpha = alpha * 0.10f),
        radius = r,
        center = center,
    )
    drawCircle(
        color = color.copy(alpha = alpha),
        radius = r,
        center = center,
        style = Stroke(width = 3.5f * scale),
    )
    drawCircle(
        color = color.copy(alpha = alpha * 0.65f),
        radius = r * 0.62f,
        center = center,
        style = Stroke(width = 2.0f * scale),
    )
    drawCircle(
        color = color.copy(alpha = alpha * 0.85f),
        radius = 4.5f * scale,
        center = center,
    )

    // Subtle pair-count seal dots so multiple portal pairs remain distinct in monochrome
    if (pairIndex >= 0) {
        val dotCount = (pairIndex % 3) + 1
        val dotRadius = 2.2f * scale
        val arcSpan = 0.42f
        val startAngle = -Math.PI.toFloat() / 2f - ((dotCount - 1) * arcSpan * 0.5f)
        for (i in 0 until dotCount) {
            val angle = startAngle + i * arcSpan
            val dotCenter = Offset(
                x = center.x + cos(angle) * (r * 0.81f),
                y = center.y + sin(angle) * (r * 0.81f),
            )
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = dotRadius,
                center = dotCenter,
            )
        }
    }
}

private fun DrawScope.drawStoneBumper(
    stone: StoneBumper,
    tilt: Vec2,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
) {
    val center = viewport.toScreen(stone.center)
    val scale = viewport.scale
    val r = stone.radius * scale

    // Soft cast shadow shifted opposite to the top-left / gyroscope light direction
    val shadowShift = Offset(-tilt.x * 3.dp.toPx(), -tilt.y * 3.dp.toPx())
    val shadowCenter = center + shadowShift
    drawCircle(
        color = palette.stoneShadow.copy(alpha = palette.stoneShadow.alpha * 0.45f),
        radius = r * 1.04f,
        center = shadowCenter,
    )
    drawCircle(
        color = palette.stoneShadow,
        radius = r * 0.99f,
        center = shadowCenter,
    )

    // Smooth ceramic stone body
    drawCircle(
        color = palette.stoneFill,
        radius = r,
        center = center,
    )

    // Subtle ceramic glaze highlight shifted toward tilt
    val sheenCenter = center + Offset(tilt.x * r * 0.36f, tilt.y * r * 0.36f)
    val sheenColor = if (palette.isDark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.28f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(sheenColor, Color.Transparent),
            center = sheenCenter,
            radius = (r * 1.25f).coerceAtLeast(0.5f),
        ),
        radius = r,
        center = center,
    )

    // Crisp ink contour
    drawCircle(
        color = palette.ink,
        radius = r,
        center = center,
        style = Stroke(width = 4.4f * scale),
    )
}

private fun DrawScope.drawChimeRing(
    chime: ChimeTarget,
    isLit: Boolean,
    tilt: Vec2,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
) {
    val center = viewport.toScreen(chime.center)
    val scale = viewport.scale
    val r = PhysicsConstants.CHIME_RADIUS * scale
    val baseColor = if (isLit) palette.chimeLitGold else palette.chimeBrass

    if (isLit) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.chimeLitGold.copy(alpha = 0.38f),
                    palette.chimeLitGold.copy(alpha = 0.10f),
                    Color.Transparent,
                ),
                center = center,
                radius = (r * 1.9f).coerceAtLeast(0.5f),
            ),
            radius = r * 1.9f,
            center = center,
        )
        drawCircle(
            color = palette.chimeLitGold.copy(alpha = 0.16f),
            radius = r,
            center = center,
        )
    }

    // Gyroscope-reactive specular brass sheen across the ring
    val sheenCenter = center + Offset(tilt.x * r * 0.45f, tilt.y * r * 0.45f)
    val highlight = if (isLit) {
        Color(0xFFFFF4D6).copy(alpha = 0.95f)
    } else if (palette.isDark) {
        Color(0xFFFFEBC2).copy(alpha = 0.85f)
    } else {
        Color(0xFFFFF1CE).copy(alpha = 0.80f)
    }
    val brassBrush = Brush.radialGradient(
        colors = listOf(highlight, baseColor, baseColor.copy(alpha = 0.86f)),
        center = sheenCenter,
        radius = (r * 1.45f).coerceAtLeast(0.5f),
    )

    drawCircle(
        brush = brassBrush,
        radius = r,
        center = center,
        style = Stroke(width = (if (isLit) 5.4f else 4.4f) * scale),
    )
    drawCircle(
        color = baseColor.copy(alpha = if (isLit) 0.65f else 0.36f),
        radius = r * 0.56f,
        center = center,
        style = Stroke(width = 1.5f * scale),
    )
    drawCircle(
        color = baseColor,
        radius = (if (isLit) 4.8f else 3.4f) * scale,
        center = center,
    )
}

private fun DrawScope.drawInkTrail(
    trail: List<Vec2>,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
) {
    if (trail.size < 2) return
    val scale = viewport.scale
    val count = trail.size.toFloat()

    for (i in 1 until trail.size) {
        val prev = trail[i - 1]
        val curr = trail[i]
        // Break trail cleanly across portal warps instead of streaking across the screen
        if (prev.distanceTo(curr) > PORTAL_TRAIL_BREAK_DIST) continue

        val t = i.toFloat() / count
        val alpha = (t * t * 0.46f).coerceIn(0f, 1f)
        val width = (3.5f + 13.5f * t) * scale
        drawLine(
            color = palette.vermilion.copy(alpha = alpha),
            start = viewport.toScreen(prev),
            end = viewport.toScreen(curr),
            strokeWidth = width,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawPuck(
    state: GameUiState,
    tilt: Vec2,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
) {
    val spawn = state.room.spawn
    val (posWorld, alpha, radiusFactor) = when (val phase = state.phase) {
        is PlayPhase.Idle, is PlayPhase.Aiming -> Triple(spawn, 1f, 1f)
        is PlayPhase.InFlight -> Triple(phase.puck.pos, 1f, 1f)
        is PlayPhase.Resetting -> {
            val p = phase.progress.coerceIn(0f, 1f)
            val inv = 1f - p
            val eased = 1f - inv * inv * inv
            val interp = Vec2(
                x = phase.fromPos.x + (spawn.x - phase.fromPos.x) * eased,
                y = phase.fromPos.y + (spawn.y - phase.fromPos.y) * eased,
            )
            Triple(interp, 0.58f + 0.42f * eased, 0.88f + 0.12f * eased)
        }
        is PlayPhase.Cleared -> {
            val fadeIn = (phase.elapsedSec / 0.30f).coerceIn(0.25f, 0.72f)
            Triple(spawn, fadeIn, 0.94f)
        }
    }

    val center = viewport.toScreen(posWorld)
    val scale = viewport.scale
    val r = PhysicsConstants.PUCK_RADIUS * scale * radiusFactor

    // Contact shadow
    val shadowShift = Offset(-tilt.x * 1.5.dp.toPx(), -tilt.y * 1.5.dp.toPx())
    drawCircle(
        color = palette.stoneShadow.copy(alpha = palette.stoneShadow.alpha * alpha),
        radius = r * 1.03f,
        center = center + shadowShift,
    )

    // Vivid Display P3 vermilion stamp puck
    drawCircle(
        color = palette.vermilion.copy(alpha = alpha),
        radius = r,
        center = center,
    )

    // Subtle lacquer rim & specular dot
    drawCircle(
        color = Color.White.copy(alpha = 0.22f * alpha),
        radius = r * 0.72f,
        center = center,
        style = Stroke(width = 1.4f * scale),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.30f * alpha),
        radius = r * 0.16f,
        center = center + Offset(tilt.x * r * 0.32f, tilt.y * r * 0.32f),
    )
}

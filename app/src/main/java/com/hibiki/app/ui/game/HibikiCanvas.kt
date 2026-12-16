package com.hibiki.app.ui.game

import android.graphics.RuntimeShader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hibiki.app.audio.ChapterVoice
import com.hibiki.app.audio.RegisterTier
import com.hibiki.app.audio.RoomAcousticProfile
import com.hibiki.app.audio.RoomHarmony
import com.hibiki.app.physics.AimPreview
import com.hibiki.app.physics.ChimeTarget
import com.hibiki.app.physics.OneWayGate
import com.hibiki.app.physics.PhysicsConstants
import com.hibiki.app.physics.PortalPair
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.StoneBumper
import com.hibiki.app.physics.SwitchTrigger
import com.hibiki.app.physics.ToggleWall
import com.hibiki.app.physics.Vec2
import com.hibiki.app.ui.shaders.HibikiShaders
import com.hibiki.app.ui.shaders.RippleShaderCache
import com.hibiki.app.ui.theme.HibikiPalette
import com.hibiki.app.ui.theme.LocalHibikiPalette
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val PORTAL_TRAIL_BREAK_DIST = 120f
private const val PORTAL_TRAIL_BREAK_DIST_SQ = PORTAL_TRAIL_BREAK_DIST * PORTAL_TRAIL_BREAK_DIST
private const val AIM_CANCEL_RADIUS_DP = 18f
private const val TILT_QUANTIZE_STEPS = 64f
private val ENSEMBLE_PETAL_COS = floatArrayOf(1f, 0.5f, -0.5f, -1f, -0.5f, 0.5f)
private val ENSEMBLE_PETAL_SIN = floatArrayOf(0f, 0.8660254f, 0.8660254f, 0f, -0.8660254f, -0.8660254f)

private class PlayfieldViewport {
    var scale: Float = 1f
    var offsetX: Float = 0f
    var offsetY: Float = 0f
    var playWidth: Float = 0f
    var playHeight: Float = 0f

    fun update(
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        playWidth: Float,
        playHeight: Float,
    ) {
        this.scale = scale
        this.offsetX = offsetX
        this.offsetY = offsetY
        this.playWidth = playWidth
        this.playHeight = playHeight
    }

    fun toScreen(world: Vec2): Offset = Offset(
        x = offsetX + world.x * scale,
        y = offsetY + world.y * scale,
    )
}

private class StoneBrushEntry(
    var radiusUnits: Float,
    var brush: Brush,
)

private class CanvasDrawCache {
    val viewport = PlayfieldViewport()

    var lastScale: Float = -1f

    var ghostImpactStroke: Stroke = Stroke(width = 1.6f)
    var aimImpactStroke: Stroke = Stroke(width = 2.5f)
    var openToggleCapStroke: Stroke = Stroke(width = 2.0f)
    var switchTriggeredStroke: Stroke = Stroke(width = 3.8f)
    var switchUntriggeredStroke: Stroke = Stroke(width = 3.0f)
    var switchDiamondStroke: Stroke = Stroke(width = 2.2f, join = StrokeJoin.Round)
    var portalOuterStroke: Stroke = Stroke(width = 3.5f)
    var portalInnerStroke: Stroke = Stroke(width = 2.0f)
    var stoneOutlineStroke: Stroke = Stroke(width = 4.4f)
    var chimeLitStroke: Stroke = Stroke(width = 5.4f)
    var chimeUnlitStroke: Stroke = Stroke(width = 4.4f)
    var puckRimStroke: Stroke = Stroke(width = 1.4f)

    private var lastHarmonyRoomId: Int = -1
    private var roomHarmonyProfile: RoomAcousticProfile? = null

    private var lastBorderStrokePx: Float = -1f
    private var lastPullBackStrokePx: Float = -1f
    var playfieldBorderStroke: Stroke = Stroke(width = 2f)
    var pullBackRingStroke: Stroke = Stroke(width = 2f)

    private var lastGlowScale: Float = -1f
    private var lastGlowPalette: HibikiPalette? = null
    private var lastGlowVoice: ChapterVoice? = null
    var chimeLitGlowBrush: Brush? = null

    private var lastBrushScale: Float = -1f
    private var lastBrushPalette: HibikiPalette? = null
    private var lastBrushVoice: ChapterVoice? = null
    private var lastBrushQTiltX: Int = Int.MIN_VALUE
    private var lastBrushQTiltY: Int = Int.MIN_VALUE
    private var lastBrushTiltX: Float = 0f
    private var lastBrushTiltY: Float = 0f
    var chimeLitBrassBrush: Brush? = null
    var chimeUnlitBrassBrush: Brush? = null

    private val stoneSheenCache = ArrayList<StoneBrushEntry>(4)
    private var stoneSheenCount: Int = 0

    private var lastPaperLayer: GraphicsLayer? = null
    private var lastPaperShader: RuntimeShader? = null
    private var lastPaperWidth: Int = -1
    private var lastPaperHeight: Int = -1
    private var lastPlayLeft: Float = -1f
    private var lastPlayTop: Float = -1f
    private var lastPlayWidth: Float = -1f
    private var lastPlayHeight: Float = -1f
    private var lastPlayCornerRadius: Float = -1f
    private var lastPaperPalette: HibikiPalette? = null

    fun ensureScale(scale: Float) {
        if (lastScale > 0f && abs(scale - lastScale) < 1e-4f) return
        lastScale = scale

        ghostImpactStroke = Stroke(width = 1.6f * scale)
        aimImpactStroke = Stroke(width = 2.5f * scale)
        openToggleCapStroke = Stroke(width = 2f * scale)
        switchTriggeredStroke = Stroke(width = 3.8f * scale)
        switchUntriggeredStroke = Stroke(width = 3.0f * scale)
        switchDiamondStroke = Stroke(width = 2.2f * scale, join = StrokeJoin.Round)
        portalOuterStroke = Stroke(width = 3.5f * scale)
        portalInnerStroke = Stroke(width = 2.0f * scale)
        stoneOutlineStroke = Stroke(width = 4.4f * scale)
        chimeLitStroke = Stroke(width = 5.4f * scale)
        chimeUnlitStroke = Stroke(width = 4.4f * scale)
        puckRimStroke = Stroke(width = 1.4f * scale)
    }

    fun harmonyFor(room: Room): RoomAcousticProfile {
        val cached = roomHarmonyProfile
        if (cached != null && lastHarmonyRoomId == room.id) {
            return cached
        }
        val resolved = RoomHarmony.resolve(room)
        lastHarmonyRoomId = room.id
        roomHarmonyProfile = resolved
        return resolved
    }

    fun ensureDensityStrokes(borderStrokePx: Float, pullBackStrokePx: Float) {
        if (lastBorderStrokePx <= 0f || abs(borderStrokePx - lastBorderStrokePx) >= 1e-4f) {
            lastBorderStrokePx = borderStrokePx
            playfieldBorderStroke = Stroke(width = borderStrokePx)
        }
        if (lastPullBackStrokePx <= 0f || abs(pullBackStrokePx - lastPullBackStrokePx) >= 1e-4f) {
            lastPullBackStrokePx = pullBackStrokePx
            pullBackRingStroke = Stroke(width = pullBackStrokePx)
        }
    }

    fun ensureBrushes(scale: Float, palette: HibikiPalette, voice: ChapterVoice, tilt: Vec2) {
        val material = palette.chimeMaterialFor(voice)
        if (
            lastGlowScale <= 0f ||
            abs(scale - lastGlowScale) >= 1e-4f ||
            lastGlowPalette != palette ||
            lastGlowVoice != voice
        ) {
            lastGlowScale = scale
            lastGlowPalette = palette
            lastGlowVoice = voice
            val chimeR = PhysicsConstants.CHIME_RADIUS * scale
            chimeLitGlowBrush = Brush.radialGradient(
                colors = listOf(
                    material.lit.copy(alpha = 0.40f),
                    material.lit.copy(alpha = 0.11f),
                    Color.Transparent,
                ),
                center = Offset.Zero,
                radius = (chimeR * 1.9f).coerceAtLeast(0.5f),
            )
        }

        val qTiltX = (tilt.x.coerceIn(-1f, 1f) * TILT_QUANTIZE_STEPS).roundToInt()
        val qTiltY = (tilt.y.coerceIn(-1f, 1f) * TILT_QUANTIZE_STEPS).roundToInt()
        if (
            lastBrushScale <= 0f ||
            abs(scale - lastBrushScale) >= 1e-4f ||
            lastBrushPalette != palette ||
            lastBrushVoice != voice ||
            lastBrushQTiltX != qTiltX ||
            lastBrushQTiltY != qTiltY
        ) {
            lastBrushScale = scale
            lastBrushPalette = palette
            lastBrushVoice = voice
            lastBrushQTiltX = qTiltX
            lastBrushQTiltY = qTiltY
            val tx = qTiltX / TILT_QUANTIZE_STEPS
            val ty = qTiltY / TILT_QUANTIZE_STEPS
            lastBrushTiltX = tx
            lastBrushTiltY = ty

            val chimeR = PhysicsConstants.CHIME_RADIUS * scale
            val sheenCenter = Offset(tx * chimeR * 0.45f, ty * chimeR * 0.45f)
            val brassRadius = (chimeR * 1.45f).coerceAtLeast(0.5f)
            val litHighlight = if (voice == ChapterVoice.FOLD) {
                Color(0xFFF2F8FF).copy(alpha = 0.95f)
            } else {
                Color(0xFFFFF4D6).copy(alpha = 0.95f)
            }
            val unlitHighlight = if (voice == ChapterVoice.FOLD) {
                Color(0xFFE6F0FA).copy(alpha = if (palette.isDark) 0.85f else 0.78f)
            } else if (palette.isDark) {
                Color(0xFFFFEBC2).copy(alpha = 0.85f)
            } else {
                Color(0xFFFFF1CE).copy(alpha = 0.80f)
            }
            chimeLitBrassBrush = Brush.radialGradient(
                colors = listOf(litHighlight, material.lit, material.lit.copy(alpha = 0.88f)),
                center = sheenCenter,
                radius = brassRadius,
            )
            chimeUnlitBrassBrush = Brush.radialGradient(
                colors = listOf(unlitHighlight, material.base, material.base.copy(alpha = 0.88f)),
                center = sheenCenter,
                radius = brassRadius,
            )
            stoneSheenCount = 0
        }
    }

    fun stoneSheenBrush(stoneRadiusUnits: Float, scale: Float, palette: HibikiPalette): Brush {
        for (i in 0 until stoneSheenCount) {
            val entry = stoneSheenCache[i]
            if (entry.radiusUnits == stoneRadiusUnits) {
                return entry.brush
            }
        }
        val r = stoneRadiusUnits * scale
        val sheenCenter = Offset(lastBrushTiltX * r * 0.36f, lastBrushTiltY * r * 0.36f)
        val sheenColor = if (palette.isDark) {
            Color.White.copy(alpha = 0.10f)
        } else {
            Color.White.copy(alpha = 0.28f)
        }
        val brush = Brush.radialGradient(
            colors = listOf(sheenColor, Color.Transparent),
            center = sheenCenter,
            radius = (r * 1.25f).coerceAtLeast(0.5f),
        )
        if (stoneSheenCount < stoneSheenCache.size) {
            val entry = stoneSheenCache[stoneSheenCount]
            entry.radiusUnits = stoneRadiusUnits
            entry.brush = brush
        } else {
            stoneSheenCache.add(StoneBrushEntry(stoneRadiusUnits, brush))
        }
        stoneSheenCount++
        return brush
    }

    fun ensurePaperLayer(
        drawScope: DrawScope,
        paperLayer: GraphicsLayer,
        paperShader: RuntimeShader?,
        paperBrush: ShaderBrush?,
        playTopLeft: Offset,
        playSize: Size,
        playCornerRadiusPx: Float,
        palette: HibikiPalette,
    ) {
        val widthPx = drawScope.size.width.roundToInt().coerceAtLeast(1)
        val heightPx = drawScope.size.height.roundToInt().coerceAtLeast(1)
        val dirty = lastPaperLayer !== paperLayer ||
            lastPaperShader !== paperShader ||
            widthPx != lastPaperWidth ||
            heightPx != lastPaperHeight ||
            playTopLeft.x != lastPlayLeft ||
            playTopLeft.y != lastPlayTop ||
            playSize.width != lastPlayWidth ||
            playSize.height != lastPlayHeight ||
            playCornerRadiusPx != lastPlayCornerRadius ||
            palette != lastPaperPalette

        if (!dirty) return

        // Use an offscreen RenderNode layer so RuntimeShader runs on HWUI/GPU once per layout/theme
        // change instead of evaluating per-pixel noise across the screen at 120Hz.
        paperLayer.compositingStrategy = CompositingStrategy.Offscreen
        val borderStroke = playfieldBorderStroke
        with(drawScope) {
            paperLayer.record(IntSize(widthPx, heightPx)) {
                if (
                    paperShader != null &&
                    paperBrush != null &&
                    HibikiShaders.updatePaperInkShader(
                        shader = paperShader,
                        canvasSize = size,
                        playfieldTopLeft = playTopLeft,
                        playfieldSize = playSize,
                        playfieldCornerRadiusPx = playCornerRadiusPx,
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
                    style = borderStroke,
                )
            }
        }

        lastPaperLayer = paperLayer
        lastPaperShader = paperShader
        lastPaperWidth = widthPx
        lastPaperHeight = heightPx
        lastPlayLeft = playTopLeft.x
        lastPlayTop = playTopLeft.y
        lastPlayWidth = playSize.width
        lastPlayHeight = playSize.height
        lastPlayCornerRadius = playCornerRadiusPx
        lastPaperPalette = palette
    }
}

@Composable
fun HibikiCanvas(
    stateProvider: () -> GameUiState,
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

    // Key paperShader/paperBrush on palette so Compose's GraphicsLayer fillPaint always sees a new
    // Shader reference and calls android.graphics.Paint.setShader(...) with the updated native SkShader.
    val paperShader = remember(palette) { HibikiShaders.createPaperInkShader() }
    val paperBrush = remember(paperShader) { paperShader?.let(::ShaderBrush) }
    val paperLayer = rememberGraphicsLayer()
    val rippleShader = remember { HibikiShaders.createRippleShader() }
    val rippleBrush = remember(rippleShader) { rippleShader?.let(::ShaderBrush) }
    val rippleShaderCache = remember(rippleShader) { RippleShaderCache() }
    val drawCache = remember { CanvasDrawCache() }

    // LTPO 120Hz frame pacing: runs ONLY during flight, reset, clear, or active ripples.
    val isLoopActive by remember(paused, stateProvider) {
        derivedStateOf { !paused && stateProvider().isAnimationActive }
    }
    LaunchedEffect(isLoopActive) {
        if (!isLoopActive) return@LaunchedEffect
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

        val state = stateProvider()
        val tilt = tiltProvider()
        val viewport = drawCache.viewport
        updateViewport(
            viewport = viewport,
            canvasSize = size,
            safeLeftPx = safeLeftPx,
            safeRightPx = safeRightPx,
            safeTopPx = safeTopPx,
            safeBottomPx = safeBottomPx,
        )
        drawCache.ensureScale(viewport.scale)
        drawCache.ensureDensityStrokes(
            borderStrokePx = 1.25.dp.toPx(),
            pullBackStrokePx = 1.1.dp.toPx(),
        )

        val playTopLeft = Offset(viewport.offsetX, viewport.offsetY)
        val playSize = Size(viewport.playWidth, viewport.playHeight)
        val playCornerRadiusPx = 3.dp.toPx()

        // 1. Cached static paper / Sumi surface + playfield inset & frame
        drawCache.ensurePaperLayer(
            drawScope = this,
            paperLayer = paperLayer,
            paperShader = paperShader,
            paperBrush = paperBrush,
            playTopLeft = playTopLeft,
            playSize = playSize,
            playCornerRadiusPx = playCornerRadiusPx,
            palette = palette,
        )
        drawLayer(paperLayer)

        // 2. Ink-in-water ripple overlay (confined to playfield + 36u frame margin)
        if (state.ripples.isNotEmpty()) {
            val rippleMargin = 36f * viewport.scale
            val rippleLeft = max(0f, viewport.offsetX - rippleMargin)
            val rippleTop = max(0f, viewport.offsetY - rippleMargin)
            val rippleRight = min(size.width, viewport.offsetX + viewport.playWidth + rippleMargin)
            val rippleBottom = min(size.height, viewport.offsetY + viewport.playHeight + rippleMargin)
            if (rippleRight > rippleLeft && rippleBottom > rippleTop) {
                if (
                    rippleShader != null &&
                    rippleBrush != null &&
                    HibikiShaders.updateRippleShader(
                        shader = rippleShader,
                        cache = rippleShaderCache,
                        scale = viewport.scale,
                        offsetX = viewport.offsetX,
                        offsetY = viewport.offsetY,
                        ripples = state.ripples,
                        palette = palette,
                    )
                ) {
                    drawRect(
                        brush = rippleBrush,
                        topLeft = Offset(rippleLeft, rippleTop),
                        size = Size(rippleRight - rippleLeft, rippleBottom - rippleTop),
                    )
                } else {
                    clipRect(
                        left = rippleLeft,
                        top = rippleTop,
                        right = rippleRight,
                        bottom = rippleBottom,
                    ) {
                        drawRipplesFallback(
                            ripples = state.ripples,
                            viewport = viewport,
                            palette = palette,
                        )
                    }
                }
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
                cache = drawCache,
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
        val allChimesLit = state.phase is PlayPhase.Cleared
        val hitChimeIds: Set<String> = activePuck?.hitChimeIds ?: emptySet()
        val solidToggleWallIds: Set<String> = activePuck?.solidToggleWallIds
            ?: room.initiallySolidToggleWallIds
        val toggledSwitchIds: Set<String> = activePuck?.toggledSwitchIds ?: emptySet()

        val harmony = drawCache.harmonyFor(room)
        drawCache.ensureBrushes(viewport.scale, palette, harmony.voice, tilt)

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
                cache = drawCache,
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
                cache = drawCache,
            )
        }

        val showPortalPairIndex = room.portals.size > 1
        for (index in room.portals.indices) {
            val pair = room.portals[index]
            val pairColor = if (index % 2 == 0) palette.portalIndigo else palette.portalVermilion
            val inCooldown = activePuck?.portalCooldownId == pair.id
            drawPortalPair(
                pair = pair,
                color = pairColor,
                inCooldown = inCooldown,
                pairIndex = if (showPortalPairIndex) index else -1,
                viewport = viewport,
                cache = drawCache,
            )
        }

        for (stone in room.stones) {
            drawStoneBumper(
                stone = stone,
                tilt = tilt,
                viewport = viewport,
                palette = palette,
                cache = drawCache,
            )
        }

        for (chime in room.chimes) {
            val tier = harmony.chimePitches[chime.id]?.tier ?: RegisterTier.MID
            drawChimeRing(
                chime = chime,
                isLit = allChimesLit || chime.id in hitChimeIds,
                voice = harmony.voice,
                tier = tier,
                viewport = viewport,
                palette = palette,
                cache = drawCache,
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
            cache = drawCache,
        )
    }
}

private fun DrawScope.updateViewport(
    viewport: PlayfieldViewport,
    canvasSize: Size,
    safeLeftPx: Float,
    safeRightPx: Float,
    safeTopPx: Float,
    safeBottomPx: Float,
) {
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

    viewport.update(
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

        val maxRadiusUnits: Float
        val maxAlpha: Float
        val tint: Color
        when (ripple.kind) {
            RippleKind.WALL -> {
                maxRadiusUnits = 95f
                maxAlpha = 0.30f
                tint = palette.ink
            }
            RippleKind.STONE -> {
                maxRadiusUnits = 120f
                maxAlpha = 0.36f
                tint = palette.ink
            }
            RippleKind.CHIME -> {
                maxRadiusUnits = 180f
                maxAlpha = 0.52f
                tint = palette.chimeLitGold
            }
            RippleKind.PORTAL -> {
                maxRadiusUnits = 150f
                maxAlpha = 0.48f
                tint = palette.portalIndigo
            }
            RippleKind.CLEAR -> {
                maxRadiusUnits = 420f
                maxAlpha = 0.44f
                tint = palette.chimeLitGold
            }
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

/**
 * Draws a dashed segment using GPU-batched solid round-cap `drawLine` calls instead of
 * `PathEffect.dashPathEffect`, avoiding Skia CPU `SW Path Mask` texture allocations on dynamic geometry.
 */
private fun DrawScope.drawDashedLine(
    color: Color,
    start: Offset,
    end: Offset,
    strokeWidth: Float,
    dashLengthPx: Float,
    gapLengthPx: Float,
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val totalLen = hypot(dx.toDouble(), dy.toDouble()).toFloat()
    if (totalLen < 1e-3f) return
    val step = (dashLengthPx + gapLengthPx).coerceAtLeast(2f)
    val ux = dx / totalLen
    val uy = dy / totalLen
    var dist = 0f
    while (dist < totalLen) {
        val segEnd = min(dist + dashLengthPx, totalLen)
        drawLine(
            color = color,
            start = Offset(start.x + ux * dist, start.y + uy * dist),
            end = Offset(start.x + ux * segEnd, start.y + uy * segEnd),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        dist += step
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

    drawDashedLine(
        color = palette.ghost.copy(alpha = 0.50f),
        start = start,
        end = impact,
        strokeWidth = 2.4f * scale,
        dashLengthPx = 10f * scale,
        gapLengthPx = 10f * scale,
    )
    drawCircle(
        color = palette.ghost.copy(alpha = 0.45f),
        radius = 5.5f * scale,
        center = impact,
        style = cache.ghostImpactStroke,
    )
    preview.postBounceEnd?.let { stubEnd ->
        drawDashedLine(
            color = palette.ghost.copy(alpha = 0.32f),
            start = impact,
            end = viewport.toScreen(stubEnd),
            strokeWidth = 2.0f * scale,
            dashLengthPx = 9f * scale,
            gapLengthPx = 9f * scale,
        )
    }
}

private fun DrawScope.drawPullBackIndicator(
    phase: PlayPhase.Aiming,
    cancelRadiusPx: Float,
    palette: HibikiPalette,
    cache: CanvasDrawCache,
) {
    val anchor = Offset(phase.dragStartPx.x, phase.dragStartPx.y)
    val current = Offset(phase.dragCurrentPx.x, phase.dragCurrentPx.y)
    val active = phase.angleRad != null
    val ringColor = if (active) palette.vermilion.copy(alpha = 0.24f) else palette.inkMuted.copy(alpha = 0.18f)

    drawCircle(
        color = ringColor,
        radius = cancelRadiusPx,
        center = anchor,
        style = cache.pullBackRingStroke,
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

    drawDashedLine(
        color = palette.vermilion.copy(alpha = 0.88f),
        start = start,
        end = impact,
        strokeWidth = 3.2f * scale,
        dashLengthPx = 14f * scale,
        gapLengthPx = 10f * scale,
    )
    drawCircle(
        color = palette.vermilion.copy(alpha = 0.82f),
        radius = 10f * scale,
        center = impact,
        style = cache.aimImpactStroke,
    )
    drawCircle(
        color = palette.vermilion.copy(alpha = 0.85f),
        radius = 3.2f * scale,
        center = impact,
    )
    preview.postBounceEnd?.let { stubEnd ->
        drawDashedLine(
            color = palette.vermilion.copy(alpha = 0.56f),
            start = impact,
            end = viewport.toScreen(stubEnd),
            strokeWidth = 2.6f * scale,
            dashLengthPx = 9f * scale,
            gapLengthPx = 9f * scale,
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
        // Switch-linked solid barrier: unmistakably colored in switch indigo-teal (not black ink)
        drawLine(
            color = palette.switchAccent.copy(alpha = 0.22f),
            start = a,
            end = b,
            strokeWidth = 15f * scale,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = palette.switchAccent,
            start = a,
            end = b,
            strokeWidth = 8.5f * scale,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = palette.playfield.copy(alpha = 0.45f),
            start = a,
            end = b,
            strokeWidth = 2.4f * scale,
            cap = StrokeCap.Round,
        )
        drawCircle(color = palette.switchAccent, radius = 6.5f * scale, center = a)
        drawCircle(color = palette.switchAccent, radius = 6.5f * scale, center = b)
        drawCircle(color = palette.playfield, radius = 2.6f * scale, center = a)
        drawCircle(color = palette.playfield, radius = 2.6f * scale, center = b)
    } else {
        // Open pass-through state: airy translucent dashes + hollow end rings
        drawDashedLine(
            color = palette.switchAccent.copy(alpha = 0.46f),
            start = a,
            end = b,
            strokeWidth = 3.0f * scale,
            dashLengthPx = 10f * scale,
            gapLengthPx = 16f * scale,
        )
        drawCircle(
            color = palette.switchAccent.copy(alpha = 0.65f),
            radius = 5.5f * scale,
            center = a,
            style = cache.openToggleCapStroke,
        )
        drawCircle(
            color = palette.switchAccent.copy(alpha = 0.65f),
            radius = 5.5f * scale,
            center = b,
            style = cache.openToggleCapStroke,
        )
    }
}

private fun DrawScope.drawBambooGate(
    gate: OneWayGate,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
    cache: CanvasDrawCache,
) {
    val segLen = gate.length
    if (segLen < 1e-3f) return

    val tangent = gate.tangent
    val passDir = gate.unitPassNormal
    val scale = viewport.scale

    val aScreen = viewport.toScreen(gate.a)
    val bScreen = viewport.toScreen(gate.b)

    // Soft translucent jade-bamboo energy band so the one-way gate immediately reads as pass-through
    drawLine(
        color = palette.bambooGate.copy(alpha = 0.18f),
        start = aScreen,
        end = bScreen,
        strokeWidth = 14f * scale,
        cap = StrokeCap.Round,
    )

    // Slotted translucent jade rail (clearly distinct from solid charcoal ink walls)
    drawDashedLine(
        color = palette.bambooGate.copy(alpha = 0.90f),
        start = aScreen,
        end = bScreen,
        strokeWidth = 4.6f * scale,
        dashLengthPx = 14f * scale,
        gapLengthPx = 10f * scale,
    )

    // Subtle thin rebound edge offset slightly on the exit side (blocks return travel)
    val reboundOffset = Offset(passDir.x * 5.5f * scale, passDir.y * 5.5f * scale)
    drawLine(
        color = palette.bambooGate.copy(alpha = 0.38f),
        start = aScreen + reboundOffset,
        end = bScreen + reboundOffset,
        strokeWidth = 2.0f * scale,
        cap = StrokeCap.Round,
    )

    // Hollow bamboo gate posts at endpoints
    drawCircle(
        color = palette.bambooGate,
        radius = 5.5f * scale,
        center = aScreen,
        style = cache.openToggleCapStroke,
    )
    drawCircle(
        color = palette.bambooGate,
        radius = 5.5f * scale,
        center = bScreen,
        style = cache.openToggleCapStroke,
    )

    // Bold floating directional chevrons showing allowed pass-through direction
    val chevronCount = if (segLen >= 340f) 3 else 2
    val wing = 14f * scale
    val baseAdvance = 9f * scale
    val tipAdvance = 23f * scale
    val chevronWidth = 3.4f * scale
    val segX = gate.b.x - gate.a.x
    val segY = gate.b.y - gate.a.y

    for (i in 1..chevronCount) {
        val frac = i.toFloat() / (chevronCount + 1).toFloat()
        val cx = viewport.offsetX + (gate.a.x + segX * frac) * scale
        val cy = viewport.offsetY + (gate.a.y + segY * frac) * scale
        val tip = Offset(cx + passDir.x * tipAdvance, cy + passDir.y * tipAdvance)
        val left = Offset(
            cx + passDir.x * baseAdvance - tangent.x * wing,
            cy + passDir.y * baseAdvance - tangent.y * wing,
        )
        val right = Offset(
            cx + passDir.x * baseAdvance + tangent.x * wing,
            cy + passDir.y * baseAdvance + tangent.y * wing,
        )

        drawLine(
            color = palette.bambooGate,
            start = left,
            end = tip,
            strokeWidth = chevronWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = palette.bambooGate,
            start = tip,
            end = right,
            strokeWidth = chevronWidth,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawSwitchTrigger(
    sw: SwitchTrigger,
    isTriggered: Boolean,
    elapsedSec: Float,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
    cache: CanvasDrawCache,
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
        style = if (isTriggered) cache.switchTriggeredStroke else cache.switchUntriggeredStroke,
    )

    // Inner rotated seal diamond drawn as analytic rotated rect (zero Skia SW Path Mask)
    val side = r * 0.622f // sqrt(2) * 0.44f matches prior vertex radius r * 0.44f
    val halfSide = side * 0.5f
    val rectTopLeft = Offset(center.x - halfSide, center.y - halfSide)
    val rectSize = Size(side, side)
    rotate(degrees = 45f, pivot = center) {
        if (isTriggered) {
            drawRect(
                color = palette.switchAccent.copy(alpha = 0.42f),
                topLeft = rectTopLeft,
                size = rectSize,
            )
        }
        drawRect(
            color = palette.switchAccent,
            topLeft = rectTopLeft,
            size = rectSize,
            style = cache.switchDiamondStroke,
        )
    }
}

private fun DrawScope.drawPortalPair(
    pair: PortalPair,
    color: Color,
    inCooldown: Boolean,
    pairIndex: Int,
    viewport: PlayfieldViewport,
    cache: CanvasDrawCache,
) {
    drawSinglePortal(
        centerWorld = pair.a,
        color = color,
        inCooldown = inCooldown,
        pairIndex = pairIndex,
        viewport = viewport,
        cache = cache,
    )
    drawSinglePortal(
        centerWorld = pair.b,
        color = color,
        inCooldown = inCooldown,
        pairIndex = pairIndex,
        viewport = viewport,
        cache = cache,
    )
}

private fun DrawScope.drawSinglePortal(
    centerWorld: Vec2,
    color: Color,
    inCooldown: Boolean,
    pairIndex: Int,
    viewport: PlayfieldViewport,
    cache: CanvasDrawCache,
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
        style = cache.portalOuterStroke,
    )
    drawCircle(
        color = color.copy(alpha = alpha * 0.65f),
        radius = r * 0.62f,
        center = center,
        style = cache.portalInnerStroke,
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
    cache: CanvasDrawCache,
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

    // Subtle ceramic glaze highlight shifted toward tilt (cached brush centered at Origin)
    val sheenBrush = cache.stoneSheenBrush(stone.radius, scale, palette)
    translate(left = center.x, top = center.y) {
        drawCircle(
            brush = sheenBrush,
            radius = r,
            center = Offset.Zero,
        )
    }

    // Crisp ink contour
    drawCircle(
        color = palette.ink,
        radius = r,
        center = center,
        style = cache.stoneOutlineStroke,
    )
}

private fun DrawScope.drawChimeRing(
    chime: ChimeTarget,
    isLit: Boolean,
    voice: ChapterVoice,
    tier: RegisterTier,
    viewport: PlayfieldViewport,
    palette: HibikiPalette,
    cache: CanvasDrawCache,
) {
    val center = viewport.toScreen(chime.center)
    val scale = viewport.scale
    val r = PhysicsConstants.CHIME_RADIUS * scale
    val material = palette.chimeMaterialFor(voice)
    val activeColor = if (isLit) material.lit else material.base

    if (isLit) {
        val glowBrush = cache.chimeLitGlowBrush
        if (glowBrush != null) {
            translate(left = center.x, top = center.y) {
                drawCircle(
                    brush = glowBrush,
                    radius = r * 1.9f,
                    center = Offset.Zero,
                )
            }
        }
    }

    // Subtle material-tinted ceramic/metal disc so each chapter's voice reads immediately
    drawCircle(
        color = activeColor.copy(alpha = if (isLit) material.fillAlpha + 0.10f else material.fillAlpha),
        radius = r,
        center = center,
    )

    // Gyroscope-reactive specular outer ring (cached brush centered at Origin)
    val brassBrush = if (isLit) cache.chimeLitBrassBrush else cache.chimeUnlitBrassBrush
    val ringStroke = if (isLit) cache.chimeLitStroke else cache.chimeUnlitStroke
    if (brassBrush != null) {
        translate(left = center.x, top = center.y) {
            drawCircle(
                brush = brassBrush,
                radius = r,
                center = Offset.Zero,
                style = ringStroke,
            )
        }
    } else {
        drawCircle(
            color = activeColor,
            radius = r,
            center = center,
            style = ringStroke,
        )
    }

    // Bold chapter instrument emblem (pure analytic GPU primitives — zero Path / SW Path Mask)
    when (voice) {
        ChapterVoice.ANGLE -> {
            // Chapter I · Koto: 3 bold slanted silk strings over a soundboard base bar
            val stringStroke = 3.2f * scale
            val baseY = center.y + r * 0.44f
            val topY = center.y - r * 0.44f
            for (idx in -1..1) {
                val shift = idx * r * 0.27f
                drawLine(
                    color = activeColor,
                    start = Offset(center.x - r * 0.24f + shift, baseY),
                    end = Offset(center.x + r * 0.16f + shift, topY),
                    strokeWidth = stringStroke,
                    cap = StrokeCap.Round,
                )
            }
            drawLine(
                color = activeColor,
                start = Offset(center.x - r * 0.56f, baseY),
                end = Offset(center.x + r * 0.56f, baseY),
                strokeWidth = 3.4f * scale,
                cap = StrokeCap.Round,
            )
        }

        ChapterVoice.STONE -> {
            // Chapter II · Singing Bowl: solid cast-bronze bowl cup + angled wooden mallet
            val bowlR = r * 0.56f
            val rimY = center.y - r * 0.04f
            drawArc(
                color = activeColor.copy(alpha = 0.92f),
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(center.x - bowlR, rimY - bowlR),
                size = Size(bowlR * 2f, bowlR * 2f),
            )
            val malletEnd = Offset(center.x + r * 0.48f, center.y - r * 0.50f)
            drawLine(
                color = activeColor,
                start = Offset(center.x + r * 0.04f, center.y - r * 0.14f),
                end = malletEnd,
                strokeWidth = 3.4f * scale,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = activeColor,
                radius = 2.8f * scale,
                center = malletEnd,
            )
        }

        ChapterVoice.GATE -> {
            // Chapter III · Bamboo Marimba: 3 bold rounded vertical bamboo bars
            val barW = r * 0.24f
            val corner = CornerRadius(barW * 0.48f)
            val bottomY = center.y + r * 0.46f
            val maxH = r * 0.94f
            val barOffsets = -0.35f
            val h0 = maxH * 0.72f
            val h1 = maxH
            val h2 = maxH * 0.84f
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(center.x + barOffsets * r - barW * 0.5f, bottomY - h0),
                size = Size(barW, h0),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(center.x - barW * 0.5f, bottomY - h1),
                size = Size(barW, h1),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(center.x - barOffsets * r - barW * 0.5f, bottomY - h2),
                size = Size(barW, h2),
                cornerRadius = corner,
            )
        }

        ChapterVoice.FOLD -> {
            // Chapter IV · Crystal Bell: luminous 4-point star emblem (analytic ovals + diamond)
            val rayLen = r * 1.24f
            val rayThick = r * 0.30f
            drawOval(
                color = activeColor,
                topLeft = Offset(center.x - rayLen * 0.5f, center.y - rayThick * 0.5f),
                size = Size(rayLen, rayThick),
            )
            drawOval(
                color = activeColor,
                topLeft = Offset(center.x - rayThick * 0.5f, center.y - rayLen * 0.5f),
                size = Size(rayThick, rayLen),
            )
            val coreSide = r * 0.44f
            rotate(degrees = 45f, pivot = center) {
                drawRect(
                    color = activeColor,
                    topLeft = Offset(center.x - coreSide * 0.5f, center.y - coreSide * 0.5f),
                    size = Size(coreSide, coreSide),
                )
            }
        }

        ChapterVoice.RESONANCE -> {
            // Chapter V · Ensemble: bold central gong surrounded by 6 ceremonial resonance petals
            drawCircle(
                color = activeColor,
                radius = r * 0.34f,
                center = center,
            )
            val petalOrbit = r * 0.58f
            val petalR = r * 0.115f
            for (i in 0 until 6) {
                drawCircle(
                    color = activeColor,
                    radius = petalR,
                    center = Offset(
                        x = center.x + ENSEMBLE_PETAL_COS[i] * petalOrbit,
                        y = center.y + ENSEMBLE_PETAL_SIN[i] * petalOrbit,
                    ),
                )
            }
        }
    }

    // Subtle 1–3 pitch register dots underneath each chime (1 = Low, 2 = Mid, 3 = High)
    val dotCount = when (tier) {
        RegisterTier.LOW -> 1
        RegisterTier.MID -> 2
        RegisterTier.HIGH -> 3
    }
    val dotY = center.y + r + 8.5f * scale
    val dotSpacing = 7.4f * scale
    val dotR = 2.3f * scale
    val dotColor = activeColor.copy(alpha = 0.85f)
    for (d in 0 until dotCount) {
        val dx = center.x + (d - (dotCount - 1) * 0.5f) * dotSpacing
        drawCircle(
            color = dotColor,
            radius = dotR,
            center = Offset(dx, dotY),
        )
    }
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
        val dx = curr.x - prev.x
        val dy = curr.y - prev.y
        if (dx * dx + dy * dy > PORTAL_TRAIL_BREAK_DIST_SQ) continue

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
    cache: CanvasDrawCache,
) {
    val spawn = state.room.spawn
    val posX: Float
    val posY: Float
    val alpha: Float
    val radiusFactor: Float
    when (val phase = state.phase) {
        is PlayPhase.Idle, is PlayPhase.Aiming -> {
            posX = spawn.x
            posY = spawn.y
            alpha = 1f
            radiusFactor = 1f
        }
        is PlayPhase.InFlight -> {
            posX = phase.puck.pos.x
            posY = phase.puck.pos.y
            alpha = 1f
            radiusFactor = 1f
        }
        is PlayPhase.Resetting -> {
            val p = phase.progress.coerceIn(0f, 1f)
            val inv = 1f - p
            val eased = 1f - inv * inv * inv
            posX = phase.fromPos.x + (spawn.x - phase.fromPos.x) * eased
            posY = phase.fromPos.y + (spawn.y - phase.fromPos.y) * eased
            alpha = 0.58f + 0.42f * eased
            radiusFactor = 0.88f + 0.12f * eased
        }
        is PlayPhase.Cleared -> {
            posX = spawn.x
            posY = spawn.y
            alpha = (phase.elapsedSec / 0.30f).coerceIn(0.25f, 0.72f)
            radiusFactor = 0.94f
        }
    }

    val scale = viewport.scale
    val center = Offset(viewport.offsetX + posX * scale, viewport.offsetY + posY * scale)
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
        style = cache.puckRimStroke,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.30f * alpha),
        radius = r * 0.16f,
        center = center + Offset(tilt.x * r * 0.32f, tilt.y * r * 0.32f),
    )
}

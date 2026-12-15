package com.hibiki.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hibiki.app.audio.SoundEngine
import com.hibiki.app.data.ProgressStore
import com.hibiki.app.data.ThemeMode
import com.hibiki.app.haptics.AndroidHapticsController
import com.hibiki.app.levels.RoomCatalog
import com.hibiki.app.physics.PhysicsEvent
import com.hibiki.app.sensors.TiltTracker
import com.hibiki.app.ui.components.ChapterSheet
import com.hibiki.app.ui.game.GameReducer
import com.hibiki.app.ui.game.GameUiState
import com.hibiki.app.ui.game.HibikiCanvas
import com.hibiki.app.ui.game.PlayPhase
import com.hibiki.app.ui.game.ReduceResult
import com.hibiki.app.ui.theme.HibikiTheme
import com.hibiki.app.ui.theme.LocalHibikiPalette
import kotlinx.coroutines.launch

@Composable
fun HibikiApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val progressStore = remember(context) { ProgressStore(context) }
    val soundEngine = remember(context) { SoundEngine(context) }
    val haptics = remember(context) { AndroidHapticsController(context) }
    val tiltTracker = remember(context) { TiltTracker(context) }

    val progressOrNull by progressStore.progress.collectAsState(initial = null)
    val tiltState = tiltTracker.tilt.collectAsState()

    val gameStateHolder = remember { mutableStateOf<GameUiState?>(null) }
    var showChapterSheet by remember { mutableStateOf(false) }
    var showCompletionBanner by remember { mutableStateOf(false) }
    var completionBannerText by remember { mutableStateOf("All 50 Rooms Resonated") }

    DisposableEffect(lifecycleOwner, tiltTracker) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> tiltTracker.start()
                Lifecycle.Event.ON_PAUSE -> tiltTracker.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            tiltTracker.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            tiltTracker.stop()
        }
    }

    DisposableEffect(soundEngine) {
        onDispose {
            soundEngine.release()
        }
    }

    LaunchedEffect(progressOrNull) {
        val loaded = progressOrNull ?: return@LaunchedEffect
        soundEngine.enabled = loaded.soundEnabled
        haptics.enabled = loaded.hapticsEnabled
        if (gameStateHolder.value == null) {
            gameStateHolder.value = GameReducer.loadRoom(RoomCatalog.roomById(loaded.currentRoomId))
        }
    }

    fun applyReduce(transform: (GameUiState) -> ReduceResult) {
        val current = gameStateHolder.value ?: return
        val result = transform(current)
        gameStateHolder.value = result.state

        if (result.aimTick) {
            haptics.onAimTick()
        }
        for (event in result.events) {
            soundEngine.playEvent(event)
        }
        result.events
            .filter { hapticPriority(it) > 0 }
            .maxByOrNull(::hapticPriority)
            ?.let(haptics::onEvent)
        result.roomClearedId?.let { clearedId ->
            scope.launch {
                progressStore.markRoomCleared(clearedId)
            }
        }
        if (result.advanceToNextRoom) {
            val nextId = RoomCatalog.nextRoomId(result.state.room.id)
            if (nextId != null) {
                gameStateHolder.value = GameReducer.loadRoom(RoomCatalog.roomById(nextId))
                showCompletionBanner = false
                scope.launch {
                    progressStore.setCurrentRoom(nextId)
                }
            } else {
                // Room 50 cleared: settle cleanly into Idle so LTPO frame loop pauses and banner stays serene.
                val totalCleared = (progressOrNull?.clearedRoomIds.orEmpty() + result.state.room.id).size
                val totalRooms = RoomCatalog.rooms.size
                completionBannerText = if (totalCleared >= totalRooms) {
                    "All 50 Rooms Resonated"
                } else {
                    "Room 50 Cleared · $totalCleared / $totalRooms"
                }
                gameStateHolder.value = GameReducer.loadRoom(result.state.room)
                showCompletionBanner = true
            }
        }
    }

    HibikiTheme(themeMode = progressOrNull?.themeMode ?: ThemeMode.SYSTEM) {
        val palette = LocalHibikiPalette.current
        val view = LocalView.current
        LaunchedEffect(view, palette.isDark) {
            if (view.isInEditMode) return@LaunchedEffect
            val window = view.context.findActivity()?.window ?: return@LaunchedEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !palette.isDark
            controller.isAppearanceLightNavigationBars = !palette.isDark
        }

        val progress = progressOrNull
        val activeState = gameStateHolder.value
        if (progress == null || activeState == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background),
            )
            return@HibikiTheme
        }

        Box(modifier = Modifier.fillMaxSize()) {
            HibikiCanvas(
                state = activeState,
                tiltProvider = remember(tiltState) { { tiltState.value } },
                paused = showChapterSheet,
                onDragStart = { pt ->
                    val beforeRoomId = gameStateHolder.value?.room?.id
                    applyReduce { GameReducer.onDragStart(it, pt) }
                    if (gameStateHolder.value?.phase is PlayPhase.Aiming) {
                        showCompletionBanner = false
                        if (beforeRoomId == 1 && !progress.hasShownAimHint) {
                            scope.launch {
                                progressStore.markAimHintShown()
                            }
                        }
                    }
                },
                onDragMove = { pt, cancelRadiusPx ->
                    applyReduce { GameReducer.onDragMove(it, pt, cancelRadiusPx) }
                },
                onDragEnd = {
                    applyReduce { GameReducer.onDragEnd(it) }
                },
                onFrame = { dtSec ->
                    applyReduce { GameReducer.onFrame(it, dtSec) }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Minimal edge-to-edge top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                        ),
                    )
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val roomLabel = RoomCatalog.formatRoomLabel(activeState.room)
                TextButton(
                    onClick = { showChapterSheet = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.ink),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.semantics {
                        contentDescription = "Room $roomLabel, open chapter selection"
                    },
                ) {
                    Text(
                        text = roomLabel,
                        fontFamily = FontFamily.Serif,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.8.sp,
                        color = palette.ink,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = {
                            val nextSound = !progress.soundEnabled
                            soundEngine.enabled = nextSound
                            scope.launch { progressStore.setSoundEnabled(nextSound) }
                        },
                    ) {
                        Icon(
                            imageVector = if (progress.soundEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = if (progress.soundEnabled) {
                                "Mute sound"
                            } else {
                                "Unmute sound"
                            },
                            tint = if (progress.soundEnabled) palette.ink else palette.inkMuted,
                        )
                    }

                    val nextTheme = when (progress.themeMode) {
                        ThemeMode.SYSTEM -> ThemeMode.WASHI
                        ThemeMode.WASHI -> ThemeMode.SUMI
                        ThemeMode.SUMI -> ThemeMode.SYSTEM
                    }
                    val themeIcon = when (progress.themeMode) {
                        ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
                        ThemeMode.WASHI -> Icons.Outlined.LightMode
                        ThemeMode.SUMI -> Icons.Outlined.DarkMode
                    }
                    val themeDescription = when (progress.themeMode) {
                        ThemeMode.SYSTEM -> "Theme: System default, switch to Washi light"
                        ThemeMode.WASHI -> "Theme: Washi light, switch to Sumi dark"
                        ThemeMode.SUMI -> "Theme: Sumi dark, switch to System default"
                    }
                    IconButton(
                        onClick = {
                            scope.launch { progressStore.setThemeMode(nextTheme) }
                        },
                    ) {
                        Icon(
                            imageVector = themeIcon,
                            contentDescription = themeDescription,
                            tint = palette.ink,
                        )
                    }
                }
            }

            // Whisper-quiet first-time Room 1 hint
            AnimatedVisibility(
                visible = activeState.room.id == 1 && !progress.hasShownAimHint && !showCompletionBanner,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                        ),
                    )
                    .padding(bottom = 26.dp),
            ) {
                Text(
                    text = "DRAG ANYWHERE TO AIM",
                    fontSize = 11.sp,
                    letterSpacing = 2.2.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.inkMuted.copy(alpha = 0.78f),
                )
            }

            // Serene completion banner when Room 50 is cleared
            AnimatedVisibility(
                visible = showCompletionBanner,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                        ),
                    )
                    .padding(horizontal = 24.dp, vertical = 18.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.sheetSurface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, palette.playfieldBorder),
                    shadowElevation = 2.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = 18.dp,
                            end = 8.dp,
                            top = 6.dp,
                            bottom = 6.dp,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = completionBannerText,
                            fontFamily = FontFamily.Serif,
                            fontSize = 14.sp,
                            color = palette.ink,
                        )
                        TextButton(
                            onClick = { showChapterSheet = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = palette.vermilion),
                        ) {
                            Text(
                                text = "Chapters",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        if (showChapterSheet) {
            ChapterSheet(
                currentRoomId = activeState.room.id,
                clearedRoomIds = progress.clearedRoomIds,
                hapticsEnabled = progress.hapticsEnabled,
                onSelectRoom = { roomId ->
                    gameStateHolder.value = GameReducer.loadRoom(RoomCatalog.roomById(roomId))
                    showCompletionBanner = false
                    showChapterSheet = false
                    scope.launch {
                        progressStore.setCurrentRoom(roomId)
                    }
                },
                onToggleHaptics = { enabled ->
                    haptics.enabled = enabled
                    scope.launch {
                        progressStore.setHapticsEnabled(enabled)
                    }
                },
                onResetProgress = {
                    gameStateHolder.value = GameReducer.loadRoom(RoomCatalog.roomById(1))
                    showCompletionBanner = false
                    showChapterSheet = false
                    scope.launch {
                        progressStore.resetProgress()
                    }
                },
                onDismiss = { showChapterSheet = false },
            )
        }
    }
}

private fun hapticPriority(event: PhysicsEvent): Int = when (event) {
    is PhysicsEvent.ShotEnded -> if (event.cleared) 8 else -1
    is PhysicsEvent.ChimeHit -> 7
    is PhysicsEvent.PortalWarp -> 6
    is PhysicsEvent.SwitchTriggered -> 5
    is PhysicsEvent.StoneBounce -> 4
    is PhysicsEvent.WallBounce -> 3
    is PhysicsEvent.GateBounce -> 2
    is PhysicsEvent.GatePass -> 1
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

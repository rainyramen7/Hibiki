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
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.derivedStateOf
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
import com.hibiki.app.audio.ChapterVoice
import com.hibiki.app.audio.SoundEngine
import com.hibiki.app.data.ProgressStore
import com.hibiki.app.data.ThemeMode
import com.hibiki.app.haptics.AndroidHapticsController
import com.hibiki.app.levels.RoomCatalog
import com.hibiki.app.physics.PhysicsEvent
import com.hibiki.app.physics.Room
import com.hibiki.app.sensors.TiltTracker
import com.hibiki.app.ui.components.ChapterSheet
import com.hibiki.app.ui.components.HibikiIcons
import com.hibiki.app.ui.game.GameReducer
import com.hibiki.app.ui.game.GameUiState
import com.hibiki.app.ui.game.HibikiCanvas
import com.hibiki.app.ui.game.PlayPhase
import com.hibiki.app.ui.game.ReduceResult
import com.hibiki.app.ui.theme.HibikiTheme
import com.hibiki.app.ui.theme.LocalHibikiPalette
import com.hibiki.app.ui.theme.toggledThemeMode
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
    var optimisticThemeMode by remember { mutableStateOf<ThemeMode?>(null) }

    LaunchedEffect(progressOrNull?.themeMode) {
        val persisted = progressOrNull?.themeMode ?: return@LaunchedEffect
        if (optimisticThemeMode == persisted) {
            optimisticThemeMode = null
        }
    }

    val gameStateHolder = remember { mutableStateOf<GameUiState?>(null) }
    var showChapterSheet by remember { mutableStateOf(false) }
    var showCompletionBanner by remember { mutableStateOf(false) }
    var completionBannerText by remember { mutableStateOf("All 50 Rooms Resonated") }

    val hasGameState by remember { derivedStateOf { gameStateHolder.value != null } }
    val currentRoom by remember { derivedStateOf { gameStateHolder.value?.room } }
    val stateProvider = remember {
        { gameStateHolder.value ?: RoomCatalog.roomById(1).let(GameReducer::loadRoom) }
    }
    val tiltProvider = remember(tiltState) { { tiltState.value } }

    DisposableEffect(lifecycleOwner, tiltTracker, soundEngine, showChapterSheet) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (!showChapterSheet) tiltTracker.start()
                Lifecycle.Event.ON_PAUSE -> {
                    tiltTracker.stop()
                    soundEngine.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (!showChapterSheet && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            tiltTracker.start()
        } else {
            tiltTracker.stop()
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

    fun loadRoomIntoState(room: Room) {
        soundEngine.setRoom(room)
        gameStateHolder.value = GameReducer.loadRoom(room)
    }

    // Hydrate initial room once when DataStore emits its first snapshot; never restart on pref toggles.
    val isProgressLoaded = progressOrNull != null
    LaunchedEffect(isProgressLoaded) {
        val loaded = progressOrNull ?: return@LaunchedEffect
        if (gameStateHolder.value == null) {
            loadRoomIntoState(RoomCatalog.roomById(loaded.currentRoomId))
        }
    }

    val soundEnabledPref = progressOrNull?.soundEnabled
    LaunchedEffect(soundEnabledPref) {
        if (soundEnabledPref != null) {
            soundEngine.enabled = soundEnabledPref
        }
    }

    val hapticsEnabledPref = progressOrNull?.hapticsEnabled
    LaunchedEffect(hapticsEnabledPref) {
        if (hapticsEnabledPref != null) {
            haptics.enabled = hapticsEnabledPref
        }
    }

    fun applyReduce(transform: (GameUiState) -> ReduceResult) {
        val current = gameStateHolder.value ?: return
        val result = transform(current)
        gameStateHolder.value = result.state

        if (current.phase !is PlayPhase.InFlight && result.state.phase is PlayPhase.InFlight) {
            soundEngine.onShotStarted()
        }
        val prevFlight = current.phase as? PlayPhase.InFlight
        if (
            prevFlight != null &&
            result.state.phase is PlayPhase.Resetting &&
            result.events.none { it is PhysicsEvent.ShotEnded }
        ) {
            soundEngine.onShotReset(hadChimeHits = prevFlight.puck.hitChimeIds.isNotEmpty())
        }

        if (result.aimTick) {
            haptics.onAimTick()
        }
        var bestHapticEvent: PhysicsEvent? = null
        var bestHapticPriority = 0
        for (event in result.events) {
            soundEngine.playEvent(event)
            val priority = hapticPriority(event)
            if (priority > bestHapticPriority) {
                bestHapticPriority = priority
                bestHapticEvent = event
            }
        }
        bestHapticEvent?.let(haptics::onEvent)
        result.roomClearedId?.let { clearedId ->
            scope.launch {
                progressStore.markRoomCleared(clearedId)
            }
        }
        if (result.advanceToNextRoom) {
            val nextId = RoomCatalog.nextRoomId(result.state.room.id)
            if (nextId != null) {
                loadRoomIntoState(RoomCatalog.roomById(nextId))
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
                loadRoomIntoState(result.state.room)
                showCompletionBanner = true
            }
        }
    }

    val activeThemeMode = optimisticThemeMode ?: progressOrNull?.themeMode ?: ThemeMode.SYSTEM
    HibikiTheme(themeMode = activeThemeMode) {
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
        val room = currentRoom
        if (progress == null || !hasGameState || room == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background),
            )
            return@HibikiTheme
        }

        Box(modifier = Modifier.fillMaxSize()) {
            HibikiCanvas(
                stateProvider = stateProvider,
                tiltProvider = tiltProvider,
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
                val roomLabel = RoomCatalog.formatRoomLabel(room)
                val chapterVoice = ChapterVoice.forChapter(room.chapterIndex)
                TextButton(
                    onClick = { showChapterSheet = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.ink),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.semantics {
                        contentDescription = "Room $roomLabel, ${chapterVoice.displaySubtitle}, open chapter selection"
                    },
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = roomLabel,
                            fontFamily = FontFamily.Serif,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.8.sp,
                            color = palette.ink,
                        )
                        Text(
                            text = chapterVoice.displaySubtitle,
                            fontSize = 11.sp,
                            letterSpacing = 0.5.sp,
                            color = palette.inkMuted,
                        )
                    }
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
                                HibikiIcons.VolumeUp
                            } else {
                                HibikiIcons.VolumeOff
                            },
                            contentDescription = if (progress.soundEnabled) {
                                "Mute sound"
                            } else {
                                "Unmute sound"
                            },
                            tint = if (progress.soundEnabled) palette.ink else palette.inkMuted,
                        )
                    }

                    val themeIcon = if (palette.isDark) {
                        HibikiIcons.LightMode
                    } else {
                        HibikiIcons.DarkMode
                    }
                    val themeDescription = if (palette.isDark) {
                        "Theme: Sumi dark, switch to Washi light"
                    } else {
                        "Theme: Washi light, switch to Sumi dark"
                    }
                    IconButton(
                        onClick = {
                            val nextTheme = toggledThemeMode(isCurrentlyDark = palette.isDark)
                            optimisticThemeMode = nextTheme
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
                visible = room.id == 1 && !progress.hasShownAimHint && !showCompletionBanner,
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
                currentRoomId = room.id,
                clearedRoomIds = progress.clearedRoomIds,
                hapticsEnabled = progress.hapticsEnabled,
                onSelectRoom = { roomId ->
                    loadRoomIntoState(RoomCatalog.roomById(roomId))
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
                    loadRoomIntoState(RoomCatalog.roomById(1))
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

package com.hibiki.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hibiki.app.audio.ChapterVoice
import com.hibiki.app.levels.ChapterInfo
import com.hibiki.app.levels.RoomCatalog
import com.hibiki.app.ui.theme.LocalHibikiPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterSheet(
    currentRoomId: Int,
    clearedRoomIds: Set<Int>,
    hapticsEnabled: Boolean,
    onSelectRoom: (Int) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onResetProgress: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalHibikiPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmingReset by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = {
            confirmingReset = false
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = palette.sheetSurface,
        contentColor = palette.ink,
        scrimColor = Color.Black.copy(alpha = if (palette.isDark) 0.65f else 0.32f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.playfieldBorder),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = "Hibiki · 響",
                    fontFamily = FontFamily.Serif,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.ink,
                )
                Text(
                    text = "${clearedRoomIds.size} / ${RoomCatalog.rooms.size}",
                    fontFamily = FontFamily.Serif,
                    fontSize = 15.sp,
                    color = palette.chimeBrass,
                )
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = palette.playfieldBorder.copy(alpha = 0.65f),
            )

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                for (chapter in RoomCatalog.chapters) {
                    ChapterRow(
                        chapter = chapter,
                        currentRoomId = currentRoomId,
                        clearedRoomIds = clearedRoomIds,
                        onSelectRoom = { roomId ->
                            confirmingReset = false
                            onSelectRoom(roomId)
                        },
                    )
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = palette.playfieldBorder.copy(alpha = 0.65f),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Haptics",
                        fontSize = 14.sp,
                        color = palette.ink,
                    )
                    Switch(
                        checked = hapticsEnabled,
                        onCheckedChange = onToggleHaptics,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.sheetSurface,
                            checkedTrackColor = palette.vermilion,
                            uncheckedThumbColor = palette.inkMuted,
                            uncheckedTrackColor = palette.playfield,
                            uncheckedBorderColor = palette.playfieldBorder,
                        ),
                    )
                }

                TextButton(
                    onClick = { confirmingReset = !confirmingReset },
                    colors = ButtonDefaults.textButtonColors(contentColor = palette.inkMuted),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Reset Progress",
                        fontSize = 13.sp,
                    )
                }
            }

            AnimatedVisibility(visible = confirmingReset) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.playfield,
                    border = BorderStroke(1.dp, palette.playfieldBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Reset all 50 rooms?",
                            fontSize = 13.sp,
                            color = palette.ink,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { confirmingReset = false },
                            colors = ButtonDefaults.textButtonColors(contentColor = palette.inkMuted),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(text = "Cancel", fontSize = 13.sp)
                        }
                        TextButton(
                            onClick = {
                                confirmingReset = false
                                onResetProgress()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = palette.vermilion),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "Reset",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: ChapterInfo,
    currentRoomId: Int,
    clearedRoomIds: Set<Int>,
    onSelectRoom: (Int) -> Unit,
) {
    val palette = LocalHibikiPalette.current
    val chapterVoice = ChapterVoice.forChapter(chapter.index)
    val chapterMaterial = palette.chimeMaterialFor(chapterVoice)
    val chapterCleared = chapter.roomIds.count { it in clearedRoomIds }
    val chapterTotal = chapter.roomIds.last - chapter.roomIds.first + 1

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(chapterMaterial.base),
                )
                Text(
                    text = "${chapter.romanNumeral} · ${chapter.name}",
                    fontFamily = FontFamily.Serif,
                    fontSize = 15.sp,
                    color = palette.ink,
                )
                Text(
                    text = chapterVoice.displaySubtitle,
                    fontSize = 11.sp,
                    color = palette.inkMuted,
                )
            }
            Text(
                text = "$chapterCleared / $chapterTotal",
                fontSize = 12.sp,
                color = palette.inkMuted,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (roomId in chapter.roomIds) {
                val isCleared = roomId in clearedRoomIds
                val isCurrent = roomId == currentRoomId
                val isUnlocked = RoomCatalog.isRoomUnlocked(roomId, clearedRoomIds)
                val isSelectable = isCleared || isUnlocked
                val roomLabel = remember(roomId) {
                    RoomCatalog.formatRoomLabel(RoomCatalog.roomById(roomId))
                }
                val statusLabel = when {
                    isCurrent && isCleared -> "current, cleared"
                    isCurrent -> "current"
                    isCleared -> "cleared"
                    isUnlocked -> "unlocked"
                    else -> "locked"
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(CircleShape)
                        .semantics {
                            contentDescription = "Room $roomLabel, $statusLabel"
                        }
                        .clickable(
                            enabled = isSelectable,
                            role = Role.Button,
                            onClick = { onSelectRoom(roomId) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(22.dp)) {
                        when {
                            isCurrent -> {
                                drawCircle(
                                    color = palette.vermilion,
                                    radius = 8.5.dp.toPx(),
                                    style = Stroke(width = 2.dp.toPx()),
                                )
                                if (isCleared) {
                                    drawCircle(
                                        color = palette.chimeBrass,
                                        radius = 4.5.dp.toPx(),
                                    )
                                } else {
                                    drawCircle(
                                        color = palette.vermilion.copy(alpha = 0.55f),
                                        radius = 2.6.dp.toPx(),
                                    )
                                }
                            }

                            isCleared -> {
                                drawCircle(
                                    color = palette.chimeBrass,
                                    radius = 6.5.dp.toPx(),
                                )
                            }

                            isUnlocked -> {
                                drawCircle(
                                    color = palette.ink.copy(alpha = 0.80f),
                                    radius = 6.dp.toPx(),
                                    style = Stroke(width = 1.6.dp.toPx()),
                                )
                            }

                            else -> {
                                drawCircle(
                                    color = palette.inkMuted.copy(alpha = 0.25f),
                                    radius = 3.6.dp.toPx(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

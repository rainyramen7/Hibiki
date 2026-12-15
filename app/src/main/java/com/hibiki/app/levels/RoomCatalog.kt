package com.hibiki.app.levels

import com.hibiki.app.physics.Room

data class ChapterInfo(
    val index: Int,
    val romanNumeral: String,
    val name: String,
    val roomIds: IntRange,
)

object RoomCatalog {

    val chapters: List<ChapterInfo> = listOf(
        ChapterInfo(index = 0, romanNumeral = "I", name = "Angle", roomIds = 1..10),
        ChapterInfo(index = 1, romanNumeral = "II", name = "Stone", roomIds = 11..20),
        ChapterInfo(index = 2, romanNumeral = "III", name = "Gate", roomIds = 21..30),
        ChapterInfo(index = 3, romanNumeral = "IV", name = "Fold", roomIds = 31..40),
        ChapterInfo(index = 4, romanNumeral = "V", name = "Resonance", roomIds = 41..50),
    )

    val rooms: List<Room> = (
        Chapter1Angle.rooms +
            Chapter2Stone.rooms +
            Chapter3Gate.rooms +
            Chapter4Fold.rooms +
            Chapter5Resonance.rooms
        ).sortedBy { it.id }

    private val roomsById: Map<Int, Room> = rooms.associateBy { it.id }

    fun roomById(id: Int): Room =
        roomsById[id] ?: throw IllegalArgumentException("Unknown room id: $id")

    fun formatRoomLabel(room: Room): String {
        val roman = chapters.getOrNull(room.chapterIndex)?.romanNumeral
            ?: throw IllegalArgumentException("Unknown chapterIndex: ${room.chapterIndex}")
        val padded = room.numberInChapter.toString().padStart(2, '0')
        return "$roman · $padded"
    }

    fun nextRoomId(currentId: Int): Int? {
        val index = rooms.indexOfFirst { it.id == currentId }
        if (index < 0) return null
        return rooms.getOrNull(index + 1)?.id
    }

    fun isRoomUnlocked(roomId: Int, clearedIds: Set<Int>): Boolean {
        if (roomId !in 1..rooms.size) return false
        if (roomId in clearedIds) return true
        val frontier = (1..rooms.size).firstOrNull { it !in clearedIds } ?: rooms.size
        return roomId <= frontier + 2
    }
}

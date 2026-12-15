package com.hibiki.app.levels

import com.hibiki.app.physics.ChimeTarget
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.Vec2
import com.hibiki.app.physics.WallSegment

object Chapter1Angle {

    val rooms: List<Room> = listOf(
        // I · 01 — First Tone: calm vertical corridor introducing drag-anywhere aiming and 3-note phrase
        Room(
            id = 1,
            chapterIndex = 0,
            numberInChapter = 1,
            spawn = Vec2(500f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 960f)),
                ChimeTarget("c2", Vec2(500f, 680f)),
                ChimeTarget("c3", Vec2(500f, 400f)),
            ),
            walls = listOf(
                WallSegment(Vec2(260f, 340f), Vec2(260f, 1080f)),
                WallSegment(Vec2(740f, 340f), Vec2(740f, 1080f)),
            ),
        ),
        // I · 02 — Single Shelf Bank: first 1-bounce off the right boundary wall
        Room(
            id = 2,
            chapterIndex = 0,
            numberInChapter = 2,
            spawn = Vec2(240f, 1220f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(660f, 460f)),
                ChimeTarget("c2", Vec2(360f, 250f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 820f), Vec2(640f, 820f)),
            ),
        ),
        // I · 03 — Roof Mirror: crisp 45° interior ink wall reflection
        Room(
            id = 3,
            chapterIndex = 0,
            numberInChapter = 3,
            spawn = Vec2(760f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(760f, 900f)),
                ChimeTarget("c2", Vec2(480f, 485f)),
                ChimeTarget("c3", Vec2(220f, 485f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 740f), Vec2(620f, 740f)),
                WallSegment(Vec2(580f, 280f), Vec2(900f, 600f)),
            ),
        ),
        // I · 04 — Z-Corridor: 2-bank staggered shelves with generous clearances
        Room(
            id = 4,
            chapterIndex = 0,
            numberInChapter = 4,
            spawn = Vec2(320f, 1180f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(640f, 695f)),
                ChimeTarget("c2", Vec2(220f, 492f)),
                ChimeTarget("c3", Vec2(240f, 287f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 960f), Vec2(560f, 960f)),
                WallSegment(Vec2(440f, 540f), Vec2(1000f, 540f)),
            ),
        ),
        // I · 05 — Sanctuary Gable: symmetric roof prism sweeping chimes behind central shield
        Room(
            id = 5,
            chapterIndex = 0,
            numberInChapter = 5,
            spawn = Vec2(500f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(680f, 545f)),
                ChimeTarget("c2", Vec2(500f, 515f)),
                ChimeTarget("c3", Vec2(320f, 485f)),
            ),
            walls = listOf(
                WallSegment(Vec2(320f, 860f), Vec2(680f, 860f)),
                WallSegment(Vec2(160f, 440f), Vec2(500f, 220f)),
                WallSegment(Vec2(500f, 220f), Vec2(840f, 440f)),
                WallSegment(Vec2(80f, 640f), Vec2(160f, 440f)),
                WallSegment(Vec2(920f, 640f), Vec2(840f, 440f)),
            ),
        ),
        // I · 06 — Open Courtyard: 3-bank rebound over top doorway into walled box
        Room(
            id = 6,
            chapterIndex = 0,
            numberInChapter = 6,
            spawn = Vec2(500f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 480f)),
                ChimeTarget("c2", Vec2(410f, 630f)),
                ChimeTarget("c3", Vec2(490f, 810f)),
            ),
            walls = listOf(
                WallSegment(Vec2(360f, 460f), Vec2(410f, 460f)),
                WallSegment(Vec2(590f, 460f), Vec2(640f, 460f)),
                WallSegment(Vec2(360f, 460f), Vec2(360f, 920f)),
                WallSegment(Vec2(640f, 460f), Vec2(640f, 920f)),
                WallSegment(Vec2(360f, 920f), Vec2(640f, 920f)),
            ),
        ),
        // I · 07 — Orthogonal Spiral: 3 crisp 45° corner mirrors around 4 chimes
        Room(
            id = 7,
            chapterIndex = 0,
            numberInChapter = 7,
            spawn = Vec2(240f, 1100f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(240f, 760f)),
                ChimeTarget("c2", Vec2(500f, 425f)),
                ChimeTarget("c3", Vec2(760f, 640f)),
                ChimeTarget("c4", Vec2(460f, 835f)),
            ),
            walls = listOf(
                WallSegment(Vec2(120f, 520f), Vec2(360f, 280f)),
                WallSegment(Vec2(640f, 280f), Vec2(880f, 520f)),
                WallSegment(Vec2(640f, 980f), Vec2(880f, 740f)),
            ),
        ),
        // I · 08 — Hourglass Dome: thread the waist to rebound across the upper dome
        Room(
            id = 8,
            chapterIndex = 0,
            numberInChapter = 8,
            spawn = Vec2(500f, 1180f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(540f, 760f)),
                ChimeTarget("c2", Vec2(500f, 360f)),
                ChimeTarget("c3", Vec2(320f, 360f)),
            ),
            walls = listOf(
                WallSegment(Vec2(140f, 480f), Vec2(350f, 760f)),
                WallSegment(Vec2(350f, 760f), Vec2(140f, 1080f)),
                WallSegment(Vec2(860f, 480f), Vec2(650f, 760f)),
                WallSegment(Vec2(650f, 760f), Vec2(860f, 1080f)),
                WallSegment(Vec2(140f, 480f), Vec2(360f, 260f)),
                WallSegment(Vec2(360f, 260f), Vec2(640f, 260f)),
                WallSegment(Vec2(640f, 260f), Vec2(860f, 480f)),
            ),
        ),
        // I · 09 — Split Cloister: bank around left gap over central spine into east wing
        Room(
            id = 9,
            chapterIndex = 0,
            numberInChapter = 9,
            spawn = Vec2(200f, 960f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(660f, 136f)),
                ChimeTarget("c2", Vec2(860f, 344f)),
                ChimeTarget("c3", Vec2(720f, 484f)),
            ),
            walls = listOf(
                WallSegment(Vec2(500f, 380f), Vec2(500f, 1220f)),
                WallSegment(Vec2(220f, 820f), Vec2(500f, 820f)),
            ),
        ),
        // I · 10 — Sanctuary Diamond: 4-wall diamond orbit around central ink altar
        Room(
            id = 10,
            chapterIndex = 0,
            numberInChapter = 10,
            spawn = Vec2(500f, 1100f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(780f, 820f)),
                ChimeTarget("c2", Vec2(640f, 476f)),
                ChimeTarget("c3", Vec2(320f, 480f)),
                ChimeTarget("c4", Vec2(260f, 824f)),
            ),
            walls = listOf(
                WallSegment(Vec2(100f, 300f), Vec2(900f, 300f)),
                WallSegment(Vec2(900f, 300f), Vec2(900f, 1260f)),
                WallSegment(Vec2(100f, 1260f), Vec2(900f, 1260f)),
                WallSegment(Vec2(100f, 300f), Vec2(100f, 1260f)),
                WallSegment(Vec2(340f, 700f), Vec2(660f, 700f)),
                WallSegment(Vec2(500f, 580f), Vec2(500f, 820f)),
            ),
        ),
    )
}

package com.hibiki.app.levels

import com.hibiki.app.physics.ChimeTarget
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.StoneBumper
import com.hibiki.app.physics.Vec2
import com.hibiki.app.physics.WallSegment

object Chapter2Stone {

    val rooms: List<Room> = listOf(
        // II · 01 — First Pebble: single river stone turns an upward shot cleanly left across open chimes
        Room(
            id = 11,
            chapterIndex = 1,
            numberInChapter = 1,
            spawn = Vec2(660f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(430f, 584f)),
                ChimeTarget("c2", Vec2(200f, 584f)),
            ),
            walls = listOf(
                WallSegment(Vec2(120f, 840f), Vec2(520f, 840f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(724f, 520f), radius = 72f),
            ),
        ),
        // II · 02 — Grazing Arc: oblique stone glance lifting across low, mid, and high bowls
        Room(
            id = 12,
            chapterIndex = 1,
            numberInChapter = 2,
            spawn = Vec2(680f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(680f, 920f)),
                ChimeTarget("c2", Vec2(470f, 490f)),
                ChimeTarget("c3", Vec2(250f, 405f)),
            ),
            walls = listOf(
                WallSegment(Vec2(120f, 760f), Vec2(540f, 760f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(756f, 520f), radius = 74f),
            ),
        ),
        // II · 03 — Mirror & Pebble: river stone into 45° ink mirror climbing the western garden
        Room(
            id = 13,
            chapterIndex = 1,
            numberInChapter = 3,
            spawn = Vec2(740f, 1140f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(540f, 846f)),
                ChimeTarget("c2", Vec2(360f, 620f)),
                ChimeTarget("c3", Vec2(360f, 410f)),
            ),
            walls = listOf(
                WallSegment(Vec2(240f, 726f), Vec2(400f, 886f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(806f, 780f), radius = 76f),
            ),
        ),
        // II · 04 — Garden Sanctuary: bank off an upper-right pebble over a serene horizontal shelf
        Room(
            id = 14,
            chapterIndex = 1,
            numberInChapter = 4,
            spawn = Vec2(740f, 1220f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 490f)),
                ChimeTarget("c2", Vec2(220f, 532f)),
            ),
            walls = listOf(
                WallSegment(Vec2(80f, 840f), Vec2(620f, 840f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(800f, 380f), radius = 74f),
            ),
        ),
        // II · 05 — Open Archway: clean 50° stone deflection threading a wide vertical garden doorway
        Room(
            id = 15,
            chapterIndex = 1,
            numberInChapter = 5,
            spawn = Vec2(760f, 1200f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(760f, 990f)),
                ChimeTarget("c2", Vec2(440f, 722f)),
                ChimeTarget("c3", Vec2(220f, 657f)),
            ),
            walls = listOf(
                WallSegment(Vec2(560f, 260f), Vec2(560f, 590f)),
                WallSegment(Vec2(560f, 920f), Vec2(560f, 1260f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(834f, 760f), radius = 76f),
            ),
        ),
        // II · 06 — High Horizon: tall ascent onto a corner boulder sweeping across the upper skyline
        Room(
            id = 16,
            chapterIndex = 1,
            numberInChapter = 6,
            spawn = Vec2(780f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(780f, 900f)),
                ChimeTarget("c2", Vec2(530f, 415f)),
                ChimeTarget("c3", Vec2(250f, 385f)),
            ),
            walls = listOf(
                WallSegment(Vec2(120f, 760f), Vec2(620f, 760f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(850f, 380f), radius = 76f),
            ),
        ),
        // II · 07 — Courtyard Echo: river stone rebounds off the east boundary across the full room
        Room(
            id = 17,
            chapterIndex = 1,
            numberInChapter = 7,
            spawn = Vec2(320f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(620f, 703f)),
                ChimeTarget("c2", Vec2(680f, 382f)),
                ChimeTarget("c3", Vec2(380f, 237f)),
            ),
            walls = listOf(
                WallSegment(Vec2(480f, 960f), Vec2(920f, 960f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(244f, 800f), radius = 72f),
            ),
        ),
        // II · 08 — Behind the Monolith: zero interior walls; bank off the east border onto a lone boulder
        Room(
            id = 18,
            chapterIndex = 1,
            numberInChapter = 8,
            spawn = Vec2(680f, 1120f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(840f, 1023f)),
                ChimeTarget("c2", Vec2(676f, 540f)),
                ChimeTarget("c3", Vec2(682f, 340f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(580f, 795f), radius = 84f),
            ),
        ),
        // II · 09 — Twin River Stones: wide 2-stone relay sweeping across the courtyard then climbing north
        Room(
            id = 19,
            chapterIndex = 1,
            numberInChapter = 9,
            spawn = Vec2(280f, 1130f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(280f, 970f)),
                ChimeTarget("c2", Vec2(465f, 879f)),
                ChimeTarget("c3", Vec2(650f, 650f)),
            ),
            walls = listOf(
                WallSegment(Vec2(370f, 1050f), Vec2(570f, 1050f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(211f, 810f), radius = 80f),
                StoneBumper(Vec2(719f, 948f), radius = 80f),
            ),
        ),
        // II · 10 — Zen Courtyard: Chapter II finale chaining two wide river stones across the garden
        Room(
            id = 20,
            chapterIndex = 1,
            numberInChapter = 10,
            spawn = Vec2(780f, 1040f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(620f, 884f)),
                ChimeTarget("c2", Vec2(465f, 884f)),
                ChimeTarget("c3", Vec2(354f, 680f)),
            ),
            walls = listOf(
                WallSegment(Vec2(440f, 1030f), Vec2(680f, 1030f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(854f, 810f), radius = 86f),
                StoneBumper(Vec2(280f, 958f), radius = 86f),
            ),
        ),
    )
}

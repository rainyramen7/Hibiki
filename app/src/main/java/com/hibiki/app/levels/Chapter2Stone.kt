package com.hibiki.app.levels

import com.hibiki.app.physics.ChimeTarget
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.StoneBumper
import com.hibiki.app.physics.Vec2
import com.hibiki.app.physics.WallSegment

object Chapter2Stone {

    val rooms: List<Room> = listOf(
        // II · 01 — First Pebble: single ceramic stone deflects upward shot 90° left across sheltered chimes
        Room(
            id = 11,
            chapterIndex = 1,
            numberInChapter = 1,
            spawn = Vec2(500f, 1140f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(360f, 892f)),
                ChimeTarget("c2", Vec2(220f, 892f)),
            ),
            walls = listOf(
                WallSegment(Vec2(120f, 1000f), Vec2(450f, 1000f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(572f, 820f), radius = 84f),
            ),
        ),
        // II · 02 — Twin Pebbles: deflect off lower-right stone through sheltered chimes
        Room(
            id = 12,
            chapterIndex = 1,
            numberInChapter = 2,
            spawn = Vec2(500f, 1080f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 960f)),
                ChimeTarget("c2", Vec2(380f, 862f)),
                ChimeTarget("c3", Vec2(260f, 830f)),
            ),
            walls = listOf(
                WallSegment(Vec2(140f, 960f), Vec2(440f, 960f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(582f, 810f), radius = 86f),
                StoneBumper(Vec2(240f, 640f), radius = 72f),
            ),
        ),
        // II · 03 — Cushion & Stone: shallow stone bounce onto 45° mirror up through close chimes
        Room(
            id = 13,
            chapterIndex = 1,
            numberInChapter = 3,
            spawn = Vec2(620f, 1020f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(520f, 864f)),
                ChimeTarget("c2", Vec2(385f, 760f)),
                ChimeTarget("c3", Vec2(385f, 660f)),
            ),
            walls = listOf(
                WallSegment(Vec2(270f, 770f), Vec2(430f, 930f)),
                WallSegment(Vec2(160f, 930f), Vec2(555f, 930f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(700f, 788f), radius = 92f),
            ),
        ),
        // II · 04 — Pebble Pocket: bank off upper-right stone over walled pocket
        Room(
            id = 14,
            chapterIndex = 1,
            numberInChapter = 4,
            spawn = Vec2(680f, 1200f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(450f, 470f)),
                ChimeTarget("c2", Vec2(280f, 520f)),
            ),
            walls = listOf(
                WallSegment(Vec2(140f, 700f), Vec2(540f, 700f)),
                WallSegment(Vec2(540f, 520f), Vec2(540f, 700f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(740f, 500f), radius = 86f),
                StoneBumper(Vec2(220f, 880f), radius = 64f),
            ),
        ),
        // II · 05 — Stone Gatehouse: deflect off stone flank through twin-wall gatehouse
        Room(
            id = 15,
            chapterIndex = 1,
            numberInChapter = 5,
            spawn = Vec2(440f, 1060f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(475f, 955f)),
                ChimeTarget("c2", Vec2(350f, 750f)),
                ChimeTarget("c3", Vec2(250f, 675f)),
            ),
            walls = listOf(
                WallSegment(Vec2(200f, 950f), Vec2(410f, 950f)),
                WallSegment(Vec2(0f, 740f), Vec2(210f, 740f)),
                WallSegment(Vec2(430f, 740f), Vec2(1000f, 740f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(618f, 840f), radius = 88f),
                StoneBumper(Vec2(220f, 520f), radius = 70f),
            ),
        ),
        // II · 06 — Corner Boulder: upper stone reflects across high horizontal corridor
        Room(
            id = 16,
            chapterIndex = 1,
            numberInChapter = 6,
            spawn = Vec2(780f, 1180f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(780f, 840f)),
                ChimeTarget("c2", Vec2(540f, 400f)),
                ChimeTarget("c3", Vec2(360f, 400f)),
            ),
            walls = listOf(
                WallSegment(Vec2(140f, 720f), Vec2(640f, 720f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(845f, 470f), radius = 88f),
            ),
        ),
        // II · 07 — Cushion Echo: stone deflects right into 45° corner wall, rising through chimes
        Room(
            id = 17,
            chapterIndex = 1,
            numberInChapter = 7,
            spawn = Vec2(500f, 1040f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(640f, 932f)),
                ChimeTarget("c2", Vec2(763f, 790f)),
                ChimeTarget("c3", Vec2(763f, 700f)),
            ),
            walls = listOf(
                WallSegment(Vec2(680f, 1040f), Vec2(880f, 840f)),
                WallSegment(Vec2(560f, 830f), Vec2(710f, 830f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(419f, 852f), radius = 96f),
            ),
        ),
        // II · 08 — Lanterns Behind the Boulder: bounce off boulder shoulder into mirror behind it
        Room(
            id = 18,
            chapterIndex = 1,
            numberInChapter = 8,
            spawn = Vec2(430f, 1040f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(350f, 898f)),
                ChimeTarget("c2", Vec2(303f, 730f)),
                ChimeTarget("c3", Vec2(303f, 600f)),
            ),
            walls = listOf(
                WallSegment(Vec2(160f, 780f), Vec2(360f, 980f)),
                WallSegment(Vec2(180f, 480f), Vec2(640f, 480f)),
                WallSegment(Vec2(370f, 990f), Vec2(410f, 990f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(510f, 820f), radius = 94f),
            ),
        ),
        // II · 09 — Triad Garden: 3-stone Zen garden with stone-to-chime-to-stone phrase
        Room(
            id = 19,
            chapterIndex = 1,
            numberInChapter = 9,
            spawn = Vec2(380f, 1040f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 892f)),
                ChimeTarget("c2", Vec2(620f, 892f)),
                ChimeTarget("c3", Vec2(694f, 780f)),
            ),
            walls = listOf(
                WallSegment(Vec2(460f, 990f), Vec2(680f, 990f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(308f, 820f), radius = 84f),
                StoneBumper(Vec2(760f, 960f), radius = 76f),
                StoneBumper(Vec2(460f, 520f), radius = 74f),
            ),
        ),
        // II · 10 — Zen Courtyard: 4-stone courtyard finale with crisp stone-to-mirror sweep
        Room(
            id = 20,
            chapterIndex = 1,
            numberInChapter = 10,
            spawn = Vec2(500f, 1050f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 960f)),
                ChimeTarget("c2", Vec2(420f, 852f)),
                ChimeTarget("c3", Vec2(377f, 720f)),
                ChimeTarget("c4", Vec2(377f, 600f)),
            ),
            walls = listOf(
                WallSegment(Vec2(140f, 940f), Vec2(470f, 940f)),
                WallSegment(Vec2(240f, 740f), Vec2(420f, 920f)),
                WallSegment(Vec2(120f, 320f), Vec2(120f, 880f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(581f, 771f), radius = 96f),
                StoneBumper(Vec2(780f, 780f), radius = 74f),
                StoneBumper(Vec2(560f, 480f), radius = 74f),
                StoneBumper(Vec2(760f, 420f), radius = 74f),
            ),
        ),
    )
}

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
        // II · 02 — Grazing Curve: oblique stone glance across sheltered chimes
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
            ),
        ),
        // II · 05 — Stone Gatehouse: deflect off stone flank through twin-wall gatehouse
        Room(
            id = 15,
            chapterIndex = 1,
            numberInChapter = 5,
            spawn = Vec2(440f, 1040f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(475f, 950f)),
                ChimeTarget("c2", Vec2(355f, 750f)),
                ChimeTarget("c3", Vec2(265f, 685f)),
            ),
            walls = listOf(
                WallSegment(Vec2(200f, 950f), Vec2(410f, 950f)),
                WallSegment(Vec2(0f, 740f), Vec2(190f, 740f)),
                WallSegment(Vec2(450f, 740f), Vec2(1000f, 740f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(618f, 840f), radius = 88f),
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
        // II · 07 — Wall Rebound Pebble: stone deflects into vertical east wall and back across chimes
        Room(
            id = 17,
            chapterIndex = 1,
            numberInChapter = 7,
            spawn = Vec2(500f, 1040f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(595f, 885f)),
                ChimeTarget("c2", Vec2(595f, 795f)),
                ChimeTarget("c3", Vec2(510f, 745f)),
            ),
            walls = listOf(
                WallSegment(Vec2(700f, 580f), Vec2(700f, 980f)),
                WallSegment(Vec2(530f, 975f), Vec2(700f, 975f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(404f, 850f), radius = 96f),
            ),
        ),
        // II · 08 — Lanterns Behind the Boulder: bank off east wall onto top-back of central boulder
        Room(
            id = 18,
            chapterIndex = 1,
            numberInChapter = 8,
            spawn = Vec2(500f, 1020f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(630f, 850f)),
                ChimeTarget("c2", Vec2(540f, 540f)),
                ChimeTarget("c3", Vec2(520f, 455f)),
            ),
            walls = listOf(
                WallSegment(Vec2(720f, 420f), Vec2(720f, 940f)),
                WallSegment(Vec2(280f, 420f), Vec2(280f, 940f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(500f, 740f), radius = 96f),
            ),
        ),
        // II · 09 — Stone Bridge: twin-stone relay deflecting horizontally then sharply upward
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
            ),
        ),
        // II · 10 — Zen Courtyard: Chapter II Finale chaining two large stones across 4 chimes
        Room(
            id = 20,
            chapterIndex = 1,
            numberInChapter = 10,
            spawn = Vec2(500f, 1120f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 1055f)),
                ChimeTarget("c2", Vec2(465f, 971f)),
                ChimeTarget("c3", Vec2(380f, 962f)),
                ChimeTarget("c4", Vec2(348f, 888f)),
            ),
            walls = listOf(
                WallSegment(Vec2(320f, 1015f), Vec2(455f, 1015f)),
                WallSegment(Vec2(140f, 760f), Vec2(680f, 760f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(576f, 890f), radius = 96f),
                StoneBumper(Vec2(205f, 1005f), radius = 96f),
            ),
        ),
    )
}

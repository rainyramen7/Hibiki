package com.hibiki.app.levels

import com.hibiki.app.physics.ChimeTarget
import com.hibiki.app.physics.PortalPair
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.Vec2
import com.hibiki.app.physics.WallSegment

object Chapter4Fold {

    val rooms: List<Room> = listOf(
        // IV · 01 — First Fold: warp across sealed floor, rebound off 45° mirror across chimes
        Room(
            id = 31,
            chapterIndex = 3,
            numberInChapter = 1,
            spawn = Vec2(500f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 425f)),
                ChimeTarget("c2", Vec2(760f, 425f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 820f), Vec2(1000f, 820f)),
                WallSegment(Vec2(100f, 540f), Vec2(380f, 260f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(500f, 960f), Vec2(240f, 620f)),
            ),
        ),
        // IV · 02 — Bank Into Fold: bounce off right boundary into sheltered portal, emerge upstairs
        Room(
            id = 32,
            chapterIndex = 3,
            numberInChapter = 2,
            spawn = Vec2(280f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(540f, 470f)),
                ChimeTarget("c2", Vec2(320f, 320f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 940f), Vec2(540f, 940f)),
                WallSegment(Vec2(0f, 700f), Vec2(1000f, 700f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(320f, 800f), Vec2(760f, 580f)),
            ),
        ),
        // IV · 03 — Mirror Edge Fold: enter portal right-upward, emerge near east wall & bank left
        Room(
            id = 33,
            chapterIndex = 3,
            numberInChapter = 3,
            spawn = Vec2(340f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(490f, 1090f)),
                ChimeTarget("c2", Vec2(760f, 260f)),
                ChimeTarget("c3", Vec2(620f, 120f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 760f), Vec2(1000f, 760f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(620f, 960f), Vec2(820f, 620f)),
            ),
        ),
        // IV · 04 — Sealed Vault: warp directly inside closed ink box and ricochet inside
        Room(
            id = 34,
            chapterIndex = 3,
            numberInChapter = 4,
            spawn = Vec2(500f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(580f, 460f)),
                ChimeTarget("c2", Vec2(460f, 320f)),
                ChimeTarget("c3", Vec2(320f, 500f)),
            ),
            walls = listOf(
                WallSegment(Vec2(200f, 220f), Vec2(800f, 220f)),
                WallSegment(Vec2(800f, 220f), Vec2(800f, 740f)),
                WallSegment(Vec2(200f, 740f), Vec2(800f, 740f)),
                WallSegment(Vec2(200f, 220f), Vec2(200f, 740f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(560f, 980f), Vec2(420f, 620f)),
            ),
        ),
        // IV · 05 — Twin Folds: three-tier cascade requiring top-wall bounce over inner divider
        Room(
            id = 35,
            chapterIndex = 3,
            numberInChapter = 5,
            spawn = Vec2(260f, 1300f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(470f, 720f)),
                ChimeTarget("c2", Vec2(400f, 160f)),
                ChimeTarget("c3", Vec2(780f, 280f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 980f), Vec2(1000f, 980f)),
                WallSegment(Vec2(0f, 500f), Vec2(1000f, 500f)),
                WallSegment(Vec2(620f, 180f), Vec2(620f, 500f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(740f, 1100f), Vec2(220f, 820f)),
                PortalPair("p2", Vec2(720f, 620f), Vec2(180f, 240f)),
            ),
        ),
        // IV · 06 — Corner Relay: bank off diagonal wall into portal, emerge into twin-wall corridor
        Room(
            id = 36,
            chapterIndex = 3,
            numberInChapter = 6,
            spawn = Vec2(240f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(760f, 1060f)),
                ChimeTarget("c2", Vec2(320f, 440f)),
                ChimeTarget("c3", Vec2(640f, 280f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 800f), Vec2(1000f, 800f)),
                WallSegment(Vec2(140f, 200f), Vec2(140f, 640f)),
                WallSegment(Vec2(140f, 200f), Vec2(820f, 200f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(580f, 960f), Vec2(360f, 620f)),
            ),
        ),
        // IV · 07 — Diamond Shrine: warp inside rotated diamond enclosure
        Room(
            id = 37,
            chapterIndex = 3,
            numberInChapter = 7,
            spawn = Vec2(500f, 1280f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(580f, 460f)),
                ChimeTarget("c2", Vec2(460f, 340f)),
                ChimeTarget("c3", Vec2(320f, 540f)),
            ),
            walls = listOf(
                WallSegment(Vec2(500f, 180f), Vec2(860f, 540f)),
                WallSegment(Vec2(860f, 540f), Vec2(500f, 900f)),
                WallSegment(Vec2(500f, 900f), Vec2(140f, 540f)),
                WallSegment(Vec2(140f, 540f), Vec2(500f, 180f)),
                WallSegment(Vec2(180f, 1080f), Vec2(540f, 1080f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(280f, 960f), Vec2(420f, 620f)),
            ),
        ),
        // IV · 08 — Crossed Cloister: four-quadrant ink cross connected by two crossed portals
        Room(
            id = 38,
            chapterIndex = 3,
            numberInChapter = 8,
            spawn = Vec2(240f, 1280f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(800f, 500f)),
                ChimeTarget("c2", Vec2(260f, 360f)),
                ChimeTarget("c3", Vec2(200f, 580f)),
            ),
            walls = listOf(
                WallSegment(Vec2(500f, 120f), Vec2(500f, 1380f)),
                WallSegment(Vec2(80f, 760f), Vec2(920f, 760f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(340f, 940f), Vec2(640f, 620f)),
                PortalPair("p2", Vec2(780f, 240f), Vec2(380f, 240f)),
            ),
        ),
        // IV · 09 — Origami Loop: lower wall bank into portal, sweeping upper mirror gallery
        Room(
            id = 39,
            chapterIndex = 3,
            numberInChapter = 9,
            spawn = Vec2(260f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(780f, 1060f)),
                ChimeTarget("c2", Vec2(460f, 380f)),
                ChimeTarget("c3", Vec2(680f, 380f)),
                ChimeTarget("c4", Vec2(760f, 600f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 820f), Vec2(1000f, 820f)),
                WallSegment(Vec2(140f, 500f), Vec2(420f, 220f)),
                WallSegment(Vec2(660f, 220f), Vec2(940f, 500f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(560f, 940f), Vec2(260f, 640f)),
            ),
        ),
        // IV · 10 — Origami Horizon: twin portal weave across symmetric chevron mirrors
        Room(
            id = 40,
            chapterIndex = 3,
            numberInChapter = 10,
            spawn = Vec2(500f, 1280f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(720f, 1060f)),
                ChimeTarget("c2", Vec2(280f, 680f)),
                ChimeTarget("c3", Vec2(500f, 460f)),
                ChimeTarget("c4", Vec2(720f, 340f)),
                ChimeTarget("c5", Vec2(340f, 240f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 860f), Vec2(1000f, 860f)),
                WallSegment(Vec2(120f, 420f), Vec2(460f, 420f)),
                WallSegment(Vec2(620f, 540f), Vec2(880f, 280f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(820f, 980f), Vec2(220f, 740f)),
                PortalPair("p2", Vec2(700f, 560f), Vec2(500f, 260f)),
            ),
        ),
    )
}

package com.hibiki.app.levels

import com.hibiki.app.physics.ChimeTarget
import com.hibiki.app.physics.OneWayGate
import com.hibiki.app.physics.PortalPair
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.StoneBumper
import com.hibiki.app.physics.SwitchTrigger
import com.hibiki.app.physics.ToggleWall
import com.hibiki.app.physics.Vec2
import com.hibiki.app.physics.WallSegment

object Chapter5Resonance {

    val rooms: List<Room> = listOf(
        // V · 01 — Stone & Gate: enter one-way bamboo gate, bounce off stone onto gate's solid back
        Room(
            id = 41,
            chapterIndex = 4,
            numberInChapter = 1,
            spawn = Vec2(460f, 1140f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(620f, 720f)),
                ChimeTarget("c2", Vec2(440f, 760f)),
                ChimeTarget("c3", Vec2(240f, 640f)),
            ),
            walls = listOf(
                WallSegment(Vec2(140f, 340f), Vec2(140f, 880f)),
                WallSegment(Vec2(860f, 340f), Vec2(860f, 880f)),
                WallSegment(Vec2(140f, 340f), Vec2(860f, 340f)),
                WallSegment(Vec2(0f, 880f), Vec2(140f, 880f)),
                WallSegment(Vec2(860f, 880f), Vec2(1000f, 880f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(580f, 580f), radius = 84f),
            ),
            gates = listOf(
                OneWayGate(Vec2(140f, 880f), Vec2(860f, 880f), passNormal = Vec2(0f, -1f)),
            ),
        ),
        // V · 02 — Fold & Stone: warp through portal onto right flank of stone, sweeping chimes
        Room(
            id = 42,
            chapterIndex = 4,
            numberInChapter = 2,
            spawn = Vec2(500f, 1220f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(440f, 380f)),
                ChimeTarget("c2", Vec2(620f, 380f)),
                ChimeTarget("c3", Vec2(800f, 380f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 820f), Vec2(1000f, 820f)),
                WallSegment(Vec2(160f, 220f), Vec2(880f, 220f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(180f, 440f), radius = 86f),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(500f, 960f), Vec2(250f, 660f)),
            ),
        ),
        // V · 03 — Switch & Portal: trigger switch to open barrier shielding portal, warp upstairs
        Room(
            id = 43,
            chapterIndex = 4,
            numberInChapter = 3,
            spawn = Vec2(500f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(500f, 345f)),
                ChimeTarget("c2", Vec2(720f, 345f)),
                ChimeTarget("c3", Vec2(815f, 180f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 960f), Vec2(300f, 960f)),
                WallSegment(Vec2(700f, 960f), Vec2(1000f, 960f)),
                WallSegment(Vec2(0f, 660f), Vec2(1000f, 660f)),
                WallSegment(Vec2(140f, 460f), Vec2(420f, 180f)),
                WallSegment(Vec2(740f, 420f), Vec2(940f, 220f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(300f, 960f), Vec2(700f, 960f), initiallySolid = true),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(500f, 1100f), listOf("w1")),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(500f, 800f), Vec2(280f, 520f)),
            ),
        ),
        // V · 04 — Gate & Fold: pass forward through gate, warp behind it to bounce off solid face
        Room(
            id = 44,
            chapterIndex = 4,
            numberInChapter = 4,
            spawn = Vec2(300f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(540f, 500f)),
                ChimeTarget("c2", Vec2(660f, 640f)),
                ChimeTarget("c3", Vec2(820f, 480f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 840f), Vec2(200f, 840f)),
                WallSegment(Vec2(800f, 840f), Vec2(1000f, 840f)),
                WallSegment(Vec2(200f, 220f), Vec2(800f, 220f)),
            ),
            gates = listOf(
                OneWayGate(Vec2(200f, 840f), Vec2(800f, 840f), passNormal = Vec2(0f, -1f)),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(660f, 360f), Vec2(340f, 480f)),
            ),
        ),
        // V · 05 — Switch & Stone: stone deflects left through switch & mirror up through opened wall
        Room(
            id = 45,
            chapterIndex = 4,
            numberInChapter = 5,
            spawn = Vec2(500f, 1140f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(360f, 932f)),
                ChimeTarget("c2", Vec2(177f, 560f)),
                ChimeTarget("c3", Vec2(177f, 380f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 680f), Vec2(80f, 680f)),
                WallSegment(Vec2(320f, 680f), Vec2(1000f, 680f)),
                WallSegment(Vec2(0f, 990f), Vec2(420f, 990f)),
                WallSegment(Vec2(60f, 840f), Vec2(220f, 1000f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(572f, 860f), radius = 84f),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(80f, 680f), Vec2(320f, 680f), initiallySolid = true),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(270f, 932f), listOf("w1")),
            ),
        ),
        // V · 06 — Triad Shrine: gate into stone courtyard triggering switch to open sanctuary
        Room(
            id = 46,
            chapterIndex = 4,
            numberInChapter = 6,
            spawn = Vec2(500f, 1180f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(290f, 892f)),
                ChimeTarget("c2", Vec2(227f, 500f)),
                ChimeTarget("c3", Vec2(227f, 380f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 960f), Vec2(240f, 960f)),
                WallSegment(Vec2(760f, 960f), Vec2(1000f, 960f)),
                WallSegment(Vec2(270f, 760f), Vec2(470f, 760f)),
                WallSegment(Vec2(110f, 800f), Vec2(230f, 920f)),
                WallSegment(Vec2(0f, 640f), Vec2(140f, 640f)),
                WallSegment(Vec2(360f, 640f), Vec2(1000f, 640f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(572f, 820f), radius = 84f),
            ),
            gates = listOf(
                OneWayGate(Vec2(240f, 960f), Vec2(760f, 960f), passNormal = Vec2(0f, -1f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(140f, 640f), Vec2(360f, 640f), initiallySolid = true),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(380f, 892f), listOf("w1")),
            ),
        ),
        // V · 07 — Dual Resonance: bank off angled wall into portal, deflect off stone across chimes
        Room(
            id = 47,
            chapterIndex = 4,
            numberInChapter = 7,
            spawn = Vec2(760f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(760f, 1060f)),
                ChimeTarget("c2", Vec2(320f, 520f)),
                ChimeTarget("c3", Vec2(480f, 360f)),
                ChimeTarget("c4", Vec2(700f, 340f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 760f), Vec2(1000f, 760f)),
                WallSegment(Vec2(620f, 800f), Vec2(900f, 1080f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(220f, 360f), radius = 84f),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(460f, 940f), Vec2(500f, 560f)),
            ),
        ),
        // V · 08 — Locked Horizon: switch opens portal shield & closes exit backboard
        Room(
            id = 48,
            chapterIndex = 4,
            numberInChapter = 8,
            spawn = Vec2(260f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(720f, 560f)),
                ChimeTarget("c2", Vec2(500f, 380f)),
                ChimeTarget("c3", Vec2(280f, 380f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 940f), Vec2(220f, 940f)),
                WallSegment(Vec2(640f, 940f), Vec2(1000f, 940f)),
                WallSegment(Vec2(0f, 680f), Vec2(1000f, 680f)),
            ),
            gates = listOf(
                OneWayGate(Vec2(400f, 220f), Vec2(400f, 580f), passNormal = Vec2(-1f, 0f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(220f, 940f), Vec2(640f, 940f), initiallySolid = true),
                ToggleWall("w2", Vec2(640f, 200f), Vec2(900f, 460f), initiallySolid = false),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(320f, 1100f), listOf("w1", "w2")),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(440f, 800f), Vec2(620f, 560f)),
            ),
        ),
        // V · 09 — Koto Echo: stone deflects across switch into portal, rising through opened vault
        Room(
            id = 49,
            chapterIndex = 4,
            numberInChapter = 9,
            spawn = Vec2(500f, 1100f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(360f, 932f)),
                ChimeTarget("c2", Vec2(560f, 520f)),
                ChimeTarget("c3", Vec2(365f, 260f)),
                ChimeTarget("c4", Vec2(365f, 150f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 660f), Vec2(1000f, 660f)),
                WallSegment(Vec2(0f, 360f), Vec2(260f, 360f)),
                WallSegment(Vec2(480f, 360f), Vec2(1000f, 360f)),
                WallSegment(Vec2(240f, 420f), Vec2(440f, 620f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(572f, 860f), radius = 84f),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(260f, 360f), Vec2(480f, 360f), initiallySolid = true),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(270f, 932f), listOf("w1")),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(150f, 932f), Vec2(780f, 520f)),
            ),
        ),
        // V · 10 — Hibiki Finale: weaves gate, stone, switch, portal, and mirror into 1 harmonic phrase
        Room(
            id = 50,
            chapterIndex = 4,
            numberInChapter = 10,
            spawn = Vec2(560f, 1140f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(560f, 990f)),
                ChimeTarget("c2", Vec2(440f, 813f)),
                ChimeTarget("c3", Vec2(540f, 440f)),
                ChimeTarget("c4", Vec2(380f, 440f)),
                ChimeTarget("c5", Vec2(265f, 180f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 880f), Vec2(400f, 880f)),
                WallSegment(Vec2(760f, 880f), Vec2(1000f, 880f)),
                WallSegment(Vec2(0f, 620f), Vec2(1000f, 620f)),
                WallSegment(Vec2(140f, 340f), Vec2(340f, 540f)),
                WallSegment(Vec2(0f, 300f), Vec2(140f, 300f)),
                WallSegment(Vec2(380f, 300f), Vec2(1000f, 300f)),
            ),
            stones = listOf(
                StoneBumper(Vec2(634f, 740f), radius = 86f),
            ),
            gates = listOf(
                OneWayGate(Vec2(400f, 880f), Vec2(760f, 880f), passNormal = Vec2(0f, -1f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(140f, 300f), Vec2(380f, 300f), initiallySolid = true),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(320f, 813f), listOf("w1")),
            ),
            portals = listOf(
                PortalPair("p1", Vec2(180f, 813f), Vec2(740f, 440f)),
            ),
        ),
    )
}

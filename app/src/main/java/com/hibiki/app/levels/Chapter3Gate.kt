package com.hibiki.app.levels

import com.hibiki.app.physics.ChimeTarget
import com.hibiki.app.physics.OneWayGate
import com.hibiki.app.physics.Room
import com.hibiki.app.physics.SwitchTrigger
import com.hibiki.app.physics.ToggleWall
import com.hibiki.app.physics.Vec2
import com.hibiki.app.physics.WallSegment

object Chapter3Gate {

    val rooms: List<Room> = listOf(
        // III · 01 — Bamboo Threshold: pass upward through one-way gate, rebound off its solid back side
        Room(
            id = 21,
            chapterIndex = 2,
            numberInChapter = 1,
            spawn = Vec2(340f, 1200f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(460f, 560f)),
                ChimeTarget("c2", Vec2(620f, 540f)),
                ChimeTarget("c3", Vec2(660f, 700f)),
            ),
            walls = listOf(
                WallSegment(Vec2(220f, 340f), Vec2(220f, 840f)),
                WallSegment(Vec2(780f, 340f), Vec2(780f, 840f)),
                WallSegment(Vec2(220f, 340f), Vec2(500f, 200f)),
                WallSegment(Vec2(500f, 200f), Vec2(780f, 340f)),
            ),
            gates = listOf(
                OneWayGate(
                    a = Vec2(220f, 840f),
                    b = Vec2(780f, 840f),
                    passNormal = Vec2(0f, -1f),
                ),
            ),
        ),
        // III · 02 — Side Trapdoor: enter vertical gate from left, bounce between right wall & gate back
        Room(
            id = 22,
            chapterIndex = 2,
            numberInChapter = 2,
            spawn = Vec2(220f, 1140f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(700f, 680f)),
                ChimeTarget("c2", Vec2(660f, 500f)),
                ChimeTarget("c3", Vec2(740f, 360f)),
            ),
            walls = listOf(
                WallSegment(Vec2(520f, 240f), Vec2(900f, 240f)),
                WallSegment(Vec2(900f, 240f), Vec2(900f, 920f)),
                WallSegment(Vec2(520f, 920f), Vec2(900f, 920f)),
            ),
            gates = listOf(
                OneWayGate(
                    a = Vec2(520f, 240f),
                    b = Vec2(520f, 920f),
                    passNormal = Vec2(1f, 0f),
                ),
            ),
        ),
        // III · 03 — First Ink Switch: hit center switch to open sealed barrier before 45° mirror
        Room(
            id = 23,
            chapterIndex = 2,
            numberInChapter = 3,
            spawn = Vec2(500f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(340f, 405f)),
                ChimeTarget("c2", Vec2(140f, 405f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 760f), Vec2(240f, 760f)),
                WallSegment(Vec2(760f, 760f), Vec2(1000f, 760f)),
                WallSegment(Vec2(340f, 220f), Vec2(680f, 560f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(240f, 760f), Vec2(760f, 760f), initiallySolid = true),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(500f, 1020f), listOf("w1")),
            ),
        ),
        // III · 04 — Closing Door: pass open dashed wall, hit switch so it turns solid underneath rebound
        Room(
            id = 24,
            chapterIndex = 2,
            numberInChapter = 4,
            spawn = Vec2(240f, 1220f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(556f, 430f)),
                ChimeTarget("c2", Vec2(740f, 540f)),
                ChimeTarget("c3", Vec2(880f, 380f)),
            ),
            walls = listOf(
                WallSegment(Vec2(140f, 300f), Vec2(740f, 300f)),
                WallSegment(Vec2(0f, 740f), Vec2(240f, 740f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(240f, 740f), Vec2(760f, 740f), initiallySolid = false),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(520f, 520f), listOf("w1")),
            ),
        ),
        // III · 05 — Chevron Lock: twin diagonal one-way gates forming a V sanctuary
        Room(
            id = 25,
            chapterIndex = 2,
            numberInChapter = 5,
            spawn = Vec2(500f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(620f, 660f)),
                ChimeTarget("c2", Vec2(460f, 440f)),
                ChimeTarget("c3", Vec2(360f, 660f)),
            ),
            walls = listOf(
                WallSegment(Vec2(200f, 620f), Vec2(200f, 260f)),
                WallSegment(Vec2(200f, 260f), Vec2(800f, 260f)),
                WallSegment(Vec2(800f, 260f), Vec2(800f, 620f)),
            ),
            gates = listOf(
                OneWayGate(Vec2(200f, 620f), Vec2(500f, 880f), passNormal = Vec2(0.65f, -0.76f)),
                OneWayGate(Vec2(500f, 880f), Vec2(800f, 620f), passNormal = Vec2(-0.65f, -0.76f)),
            ),
        ),
        // III · 06 — Dual Toggle Chamber: one switch opens entry w1 and closes deflector w2
        Room(
            id = 26,
            chapterIndex = 2,
            numberInChapter = 6,
            spawn = Vec2(260f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(460f, 640f)),
                ChimeTarget("c2", Vec2(740f, 520f)),
                ChimeTarget("c3", Vec2(740f, 340f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 840f), Vec2(240f, 840f)),
                WallSegment(Vec2(660f, 840f), Vec2(1000f, 840f)),
                WallSegment(Vec2(140f, 240f), Vec2(880f, 240f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(240f, 840f), Vec2(660f, 840f), initiallySolid = true),
                ToggleWall("w2", Vec2(320f, 460f), Vec2(580f, 280f), initiallySolid = false),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(340f, 1060f), listOf("w1", "w2")),
            ),
        ),
        // III · 07 — Gate & Switch Duet: enter gate to trip switch opening high chime vault
        Room(
            id = 27,
            chapterIndex = 2,
            numberInChapter = 7,
            spawn = Vec2(320f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(540f, 780f)),
                ChimeTarget("c2", Vec2(540f, 380f)),
                ChimeTarget("c3", Vec2(280f, 380f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 940f), Vec2(240f, 940f)),
                WallSegment(Vec2(760f, 940f), Vec2(1000f, 940f)),
                WallSegment(Vec2(0f, 580f), Vec2(340f, 580f)),
                WallSegment(Vec2(680f, 580f), Vec2(1000f, 580f)),
                WallSegment(Vec2(480f, 200f), Vec2(760f, 480f)),
            ),
            gates = listOf(
                OneWayGate(Vec2(240f, 940f), Vec2(760f, 940f), passNormal = Vec2(0f, -1f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(340f, 580f), Vec2(680f, 580f), initiallySolid = true),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(640f, 760f), listOf("w1")),
            ),
        ),
        // III · 08 — Two-Switch Cascade: switch 1 opens corridor to mirror & switch 2
        Room(
            id = 28,
            chapterIndex = 2,
            numberInChapter = 8,
            spawn = Vec2(240f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(240f, 760f)),
                ChimeTarget("c2", Vec2(740f, 500f)),
                ChimeTarget("c3", Vec2(860f, 320f)),
            ),
            walls = listOf(
                WallSegment(Vec2(0f, 960f), Vec2(120f, 960f)),
                WallSegment(Vec2(400f, 960f), Vec2(1000f, 960f)),
                WallSegment(Vec2(120f, 620f), Vec2(360f, 380f)),
                WallSegment(Vec2(640f, 220f), Vec2(640f, 340f)),
                WallSegment(Vec2(640f, 660f), Vec2(640f, 960f)),
                WallSegment(Vec2(760f, 620f), Vec2(960f, 420f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(120f, 960f), Vec2(400f, 960f), initiallySolid = true),
                ToggleWall("w2", Vec2(640f, 340f), Vec2(640f, 660f), initiallySolid = true),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(240f, 1080f), listOf("w1")),
                SwitchTrigger("sw2", Vec2(480f, 500f), listOf("w2")),
            ),
        ),
        // III · 09 — Bamboo Cloister: twin gates & angled wall loop
        Room(
            id = 29,
            chapterIndex = 2,
            numberInChapter = 9,
            spawn = Vec2(720f, 1240f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(720f, 700f)),
                ChimeTarget("c2", Vec2(360f, 480f)),
                ChimeTarget("c3", Vec2(340f, 720f)),
                ChimeTarget("c4", Vec2(560f, 760f)),
            ),
            walls = listOf(
                WallSegment(Vec2(160f, 240f), Vec2(840f, 240f)),
                WallSegment(Vec2(160f, 240f), Vec2(160f, 960f)),
                WallSegment(Vec2(840f, 240f), Vec2(840f, 960f)),
                WallSegment(Vec2(540f, 240f), Vec2(840f, 540f)),
            ),
            gates = listOf(
                OneWayGate(Vec2(160f, 960f), Vec2(840f, 960f), passNormal = Vec2(0f, -1f)),
                OneWayGate(Vec2(500f, 480f), Vec2(500f, 960f), passNormal = Vec2(-1f, 0f)),
            ),
        ),
        // III · 10 — Shoji Pavilion: Chapter III Finale combining gates and dual-linked switch
        Room(
            id = 30,
            chapterIndex = 2,
            numberInChapter = 10,
            spawn = Vec2(500f, 1260f),
            chimes = listOf(
                ChimeTarget("c1", Vec2(590f, 680f)),
                ChimeTarget("c2", Vec2(720f, 460f)),
                ChimeTarget("c3", Vec2(340f, 420f)),
                ChimeTarget("c4", Vec2(340f, 700f)),
            ),
            walls = listOf(
                WallSegment(Vec2(180f, 260f), Vec2(820f, 260f)),
                WallSegment(Vec2(180f, 260f), Vec2(180f, 920f)),
                WallSegment(Vec2(820f, 260f), Vec2(820f, 920f)),
                WallSegment(Vec2(0f, 920f), Vec2(180f, 920f)),
                WallSegment(Vec2(820f, 920f), Vec2(1000f, 920f)),
            ),
            gates = listOf(
                OneWayGate(Vec2(180f, 920f), Vec2(500f, 920f), passNormal = Vec2(0f, -1f)),
                OneWayGate(Vec2(500f, 920f), Vec2(820f, 920f), passNormal = Vec2(0f, -1f)),
            ),
            toggleWalls = listOf(
                ToggleWall("w1", Vec2(340f, 600f), Vec2(660f, 600f), initiallySolid = true),
                ToggleWall("w2", Vec2(640f, 260f), Vec2(820f, 440f), initiallySolid = false),
            ),
            switches = listOf(
                SwitchTrigger("sw1", Vec2(570f, 805f), listOf("w1", "w2")),
            ),
        ),
    )
}

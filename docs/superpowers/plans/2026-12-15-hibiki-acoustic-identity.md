# Hibiki Acoustic Identity & Musical Meaning Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Upgrade **Hibiki (響)** so every room behaves like a tuned acoustic instrument with 5 chapter-specific Japanese scales & timbres, spatial vertical pitch mapping, in-key rhythmic physics bounces, tension-and-palm-mute on partial misses, chapter-tuned resolving cadence chords, and subtle visual pitch rings on chimes.

**Architecture:** A pure-Kotlin `RoomHarmony` module maps any `Room`'s chapter voice and chime vertical coordinates to deterministic `(scaleIndex, freqHz, playbackRate, RegisterTier)` assignments shared by audio and UI. `ChimeSynth` synthesizes 16 compact `v2` PCM/WAV buffers (5 chapter chime timbres, 5 arpeggiated resolving chords, 6 in-key percussion/palm-mute accents) cached once in `cacheDir/hibiki_synth/` (cleaning up obsolete `v1_*` files) and played through `SoundPool` with active-shot stream tracking for smooth 160ms palm-mute fades. `HibikiCanvas` caches each room's `RoomHarmony` and inner-ring `Stroke`s to render text-free `LOW`/`MID`/`HIGH` visual pitch rings with zero draw-phase allocations.

**Tech Stack:** Kotlin `2.0.21`, Jetpack Compose `Canvas`, `SoundPool`, Coroutines `1.9.0`, JUnit `4.13.2`.

**Spec:** `docs/superpowers/specs/2026-12-15-hibiki-acoustic-identity-design.md`

## Global Constraints

- Project root: `/Users/ganesh/Documents/Android Apps/Hibiki`; `namespace = "com.hibiki.app"`; `applicationId = "com.hibiki.app"`.
- Zero external audio files; zero `INTERNET` permission; zero background audio thread when idle (LTPO & battery preserved).
- Pure Kotlin (zero `android.*` imports) in `RoomHarmony.kt` and `ChimeSynth.kt`.
- Zero geometry or puzzle-rule changes to any of the 50 handcrafted rooms (`RoomVerificationTest` remains untouched and green).
- All `SoundPool` playback rates stay strictly inside `[0.5f, 2.0f]` (chime rates inside `[0.55f, 1.85f]`).
- Aiming and idle stay completely silent (*ma*); muting sound leaves haptics active.
- Zero draw-phase allocations and zero `Path` / `PathEffect` (`SW Path Mask`) additions in `HibikiCanvas.kt`.
- Cache version bumped to `v2`, deleting stale `v1_*.wav` files in `cacheDir/hibiki_synth/`.

## Review Focus

1. **Horizontal chime rows sharing identical Y** — Two or more chimes at the exact same Y must never collide onto a unison pitch; deduplication spreads them cleanly within `0..8` preferring `+2` degrees without throwing or wrapping out of bounds. *(Pinned in Task 1)*
2. **`SoundPool` playback rate bounds across all 50 rooms & 5 chapters** — Every chime rate across all 50 rooms (`[0.55f, 1.85f]`) and every in-key percussion bounce rate across all 5 chapters (`[0.5f, 2.0f]`) must stay strictly in bounds. *(Pinned in Task 1)*
3. **Karplus-Strong & additive PCM clipping / DC clicks** — All 16 synthesized WAVs (5 chapter chimes, 5 resolving chords, 6 percussion/palm-mute timbres) must be non-silent, peak-bounded (`< 32767`), decay cleanly to near-zero at the tail, and match exact expected RIFF/WAVE byte length. *(Pinned in Task 2)*
4. **Palm-mute fade race on rapid retry or `release()`** — Launching a new shot, changing rooms, or releasing `SoundEngine` during the 160ms fade must cancel the prior fade cleanly without fading the newly launched shot's streams or touching a released `SoundPool`. *(Pinned in Task 2)*
5. **Mute isolation & silent aim/idle (*ma*)** — Disabling sound silences chimes, percussion, resolving chords, and palm-mute thumps while leaving haptics independent; aiming and idle never trigger audio. *(Pinned in Tasks 2 & 3)*

---

## File Structure Map

```
app/src/main/java/com/hibiki/app/
├── audio/
│   ├── RoomHarmony.kt          (Create — 5 ChapterVoices, RegisterTier, ChimePitch, spatial pitch & harmonization)
│   ├── ChimeSynth.kt           (Modify — 5 chapter chime timbres, 5 cadence chords, 6 in-key percussion/palm-mute WAVs)
│   └── SoundEngine.kt          (Modify — v2 cache + v1 cleanup, 16 WAVs, setRoom/onShotStarted/onShotReset, 160ms palm-mute)
└── ui/
    ├── game/HibikiCanvas.kt    (Modify — cached RoomHarmony + LOW/MID/HIGH inner chime ring strokes)
    └── HibikiApp.kt            (Modify — wire setRoom, onShotStarted, and mid-flight abort onShotReset)

app/src/test/java/com/hibiki/app/audio/
├── RoomHarmonyTest.kt          (Create — 50-room uniqueness, bounds, vertical ordering, deduplication tests)
└── ChimeSynthAndAudioTest.kt   (Modify — all 16 v2 timbres, WAV sizes, pan NaN/Inf, mute independence)
```

---

### Task 1: Pure-Kotlin `RoomHarmony` Spatial Pitch Mapper & 5-Chapter Scales

**Files:**
- Create: `app/src/main/java/com/hibiki/app/audio/RoomHarmony.kt`
- Test: `app/src/test/java/com/hibiki/app/audio/RoomHarmonyTest.kt`

**Interfaces:**
- Consumes: `Room`, `ChimeTarget` (`com.hibiki.app.physics`), `RoomCatalog` (`com.hibiki.app.levels` in tests).
- Produces:
  - `enum class RegisterTier { LOW, MID, HIGH }`
  - `enum class ChapterVoice(val chapterIndex: Int, val id: String, val rootHz: Float, val scaleHz: FloatArray, val refFreqHz: Float, val percussionRootRate: Float)`:
    - `ANGLE` (`0`, `"angle"`, `293.66f`, Yo `D4..A5`, `refFreqHz = scaleHz[4]`)
    - `STONE` (`1`, `"stone"`, `261.63f`, Ritsu `C4..G5`, `refFreqHz = scaleHz[4]`)
    - `GATE` (`2`, `"gate"`, `329.63f`, Insen `E4..B5`, `refFreqHz = scaleHz[4]`)
    - `FOLD` (`3`, `"fold"`, `220.00f`, Hirajoshi `A3..E5`, `refFreqHz = scaleHz[4]`)
    - `RESONANCE` (`4`, `"resonance"`, `293.66f`, Yo `D4..A5`, `refFreqHz = scaleHz[4]`)
    - `companion object { fun forChapter(chapterIndex: Int): ChapterVoice }` (clamps safely to `0..4`)
  - `data class ChimePitch(val chimeId: String, val scaleIndex: Int, val freqHz: Float, val playbackRate: Float, val tier: RegisterTier)`
  - `data class RoomAcousticProfile(val voice: ChapterVoice, val chimePitches: Map<String, ChimePitch>)`
  - `object RoomHarmony`:
    - `fun resolve(room: Room): RoomAcousticProfile`
    - `fun wallBounceRate(voice: ChapterVoice, bounceIndex: Int): Float` (alternates root `1.0f`, fifth `1.498f`, low root `0.75f` × `voice.percussionRootRate`, clamped `[0.5f, 2.0f]`)
    - `fun stoneBounceRate(voice: ChapterVoice, bounceIndex: Int): Float` (alternates root `1.0f`, fifth `1.498f` × `voice.percussionRootRate`, clamped `[0.5f, 2.0f]`)
    - `fun gatePassRate(voice: ChapterVoice): Float` (`1.498f * voice.percussionRootRate`, clamped `[0.5f, 2.0f]`)
    - `fun gateBounceRate(voice: ChapterVoice): Float` (`voice.percussionRootRate`, clamped `[0.5f, 2.0f]`)
    - `fun switchRate(voice: ChapterVoice): Float` (`1.498f * voice.percussionRootRate`, clamped `[0.5f, 2.0f]`)
    - `fun portalRate(voice: ChapterVoice): Float` (`voice.percussionRootRate`, clamped `[0.5f, 2.0f]`)

- [ ] **Step 1: Write the failing unit tests in `app/src/test/java/com/hibiki/app/audio/RoomHarmonyTest.kt`**
  ```kotlin
  class RoomHarmonyTest {
      @Test fun eachChapterMapsToItsExactJapaneseScaleAndRoot() {
          // Verify all 5 ChapterVoice entries have 9 strictly ascending notes, exact rootHz (D4/C4/E4/A3/D4),
          // refFreqHz == scaleHz[4], and out-of-range chapterIndex (-1, 99) clamps safely
      }
      @Test fun verticalPositionMapsBottomToLowAndTopToHighRegisterTiers() {
          // Synthetic room with chimes at y=1300, y=750, y=220 -> LOW, MID, HIGH with strictly rising freqHz
      }
      @Test fun horizontalChimesAtSameHeightHarmonizeWithoutUnisonCollisions() {
          // Review Focus #1: Synthetic room with 4 chimes all at y=750 -> all 4 get distinct scale indices,
          // first two spread by +2 degrees (pentatonic 3rd/5th), all indices in 0..8
      }
      @Test fun allFiftyCatalogRoomsHaveUniqueChimePitchesAndValidSoundPoolRates() {
          // Review Focus #2: Iterate RoomCatalog.rooms (all 50 rooms):
          // assert every chime has a unique scaleIndex in 0..8, playbackRate in 0.55f..1.85f,
          // and all percussion rates (wall/stone bounces 0..14, gatePass/Bounce, switch, portal) in 0.5f..2.0f
      }
      @Test fun extremeOrNaNChimeCoordinatesClampGracefully() {
          // Chimes at y=-500f, y=5000f, y=Float.NaN -> valid indices 0..8 and finite playbackRate in 0.55f..1.85f
      }
  }
  ```

- [ ] **Step 2: Run test to verify it fails**
  - Run: `./gradlew :app:testDebugUnitTest --tests "com.hibiki.app.audio.RoomHarmonyTest"`
  - Expected: FAIL with unresolved `RoomHarmony` / `ChapterVoice`.

- [ ] **Step 3: Implement `RoomHarmony.kt`**
  - Pure Kotlin (zero `android.*` imports).
  - Exact 9-note frequencies per spec §4.1; `percussionRootRate = (rootHz / 293.66f).coerceIn(0.65f, 1.35f)`.
  - Deduplication search order when `rawIndex` is occupied: offsets `[+2, +1, -1, -2, +3, -3, +4, -4, +5, -5, +6, -6, +7, -7, +8, -8]` picking the first valid unused index in `0..8`.

- [ ] **Step 4: Run test to verify it passes**
  - Run: `./gradlew :app:testDebugUnitTest --tests "com.hibiki.app.audio.RoomHarmonyTest"`
  - Expected: PASS (5/5 tests green across all 50 catalog rooms).

- [ ] **Step 5: Commit**
  ```bash
  git add app/src/main/java/com/hibiki/app/audio/RoomHarmony.kt app/src/test/java/com/hibiki/app/audio/RoomHarmonyTest.kt
  git commit -m "feat: add pure-Kotlin RoomHarmony spatial pitch mapper and 5 Japanese chapter scales"
  ```

---

### Task 2: 5-Voice Procedural PCM Synthesizer (`ChimeSynth`) & Tracked-Stream `SoundEngine` with Palm-Mute

**Files:**
- Modify: `app/src/main/java/com/hibiki/app/audio/ChimeSynth.kt`
- Modify: `app/src/main/java/com/hibiki/app/audio/SoundEngine.kt`
- Modify: `app/src/test/java/com/hibiki/app/audio/ChimeSynthAndAudioTest.kt`

**Interfaces:**
- Consumes: `ChapterVoice`, `RoomHarmony`, `RoomAcousticProfile` (Task 1); `Room`, `PhysicsEvent` (`com.hibiki.app.physics`).
- Produces:
  - In `ChimeSynth`:
    - `fun synthesizeChapterChimePcm(voice: ChapterVoice, sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray`
    - `fun synthesizeChapterClearChordPcm(voice: ChapterVoice, sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray`
    - `fun synthesizeWoodTapPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray` (tuned to `D4 = 293.66f` reference)
    - `fun synthesizeStoneTockPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray` (tuned to `D4` reference)
    - `fun synthesizeBambooBreathPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray` (soft airy flute harmonic at `D4`)
    - `fun synthesizeBambooClackPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray` (crisp dry bamboo click at `D4`)
    - `fun synthesizePortalShimmerPcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray` (octave-fifth shimmer at `D4`)
    - `fun synthesizePalmMutePcm(sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray` (whisper-soft damped koto body thump)
    - Duration constants (`CHIME_DURATION_SEC`, `CLEAR_CHORD_DURATION_SEC`, `WOOD_TAP_DURATION_SEC`, `STONE_TOCK_DURATION_SEC`, `BAMBOO_BREATH_DURATION_SEC`, `BAMBOO_CLACK_DURATION_SEC`, `PORTAL_SHIMMER_DURATION_SEC`, `PALM_MUTE_DURATION_SEC`) + `expectedWavByteCount(durationSec, sampleRate)` + `encodeWav(pcm, sampleRate)` + `stereoPanVolumes(xNorm)`
  - In `SoundEngine.kt`:
    - `interface SoundPlayer`:
      - `var enabled: Boolean`
      - `fun setRoom(room: Room)`
      - `fun onShotStarted()`
      - `fun onShotReset(hadChimeHits: Boolean)`
      - `fun playEvent(event: PhysicsEvent)`
      - `fun release()`
    - `class SoundEngine(context: Context) : SoundPlayer` (synthesizes 16 `v2_*.wav` files, deletes obsolete `v1_*.wav` files, tracks active shot chime streams for 6-step ~160ms palm-mute fade + soft damp thump, thread-safe under `poolLock`)

- [ ] **Step 1: Update failing unit tests in `app/src/test/java/com/hibiki/app/audio/ChimeSynthAndAudioTest.kt`**
  Pin Review Focus #3 and #5:
  - Test all 5 `ChapterVoice` entries via `synthesizeChapterChimePcm(voice)` and `synthesizeChapterClearChordPcm(voice)`: non-silent (`peak > 4000`), non-clipping (`peak < 32767`), click-free tail (`tailPeak < 500`), exact `expectedWavByteCount` match on `encodeWav`.
  - Test all 6 shared percussion/accent timbres (`WoodTap`, `StoneTock`, `BambooBreath`, `BambooClack`, `PortalShimmer`, `PalmMute`): non-silent, peak-bounded, click-free tail.
  - Test `stereoPanVolumes` including `Float.NaN`, `Float.POSITIVE_INFINITY`, `Float.NEGATIVE_INFINITY`, `-0.5f`, `0f`, `0.5f`, `1f`, `2f`.
  - Test `SoundPlayer` contract (including `setRoom`, `onShotStarted`, `onShotReset`) remains independent of `HapticsController.enabled`.

- [ ] **Step 2: Run test to verify it fails**
  - Run: `./gradlew :app:testDebugUnitTest --tests "com.hibiki.app.audio.ChimeSynthAndAudioTest"`
  - Expected: FAIL with unresolved `synthesizeChapterChimePcm` / `synthesizeBambooBreathPcm` / `synthesizePalmMutePcm`.

- [ ] **Step 3: Implement 5-voice synthesis in `ChimeSynth.kt` and tracked-stream palm-mute in `SoundEngine.kt`**
  - In `ChimeSynth.kt`:
    - Implement Karplus-Strong plucked koto (deterministic LCG noise burst seeded per frequency so tests are 100% deterministic, one-pole low-pass feedback loop + warm body resonance) for `ANGLE`.
    - Implement ceramic singing bowl (fundamental + `2.76×` modal overtone + `2.4 Hz` beating shimmer, soft 14ms attack) for `STONE`.
    - Implement hollow bamboo marimba (woody 15ms knock + pure fundamental + soft `3×` harmonic, brisk 0.55s decay) for `GATE`.
    - Implement crystalline bell (`1×, 2×, 3×, 4.2×` glassy overtones, luminous shimmer tail) for `FOLD`.
    - Implement layered ensemble (koto pluck + singing-bowl body + crystalline top sparkle) for `RESONANCE`.
    - Implement 5 chapter resolving cadence chords with ~40ms arpeggiated note onset stagger baked into each 1.55s PCM buffer so it blooms smoothly after the final chime without clipping.
    - Implement all 6 percussive/accent WAVs (`WoodTap`, `StoneTock`, `BambooBreath`, `BambooClack`, `PortalShimmer`, `PalmMute`).
  - In `SoundEngine.kt`:
    - Bump `SYNTH_VERSION = "v2"`; delete any `v1_*.wav` files in `cacheDir/hibiki_synth/` during `prepareAndLoadSounds()`.
    - Track `activeProfile: RoomAcousticProfile` (updated in `setRoom(room)`), per-shot `wallBounceCount`, `stoneBounceCount`, `chimeHitsThisShot`, and `activeShotStreams: MutableList<TrackedStream>` (capped at 12) + `fadeJob: Job?` protected by `poolLock`.
    - On `onShotStarted()` or `setRoom()`: cancel `fadeJob`, clear `activeShotStreams`, reset shot counters.
    - On `playEvent(PhysicsEvent.ChimeHit)`: look up `ChimePitch` from `activeProfile.chimePitches[event.id]` (fallback gracefully to index-based scale note), play the chapter's chime voice at `pitch.playbackRate` with stereo pan, record returned non-zero `streamId` in `activeShotStreams`, increment `chimeHitsThisShot`.
    - On `playEvent(PhysicsEvent.ShotEnded)`: if `event.cleared`, cancel any fade, clear `activeShotStreams`, and play the chapter's resolving cadence chord (`gain = 0.80f`, `xNorm = 0.5f`); if `!event.cleared`, call `triggerPalmMuteIfNeeded()`.
    - On `onShotReset(hadChimeHits: Boolean)`: if `hadChimeHits`, call `triggerPalmMuteIfNeeded()` (snapshots & clears `activeShotStreams`, plays soft `PALM_MUTE` thump at `gain = 0.28f`, launches a short 6-step × 26ms fade coroutine ramping `soundPool.setVolume(streamId, left * factor, right * factor)` to `0f` under `poolLock` while checking `!released.get()`, then calls `soundPool.stop(streamId)`).

- [ ] **Step 4: Run tests and verify compilation**
  - Run: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --tests "com.hibiki.app.audio.*"`
  - Expected: PASS (all `RoomHarmonyTest` and `ChimeSynthAndAudioTest` green).

- [ ] **Step 5: Commit**
  ```bash
  git add app/src/main/java/com/hibiki/app/audio/ChimeSynth.kt app/src/main/java/com/hibiki/app/audio/SoundEngine.kt app/src/test/java/com/hibiki/app/audio/ChimeSynthAndAudioTest.kt
  git commit -m "feat: synthesize 5 Japanese chapter voices, resolving chords, and tracked-stream palm-mute"
  ```

---

### Task 3: Visual Pitch Rings in `HibikiCanvas`, `HibikiApp` Wiring & Release Verification

**Files:**
- Modify: `app/src/main/java/com/hibiki/app/ui/game/HibikiCanvas.kt`
- Modify: `app/src/main/java/com/hibiki/app/ui/HibikiApp.kt`
- Modify: `app/build.gradle.kts` (bump `versionCode = 3`, `versionName = "1.1.0"`)

**Interfaces:**
- Consumes: `RoomHarmony`, `RoomAcousticProfile`, `RegisterTier` (Task 1); `SoundEngine.setRoom`, `SoundEngine.onShotStarted`, `SoundEngine.onShotReset` (Task 2).
- Produces: Complete upgraded Hibiki app (`v1.1.0`) with visual pitch rings and full acoustic lifecycle wiring.

- [ ] **Step 1: Add cached visual pitch rings to `HibikiCanvas.kt`**
  - In `CanvasDrawCache`:
    - Add cached room harmony lookup (`lastHarmonyRoomId: Int = -1`, `roomHarmonyProfile: RoomAcousticProfile? = null`, `fun harmonyFor(room: Room): RoomAcousticProfile`) so `RoomHarmony.resolve(room)` runs once per room change (zero per-frame allocations).
    - Replace single `chimeInnerStroke` with 3 scale-cached strokes: `chimeLowInnerStroke = Stroke(width = 2.2f * scale)`, `chimeMidInnerStroke = Stroke(width = 1.5f * scale)`, `chimeHighInnerStroke = Stroke(width = 1.2f * scale)`.
  - In `drawChimeRing`: accept `tier: RegisterTier`:
    - `RegisterTier.LOW`: inner ring at `r * 0.58f` with `cache.chimeLowInnerStroke` (slightly warmer alpha `0.62f` lit / `0.50f` unlit).
    - `RegisterTier.MID`: inner ring at `r * 0.52f` with `cache.chimeMidInnerStroke` (`0.55f` lit / `0.42f` unlit).
    - `RegisterTier.HIGH`: two delicate concentric inner rings at `r * 0.46f` and `r * 0.64f` with `cache.chimeHighInnerStroke` (`0.52f` lit / `0.40f` unlit).
    - Zero `Path`, zero `PathEffect`, zero new objects in draw phase.

- [ ] **Step 2: Wire `SoundEngine` room/shot/abort lifecycle in `HibikiApp.kt` and bump version to `1.1.0`**
  - In `HibikiApp.kt`:
    - Call `LaunchedEffect(currentRoom?.id) { currentRoom?.let { soundEngine.setRoom(it) } }` (and call `soundEngine.setRoom(room)` synchronously right before/when loading a room in `applyReduce` / initial hydration so the very first shot on Room 1 already has the exact room profile!).
    - In `applyReduce`:
      - Detect transition into `PlayPhase.InFlight` (`before?.phase !is PlayPhase.InFlight && result.state.phase is PlayPhase.InFlight`) → call `soundEngine.onShotStarted()`.
      - Detect mid-flight abort (`val prevFlight = before?.phase as? PlayPhase.InFlight; if (prevFlight != null && result.state.phase is PlayPhase.Resetting && result.events.none { it is PhysicsEvent.ShotEnded })`) → call `soundEngine.onShotReset(hadChimeHits = prevFlight.puck.hitChimeIds.isNotEmpty())`!
  - In `app/build.gradle.kts`: bump `versionCode = 3`, `versionName = "1.1.0"`.

- [ ] **Step 3: Run full test suite, R8 signed release build, and Android Lint**
  - Run: `./gradlew :app:testDebugUnitTest --rerun-tasks :app:assembleRelease :app:lintDebug`
  - Expected:
    - All unit tests PASS (`RoomHarmonyTest`, `ChimeSynthAndAudioTest`, `RoomVerificationTest` across all 50 rooms, `PhysicsEngineTest`, `GameReducerTest`, `HibikiPaletteTest`).
    - `:app:lintDebug` & `:app:lintVitalRelease`: 0 errors.
    - Signed `app/build/outputs/apk/release/app-release.apk` produced (~1.1–1.2 MB).

- [ ] **Step 4: Commit**
  ```bash
  git add app/src/main/java/com/hibiki/app/ui/game/HibikiCanvas.kt app/src/main/java/com/hibiki/app/ui/HibikiApp.kt app/build.gradle.kts
  git commit -m "feat: add visual chime pitch rings and wire 5-chapter acoustic lifecycle for v1.1.0"
  ```

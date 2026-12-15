# Hibiki (響) — Acoustic Identity & Musical Meaning Design Document

**Date:** 2026-12-15  
**Scope:** Enhancement to existing Hibiki Android app (`/Users/ganesh/Documents/Android Apps/Hibiki`, `com.hibiki.app`, currently at `v1.0.1`)

---

## 1. Intent & Why

Currently, Hibiki’s audio plays a generic ascending 10-note Yo pentatonic scale (`hitIndex = 0, 1, 2…`) regardless of which chime was struck, where it sits on the board, or which chapter the player is in, and every clear plays the same fixed chord.

This enhancement grounds **Hibiki (響 — echo / resonance)** in sound so every room behaves like a **tuned physical instrument** with real spatial pitch, in-key rhythmic bounces, chapter-specific acoustic identity, and musical tension-and-resolution—while staying **100% expressive and optional** so silent/muted one-handed play in public remains completely unchanged.

---

## 2. Goals, Non-Goals & Anti-Goals

### Goals
- **Spatial board tuning:** Each chime’s musical pitch maps deterministically to its vertical register on the board (bottom = deep warm notes, top = bright high overtones), while X continues controlling stereo left/right panning. Chimes at the same height automatically harmonize a 3rd/5th apart instead of repeating the same note.
- **Five distinct chapter sonic worlds:** Each chapter (*Angle*, *Stone*, *Gate*, *Fold*, *Resonance*) has its own Japanese scale, root key, acoustic chime timbre, and resolving cadence chord.
- **In-key physics rhythm:** Wall bounces, stone bumpers, bamboo gate passes/bounces, switches, and portals are pitched to each chapter’s key so the spacing of a bank shot literally composes a rhythmic accompaniment.
- **Tension & resolution:** Partial-hit misses leave chimes hanging briefly in suspension, then smoothly **palm-mute** ringing chime streams over ~160ms with a subtle dampened thump on shot end or early abort; clearing the final chime always blooms a lush chapter-specific resolving tonic chord.
- **Subtle visual pitch language:** Chime rings display their pitch register (`LOW`, `MID`, `HIGH`) through restrained Sumi & Washi inner-ring styling so players can visually read a room’s melody before shooting—and even when muted.
- **Preserve *ma* (negative space) & efficiency:** Zero audio while idle or dragging to aim (haptics only during aim), zero background audio thread when idle, zero external audio assets, and release APK stays ~1.1–1.2 MB.

### Non-Goals
- Changing puzzle rules, hit-order requirements, or any geometry of the 50 handcrafted rooms.
- Real-time `AudioTrack` DSP mixer or shared live concert-hall reverb bus.
- Ambient background music loops or sound effects during aim dragging.
- Bundling recorded `.wav`/`.ogg` instrument sample packs.

### Anti-Goals (Failure Conditions)
- **Dissonant unison clumps:** Two horizontal chimes playing the exact same pitch back-to-back.
- **Audio clipping or clicks:** Harsh distortion when final chime + resolving cadence chord overlap, or hard abrupt `SoundPool.stop()` clicks during palm-muting.
- **Out-of-range pitch shifting:** Any room chime or percussion rate falling outside `SoundPool`'s supported `[0.5f, 2.0f]` rate window.
- **Cache bloat or stale `v1` WAV accumulation:** Leaving old `v1_*.wav` files behind in `cacheDir/hibiki_synth/`.
- **Idle battery regression:** Running any continuous audio loop or timer while idle.

---

## 3. Approaches Considered

| Approach | Summary | Tradeoffs |
|---|---|---|
| **1. Enhanced `SoundPool` + 5 Synthesized Chapter Voices + Tracked-Stream Palm-Mute *(Selected)*** | Synthesize 16 compact WAVs once into `cacheDir/hibiki_synth/` (5 chapter chime timbres, 5 chapter resolving chords, 6 percussive/accent base timbres). Pure-Kotlin `RoomHarmony` maps room geometry to scale notes; `SoundPool` pitch `rate` (`0.55f..1.85f`) tunes exact pitches; active shot streams smoothly ramp down on miss/abort for palm-muting. | Preserves 1.1 MB APK, zero idle audio thread / zero battery drain, physically natural pitch-scaled decay (low notes ring longer, high notes decay crisper), 100% JVM-testable harmony & synth. Per-note baked decay rather than shared live hall reverb. |
| **2. Real-Time Low-Latency `AudioTrack` Synth & Reverb Mixer** | Dedicated 48kHz stereo PCM callback thread running live polyphonic Karplus-Strong/modal synthesis, shared reverb bus, and live low-pass palm-mute filtering. | Studio-grade shared hall reverb and independent per-note decay, at much higher complexity (lock-free SPSC ring buffer, GC-free audio thread, idle sleep/wake power management, underrun risk). |
| **3. Bundled Recorded Instrument Samples** | Ship recorded koto/bowl/bamboo OGG/WAV assets in `res/raw/`. | Ruled out: breaks zero-asset offline design, bloats the 1.1 MB APK, requires licensing recordings. |

**Why Approach 1 was picked:** User selected Approach 1 for rich physically modeled chapter voices, spatial tuning, tension/resolution, and palm-muting while preserving Hibiki’s zero-idle-CPU battery discipline and tiny APK footprint.

---

## 4. Musical & Acoustic Specification

### 4.1 Five Chapter Sonic Identities *(proposed & accepted; exact scales, roots, & synthesis parameters = my call)*

Each chapter defines a **9-note Japanese pentatonic scale** spanning ~1.5 octaves (indices `0..8`), anchored around a base reference frequency (`refFreqHz`, scale index `4`) so every note’s `SoundPool` playback rate `freqHz / refFreqHz` stays strictly inside `[0.55f, 1.85f]`:

| Chapter | Mode | Root | 9-Note Scale (Indices `0..8`) | Chime Voice Timbre | Resolving Cadence Chord |
|---|---|---|---|---|---|
| **I · Angle** (`chapterIndex = 0`) | **Yo** | `D4` (`293.66 Hz`) | `D4, E4, G4, A4, B4, D5, E5, G5, A5` | **Plucked Koto** (Karplus-Strong plucked string with warm wooden body resonance) | Arpeggiated `D4 · A4 · D5 · E5` warm koto bloom |
| **II · Stone** (`chapterIndex = 1`) | **Ritsu** | `C4` (`261.63 Hz`) | `C4, D4, F4, G4, A4, C5, D5, F5, G5` | **Ceramic Singing Bowl** (smooth struck fundamental + `2.76×` modal partial + subtle `2.4 Hz` acoustic shimmer) | Warm `C4 · G4 · C5` bowl swell |
| **III · Gate** (`chapterIndex = 2`) | **Insen** | `E4` (`329.63 Hz`) | `E4, F4, A4, B4, D5, E5, F5, A5, B5` | **Bamboo Marimba** (crisp hollow wood transient + focused fundamental + soft 3rd harmonic) | Airy `E4 · B4 · E5` bamboo + breath chord |
| **IV · Fold** (`chapterIndex = 3`) | **Hirajoshi** | `A3` (`220.00 Hz`) | `A3, B3, C4, E4, F4, A4, B4, C5, E5` | **Crystalline Bell** (glassy harmonic overtones `1×, 2×, 3×, 4.2×` with luminous shimmer tail) | Shimmering `A3 · E4 · A4 · E5` octave bell bloom |
| **V · Resonance** (`chapterIndex = 4`) | **Yo Ensemble** | `D4` (`293.66 Hz`) | `D4, E4, G4, A4, B4, D5, E5, G5, A5` | **Layered Ensemble** (blended plucked koto attack + warm singing-bowl body + crystalline bell shimmer) | Full `D4 · A4 · D5 · A5` ensemble bloom |

### 4.2 Spatial Board Mapping (`RoomHarmony`) *(user decision: hybrid spatial pitch + cadence resolution; exact algorithm = my call)*

A pure-Kotlin `RoomHarmony` utility computes a deterministic `Map<String, ChimePitch>` for any `Room` (cached per room or computed once on room load):

1. **Vertical register mapping:** For each chime in `room.chimes`, map `y` in the logical `0..1500` playfield to normalized height:
   `heightNorm = ((1350f - chime.center.y) / 1150f).coerceIn(0f, 1f)`
   Base scale index: `rawIndex = (heightNorm * 8f).roundToInt().coerceIn(0, 8)`.
2. **Same-height harmonization (deduplication):** Process chimes sorted bottom-to-top (`y` descending, tie-breaking `x` ascending). If `rawIndex` is already assigned to another chime in the room, pick the nearest unused index preferring `+2` (a consonant 3rd/5th in pentatonic), then `+1`, then `-1`, then `-2`, etc., clamped within `0..8`. Every chime in a 2–5 chime room gets a distinct, harmonious note.
3. **Register tiers for visual cues:**
   - Scale index `0..2` → `RegisterTier.LOW`
   - Scale index `3..5` → `RegisterTier.MID`
   - Scale index `6..8` → `RegisterTier.HIGH`
4. **Playback rate:** `rate = (freqHz / chapterVoice.refFreqHz).coerceIn(0.55f, 1.85f)`.

### 4.3 In-Key Physics Rhythm & Accent Timbres *(my call)*

Shared base percussive WAVs are synthesized at a clean reference pitch (`D4 = 293.66 Hz` or `D3 = 146.83 Hz`) and pitch-shifted via `SoundPool` `rate` into each chapter's root key (`chapterRootHz / D4_HZ`, guaranteed inside `[0.75f, 1.15f]`):

- **`WallBounce`:** Dry cedar wood tap, alternating gently across consecutive bounces in a shot between root (`1.0×`), fifth (`1.498×`), and low root (`0.75×`) so multi-bank chains create subtle percussive cadence.
- **`StoneBounce`:** Hollow porcelain/ceramic tock tuned to the chapter's root (`1.0×`) / fifth (`1.498×` on alternating stone hits).
- **`GatePass`:** Soft breathy bamboo flute harmonic tuned to the chapter's fifth (`1.498×`, gentle gain `0.50f`).
- **`GateBounce`:** Crisp dry bamboo clack tuned to the chapter's root.
- **`SwitchTriggered`:** Crisp bamboo/jade double-click tuned a fifth above the chapter's root.
- **`PortalWarp`:** Airy shimmering octave-fifth harmonic tuned to the chapter's root.
- **`ChimeHit`:** Plays the chapter's chime voice at the chime's `RoomHarmony` rate (`0.55f..1.85f`), stereo-panned by `event.xNorm`.
- **`ShotEnded(cleared = true)`:** Plays the chapter's resolving cadence chord (centered stereo `xNorm = 0.5f`, gain `0.80f`, with a ~40ms natural arpeggio lead-in baked into the WAV so it blooms smoothly right after the final chime!).

### 4.4 Tension & Palm-Mute on Miss / Abort *(user decision; 160ms fade & soft damp thump = my call)*

- During `InFlight`, `SoundEngine` records each active chime `streamId` along with its initial `(leftVol, rightVol)` in a small lock-protected buffer (cleared when a new shot launches or the room changes).
- When `ShotEnded(cleared = false)` fires **or** the player taps mid-flight to abort into `Resetting`, **if at least one chime was struck during that shot**:
  - `SoundEngine` plays a whisper-soft **palm-mute damp thump** (`gain = 0.28f`, soft muted koto-body touch).
  - A short coroutine smoothly ramps all tracked active chime `streamId`s from their current volume down to `0f` in **6 steps over 160ms** (`soundPool.setVolume(...)`), then calls `soundPool.stop(streamId)` so the unresolved chimes die naturally under a palm rather than ringing on after reset or clicking abruptly.
- Any new launch, room change, or `release()` cancels any active fade job cleanly.

### 4.5 Visual Pitch Language in `HibikiCanvas` *(proposed & accepted; exact geometry = my call)*

`HibikiCanvas` reads the room's `RoomHarmony` mapping (cached per `room.id` in `CanvasDrawCache` — zero per-frame allocation) and distinguishes chime registers with subtle, text-free Sumi & Washi craft rings inside `drawChimeRing`:

- **`RegisterTier.LOW`:** Slightly deeper/warmer inner brass ring (`radius = 0.58 * r`, slightly heavier `2.2f * scale` stroke).
- **`RegisterTier.MID`:** Classic balanced inner ring (`radius = 0.52 * r`, `1.5f * scale` stroke).
- **`RegisterTier.HIGH`:** Delicate concentric double inner rings (`0.46 * r` and `0.64 * r`, `1.2f * scale` stroke).

All new `Stroke` widths are cached once per `scale` in `CanvasDrawCache`, keeping draw-phase allocations at zero and `SW Path Mask` count at zero.

---

## 5. Cache, Compatibility & Interface Notes

- **Cache versioning:** Bump `SoundEngine.SYNTH_VERSION` from `"v1"` to `"v2"`. On first `v2` startup, delete any stale `v1_*.wav` files in `cacheDir/hibiki_synth/` so total disk cache stays ~1.5–1.8 MB across all 16 `v2` WAVs.
- **Interface evolution:**
  - `SoundPlayer` gains `fun setChapter(chapterIndex: Int)` (or `fun setRoom(room: Room)` so `SoundEngine` holds the active `RoomHarmony` + `ChapterVoice` and resets bounce alternation on each new shot via `fun onShotStarted()` and `fun onShotMutedReset()`).
  - `PhysicsEngine` & `PhysicsEvent` remain completely unchanged (`ChimeHit` already carries `id: String`, `pos`, `hitIndex`, `isFinal`, `xNorm`!).
- **Preserved invariants:**
  - All 50 rooms and `RoomVerificationTest` remain untouched and green.
  - Zero `android.*` imports in `RoomHarmony.kt` and `ChimeSynth.kt` (100% JVM unit-testable).
  - Muting sound in the top bar still leaves haptics active and silences all chimes, percussion, chords, and palm-mutes.
  - Aiming and idle stay completely silent (*ma*).

---

## 6. Left to the Builder

The implementation plan and builder may freely settle:
- Exact Karplus-Strong delay-line smoothing filter coefficients, singing-bowl overtone ratios/decay constants, bamboo marimba envelope curves, and arpeggio timing offsets inside `ChimeSynth.kt`.
- Exact internal structure of `ChapterVoice` enum/data classes and unit test helper assertions.
- Exact step timing (e.g., 6 × ~26ms) for the 160ms palm-mute fade coroutine inside `SoundEngine.kt`.

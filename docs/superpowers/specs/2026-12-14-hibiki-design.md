# Hibiki (響) — Design Document

**Date:** 2026-12-14  
**Platform:** Android (built for Pixel 11 Pro, Android 16 / SDK 36+)  
**Location:** `/Users/ganesh/Documents/Android Apps/Hibiki` (`com.hibiki.app`)

---

## 1. Intent & Why

**Hibiki** is a minimalist, tactile, one-thumb ricochet puzzle game designed around two everyday moments on a Pixel 11 Pro:

1. **Quick one-handed bursts (30–90 seconds):** Waiting in line or taking a short break—instant cold start straight into the active room, effortless single-thumb aiming, immediate retry on a miss.
2. **Unwinding on the couch (5–20 minutes):** No timers, no move counters, no score anxiety—serene **Sumi & Washi** craft visuals, harmonic pentatonic chimes, and sculpted Pixel HD haptics that make every bank shot feel like playing a physical instrument.

Every room is a pure **1-shot puzzle**: read the angles, release a single puck, and listen to a continuous harmonic phrase as it ricochets through every chime target.

---

## 2. Goals, Non-Goals & Anti-Goals

### Goals
- **Zero-friction entry:** Launching the app opens directly into the current playable room with zero splash screen or mandatory menu.
- **One-handed ergonomics:** Pull back *anywhere* on screen to aim so the thumb never covers the puck or targets.
- **50 handcrafted, guaranteed-fair rooms** across 5 progressive chapters, each verified by an automated physics test suite to have a generous solvable angular window.
- **Sumi & Washi craft aesthetic** in both daylight (**Washi** paper) and night (**Sumi Ink** OLED dark) modes.
- **Showcase Pixel 11 Pro hardware** where it genuinely elevates tactile feel: 120Hz LTPO-friendly Compose `Canvas` + AGSL (`RuntimeShader`) GPU effects, gyroscope-reactive brass sheen, Display P3 color, Android 16 HD envelope haptics, and low-latency stereo pentatonic audio.

### Non-Goals (v1)
- Procedural / endless room generation or daily challenges.
- Accounts, cloud sync, leaderboards, achievements, ads, telemetry, or any network permissions.
- Text tutorials, hint popups, star ratings, par counts, or score multipliers.
- Cross-platform ports (iOS, desktop, web).

### Anti-Goals (Failure Conditions)
- **Pixel-hunting frustration:** Any room whose winning angle band is too narrow to hit comfortably with a thumb.
- **Thumb occlusion:** Requiring the user to touch directly on the puck to drag-aim.
- **Visual/audio clutter:** Heavy chrome, flashy arcade particles, or jarring/loud sound effects.
- **Physics inconsistency:** Tunneling through walls, jittery corner bounces, or aim-preview lines that disagree with actual puck motion.
- **Battery drain when idle:** Running a busy 120Hz render loop while the player is simply looking at the room and thinking.

---

## 3. Constraints

- **Toolchain parity with sibling apps (`Notch`, `Kaze`):**
  - Kotlin `2.0.21`, AGP `8.12.1`, Jetpack Compose (Material 3 + Compose `Canvas`), DataStore Preferences, JUnit 4.
  - `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, Java 17 target.
  - Graceful runtime fallbacks for API < 33 (no AGSL `RuntimeShader`) and API < 36 (no Android 16 `BasicEnvelopeBuilder` haptics), while exercising the full flagship path on Pixel 11 Pro.
- **Zero external audio files:** All chime, wood, ceramic, and portal tones are procedurally synthesized in Kotlin PCM buffers at startup.
- **100% offline:** No `INTERNET` permission in `AndroidManifest.xml`.
- **Portrait orientation locked** for consistent one-handed thumb ergonomics.

---

## 4. Approaches Considered

| Approach | Summary | Tradeoffs |
|---|---|---|
| **1. Native Kotlin + Compose `Canvas` + AGSL Shaders + Custom Swept-Circle Physics *(Selected)*** | Pure Kotlin deterministic continuous-collision 2D solver shared between 120Hz Compose `Canvas` rendering and JVM JUnit level-verification tests. Procedural PCM chimes via `SoundPool` (stereo-panned) + Android 16 HD haptics + AGSL GPU shaders. | Instant cold start, matches `Notch`/`Kaze` stack, exact tunneling-free ricochet math, direct access to Pixel 11 Pro AGSL + envelope haptics + Display P3 + LTPO. Not cross-platform. |
| **2. Native `SurfaceView` + Box2D (`jbox2d`) / OpenGL ES** | Off-UI-thread render loop with a general rigid-body physics engine and Compose overlays for menus. | Overkill for a single puck against static geometry; general rigid-body solvers add floating-point/tunneling quirks on multi-bank shots and add UI/theming interop friction. |
| **3. Cross-Platform Engine (Godot / libGDX / Flutter Flame)** | Dedicated game framework with visual editor exported to Android APK. | Separate toolchain from existing apps, heavier cold startup, and poor access to Android 16 envelope haptics, Display P3, and native system theming. |

**Why Approach 1 was picked:** The user selected Approach 1 specifically because it combines instant launch, exact verifiable bank-shot physics, toolchain consistency, and direct native access to Pixel 11 Pro's flagship hardware (AGSL GPU shaders, HD envelope haptics, 120Hz LTPO, Display P3, and gyroscope).

---

## 5. Game Design & Behavior

### 5.1 Core Loop & Controls
- **Pure 1-shot rooms *(user decision)*:** Every room is cleared by striking **all** chime targets in a single continuous shot.
- **Pull-back-anywhere aiming *(proposed & accepted)*:**
  - Touch and drag anywhere on the playfield or bottom thumb area.
  - Launch direction is inverted from the drag vector (`origin - currentFinger`) like pulling a bowstring, so the user's thumb never blocks the puck or room.
  - **Fixed launch speed *(builder-guidance call)*:** The puck always launches at a single calibrated speed regardless of drag length. Drag distance controls only aim precision (a longer drag gives finer angular control; pulling back within a small `< 18dp` dead zone from touch-down cancels the shot cleanly without firing). Fixed speed keeps every bank shot deterministic, readable, and effortless one-handed.
  - **Aim preview *(proposed & accepted)*:** While dragging, a dashed vermilion guide shows the puck's launch path up to its **first wall/bumper bounce**, plus a short post-bounce directional stub (~28% of room width) so reading multi-bank chains stays rewarding.
  - **Previous-shot ghost line *(proposed & accepted)*:** After a missed shot, a faint muted-ink dashed trace of the previous attempt's launch + first bounce remains visible until the next shot is fired or the room is cleared, allowing micro-adjustments in 1–2 seconds.
- **Shot termination & instant reset:**
  - **Win:** As soon as the final remaining chime target is struck, the room plays its harmonic clear chord, blossoms subtle ink/gold ripples, saves completion to DataStore, and transitions smoothly to the next room after ~950ms (tapping advances immediately).
  - **Miss / Abort:** A shot ends if it exceeds the bounce limit (**14 bounces** *(my call)*), exceeds a safety time limit (**4.5 seconds** *(my call)*), or if the player taps anywhere on screen mid-flight to abort early *(my call)*. On miss, lit targets gently dim back and the puck glides/fades cleanly back to its starting point in ~200ms with zero modal dialogs.

### 5.2 Logical Coordinate System & Physics Contract *(my call)*
- Every room is authored in a normalized **1000 × 1500** logical coordinate space (2:3 portrait aspect ratio), scaled uniformly and centered inside the screen's safe area with clear margins for the top HUD and bottom thumb space.
- **Continuous swept-circle physics:**
  - Puck radius: `18` logical units; chime target radius: `34` logical units (effective hit distance `52` units).
  - Each step computes the exact earliest time-of-impact (`t ∈ [0, dt]`) against all solid segments, stone circles, active gates, and portals—eliminating wall tunneling at any speed and guaranteeing identical trajectories between the preview, live 120Hz playback, and JVM unit tests.
  - **Chime targets are non-deflecting *(my call)*:** Passing through a brass chime ring rings its note, spawns an ink ripple, and lights the ring without altering puck trajectory.
  - **Corner / double-hit stability:** Sequential sub-stepping within a frame with a small epsilon push-out along the surface normal prevents infinite stuck bounces in acute corners.

### 5.3 Chapters & Mechanics (50 Handcrafted Rooms)
Progress is structured into **5 chapters × 10 rooms = 50 rooms** *(proposed & accepted)*, teaching mechanics purely through clean visual affordances (zero text tutorials):

1. **Chapter I — Angle (Rooms 1–10):**
   - Outer room walls + interior angled ink wall segments. Pure bank-shot intuition.
2. **Chapter II — Stone (Rooms 11–20):**
   - Adds **ceramic stone bumpers** (solid circles that reflect off their curved surface normal).
3. **Chapter III — Gate (Rooms 21–30):**
   - Adds **one-way bamboo gates** (passable from the marked open side, reflective wall from the solid back side) and **ink switches** (non-deflecting ring triggers that flip linked toggle-walls between open/dashed and solid mid-shot, with at most 1–2 linked walls per room to stay immediately readable *(my call)*).
4. **Chapter IV — Fold (Rooms 31–40):**
   - Adds **paired ink portals** (visually linked by matching vermilion/indigo calligraphy rings). Entering Portal A teleports the puck to Portal B preserving speed and incoming travel direction *(my call)*, with a brief exit clearance immunity so it cannot immediately re-trigger Portal B.
5. **Chapter V — Resonance (Rooms 41–50):**
   - Combines walls, stone bumpers, gates/switches, and portals into cohesive, rhythmic finales.

**Automated Room Fairness Guarantee *(my call)*:**
- A JVM unit test (`RoomVerificationTest`) runs every room through the production `PhysicsEngine` across a 0.1° angular sweep (3,600 angles).
- Every room must have at least one continuous winning angular band of **≥ 2.5°** in Chapters I–II and **≥ 1.2°** in Chapters III–V.
- No room may be trivially solvable with a 0-bounce straight shot unless it is specifically Room 1 (the very first onboarding shot) *(my call)*.

---

## 6. Visual Direction: Sumi & Washi + Pixel 11 Pro Polish

### 6.1 Dual Palette (Day & Night)
- **Washi (Light — default in system light mode):**
  - Canvas: Warm handmade paper `#F3EEE4`, playfield inset `#ECE6D9`, border `#C7BEB0`.
  - Ink walls & stone outlines: Deep charcoal `#262421`, stone fill `#E3DACB`.
  - Puck & aim preview: Vivid vermilion (`#C84B31`, mapped in Display P3 wide gamut).
  - Chime rings: Brushed brass (`#B68B4C`) unhit → warm glowing gold (`#D9A441`) when struck.
  - Ghost line: Muted warm ink (`#ACA396`).
- **Sumi Ink (Dark — default in system dark mode):**
  - Canvas: True deep OLED sumi `#0B0A09`, playfield inset `#131210`, border `#2E2B26`.
  - Ink walls & stone outlines: Warm ivory ash `#E5DED0`, stone fill `#22201D`.
  - Puck & aim preview: Luminous vermilion (`#E85D3F`, Display P3).
  - Chime rings: Brushed antique gold (`#C9A25B`) unhit → bright warm gold (`#F5CF7B`) when struck.
  - Ghost line: Muted ash (`#58524A`).
- **Theme preference:** Defaults to `SYSTEM`, overridable via a single icon toggle in the minimal top bar (`SYSTEM` / `WASHI` / `SUMI`, persisted in DataStore).

### 6.2 AGSL GPU Shaders & Sensor Polish (API 33+, Fallback on Older APIs)
1. **Paper & Ink Surface Shader:** Subtle procedural fibrous washi grain (light) or soft sumi ink wash vignette (dark) rendered via `RuntimeShader` on the GPU—zero bitmap texture memory overhead.
2. **Ink-in-Water Ripple Shader:** Ring buffer of up to 8 concurrent impact shockwaves (center, start time, tint) expanding smoothly at 120Hz when the puck hits walls, stones, portals, or chimes.
3. **Gyroscope Brass Specular Sheen:** Low-pass-filtered gravity/rotation-vector tilt (`Sensor.TYPE_GRAVITY`, clamped gently to ±25°) shifts a subtle warm specular highlight angle across the brushed-brass chime rings and casts a 2–3dp tactile offset shadow beneath ceramic stone bumpers. Gracefully falls back to a fixed top-left light angle if sensors are unavailable.
4. **LTPO 120Hz Frame Pacing:** The `withFrameNanos` simulation/animation ticker runs ONLY while aiming, while a shot is in flight, or while ripples/room transitions are active. When the room is still, Compose stops invalidating so Pixel's LTPO panel drops refresh rate to save power.

---

## 7. Synthesized Pentatonic Audio & Pixel HD Haptics

### 7.1 Pentatonic Chime Synth
- **Scale *(my call)*:** Japanese **Yo pentatonic** (`D4, E4, G4, A4, B4, D5, E5, G5, A5, B5`)—consonant and soothing regardless of hit order.
- **Timbres (synthesized in Kotlin PCM at startup, played via `SoundPool` with max 12 polyphonic streams):**
  - *Chime ring hit:* Warm bell/koto harmonic envelope stepping up the Yo pentatonic scale with each successive chime hit in a shot; final chime adds a fifth/octave harmonic bloom.
  - *Ink wall bounce:* Soft, damped wooden *clack* / muted koto body tap.
  - *Stone bumper bounce:* Crisp ceramic *tock*.
  - *Switch / Gate / Portal:* Gentle bamboo snap (gate/switch) and soft airy harmonic fifth (portal).
- **Spatial stereo panning:** Each `SoundPool.play()` call sets `leftVolume` / `rightVolume` from the impact's normalized X position (`0.0..1.0`, gently centered to `[0.25..1.0]` so edge hits feel spacious without sounding one-eared).

### 7.2 Pixel HD Haptics
- Uses a dedicated `HapticsController` abstraction:
  - **Android 16 (API 36+) with frequency-envelope support:** Uses `VibrationEffect.BasicEnvelopeBuilder` / `WaveformEnvelopeBuilder` for sculpted resonant swells (portal frequency sweep, room-clear warm swell, damped wood/ceramic wall hits).
  - **API 30–35 fallback:** Uses `VibrationEffect.Composition` primitives (`PRIMITIVE_LOW_TICK`, `PRIMITIVE_TICK`, `PRIMITIVE_CLICK`, `PRIMITIVE_THUD`, `PRIMITIVE_QUICK_RISE`).
  - **API 26–29 fallback:** Short amplitude-scaled `VibrationEffect.createOneShot`.
- **Tactile mapping:**
  - Aim angle micro-scrub (every 3° change while dragging): ultra-light `LOW_TICK`.
  - Ink wall: soft resonant `THUD`.
  - Stone bumper: crisp `CLICK`.
  - Chime target: clear `TICK` escalating lightly in intensity across successive targets.
  - Portal fold: brief rising sweep.
  - Room clear: warm lingering harmonic pulse.
- Muting audio in the top bar leaves haptics on by default so silent play in line still feels tactile; an explicit haptics toggle lives in the chapter drawer.

---

## 8. Navigation, Minimal Chrome & Persistence

- **Main Play Screen (App Entry):**
  - **Top bar (ultra-quiet, edge-to-edge padded):**
    - Left: Chapter & room button (`I · 04`, serif numerals) → opens the **Chapter Sheet**.
    - Right: Sound mute icon + Theme toggle icon.
  - **Center:** Playfield room with subtle inset border.
  - **Bottom:** Clean open thumb space (shows a whisper-quiet `"DRAG ANYWHERE TO AIM"` hint only on Room 1 before the user's very first drag, then disappears permanently *(my call)*).
- **Chapter Sheet (Modal Bottom Sheet):**
  - Lists the 5 chapters (`I · Angle`, `II · Stone`, `III · Gate`, `IV · Fold`, `V · Resonance`) with a compact 10-dot grid per chapter showing cleared (solid brass dot), current (vermilion ring), and unplayed rooms.
  - **Progression rule *(my call)*:** Rooms unlock sequentially, with a **+2 room grace window** (you can always try up to 2 rooms ahead of your frontier so a tricky puzzle never stalls a couch session), plus free replay of any cleared room.
  - Quiet footer row with a Haptics On/Off toggle and a "Reset Progress" action (with confirmation).
- **Persistence (Jetpack DataStore Preferences):**
  - `currentRoomId: Int`
  - `clearedRoomIds: Set<Int>`
  - `themeMode: ThemeMode` (`SYSTEM`, `WASHI`, `SUMI`)
  - `soundEnabled: Boolean` (default `true`)
  - `hapticsEnabled: Boolean` (default `true`)
  - `hasShownAimHint: Boolean` (default `false`)

---

## 9. Left to the Builder

The implementation plan and builder may freely settle:
- Exact Kotlin package layout, module/file names, and Compose state-holder structure.
- Exact DSP synthesis formulas / harmonic overtone ratios for the koto/bell/wood/ceramic PCM waveforms.
- Exact geometry coordinates for all 50 handcrafted rooms (provided every room satisfies the visual clarity, chapter progression, and `RoomVerificationTest` angular-band fairness constraints in §5.3).
- Exact transition curves, ink-trail fade lengths, and AGSL shader uniform math.
- Gradle wrapper and Android test configuration matching sibling repos (`Notch`, `Kaze`).

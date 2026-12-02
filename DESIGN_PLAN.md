# Simple Dig - 16-Bit Spiritual Successor Design & Implementation Plan

## 1. Project Identity & Toolchain

- **Title:** Simple Dig (16-bit spiritual successor to Windmill Software's 1983 *Digger*)
- **Repository Directory:** `/Users/guy/dev/android/games/simple-dig/`
- **Package ID:** `com.happypuppy.simpledig`
- **Engine & Language:** libGDX `1.14.2` (Kotlin, JVM `17` target)
- **Build & Play Compliance:**
  - Android Gradle Plugin `9.5.2`, Gradle `9.9.2`
  - `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36` (enforced by release variant policy gate)
  - `abiFilters += listOf("arm64-v8a", "x86_64")`
  - Extract `natives-arm64-v8a` and `natives-x86_64` into `app/src/main/jniLibs/` via `:app:copyAndroidNatives`, with `packaging.jniLibs.useLegacyPackaging = false` (16 KB ELF page alignment)
  - Release build: `isMinifyEnabled = true`, `isShrinkResources = true`, explicit `proguard-rules.pro`, `ndk.debugSymbolLevel = "SYMBOL_TABLE"`
  - Workspace compliance: MIT `LICENSE` (`Copyright (c) 2026 guyguy2`), `AGENTS.md` + `CLAUDE.md -> AGENTS.md` symlink, and shared skills synced via:
    ```bash
    bash /Users/guy/dev/android/android-hub/scripts/sync-skills.sh --repo /Users/guy/dev/android/games/simple-dig
    ```
- **Reference Templates:**
  - `/Users/guy/dev/android/games/root-beer-rush/` (16-bit sprite pipeline, normalized `.wav` SFX/BGM, Option A dark-first HUD/modals, R8 + 16 KB Gradle setup)
  - `/Users/guy/dev/android/games/common_ui/libgdx/LIBGDX_GUIDE.md` and `/Users/guy/dev/android/games/common_ui/STANDARDS.md`
  - `/Users/guy/dev/android/games/common_ui/ASSET_PIPELINE.md`
- **Orientation, Viewport & Playfield Geometry:**
  - Orientation: `sensorLandscape`
  - Viewport: `ExtendViewport(960f, 540f)` (Y-up virtual world coordinates; backdrop scaled with cover aspect so ultra-wide displays like 20:9 `Pixel_10` never show black pillarboxes)
  - Top HUD Bar: `52` virtual units tall (`y = 488..540`), clear of top cutout/status bar insets, tabular numerals for `SCORE`, `HI`, `LEVEL`, and `LIVES` + accessible `>= 48` virtual unit `PAUSE` button
  - Centered `15 x 10` Mine Playfield: `46 x 46` virtual units per tile (`690 x 460` total, `x = 135..825`, `y = 14..474`)
  - Side Control Gutters: leaves `135+` virtual units on both left and right in 16:9 (and `~250+` units per side on 20:9 `Pixel_10`) for dedicated touch controls (left-thumb D-pad, right-thumb `FIRE` button with recharge arc) that never overlap mine tiles
- **Canonical Emulator:** `Pixel_10` on `emulator-5564` (always pass `-s emulator-5564`, use `-read-only` for parallel instances, never use bare `adb`, never install test builds on physical devices).

---

## 2. 1983 Digger Exact Mechanics Specification (100% Parity)

All simulation rules live in 100% pure Kotlin under `sim/` with zero `android.*` or `com.badlogic.gdx.*` imports so `./gradlew :app:testDebugUnitTest` executes deterministically on the JVM.

### 2.1 Grid, Logical Sub-Coordinates & Tick Clock
- **Grid Dimensions:** `MWIDTH = 15` columns (`h = 0..14`), `MHEIGHT = 10` rows (`v = 0..9`), `150` cells total.
- **Logical Sub-Tile Resolution:** Each cell is `20 x 18` logical units (`300 x 180` logical playfield), giving:
  - `5` horizontal sub-steps per cell (`dx = 4` units/tick, `rx in {0, 4, 8, 12, 16}`)
  - `6` vertical sub-steps per cell (`dy = 3` units/tick, `ry in {0, 3, 6, 9, 12, 15}`)
  - Note: in original coordinates (`x = h * 20 + 12`, `y = v * 18 + 18`), logical bounds are `x in [12..292]`, `y in [18..180]`, with Y-down in simulation (`v = 0` top row, `v = 9` bottom row) mapped cleanly to libGDX Y-up in `render/`.
- **Authentic Tick Rate & 60 FPS Interpolation:**
  - Authentic 1983 tick rate: `12.5 Hz` (`80 ms` per logical tick).
  - Driven inside a deterministic `60 Hz` (`1/60s`, max `4` substeps/frame) fixed-timestep accumulator.
  - Renderers interpolate entity positions (`lerp(prevPos, currPos, alpha)`) at 60 FPS so movement looks 16-bit smooth while logical decisions, collisions, and timers execute with exact tick-for-tick parity.

### 2.2 Sub-Cell Tunnel Carving (`TunnelField` 16-Bit Bitmask)
- Each cell starts as solid earth `0xFFFF` (16-bit integer mask).
- **Slice Bits:**
  - Horizontal slice bits `0..4` (`0x001F`): cleared progressively by `xr / 4` (`0..4`) as an entity tunnels horizontally.
  - Vertical slice bits `6..11` (`0x0FC0`): cleared progressively by `yr / 3` (`0..5`) as an entity tunnels vertically.
  - Center solid flag bit `13` (`0x2000`): cleared once either `(cell & 0x001F) == 0` OR `(cell & 0x0FC0) == 0`.
  - Supporting bits below a bag: bitmask `0xFDF` checks whether dirt beneath a bag is still solid enough to support it.
- **Map Initialization Markers (`15 x 10` Level Strings):**
  - `'S'`: pre-carved junction (clears both vertical `0xD03F` and horizontal `0xDFE0` masks)
  - `'V'`: pre-carved vertical tunnel (`cell &= 0xD03F`)
  - `'H'`: pre-carved horizontal tunnel (`cell &= 0xDFE0`)
  - `'C'`: solid earth (`0xFFFF`) containing an emerald
  - `'B'`: solid earth (`0xFFFF`) containing a gold bag
  - `' '`: solid earth (`0xFFFF`), empty of pickups
- **Tunnel Connectivity (`isFieldClear(dir, h, v)`):**
  - `RIGHT` (`h < 14`): `(field[h + 1, v] & 0x2000) == 0` AND (`(field[h + 1, v] & 0x0001) == 0 || (field[h, v] & 0x0010) == 0`)
  - `LEFT` (`h > 0`): `(field[h - 1, v] & 0x2000) == 0` AND (`(field[h - 1, v] & 0x0010) == 0 || (field[h, v] & 0x0001) == 0`)
  - `UP` (`v > 0`): `(field[h, v - 1] & 0x2000) == 0` AND (`(field[h, v - 1] & 0x0800) == 0 || (field[h, v] & 0x0040) == 0`)
  - `DOWN` (`v < 9`): `(field[h, v + 1] & 0x2000) == 0` AND (`(field[h, v + 1] & 0x0040) == 0 || (field[h, v] & 0x0800) == 0`)

### 2.3 Player (Drill Rig / Excavator)
- **Spawn:** `(h = 7, v = 9)` facing `RIGHT`, `rx = 0, ry = 0`.
- **Movement Speed:** `4` logical units/tick horizontally (`5` ticks/cell), `3` logical units/tick vertically (`6` ticks/cell). Bounded strictly to `[0..14] x [0..9]`.
- **Intersection-Locked Turning + Input Buffer:**
  - Can turn `UP`/`DOWN` only when `rx == 0`; can turn `LEFT`/`RIGHT` only when `ry == 0`.
  - Mobile-friendly directional input buffering remembers the latest requested turn so holding or swiping slightly early executes cleanly on the exact aligned tick.
- **Carving & Pushing:**
  - Carves `TunnelField` bits along its movement direction.
  - Pushing a bag horizontally adds `bagtime = 1` tick pause on the rig.
  - Attempting to push vertically into an intact bag fails, reverts the movement step, and reverses the rig's facing direction.
- **Lives & Extra Lives:**
  - Starts with `3` lives, capped at `5` held in reserve.
  - Awards `+1` extra life at every multiple of `20,000` points (if `lives < 5`).

### 2.4 Fireball Weapon
- **Single Active Projectile:** Only `1` player fireball may exist at a time, launched in the rig's current facing direction.
- **Velocity:** `8` logical units/tick horizontally, `7` logical units/tick vertically.
- **Impacts & 4-Tick Explosion:**
  - Explodes (`expsn` 1..4) upon hitting an enemy (kills enemy, `+250` pts), solid uncarved dirt, a bag, the bonus item, or playfield borders.
- **Cooldown / Recharge Formula:**
  - Starts counting down immediately upon discharge (`notfiring` becomes true after explosion finishes):
    - `rechargeTicks = levOf10 * 3 + 60`
    - `63` ticks (`~5.04 s`) on Level 1, scaling up by `+3` ticks per level to `90` ticks (`~7.20 s`) on Level 10+.
  - Visual charge indicator shown both on the rig's roof turret (`drill_rig_charged` vs `drill_rig_recharging`) and as a circular progress arc around the mobile `FIRE` button.

### 2.5 Gold Bags (`BAGS <= 7` per Stage)
- **Wobble State:**
  - A resting bag (`dir == NONE`, `xr == 0`, `v < 9`) begins wobbling with `wt = 15` ticks (`~1.20 s`) when `(field[h, v + 1] & 0x0FDF) != 0x0FDF` AND the player is NOT moving vertically directly underneath it (`checkDiggerUnderBag`: player moving `UP` or `DOWN` in column `h` at row `v` or `v - 1`).
  - If support is absent and `checkDiggerUnderBag` clears, wobble begins immediately.
- **Falling State:**
  - When `wt` reaches `0`, bag enters `dir = DOWN`, falls at `6` logical units/tick (`3` ticks per row), tracks `fallh` (rows fallen whenever `yr == 0`), carves dirt downward, destroys any emerald in its path, and scares any upward-moving enemy in column `h` (`dir == UP` flips to `dir = DOWN`).
- **Crushing:**
  - Drags collided enemies downward with the falling bag and awards `+250` pts per squashed enemy when the bag lands.
  - Crushes the player if `player.y >= bag.y` (unless player has respawn grace invincibility).
- **Landing & Breaking:**
  - Stops when `v == 9` or `(field[h, v + 1] & 0x0FDF) == 0x0FDF` at `yr == 0`.
  - If `fallh > 1` (dropped 2 or more rows), breaks open into collectable gold nuggets (`gt = 1`). A 1-row drop resets `fallh = 0` and stays an intact bag.
  - If a falling bag lands directly on another bag, the underlying bag is removed.
- **Horizontal Pushing:**
  - Player or enemy pushing horizontally shifts intact resting bag(s) by `4` logical units/tick (full tile shift over `5` ticks).
  - Supports pushing adjacent bag chains if unblocked; reverts if blocked by playfield edge, another enemy, or player.
  - Pushing a bag into an open shaft (`xr == 0` and `(field[h, v + 1] & 0x0FDF) != 0x0FDF`) triggers an immediate drop (`wt = 0`, skipping wobble).
- **Broken Gold Nuggets:**
  - Persist for `goldTime = 150 - levOf10 * 10` ticks (`140` ticks on Level 1 down to `50` ticks on Level 10+).
  - If dirt directly beneath broken gold is dug out (`(field[h, v + 1] & 0x2000) == 0`) while `gt < goldTime - 10`, remaining lifetime snaps to `10` ticks (`gt = goldTime - 10`).
  - Player pickup awards `+500` pts; an enemy touching broken gold eats/destroys it for `0` pts without taking a collision time penalty.

### 2.6 Emeralds & Octave Chain
- Each emerald pickup awards `+25` pts.
- Consecutive timer `emOctTime = 9` ticks (`~0.72 s` between pickups).
- Collecting another emerald while `emOctTime > 0` increments `emChain` (`0..7`) and plays ascending notes `emerald_1`..`emerald_8`.
- Completing an 8-emerald chain awards an extra `+250` octave bonus (`octave_bonus.wav`) and resets `emChain = 0`.
- If `emOctTime` expires before the next emerald, `emChain` resets to `0` on the next pickup.

### 2.7 Enemies: Crawlers (Nobbin) and Burrowers (Hobbin)
- **Spawn Rules:**
  - Up to `6` monster slots; spawn point at `(h = 14, v = 0)` facing `LEFT`, with `stime = 5` ticks pause before moving.
  - Level scaling (`L = min(level, 10)`):
    - `totalMonsters = L + 5` (`6` on Level 1 up to `15` on Level 10+)
    - `maxOnScreen = 3` (Level 1), `4` (Levels 2-7), `5` (Levels 8-10+)
    - `spawnGapTicks = 45 - 2 * L` (`43` ticks on Level 1 down to `25` ticks on Level 10+)
- **Pathfinding at Cell Centers (`xr == 0 && yr == 0`):**
  - Rank 4 candidate directions `(p1, p2, p3, p4)` toward player by larger absolute delta (`|dy| > |dx|` puts vertical first, else horizontal first).
  - During **Bonus Mode**, invert priorities (`p1 <-> p4`, `p2 <-> p3`) so enemies flee away from player.
  - Demote `reverse(currentDir)` to `p4` unless forced into a dead end.
  - On levels `< 6`, swap `p1` and `p3` with probability `1 / (L + 5)` for classic non-robotic wandering.
- **Crawler (Nobbin) Behavior:**
  - Picks the first priority direction where `isFieldClear` is true.
  - Moves `4` units/tick horizontally, `3` units/tick vertically; receives a random double-step on the same tick with probability `1 / (15 - L)`.
  - Changing direction adds a 1-tick pause (`t++`). Monster-monster collision adds `t++` and reverses one monster if both are moving in the same direction.
- **Frustration & Mutation to Burrower (Hobbin):**
  - Crawler increments frustration counter `hnt` on monster-monster collision or failed/blocked bag push.
  - Mutates into a **Burrower** when `hnt > 10 - L` (resets `hnt = 0`).
- **Burrower (Hobbin) Behavior:**
  - Always chooses `p1` regardless of dirt; carves new tunnels through `TunnelField`, eats emeralds (`0` pts, reducing remaining level emeralds), and destroys bags (`hnt > 1`).
  - Increments `hnt` each active move tick (`hnt < 100`) and reverts back to Crawler when `hnt > 30 + 2 * L` (resets `hnt = 0`).

### 2.8 Bonus Mode (Ruby Cherry)
- **Appearance:** Spawns at `(h = 14, v = 0)` as soon as `nextMonster == totalMonsters && nextMonTime == 0`.
- **Activation & Duration:**
  - Touching the cherry awards `+1,000` pts and starts Bonus Mode for `bonusTimeLeft = 250 - 20 * L` ticks (`230` ticks on Level 1 down to `50` ticks on Level 10+).
  - First `20` ticks (`startBonusTimeLeft = 20`) flash/stroboscope before starting `bonus_chase.wav`, and final `20` ticks (`bonusTimeLeft < 20`) flash as a warning before Bonus Mode ends.
- **Frightened Enemies:**
  - Enemies switch to blue/scared sprites and flee.
  - Ramming an enemy eats it for escalating points (`200`, `400`, `800`, `1,600`, `3,200`..., doubling each eat within that Bonus Mode) and increments `totalMonsters++` so another monster can spawn after Bonus Mode ends.
  - Killing an enemy with a fireball or falling bag during Bonus Mode still pays standard `+250` pts.
  - Losing a life immediately cancels Bonus Mode.

### 2.9 Level Clear, Death/Respawn & Stage Progression
- **Level Clear:** Stage ends immediately when `emeraldsRemaining == 0` OR (`nextMonster == totalMonsters && activeMonsters == 0`).
- **Death & Respawn:**
  - Player crushed by a bag or caught by a live enemy outside Bonus Mode enters death sequence (`DGR_DEATH_ARC` / `DGR_DEATH_BAG` -> `DGR_DEATH_ANIM` -> `DGR_DEATH_TOMBSTONE`) showing gravestone (`R.I.P.`) and playing `death_dirge.wav`.
  - Decrements `lives` by `1`. If `lives > 0`: clears active monsters, cancels Bonus Mode, removes any bags that are mid-air/wobbling/broken/sitting on spawn `(7, 9)`, preserves all carved tunnels and remaining emeralds, and respawns player at `(7, 9)` with `50` ticks (`4.0 s`) of grace invincibility (`invin = true, ivt = 50`).
  - If `lives == 0`: transitions to `GAME_OVER`.
- **Stage Layouts & Progression Plan:**
  - Author **8 original handcrafted `15 x 10` mine layouts** (`LevelCatalog.kt`) created specifically for Simple Dig (featuring authentic initial shafts, emerald clusters, overhanging gold-bag traps, and escalating maze complexity, without copying proprietary Windmill Software byte arrays).
  - Progression sequence matches classic Digger's plan: `1 -> 2 -> 3 -> 4 -> 5 -> 6 -> 7 -> 8 -> 6 -> 7 -> 8`, then repeats `5 -> 6 -> 7 -> 8` indefinitely while difficulty parameters cap at `L = min(level, 10)`.

### 2.10 Exact Scoring Table

| Action | Points | Notes |
|---|---|---|
| Emerald pickup | `25` | Advances octave chain while `emOctTime > 0` |
| 8 consecutive emeralds (Octave) | `+250` | Resets chain to `0` |
| Broken gold nuggets pickup | `500` | Dropped >= 2 rows before landing |
| Enemy kill (Fireball or Falling Bag) | `250` | Same `250` pts even during Bonus Mode |
| Bonus cherry pickup | `1,000` | Starts Bonus Mode |
| Bonus Mode enemy eat | `200`, `400`, `800`, `1,600`, ... | Doubles per eat; resets each Bonus Mode |
| Extra life threshold | `+1` life | Every `20,000` pts (max `5` held) |

---

## 3. Original 16-Bit Art, Sprites & Audio Asset Plan

All visual and audio assets will be generated from scratch for Simple Dig following `/Users/guy/dev/android/games/common_ui/ASSET_PIPELINE.md`.

### 3.1 Visual Asset Direction & Pipeline
- **Unified Style Prefix (`image-generator` subagents):**
  > `1990s 16-bit SNES/Neo-Geo arcade pixel art, crisp dark outlines, warm underground mine lighting, rich saturated shading, strictly NO text, NO letters, NO numbers, NO watermarks, NO UI chrome.`
- **Chroma-Key & Alpha-Cut Pipeline:**
  - All foreground sprites generated `1:1` on flat `#FF00FF` magenta with generous margins and **strictly NO pink or magenta colors on the subject itself** (note: use ruby/crimson red for cherries and glowing cyan/cobalt blue for scared enemies so magenta despill never punches holes in sprites).
  - Process raw `.jpg` outputs via Python (`uv run --no-project --with pillow --with numpy`): corner-seeded 4-neighbor BFS flood-fill, interior enclosed-cutout pass, 2px despill halo removal, tight-crop with 2px pad, resize to target sprite size, and composite onto a dark checkerboard (`#1C1412` / `#2C201C`) contact sheet for visual inspection before integration.

### 3.2 Complete Visual Asset Manifest (`app/src/main/assets/`)
- **Backdrop (`sprites/bg_cavern.png`):** `1024 x 576` carved subterranean rock cavern wall backdrop (attenuated `0.72x` brightness + radial edge vignette so carved tunnels and sprites pop at high contrast).
- **4 Tileable Soil Strata (`sprites/soil_*.png`, `92 x 92` tiles):**
  - `soil_sandstone.png` (Stages 1-2: warm amber/ochre sandstone strata)
  - `soil_copper.png` (Stages 3-4: deep terracotta & copper-vein earth)
  - `soil_amethyst.png` (Stages 5-6: slate-indigo bedrock with subtle mineral flecks; avoiding `#FF00FF`)
  - `soil_basalt.png` (Stages 7-8: volcanic charcoal basalt with warm magma seams)
- **Player Excavator Sprites:**
  - `drill_rig_charged.png` (golden-yellow armored mining rig with glowing cyan roof turret, facing RIGHT)
  - `drill_rig_recharging.png` (turret dimmed/venting while fireball recharges)
  - `drill_rig_tread2.png` (alternate wheel/drill-head frame for tread animation)
  - `gravestone_rip.png` (16-bit carved granite gravestone marker for death sequence)
- **Enemy Sprites:**
  - `crawler_1.png`, `crawler_2.png` (wide-eyed chittering subterranean beetle/monster, 2-frame walk cycle)
  - `burrower_1.png`, `burrower_2.png` (horned armored digger-beast with glowing drills/claws, 2-frame stomp cycle)
  - `enemy_scared_1.png`, `enemy_scared_2.png` (frightened cobalt-blue pulsing monster for Bonus Mode)
  - `enemy_squashed.png` (flattened comedy pancake sprite dragged under falling bags)
- **Props & Projectiles:**
  - `bag_intact.png` (tied canvas gold sack with stitched coin emblem)
  - `bag_wobble_l.png`, `bag_wobble_r.png` (tilted left/right wobble frames)
  - `bag_falling.png` (elongated motion-stretched falling sack)
  - `gold_nuggets.png` (glinting pile of spilled gold coins/nuggets)
  - `emerald_gem.png` (faceted glowing green emerald crystal)
  - `bonus_cherry.png` (glossy ruby-red twin cherries with emerald leaf)
  - `fireball_1.png`, `fireball_2.png` (spinning amber/white energy bolt)
  - `explosion_1.png` (4-frame/scalable starburst spark sprite)
- **UI & Branding:**
  - `fonts/arcade_ui.fnt` + `fonts/arcade_ui.png` (36px anti-aliased BMFont with fixed-width tabular digits `0`-`9`)
  - `images/happy_puppy_logo.png` (copied from `/Users/guy/dev/android/common/puppy_logo_w_word.png` for the About screen)
  - Adaptive vector launcher icon (`res/mipmap-anydpi-v26/`) + `#0B1020` zero-flash splash icon (`res/values/styles.xml`)

### 3.3 Audio Manifest (`scripts/generate_sfx.py`)
Synthesize all audio as `22050 Hz` 16-bit mono PCM `.wav` files (zero external licensing risk, instant `SoundPool` load, verified with `ffmpeg -af volumedetect`):
- **21 Peak-Normalized SFX (`-0.7 dB` peak):**
  - `emerald_1.wav` .. `emerald_8.wav` (ascending C5..C6 major scale chimes for consecutive emerald octaves)
  - `octave_bonus.wav` (sparkling triad fanfare on 8th emerald)
  - `gold_pickup.wav` (rich multi-coin clink)
  - `bag_wobble.wav` (short creak/rattle tick)
  - `bag_fall.wav` (descending pitch whistle)
  - `bag_break.wav` (crunchy burst + coin spill)
  - `fire_shoot.wav` (punchy laser/plasma thump)
  - `fire_explode.wav` (crunchy retro noise burst)
  - `enemy_kill.wav` (descending zap/splat)
  - `enemy_eat_bonus.wav` (rising arcade gulp)
  - `bonus_pickup.wav` (bright ruby power-up chime)
  - `stage_clear.wav` (triumphant 16-bit arpeggio)
  - `player_die.wav` (impact crunch)
  - `ui_click.wav` (crisp tactile UI tap)
- **3 Peak-Normalized Music / Stinger Tracks (`-6.0 dB` peak):**
  1. `music/mine_theme.wav` - 100% original bouncy staccato 16-bit arcade loop (inspired by classic synthesizer arcade energy without infringing copyrighted *Popcorn*)
  2. `music/bonus_chase.wav` - high-energy 16-bit chiptune arrangement of Rossini's public-domain *William Tell Overture* (1829)
  3. `music/death_dirge.wav` - short 16-bit chiptune arrangement of Chopin's public-domain *Funeral March* (1837)

---

## 4. Kotlin + libGDX Architecture & File Layout

```text
/Users/guy/dev/android/games/simple-dig/
├── AGENTS.md
├── CLAUDE.md -> AGENTS.md
├── LICENSE                                  # MIT License (Copyright (c) 2026 guyguy2)
├── README.md
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── screenshots/                             # Verified Pixel_10 emulator captures
├── scripts/
│   ├── process_sprites.py                   # Alpha-cut, interior cutout, 2px despill, contact sheet
│   └── generate_sfx.py                      # 21 SFX + 3 BGM WAV synthesis + loudness audit
└── app/
    ├── build.gradle.kts                     # libGDX 1.14.2, targetSdk = 36, copyAndroidNatives, R8
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml          # sensorLandscape, exported launcher, zero INTERNET perm
        │   ├── assets/
        │   │   ├── fonts/                   # arcade_ui.fnt + arcade_ui.png
        │   │   ├── images/                  # happy_puppy_logo.png
        │   │   ├── music/                   # mine_theme.wav, bonus_chase.wav, death_dirge.wav
        │   │   ├── sfx/                     # 21 normalized WAV SFX
        │   │   └── sprites/                 # bg_cavern.png, soil_*.png, rig, enemies, props
        │   ├── res/                         # Adaptive launcher icons + #0B1020 splash theme
        │   └── java/com/happypuppy/simpledig/
        │       ├── AndroidLauncher.kt       # Splash hold, edge-to-edge dark bars, ANIMATOR_DURATION_SCALE
        │       ├── SimpleDigGdxGame.kt      # Thin ApplicationAdapter, ExtendViewport, lifecycle & Back key
        │       ├── sim/                     # 100% PURE KOTLIN (zero android.* / gdx.* imports)
        │       │   ├── DigModels.kt         # Grid constants, Direction, Entity snapshots, GamePhase, HudState
        │       │   ├── LevelCatalog.kt      # 8 original 15x10 layouts + classic stage plan + level scaling
        │       │   ├── TunnelField.kt       # 16-bit bitmask carving + isFieldClear + bag support queries
        │       │   ├── DigSimulation.kt     # Exact player, bag, fireball, emerald, monster, bonus rules
        │       │   └── DigEngine.kt         # Deterministic 60 Hz fixed-timestep -> 12.5 Hz tick accumulator
        │       ├── render/
        │       │   ├── DigSprites.kt        # Texture loader & centralized dispose()
        │       │   ├── DirtMaskRenderer.kt  # Dirty-cell Pixmap -> Texture mask composited over soil strata
        │       │   └── DigRenderer.kt       # Painter's order, 60 FPS lerp, pooled particles, GL_BLEND hygiene
        │       ├── input/
        │       │   └── DigInputController.kt # Multi-touch D-Pad + Fire (or Swipe + Fire) + Keyboard
        │       ├── audio/
        │       │   └── DigAudioController.kt # Cooldown SFX pool, octave chime, 3-track BGM, haptics, shake
        │       ├── ui/
        │       │   ├── GameUiPrimitives.kt  # Option A dark-first HUD bar, modal cards, buttons, hit-testing
        │       │   └── DigHudAndModals.kt   # HUD, Title, Pause, Level Complete, Game Over, Settings, About
        │       └── data/
        │           └── GameRepository.kt    # Corruption-safe local Preferences (high score, toggles, mode)
        └── test/java/com/happypuppy/simpledig/sim/
            ├── TunnelFieldTest.kt
            ├── BagPhysicsTest.kt
            ├── MonsterAiTest.kt
            ├── FireballAndBonusTest.kt
            └── DigSimulationTest.kt
```

### Key UI & UX Integration Details
- **Option A Dark-First Chrome:** Uses HappyPuppyApps shared tokens (`#0B1020` canvas, `#11182C` HUD/cards, `#18223D` elevated tiles, `#2B3A5C` 1-2px borders, `#F8FAFC` / `#94A3B8` text, `#22D3EE` primary accent, `#F59E0B` gold/bonus accent, `#FB7185` danger/lives).
- **Controls Options in Settings:**
  - **Arcade Pad (Default):** Dedicated left-thumb 4-way D-Pad in the left gutter + right-thumb `FIRE` button with live recharge cooldown ring in the right gutter.
  - **Swipe + Fire:** Swipe anywhere in the left/center play zone to queue directional turns + right-thumb `FIRE` button.
  - **Hardware Keyboard:** Arrow keys or `WASD` to move, `Space` or `F1` to fire, `P` / `Esc` / Android `BACK` to pause.
- **Settings Toggles (all wired end-to-end):** Sound Effects, Music, Haptics, Controls Layout (`Arcade Pad` / `Swipe + Fire`), Reduced Motion (combined with system `ANIMATOR_DURATION_SCALE == 0`), plus Reset High Score confirmation dialog (`Cancel` safe default) and link to Dedicated About screen (`versionName (versionCode)`, Happy Puppy badge, `"Offline-first - No data collected"`, MIT License).
- **Lifecycle Hygiene:** Auto-pause (`PLAYING -> PAUSED`) and stop active music/SFX on `ApplicationAdapter.pause()` / Android `onPause` / Back key; modal overlays consume all pointer events so touch controls underneath cannot receive stray taps.

---

## 5. Phased Implementation & Verification Plan

### Phase 1: Repository Scaffold, Pure-Kotlin Simulation & JVM Tests
1. Create `/Users/guy/dev/android/games/simple-dig/` with Gradle/AGP `9.5.2`/libGDX `1.14.2` config (`targetSdk = 36`, `copyAndroidNatives`, `useLegacyPackaging = false`, `proguard-rules.pro`), `AGENTS.md`, `CLAUDE.md -> AGENTS.md`, MIT `LICENSE`, and sync shared skills.
2. Implement `sim/` (`DigModels.kt`, `LevelCatalog.kt`, `TunnelField.kt`, `DigSimulation.kt`, `DigEngine.kt`) with zero Android/libGDX imports.
3. Write `>= 25` deterministic JVM unit tests covering:
   - Sub-cell tunnel carving bitmasks (`0xFFFF`, `0x001F`, `0x0FC0`, `0x2000`) and `isFieldClear` edge connectivity
   - Player intersection-locked turning (`rx == 0`, `ry == 0`), input buffering, and vertical bag push bounce
   - Bag wobble delay (`wt = 15`), player-under-bag anti-wobble guard, instant drop when pushed off an edge, 1-row intact landing vs `>= 2`-row gold break, chain pushes, monster scaring (`DIR_UP -> DIR_DOWN`), enemy/player crushing, and broken-gold collapse acceleration (`goldTime - 10`)
   - Emerald `+25`, 8-consecutive octave `+250` bonus within `emOctTime = 9`, and chain reset on timeout
   - Fireball single-shot lock, dirt/edge/enemy explosion, and `levOf10 * 3 + 60` recharge scaling
   - Crawler -> Burrower frustration mutation (`hnt > 10 - L`), Burrower digging/emerald-eating/bag-destroying & reversion (`hnt > 30 + 2 * L`), level scaling `1..10`, and stage layout sequence `1..8 -> 6..8 -> 5..8`
   - Bonus cherry spawn after final enemy spawns, fleeing pathfinding, doubling monster eat points (`200/400/800/...`), `totalMonsters++` respawn rule, and `+1` extra life every `20,000` pts (capped at `5`)
   - Life loss preserving tunnels & emeralds while clearing unstable bags and monsters, and `GAME_OVER` at `0` lives.

### Phase 2: Custom 16-Bit Art, Contact-Sheet QA & Normalized Audio
1. Launch parallel `image-generator` subagents using the unified 16-bit underground mine style prefix to generate all backdrops, 4 soil strata tiles, rig sprites, enemy sprites, bags, nuggets, emeralds, cherry, fireball, explosion, and gravestone.
2. Run `scripts/process_sprites.py` to perform corner BFS alpha-cut, interior cutout, 2px magenta despill, crop/resize, and dark checkerboard contact-sheet generation; visually inspect the contact sheet and regenerate any sprite with artifacts or clipped edges.
3. Copy `/Users/guy/dev/android/common/puppy_logo_w_word.png` to `assets/images/happy_puppy_logo.png` and reuse verified `arcade_ui.fnt` + `.png` BMFont.
4. Run `scripts/generate_sfx.py` to synthesize all `21` SFX (`-0.7 dB` peak) and `3` BGM/stinger tracks (`-6.0 dB` peak) and verify loudness on every file via `ffmpeg -af volumedetect`.

### Phase 3: Rendering, Controls, Audio & Option A UI
1. Implement `DirtMaskRenderer.kt` (updating only dirty cell regions in a `Pixmap` uploaded on change) and `DigRenderer.kt` (strict painter's order, 60 FPS interpolation, pooled dig/spark particles, `GL_BLEND` hygiene, zero per-frame allocations).
2. Implement `DigInputController.kt` (multi-touch pointer-isolated Arcade Pad + Swipe + Fire + keyboard) and `DigAudioController.kt` (cooldown-throttled SFX, octave chime, 3-track BGM switcher, haptics, reduced-motion screen shake).
3. Implement `GameUiPrimitives.kt`, `DigHudAndModals.kt`, `GameRepository.kt`, `SimpleDigGdxGame.kt`, `AndroidLauncher.kt`, and adaptive vector launcher + splash resources.

### Phase 4: Full Verification Gate, Emulator Smoke Test & Docs
1. Run full Gradle verification:
   ```bash
   JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
     ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
   ```
2. Verify `16 KB` ELF page alignment (`align 2**14` or `2**16`) on all `lib/arm64-v8a/*.so` entries inside the release APK via `llvm-objdump -p`.
3. Install and run on `Pixel_10` (`-s emulator-5564`):
   - Measure cold start via `am start -W`
   - Exercise Title, Gameplay (digging, shooting, pushing/dropping bags, pausing), Settings, About, and Game Over
   - Confirm 60 FPS, clean `logcat` (zero crashes/ANRs/OpenGL errors), auto-pause on `HOME`, Back key pause, and clean cutout/navigation-bar margins
   - Capture screenshots into `screenshots/{title,playing,paused,settings,about,gameover}.png`.
4. Write `README.md` with screenshot gallery, mechanics summary, architecture tree, and `[MIT](LICENSE)` link, then initialize local git and commit verified changes cleanly (no remote push and no Play publish).

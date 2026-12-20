# Retro Digger

Play display name: **Retro Digger** (repo: `simple-dig`, package: `com.happypuppy.simpledig`).

A 16-bit libGDX (Kotlin) spiritual successor to Windmill Software's 1983 *Digger*, built with deterministic pure-Kotlin gameplay mechanics, custom SNES/Neo-Geo pixel art, peak-normalized synthesized WAV audio, and HappyPuppyApps Option A dark-first UI.

## Screenshots

| Title | Active Gameplay | Paused |
|---|---|---|
| ![Title](screenshots/title.png) | ![Playing](screenshots/playing.png) | ![Paused](screenshots/paused.png) |

| Settings | About | Game Over |
|---|---|---|
| ![Settings](screenshots/settings.png) | ![About](screenshots/about.png) | ![Game Over](screenshots/gameover.png) |

## Features & 1983 Digger Parity

- **Pure-Kotlin Simulation (`sim/`):** `15 x 10` grid (`20 x 18` sub-units/cell, `12.5 Hz` logical ticks interpolated at `60 FPS`), zero `android.*` or `com.badlogic.gdx.*` imports, backed by deterministic JVM unit tests.
- **16-Bit Sub-Cell Tunnel Carving (`TunnelField`):** Exact `0xFFFF` cell bitmask clearing (`0x001F` horizontal slices, `0x0FC0` vertical slices, `0x2000` center flag, `0x0FDF` bag support) rendered via dirty-cell `Pixmap` updates over 4 custom soil strata (`sandstone`, `copper`, `amethyst`, `basalt`).
- **Gold Bag Physics:** `15`-tick wobble delay, vertical player-under-bag anti-wobble guard, instant shaft drop when pushed off an edge, `1`-row intact drop vs `>= 2`-row gold break (`+500` pts), horizontal chain pushes, monster scaring & crushing (`+250` pts), and undercut gold collapse acceleration (`goldTime - 10`).
- **Emeralds & Octave Chains:** `+25` pts per emerald with an 8-note ascending C5-C6 chime chain (`emOctTime = 9` ticks) awarding a `+250` octave bonus.
- **Crawlers & Burrowers:** Level-scaled spawning (`totalMonsters = L + 5`, `spawnGap = 45 - 2*L`), frustration mutation (`hnt > 10 - L`) from tunnel-following Crawler to earth-digging Burrower, and reversion (`hnt > 30 + 2*L`).
- **Fireball & Ruby Cherry Bonus Mode:** Single active fireball (`levOf10 * 3 + 60` recharge ticks) with live recharge ring; Ruby Cherry spawns after the final monster, awards `+1,000` pts, switches enemies to fleeing cobalt sprites, and doubles bonus-eat points (`200 / 400 / 800 / ...`).
- **Custom 16-Bit Art & Normalized Audio:** 26 custom pixel-art assets processed via corner-BFS `#FF00FF` alpha-cut + 2px despill (`scripts/process_sprites.py`), 21 peak-normalized (`-0.7 dB`) SFX, and 3 peak-normalized (`-6.0 dB`) music tracks (`mine_theme.wav`, public-domain *William Tell Overture*, and public-domain *Funeral March* via `scripts/generate_sfx.py`).
- **Multi-Touch & Hardware Controls:** Pointer-isolated left-gutter 4-way D-Pad + right-gutter `FIRE` button (plus optional `Swipe + Fire` mode) and keyboard support (`WASD`/Arrows, `Space`/`F1`, `P`/`Esc`/Back).

## Project Architecture

```text
simple-dig/
├── app/src/main/
│   ├── assets/
│   │   ├── fonts/               # arcade_ui.fnt + arcade_ui.png (tabular numerals)
│   │   ├── images/              # happy_puppy_logo.png
│   │   ├── music/               # mine_theme.wav, bonus_chase.wav, death_dirge.wav
│   │   ├── sfx/                 # 21 peak-normalized (-0.7 dB) WAV SFX
│   │   └── sprites/             # bg_cavern.png, 4 soil_*.png tiles, 21 alpha-cut sprites
│   └── java/com/happypuppy/simpledig/
│       ├── AndroidLauncher.kt
│       ├── SimpleDigGdxGame.kt
│       ├── sim/                 # Pure Kotlin: DigModels, LevelCatalog, TunnelField, DigSimulation, DigEngine
│       ├── render/              # DigSprites, DirtMaskRenderer, DigRenderer
│       ├── input/               # DigInputController
│       ├── audio/               # DigAudioController
│       ├── ui/                  # GameUiPrimitives, DigHudAndModals
│       └── data/                # GameRepository
├── app/src/test/java/com/happypuppy/simpledig/sim/
├── scripts/
│   ├── process_sprites.py       # Alpha-cut, interior cutout, 2px despill, contact sheet
│   └── generate_sfx.py          # 21 SFX + 3 BGM WAV synthesis
├── screenshots/                 # Verified Pixel_10 captures
├── docs/archive/DESIGN_PLAN.md
└── LICENSE                      # MIT License
```

## Build & Verify

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

Install and launch on `Pixel_10` (`emulator-5564`):

```bash
adb -s emulator-5564 install -r app/build/outputs/apk/release/app-release.apk
adb -s emulator-5564 shell am start -W -n com.happypuppy.simpledig/.AndroidLauncher
```

## License

Released under the [MIT](LICENSE) License.

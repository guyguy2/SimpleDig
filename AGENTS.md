# Simple Dig - AGENTS.md

Repo-specific contracts for **Simple Dig** (`/Users/guy/dev/android/games/simple-dig/`). Workspace rules in [../AGENTS.md](../AGENTS.md) and [../../AGENTS.md](../../AGENTS.md) also apply.

## Identity & Toolchain
- **Package ID:** `com.happypuppy.simpledig`
- **Engine:** libGDX `1.14.2` (Kotlin, JVM 17)
- **Android SDK:** `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`
- **Orientation:** `sensorLandscape` (`960 x 540` virtual world via `ExtendViewport`, `46 x 46` mine tiles centered at `x = 135..825`, `y = 14..474`)
- **Emulator Port:** `emulator-5564` (`Pixel_10`, 16 KB ELF image). Never target physical devices or bare `adb`.

## Architecture
- `sim/` - 100% pure Kotlin simulation (`DigModels.kt`, `LevelCatalog.kt`, `TunnelField.kt`, `DigSimulation.kt`, `DigEngine.kt`). Zero `android.*` or `com.badlogic.gdx.*` imports.
- `render/` - Sub-cell dirt mask renderer (`DirtMaskRenderer.kt`), 16-bit texture registry (`DigSprites.kt`), and painter's-order 60 FPS interpolated renderer (`DigRenderer.kt`).
- `input/` - Multi-touch isolated Arcade D-Pad + Fire and Swipe + Fire + keyboard controls (`DigInputController.kt`).
- `audio/` - Cooldown-throttled 21-SFX WAV pool, 3-track BGM switcher, haptics, and reduced-motion trauma shake (`DigAudioController.kt`).
- `ui/` & `data/` - HappyPuppyApps Option A dark-first HUD, modals, Settings, About (`GameUiPrimitives.kt`, `DigHudAndModals.kt`), and corruption-safe `Preferences` (`GameRepository.kt`).

## Build & Verify
```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

## Emulator Targeting
Always target `-s emulator-5564` with `-read-only` when running parallel `Pixel_10` instances; never use bare `adb` or install test builds on physical phones.

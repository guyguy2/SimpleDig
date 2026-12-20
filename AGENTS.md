# Simple Dig - AGENTS.md

Repo-specific contract for **Simple Dig**. Workspace rules in [../AGENTS.md](../AGENTS.md) also apply.

## Identity
- **Play display name:** `Retro Digger` (repo `simple-dig`, package `com.happypuppy.simpledig`, `cicd/apps.json` alias: `simpledig`)
- **Stack:** libGDX (Kotlin, JVM 17); `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`; `sensorLandscape` (`ExtendViewport(960f, 540f)`, `46 x 46` mine tiles centered at `x = 135..825`, `y = 14..474`); zero `INTERNET` permission

## Architecture & Invariants
- `sim/` (`DigModels`, `LevelCatalog`, `TunnelField`, `DigSimulation`, `DigEngine`) MUST have zero `android.*` or `com.badlogic.gdx.*` imports so JVM tests run deterministically.
- `render/` (`DirtMaskRenderer`, `DigSprites`, `DigRenderer`), `input/` (`DigInputController`), `audio/` (`DigAudioController`), `ui/` (`GameUiPrimitives`, `DigHudAndModals`), and `data/` (`GameRepository`).
- Preserve 16-bit sub-cell tunnel bitmask (`TunnelField`) and gold-bag wobble/collapse parity.

## Build & Verify
See [README.md](README.md) (`emulator-5564` for `Pixel_10`).

## Agent Execution
Follow [../AGENTS.md](../AGENTS.md) (`games/AGENTS.md`) Section 6 for subagents, Rex panes, one-at-a-time prompting, and UI icon-over-text rules.

# Simple Dig - AGENTS.md

Repo-specific contract for **Simple Dig**. Workspace rules in [../AGENTS.md](../AGENTS.md) also apply.

## Identity
- **Package ID:** `com.happypuppy.simpledig` (`cicd/apps.json` alias: `simpledig`)
- **Stack:** libGDX (Kotlin, JVM 17); `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`; `sensorLandscape` (`ExtendViewport(960f, 540f)`, `46 x 46` mine tiles centered at `x = 135..825`, `y = 14..474`); zero `INTERNET` permission

## Architecture & Invariants
- `sim/` (`DigModels`, `LevelCatalog`, `TunnelField`, `DigSimulation`, `DigEngine`) MUST have zero `android.*` or `com.badlogic.gdx.*` imports so JVM tests run deterministically.
- `render/` (`DirtMaskRenderer`, `DigSprites`, `DigRenderer`), `input/` (`DigInputController`), `audio/` (`DigAudioController`), `ui/` (`GameUiPrimitives`, `DigHudAndModals`), and `data/` (`GameRepository`).
- Preserve 16-bit sub-cell tunnel bitmask (`TunnelField`) and gold-bag wobble/collapse parity.

## Build & Verify
See [README.md](README.md) (`emulator-5564` for `Pixel_10`).

## Agent Execution

- Use subagents (`invoke_subagent`, `run_workflow`, `/swarm`) and/or Rex panes running separate `agy` instances (`rex split` / `rex window new ... -- agy -i "..."` or `agy -p "..."`) as needed when parallelism, context isolation, or a live monitorable session makes sense. Skip delegation for trivial edits; isolate concurrent writers via `workspace: "share"` or `git worktree add`, and follow `/Users/guy/dev/android/AGENTS.md` (Section 4) and `android-orchestration`.
- Prompt the user **one decision or action at a time** (multiple choice via `ask_question` when available, with `(Recommended)` first and a brief reason; see `/Users/guy/dev/android/AGENTS.md` Section 5).
- **UI Controls:** Prefer clear, recognizable icons over text labels in buttons, toolbars, and compact controls whenever the meaning is obvious (pair icon-only controls with localized `contentDescription`, tooltips where helpful, and `>= 48.dp` touch targets; keep concise text only when an icon alone would be ambiguous).

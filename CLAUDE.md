# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this project is

An unofficial Android TV client for [Kick](https://kick.com) (live-streaming platform), written in native Kotlin. It talks to Kick's public web endpoints — there is no backend of our own, and no Kick account login.

The Gradle project lives in `app/` (so the module itself is `app/app/`). Design docs are in `docs/`.

This replaces an earlier Flutter app, which now lives in its own repository (`yunuskorkmaz/kick_codeoxy`) and is no longer part of this one.

## Build and test

Windows note: Git Bash trips over `gradlew` (cygpath errors) — use PowerShell.

```
cd app
.\gradlew.bat assembleDebug testDebugUnitTest
```

## Architecture (decided, see the design spec for full detail)

`docs/specs/2026-08-12-android-tv-native-rewrite-design.md` is the primary source for screen-by-screen behavior, color tokens, and what's deliberately out of scope. Read it before making architectural or UI decisions — don't re-derive choices already made there.

- **Target:** Android TV only (no mobile/tablet), landscape, Leanback launcher
- **UI:** Jetpack Compose for TV — chosen over classic View/Leanback despite targeting low-RAM TV boxes; a deliberate tradeoff, don't revisit without discussion
- **Architecture:** MVVM + Repository, `StateFlow` for UI state, Paging 3 for the infinite grids
- **Networking:** Retrofit + OkHttp. The official OAuth Kick API (`/public/v2/*`) is explicitly out of scope — no developer app registration. Everything goes through undocumented web endpoints (`/api/v1,v2/*`, `/stream/*`)
- **Video:** Media3 (ExoPlayer) — HLS, quality variants resolved automatically from the master playlist
- **Chat:** Read-only, via Pusher WebSocket (public app key, no auth) — connected only while the live player screen is open
- **Local storage:** DataStore for favorites and settings (favorites are local-only by design)
- **Images:** Coil, with a capped memory cache for low-RAM devices

## Constraints that keep biting

- **Fail-soft, two tiers.** Primary content (featured feed, category list) throws in the repository so Paging/the ViewModel can surface `UiState.Error` with a retry button. Optional content (clips tab, single-channel lookups) catches, logs, and returns null so the feature hides itself. Silent `catch {}` is banned either way.
- **No scale animation on focus.** Focus is a 2dp `#53FC18` border plus a light `drawBehind` glow, ~110ms alpha. tv-material components default to scaling on focus, so every `Surface`/`Button` pins `scale`, `focusedScale`, etc. to `1f`.
- **The endpoint inventory in the design spec is partly wrong.** Several documented paths 404 or need auth; the working ones were found by probing the live API. Check the board memory (below) before trusting a path from the spec.
- **Every screen needs a D-pad focus starting point.** A screen that composes with nothing focused leaves the remote dead. Watch this especially when an error state clears and its retry button leaves composition.

<!-- kanban-tasks:policy:start -->
## Task Board + Project Memory

This repo is connected to the `kick-codeoxy-native` project on the kanban-tasks board.

- At the start of a session, call `get_next_task` (project: `kick-codeoxy-native`) and tell the user which task number you're working on.
- Call `start_task` when you actually begin work on a task.
- If you discover subtasks while working, add them with `add_task`, passing `parent_task_id` set to the task you're currently on.
- Call `add_memory` whenever one of these emerges:
  - `decision` — a choice made among alternatives worth remembering later.
  - `architecture_note` — a structural/design fact about the system.
  - `learning` — something discovered while working (a gotcha, a root cause, a behavior).
  - `constraint` — a rule that must hold going forward.
- `constraint` entries returned by `get_next_task` are binding — follow them, don't just note them.
- If something in memory turns out to be wrong or outdated, call `invalidate_memory` — **never** `delete_memory`. Pass `replacement_content` when there's a new truth to record; leave it out when the old one simply no longer applies. The old entry stays in history and stops being shown to future sessions.
- When finishing a task, call `mark_task_done` and include a `learning` if something is worth recording.
- Use `search_memory` to check prior decisions/learnings before assuming. Add `include_invalid: true` to see superseded history.
- **Memory-first lookup:** when given work that needs project knowledge (endpoints, theme tokens, scope decisions, architecture), query `search_memory` / `get_next_task` FIRST — before re-reading the design spec or re-deriving from code. The board memory holds the endpoint inventory, color tokens, scope exclusions, and key decisions; fall back to the spec file only for detail the memory doesn't cover.
<!-- kanban-tasks:policy:end -->

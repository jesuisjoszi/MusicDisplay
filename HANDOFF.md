# MusicDisplay - handoff

## Pre-release differences (2026-12-04)

Full API list: `../PRERELEASE_NOTES.md`.

- Copy of the release project; `build.gradle.kts` compiles against the pre-release `HytaleServer.jar`, stages jars in `../_build/` and installs into `%APPDATA%/Hytale/data/pre-release/Mods`.
- Global rewrites where used: `server.worldgen` -> `builtin.worldgen`, `NPCEntity` role calls -> `NPCComponent`, `World.scheduleAfter` -> `CompletableFuture.delayedExecutor`, `SCHEDULED_EXECUTOR` -> `getTaskScheduler()`, new packet args (chunk grid id / null).
- `BlobCommonAsset` implements the new abstract `readBlobPrefix(int)`.
- Status: compiles, loads on a headless pre-release server; not tested in game.

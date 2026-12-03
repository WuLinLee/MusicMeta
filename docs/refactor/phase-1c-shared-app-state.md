# Phase 1C Step 1 — App-scoped playback and session state

Base: 4fd4c08d74df45f0a3f11157ffef88d78ffa8c14 (PR #60 branch `fix/debug-coexist-phase1b`).

## Implementation
- `MusicMetaNavigation` creates one `MusicMetaAppState` above `NavHost` for the existing destination and future tabs.
- Current preview song, playlist context, queue / queued-next, `previewPlaybackGeneration`, `PreviewPlayer`, playback / buffering / progress / lyrics state, navigation callback and playback Jobs live in the shared holder.
- Status text, error summaries, SAF destination URI, active download destination name, overlay session flags, playback mode and lyric display preferences also live in the holder.
- Media-session synchronization, three-window overlay synchronization, lyric-line updates, progress polling and notification permission handling run above `NavHost`.
- `FloatingMiniPlayerBridge` is registered at the root and delegates to the active destination handler; player release follows root disposal.
- Long-running preview resolution / adjacent-track lookup use a root coroutine scope; normal scrolling remains destination-scoped.

## Preserved boundaries
- No changes to the `PreviewPlayer` / Android `MediaPlayer` adapter, queue policy, source matching, URL resolution, provider selection, quality, lyrics or cover retrieval.
- No changes to `MediaPlaybackService`, `FloatingMiniPlayerService`, bridge command protocol, three-window UI, gestures or long-press behavior.
- No changes to SharedPreferences keys or cache format. Saved SAF destination continues to be validated against its persisted read/write grant.
- Downloads remain on the existing Activity-scoped `DownloadViewModel` / `DownloadCoordinator` path.
- The current single-destination layout is unchanged.

## Validation
- Run unit tests, Debug / Release builds, APK alignment / signing / package checks and artifact upload on the final exact PR head.
- CI does not equal device acceptance; playback continuity, lock-screen / Bluetooth, overlay and SAF behavior remain device checks.
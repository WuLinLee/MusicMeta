# Phase 1C Step 3 — MiniPlayer and NowPlayingSheet

Base: PR #62 final head `3513d9170b548002554c382a7ccc294581a1b5b7`.

## Implementation

- Add a compact `MiniPlayer` above the three-tab NavigationBar. It uses the same `MusicMetaAppState` player/song/cover/progress state as the existing playback callbacks.
- Tapping the MiniPlayer opens `NowPlayingSheet` with the current song, artist, cover, current source label, progress / seek slider, previous / next, play / pause, playback mode (sequential / shuffle / repeat-one), original / translated lyrics selection and stop control.
- Add the scrollable `LyricsTimeline` UI beside the existing lyric parser in `LyricsTimeline.kt`. It calls `parseTimedLyricLines` and `currentLyricLine`; untimed translations reuse the existing proportional original-LRC time mapping. Tapping a timed row seeks the same `PreviewPlayer`.
- Move sheet visibility into `MusicMetaAppState` so it is owned by the persistent screen shell and survives navigation tab switches.
- Retire only the old in-app fallback floating panel. Its in-app play / pause, next / previous, seek, lyric toggle, locate and close affordances are now covered by MiniPlayer / NowPlayingSheet.

## Preserved boundaries

- No changes to `PreviewPlayer`, Android `MediaPlayer`, preview URL resolution, queue selection, matching, shuffle policy, or the original `cyclePlaybackMode` preference persistence.
- `FloatingMiniPlayerService`, its three cross-app windows, window placement, gestures and five-second hold behavior are not changed.
- `FloatingMiniPlayerBridge` protocol and root callback routing are not changed.
- `MediaPlaybackService`, MediaSession, notification, lock-screen / Bluetooth control synchronization remain under the existing root effects from PR #61.
- No preference keys, download behavior, providers, SAF permissions or dependencies are changed.

## Validation

- Added unit tests for timeline row construction: timestamped translated lyrics, untimed translations borrowing original timestamps, and plain lyrics without fabricated timestamps.
- The exact final PR HEAD must pass unit tests, Debug / Release builds, package metadata / side-by-side checks and artifact upload.
- Real-device acceptance remains necessary for playback / Seek accuracy, lyric synchronization, sheet behavior across all three tabs, lock-screen / Bluetooth controls and the unchanged cross-app floating overlay.

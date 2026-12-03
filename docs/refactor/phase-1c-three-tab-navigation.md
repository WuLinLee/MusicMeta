# Phase 1C Step 2 — Three primary destinations

Base: PR #61 final head b44d8fdbeb70549bc6621b181ebc6d2d908c950b.

- Replace the single visible main screen route with three real child destinations hosted below a persistent state-owning screen shell: Playlist, Local and Settings.
- Keep the screen shell composed while child destinations change. Existing Activity-scoped ViewModels, playlist / liked-list data, filters, paging, list state, selected source results, SAF state and the player session remain single instances.
- Playlist includes public playlists, liked playlists and direct source search. Local uses the existing LocalMusicViewModel and localMusicContent. Settings gathers existing download/source settings, maintenance, cache dialog, guide, download-site WebView and diagnostics.
- Error summary and recent operation trace are in Settings. There is no fourth main tab.
- Tab switching does not clear MusicSearchViewModel results and does not directly request a playlist refresh or local rescan.
- Existing dialog callbacks, cache format, source / download behavior and SharedPreferences keys remain unchanged. Pagination remains on Playlist / Local only, above the NavigationBar.
- CI must pass on this PR's exact final HEAD. Real-device tab switching, filter retention, list-scroll retention and no-refetch/no-rescan behavior remain device acceptance items.

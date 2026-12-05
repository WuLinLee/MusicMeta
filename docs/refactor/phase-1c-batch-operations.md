# Phase 1C Step 4 — Multi-select and batch operations

Base: PR #63 final CI-verified HEAD `e3e7cde91e82ff850144fd853c6e104ee3a6b07f`.

## Multi-select

- Playlist rows, current source-search candidates (inline and direct search), and Local library rows enter selection mode on long press.
- In selection mode, taps / checkboxes toggle selection. Song title, artist, album, cover and source metadata remain visible.
- Ordinary mode preserves the existing play / find source / queue next / download behaviors. Copy actions remain available as explicit copy buttons.
- "Select all visible" adds only rows in the currently visible page / candidate list. It does not fetch additional pages or trigger a local rescan. Existing selections from other pages remain selected until cleared or selection mode exits.
- Switching playlist / liked / direct-search context clears stale playlist / source selection. A fresh local rescan clears stale local URI selections.

## Batch download

- Selected playlist tracks are searched sequentially using the currently selected backend, platform, cookie and fallback keyword.
- A candidate is queued only when the existing `bestFlacTrackMatch` policy returns a reliable unique match. Ambiguous / missing matches are marked skipped; search exceptions are marked failed.
- Explicitly selected source candidates use their current source. Playlist metadata is attached only when that candidate independently passes the existing match function; otherwise the candidate's own metadata is used.
- Each work item is run serially through the existing `DownloadUrlRepository` URL resolution and `DownloadCoordinator.execute` workflow. Existing quality mapping, cookies, referer, naming format, folder rule, lyric / tag preferences, temporary-file validation and SAF / MediaStore publishing remain the same.
- A dedicated StateFlow reports each item as success / skipped / failed / canceled. Cancellation stops the current workflow through the existing ViewModel Job, then marks every unstarted item canceled. Single download and batch jobs are mutually exclusive.

## Batch local tag completion

- Before any write or permission request, the confirmation dialog lists the selected files and target folder and explicitly warns that embedded title / artist / album tags, lyrics and cover may be replaced.
- The existing `MetadataProvider` supplies `TrackAssets`; `AudioTagWriter` edits a private temporary copy only. The original URI is replaced only after the temporary tag write succeeds.
- For SAF items, the app asks for write access to the same selected tree and validates the persisted WRITE grant. A different tree is rejected; existing saved folder preferences are not changed.
- For MediaStore items, Android's per-URI `MediaStore.createWriteRequest` confirmation is used where supported. Unsupported / ungranted URIs are explicitly skipped.
- If replacing the original fails, the writer attempts to restore the backup. If automatic restoration also fails, it preserves a recovery copy under the app's private files directory and includes its path in the item result.
- The task is serial and cancelable between files. The current file's replacement / rollback is non-cancelable once begun, to avoid leaving a half-written original. Every file has a success / skipped / failed / canceled result.

## Preserved invariants

- No changes to provider selection, platform selection, playlist ordering / paging / matching, source matching policy, audio quality selection, download naming, existing single-download flow, or stored user preferences.
- No changes to MediaPlayer / PreviewPlayer, media session, cross-app overlay service or bridge.
- No global SAF grant, permission reset, preference-key migration or cache deletion is introduced.

## Validation

- Unit tests cover serial batch resolution / execution, per-item skipped / failed results and cancellation with unstarted items reported.
- CI must pass on the exact final PR HEAD, including Debug / Release builds and APK package / side-by-side checks.
- Real-device regression remains required for long-press selection, multi-page selection, download cancellation, item summaries, SAF same-tree authorization, MediaStore write confirmation, and recovery behavior.

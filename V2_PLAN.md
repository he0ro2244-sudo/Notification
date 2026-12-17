# NotifTiles 2.0 plan and resume notes

Base: NotifTiles-v1-1-273. Work on branch `v2`; `main` stays 1.x.
To resume: give the assistant the latest project zip and this file, and say "continue V2_PLAN.md".

## Rules
- Push after each step so the "v2 check" build runs; the user tests on the phone once, at the end.
- Keep package name and signing until step 8, so updates keep your settings.
- Old settings are read, never overwritten.

## Steps
- [x] 1. Build and test check on GitHub (workflow added; first run still to be confirmed)
- [~] 2. Layout engine: `v2/Layout.kt`, `v2/LegacyConverter.kt`, tests. Done: model, move, resize, undo, free-layout conversion
- [~] 2b. Done: places, heights, switches, shortcut circles, merged shapes (`v2/Parts.kt`), rows arranger. Not yet compiled by Android. Moved to step 3: real widths, rows loading, shift offsets
- [x] 3. TilesWidget: message start, visible item bounds, saved positions and main item widths now come from the 2.0 engine/store. Rows loading is available through `PrefsBridge.rows()`.
- [x] 4. Single editor first working version: `v2/EditorActivity.kt` now edits the real current layout (2.0 store, legacy free, or rows), with drag, snap, resize, align rows, undo/redo, save, and explicit activation. Full item look/colours and replacing Move/Arrange are still later.
- [ ] 5. Compose screens, guided setup, Simple and Advanced modes
- [ ] 6. All text in strings.xml; Arabic with right-to-left
- [ ] 7. Target API 37; check widget memory, permissions, small and large screens
- [ ] 8. Release: package name, signing key moved to GitHub Secrets, privacy policy, crash reporting, Pro purchase, closed test
- [ ] 9. Calendar tile, priority people, digest, history, automatic layouts
- [ ] 10. Assistant works on Layout actions with preview and Undo

## Next task
The user pushes once later. Next: real item previews/colours in the editor, then replace Move/Arrange with the 2.0 editor.

## Plan from the 2026-12-17 review (do in this order, one zip per step)
Each step ends with a GitHub "v2 check" run. The assistant cannot compile here, so the user pastes any red build log back.

- [ ] A. Green build. User runs "v2 check"; paste the first `e:` errors or FAILED tests. Fix only those, then re-run. (Owner: assistant fixes, user runs.)
- [~] B. One layout system. B1 done (editor tap opens item look dialog). B2 partly done: editor has Space, Pack (gap 8) and Fix all (separate overlaps, then pack rows from one left edge). Fix layout is in (reflowBelow; labels under circles are not measured yet). Still to port: neat all (needs merged shapes in the 2.0 model) and the pack-gap setting. B3 and B4 wait for B2. All untested until the build runs. Make the 2.0 editor replace Move and Arrange; delete the old free/rows/merged/dial layout code; keep all features and all settings. Convert old layouts through LegacyConverter.
- [ ] C. Settings, no features removed. Group by task (Notifications, Look, Home items, Helper and permissions, Advanced). Themes replace per-item colour grids. Merge duplicates (text size, icon toggles). Search box. Simple and Advanced levels.
- [ ] D. Ask for permissions when a feature first needs them (Accessibility helper for recorder and "Where to?").
- [ ] E. Feed page (BlinkFeed-style, RSS, no accounts). Lives in PanelActivity as a swipe page. Fetch in background, cache to disk, XML parser from the platform, unit-tested. Opened from widget header and from a pinned shortcut (works with Nova). User picks the feeds.
- [ ] F. Release basics (user's accounts needed): move the signing key and password into GitHub Secrets (remove the "android" fallback); privacy policy; crash reporting; text into strings.xml; Arabic RTL later.
- [ ] G. Target API 37 (needs the user to test on a newer phone).

Open bugs from HANDOFF.md are from older versions; re-check each before fixing.

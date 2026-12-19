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
- [~] B. One layout system (see the status lines below). B1 done (editor tap opens item look dialog). B2 partly done: editor has Space, Pack (gap 8) and Fix all (separate overlaps, then pack rows from one left edge). Fix layout is in (reflowBelow; labels under circles are not measured yet). Pack and Fix layout use the saved gap now. Still to port: neat all (needs merged shapes in the 2.0 model). B3 and B4 wait for B2. All untested until the build runs. Make the 2.0 editor replace Move and Arrange; delete the old free/rows/merged/dial layout code; keep all features and all settings. Convert old layouts through LegacyConverter.
- [ ] C. Settings, no features removed. Group by task (Notifications, Look, Home items, Helper and permissions, Advanced). Themes replace per-item colour grids. Merge duplicates (text size, icon toggles). Search box. Simple and Advanced levels.
- [ ] D. Ask for permissions when a feature first needs them (Accessibility helper for recorder and "Where to?").
- [ ] E. Feed page (BlinkFeed-style, RSS, no accounts). Lives in PanelActivity as a swipe page. Fetch in background, cache to disk, XML parser from the platform, unit-tested. Opened from widget header and from a pinned shortcut (works with Nova). User picks the feeds.
- [ ] F. Release basics (user's accounts needed): move the signing key and password into GitHub Secrets (remove the "android" fallback); privacy policy; crash reporting; text into strings.xml; Arabic RTL later.
- [ ] G. Target API 37 (needs the user to test on a newer phone).

Open bugs from HANDOFF.md are from older versions; re-check each before fixing.


## Status after the 2026-12-17 continue run (untested until the build runs)
- B1 done: tap an item in the editor to open its look dialog.
- B2 done in the editor: Space, Pack, Fix all, Fix layout, Neat all. Neat all saves the old shape settings and "Before neat" preset, then reflows.
- B3 and B4 NOT done. The old Move and Arrange screens still hold features the editor does not have yet:
  - Move: Messages-start bar (drag), auto-fix switch, centre packed rows, pack-gap slider, save layout, reset, back to rows layout, snap to grid, message tiles link.
  - Arrange: merged shape gap and room sliders, side-by-side switch, box width, button icons and look, background colour, music tile options, search icon options, save search log, reset arrangement.
  Port each into the editor (or a sheet opened from it) before deleting the screens. Until then they stay.
- C, D, E, F, G not started.


## Final status of the continue run (all code untested: the user builds once)
- A B1 look dialog from editor taps: done.
- B2 editor tidy tools (Space, Pack, Fix all, Fix layout, Neat all): done.
- B3 entry points redirected to the editor (EditMenu, PanelEdit, Settings, HelperActions, Prefs): done.
- B4 MoveActivity.kt and ArrangeActivity.kt deleted, manifest entries removed: done. Their controls moved to v2/OptionsSheet.kt (Options button) and the editor's Messages-start line.
- C settings: Simple view and search already existed; grouping headings added (Helper & setup, Look, Home items, Messages, Notes/voice/maps, Backup & help). Done.
- D permissions: setup never asked for Accessibility; it is only requested from the Voice recorder and Where? sections. Nothing to change.
- E news page: NewsFeed.kt (RSS/Atom parser, cache), NewsActivity.kt (launcher icon "Notif Tiles news", Refresh, Sources), settings section. Parser tests in NewsFeedTest.kt. Deviation: its own screen, not a swipe page in PanelActivity; no widget-header or Nova-pinned entry yet.
- F release basics: NOT done. Moving every text to strings.xml touches about 80 files. Removing the signing password fallback would break the CI build, because the workflow does not set NT_KS_PASS. Privacy policy and crash reporting need the owner's accounts.
- G target API 37: NOT done. Needs an Android Gradle Plugin upgrade and API 37 SDK on the CI runner; changing it blind would break the build.


## 3.0 rebuild (3.0.0-alpha1)
New package `v3/`: `Model.kt` (Node, Part, Board), `Engine.kt` (move, resize, spread, setGap, space, pack, alignRows, neat, settle), `Codec.kt` (+ History), `BoardStore.kt`, `Importer.kt` (v2 layout <-> Board), `EditorView.kt`, `EditorV3Activity.kt` (Edit menu > New editor 3.0).
Next steps, in order: (1) run the GitHub build and the phone test; (2) v3 drawing of the widget (RemoteViews with setViewLayoutMargin / width / height, minSdk 31) reading BoardStore directly, so Save no longer goes through the old drawing; (3) move item look dialogs and Options into v3; (4) delete the old free/rows/merged/dial layout code once v3 draws everything.

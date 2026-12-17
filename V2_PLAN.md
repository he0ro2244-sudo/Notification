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

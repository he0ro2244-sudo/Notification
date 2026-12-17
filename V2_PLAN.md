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
- [~] 3. TilesWidget: message start now comes from the engine (same result as before). Left: item positions and sizes drawn from Layout; real widths, rows loading, shift offsets
- [~] 4. Single editor. Done: actions (move with snap, resize, align rows, undo) in `v2/Editing.kt`. First screen: `v2/EditorActivity.kt` (second app icon "Editor 2.0 test"; drag, resize, undo, align, save). Readable English and Arabic names (`v2/Names.kt`). Left: real item look, colours, replacing Move/Arrange
- [ ] 5. Compose screens, guided setup, Simple and Advanced modes
- [ ] 6. All text in strings.xml; Arabic with right-to-left
- [ ] 7. Target API 37; check widget memory, permissions, small and large screens
- [ ] 8. Release: package name, signing key moved to GitHub Secrets, privacy policy, crash reporting, Pro purchase, closed test
- [ ] 9. Calendar tile, priority people, digest, history, automatic layouts
- [ ] 10. Assistant works on Layout actions with preview and Undo

## Next task
The user pushes once later. Next: the rest of step 3, then the editor screen.

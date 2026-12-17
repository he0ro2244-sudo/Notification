# NotifTiles handoff (updated at v1.1.230)

Latest release: **v1.1.183** (versionName 1.1.183, versionCode 302). Zip name: NotifTiles-v1-1-183.zip. (v1.1.183: partColor "quicknames" (falls back to dialnames) in TilesWidget quick names, WIDGET_PARTS row, helper entry; not compiled. v1.1.182: Prefs.whereNoBg -> TilesWidget W_LOC setBackgroundColor 0, Settings toggle, helper entry whereNoBg; not compiled. OPEN: user reports Settings gear colour not changing in the merged icons shape (cause not found by reading). v1.1.181: refresh icon draggable: free key "refresh" -> R.id.wrefreshf (item_free_refresh.xml, GONE until free_pos has it; in-area wrefresh GONE then), REFRESH_IDS in TilesWidget, MoveActivity attaches drag to the in-area wrefresh until moved, tidy/fixOverlaps/reflow skip it; not compiled. v1.1.180: Helper.handle early rule: hide/show the word inbox -> Prefs.setHideWord(title); not compiled. v1.1.179: MoveActivity.fixOverlaps(movedKey): dropped item processed last, step 2 pack skipped for it; not compiled. v1.1.178: MoveActivity.addTouchLayer overlay hit-tests drags[] (smallest item under finger) and locks scroll; not compiled. v1.1.177: MoveActivity LockScrollView, locked on item/bar DOWN, released in dispatchTouchEvent UP/CANCEL; not compiled. v1.1.176 = v1.1.175 code. v1.1.175: TilesWidget.extraShown d* = dial slot filled or dialAdd (no longer Prefs.show(dial)), so Hide dial row hides only loose circles; free DIAL_BOX copy hidden when "d$i" is in mergedItems/mergedExtras. OPEN: Move-screen drag of loose d0..d4. (v1.1.173: TilesWidget.buildNow dialwrap GONE when freeOn (duplicate fast-dial row). (v1.1.172: MoveActivity scroll.isVerticalScrollBarEnabled = false. OPEN: fast-dial circles (d0..d4) not draggable on the Move screen; reflowAll topKeys include d0..d4 so Fix layout skips them; cause not yet found. (v1.1.171: MergedUi.renderPreview lockAll(root) sets a touch listener on every preview view that asks the dialog not to scroll on DOWN. (v1.1.170: MergedUi.livePreview is called from chip, spinner and slider helpers; tidyNow(vertical) buttons; Prefs.tidyPlaces(..., vertical) with gap 6 dp. (v1.1.169: MergedUi.renderPreview hides every view outside the shape (TilesWidget.shapeViewId) so the preview shows only that shape. (v1.1.168: MergedUi.itemEditor now draws TilesWidget.build(...).apply into a preview and drags the real item views (TilesWidget.partId); tidy uses real sizes (Prefs.tidyPlaces with sizes). (v1.1.167: Prefs.estSize/tidyPlaces (tidy and default places; itemPos default uses it), shapeNoBg default true, item_abs1-4 without min size/edge, renderExtraShape abs padding, shape-1 abs padding override after ShapeFit, MergedUi shapeFrame inside box, hits() overlap check, Tidy up button. (v1.1.166: MergedUi.itemEditor: placed list + showGuides/clearGuides, readout, requestDisallowInterceptTouchEvent in touch; Prefs.itemNoBg (lay_inobg_<k>) used in TilesWidget.applyItemLook; size multiplier shapeIconSize added to count, dial, Where to? (setExtraWhere takes sh). (v1.1.165: all shapes same rules: Prefs.merged/setMerged/setMergeExtra/putInShape accept every MERGE_EXTRA key and use dropFromShapes; TilesWidget mergeShapeOn = extraShapeOn(1), mergeKeys/mergedItems from shapeParts(1), mergedExtras 1..4, item_abs1.xml for free placement of shape 1; MergedUi customizeFirst = customizeShape(1), board ① takes any item. (v1.1.164: item editor for shape 1 (MergedUi.itemEditor partsOf, applyItemLook for MC views in TilesWidget buildNow), Prefs.moveInShape for order buttons. (v1.1.163: free placement for shapes 2-4: Prefs.shapeAbs/itemPos, item_abs2-4.xml FrameLayouts, TilesWidget.applyItemLook abs branch, MergedUi.itemEditor drawChips. Shape 1 still flow only. (v1.1.162: per-item shape, drag inside shape, per-item size in MergedUi.itemEditor; Prefs.itemShape/itemOff; TilesWidget.applyItemLook. Shape 1 items not yet. (v1.1.161: live preview box in the position section of Customize (MergedUi.positionFields). v1.1.160: merged shapes ①-④: position sliders on every side, opacity and no background on ①, "Add merged shape" adds ③ and ④ (MergedUi.kt board, Prefs.shapeXxx accessors, TilesWidget renderExtraShape(n)); not compiled. v1.1.159: shape 2 mic/gear drawn like the standalone ones via Look.icon3d and accent/sub colours; not compiled. v1.1.158: icon size includes the part gap. v1.1.157: shape 2 colours + icon options. v1.1.156: shape 2 holds clock/weather/date. Next step: more than two shapes.)
The zip has no top-level folder. Phone: ~/storage/shared/backups, repo in Termux: ~/NotifTiles, GitHub he0ro2244-sudo/Notification (branch main), built by GitHub Actions.
Push: `unzip -o ~/storage/shared/backups/NotifTiles-v1-1-154.zip -d ~/NotifTiles && cd ~/NotifTiles && git add -A && git commit -m "<message>" && git push`

## Goal
A person reads all Settings and pencil options, then tells the offline Settings helper any tweak in normal words, and the helper does it (or asks exactly what it is missing, with buttons). Nothing is sent online.

## How the helper works
Read `tests/helper/HOW_IT_WORKS.md` first. Settings are declared once in `tools/helper/gen_settings.py` (+ `descriptions.tsv`) and written to `HelperSettings.kt` (never edit that file by hand: run `python3 tools/helper/gen_settings.py`).
Checks: `python3 tools/helper/check_settings.py` (must say 0 not covered) and `python3 tools/helper/selftest.py` (Python copy of the matching, 58 of 58 on tests/helper/control.tsv).
No Kotlin compiler in the chat sandbox: the GitHub build is the only compile.

## Done
- v1.1.160: merged shapes ①-④. Shapes 1 and 2 keep their old keys; shapes 3 and 4 use lay_merge3_*/lay_merge4_* and lay_merge3_parts/lay_merge4_parts; lay_extra_shapes = 0..2. Positions are margins in the rows layout (space above pushes down only). Not compiled; the helper does not know shapes 3 and 4 yet.
- v1.1.137: `tools/helper/descriptions.tsv` (everyday descriptions per setting id, merged by the generator); fixed stale line numbers in `handled_elsewhere.tsv`.
- v1.1.138: descriptions for every single setting; everyday wording for show/hide and text-colour families.
- v1.1.139: per-app colour by sentence (`appColour`), animation styles by sentence (animation block), both in HelperActions.kt.
- v1.1.140: task 1 done: `tools/helper/count_options.py` counts every option from the code: 225 setters in the screens, 216 known to the helper, 9 not (of which 5 are internal bookkeeping, not options). `tests/helper/OPTIONS_AUDIT.md` lists them. Closed some NO rows: reset settings screen look, clear missed sentences, hide/show one app's messages, 3 language-model switches, Where to? width in free layout (`settingsExtras` in HelperActions.kt, entries in gen_settings.py).

- v1.1.141: closed the 7 gaps (`gapActions`): weather city, model save place, same size in a row, rename page, model size/remove/download, tiles back to as designed, widget check. Option count now 225 setters, 219 known; the only real option left is the pinned-circle photo (picker, by design).
- v1.1.142: model-only mode no longer blocks the helper when the language model is not downloaded (SettingsActivity.kt runHelper): the keyword rules answer until the model works.
- v1.1.143: the download offer dialog shows once ever (LocalModel.markOffered persists). OPEN: the user's screenshot shows a sentence the helper could not understand (the typed sentence was not visible). Get it via Settings > Ask the helper > Sentences it missed > Copy and fix the wording.
- v1.1.144: separate Settings parts for Model folder (with a typed path box) and Download the model (SettingsActivity.kt, new `LocalModel.installedPath`). WARNING: `tools/helper/handled_elsewhere.tsv` uses line numbers of SettingsActivity.kt; after adding or removing lines there, run `python3 tools/helper/check_settings.py` and shift the numbers it lists.

- v1.1.145: in-app download progress (LocalModel.percent/progressText/isStalled/lastError, a 1 s tick in SettingsActivity), Download/Cancel/Restart/Continue buttons always reachable, folder picker for the model folder (ACTION_OPEN_DOCUMENT_TREE, LocalModel.pathFromTree). Written without a compiler.

- v1.1.146: helper phrase fix (an exact phrase such as "fast dial row" beats the ranking, so a setting that must win needs a longer phrase of its own), `LocalModel.modeText`, and the "Last answer came from" line (`how()` in SettingsActivity). Written without a compiler.

- v1.1.147: all model settings are in the new section "Language model" (SettingsActivity; the tick, banner and `modelStateKey` live there); LocalModel got nameOf, isInstalled, inUseText, chosenNote, checkOnline (a Range 0-0 GET, because HEAD on the signed CDN link may be refused), freshNext (update = fresh download). Written without a compiler.

- v1.1.148: the Models block in the Language model section now lists both models, each with its own status and one button (Download / Use / Check online).

## What the helper still cannot do, by design (the user's finger)
Photo for a pinned circle, notes and recorder app choice, a shortcut on a page, exact Move and free layout dragging. The helper can open the right screen; it cannot choose.

## To do (small tasks, in this order)
1. **Compile check (the user can do this in parallel).** Push the latest zip, read the GitHub build log, fix any Kotlin error. Written without a compiler: `appColour`, the animation block, `settingsExtras`, `gapActions` in HelperActions.kt, `showWidgetCheck` / `askDownloadModel` in SettingsActivity.kt, and the generated HelperSettings.kt entries `freeWhereWidth`, `localModelFirst`, `localAgent`, `localRulesFallback`.
2. **Try each new sentence on the phone** (list in tests/helper/sentences.tsv, last 24 lines) and fix what fails. Known risk: an older handler may answer the sentence first (for example "set the weather city to ..." or "same size for every item in the top row"); if so, move `gapActions` earlier or tighten the older regex.
3. **Pencil Move and Arrange, row by row.** The count is by setter, so check each row of ArrangeActivity.kt and MoveActivity.kt with a real sentence.
4. **Make count_options.py a build gate.** Fail the build when a screen calls a setter that is neither known to the helper nor listed in a new `tools/helper/not_options.tsv` with a reason.
5. **Every-setting self-test.** For each of the 240 settings make sentences from its label and each description, run `selftest.pick`, list any that land on another setting, fix colliding descriptions, add to the workflow.
6. **Build fails on a setting with no description** (check_settings.py or the generator).
7. **Open bugs from the notes.** RELEASE_NOTES 1.1.134 (line ~36): recorder issue marked "Not fixed"; unverified: do fast-dial or shortcut settings open the Move screen.
8. **Phone loop (user).** Use the helper for a few days; Settings > Ask the helper > Sentences it missed > Copy; paste to the agent; add each to control.tsv or sentences.tsv and fix the wording.

## Working rules the user wants
- Do all suggested improvements in one go; do not split the work or ask permission.
- Keep existing logic untouched; keep Arabic/English labels.
- Every release: bump versionName/versionCode in app/build.gradle.kts, line 2 of USER_MANUAL.md, add a RELEASE_NOTES.md entry at the top, run the two checks, deliver NotifTiles-vX.Y.Z.zip with the push command.
- Everything is untested on a phone; say so.
## 2026-12-17 — 2.0.0-alpha2 next leap

Implemented the first usable 2.0 layout path:
- Added `v2/LayoutCodec` and `v2/LayoutStore` for a separate, non-destructive 2.0 layout.
- `PrefsBridge` now loads 2.0 store → legacy free → legacy rows.
- Editor test screen edits rows/free layouts and supports undo/redo, align rows, resize, save, and explicit activation.
- Widget free-layout drawing reads saved positions and main widths through the 2.0 bridge.
- Message-top calculation now uses visible 2.0 items and excludes refresh/updated.
- Version bumped to `2.0.0-alpha2` (`versionCode` 401).

Verification available here: no local Android SDK/Gradle is installed, so compile verification is delegated to the existing GitHub `v2-check.yml` workflow.

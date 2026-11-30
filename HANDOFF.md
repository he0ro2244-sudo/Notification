# NotifTiles handoff (written at v1.1.139)

Latest release: **v1.1.139** (versionName 1.1.139, versionCode 258). Zip name: NotifTiles-v1.1.139.zip.
The zip has no top-level folder. Phone: ~/storage/shared/backups, repo in Termux: ~/NotifTiles, GitHub he0ro2244-sudo/Notification (branch main), built by GitHub Actions.
Push: `unzip -o ~/storage/shared/backups/NotifTiles-v1.1.139.zip -d ~/NotifTiles && cd ~/NotifTiles && git add -A && git commit -m "<message>" && git push`

## Goal
A person reads all Settings and pencil options, then tells the offline Settings helper any tweak in normal words, and the helper does it (or asks exactly what it is missing, with buttons). Nothing is sent online.

## How the helper works
Read `tests/helper/HOW_IT_WORKS.md` first. Settings are declared once in `tools/helper/gen_settings.py` (+ `descriptions.tsv`) and written to `HelperSettings.kt` (never edit that file by hand: run `python3 tools/helper/gen_settings.py`).
Checks: `python3 tools/helper/check_settings.py` (must say 0 not covered) and `python3 tools/helper/selftest.py` (Python copy of the matching, 58 of 58 on tests/helper/control.tsv).
No Kotlin compiler in the chat sandbox: the GitHub build is the only compile.

## Done
- v1.1.137: `tools/helper/descriptions.tsv` (everyday descriptions per setting id, merged by the generator); fixed stale line numbers in `handled_elsewhere.tsv` (the check had been failing with 16 uncovered).
- v1.1.138: descriptions for every single setting (about 130 lines); everyday wording for show/hide and text-colour families; control.tsv now 58 sentences.
- v1.1.139: per-app colour by sentence without the word "tiles", asks colour with buttons (`appColour` in HelperActions.kt); animation styles: part without style asks the part's styles, style without part asks which part, "all animations fade", "what animations can the mic have" (animation block in HelperActions.kt).

## To do (small tasks, in this order)
1. **Compile check.** Push v1.1.139, read the GitHub build log, fix any Kotlin error in HelperActions.kt (the two blocks above were written without a compiler). Done when the build is green.
2. **Every-setting self-test.** Script: for each of the 236 settings make sentences from its label and each description, run `selftest.pick`, list settings whose sentence lands on a different one. Fix colliding descriptions. Add the script to tools/helper and the workflow.
3. **Build fails on a setting with no description.** Make check_settings.py (or the generator) fail when a non-family setting id is missing from descriptions.tsv.
4. **Pencil menu audit.** Read EditMenuActivity.kt, ArrangeActivity.kt, MoveActivity.kt and the helper's pencil handling (`pencil` in HelperActions.kt). List every pencil option, check each has a sentence, add a coverage check like the Settings one.
5. **Open bugs from the notes.** RELEASE_NOTES 1.1.134 (line ~36): recorder issue marked "Not fixed"; unverified: do fast-dial or shortcut settings open the Move screen.
6. **Helper gaps.** By sentence: exact Move placement, add a shortcut to a page, choose the photo for one pinned-pic circle, weather city, notes app and recorder app choice.
7. **Phone loop (user).** Use the helper for a few days; Settings > Ask the helper > Sentences it missed > Copy; paste to the agent; add each to control.tsv or sentences.tsv and fix the wording.

## Working rules the user wants
- Do all suggested improvements in one go; do not split the work or ask permission.
- Keep existing logic untouched; keep Arabic/English labels.
- Every release: bump versionName/versionCode in app/build.gradle.kts, line 2 of USER_MANUAL.md, add a RELEASE_NOTES.md entry at the top, run the two checks, deliver NotifTiles-vX.Y.Z.zip with the push command.
- Everything is untested on a phone; say so.

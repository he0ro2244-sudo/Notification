# How the Settings helper understands you

The helper runs offline on the phone. It never sends your sentences anywhere.
Each sentence goes through these steps, in this order. The first step that understands it wins.

1. **Help.** "help", "what can you do" opens the full list of examples.
2. **Pencil menu actions.** Save, load, delete and list layouts. "reset everything" asks first; "confirm reset" within two minutes does it.
3. **Special settings.** Things that are not a plain number or switch:
   - Quiet hours with times ("quiet hours from 11pm to 7am").
   - Pin and mute an app by name ("pin WhatsApp", "mute Gmail").
   - Buttons under messages: hide, show, move ("move mute to the top").
   - My pages: add, delete, add an app to a page.
   - Background pictures: remove, or open the picker. Unclear targets ask with buttons.
   - Animation style per part ("close animation fade", "turn off the mic animation").
4. **Settings by name.** A table of 194 settings (`tools/helper/gen_settings.py` writes `HelperSettings.kt`).
   Each entry has the words people say. The helper matches those words, then reads the number,
   on/off, colour or choice. Words like "bigger", "more", "increase" mean up; "smaller", "less", "cut" mean down.
5. **Words and sentence changes.** Before the steps above, the sentence is cleaned up:
   - Spelling: one or two letters off still match; swapped neighbours count as one mistake.
   - Synonyms: make, change, set, use are the same; font = text; bg = background; pic = picture.
   - Feelings: "the text is too small" becomes bigger text.
   - Several changes in one sentence ("make the text bigger and turn animations off") are split and run one by one.
6. **Offline model.** If nothing above understood the sentence, a small trained model (`res/raw/router.json`,
   made by `tools/router/train.py`) guesses the meaning. It only acts when it is confident.
7. **Taught words.** "learn make it pop means make the widget more solid" saves a phrase. Typing it later runs that meaning.
8. **Not understood.** The helper keeps the sentence (phone only, see "Sentences it missed" under help),
   suggests the closest names on screen, and tells you how to teach it.

## Ambiguous requests

When a sentence could mean more than one thing and the choice cannot be undone, the helper shows
buttons instead of guessing. Example: "remove the pic background shape" asks which picture to remove.

## Known limits

- A picture inside a numbered pinned circle is covered ("change the picture in shortcut 2"), but the helper still
  cannot choose which photo you mean; it opens that slot's own gallery.
- Animation styles only work when the sentence names both the part and a style the part has.
- Choosing a photo opens the picker; the helper cannot pick the photo itself.
- A shortcut added to a page must be an installed launcher app on a page that already exists. A saved circle shortcut
  keeps its own `quick_i` type, so "put shortcut 1 on page Work" opens the page's picker instead of changing the circle.
- The helper cannot be tested on a phone from here. Use `tests/helper/sentences.tsv` for computer checks and
  `tests/helper/DEVICE_CHECK.md` for the short real-device list.

## The complete map and the offline ranking model (v1.1.89)

1. `tools/helper/scan_settings.py` reads `SettingsActivity.kt` and lists every control on the Settings screen
   (its label, section, getter, setter, range or options). `gen_settings.py` turns each one that no hand entry
   already covers into a helper setting, so a new row on the screen shows up in the helper after one run.
2. `tools/helper/check_settings.py` fails when a screen control is neither in the helper nor in
   `handled_elsewhere.tsv`, or when the generated code calls a function that does not exist in the app.
3. In the app, `HelperControl` first looks for a setting whose name appears in the sentence. If none does, the
   ranking model scores every setting by how many of its (rare) name words and option words are in the sentence,
   forgives small spelling slips, and either acts, asks "Which one do you mean?" with buttons, or stays silent.
4. `tools/helper/selftest.py` is a Python copy of that matching, run over `tests/helper/control.tsv`.
   It was tuned on the same small list, so its score is a guide, not a promise.

## Typos and memory (v1.1.90)
- A typed word matches a setting word when it is one slip away (wrong, missing, extra or swapped letter), two slips for long words,
  or shares its first 7 letters for words of 9+ letters ("transparancy"). Four-letter words must start with the same letter.
  A word that is itself a real setting word ("side") is never turned into another ("size").
- The helper remembers the setting you changed last (kept on the phone). A sentence with only a value and no setting
  ("bigger", "a bit more", "red", "50", "off") applies to that one.

## Wider wording and follow-up questions (v1.1.92)
- Many more everyday words are turned into the screen's own words before matching (spacing/margin -> gap, scale -> size, card -> tile,
  notification -> message, dark -> night, ...), and filler verbs (adjust, modify, put, give ...) are ignored.
- More slips are forgiven: shortened words ("notif"), doubled or missing letters ("sizee").
- When nothing understood a sentence, the helper asks: first "Did you mean one of these?" (closest settings), and if nothing is close,
  "What kind of change is it?" (sizes, colours, on/off, choices, words) and then the settings of that kind.
  Every button names its setting exactly, and when the value is missing it asks "on or off?", "bigger or smaller?" or "which colour?".

## Size words for every item (v1.1.99)
`ItemCommand.kt` is the one place that reads *bigger / smaller / wider / taller / a number / horizontally* for an item.
It has no Android code, so `app/src/test/.../ItemCommandTest.kt` runs it on a computer (`gradle testDebugUnitTest`).
That test also holds a copy of the old logic and fails if a sentence that used to work now gives a different result,
except for the intended differences (a number with a direction word is a step; "horizontally" is width).
To teach the helper a new size word, add it to the sets at the top of `ItemCommand.kt` and a line to the test.

## The offline language model (v1.1.101)
When every step above fails, the helper can ask a small language model (`LocalModel.kt`, `ModelPrompt.kt`) to rewrite the sentence in the helper's own words.
- The model file is downloaded once (about 550 MB, Qwen2.5 0.5B, 8-bit) into the app's private storage. It is not in git. Nothing you type is sent anywhere.
- The prompt is small (the model remembers 1280 tokens): a few examples plus the 8 settings whose names look most like the sentence (`HelperControl.candidateLabels`).
- The answer must be one short line. NONE, refusals, long answers and anything with confirm / reset / delete / erase / forget / wipe / restore / import / export are dropped.
- The rewritten sentence goes through all the steps again, once (it is never sent back to the model), so the rules still decide what changes.
- If the model has nothing, or is not installed, the old "Did you mean ...?" questions appear as before.
- To teach it a new kind of sentence, add an example pair to `EXAMPLES` in `ModelPrompt.kt` (keep the list short: every example costs memory).
- To switch to another model or runtime, change `LocalModel.kt` only.

## Typed actions, page shortcuts and Pencil wording (v1.1.130)

- `ModelAgent.kt` emits short typed actions (`SET`, `MERGE`, `SHORTCUT`, `ANIM`, `PICK_PHOTO`, `PAGE_SHORTCUT`,
  `OPEN_PAGE`, ...). `ModelExec.kt` checks the shape first (the same check `ModelAgent.parse` uses with no phone
  state), then checks real settings, parts, pages and installed apps again before planning a write. Prompts stay short
  for the 1280-token model; no sentence is sent off the phone.
- `PAGE_SHORTCUT Work|WhatsApp` appends one installed launcher package to an existing page's `shortcuts` in `pg_custom`.
  The JSON keeps the same `n` / `a` / `s` shape, and the write is one undo step. `OPEN_PAGE Work` opens the existing
  picker and writes nothing, so a circle shortcut never changes its saved type.
- `SHORTCUT 2 pic` opens only shortcut 2's gallery; `PICK_PHOTO pin|widget|dial|panel` opens those separate pickers.
  The `quick_on` and `pg_custom` writes are now honoured by `ModelExec.write` and recorded by `ChangeTracker`.
- Three Pencil buttons now have voice wording: "align items in each row" (tidy mode 0), "use the Auto theme now"
  (the built-in theme, not the day/night switch) and "back to the old rows layout" (the existing confirm step for
  resetting free layout). No preference key, saved-layout format or confirmation was removed.
- Reset, delete, erase, forget, wipe, logout, import, export, restore and confirm are still blocked from every
  model-driven answer. The typed seam only claims sentences it can validate; everything else falls through to the
  old rules exactly as before.

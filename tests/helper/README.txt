Helper test list
================

sentences.tsv is a two-column TAB-separated file:
  sentence<TAB>expected result
Lines starting with # are comments. Parentheses in the second column are notes about
the expectation, not a third column. The same sentence may appear twice: once as the
device wording and once as the exact offline plan.

How it is used
- HelperSentenceTest reads ../tests/helper/sentences.tsv (or tests/helper/sentences.tsv
  when Gradle starts in the app folder). It runs the pure ModelExec.decide seam: no
  network, no emulator, no model files.
- Rows whose expectation starts with "PLAN: " must produce exactly that plan signature,
  for example "MERGE mic,pencil,notes,pic horizontal" or "LAYOUT ROW mic head".
- Rows whose expectation starts with "PLAN_PREFIX: " must produce a plan whose signature
  starts with that text. It is used for the circle colour, where the saved value is a
  colour number and only the key matters.
- Rows whose expectation starts with "REJECT" must not be claimed by the pure seam at
  all; the old keyword rules and their questions still handle them on a phone.
- Every other row is the original device checklist: run it through the Settings helper
  box and compare the message with the expected effect. "Changed" lines describe the
  effect; the exact wording may differ slightly.

What the offline rows cover
- Phase 4 typed actions from ModelAgent + ModelExec: MERGE / UNMERGE, MOVE, LAYOUT row,
  visibility, free layout, merged gap, direction and row, SHORTCUT pic / emoji / name,
  SIZE, ADD_NOTE and THEME. Wrong parts, slots, choices and destructive words are rejected.
- The known bug: "make mic and pencil and notes and pic one merged widget horizontally"
  must merge the four parts side by side and must never ask "Which background picture
  should I change?". "change the pic background" is a REJECT row and keeps its question.
- The decision matrix: Light / Midnight, circle colour set and unset, all eight shapes,
  font scale 70 to 160, free layout on and off, and Arabic RTL shortcut sentences.
- Missed sentences: anything the helper cannot answer is appended to the phone's missed
  list. HelperLog.lines / format are pure, so a JUnit test checks that a missed sentence
  from this very file is logged and can be added as a new row here.

Rules for adding a row
- Keep exactly one TAB between the sentence and the expectation.
- Add a PLAN / PLAN_PREFIX / REJECT expectation when the pure seam should decide it;
  otherwise write the device effect in plain words.
- Typos, short forms and "make" / "change" / "set" variants count as the same request.
- Nothing is deleted by these sentences, and no saved preference format changes.

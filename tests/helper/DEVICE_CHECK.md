# Phone check (run on a real device)

The computer tests in this folder run without Android, a model file or a network. They check that a sentence
becomes a real, validated action, but they cannot see the widget draw or the gallery open. Run this short list on a
phone before calling a helper release done. Nothing here changes settings permanently; press **Undo** after each row.

## Before you start

1. Install this build over the last one (the same debug key is used, so no uninstall is needed).
2. Settings > Ask the helper: install the small offline model if it is not already there. A first-run card in that
   section stays visible until the model is ready and the three model switches are on.
3. Leave **Model chooses the setting itself**, **Model reads every sentence first** and **Keyword rules as a fallback**
   on. With all three on, the model decides first and the old rules still cover anything it cannot answer.
4. Put the widget on the home screen and open Settings > **Widget check**. It should say OK and list the merged parts.

## Helper sentences

Type each sentence in Settings > Ask the helper > *Make this change*, then check the app and the widget.

| Sentence | What you should see |
| --- | --- |
| `make the widget background red` | Widget background changes; Undo takes it back. |
| `merge mic and pencil and notes and pic horizontally` | One side-by-side shape with those four icons; taps still work. `unmerge` separates them. |
| `move the clock to 40,72` | Clock moves in free layout; Undo restores its place. |
| `turn free layout on` | Free layout opens; the setting switch matches. |
| `make shortcut 2 the pic` | The shortcut editor opens for slot 2 with picture mode selected. |
| `use 🌙 for shortcut 2` | Slot 2 shows the moon emoji; its old name/picture setting is unchanged. |
| `make the mic 130 percent` | Mic grows to 130%; Undo restores it. |
| `note: buy milk` | Note is added and the sentence box clears; Undo removes it. |
| `use the Light theme by day` | Day theme changes to Light and automatic themes are on. |
| `make the mic pulse` | Mic animation style becomes *pulse*; a bad style such as `spin` is refused. |
| `turn off the gear animation` | Gear animation is off; Undo restores the old style. |
| `change the Where to? picture` | The picture picker opens; choosing a photo changes only the Where to? icon. |
| `change the dial background picture` | The dial picture picker opens; the widget and panel pictures stay as they were. |
| `change the picture in shortcut 2` | Shortcut 2's own gallery opens straight away, not a background picker. After choosing a photo, slot 2 stays a `pic` shortcut; Undo takes the whole change back. |
| `add shortcut WhatsApp to page Work` | With a page named Work and WhatsApp installed, Work's shortcut tiles gain WhatsApp; other pages are untouched. Undo removes just that addition. |
| `put shortcut 1 on page Work` | My pages opens Work's shortcut picker; shortcut circle 1 keeps whatever it was before. |
| `align items in each row` | In free layout, Move opens and aligns items within rows only; "tidy the spaces between rows" still uses Fix layout. |
| `use the Auto theme now` | The built-in Auto theme is applied and can be undone. "turn auto theme on" still changes the day/night switch, not the theme. |
| `back to the old rows layout` | Asks to confirm reset free layout; nothing changes yet. `confirm reset free layout` then switches it off and Undo restores the places. |
| `please reset the widget` | Refused. No destructive word is ever acted on by the model path. |

## Report path

1. Type any sentence above, then press **Report this**. The dialog shows the sentence, the helper's decision, the keys
   that changed, the widget render checks and the app version.
2. Press **Share report**. The phone's share sheet opens with the same text. Cancel it; nothing in the app changes.

## Model-off fallback

1. Turn off **Model chooses the setting itself** and type `make the text bigger`. The old keyword rules still work.
2. Turn **Keyword rules as a fallback** off too and type a nonsense sentence. It should answer "I did not understand"
   and add the sentence to Settings > Help > *Sentences it missed*. No setting changes.

## Widget render checks

Settings > Widget check also includes the render checks recorded by `TilesWidget.renderChecks`: merged parts saved and
drawn, readable text and count badge, icons/text not below 12dp/12sp, negative gaps clamped and empty extra rows hidden.
If it reports an error, include the whole **Report this** text when sending feedback.

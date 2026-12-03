# Options audit (first pass, updated at v1.1.141)

How to read: YES = the helper can set it by sentence, found by code (not by trying it). PARTIAL / UNVERIFIED = I read the code only in part. Nothing here was tried on a phone.
Status of the audit: Settings value controls are checked against the real code by tools/helper/check_settings.py. The Settings buttons and the pencil menu are NOT fully checked yet: that is task 1 in HANDOFF.md.

## A. Settings screen: value controls (switches, sliders, colours, choices, text) read from SettingsActivity.kt
Totals: 128 YES (a helper setting), 23 YES handled elsewhere (a family or special handler), 0 NO.

| line | option | kind | helper |
|---|---|---|---|
| 439 | Open one section at a time | toggleRaw | YES: helper setting |
| 537 | Accent colour (buttons, badge) | swatchRow | YES: helper setting |
| 540 | Icons & Clear all colour (mic, settings, refresh) | swatchRow | YES: helper setting |
| 550 | Switch theme automatically | toggleRaw | YES: helper setting |
| 556 | Day theme | choiceRow | YES: helper setting |
| 560 | Night theme | choiceRow | YES: helper setting |
| 563 | Day starts | timeRow | YES: helper setting |
| 566 | Night starts | timeRow | YES: helper setting |
| 576 | Mode | choiceRow | YES: helper setting |
| 582 | Background | colorRow | YES: helper setting |
| 583 | Text | colorRow | YES: helper setting |
| 584 | Buttons, switches and sliders | colorRow | YES: helper setting |
| 585 | Section bars and search box | colorRow | YES: helper setting |
| 587 | Text size | choiceRow | YES: helper setting |
| 592 | Font | choiceRow | YES: helper setting |
| 594 | Corners of section bars | choiceRow | YES: helper setting |
| 596 | Hide the live preview while I scroll down the settings | toggleRaw | YES (handled elsewhere): covered by previewMini (a plain saved setting) |
| 604 | Control panel background | swatchRow | YES: helper setting |
| 609 | Shadow behind the panel | swatchRow | YES: helper setting |
| 610 | Strength | seek | YES: helper setting |
| 615 | Home-screen widget background | swatchRow | YES: helper setting |
| 617 | Opacity | seek | YES: helper setting |
| 625 | Fast-dial strip colour (behind the circles) | swatchRow | YES: helper setting |
| 626 | Strip opacity | seekRange | YES: helper setting |
| 635 | Font | choiceRow | YES: helper setting |
| 639 | Weight | choiceRow | YES: helper setting |
| 642 | Italic | toggleRaw | YES: helper setting |
| 644 | Letter case (widget text) | choiceRow | YES: helper setting |
| 647 | Text size | seekRange | YES: helper setting |
| 661 | (built in a loop) | seekRange | YES (handled elsewhere): partSize family (EXTRA, from the key list) |
| 668 | (built in a loop) | seekRange | YES (handled elsewhere): grpSize family (EXTRA) |
| 675 | Text colour (widget) | swatchRow | YES: helper setting |
| 679 | (built in a loop) | colorRow | YES (handled elsewhere): partColor family (EXTRA) |
| 682 | (built in a loop) | colorRow | YES (handled elsewhere): grpColor family (EXTRA) |
| 690 | Show the "Nothing new" message in the widget | toggleRaw | YES: helper setting |
| 691 | Empty message text | textPref | YES: helper setting |
| 692 | Update word (before the time) | textPref | YES: helper setting |
| 693 | Size of the Updated line | seekRange | YES: helper setting |
| 699 | Message time stamp | choiceRow | YES: helper setting |
| 708 | (built in a loop) | colorRow | YES (handled elsewhere): combined button colours: partColor family |
| 720 | Sizes & shape | choiceRow | YES: helper setting |
| 723 | Clock / weather / date circles | seekRange | YES: helper setting |
| 724 | Widget settings icon | seekRange | YES: helper setting |
| 725 | Refresh icon (centre of the widget) | toggleRaw | YES: helper setting |
| 726 | Refresh icon at the top, right under the buttons (off: middle of the w | toggleRaw | YES: helper setting |
| 727 | Widget refresh icon | seekRange | YES: helper setting |
| 728 | Widget mic icon | seekRange | YES: helper setting |
| 729 | 3D icons (widget mic, settings, refresh) | toggleRaw | YES: helper setting |
| 730 | Fast-dial circles | seekRange | YES: helper setting |
| 731 | Names under fast-dial circles | toggleRaw | YES: helper setting |
| 734 | Circle colour (clock, weather, date, Where to?) | swatchRow | YES: helper setting |
| 736 | Fast-dial circle colour | swatchRow | YES: helper setting |
| 743 | (built in a loop) | toggleRaw | YES (handled elsewhere): border toggles: borderWidth per kind (0 = off) |
| 750 | Thickness | seekRange | YES (handled elsewhere): borderWidth per kind (EXTRA) |
| 752 | Colour (first one = automatic) | swatchRow | YES (handled elsewhere): borderColor per kind (EXTRA) |
| 760 | Corner roundness (0 = square, 16 = as designed) | seekRange | YES (handled elsewhere): tileRadius (SPEC) |
| 761 | Fill solidity (100 = as designed) | seekRange | YES: helper setting |
| 763 | Tile colour (first one = each app's own colour) | swatchRow | YES: helper setting |
| 781 | Space between the widget rows | seekRange | YES: helper setting |
| 799 | Maps search box | toggle | YES: helper setting |
| 800 | Maps search box at the start (left) | toggleRaw | YES: helper setting |
| 801 | Fast-dial circles | toggle | YES: helper setting |
| 807 | Clock | choiceRow | YES: helper setting |
| 811 | Date | choiceRow | YES: helper setting |
| 818 | (built in a loop) | cityRow | YES (handled elsewhere): weather city needs a place search: opens the row |
| 819 | Date | choiceRow | YES: helper setting |
| 823 | Weather mode | choiceRow | YES: helper setting |
| 846 | Weather mode | choiceRow | YES: helper setting |
| 871 | Temperature adjust | seekRange | YES: helper setting |
| 873 | Show "Updated" time in the widget | toggleRaw | YES: helper setting |
| 874 | Updated line: show the time (Updated 12:50 AM) | toggleRaw | YES: helper setting |
| 875 | Updated line: show the source (Open-Meteo / Phone weather app) | toggleRaw | YES: helper setting |
| 876 | Updated line: show the "to match phone" note | toggleRaw | YES: helper setting |
| 883 | Clock circle | toggle | YES: helper setting |
| 884 | Weather circle | toggle | YES: helper setting |
| 885 | Date circle | toggle | YES: helper setting |
| 886 | Maps "Where to?" box | toggle | YES: helper setting |
| 887 | Fast-dial strip | toggle | YES: helper setting |
| 888 | Names under fast-dial circles | toggleRaw | YES: helper setting |
| 889 | Refresh icon (centre of the widget) | toggleRaw | YES: helper setting |
| 890 | "Updated" time under the refresh icon | toggleRaw | YES: helper setting |
| 891 | Updated line: show the time (Updated 12:50 AM) | toggleRaw | YES: helper setting |
| 892 | Updated line: show the source (Open-Meteo / Phone weather app) | toggleRaw | YES: helper setting |
| 893 | Updated line: show the "to match phone" note | toggleRaw | YES: helper setting |
| 894 | "Nothing new" message | toggleRaw | YES: helper setting |
| 897 | (built in a loop) | toggleRaw | YES (handled elsewhere): showItem family (EXTRA) |
| 899 | Widget: hide the word Inbox (the title stays tappable) | toggleRaw | YES: helper setting |
| 900 | Widget: hide the words Clear all / Read all (the button stays) | toggleRaw | YES: helper setting |
| 905 | (built in a loop) | toggleRaw | YES (handled elsewhere): hideEmpty family (EXTRA) |
| 917 | Animation (master switch) | toggleRaw | YES: helper setting |
| 918 | Panel animations | toggleRaw | YES: helper setting |
| 919 | Widget: icons move when something happens | toggleRaw | YES: helper setting |
| 921 | Speed | choiceRow | YES: helper setting |
| 924 | Speed | choiceRow | YES (handled elsewhere): animation per part: HelperActions.extras |
| 931 | Ask before calling (Call / Change / Remove) | toggleRaw | YES: helper setting |
| 932 | Show the + (Add) circles for empty fast-dial places | toggleRaw | YES: helper setting |
| 964 | Circle ${i + 1}: background colour | swatchRow | YES (handled elsewhere): dialCircle per slot (EXTRA) |
| 966 | Circle ${i + 1}: text colour (letter and name) | swatchRow | YES (handled elsewhere): dialText per slot (EXTRA) |
| 973 | Show the shortcuts row | toggleRaw | YES: helper setting |
| 974 | Show the + (Add) circle in the shortcuts row | toggleRaw | YES: helper setting |
| 975 | Pinned pictures sit inside the circle like other icons (off = picture  | toggleRaw | YES: helper setting |
| 976 | Free layout: after I choose a shortcut, hide the + circle (so no new i | toggleRaw | YES: helper setting |
| 1038 | Scrolling | choiceRow | YES: helper setting |
| 1045 | Tiles per page | seekRange | YES: helper setting |
| 1049 | Endless: pages wrap around, and the widget list repeats | toggleRaw | YES: helper setting |
| 1050 | Swipe-through: swiping down over the tiles reaches your launcher | toggleRaw | YES: helper setting |
| 1055 | Tap anywhere on a tile to open it (a swipe that starts on a tile then  | toggleRaw | YES: helper setting |
| 1058 | Tap the name line too (sender / chat name under the app name opens it; | toggleRaw | YES: helper setting |
| 1063 | Back button in an opened message goes to the tiles first (off: Back cl | toggleRaw | YES: helper setting |
| 1069 | Group messages | choiceRow | YES: helper setting |
| 1075 | Order of the tiles | choiceRow | YES: helper setting |
| 1105 | Pin to top | toggleRaw | YES (handled elsewhere): pin: HelperActions.extras (by label, so a moved line does not break the check) |
| 1106 | Mute | toggleRaw | YES (handled elsewhere): mute: HelperActions.extras |
| 1107 | Order of the tiles | swatchRow | YES (handled elsewhere): per-app colour: HelperActions.appColour (make WhatsApp tiles red) |
| 1129 | Sort by how often I use them (most used first) | toggleRaw | YES: helper setting |
| 1180 | Count drops after I open the app, mark read or tap the photo | toggleRaw | YES: helper setting |
| 1181 | Mark as read also hides the same notification when the app posts it ag | toggleRaw | YES: helper setting |
| 1182 | Count drops just from opening and closing the message card | toggleRaw | YES: helper setting |
| 1183 | Count drops after I reply here | toggleRaw | YES: helper setting |
| 1184 | Also remove it from the phone's notification panel | toggleRaw | YES: helper setting |
| 1186 | The Clear all button (widget and panel) does | choiceRow | YES: helper setting |
| 1189 | Close the bottom popup after Clear all / Read all | toggleRaw | YES: helper setting |
| 1198 | Words to hide | textPref | YES: helper setting |
| 1201 | VIP names | textPref | YES: helper setting |
| 1203 | Hide messages older than | choiceRow | YES: helper setting |
| 1208 | Most tiles on the widget | choiceRow | YES: helper setting |
| 1213 | Reply templates | multiLinePref | YES: helper setting |
| 1236 | Snooze | choiceRow | YES (handled elsewhere): snooze: an action, not a stored value |
| 1245 | Keep the widget quiet during these hours | toggleRaw | YES: helper setting |
| 1249 | From | timeRow | YES: helper setting |
| 1250 | Until | timeRow | YES: helper setting |
| 1260 | + Note opens the notes app straight away (no box here) | toggleRaw | YES: helper setting |
| 1271 | Notes | choiceRow | YES (handled elsewhere): notes app choice: options are the apps installed on the phone |
| 1289 | Voice recorder | choiceRow | YES (handled elsewhere): recorder app choice: options are the apps installed on the phone |
| 1296 | Voice recorder | choiceRow | YES: helper setting |
| 1297 | Helper OFF: record inside this app (saved in Recordings/NotifTiles) | toggleRaw | YES: helper setting |
| 1325 | Red button position: across | seekRange | YES: helper setting |
| 1326 | Red button position: down | seekRange | YES: helper setting |
| 1360 | Travel mode | modeRow | YES: helper setting |
| 1361 | Drive: start navigation straight away | toggleRaw | YES: helper setting |
| 1362 | Turn on Location when I open it | toggleRaw | YES: helper setting |
| 1363 | Where to? goes straight to the Google Maps search screen | toggleRaw | YES: helper setting |
| 1365 | Closing the Maps pop-up also exits navigation | toggleRaw | YES: helper setting |
| 1367 | Switch Location off again when navigation ends | toggleRaw | YES: helper setting |
| 1369 | ...even if Location was already on before | toggleRaw | YES: helper setting |
| 1402 | Voice (mic) button | toggleRaw | YES: helper setting |
| 1403 | Place suggestions while typing | toggleRaw | YES: helper setting |
| 1404 | Remember recent places | toggleRaw | YES: helper setting |
| 1405 | Home address | placeField | YES: helper setting |
| 1406 | Work address | placeField | YES: helper setting |
| 2402 | Picture strength | seekRange | YES (handled elsewhere): imgAlpha per kind (EXTRA) |

## B. Every screen, counted from the code (tools/helper/count_options.py, v1.1.141)
Method: every setter a screen calls is one option. It is KNOWN when the helper's code calls the same setter. Coarse on purpose: one setter can serve many rows, so use it as a floor. Nothing here was tried on a phone, and the new Kotlin was not compiled.

```
SettingsActivity   163 options, helper code calls 162, not found   1
      NOT IN HELPER: Prefs.setPinPic
EditMenuActivity     1 options, helper code calls   1, not found   0
ArrangeActivity     29 options, helper code calls  29, not found   0
MoveActivity        10 options, helper code calls   7, not found   3
      NOT IN HELPER: Prefs.setFreeGridTop
      NOT IN HELPER: Prefs.setFreeRefW
      NOT IN HELPER: Prefs.setTidyPending
EmojiPicker          3 options, helper code calls   3, not found   0
AnimPicker           1 options, helper code calls   1, not found   0
ColorPicker          0 options, helper code calls   0, not found   0
PicShortcut          2 options, helper code calls   2, not found   0
PinnedPic            0 options, helper code calls   0, not found   0
QuickActivity        4 options, helper code calls   4, not found   0
DialActivity         2 options, helper code calls   2, not found   0
DestinationActivity   1 options, helper code calls   1, not found   0
PanelActivity        5 options, helper code calls   3, not found   2
      NOT IN HELPER: PanelFx.clearAll
      NOT IN HELPER: RemoteInput.setResultsSource
MainActivity         2 options, helper code calls   2, not found   0
Arrange              2 options, helper code calls   2, not found   0
TOTAL 225 options (setters), known 219, not found in helper code 6
```

Result: 225 setters, 219 known. The 6 not known:
- `Prefs.setPinPic`: choosing the photo for a pinned circle. A photo picker, so by design the user's finger (the helper opens the picker).
- `setFreeGridTop`, `setFreeRefW`, `setTidyPending`, `PanelFx.clearAll`, `RemoteInput.setResultsSource`: internal bookkeeping or message actions, not options.

Added in v1.1.141 (all by sentence, in `gapActions` in HelperActions.kt): weather city by name, where the language model is saved, same size for every item in a row, rename a page, language model size / remove (asks first) / download (asks first), message tiles back to as designed, show the Widget check.
Added in v1.1.140: reset the settings screen look, clear the missed sentences, hide or show one app's messages, three language-model switches, Where to? width in free layout.

By design the user's finger: photo for a pinned circle, notes and recorder app choice, a shortcut on a page, exact Move and free layout dragging.
Where to? icon: checked in `Understand.pinIcon`. Works by sentence for an emoji, a named icon, the red pin and back to the Maps icon. Choosing a picture opens the gallery (a photo, by design). No code fault found; not tried on a phone.

## C. Pencil menu (EditMenuActivity.kt, 7 options)
Fix layout YES, Saved layouts YES, Themes YES, Reset YES; Arrange & resize YES (its 29 setters are all known except bookkeeping); Move: row or order by sentence, exact places by finger; Emoji icons: by sentence for icons, the picker for choosing by hand.

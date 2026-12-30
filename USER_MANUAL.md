# Notif Tiles - User Manual
Version 3.0.0-alpha248

Notif Tiles is a home-screen widget that shows your notifications as tiles, together with a clock, weather, date, fast-dial contacts, app shortcuts, quick notes, a voice recorder and a "Where to?" button for Google Maps. Everything can be moved, resized and coloured.

## 1. First-time setup
1. Install the APK (GitHub > Releases > latest build). Every build is signed with the same key, so a new build installs over the old one and keeps your settings.
2. Open **Notif Tiles setup** and turn on **Notification access**. The status line shows "on" or "OFF".
3. Choose which apps appear as tiles.
4. Add the widget: long-press the home screen > Widgets > Notif Tiles, then drop it where you want it.
5. When asked, allow the app to run without battery limits. Some phones stop background apps, which freezes the widget.
6. Optional: turn on the Accessibility helper (see section 9) for the voice recorder and for Where to? / Exit navigation.

## 2. What the widget shows
- **Clock, weather, date**: tap the clock or date to open the clock or calendar. Weather comes from Open-Meteo (other sources can be chosen).
- **Merged shape**: clock, weather and date can be shown together in one shape. Tap the clock part to open the clock, the weather part to open the weather app, the date part to open the calendar.
- **Where to?**: opens Google Maps search. While Google Maps is navigating it turns into a red "Exit navigation" button.
- **Fast-dial circles**: up to 5 contacts. Tap to call.
- **Shortcuts row**: up to 5 circles that open an app, a screen inside an app, or an app shortcut (for example a direct WhatsApp chat).
- **Inbox row**: the title, the mic, + Note, Clear all, the pencil and the settings gear.
- **Message tiles**: your notifications. Tap a tile to open it or reply. In the open message card you also get **Snooze** (hide this chat for 15 minutes, 1 hour, 3 hours or until tomorrow 8:00) and **Mute chat** (hide just this chat for good).
- **Refresh icon and "Updated" line**: refreshes the weather and shows when it was last updated.

## 3. The pencil menu
Tap the pencil on the widget.

### Move
Press and hold any item and drag it anywhere. It stays exactly where you drop it (Free layout).
- While dragging, an item clicks into line with its neighbours when it is close.
- **Tidy up: align items in each row** puts the items of a row on one line.
- **Tidy up: align and space evenly** also spaces them equally. It spreads the row between its first and last item, so one item far away leaves big gaps.
- **Tidy up: pack items closer** puts the items of a row next to each other with the **Gap** you choose (0-40 dp). Turn on **Centre each packed row** to centre the row in the widget. Use this when "space evenly" leaves too much room.
- **Undo last change** takes back the last move, tidy-up or resize, one step at a time. The count shows how many steps can be taken back.
- Drag the bar **Messages start here** to choose where the message tiles begin.
- **Back to the old rows layout** forgets all places and returns to the normal rows.
- Places are saved for your widget width and stretch sideways if you resize the widget.

### Arrange & resize
- Order and size of the sections (rows layout).
- For every item: **Size** (scales the item and its text), **Shape width only** and **Shape height only** (stretch the shape, the text stays the same size), a **Colour** button and a show/hide switch.
- **Same size for every item in this row**: a tick box above each group (Top row, Fast-dial circles, Shortcuts row circles, Inbox row). Ticking it sets the whole row to the size of its first item; after that, moving the Size, Shape width or Shape height slider of any item in the row moves all the others too, so nothing gets a different size by mistake. Untick it to size items one by one.
- The **Merged shape** has its own Colour button too.
- **Where to? box width**: far left means it fills the row, otherwise a fixed width.
- **Merge into one shape**: pick two or more of clock, weather and date to show them together, one under the other or side by side ("Side by side" switch).
- **Space between the parts**: a slider (0-30 dp) under Merge into one shape. More space makes each part bigger, so it is easier to tap the clock, weather or date on its own.
- **Background shape of the merged shape**: a list under the sliders (Round, Rounded square, Square, Teardrop, Leaf, Diamond, Hexagon, Octagon). "Same as the clock, weather and date" keeps the usual shape.
- **Room inside the merged shape**: a slider (0-30 dp) between the edge of the shape and its parts. Works with the Width setting too.
- **Merge anything**: tick the mic, pencil, gear, notes or a shortcut under Merge into one shape, or say *merge the mic and pencil*, *merge shortcut 2*. They then sit inside the merged shape and tap the same as before. *Unmerge* takes them back out.
- **Merged widgets board** (Settings > Merged widgets): hold an item and drag it onto shape ① (clock, weather, date) or shape ② (anything: icons, fast dial, shortcuts, and the clock, weather and date too). Tap an item to send it in or out. **Make all loose** takes everything out of both shapes at once. ⚙ Customize on shape ② also has icon and text colour, icon and text size, and extra space between the parts. With Free placement on, **Space between items when tidying** (0-40 dp) sets the gap Tidy up uses between items; after one Tidy up, dragging it moves the items live.
- Sentences: *make the merged shape a hexagon*, *merged shape round*, *room inside the merged shape 10*, *reset the merged shape*. Size sentences such as *increase merged widget 10%* still change its size.
- **The model chooses the setting**: with the language model installed, it is shown the real settings that look like your sentence and picks one (or asks which of two). Everything it does can be undone. It learns from you: a sentence you do not undo is remembered, an undone one is replaced by the answer you give next. Switch: Settings > Ask the helper > *Model chooses the setting itself*.
- **Icons and shortcuts shape, side by side and its row**: *make mic and pencil and notes and pic one merged widget horizontally*, add *in the top row*, *in the inbox row* or *in a new row* to choose the row (default: a new row under the top row). *vertically* stacks them again. Same choices in Arrange & resize > Merge into one shape.
- **Second shape in the free layout**: the icons and shortcuts you merge in (mic, pencil, notes, Pic ...) sit in their own shape. In the free layout it is an item you can press, hold and drag in Move, like any other. If it has no place yet it starts at the left edge under the lowest item.

### Themes
Pick a ready-made look (colours, icons, font, shape, borders) straight from the pencil, or tap Random. There are 30 themes. Undo is in the same menu.

### Emoji icons
Put an emoji on the Notes, Mic, Reset (refresh), Clear all and Pencil buttons. Choose one from the list or type your own. *Normal icon* goes back to the built-in one. The same screen is in Settings > LOOK > Themes & accent colour.

### Saved layouts
Save the widget's look and places under a name (for example "Work"), load it later, or delete it. Loading replaces the current look and places.

### Reset
Puts the widget back to the standard layout. It removes all themes, colours, fonts, sizes and moved places. Your apps, contacts, shortcuts and notes are kept.

### Undo
**Undo last change** (in the pencil menu and under the preview on Move and Arrange & resize) takes back what you did with the pencil, one step at a time: a move, a size, a colour, a Reset or a loaded layout. Settings has its own, separate Undo, so the two never mix. Custom background pictures are not brought back.

## 4. The settings screen (gear)
Open it with the gear on the widget or from the Notif Tiles app (Look & colors). Settings is split into six groups: LOOK, WIDGET AND PANEL, MESSAGES, TOOLS, SYSTEM and HELP. Each group holds sections; tap a section name to open or close it. Every section starts closed and shows a one-line description. **Open all sections** and **Close all sections** are under the search box. A **live preview** of the widget stays at the top of Settings and of Arrange & resize and redraws itself when you change something; tap its grey bar to switch Off / Small / Medium / Full (tiles are not drawn in the preview). **Open one section at a time** closes the others when you open one. Settings closes all sections when you leave it with Home or recents. The search box at the top shows only the rows that match what you type. "Check everything" tests that the app is set up correctly, and "Button log" shows the last button actions.

## 5. LOOK
### Themes & accent colour
- **Themes**: ready-made looks. Picking one sets colours for the whole widget and panel.
- **Accent colour**: the main highlight colour. It colours buttons, the count badge (the number bubble with your unread count), selected items, the move bar, and the glow and ink in the panel animations. Settings buttons and switches use it only in *Match my panel theme* mode, or when you set *Buttons, switches and sliders* yourself. Themes set it too.
- **Icons & Clear all colour**: mic, settings and refresh icons. A colour picked for one part under "Text colour per part" still wins.
- **Auto theme (day / night)**: switches theme by itself at the times you set, one small alarm per change.
- **Settings screen look**: the Settings screen has its own look, apart from the panel and widget. Pick Follow phone, Light, Dark, AMOLED black or Match my panel theme, then set your own background, text, button / switch and section-bar colours, text size, font and corner roundness. Reset puts it back. The live preview at the top shrinks while you scroll down the settings and grows again when you scroll up or change a setting; a switch in the same section turns that off.

### Backgrounds & pictures
Background of the control panel, the shadow behind it and the home-screen widget. Pick a photo from your gallery and lower the **Picture strength** to let the colour show through. The fast-dial strip has its own colour and opacity.

### Fonts & overall text size
- **Font**, **Weight**, **Italic**, **Letter case** and the overall **Text size**. A sample line shows the result.

### Text size per part
- **Text size per part of the panel**: extra size for each part, on top of the overall size.
- **Text size per part of the widget**: its own size for the Inbox title, + Note, Clear all, clock, weather, date, merged shape, Where to? text, Nothing new text, the letters and names of the fast-dial and shortcut circles, the tile texts and the page buttons. 100% = as designed.

### Text colours
- **Text colour (widget)**: one colour for all widget text. Auto = follows the theme.
- **Text colour per part**: tap a row to pick its colour with the big palette, the sliders or a hex code. "Auto" puts a part back to the overall colour.

### Wording & time stamp
- **Message time stamp**: smart style (today = time, yesterday = "Yesterday", older = date), or date + time, time only, none.
- **Widget wording**: the "Nothing new" text, the word before the weather update time, and the size of the Updated line.

### Colour of the merged shape
When clock, weather and date are merged into one shape:
- If you pick a colour in **Widget: merged shape**, all the text in the shape uses it.
- If you leave it on Auto, each part keeps its own colour from **Widget: clock**, **Widget: weather** and **Widget: date**. A part with no colour of its own follows the overall text colour.
The same colour button is also in Pencil > Arrange & resize > Every item > Top row > Merged shape.

### Buttons: + Note, Clear all, Settings
One colour per button, used on the widget and in the panel together.

### Shapes & borders
- **Shape** of the circles, and the sizes of the circles, icons and fast-dial.
- **3D icons**, **names under fast-dial circles**, refresh icon on or off.
- **Circle colour** (clock, weather, date, Where to?) and **fast-dial circle colour**.
- **Borders**: each border has its own switch, thickness and colour. Thickness 0 = no border.

## 6. WIDGET AND PANEL
### Arrange the widget
- **Arrange & resize by dragging**: opens the Arrange screen.
- **Order of the circles**: use the up and down arrows; switch an item off to hide it.
- **Maps search box at the start**: puts Where to? first.
- **Space between the widget rows** (0-30 dp): the gap under the top row, the fast dial, the shortcuts row and the Inbox row. 6 dp is the original look. It applies to the rows layout; with free placement use Move > Tidy up: pack items closer.

### Clock & date
- **Clock** (phone setting, 12 or 24 hour) and **Date** format.

### Weather
- City, unit, mode and source, and **Temperature adjust** (to match your phone's weather app). "Compare all sources now" shows every source side by side.
- **Updated line**: three extra switches show or hide only the time ("Updated 12:50 AM"), only the source ("Open-Meteo" or "Phone weather app"), or only the "to match phone" note. **Show "Updated" time** switches the whole line off or on. The same switches are in Show / hide parts.

### Show / hide parts
Switch off anything you do not want to see. Nothing is deleted, switch it on again any time.

### Fast dial
Choose up to 5 contacts. Each circle has its own background and text colour. With **Ask before calling** on, tapping a circle offers Call, Change and Remove. Use Change or Clear here to fix a wrong person.

The **+ (Add) circles** of empty places can be hidden with **Show the + (Add) circles for empty fast-dial places**. Add and change contacts from this section when they are hidden.

### Shortcuts row
A second row of circles. Each one opens an app, one screen (activity) inside an app, or a shortcut an app offers. Tap the Add circle on the widget or use Pick in settings. **Pinned pic**: choose a picture; the circle shows a small copy and pressing it opens the picture full screen (tap to close, pinch to zoom). Not available on an app's own card. Size, colour, shape and names follow the fast-dial settings. **Show the + (Add) circle in the shortcuts row** hides the Add circle; use Pick in this section to add shortcuts then. **No bg / Show bg** (next to each shortcut in Settings) removes or brings back the shape (hexagon, circle...) behind that one shortcut so only its icon, picture or emoji shows; the helper does it too: "remove the pic shortcut background".

## 7. MESSAGES
### Pages, shortcuts & grouping
- **Scrolling**: Scroll (list moves up and down), My pages (pages you create), or Pages (a few tiles at a time with the arrow buttons under the widget). A home-screen widget cannot be swiped sideways, that is an Android limit. In the panel you can swipe.
- **Endless**: pages wrap around and the widget list repeats.
- **Swipe-through**: the widget's tiles are fixed instead of a scrolling list, so swiping down over them still reaches your launcher (for example Nova's swipe down). Shows the first 8 tiles (or your "Most tiles" number, up to 12); use Pages for the rest. The tiles only display and take no taps (a view that takes taps also takes the swipe), so open the panel with your launcher gesture or by tapping the Inbox title or count.
- **Group messages**: one tile per chat, or one tile per app.
- **Tile look**: *Boxes* (two columns, packed tightly: a short tile no longer leaves a hole beside a tall one) or *List with lines* (one full-width row per chat or app, a thin line between rows, a reply arrow when the chat can be answered; on the widget and in the panel).
- **Message rows and the x** (panel): an opened chat shows each message in its own row (who and when above the text, a thin line between rows). With two or more messages each row has a small x that hides only that message. The x at the top of the card hides only that chat; with *One tile per app* it moves on to the app's next chat. *Clear N* still hides all the chats of the app. The Reply box answers the chat: an app accepts one reply per chat, never one for a single message.
- **Order of the tiles**: move apps up or down. Pinned apps stay first.
- **My pages**: add pages with their own apps and shortcuts. In the panel, long-press a tile to move its app to another page.

### Apps: pin, mute, colour
Pin an app to the top, mute it (hidden from the widget, panel and counts), change the colour of its tiles and add shortcuts for it.

### Counts & clearing
Choose when the count drops: after opening the app, after leaving the message card, or after replying here. You can also remove the message from the phone's notification shade. **Clear all** can be switched to **Mark all read**.

### Filters & limits
- **Hide messages containing these words**: separate words with commas (for example promo, offer, verification code). Matching ignores capital letters and looks at the title and the text.
- **VIP names**: messages from a sender or chat whose name contains one of these words are listed first, even before pinned apps.
- **Hide messages older than**: Never, 1 hour, 6 hours, 1 day or 3 days.
- **Most tiles on the widget**: All, 5, 10 or 20. A shorter list is lighter and faster. It applies to the scrolling list only.
- **Reply templates**: quick replies (one per line, up to 12; the defaults are On my way, Thanks, OK, I'll call you later). They appear as buttons above the reply box in the panel. Tapping one only fills the box; nothing is sent until you tap Send.
- **Muted chats**: chats you muted with **Mute chat** in the panel. Tap Unmute to bring one back. Muting one chat leaves the rest of the app alone.
These filters apply to the widget and to the panel. Nothing is deleted from your phone. A snoozed chat comes back by itself when its time is up if its notification is still on the phone.

### Quiet hours & snooze
Snooze the widget for a while, or keep it quiet between two times.

## 8. TOOLS
### Notes
**+ Note** saves what you type. Choose a notes app once; it is used every time. With "+ Note opens the notes app straight away" on, your notes app opens with a new empty note.

### Voice recorder
The blue mic at the start of the Inbox row starts recording. While recording the mic becomes a red stop square and the phone buzzes; tap it again to stop and save. This works in both modes: inside this app, and in the phone's Recorder app when the Accessibility helper is on (the helper presses the Recorder's stop button). Without the helper, the Recorder opens and you stop it there. Recordings are saved as m4a in Internal storage > Recordings > NotifTiles.
- Helper ON: uses your phone's recorder app and presses its red button for you.
- Helper OFF: records inside Notif Tiles (switch "Helper OFF: record inside this app").
- "Learn the red button", the position sliders and "Check recorder entry points" help when your recorder app is different.

### Where to? (maps & location)
- **Where to? icon (the pin)** (1.1.81): the Google Maps icon from your phone (the normal one), the red pin, an emoji, or your own picture from the gallery. *Change the Where to? icon* opens the list. The helper can do it too: *change the pin icon to a car*, *use the red pin*, *use the Maps icon again*.
- **Travel mode** used when you search, and **Drive: start navigation straight away**.
- **Turn on Location when I open it** and **Switch Location off again when navigation ends** (and "...even if Location was already on before").
- **Where to? goes straight to the Google Maps search screen**: with the helper ON it taps Maps' search bar for you, so you get Maps' own suggestions, Home, Work and Recent.
- **Closing the Maps pop-up also exits navigation**: needs the helper ON.
- **Voice button**, **Place suggestions**, **Remember recent places**, **Clear recent places**.
- Test buttons: "Self-check: what works and what does not", "Test: exit navigation now", "Test: switch Location off now".

## 9. The Accessibility helper
Some features need the helper: the recorder red button, opening Maps search, and Exit navigation. Open Accessibility settings from the Voice recorder or Widget section and turn on **Notif Tiles recorder button**. If the switch is greyed out: App info > the three dots > Allow restricted settings. The helper only presses buttons for these features.

## 10. SYSTEM
### Backup & restore
**Export settings to a file** saves every Look & colors choice, contacts, notes and background pictures as one file. **Import settings from a file** loads it again. Keep a copy before big changes. Saved layouts are part of the backup.

### Reset everything to automatic
Does the same as Pencil > Reset: puts the widget back to the standard layout and removes all themes, colours, fonts, sizes, shapes and moved places. Your apps, contacts, shortcuts, notes and message filters are kept. Settings has its own **Undo last change** button under the preview: it takes back every change made in Settings (and in Arrange & resize opened from Settings), one step at a time, including a Reset. The pencil's Undo is separate. Custom background pictures are removed and not brought back.

## 11. Tips
- Hidden items are shown again in Arrange & resize first, then they can be moved.
- If the widget looks crooked after moving items, use Tidy up in Move.
- If notifications stop arriving, open the app once: it reconnects the notification service.
- The settings search box finds any option by name, for example "merged" or "colour".

## 12. Troubleshooting
- **Widget empty or frozen**: open Notif Tiles setup, check Notification access is on, and allow running without battery limits.
- **Merged shape text is the wrong colour**: Look & colors > Text colours > Text colour per part > Widget: merged shape. Set Auto to use the clock, weather and date colours instead.
- **Where to? fills the whole row**: Arrange & resize > Where to? box > Box width.
- **Items overlap after resizing the widget**: open Move and use Tidy up, or drag the items again.
- **Where to? or Exit navigation does nothing**: check the Accessibility helper is ON, then use the Self-check in Where to? settings.
- **Recorder only opens the recorder app**: turn the helper ON, or use "Helper OFF: record inside this app".
- **Everything is messy**: Pencil > Reset (you can undo it).


## Emoji icons, Settings and Inbox (1.1.21)
Settings > LOOK > *Choose emoji icons...* (or pencil > *Emoji icons*) lists seven places: Notes, Mic, Reset, Clear all, Pencil, Settings (gear) and the Inbox title. Tap a place, then tap an emoji or type / paste your own and press *Use my emoji*. *Normal icon* puts the standard icon back. The red stop icon still shows while recording.

## Message tiles in the panel (1.1.21)
Settings > LOOK > Shapes & borders > *Message tiles in the panel*: corner roundness, tile colour, fill solidity and border style (Solid, Dashed, Dotted). Border thickness and colour are under *Borders > Message tiles*. *Message tiles back to as designed* undoes all of these.


## Showing or hiding things in the panel (1.1.24)
Settings > WIDGET AND PANEL > Show / hide parts > *Widget header, tiles and panel*: each part of the bottom popup header (Back, Inbox title, count badge, mic, + Note, Clear all, pencil, refresh, settings icon) and of the panel tiles (app icon, count, title, text) has its own switch. Mic, pencil and refresh start hidden. Sizes and colours are in Text size per part / Text colours. The phone's Back button closes the panel; Settings > MESSAGES can make it go to the tiles first.


## Fix overlapping items, voice assistant shortcut (1.1.26)
Move > *Tidy up: fix overlapping items (smart)* moves items that sit on top of each other (for example a new shortcut circle on top of + Note) to the right or the next line. It also runs once by itself when you open Move after adding a shortcut circle. Undo is in Move. Add to shortcuts row > *Voice assistant (Gemini: start talking)* opens the phone's voice assistant.


## Automatic overlap fix (1.1.27)
With the free layout on, switching an item back on (for example the + Add circle) briefly opens Move, which moves overlapping items apart and closes by itself.


## How the overlap fix chooses a place (1.1.28)
An item on top of another goes first to a free gap on its own row (the closest one, the end of the row included); if there is none, the row is packed side by side with the moved item last; only if the row is full does it go to the next line.


## Voice assistant choices, + circle, wrapped items (1.1.30)
Add to shortcuts row > Voice assistant: *Gemini: talk* or *Google voice search*. In the free layout, choosing a shortcut hides the + circle (Settings > Shortcuts row has the switches). The overlap fix lines wrapped items up on a new line under the full row.


## Fix layout, popup after Clear all (1.1.31)
Pencil > Fix layout closes the gaps and lines the circles and buttons up again (free layout). Settings > Counts & clearing can close the bottom popup after Clear all.


## Fix layout order and refresh icon position (1.1.32)
Pencil > Fix layout: circles and buttons at the top, Inbox / Clear all / count on the last line above the messages, refresh icon right under them. Settings > Show / hide parts has the switch for the refresh icon position.

## Auto-fix after every move, pinned Fix layout (1.1.33)
In Move, the switch *Auto-fix after every move* (on by default) separates items that end up on top of each other and keeps the line *Messages start here* below an item you drop on it. The Fix layout and Done buttons stay at the bottom of the screen. Fix layout now lines each row up on the middle of the circles and keeps the same space between rows.


## Animation
Settings > Animation: one section for everything that moves in the panel. For each part pick a style, or Off: Note, Clear all, the gear, refresh, the mic, the pencil, the Inbox title, the count badge, the panel opening, a new message tile, touch feedback on tiles and buttons, how tiles appear, and how the panel closes (swipe the sheet down to close it). Speed (Slow, Normal, Fast) applies to all of them. The switches at the top are: Animation (master), Panel animations, and Widget: icons move when something happens. The mail icon changes with the Inbox (📬 → 📭 while it is empty). Your own emoji is shown as you picked it; set a separate one under "when empty" to change it. **Animation picker**: the button at the top of this section opens a panel like the emoji keyboard (tabs at the bottom, styles above); tap a style to choose it and see it in the live preview. New styles: Flip up, Drop in, Unfold (panel), Wobble and Hop (gear), Pulse and Flip (refresh), Blink (mic), Shake and Flip (title, badge), Pop and Drop (new message), Grow and Tilt (touch), Slide and Zoom (tiles appear).


## Search, number boxes, 30 themes (1.1.63)
- **Search the manual**: type in the *Search the manual* box at the top of the manual (bottom of Settings). Only the matching lines show, with their heading.
- **Number boxes on sliders**: every slider in Settings has a box beside it. Type a number to move the slider, or drag the slider to change the number.
- **8 new themes** (30 in all): Ember, Plum, Olive, Teal, Peach, Paper, Ink and Synthwave. They are at the end of the theme list.
- **Your emoji icon is shown as you picked it.** Only the mail icon changes while the inbox is empty.

## Ask the helper (1.1.65)
At the top of Settings, under HELPER, type what you want in a sentence and press *Make this change*. It works without internet and changes the setting straight away. It understands sentences that name the part (text, widget, animations) and what to do with it, such as *make my text a bit bigger*, *I want the widget see-through* or *turn the animations off*. It can also change an icon: *change the inbox icon to 📬* sets that emoji, and *change the notes icon* opens the emoji list for it. It is a set list of words, so unusual wording may not work; those open the matching Settings in the search box. Examples: *transparent widget*, *solid widget*, *bigger text*, *smaller text*, *animations off*, *animations on*, *dark*, *light*, *random*, or a theme name such as *Ocean*. For any other setting, it finds the one whose name matches your words best. A switch in that setting is turned on or off, and a number box takes the number you say (*gap 12*). Otherwise it shows the setting and says where it is. You can also say *change the font to casual*, *match the gap with the size*, *turn the clock on* or *make the accent red*. Switches, number boxes, choice lists and palette colours can be set this way. Colour rows that open the colour picker are shown instead; reset and delete buttons are never pressed by a sentence. Undo covers these changes.

## Layout by sentence (1.1.70)
In the HELPER box at the top of Settings you can also say: *row gap 10*, *free gap bigger*, *clock width 150*, *make the weather taller*, *move the date to the top row*, *move the mic to the bottom row*, *merge the clock and the date*, *split the top items*, *hide the weather* or *show the title*. Sizes are percentages (50 to 250). Free drag positions are not changed by sentences; drag those in Move.

## Speak, undo, and follow-up sentences (1.1.71)
Press *🎤 Speak a change* to say it instead of typing; the words go into the box and you press *Make this change*. Say *undo* or *redo* to take back or repeat the last change. After a change, *it* and *that* mean that setting: *make it bigger*, *change it to red*. Order inside a row: *move the clock before the weather*. Free places: *move the clock left* nudges it (after you have dragged it once in Move).

## Smarter helper (1.1.72)
The helper understands many ways of saying the same thing, such as *colour* or *color*, *font* or *text*, *space* or *gap*, and small typos. It only picks short setting names. If the setting is in a closed section, it opens that section, scrolls to the setting and highlights it.

## Helper does things for you (1.1.80)
In the HELPER box at the top of Settings, type or say a sentence. Everything it does can also be done by hand; the helper only presses the same buttons. Say *help* to see the list.
- **Tidy the rows**: *tidy the spaces between rows*, *fix the spaces between rows*. In the free layout this is the pencil's Fix layout (the same space between every two rows). *space the items evenly* and *pack the items closer* are the two Tidy up buttons of Move. In the rows layout the rows share one gap, which is set to 6.
- **Fast dial**: *add fast dial Mom 0501234567*, *set dial 2 to Ali 0551234567*, *rename dial 3 to Sara*, *remove dial 2*, *hide the fast dial*, *show the fast dial*.
- **Shortcuts**: *add shortcut WhatsApp*, *set shortcut 2 to Camera*, *remove shortcut 3*, *hide the shortcuts*, *show the shortcuts*. A screen inside an app (such as Instagram camera) is still added with the + in the shortcuts row.
- **Quick note**: *add a note buy milk*.
- **Any setting by its name** (79 of them, all in the panel and widget): *dial size 50*, *text size bigger*, *turn the panel border off*, *make the accent red*, *panel background colour black*, *widget background colour #224466*, *make the widget more transparent*. Numbers stay inside the Settings slider's range. Colours take a name, a #RRGGBB code or *default*.
- The helper's offline model is bigger (about 6.5 MB) and fixes spelling before it reads you. If it is not sure it does nothing and the Settings search takes over. Fast-dial and shortcut changes are not part of Undo.

## Helper controls the rows (1.1.95)
The widget has a top row (clock, weather, date, Where to?) and an Inbox row (title, count, mic, + Note, Clear all, pencil, gear). The helper can move any item between them: *move the mic to the top row*, *put the mic and + note in the top row*, *move the clock to the inbox row first*, *put the mic in the top row after the date*, *put the mic back in its row*, *what is in the top row*, *reset the rows*. In the free layout items are not in rows; use *turn the free layout off* first. *make the clock wider*, *make the mic bigger* and *hide the title* now change the widget (before 1.1.95 they saved the change under a name the widget did not read).

## Helper does more (1.1.94)
These are the things Settings and the pencil menu could do that the helper could not. Everything can still be done by hand.
- **One item's size**: *dial 2 size 150*, *make shortcut 3 wider*, *make the clock taller*, *mic size 120 item only* (50 to 250%). With "Same size for every item in this row" on, the whole row follows. *make dial 2 bigger* now changes only dial 2; *dial size 50* still changes all dials.
- **One app's tile colour**: *make WhatsApp tiles red*, *Gmail tile colour #224466*, *WhatsApp tiles colour auto*.
- **Mute one chat**: *mute chat Ali*, *unmute chat Ali* (only chats that have a message now, or are already muted, are known).
- **Order**: *move WhatsApp to the top*, *move Gmail after WhatsApp* (tile order becomes My own order); *put the date first* (clock, weather, date); *put the shortcuts above the fast dial*, *make the fast dial section bigger* (widget sections, 50 to 200%).
- **Snooze**: *snooze for 2 hours*, *snooze until 8pm*, *cancel snooze*.
- **Looks**: *tile border dashed* (solid, dotted), *merge the clock and weather*, *unmerge*.
- **Resets**: *clear recent places* and *reset button counts* run at once; *reset arrangement* and *reset free layout* need *confirm reset arrangement* / *confirm reset free layout* within two minutes.
- **The + list**: *add a pinned pic*, *add an activity shortcut*, *add a link shortcut* open the same list as the + circle.
- **Backup**: *back up my settings* saves NotifTiles-backup.json in the app's folder. Restoring stays in Settings > Backup & restore because it replaces everything.
- **Dragging** exact places still needs your finger (Pencil > Move); the helper says so.

## Helper understands more (1.1.81)
The helper now puts what you say into plainer words before it reads it, so more sentences work. Everything that worked before is the same.
- **Several changes at once**: *make the text bigger and turn animations off*.
- **Polite or chatty**: *hey, could you please make the widget more transparent, thanks*, *I want the text bigger*, *where is the font size*.
- **Feelings**: *the text is too small*, *I can't read anything* (bigger text); *too bright*, *my eyes hurt* (dark look); *too dark* (light look); *the widget hides my wallpaper* (transparent); *I can't see the widget* (solid); *the animations are annoying* (animations off); *animations too fast* (slower); *it's boring*, *surprise me* (random theme); *too crowded* (more gap between rows); *too much space* (less); *it's messy* (tidy the rows).
- **Other words**: *speed dial*, *wallpaper*, *night mode*, *day mode*, *cog wheel*, *crank up*, *tone down*, *zoom in*.
- **Numbers in words**: *set the dial size to fifty*, *widget opacity to half*, *text size 50 percent*.
- **Wishes**: *I like blue* or *make it purple* (accent colour), *get rid of the clock*, *I don't need the shortcuts* (hide), *bring back the clock* (show), *go back* or *oops* (undo).
- **The Where to? icon**: *change the pin icon to a car*.
A command still means what it says: *make the text small* makes it smaller; *the text is too small* makes it bigger.

## Offline language model, same-size icons and requests (1.1.101 to 1.1.106)
- **Say it your own way.** The helper first uses its rules. When they do not understand a sentence, an offline language model (Qwen2.5 0.5B, about 550 MB, downloaded once) rewrites it in the helper's own words, shows *I read that as: ...* and runs it. Nothing you type leaves the phone; only the download needs internet. The model never confirms or erases anything. If it has nothing, you get the usual *Did you mean...?* buttons.
- **Download or remove it.** Settings > *Language model* (since 1.1.147; before that under Ask the helper) shows whether it is installed and has a *Download* button (or *Remove*). You can also say *download the model* or *remove the model*. The helper offers the download the first time it does not understand a sentence.
- **Same size for icons.** *make the mic, pencil, pic and notes icons the same size* gives every icon you name the same visible size (the biggest of them). Each icon starts at its own size, so the helper works out a different percentage for each. A shortcut is found by its name (*pic*). *undo* takes it back.
- **Sizes of any item** (1.1.99): *increase merged widget 10%*, *make the clock wider by 30*, *clock width 150*. A number alone sets the value (50 to 250); a number with bigger / smaller is a step.
- **Themes keep a see-through background** (1.1.105): if you set the widget opacity to 0, the panel colour fully see-through or the shadow strength to 0, changing the theme (or the automatic day / night switch) leaves those alone. Move the slider up again to get the theme's own background.
- **A request for a setting that does not exist** (1.1.105): when the helper asks *Did you mean...?* or *What kind of change is it?*, the last button is *It is not here: write a request for Claude*. It writes a ready-to-paste request (what you asked, the closest settings, what to add). *Copy* or *Share* it.
- **While you write a note** (1.1.103) the widget shows only the pen, without the word *Note*.

## Language model section (1.1.147)
Everything about the offline model is in one place: Settings > HELPER > *Language model*.
- **Model in use**: which model the helper runs on (name, size, date saved, full path), whether it is installed or could not start, and the helper mode now. If you chose one size but the other is on the phone, it says so.
- **Models: download, use, update**: each of the two models (Small, Smarter) has its own block with its status and one button: *Download* (or *Continue* after a stop), *Use* (when it is on the phone but not in use) or *Check online for a newer version*. The check reads only the size of the file online and compares it with yours; if it differs, *Download the newer version* starts a fresh download and replaces the old file only when the new one is complete. While it downloads you see a bar with MB and percent here, a line at the top of Settings (tap it to come back here), and the notification. A message tells you when it finishes or stops, and why.
- **Where it is saved**: the three places, the folder picker and the typed path.
- **How the helper uses it**: Remove, "reads every sentence first", "chooses the setting itself" and the keyword-rules fallback.

## Merged widgets (1.1.152)
Settings > Merged widgets, and the top of the pencil > Arrange & resize, show the same panel:
- **Fast dial:** merge the fast-dial circles (and the shortcut circles) into the icons shape; hide the + circles in the fast-dial row and in the shortcuts row; hide the whole fast-dial row. Nothing is deleted: switch it off to bring it back.
- **Clock, weather and date in one shape**, and **Icons, fast dial and shortcuts in one shape** (pick the parts, side by side or stacked, and the row it sits in).
- **Look of the icons and fast dial shape:** background shape, colour, strength (0 = no background) and room inside.

## All shapes follow the same rules (1.1.165)
- Shape ① (the first) takes any item, like shapes ② to ④: icons, shortcuts, fast-dial circles, clock, weather, date, and so on. An item sits in one shape only.
- Every shape has the same Customize: drag and free placement, size, own shape, order (▲ Earlier / ▼ Later), colour, opacity, room, position and icon size.
- A shape is drawn when one of its items is on. A single item in a shape gets its own box; before, one clock stood alone in the top row.
- Shape ① keeps its place in the top row, at the place of its first top-row item. With no clock, weather or date in it, it goes at the end of the top row.

## Items in the first shape, order (1.1.164)
- The first shape (clock, weather, date) has the same **Items inside this shape** box as shapes 2 to 4: drag an item to move it right and down, tap it to choose its shape and size.
- **▲ Earlier / ▼ Later** under the box put an item before or after its neighbour. In the first shape this also changes the top-row order.
- Free placement is for shapes 2 to 4 only. The first shape keeps its rows.

## Merged shapes: position, opacity, more shapes (1.1.160)
Pencil > Arrange & resize, or Settings > Merged widgets. The board has up to four shapes: ① clock, weather, date; ② icons, fast dial, shortcuts; ③ and ④ extra shapes you add.
- **Add a shape:** tap **＋ Add merged shape** on the board (up to four in all). It starts empty: drag items onto it, or tap them. Each shape has its own ⚙ Customize.
- **Remove a shape:** the last extra shape has **Remove shape** at the bottom of its Customize. Its items go back to Loose items; nothing is deleted.
- **Opacity and no background:** every shape (① too) has **Opacity** (100% = solid, lower = see-through) and a **No background** switch. The parts stay where they are; only the shape is not drawn.
- **Position:** every shape has four sliders with a live preview box above them (the coloured shape moves as you drag), 0 to 40 dp: **Space above** (moves it down), **Space below**, **Space left**, **Space right**. In the rows layout the shape can only move down or sideways; to place it anywhere, use **Move** in the free layout.
- **Items inside a shape:** Customize shows a preview box with the shape and its items. Drag an item to move it right and down inside the shape; tap it to choose its own shape and its size. **Reset places** puts them back. The widget shows the same, within its normal flow.
- **Free placement:** in a shape's Customize > Items inside this shape, tick **Free placement (any direction)**. Each item then sits at its own place inside the shape and can be dragged up, down, left or right. The shape grows to fit its items.
- Every shape keeps its own row, shape, colour, room, side-by-side switch, icon colour and icon size, as shape ② always did.
- **Reset arrangement** clears these settings too.


## Colours from my wallpaper (1.1.187)
Settings > LOOK > Themes > **Colours from my wallpaper**. *Use my wallpaper colours now* sets the widget, accent, icon and circle colours from the wallpaper and keeps them readable: the widget always stands out from the wallpaper (a black wallpaper gives a lighter widget) and text and icons are light or dark enough to read. Shape and font are kept. *Change the colours when I change the wallpaper* does it again by itself the next time the widget updates after a new wallpaper. Undo is in the pencil menu.


## Panel edit mode: Widget button
In the panel's edit mode the banner has Tiles, **Widget** and Done. Widget lists every home-screen part (clock, weather, date, Where to?, title, count, mic, + Note, Clear all, pencil, gear, refresh, fast-dial and shortcut circles, merged shapes); tap one to open its sheet. The last button opens the Merged widgets board.

## Live editing and aligning rows (1.1.210)
- Sliders in the edit sheets move the widget while you drag. The sheet sits at the bottom and does not dim the screen; in the panel it carries a small live copy of the widget.
- Shift and Shift all also work for shapes in Free placement.
- Pencil > Widget > "Align every row to the same left edge…" lines every row up like the first row with equal gaps between rows.


### Note reminders
While writing a note, tap **⏰ Remind me** and pick a time (In 30 minutes, In 1 hour, Tomorrow 9:00 or a date and time). Save or send the note and its text comes back as a notification at that time. Allow notifications, and "Alarms & reminders" in the phone settings for the exact minute. The reminder rings like an alarm (alarm ringtone and volume, vibration) until you tap or swipe it away, or for one minute. To change the sound, open the phone settings > Apps > NotifTiles > Notifications > Note reminders (alarm sound). Turn on "Override Do Not Disturb" there to ring in silent modes.

## Music tile
A small tile with the song that is playing, Previous, Play / Pause, Next and a Search icon.

- **Switch it on**: Arrange & resize > Every item > Top row > Music tile (it is off until you switch it on), or tell the Helper "show the music tile".
- **Controls**: they work with the music app that is playing (YouTube Music, Spotify and others). Tap the song line to open that app.
- **App icon and button icons** (1.1.234): a small icon of the playing app shows before the song (switch in Arrange & resize > Music tile). **Button icons** there changes the look of the buttons (Emoji, Symbols, Round, Words), and **Your own button icons** lets you type an emoji or short text for each button.
- **Opacity and colour**: Arrange & resize > Music tile > **Background opacity %** and **Background colour**. They only change what you see while **Background** is on.
- **Search**: tap the search icon, type a song or an artist and confirm. YouTube Music opens on those search results. The tile does not list the results and does not start a song by itself (YouTube Music offers no way for other apps to do that).
- **Look**: Size and Tile width sliders and a text colour in Arrange & resize; Move places it like any other item. It is coloured like the clock, weather and date circles.
- **Needs** the notification access NotifTiles already uses. If it is off the tile says "Allow notification access".

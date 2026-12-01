"""Writes app/src/main/java/com/example/notiftiles/HelperSettings.kt: the list of settings the helper can change by name.
Edit SPEC / EXTRA below (a setting's name in Prefs.kt, its kind, range and the phrases people say), then run:
    python3 tools/helper/gen_settings.py
kinds: b = on/off, i = number, c = colour (0 = automatic where the app has that),
       t = text (a word or sentence the person types), h = choice from a short list (shown as words).
SPEC entries call Prefs.<name>(c) / Prefs.set<Name>(c, v). EXTRA entries give their own Kotlin code for get and set
(for settings that live in another object, such as Weather or SettingsTheme) and families made from key lists
(text size per part, colour per part, shows and hides) so each part of the screen gets its own setting.
The key lists below are copied from Prefs.kt: keep them in step when a part is added there."""
import os, re, sys

# (Prefs name, kind, min, max, step, "Label shown to the person", [phrases], [phrases where "more" means less, e.g. transparent])
SPEC = [
    # --- numbers: sizes, opacity, gaps
    ("scrimAlpha", "i", 0, 100, 10, "Panel shadow strength", ["panel shadow", "shadow strength", "scrim strength", "dim behind panel", "panel dim"], []),
    ("widgetAlpha", "i", 0, 100, 10, "Widget opacity", ["widget opacity", "widget background opacity", "background opacity", "widget solidity"],
        ["widget transparency", "widget transparent", "background transparent", "background transparency"]),
    ("dialBgAlpha", "i", 0, 100, 10, "Fast-dial strip opacity", ["dial strip opacity", "fast dial strip opacity", "strip opacity"], ["strip transparent", "dial strip transparent"]),
    ("fontScale", "i", 70, 160, 10, "Text size", ["text size", "font size", "letters size", "writing size"], []),
    ("updSize", "i", 50, 250, 10, "Updated line size", ["updated line size", "updated size", "update line size"], []),
    ("topSize", "i", 36, 72, 4, "Clock / weather / date circles size", ["top circles size", "top size", "clock circle size", "weather circle size", "date circle size"], []),
    ("gearSize", "i", 14, 40, 2, "Settings icon size", ["settings icon size", "gear size", "gear icon size", "cog size"], []),
    ("refreshSize", "i", 10, 32, 2, "Refresh icon size", ["refresh icon size", "refresh size", "reset icon size"], []),
    ("micSize", "i", 14, 40, 2, "Mic icon size", ["mic icon size", "mic size", "microphone size", "recorder size"], []),
    ("dialSize", "i", 30, 64, 4, "Fast-dial circles size", ["dial size", "dial circle size", "dial circles size", "fast dial size", "dials size"], []),
    ("tileRadius", "i", 0, 30, 2, "Tile corner roundness", ["corner roundness", "tile corners", "tile radius", "roundness", "corner radius"], []),
    ("tileFillAlpha", "i", 20, 100, 10, "Tile fill solidity", ["tile fill solidity", "fill solidity", "tile opacity", "tile solidity"], ["tile transparent", "tile transparency"]),
    ("rowGap", "i", 0, 30, 2, "Row gap", ["row gap", "row spacing", "rows gap"], []),
    ("freeGap", "i", 0, 40, 2, "Free layout gap", ["free gap", "free layout gap", "free spacing"], []),
    ("mergeGap", "i", 0, 30, 2, "Merged items gap", ["merge gap", "merged gap", "merged spacing"], []),
    ("whereWidth", "i", 0, 400, 20, "Where to? box width", ["where width", "maps width", "where to width", "maps box width"], []),
    ("maxTiles", "i", 0, 100, 5, "Most tiles shown (0 = all)", ["max tiles", "most tiles", "tiles limit", "number of tiles", "tile limit"], []),
    ("maxAgeHours", "i", 0, 720, 6, "Hide messages older than (hours, 0 = never)", ["message age", "max age", "old messages", "hide old messages"], []),
    ("pageSize", "i", 2, 20, 1, "Tiles per page", ["page size", "tiles per page", "messages per page"], []),
    ("animSpeed", "i", 0, 2, 1, "Animation speed (0 slow, 1 normal, 2 fast)", ["animation speed", "animations speed", "motion speed"], []),
    ("borderWidth", "i", 0, 6, 1, "Border thickness", ["border thickness", "border width", "border size"], []),
    # --- colours
    ("accent", "c", 0, 0, 0, "Accent colour", ["accent color", "accent"], []),
    ("widgetBg", "c", 0, 0, 0, "Widget background colour", ["widget background color", "widget color", "widget background"], []),
    ("panelBg", "c", 0, 0, 0, "Panel background colour", ["panel background color", "panel color", "panel background"], []),
    ("scrimColor", "c", 0, 0, 0, "Panel shadow colour", ["shadow color", "scrim color", "panel shadow color"], []),
    ("borderColor", "c", 0, 0, 0, "Border colour", ["border color"], []),
    ("textColor", "c", 0, 0, 0, "Text colour", ["text color", "font color", "writing color"], []),
    ("circleColor", "c", 0, 0, 0, "Circles colour", ["circles color", "circle color", "top circles color"], []),
    ("dialCircle", "c", 0, 0, 0, "Fast-dial circle colour", ["dial circle color", "dial circles color", "dial color", "fast dial color"], []),
    ("iconColor", "c", 0, 0, 0, "Icons colour", ["icon color", "icons color", "mic color", "gear color"], []),
    ("dialBg", "c", 0, 0, 0, "Fast-dial strip colour", ["dial strip color", "strip color", "dial background color"], []),
    ("tileFill", "c", 0, 0, 0, "Tile fill colour", ["tile fill color", "tile color", "tiles color", "message color"], []),
    # --- on / off
    ("quickOn", "b", 0, 0, 0, "Shortcuts row", ["shortcuts row", "shortcut row"], []),
    ("mergeHoriz", "b", 0, 0, 0, "Merge side by side", ["merge horizontal", "horizontal merge", "merge side"], []),
    ("pillFirst", "b", 0, 0, 0, "Pill first", ["pill first"], []),
    ("editBtn", "b", 0, 0, 0, "Pencil button", ["pencil button", "edit button", "pencil icon"], []),
    ("freeOn", "b", 0, 0, 0, "Free layout", ["free layout", "free placing", "free mode"], []),
    ("freePackCenter", "b", 0, 0, 0, "Centre packed rows", ["center packed", "centre packed", "pack center", "packed rows center"], []),
    ("freeSnap", "b", 0, 0, 0, "Snap to neighbours", ["snap", "snapping", "magnet", "magnetic"], []),
    ("freeAuto", "b", 0, 0, 0, "Auto-fix overlaps", ["auto fix", "autofix", "auto overlap", "fix overlaps automatically"], []),
    ("oneSection", "b", 0, 0, 0, "One section at a time", ["one section", "one section at a time"], []),
    ("rememberPlaces", "b", 0, 0, 0, "Remember recent places", ["remember places", "recent places", "remember recent places"], []),
    ("suggestions", "b", 0, 0, 0, "Place suggestions", ["place suggestions", "suggestions", "typing suggestions"], []),
    ("voiceButton", "b", 0, 0, 0, "Voice button in Where to?", ["where voice", "maps voice", "voice button", "where to voice"], []),
    ("navNow", "b", 0, 0, 0, "Start navigation straight away", ["navigation straight", "start navigation", "navigate straight", "drive straight"], []),
    ("autoLocation", "b", 0, 0, 0, "Turn Location on when I open it", ["location auto", "auto location", "location on open"], []),
    ("autoLocationOff", "b", 0, 0, 0, "Switch Location off when navigation ends", ["location off after", "location auto off", "auto location off"], []),
    ("locOffAlways", "b", 0, 0, 0, "...even if Location was already on", ["location off always", "always location off"], []),
    ("exitOnPopupClose", "b", 0, 0, 0, "Closing the Maps pop-up exits navigation", ["exit navigation", "exit on popup", "popup exits navigation"], []),
    ("mapsSearchDirect", "b", 0, 0, 0, "Where to? opens the Maps search screen", ["maps search screen", "maps search direct", "where search screen"], []),
    ("borderPanel", "b", 0, 0, 0, "Panel border", ["panel border", "panel borders"], []),
    ("borderTiles", "b", 0, 0, 0, "Tile borders", ["tile border", "tiles border", "tile borders", "message border", "message borders"], []),
    ("borderWidget", "b", 0, 0, 0, "Widget border", ["widget border", "widget borders"], []),
    ("showEmptyText", "b", 0, 0, 0, "Empty message text", ["empty text", "empty message", "empty message text"], []),
    ("dialAsk", "b", 0, 0, 0, "Ask before calling", ["ask before calling", "ask before call", "confirm call", "confirm calling"], []),
    ("italic", "b", 0, 0, 0, "Italic text", ["italic", "italics", "slanted text"], []),
    ("squareShape", "b", 0, 0, 0, "Square circles", ["square shape", "square circles", "squares shape"], []),
    ("refreshShow", "b", 0, 0, 0, "Refresh icon", ["refresh icon", "refresh button", "reset icon"], []),
    ("refreshTop", "b", 0, 0, 0, "Refresh icon at the top", ["refresh top", "refresh at top", "refresh icon top"], []),
    ("icons3d", "b", 0, 0, 0, "3D icons", ["3d icons", "3d icon", "icons 3d", "three d icons"], []),
    ("dialAdd", "b", 0, 0, 0, "+ circles for empty fast-dial places", ["dial plus", "dial add circle", "empty dial plus", "plus circles dial", "add circles dial"], []),
    ("quickAdd", "b", 0, 0, 0, "+ circle in the shortcuts row", ["shortcut plus", "shortcut add circle", "plus circle shortcut", "shortcuts plus"], []),
    ("keepPlusHidden", "b", 0, 0, 0, "Hide the + after choosing a shortcut (free layout)", ["keep plus hidden"], []),
    ("dialNames", "b", 0, 0, 0, "Names under fast-dial circles", ["dial names", "names under dial", "names under dials", "fast dial names"], []),
    ("countRead", "b", 0, 0, 0, "Count drops after I open / read", ["count read", "count drops read", "count after read"], []),
    ("countLeave", "b", 0, 0, 0, "Count drops on closing the card", ["count leave", "count drops leave", "count after leave"], []),
    ("countReply", "b", 0, 0, 0, "Count drops after I reply", ["count reply", "count drops reply", "count after reply"], []),
    ("dismissHandled", "b", 0, 0, 0, "Also remove it from the phone's notification panel", ["dismiss handled", "remove from phone panel", "dismiss notification"], []),
    ("cardBtnAuto", "b", 0, 0, 0, "Sort card buttons by use", ["card buttons auto", "sort buttons by use", "sort by use", "most used first"], []),
    ("quietOn", "b", 0, 0, 0, "Quiet hours", ["quiet hours", "quiet time", "quiet mode"], []),
    ("closeAfterClear", "b", 0, 0, 0, "Close the popup after Clear all / Read all", ["close after clear", "close popup after clear", "close after read all"], []),
    ("autoTheme", "b", 0, 0, 0, "Auto day / night theme", ["auto theme", "auto day night", "day night theme", "automatic theme"], []),
    ("aliveOn", "b", 0, 0, 0, "Animations (master switch)", ["animation master", "animations master", "all animations"], []),
    ("aliveWave", "b", 0, 0, 0, "Widget icons move when something happens", ["widget icons move", "icons wave", "widget wave", "wave animation"], []),
    ("alivePanel", "b", 0, 0, 0, "Panel animations", ["panel animation", "panel animations", "panel motion"], []),
    ("swipeThrough", "b", 0, 0, 0, "Swipe through", ["swipe through"], []),
    ("swipeTapAll", "b", 0, 0, 0, "Tap anywhere to swipe", ["swipe tap all", "tap anywhere swipe"], []),
    ("backToTiles", "b", 0, 0, 0, "Back goes to the tiles", ["back to tiles", "back goes tiles"], []),
    ("loop", "b", 0, 0, 0, "Endless pages (loop)", ["endless pages", "loop pages", "pages loop", "endless"], []),
]

# ---- Key lists from Prefs.kt (keep in step with Prefs.kt) ----
WIDGET_PARTS = [
    ("title", "Widget: Inbox title"), ("mic", "Widget: mic icon"), ("note", "Widget: + Note"), ("clear", "Widget: Clear all"),
    ("gear", "Widget: settings icon"), ("refresh", "Widget: refresh icon"), ("edit", "Widget: pencil (arrange) button"),
    ("clock", "Widget: clock"), ("weather", "Widget: weather"), ("date", "Widget: date"),
    ("merge", "Widget: merged shape (clock + weather + date together)"), ("where", "Widget: Where to?"),
    ("empty", "Widget: Nothing new text"), ("updated", "Widget: Updated line (weather)"),
    ("dialletter", "Widget: fast-dial letters (inside circles)"), ("dialnames", "Widget: fast-dial names (under circles)"),
    ("tapp", "Widget tiles: app name"), ("ttitle", "Widget tiles: message title"), ("ttext", "Widget tiles: message text"),
    ("pages", "Widget: page buttons"),
]
WIDGET_SIZE_PARTS = [
    ("title", "Inbox title"), ("note", "+ Note"), ("clear", "Clear all / Read all"), ("clock", "Clock"), ("weather", "Weather"),
    ("date", "Date"), ("merge", "Merged shape (clock, weather, date together)"), ("where", "Where to? text"),
    ("empty", "Nothing new text"), ("dialletter", "Fast-dial letters (inside circles)"), ("dialnames", "Names under fast-dial circles"),
    ("quickletter", "Shortcut letters (inside circles)"), ("quicknames", "Names under shortcut circles"),
    ("tapp", "Tiles: app name"), ("ttitle", "Tiles: message title"), ("ttext", "Tiles: message text"), ("pages", "Page buttons"),
]
PANEL_GROUPS = [
    ("head", "Header title (Inbox, Back)", "header title"), ("hdr", "+ Note button", "note button"),
    ("clear", "Clear all button", "clear all button"), ("gear", "Settings icon", "settings icon button"),
    ("title", "Message titles", "message titles"), ("text", "Message text and notes", "message text"),
    ("small", "Small labels (app name, counts)", "small labels"), ("buttons", "Buttons and reply box", "reply buttons"),
]
SHOW_ITEMS = [
    ("w_title", "Widget: Inbox title"), ("w_count", "Widget: message count badge"), ("w_mic", "Widget: mic icon"),
    ("w_note", "Widget: + Note"), ("w_clear", "Widget: Clear all / Read all"), ("w_gear", "Widget: settings icon"),
    ("t_app", "Widget tiles: app name"), ("t_cnt", "Widget tiles: count badge"), ("t_title", "Widget tiles: message title"),
    ("t_text", "Widget tiles: message text"), ("p_title", "Panel: Inbox title"), ("p_badge", "Panel: message count badge"),
    ("p_note", "Panel: + Note"), ("p_clear", "Panel: Clear all / Read all"), ("p_gear", "Panel: settings icon"),
    ("p_back", "Panel: Back (in an opened message)"), ("p_mic", "Panel: mic (new, off until you switch it on)"),
    ("p_edit", "Panel: pencil (new, off until you switch it on)"), ("p_refresh", "Panel: refresh (new, off until you switch it on)"),
    ("p_icon", "Panel tiles: app icon"), ("p_cnt", "Panel tiles: count badge"), ("p_title_t", "Panel tiles: message title"),
    ("p_text", "Panel tiles: message text"),
]
HIDE_EMPTY_PARTS = [("title", "Inbox title"), ("mic", "Mic icon"), ("note", "+ Note"), ("clear", "Clear all / Read all")]

def clean(label):
    """'Widget: Inbox title' -> 'inbox title' (what a person would say)."""
    if ":" in label:
        label = label.split(":", 1)[1]
    label = label.split("(")[0]
    return " ".join(label.replace("+", " ").replace("/", " ").replace("-", " ").replace("‹", " ").lower().split())

def extra_entries():
    """Settings that live in other objects, and the families made from key lists."""
    E = []
    def add(id_, kind, mn, mx, st, label, phrases, get, set_, inv=(), choices=()):
        E.append(dict(id=id_, kind=kind, min=mn, max=mx, step=st, label=label, phrases=list(phrases),
                      inverse=list(inv), get=get, set=set_, choices=list(choices)))
    # --- on / off that live elsewhere
    add("pillPos", "b", 0, 0, 0, "Maps search box at the start (left)", ["maps search box start", "search box left", "where box at start"],
        "Prefs.pillPos(c) == 0", "Prefs.setPillPos(c, if (v) 0 else 3)")
    add("showUpdated", "b", 0, 0, 0, "\"Updated\" time under the refresh icon", ["updated time", "update time under refresh"],
        "Weather.showUpdated(c)", "Weather.setShowUpdated(c, v)")
    add("showUpdTime", "b", 0, 0, 0, "Updated line: show the time", ["updated line time", "time in updated line", "updated line clock"],
        "Weather.showUpdTime(c)", "Weather.setShowUpdTime(c, v)")
    add("showUpdSource", "b", 0, 0, 0, "Updated line: show the source", ["updated line source", "updated source"],
        "Weather.showUpdSource(c)", "Weather.setShowUpdSource(c, v)")
    add("showUpdNote", "b", 0, 0, 0, "Updated line: show the \"to match phone\" note", ["match phone note", "phone match note", "to match phone"],
        "Weather.showUpdNote(c)", "Weather.setShowUpdNote(c, v)")
    add("picInside", "b", 0, 0, 0, "Pinned pictures sit inside the circle", ["pictures inside circle", "picture inside circle", "pinned pictures inside"],
        "Prefs.picInside(c)", "Prefs.setPicInside(c, v)")
    add("swipeTapName", "b", 0, 0, 0, "Tap the name line too", ["tap name line", "tap the name line", "name line tap"],
        "Prefs.swipeTapName(c)", "Prefs.setSwipeTapName(c, v)")
    add("readRepeatNumbers", "b", 0, 0, 0, "Mark as read also hides repeats with only new numbers", ["repeat numbers", "numbers only repeat", "read repeat numbers"],
        "Prefs.readRepeatNumbers(c)", "Prefs.setReadRepeatNumbers(c, v)")
    add("noteDirect", "b", 0, 0, 0, "+ Note opens the notes app straight away", ["note opens notes app", "notes app straight away", "note straight away"],
        "Notes.direct(c)", "Notes.setDirect(c, v)")
    add("builtinRecorder", "b", 0, 0, 0, "Helper OFF: record inside this app", ["recorder inside app", "record inside app", "built in recorder"],
        "Recorder.builtinOn(c)", "Recorder.setBuiltinOn(c, v)")
    # --- numbers that live elsewhere
    add("weatherOffset", "i", -6, 6, 1, "Temperature adjust", ["temperature adjust", "temperature offset", "temp adjust"],
        "Weather.offset(c)", "Weather.setOffset(c, v)")
    add("recTapX", "i", 20, 80, 2, "Red button position: across", ["red button across", "record button across", "red button left right"],
        "Recorder.tapX(c)", "Recorder.setTapX(c, v)")
    add("recTapY", "i", 60, 95, 2, "Red button position: down", ["red button down", "record button down", "red button up down"],
        "Recorder.tapY(c)", "Recorder.setTapY(c, v)")
    for kind, label in [("panel", "Panel"), ("tiles", "Message tiles"), ("widget", "Widget (home screen)")]:
        add("borderWidth." + kind, "i", 0, 6, 1, label + " border thickness", [kind + " border thickness", kind + " border width"],
            'Prefs.borderWidthOf(c, "%s")' % kind, 'Prefs.setBorderWidthOf(c, "%s", v)' % kind)
    # --- colours of the Settings screen itself
    for key, label, phrases, g, s in [
        ("sBg", "Settings screen background colour", ["settings background color", "settings screen background"], "SettingsTheme.bgOwn(c)", "SettingsTheme.setBg(c, v)"),
        ("sText", "Settings screen text colour", ["settings text color", "settings screen text"], "SettingsTheme.textOwn(c)", "SettingsTheme.setText(c, v)"),
        ("sAccent", "Settings buttons, switches and sliders colour", ["settings buttons color", "settings switch color", "settings slider color"], "SettingsTheme.accentOwn(c)", "SettingsTheme.setAccent(c, v)"),
        ("sCard", "Settings section bars and search box colour", ["settings section color", "settings bars color", "settings search color"], "SettingsTheme.cardOwn(c)", "SettingsTheme.setCard(c, v)"),
    ]:
        add(key, "c", 0, 0, 0, label, phrases, g, s)
    # --- wording: typed text
    add("emptyText", "t", 0, 0, 0, "Message when nothing is new", ["nothing new wording", "empty wording", "empty message wording", "wording when empty"],
        "Prefs.emptyText(c)", "Prefs.setEmptyText(c, v)")
    add("updatedLabel", "t", 0, 0, 0, "Update word (before the time)", ["update word", "updated word", "word before the time"],
        "Prefs.updatedLabel(c)", "Prefs.setUpdatedLabel(c, v)")
    # --- more choices, and pictures' strength per background
    for kind, label in [("widget", "Widget"), ("dial", "Fast-dial strip"), ("panel", "Panel")]:
        add("imgAlpha." + kind, "i", 10, 100, 10, label + " picture strength", [kind + " picture strength", kind + " background strength"],
            'Prefs.imgAlpha(c, "%s")' % kind, 'Prefs.setImgAlpha(c, "%s", v)' % kind)
    for kind, label in [("panel", "Panel"), ("tiles", "Message tiles"), ("widget", "Widget (home screen)")]:
        add("borderColor." + kind, "c", 0, 0, 0, label + " border colour", [kind + " border color"],
            'Prefs.borderColorOf(c, "%s")' % kind, 'Prefs.setBorderColorOf(c, "%s", v)' % kind)
    for i in range(5):
        add("dialCircle.%d" % i, "c", 0, 0, 0, "Fast-dial circle %d background colour" % (i + 1),
            ["dial circle %d color" % (i + 1), "dial %d color" % (i + 1), "circle %d color" % (i + 1)],
            "Prefs.dialCircleOf(c, %d)" % i, "Prefs.setDialCircleOf(c, %d, v)" % i)
        add("dialText.%d" % i, "c", 0, 0, 0, "Fast-dial circle %d text colour" % (i + 1),
            ["dial circle %d text color" % (i + 1), "dial %d text color" % (i + 1), "circle %d text color" % (i + 1)],
            "Prefs.dialTextOf(c, %d)" % i, "Prefs.setDialTextOf(c, %d, v)" % i)
    # --- v1.1.140: model switches and the Where to? box width in free layout (Settings and Arrange screens)
    add("localModelFirst", "b", 0, 0, 0, "Language model reads every sentence first", ["model reads first", "model first", "language model first"],
        "LocalModel.modelFirst(c)", "LocalModel.setModelFirst(c, v)")
    add("localAgent", "b", 0, 0, 0, "Language model chooses the setting itself", ["model chooses setting", "model chooses itself", "model agent"],
        "LocalModel.agentOn(c)", "LocalModel.setAgent(c, v)")
    add("localRulesFallback", "b", 0, 0, 0, "Keyword rules as a fallback for the model", ["keyword rules fallback", "rules fallback", "model only no keyword rules"],
        "LocalModel.rulesFallback(c)", "LocalModel.setRulesFallback(c, v)")
    add("freeWhereWidth", "i", 80, 320, 10, "Where to? box width (free layout)", ["free where width", "free maps width", "free where to width"],
        '(Prefs.freePos(c)["maps"]?.w?.takeIf { it > 0f } ?: 150f).toInt().coerceIn(80, 320)', 'Prefs.setFreeWidth(c, "maps", v.toFloat())')
    # --- the panel's live preview shrinking while scrolling (plain saved setting)
    add("previewMini", "b", 0, 0, 0, "Hide the live preview while I scroll down the settings", ["preview while scrolling", "live preview scroll", "preview shrink"],
        'Prefs.store(c).getBoolean("ui_preview_mini", true)', 'Prefs.store(c).edit().putBoolean("ui_preview_mini", v).apply()')
    # --- families from key lists
    for k, label in WIDGET_SIZE_PARTS:
        add("partSize." + k, "i", 50, 300, 10, "Text size: " + label, [clean(label) + " text size", clean(label) + " size"],
            'Prefs.partSize(c, "%s")' % k, 'Prefs.setPartSize(c, "%s", v)' % k)
    for g, label, short in PANEL_GROUPS:
        add("grpSize." + g, "i", 60, 220, 10, "Panel text size: " + label, ["panel " + short + " size", short + " text size", short + " size"],
            'Prefs.grpSize(c, "%s")' % g, 'Prefs.setGrpSize(c, "%s", v)' % g)
    for k, label in WIDGET_PARTS:
        add("partColor." + k, "c", 0, 0, 0, "Text colour: " + label, [clean(label) + " color"],
            'Prefs.partColor(c, "%s")' % k, 'Prefs.setPartColor(c, "%s", v)' % k)
    for g, label, short in PANEL_GROUPS:
        add("grpColor." + g, "c", 0, 0, 0, "Panel colour: " + label, ["panel " + short + " color", short + " color"],
            'Prefs.grpColor(c, "%s")' % g, 'Prefs.setGrpColor(c, "%s", v)' % g)
    for k, label in SHOW_ITEMS:
        add("showItem." + k, "b", 0, 0, 0, label,
            ["show " + clean(label)] + ([clean(label)] if len(clean(label).split()) > 1 else []),
            "Prefs.showItem(c, \"%s\")" % k, "Prefs.setShowItem(c, \"%s\", v)" % k)
    for k, label in HIDE_EMPTY_PARTS:
        add("hideEmpty." + k, "b", 0, 0, 0, "Hide " + label + " when the Inbox is empty", ["hide " + clean(label) + " when empty", "when empty hide " + clean(label)],
            'Prefs.hideWhenEmpty(c, "%s")' % k, 'Prefs.setHideWhenEmpty(c, "%s", v)' % k)
    for k, label in [("clock", "Clock circle"), ("weather", "Weather circle"), ("date", "Date circle"), ("maps", "Maps \"Where to?\" box"), ("dial", "Fast-dial strip")]:
        add("showPart." + k, "b", 0, 0, 0, label, [clean(label), clean(label) + " box"] if k != "maps" else ["where to box", "maps box", "where to box show"],
            'Prefs.show(c, "%s")' % k, 'Prefs.setShow(c, "%s", v)' % k)
    return E

def normalise(s):
    """SPEC tuples -> the same dict form as EXTRA, with the default Prefs getter and setter."""
    name, k, mn, mx, st, label, ph, inv = s
    cap = name[0].upper() + name[1:]
    kind = {"b": "b", "i": "i", "c": "c"}[k]
    return dict(id=name, kind=kind, min=mn, max=mx, step=st, label=label, phrases=ph, inverse=inv,
                get="Prefs.%s(c)" % name, set="Prefs.set%s(c, v)" % cap, choices=[])

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import scan_settings

def words_of(name):
    return " ".join(re.findall(r"[A-Z]?[a-z0-9]+|[A-Z]+(?![a-z])", name)).lower()

def setter_key(expr):
    m = re.match(r"(\w+)\.(set\w+)\(c(.*)\, v", expr)
    if not m:
        return expr
    lits = re.findall(r'"[^"]*"', m.group(3))
    return m.group(1) + "." + m.group(2) + "".join(lits)

def auto_entries(hand):
    """One entry for every control the scanner found on the Settings screen that no hand entry already sets."""
    covered = {setter_key(e["set"]) for e in hand}
    out, seen = [], set()
    for c in scan_settings.scan():
        if c["status"] != "ok" or not c.get("set"):
            continue
        key = setter_key(c["set"])
        if key in covered or key in seen:
            continue
        seen.add(key)
        fn = re.match(r"set(\w+)", key.split(".")[1]).group(1)
        ident = fn[0].lower() + fn[1:] + "".join("." + x for x in re.findall(r'"([^"]*)"', key))
        obj = key.split(".")[0]
        if obj != "Prefs":
            ident = obj[0].lower() + obj[1:] + "." + ident
        label = c["label"]
        generic = clean(label) in ("date", "mode", "weather mode", "font", "sizes shape", "text size", "weight", "from", "until", "speed", "clock")
        own = (words_of(fn)).replace("settings theme", "settings screen").replace(" fmt", " format")
        own = own.replace("settingstheme", "settings screen")
        if obj not in ("Prefs",) or generic:
            own = (words_of(obj) if obj not in ("Prefs",) else "") + " " + own
        if generic:
            label = " ".join(own.split()).capitalize()
        phrases = []
        for ph in ("" if generic else clean(label), own.strip(), (c["section"] and clean(c["section"]) + " " + clean(label)) or ""):
            if ph and ph not in phrases and not ph.startswith("$"):
                phrases.append(ph)
        kind = {"b": "b", "i": "i", "c": "c", "t": "t", "h": "h", "m": "m"}[c["kind"]]
        opts = c.get("options") or []
        e = dict(id="auto." + ident, kind=kind, min=c.get("min") or 0, max=c.get("max") or 0, step=1, label=label,
                 phrases=phrases, inverse=[], get=c["get"], set=c["set"], choices=[o[1] for o in opts],
                 values=[o[0] for o in opts], extra=c.get("extra") or [], section=c.get("section", ""))
        if kind == "i":
            e["min"], e["max"] = c["min"], c["max"]
            e["step"] = max(1, (c["max"] - c["min"]) // 20) if c["max"] > c["min"] else 1
        if kind == "m":
            e["min"], e["max"] = 0, 1439
        out.append(e)
    return out

# Extra ways people name the scanned controls (key = the id the generator gives them)
ALIASES = {
    "auto.sortMode": ["sort messages", "sort tiles", "sort order", "message order", "order messages"],
    "auto.scrollMode": ["how tiles scroll", "scroll", "pages or scroll"],
    "auto.clearMode": ["clear all button", "clear button", "clear all does"],
    "auto.boldMode": ["bold", "bold text", "font weight", "text weight"],
    "auto.fontFamily": ["font style", "font family"],
    "auto.textCase": ["capital letters", "uppercase", "lowercase"],
    "auto.clockFmt": ["clock format", "time format", "24 hour", "12 hour"],
    "auto.dateFmt": ["date format"],
    "auto.weather.unit": ["temperature unit", "degrees", "fahrenheit", "celsius", "weather degrees"],
    "auto.weather.mode": ["weather online", "weather from phone"],
    "auto.autoNightStart": ["night starts", "night start", "night begins", "dark theme time"],
    "auto.autoDayStart": ["day starts", "day start", "day begins", "light theme time"],
    "auto.autoNightTheme": ["night theme", "dark theme"],
    "auto.autoDayTheme": ["day theme", "light theme"],
    "auto.settingsTheme.size": ["settings text size", "settings screen text size", "settings letters size"],
    "auto.settingsTheme.font": ["settings font", "settings screen font"],
    "auto.settingsTheme.mode": ["settings dark mode", "settings light mode", "settings screen mode"],
    "auto.travelMode": ["travel mode", "how i travel", "walking", "driving", "cycling", "transit"],
    "auto.muteWords": ["mute words", "hide words", "blocked words", "words to mute"],
    "auto.vipNames": ["vip", "important people", "important names"],
    "auto.fav.home": ["home address", "my home", "home place"],
    "auto.fav.work": ["work address", "my work", "office address"],
    "auto.quietStart": ["quiet from", "quiet hours start", "quiet begins"],
    "auto.quietEnd": ["quiet until", "quiet hours end", "quiet ends"],
}

hand = [normalise(s) for s in SPEC] + extra_entries()
ALL = hand + auto_entries(hand)
for e in ALL:
    e["phrases"] = e["phrases"] + [a for a in ALIASES.get(e["id"], []) if a not in e["phrases"]]
# everyday descriptions (descriptions.tsv): a person who has never read the settings can still find one by describing it
_known = {e["id"] for e in ALL}
_dpath = os.path.join(HERE, "descriptions.tsv")
if os.path.exists(_dpath):
    for _line in open(_dpath, encoding="utf-8"):
        if not _line.strip() or _line.startswith("#"):
            continue
        _id, _ph = (_line.rstrip("\n").split("\t") + [""])[:2]
        assert _id in _known, "descriptions.tsv: no setting called %s" % _id
        for _e in ALL:
            if _e["id"] == _id:
                _e["phrases"] = _e["phrases"] + [x.strip() for x in _ph.split("|") if x.strip() and x.strip() not in _e["phrases"]]
# families: the same everyday wording for every part ("get rid of the mic", "stop showing the note")
for _e in ALL:
    if _e["id"].startswith(("showItem.", "showPart.")):
        _n = clean(_e["label"])
        if _n and len(_n.split()) >= 1 and _n != "back":
            for _w in ("get rid of the " + _n, "stop showing the " + _n, "bring back the " + _n):
                if _w not in _e["phrases"]:
                    _e["phrases"].append(_w)
    if _e["id"].startswith(("partColor.", "grpColor.")):
        _n = clean(_e["label"])
        _w = "colour of the " + _n
        if _w not in _e["phrases"]:
            _e["phrases"].append(_w)
for e in ALL:
    e.setdefault("values", []); e.setdefault("extra", []); e.setdefault("section", "")
# a phrase belongs to the first entry that has it (hand entries first, then families, then the scanned ones)
claimed = {}
for e in ALL:
    keep = []
    for ph in e["phrases"]:
        if claimed.setdefault(ph, e["id"]) == e["id"]:
            keep.append(ph)
    e["phrases"] = keep
ids = [e["id"] for e in ALL]
dupes = sorted({i for i in ids if ids.count(i) > 1})
assert not dupes, "duplicate ids: %s" % dupes

kinds = {"b": "BOOL", "i": "INT", "c": "COLOUR", "t": "TEXT", "h": "CHOICE", "m": "TIME"}
def esc(s): return s.replace("\\", "\\\\").replace('"', '\\"')
def qlist(xs): return "listOf(" + ", ".join('"%s"' % x.replace('"', '\\"') for x in xs) + ")"

out = []
out.append('''package com.example.notiftiles

import android.content.Context

/**
 * GENERATED by tools/helper/gen_settings.py. Do not edit by hand: change SPEC / EXTRA there and run the script again.
 * The settings the helper can change by name ("set the dial size to 50", "turn the panel border off", "make the accent red",
 * "make the inbox title colour blue", "shape rounded square", "temperature adjust 2").
 * Each one calls the same Prefs function the Settings screen calls, so the app behaves exactly as if you had used the screen.
 */
object HelperSettings {
    const val BOOL = 0
    const val INT = 1
    const val COLOUR = 2
    const val TEXT = 3
    const val CHOICE = 4
    const val TIME = 5

    class Entry(val id: String, val kind: Int, val min: Int, val max: Int, val step: Int, val label: String,
                val phrases: List<String>, val inverse: List<String>, val choices: List<String> = emptyList(),
                val section: String = "")

    val ENTRIES: List<Entry> = listOf(
''')
rows = []
for e in ALL:
    extra = (", choices = " + qlist(e["choices"])) if e["choices"] else ""
    if e["section"]:
        extra += ', section = "%s"' % esc(e["section"])
    rows.append('        Entry("%s", %s, %d, %d, %d, "%s", %s, %s%s)' % (
        e["id"], kinds[e["kind"]], e["min"], e["max"], e["step"], e["label"].replace('"', '\\"'),
        qlist(e["phrases"]), qlist(e["inverse"]), extra))
out.append(",\n".join(rows))
out.append('\n    )\n\n')

def block(fn, kind_set, ret, sig_extra=""):
    pass

numeric = [e for e in ALL if e["kind"] in ("i", "c", "h", "m")]
bools = [e for e in ALL if e["kind"] == "b"]
texts = [e for e in ALL if e["kind"] == "t"]

def with_extra(e, stmt):
    return "; ".join([stmt] + e["extra"])

def get_expr(e):
    if e["id"] == "tileRadius":
        return "Prefs.tileRadius(c).let { if (it >= 0) it else 16 }"
    if e["kind"] == "h" and e["values"]:
        return "%s.indexOf((%s).toString()).coerceAtLeast(0)" % (qlist(e["values"]), e["get"])
    return e["get"]

def set_stmt(e):
    if e["kind"] == "h" and e["values"]:
        return "%s.getOrNull(v)?.let { v -> %s }" % (qlist(e["values"]), with_extra(e, e["set"]))
    return with_extra(e, e["set"])

out.append('    fun getInt(c: Context, id: String): Int = when (id) {\n')
for e in numeric:
    out.append('        "%s" -> %s\n' % (esc(e["id"]), get_expr(e)))
out.append('        else -> 0\n    }\n\n')
out.append('    fun setInt(c: Context, id: String, v: Int) {\n        when (id) {\n')
for e in numeric:
    out.append('            "%s" -> { %s }\n' % (esc(e["id"]), set_stmt(e)))
out.append('            else -> {}\n        }\n    }\n\n')
out.append('    fun getBool(c: Context, id: String): Boolean = when (id) {\n')
for e in bools:
    out.append('        "%s" -> %s\n' % (esc(e["id"]), e["get"]))
out.append('        else -> false\n    }\n\n')
out.append('    fun setBool(c: Context, id: String, v: Boolean) {\n        when (id) {\n')
for e in bools:
    out.append('            "%s" -> { %s }\n' % (esc(e["id"]), with_extra(e, e["set"])))
out.append('            else -> {}\n        }\n    }\n\n')
out.append('    fun getText(c: Context, id: String): String = when (id) {\n')
for e in texts:
    out.append('        "%s" -> %s\n' % (esc(e["id"]), e["get"]))
out.append('        else -> ""\n    }\n\n')
out.append('    fun setText(c: Context, id: String, v: String) {\n        when (id) {\n')
for e in texts:
    out.append('            "%s" -> { %s }\n' % (esc(e["id"]), with_extra(e, e["set"])))
out.append('            else -> {}\n        }\n    }\n}\n')

path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "java", "com", "example", "notiftiles", "HelperSettings.kt")
open(path, "w", encoding="utf-8").write("".join(out))
print("wrote", os.path.normpath(path), len(ALL), "settings")

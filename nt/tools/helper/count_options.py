"""Counts what each screen can change and which of those the helper's code also changes.
For every screen file, every setter it calls (Prefs.setX, Weather.setX, ...) is an option. The option is KNOWN when any helper file
(HelperSettings, HelperActions, ItemCommand, PartCommand, ModelAgent, ModelExec, Helper, HelperControl, Understand, LayoutHelper, Teach, Router)
calls the same setter. This is a code check, not a phone test.   Run: python3 tools/helper/count_options.py [--md]"""
import os, re, sys
SRC = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "java", "com", "example", "notiftiles")
SCREENS = ["SettingsActivity", "EditMenuActivity", "ArrangeActivity", "MoveActivity", "EmojiPicker", "AnimPicker", "ColorPicker", "PicShortcut",
           "PinnedPic", "QuickActivity", "DialActivity", "DestinationActivity", "PanelActivity", "MainActivity", "Arrange"]
HELPER = ["HelperSettings", "HelperActions", "ItemCommand", "PartCommand", "ModelAgent", "ModelExec", "Helper", "HelperControl", "Understand",
          "LayoutHelper", "Teach", "Router", "Look", "Themes"]
def read(n):
    p = os.path.join(SRC, n + ".kt")
    return open(p, encoding="utf-8").read() if os.path.exists(p) else ""
SET = re.compile(r"\b([A-Z]\w+)\.(set\w+|reset\w*|clear\w*)\(")
helper_text = "\n".join(read(n) for n in HELPER)
helper_calls = {m.group(1) + "." + m.group(2) for m in SET.finditer(helper_text)} | {m.group(2) for m in SET.finditer(helper_text)}
def run():
    out = {}
    for n in SCREENS:
        t = read(n)
        if not t: continue
        t = re.sub(r"//[^\n]*", "", t)
        found = sorted({m.group(1) + "." + m.group(2) for m in SET.finditer(t)})
        out[n] = [(f, f in helper_calls or f.split(".")[1] in helper_calls) for f in found]
    return out
if __name__ == "__main__":
    res = run(); tk = tn = 0
    for n, rows in res.items():
        k = sum(1 for _, ok in rows if ok); tk += k; tn += len(rows) - k
        print("%-18s %3d options, helper code calls %3d, not found %3d" % (n, len(rows), k, len(rows) - k))
        if "--md" in sys.argv or "-v" in sys.argv:
            for f, ok in rows:
                if not ok: print("      NOT IN HELPER:", f)
    print("TOTAL %d options (setters), known %d, not found in helper code %d" % (tk + tn, tk, tn))

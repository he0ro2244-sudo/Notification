"""Reads app/src/main/java/com/example/notiftiles/SettingsActivity.kt and lists EVERY control the Settings screen builds
(switches, sliders, colour rows, text boxes, time rows), with the section it is in, its label, and the Prefs getter and setter it uses.

This is the complete map. gen_settings.py uses it so the helper can change every control the screen has, and so a new control
added to the screen is picked up on the next run instead of being forgotten.

Run alone for a report:   python3 tools/helper/scan_settings.py
"""
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, "..", "..", "app", "src", "main", "java", "com", "example", "notiftiles", "SettingsActivity.kt")

CONTROLS = ("toggleRaw", "seekRange", "seek", "toggle", "textPref", "multiLinePref", "timeRow", "swatchRow", "colorRow", "choiceRow",
            "placeField", "cityRow", "modeRow")
PKG = os.path.join(HERE, "..", "..", "app", "src", "main", "java", "com", "example", "notiftiles")
OBJ = r"(?:Prefs|Weather|Notes|Recorder|SettingsTheme|Look|Alive)"

# What is safe to copy into generated code. Anything else is reported, never guessed.
GETTER_RE = re.compile(r'^(?P<obj>%s)\.(?P<fn>\w+)\(this(?P<args>(?:,\s*"[^"]*")*)\)(?P<cmp>\s*(?:==|!=|>=|<=|>|<)\s*-?\d+)?(?P<str>\.toString\(\))?$' % OBJ)
SETTER_RE = re.compile(r'^(?P<obj>%s)\.(?P<fn>set\w+)\(this(?P<args>(?:,\s*"[^"]*")*),\s*(?P<val>.+)\)$' % OBJ)
VALUE_OK = (
    re.compile(r"^it$"),
    re.compile(r"^it\.toInt\(\)$"),
    re.compile(r"^if \(it\) -?\d+ else -?\d+$"),
    re.compile(r"^it\s*[-+*/]\s*\d+$"),
)


def skip_string(s, i):
    """s[i] is a quote. Returns the index just after the closing quote."""
    q = s[i]
    if q == "'":
        j = i + 1
        while j < len(s) and s[j] != "'":
            j += 2 if s[j] == "\\" else 1
        return j + 1
    if s.startswith('"""', i):
        j = s.find('"""', i + 3)
        return len(s) if j < 0 else j + 3
    j = i + 1
    while j < len(s):
        if s[j] == "\\":
            j += 2
            continue
        if s[j] == '"':
            return j + 1
        j += 1
    return j


def balanced(s, i, open_c, close_c):
    """s[i] == open_c. Returns the index of the matching close_c (strings are skipped), or -1."""
    depth = 0
    j = i
    while j < len(s):
        c = s[j]
        if c in "\"'":
            j = skip_string(s, j)
            continue
        if s.startswith("//", j):
            j = s.find("\n", j)
            if j < 0:
                return -1
            continue
        if c == open_c:
            depth += 1
        elif c == close_c:
            depth -= 1
            if depth == 0:
                return j
        j += 1
    return -1


def split_top(s, seps):
    """Split on any char in seps at nesting depth 0 (strings and brackets respected)."""
    out, cur, depth, j = [], [], 0, 0
    while j < len(s):
        c = s[j]
        if c in "\"'":
            k = skip_string(s, j)
            cur.append(s[j:k])
            j = k
            continue
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
        if depth == 0 and c in seps:
            out.append("".join(cur).strip())
            cur = []
        else:
            cur.append(c)
        j += 1
    tail = "".join(cur).strip()
    if tail:
        out.append(tail)
    return [x for x in out if x]


def literal(arg):
    m = re.match(r'^"((?:[^"\\]|\\.)*)"$', arg.strip())
    if not m or "$" in m.group(1):
        return None
    return m.group(1).replace('\\"', '"').replace("\\n", " ").replace("\\\\", "\\")


def lines_index(text):
    starts = [0]
    for m in re.finditer("\n", text):
        starts.append(m.end())
    return starts


def line_of(starts, pos):
    lo, hi = 0, len(starts) - 1
    while lo < hi:
        mid = (lo + hi + 1) // 2
        if starts[mid] <= pos:
            lo = mid
        else:
            hi = mid - 1
    return lo + 1


def kotlin_consts():
    """const val NAME = 3 anywhere in the app, so a choice such as SettingsTheme.MODE_DARK.toString() has its value."""
    out = {}
    for fn in sorted(os.listdir(PKG)):
        if fn.endswith(".kt"):
            for m in re.finditer(r"const\s+val\s+(\w+)\s*(?::\s*\w+)?\s*=\s*(-?\d+)\b", open(os.path.join(PKG, fn), encoding="utf-8").read()):
                out.setdefault(m.group(1), m.group(2))
    return out


def theme_names():
    """Names of the ready-made themes, in order (Themes.LIST). A choice by index."""
    txt = open(os.path.join(PKG, "Themes.kt"), encoding="utf-8").read()
    m = re.search(r"val\s+LIST\s*=\s*listOf\(", txt)
    if not m:
        return []
    e = balanced(txt, m.end() - 1, "(", ")")
    return re.findall(r'(?<![\w.])Theme\(\s*"([^"]+)"', txt[m.end(): e])


def kotlin_lists():
    """Every  val NAME = listOf("value" to "Label", ...)  in the app, so choice rows can show their options by name."""
    out = {}
    for fn in sorted(os.listdir(PKG)):
        if not fn.endswith(".kt"):
            continue
        txt = open(os.path.join(PKG, fn), encoding="utf-8").read()
        for m in re.finditer(r"val\s+(\w+)\s*(?::[^=\n]+)?=\s*listOf\(", txt):
            e = balanced(txt, m.end() - 1, "(", ")")
            if e < 0:
                continue
            body = txt[m.end(): e]
            pairs = re.findall(r'"((?:[^"\\]|\\.)*)"\s+to\s+"((?:[^"\\]|\\.)*)"', body)
            if pairs and len(split_top(body, ",")) == len(pairs):
                out.setdefault(m.group(1), [(a.replace("\\n", "\n"), b) for a, b in pairs])
    return out


PAIR_RE = r'(?:"((?:[^"\\]|\\.)*)"|(?:\w+\.)?(\w+)\.toString\(\))\s+to\s+"((?:[^"\\]|\\.)*)"'


def resolve_options(expr, lists):
    """The (value, label) pairs of a choice row, or None when they are built while the app runs."""
    expr = expr.strip()
    if re.match(r"^Themes\.LIST\.mapIndexed\s*\{[^}]*\}$", expr) or expr == "names":
        names = theme_names()
        return [(str(i), n) for i, n in enumerate(names)] or None
    m = re.match(r"^(?:\w+\.)?(\w+)\.mapIndexed\s*\{\s*i\s*,\s*p\s*->\s*i\.toString\(\)\s+to\s+p\.second\s*\}$", expr)
    if m and m.group(1) in lists:
        return [(str(i), b) for i, (a, b) in enumerate(lists[m.group(1)])]
    parts = split_top(expr, "+")
    out = []
    for part in parts:
        part = part.strip()
        if part.startswith("listOf("):
            e = balanced(part, 6, "(", ")")
            body = part[7:e]
            consts = kotlin_consts()
            pairs = []
            for a, const, b in re.findall(PAIR_RE, body):
                if a == "" and const:
                    if const not in consts:
                        return None
                    a = consts[const]
                pairs.append((a, b))
            if not pairs or len(split_top(body, ",")) != len(pairs):
                return None
            out += pairs
        else:
            name = part.split(".")[-1]
            if name not in lists:
                return None
            out += lists[name]
    return out or None


SAFE_EXTRA = re.compile(r'^(?P<obj>Prefs|Extras|Weather|Notes|Recorder|SettingsTheme)\.(?P<fn>\w+)\((?:this)(?P<args>(?:,\s*(?:-?\d+|"[^"]*"|true|false))*)\)$')


def extra_statements(lambda_body, setter_text):
    """Other plain calls the screen makes when the control changes (for example Extras.tick(this)): the helper makes them too."""
    out = []
    for stmt in split_top(lambda_body or "", ";\n"):
        stmt = stmt.strip()
        if stmt == setter_text:
            continue
        m = SAFE_EXTRA.match(stmt)
        if m:
            out.append("%s.%s(c%s)" % (m.group("obj"), m.group("fn"), m.group("args")))
    return out


class Found:
    """A regex match plus the statement text it came from (re.Match cannot take new attributes)."""
    def __init__(self, m, text):
        self.m, self.text = m, text

    def group(self, *a):
        return self.m.group(*a)


def first_setter(lambda_body):
    """First statement of a { ... } body that is a clean Obj.setX(this, "args", <value of it>)."""
    for stmt in split_top(lambda_body, ";\n"):
        m = SETTER_RE.match(stmt.strip())
        if m and any(p.match(m.group("val").strip()) for p in VALUE_OK):
            return Found(m, stmt.strip())
    return None


def parse_getter(expr):
    m = GETTER_RE.match(expr.strip())
    return m


def scan(path=SRC):
    text = open(path, encoding="utf-8").read()
    starts = lines_index(text)
    sections = [(m.start(), literal(text[m.end() - 1: m.end() + 120].split(")")[0].split(",")[0]) or m.group(1))
                for m in re.finditer(r'\bsection\(\s*"((?:[^"\\]|\\.)*)"', text)]
    titles = [(m.start(), m.group(1)) for m in re.finditer(r'\btitle\(\s*"((?:[^"\\]|\\.)*)"', text)]
    hints = [(m.start(), m.group(1)) for m in re.finditer(r'\bhint\(\s*"((?:[^"\\]|\\.)*)"', text)]
    lists = kotlin_lists()

    def nearest(lst, pos):
        best = ""
        for p, name in lst:
            if p < pos:
                best = name
            else:
                break
        return best

    out = []
    call_re = re.compile(r"(?<![\w.])(%s)\(" % "|".join(CONTROLS))
    for m in call_re.finditer(text):
        name = m.group(1)
        before = text[max(0, m.start() - 12): m.start()]
        if re.search(r"fun\s+$", before):
            continue  # the function definition itself
        if re.search(r"fun\s+(?:toggle|seek)\([^\n]*\)\s*:\s*View\s*=\s*$", text[max(0, m.start() - 200): m.start()]):
            continue  # the short forms toggle(...) and seek(...) call the long ones; only their callers are controls
        open_i = m.end() - 1
        close_i = balanced(text, open_i, "(", ")")
        if close_i < 0:
            continue
        args = split_top(text[open_i + 1: close_i], ",")
        k = close_i + 1
        while k < len(text) and text[k] in " \t":
            k += 1
        body = None
        if k < len(text) and text[k] == "{":
            e = balanced(text, k, "{", "}")
            if e > 0:
                body = text[k + 1: e]
        rec = dict(call=name, line=line_of(starts, m.start()), section=nearest(sections, m.start()),
                   label=None, kind=None, get=None, set=None, min=None, max=None, args_raw=args, status="manual", why="",
                   context="", options=None, int_values=False, getter_raw=getter_arg_text(args, name))
        if name in ("swatchRow", "choiceRow"):
            # No label of its own: the title above it, or a short hint line between the title and the row ("Night theme")
            t_pos = max([p for p, _ in titles if p < m.start()] or [0])
            near_hint = [h for p, h in hints if t_pos < p < m.start() and len(h) <= 48 and "." not in h]
            rec["label"] = near_hint[-1] if near_hint else nearest(titles, m.start())
            rec["context"] = nearest(titles, m.start())
        elif args:
            rec["label"] = literal(args[0])

        # ---- find getter and setter and the kind
        getter_arg = None
        setter = None
        if name == "toggle" and len(args) == 2 and literal(args[1]) is not None:
            key = literal(args[1])
            rec.update(kind="b", get='Prefs.show(c, "%s")' % key, set='Prefs.setShow(c, "%s", v)' % key)
            rec["status"] = "ok" if rec["label"] else "dynamic"
            rec["why"] = "" if rec["label"] else "label is built in code"
            out.append(rec)
            continue
        if name == "toggleRaw" and len(args) >= 2:
            rec["kind"], getter_arg = "b", args[1]
            setter = first_setter(body) if body else None
        elif name == "seekRange" and len(args) >= 5:
            rec["kind"], getter_arg = "i", args[1]
            rec["min"], rec["max"] = args[2], args[3]
            setter = first_setter(body) if body else None
        elif name == "seek" and len(args) >= 2:
            rec["kind"], getter_arg = "i", args[1]
            rec["min"], rec["max"] = "0", "100"
            setter = first_setter(body) if body else None
        elif name == "textPref" and len(args) >= 2:
            rec["kind"], getter_arg = "t", args[1]
            setter = first_setter(body) if body else None
        elif name == "timeRow" and len(args) >= 2:
            rec["kind"], getter_arg = "m", args[1]
            setter = first_setter(body) if body else None
        elif name in ("swatchRow", "colorRow") and len(args) >= 2:
            rec["kind"], getter_arg = "c", args[1]
            setter = first_setter(body) if body else None
        elif name == "multiLinePref" and len(args) >= 2:
            rec["kind"], getter_arg = "t", args[1]
            setter = first_setter(body) if body else None
        elif name == "choiceRow" and len(args) >= 2:
            rec["kind"], getter_arg = "h", args[1]
            setter = first_setter(body) if body else None
            opts = resolve_options(args[0], lists)
            rec["options"] = opts
        elif name == "placeField" and len(args) == 2 and literal(args[1]) is not None:
            # Home / Work address: plain text kept under a key
            key = literal(args[1])
            rec.update(kind="t", get='Prefs.fav(c, "%s")' % key, set='Prefs.setFav(c, "%s", v)' % key, status="ok")
            out.append(rec)
            continue
        elif name == "modeRow":
            # Travel mode buttons (Drive, Walk, Bike, Transit)
            rec.update(kind="h", label="Travel mode", options=lists.get("MODES"), int_values=False,
                       get="Prefs.travelMode(c)", set="Prefs.setTravelMode(c, v)",
                       status="ok" if lists.get("MODES") else "manual", why="" if lists.get("MODES") else "MODES not found")
            out.append(rec)
            continue
        elif name in ("placeField", "cityRow"):
            rec["kind"] = "special"
            rec["status"], rec["why"] = "special", "needs a place search, not a plain value"
            out.append(rec)
            continue

        g = parse_getter(getter_arg) if getter_arg else None
        derived = False
        if g is None and rec["kind"] == "h" and setter is not None and rec["label"] is not None:
            # A choice whose current value is worked out in the screen ("nearest of 85, 100, ..."): read the plain getter instead
            fn = setter.group("fn")[3:]
            g = parse_getter("%s.%s(this%s)" % (setter.group("obj"), fn[:1].lower() + fn[1:], setter.group("args")))
            derived = g is not None
        if rec["label"] is None:
            rec["status"], rec["why"] = "dynamic", "label is built in code (a loop or a template)"
        elif g is None:
            rec["why"] = "the current value is not a plain Prefs call: %s" % (getter_arg or "?")
        elif setter is None:
            rec["why"] = "the change is not a plain Prefs.setX(this, it) call"
        elif setter.group("args").strip() != g.group("args").strip():
            rec["why"] = "getter and setter take different arguments"
        else:
            args_txt = g.group("args")
            val = setter.group("val").strip()
            rec["get"] = "%s.%s(c%s)%s" % (g.group("obj"), g.group("fn"), args_txt, g.group("cmp") or "")
            rec["getter_raw"] = getter_arg
            rec["set"] = "%s.%s(c%s, %s)" % (setter.group("obj"), setter.group("fn"), args_txt, re.sub(r"\bit\b", "v", val))
            rec["status"] = "ok"
            rec["extra"] = extra_statements(body, getattr(setter, "text", ""))
        if rec["status"] == "ok" and rec["kind"] == "h":
            if not rec.get("options"):
                rec["status"], rec["why"] = "manual", "the options are built while the app runs: %s" % args[0][:60]
            else:
                rec["int_values"] = bool(g and g.group("str")) or setter.group("val").strip().endswith("toInt()")
                rec["derived_getter"] = derived
                if g and g.group("str"):
                    rec["get"] = rec["get"].rstrip()
                    rec["get"] = re.sub(r"\.toString\(\)$", "", rec["get"])
        if rec["status"] == "ok" and rec["kind"] == "i":
            lo = rec["min"].strip()
            hi = rec["max"].strip()
            if not (re.match(r"^-?\d+$", lo) and re.match(r"^-?\d+$", hi)):
                rec["status"], rec["why"] = "manual", "range is not two plain numbers: %s..%s" % (lo, hi)
        out.append(rec)
    return out


def getter_arg_text(args, name):
    """The raw 'current value' text of a control: used to recognise controls that are handled by hand."""
    if name == "toggle" and len(args) == 2:
        return "toggle:" + args[1]
    return args[1] if len(args) >= 2 else (args[0] if args else "")


def setter_key(set_expr):
    """'Prefs.setPartSize(c, "title", v)' -> 'Prefs.setPartSize("title")'. Two entries with the same key change the same thing."""
    m = re.match(r'^(\w+)\.(set\w+)\(c((?:,\s*"[^"]*")*),', set_expr.strip())
    if not m:
        return None
    return "%s.%s(%s)" % (m.group(1), m.group(2), ",".join(re.findall(r'"([^"]*)"', m.group(3))))


def main():
    controls = scan()
    by = {}
    for c in controls:
        by[c["status"]] = by.get(c["status"], 0) + 1
    print("Controls on the Settings screen (call sites in SettingsActivity.kt): %d" % len(controls))
    for k in ("ok", "dynamic", "manual"):
        print("  %-8s %d" % (k, by.get(k, 0)))
    secs = {}
    for c in controls:
        secs.setdefault(c["section"] or "(none)", []).append(c)
    print("Sections with controls: %d" % len(secs))
    if "--json" in sys.argv:
        slim = [{k: v for k, v in c.items() if k != "args_raw"} for c in controls]
        json.dump(slim, open(os.path.join(HERE, "screen_controls.json"), "w", encoding="utf-8"), indent=1, ensure_ascii=False)
        print("wrote screen_controls.json")
    for c in controls:
        if c["status"] != "ok":
            print("  line %-5d %-9s %-8s %-40s %s" % (c["line"], c["call"], c["status"], (c["label"] or "")[:40], c["why"]))


if __name__ == "__main__":
    main()

"""Fails (exit 1) when the helper's list is out of step with the app:
  1. every Obj.fn(...) the generated HelperSettings.kt calls must exist in the app with that many arguments,
  2. every control on the Settings screen must be in the helper's list (by the function it sets) or in handled_elsewhere.tsv.
Run:  python3 tools/helper/check_settings.py"""
import os, re, sys
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import scan_settings
SRC = os.path.join(HERE, "..", "..", "app", "src", "main", "java", "com", "example", "notiftiles")
gen = open(os.path.join(SRC, "HelperSettings.kt"), encoding="utf-8").read()

def split_args(s):
    out, depth, cur, q = [], 0, "", False
    for ch in s:
        if ch == '"': q = not q
        if not q:
            if ch in "([{": depth += 1
            if ch in ")]}": depth -= 1
            if ch == "," and depth == 0:
                out.append(cur); cur = ""; continue
        cur += ch
    if cur.strip(): out.append(cur)
    return out

def funs(obj):
    path = os.path.join(SRC, obj + ".kt")
    if not os.path.exists(path):
        for f in os.listdir(SRC):
            t = open(os.path.join(SRC, f), encoding="utf-8").read()
            if re.search(r"\bobject %s\b" % obj, t):
                path = os.path.join(SRC, f); break
    t = open(path, encoding="utf-8").read()
    m = re.search(r"\bobject %s\b" % obj, t)
    body = t[m.start():] if m else t
    res = {}
    for fm in re.finditer(r"\bfun\s+(?:\w+\.)?(\w+)\s*\(", body):
        i = fm.end(); depth = 1; j = i
        while depth and j < len(body):
            depth += {"(": 1, ")": -1}.get(body[j], 0); j += 1
        params = split_args(body[i:j - 1])
        req = len([p for p in params if "=" not in p])
        res.setdefault(fm.group(1), []).append((req, len(params)))
    return res

problems, cache = [], {}
for m in re.finditer(r"\b(Prefs|Weather|Notes|Recorder|SettingsTheme|Look|Alive|Extras|LocalModel)\.(\w+)\(", gen):
    obj, fn = m.group(1), m.group(2)
    i = m.end(); depth = 1; j = i
    while depth and j < len(gen):
        depth += {"(": 1, ")": -1}.get(gen[j], 0); j += 1
    n = len(split_args(gen[i:j - 1]))
    cache.setdefault(obj, funs(obj))
    sigs = cache[obj].get(fn)
    if not sigs:
        problems.append("%s.%s does not exist" % (obj, fn))
    elif not any(lo <= n <= hi for lo, hi in sigs):
        problems.append("%s.%s called with %d args, app has %s" % (obj, fn, n, sigs))
for p in sorted(set(problems)): print("SIGNATURE:", p)

allow = set()
al = os.path.join(HERE, "handled_elsewhere.tsv")
if os.path.exists(al):
    for line in open(al, encoding="utf-8"):
        if line.strip() and not line.startswith("#"): allow.add(line.split("\t")[0].strip())
missing = []
for c in scan_settings.scan():
    if c["status"] == "ok" and c.get("set"):
        fn = re.search(r"\.(set\w+)\(", c["set"]).group(1)
        if fn not in gen and ("line %d" % c["line"]) not in allow and c["label"] not in allow:
            missing.append(c)
    elif c["status"] != "ok" and ("line %d" % c["line"]) not in allow and c["label"] not in allow:
        missing.append(c)
for c in missing:
    print("NOT COVERED: line %d %s '%s' (%s)" % (c["line"], c["call"], c["label"], c["why"] or c["status"]))
print("%d signature problems, %d screen controls not covered" % (len(set(problems)), len(missing)))
sys.exit(1 if problems or missing else 0)

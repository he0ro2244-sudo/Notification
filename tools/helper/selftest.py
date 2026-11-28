"""A Python copy of HelperControl's matching (exact phrase, then the ranking model), run over tests/helper/control.tsv:
    sentence <TAB> expected entry id   (or "ASK" for a follow-up question, "NONE" for not mine)
It measures which setting is picked, not the value. The copy may differ from the Kotlin: it is a guide, not proof.
Run:  python3 tools/helper/selftest.py"""
import math, os, re, sys
HERE = os.path.dirname(os.path.abspath(__file__))
KT = open(os.path.join(HERE, "..", "..", "app/src/main/java/com/example/notiftiles/HelperSettings.kt"), encoding="utf-8").read()

def strs(s): return re.findall(r'"((?:[^"\\]|\\.)*)"', s)
ENT = []
for m in re.finditer(r'^\s+Entry\("([^"]+)", (\w+), (-?\d+), (-?\d+), (-?\d+), "((?:[^"\\]|\\.)*)", listOf\(([^\n]*?)\), listOf\(([^\n]*?)\)(?:, choices = listOf\(([^\n]*?)\))?(?:, section = "((?:[^"\\]|\\.)*)")?\)', KT, re.M):
    ENT.append(dict(id=m.group(1), kind=m.group(2), label=m.group(6), phrases=strs(m.group(7)), inverse=strs(m.group(8)),
                    choices=strs(m.group(9) or ""), section=m.group(10) or ""))
assert len(ENT) > 200, len(ENT)

SYN = {"rounder": "round", "roundest": "round", "roundish": "round", "roundness": "round", "spacing": "gap","space": "gap","spaces": "gap","margin": "gap","margins": "gap","padding": "gap","distance": "gap","gaps": "gap","scale": "size","dimension": "size","dimensions": "size","magnitude": "size","card": "tile","cards": "tile","bubble": "tile","bubbles": "tile","msg": "message","msgs": "message","notification": "message","notifications": "message","notif": "message","notifs": "message","alert": "message","alerts": "message","sms": "message","chat": "message","chats": "message","typeface": "font","fonts": "font","lettering": "font","visible": "show","appear": "show","display": "show","reveal": "show","unhide": "show","vanish": "hide","conceal": "hide","invisible": "hide","disappear": "hide","dials": "dial","speeddial": "dial","shortcuts": "shortcut","launcher": "shortcut","bar": "strip","strip": "strip","row": "strip","theme": "theme","themes": "theme","skin": "theme","skins": "theme","dark": "night","night": "night","evening": "night","bright": "day","sunny": "day","morning": "day","temp": "temperature","temperature": "temperature","degrees": "temperature","degree": "temperature","forecast": "weather","tap": "tap","touch": "tap","press": "tap","click": "tap","animation": "animation","animations": "animation","animate": "animation","motion": "animation","movement": "animation","transition": "animation","transitions": "animation", "colour": "color", "colours": "color", "colors": "color", "centre": "center", "microphone": "mic", "transparency": "transparent",
       "letter": "text", "letters": "text", "writing": "text", "fahrenheit": "f", "celsius": "c", "centigrade": "c",
       "hr": "hour", "hrs": "hour", "hours": "hour", "shade": "shadow", "shading": "shadow", "bg": "background", "backdrop": "background",
       "backdrops": "background", "cog": "gear"}
def norm(w):
    s = SYN.get(w.lower(), w.lower())
    if len(s) > 3 and s.endswith("s") and not s.endswith("ss"): s = s[:-1]
    return s
def tokens(t): return [norm(x) for x in re.findall(r"[a-z0-9]+", t.lower())]
def near(a, b):
    if a == b: return True
    if len(a) == len(b) and len(a) >= 4:
        d = [i for i in range(len(a)) if a[i] != b[i]]
        if len(d) == 2 and d[1] == d[0] + 1 and a[d[0]] == b[d[1]] and a[d[1]] == b[d[0]]: return True
    mx = 2 if len(a) >= 8 else 1 if len(a) >= 4 else 0
    if mx == 0 or abs(len(a) - len(b)) > mx: return False
    D = [[0] * (len(b) + 1) for _ in range(len(a) + 1)]
    for i in range(len(a) + 1): D[i][0] = i
    for j in range(len(b) + 1): D[0][j] = j
    for i in range(1, len(a) + 1):
        for j in range(1, len(b) + 1):
            D[i][j] = min(D[i-1][j] + 1, D[i][j-1] + 1, D[i-1][j-1] + (a[i-1] != b[j-1]))
    return D[-1][-1] <= mx
def phrase_in(sent, p): return all(has(sent, t) for t in tokens(p))
NOISE = set("the a an of to and or in my me i it is for with this that set make change turn please on off can you want should be at when so now from will adjust modify switch put get give let need would could like kindly about how what do does use using wish prefer rather go edit alter update fix tweak have has lets im ive id are was there also".split())
def name_tokens(e): return {t for t in tokens(e["label"]) + [x for p in e["phrases"] for x in tokens(p)] + tokens(e["section"]) if len(t) > 1 and t not in NOISE}
def choice_tokens(e): return {t for c in e["choices"] for t in tokens(c) if t and t not in NOISE}
df = {}
for e in ENT:
    for t in name_tokens(e) | choice_tokens(e): df[t] = df.get(t, 0) + 1
IDF = {t: math.log(1 + len(ENT) / n) for t, n in df.items()}
def swapped(a, b):
    if len(a) != len(b): return False
    d = [i for i in range(len(a)) if a[i] != b[i]]
    return len(d) == 2 and d[1] == d[0] + 1 and a[d[0]] == b[d[1]] and a[d[1]] == b[d[0]]
VOCAB = set()
def has(words, t): return any(s == t or (s not in VOCAB and len(s) >= 4 and len(t) >= 4 and s[0] == t[0] and near(s, t)) or (len(s) >= 5 and len(t) >= 5 and s not in VOCAB and near(s, t)) or (len(t) == 4 and swapped(s, t)) or (len(s) >= 9 and len(t) >= 9 and s not in VOCAB and s[:7] == t[:7]) or (len(s) >= 4 and len(t) >= 6 and s not in VOCAB and t.startswith(s)) or (len(s) >= 4 and s not in VOCAB and re.sub(r'(.)\1+', r'\1', s) == re.sub(r'(.)\1+', r'\1', t)) for s in words)
UP = set("bigger larger more increase up wider taller raise higher grow enlarge longer greater boost stronger thicker heavier huge large extra expand fatter deeper smaller less decrease down lower shrink reduce narrower shorter tiny fewer thinner slimmer tighter little cut weaker lighter thin compact squeeze fainter".split())
def names(e):
    """Each way of naming a setting (its label, each phrase, section + label) as a set of meaningful words."""
    out = []
    for p in [e["label"]] + e["phrases"] + ([e["section"] + " " + e["label"]] if e["section"] else []):
        s = {x for x in tokens(p) if len(x) > 1 and x not in NOISE}
        if s and s not in out: out.append(s)
    return out
for e in ENT: e["_names"] = names(e)
df = {}
for e in ENT:
    for t_ in set().union(*e["_names"], choice_tokens(e)) if e["_names"] else set(): df[t_] = df.get(t_, 0) + 1
IDF = {t_: math.log(1 + len(ENT) / n) for t_, n in df.items()}
VOCAB.update(IDF)
def rank(sent):
    words = [w for w in sent if w not in NOISE]
    if any(w in UP for w in words): words = words + ["size"]
    has_value = any(w.isdigit() or w in UP or w in "yes no enable disable red green blue black white yellow orange pink purple grey gray".split() for w in words)
    out = []
    for e in ENT:
        via = sum(IDF.get(t_, 1) * 0.6 for t_ in choice_tokens(e) if has(words, t_)) if e["kind"] == "CHOICE" else 0
        best = None
        for nm in e["_names"]:
            total = sum(IDF.get(t_, 1) for t_ in nm)
            got = sum(IDF.get(t_, 1) for t_ in nm if has(words, t_))
            cov = min(1.0, (got + via) / total)
            sc = (got + via) * (0.4 + cov)
            if via == 0 and sum(1 for x in nm if has(words, x)) < 0.6 * len(nm): continue
            if len(nm) == 1 and via == 0 and not has_value: continue
            if got + via > 0 and (best is None or sc > best[1]): best = (e, sc, cov)
        if best: out.append(best)
    return sorted(out, key=lambda x: -x[1])
def pick(text):
    sent = tokens(text); best = None
    want_time = bool(re.search(r"\b\d{1,2}(:\d{2})?\s*(am|pm)\b|\b\d{1,2}:\d{2}\b", text, re.I))
    for e in ENT:
        for p in e["phrases"] + e["inverse"]:
            n = len(set(tokens(p)))
            if phrase_in(sent, p) and (best is None or n > best[1] or (want_time and n == best[1] and e["kind"] == "TIME" and best[0]["kind"] != "TIME")): best = (e, n)
    if best: return best[0]["id"]
    r = rank(sent)
    if not r or r[0][2] < 0.6 or r[0][1] < 2.2: return "NONE"
    close = {x[0]["id"] for x in r if x[1] >= r[0][1] * 0.8 and x[2] >= 0.5}
    return "ASK" if len(close) > 1 else r[0][0]["id"]

if __name__ == "__main__":
    ok = tot = 0
    for line in open(os.path.join(HERE, "..", "..", "tests/helper/control.tsv"), encoding="utf-8"):
        if not line.strip() or line.startswith("#"): continue
        said, want = line.rstrip("\n").split("\t")[:2]
        got = pick(said); tot += 1
        good = got == want or (want.endswith("*") and got.startswith(want[:-1]))
        ok += good
        if not good: print("MISS  %-55s wanted %-28s got %s" % (said, want, got))
    print("%d / %d picked the right setting" % (ok, tot))

import os, re, xml.etree.ElementTree as ET
AND = "{http://schemas.android.com/apk/res/android}"
layout_dir = "app/src/main/res/layout"
id2tag = {}
for fn in sorted(os.listdir(layout_dir)):
    if not fn.endswith(".xml"):
        continue
    try:
        tree = ET.parse(os.path.join(layout_dir, fn))
    except Exception as e:
        print("PARSE FAIL", fn, e); continue
    for el in tree.iter():
        i = el.get(AND + "id")
        if i:
            id2tag.setdefault(i.replace("@+id/", "").replace("@id/", ""), []).append(el.tag)
src = []
for dp, _, fs in os.walk("app/src/main/java"):
    src += [os.path.join(dp, f) for f in fs if f.endswith((".kt", ".java"))]
SUPER = {"View": {"View"}, "TextView": {"View", "TextView"}}
bad = []
for p in src:
    txt = open(p, encoding="utf-8", errors="replace").read()
    fields = {}
    for m in re.finditer(r"lateinit\s+var\s+(\w+)\s*:\s*([\w.]+)", txt):
        fields[m.group(1)] = m.group(2)
    for m in re.finditer(r"(\w+)\s*=\s*findViewById(?:<\s*([\w.]+)\s*>)?\s*\(\s*R\.id\.(\w+)\s*\)", txt):
        var, explicit, rid = m.group(1), m.group(2), m.group(3)
        declared = explicit or fields.get(var)
        if not declared:
            continue
        if rid not in id2tag:
            bad.append((p, rid, declared, "MISSING_ID")); continue
        want = declared.split(".")[-1]
        tags = [t.split(".")[-1] for t in id2tag[rid]]
        ok = any(t == want for t in tags)
        if not ok and want not in ("View",):
            ok = any(t == "View" for t in tags) and want in ("TextView",)
        if not ok:
            bad.append((p, rid, declared, str(tags)))
print("== field/findViewById vs layout tag ==")
for b in bad:
    print(f"{b[0]} R.id.{b[1]} declared<{b[2]}> layout={b[3]}")
print("total", len(bad))
# lateinit fields never assigned
print()
print("== lateinit fields ==")
for p in src:
    txt = open(p, encoding="utf-8", errors="replace").read()
    for m in re.finditer(r"lateinit\s+var\s+(\w+)\s*:\s*([\w.]+)", txt):
        print(f"{os.path.basename(p)}: {m.group(1)}: {m.group(2)}")

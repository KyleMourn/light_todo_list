import os, re, xml.etree.ElementTree as ET, json, zipfile

AND = "{http://schemas.android.com/apk/res/android}"
root_dir = "app/src/main"
layout_dir = os.path.join(root_dir, "res", "layout")

# 1) layouts: id -> tag, and file
id2tag = {}
tag_files = {}
for fn in sorted(os.listdir(layout_dir)):
    if not fn.endswith(".xml"):
        continue
    p = os.path.join(layout_dir, fn)
    try:
        tree = ET.parse(p)
    except Exception as e:
        print("PARSE FAIL", fn, e)
        continue
    for el in tree.iter():
        tag = el.tag
        tag_files.setdefault(tag, fn)
        i = el.get(AND + "id")
        if i:
            i = i.replace("@+id/", "").replace("@id/", "")
            id2tag.setdefault(i, []).append(tag)

# ids declared in values
for d in ("values", "values-night"):
    vd = os.path.join(root_dir, "res", d)
    if not os.path.isdir(vd):
        continue
    for fn in os.listdir(vd):
        if not fn.endswith(".xml"):
            continue
        try:
            tree = ET.parse(os.path.join(vd, fn))
        except Exception:
            continue
        for el in tree.iter():
            if el.tag == "item" and el.get("type") == "id" and el.get("name"):
                id2tag.setdefault(el.get("name"), []).append("<values:id>")

# 2) kotlin sources: findViewById with explicit generic + R.id usage
src_files = []
for dirpath, _, files in os.walk("app/src/main/java"):
    for f in files:
        if f.endswith((".kt", ".java")):
            src_files.append(os.path.join(dirpath, f))

custom_classes = {}   # simple name -> fqn
for p in src_files:
    txt = open(p, encoding="utf-8", errors="replace").read()
    pkg = re.search(r"^package\s+([\w.]+)", txt, re.M)
    pkg = pkg.group(1) if pkg else ""
    for m in re.finditer(r"^(?:abstract\s+|open\s+|internal\s+|private\s+|public\s+)*class\s+(\w+)", txt, re.M):
        custom_classes[m.group(1)] = pkg + "." + m.group(1) if pkg else m.group(1)

re_find_typed = re.compile(r"findViewById<\s*([\w.]+)\s*>\s*\(\s*R\.id\.(\w+)\s*\)")
re_find_plain = re.compile(r"findViewById\(\s*R\.id\.(\w+)\s*\)")

problems = []
missing_ids = []
type_mismatch = []
for p in src_files:
    lines = open(p, encoding="utf-8", errors="replace").read().splitlines()
    for n, line in enumerate(lines, 1):
        for m in re_find_typed.finditer(line):
            typ, rid = m.group(1), m.group(2)
            if rid not in id2tag:
                missing_ids.append((p, n, rid, typ))
                continue
            simple = typ.split(".")[-1]
            tags = [t.split(".")[-1] for t in id2tag[rid]]
            if not any(t == simple for t in tags):
                type_mismatch.append((p, n, rid, typ, tags, id2tag[rid][0]))
        for m in re_find_plain.finditer(line):
            rid = m.group(1)
            if rid not in id2tag:
                missing_ids.append((p, n, rid, "<no-generic>"))

print("== findViewById type/id mismatches ==")
for p, n, rid, typ, tags, raw in type_mismatch:
    print(f"{p}:{n} R.id.{rid} cast<{typ}> but layout tag={tags} ({raw})")
print("total", len(type_mismatch))
print()
print("== R.id referenced in findViewById but not in any layout/values ==")
for p, n, rid, typ in missing_ids:
    print(f"{p}:{n} R.id.{rid} ({typ})")
print("total", len(missing_ids))
print()
print("== layout custom-view tags and whether a class exists ==")
for tag in sorted(tag_files):
    if tag in ("LinearLayout","FrameLayout","RelativeLayout","TextView","ImageView","Button","EditText","ScrollView","HorizontalScrollView","RadioGroup","RadioButton","Switch","CheckBox","ProgressBar","SeekBar","View","ViewGroup","include","merge","Space","androidx.constraintlayout.widget.ConstraintLayout","androidx.recyclerview.widget.RecyclerView","com.google.android.material.tabs.TabLayout","com.google.android.material.tabs.TabItem","com.google.android.material.card.MaterialCardView","androidx.viewpager2.widget.ViewPager2","androidx.appcompat.widget.SwitchCompat","androidx.appcompat.widget.AppCompatImageView","androidx.appcompat.widget.AppCompatTextView","androidx.appcompat.widget.AppCompatButton","androidx.appcompat.widget.AppCompatEditText","androidx.appcompat.widget.AppCompatSeekBar","androidx.appcompat.widget.AppCompatCheckBox","androidx.appcompat.widget.AppCompatRadioButton","androidx.appcompat.widget.LinearLayoutCompat","androidx.appcompat.widget.Toolbar","androidx.core.widget.NestedScrollView","GridLayout","TableLayout","TableRow","ImageButton","ToggleButton","Chronometer","WebView","SurfaceView","TextureView","VideoView","androidx.cardview.widget.CardView","com.lighttodo.app.ui.IosSlider","androidx.coordinatorlayout.widget.CoordinatorLayout","com.google.android.material.switchmaterial.SwitchMaterial"):
        simple = tag.split(".")[-1]
        if simple in ("LinearLayout","FrameLayout","TextView","ImageView","Button","EditText","ScrollView","View","RadioGroup","RadioButton","Switch","SwitchCompat","SeekBar","RecyclerView","ConstraintLayout","Space","include","merge","CardView","MaterialCardView","TabLayout","TabItem","ViewPager2","NestedScrollView","Toolbar","ImageButton","CheckBox","ProgressBar","HorizontalScrollView","RelativeLayout","TableLayout","TableRow","GridLayout","IosSlider"):
            continue
        print(f"UNKNOWN TAG {tag} in {tag_files[tag]} exists_as_class={simple in custom_classes}")

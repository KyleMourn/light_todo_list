import re, sys
xml = open(sys.argv[1], encoding="utf-8").read()
nodes = re.findall(r'<node[^>]*>', xml)
for n in nodes:
    rid = re.search(r'resource-id="([^"]*)"', n)
    cls = re.search(r'class="([^"]*)"', n)
    txt = re.search(r'text="([^"]*)"', n)
    b = re.search(r'bounds="([^"]*)"', n)
    if not b: continue
    key = (rid.group(1) if rid else "") or (txt.group(1) if txt else "")
    if "lighttodo" in n or (txt and txt.group(1) in ("＋","○","●","Call","Buy","卡片 #5","Ztest")):
        print(f"{(rid.group(1) if rid else '-'):42} {(cls.group(1) if cls else '-'):34} text={txt.group(1) if txt else '':8} {b.group(1)}")

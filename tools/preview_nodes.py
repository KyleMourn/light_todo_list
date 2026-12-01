import re
xml = open("artifacts/ui_ws.xml", encoding="utf-8", errors="replace").read()
nodes = re.findall(r'<node[^>]*>', xml)
for n in nodes:
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if not b: continue
    x1,y1,x2,y2 = map(int, b.groups())
    if 500 <= y1 <= 900 or 500 <= y2 <= 900:
        t = re.search(r'text="([^"]*)"', n)
        c = re.search(r'class="([^"]*)"', n)
        r = re.search(r'resource-id="([^"]*)"', n)
        print(f"{y1}-{y2} h={y2-y1} class={c.group(1) if c else ''} id={(r.group(1) if r else '').split('/')[-1]} text={t.group(1) if t else ''}")

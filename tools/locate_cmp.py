# 靠颜色定位卡片（#23232A 大块），再逐行墨迹带对比桌面/预览。
import sys
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
def locate(png):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    def iscard(x, y):
        r, g, b = px[x, y]
        return abs(r-35) <= 12 and abs(g-35) <= 12 and abs(b-42) <= 14
    rows = []
    for y in range(300, H, 1):
        c = sum(1 for x in range(0, W, 2) if iscard(x, y))
        if c >= 150: rows.append(y)
    if not rows: return None
    # 最长连续段
    best = cur = [rows[0], rows[0]]
    for y in rows[1:]:
        if y == cur[1]+1: cur[1] = y
        else:
            if cur[1]-cur[0] > best[1]-best[0]: best = cur[:]
            cur = [y, y]
    if cur[1]-cur[0] > best[1]-best[0]: best = cur[:]
    y0, y1 = best
    cols = []
    for x in range(0, W):
        c = sum(1 for y in range(y0, y1, 2) if iscard(x, y))
        if c >= (y1-y0)/4: cols.append(x)
    x0, x1 = min(cols), max(cols)
    return (x0, y0, x1, y1)
def bands(png, ox, oy, w, h, lo=110):
    im = Image.open(png).convert("RGB").crop((ox, oy, ox+min(w, 400), oy+h)); px = im.load()
    res, cur = [], None
    for y in range(im.height):
        c = sum(1 for x in range(im.width) if min(px[x, y]) >= lo)
        if c and cur is None: cur = y
        elif not c and cur is not None: res.append((cur, y-1, y-cur, "ink")); cur = None
    if cur is not None: res.append((cur, im.height-1, im.height-cur, "ink"))
    return res
for name, png in (("desktop", sys.argv[1]), ("preview", sys.argv[2])):
    rect = locate(png)
    print(f"{name}: card rect {rect}", "w=", rect[2]-rect[0]+1, "h=", rect[3]-rect[1]+1)
    if rect:
        print(f"  bands: {bands(png, rect[0], rect[1], rect[2]-rect[0]+1, rect[3]-rect[1]+1)}")

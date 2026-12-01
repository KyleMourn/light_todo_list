# 量 App 预览卡（classic_prev.png，卡片 #5）的行节奏：找深色卡矩形 + 逐行墨迹带。
import sys
from PIL import Image
p = sys.argv[1]
im = Image.open(p).convert("RGB"); px = im.load()
# 找深色卡外接矩形（只在下半屏找，避开顶部列表）
xs, ys = [], []
for y in range(430, 1200, 2):
    for x in range(20, 700, 2):
        r, g, b = px[x, y]
        if r < 70 and g < 70 and b < 80: xs.append(x); ys.append(y)
x0, x1, y0, y1 = min(xs), max(xs), min(ys), max(ys)
print(f"card rect x {x0}-{x1} ({x1-x0+1}) y {y0}-{y1} ({y1-y0+1})")
# 亮墨迹逐行计数（卡内）
rows = []
for y in range(y0, y1+1):
    c = 0
    for x in range(x0, x1+1):
        if min(px[x, y]) >= 110: c += 1
    rows.append(c)
bands, cur = [], None
for i, c in enumerate(rows):
    if c > 0 and cur is None: cur = i
    elif c == 0 and cur is not None: bands.append((cur, i-1)); cur = None
if cur is not None: bands.append((cur, len(rows)-1))
print("ink bands (rel y0,y1,h):", [(a, b, b-a+1) for a, b in bands])

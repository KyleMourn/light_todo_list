# 在截图中找出深色卡片（#23232A）的实际外接矩形，以及内部各墨迹条带。
import sys
from PIL import Image

path = sys.argv[1]
region = tuple(int(v) for v in sys.argv[2].split(","))
im = Image.open(path).convert("RGB").crop(region)
W, H = im.size
px = im.load()
BG = (0x23, 0x23, 0x2A)
xs, ys = [], []
for y in range(H):
    for x in range(W):
        r, g, b = px[x, y]
        if abs(r - BG[0]) + abs(g - BG[1]) + abs(b - BG[2]) <= 12:
            xs.append(x); ys.append(y)
if xs:
    x0, x1, y0, y1 = min(xs), max(xs), min(ys), max(ys)
    print("dark card rect in region: x", x0, "-", x1, "(", x1 - x0 + 1, ") y", y0, "-", y1, "(", y1 - y0 + 1, ")")
    print("in full-image coords: x", region[0] + x0, "-", region[0] + x1, " y", region[1] + y0, "-", region[1] + y1)
else:
    print("no dark card found")

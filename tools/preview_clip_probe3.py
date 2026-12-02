# -*- coding: utf-8 -*-
import numpy as np
from PIL import Image
BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"

def art(a, thresh=170, cols=76, rows=48):
    g = a.mean(axis=2)
    H, W = g.shape
    out = []
    for r in range(rows):
        y0 = int(r*H/rows); y1 = max(y0+1, int((r+1)*H/rows))
        line = ""
        for c in range(cols):
            x0 = int(c*W/cols); x1 = max(x0+1, int((c+1)*W/cols))
            blk = g[y0:y1, x0:x1]
            frac = (blk < thresh).mean()
            line += "#" if frac > 0.5 else ("+" if frac > 0.15 else ("." if frac > 0.02 else " "))
        out.append("%3d|%s" % (y0, line))
    return "\n".join(out)

# m00004
p4 = BASE + "m00004-a4934f05.png"
a4 = np.asarray(Image.open(p4).convert("RGB")).astype(np.int16)
print("### m00004 crop %s" % (a4.shape,))
print(art(a4, 170, 76, 49))
print("row dark counts (<170):")
g4 = a4.mean(axis=2)
for y in range(0, 196):
    print("  y=%3d n=%3d" % (y, int((g4[y] < 170).sum())))
print()
for y in [0, 10, 40, 66, 70, 92, 100, 110, 120, 128, 135, 150, 180, 195]:
    print("  colors y=%3d:" % y, [tuple(int(v) for v in a4[y, x]) for x in (2, 60, 140, 200, 282)])
print()
# m00002 preview region
p2 = BASE + "m00002-67665d12.png"
a2 = np.asarray(Image.open(p2).convert("RGB")).astype(np.int16)
print("### m00002 preview region y=130..300 x=0..476")
print(art(a2[130:300], 235, 96, 44))
print("row profiles (min gray over x=0..476):")
g2 = a2.mean(axis=2)
for y in range(130, 300):
    print("  y=%3d min=%3d n<170=%3d n<235=%3d" % (y, int(g2[y].min()), int((g2[y] < 170).sum()), int((g2[y] < 235).sum())))

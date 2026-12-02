# -*- coding: utf-8 -*-
import numpy as np
from PIL import Image
BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"
a = np.asarray(Image.open(BASE + "m00004-a4934f05.png").convert("RGB")).astype(np.float64)
g = a.mean(axis=2)
rowmed = np.median(g, axis=1)
bgv = np.convolve(rowmed, np.ones(41)/41.0, mode="same")
dev = bgv[:, None] - g
x0, x1 = 25, 135
print("cols %d..%d" % (x0, x1))
hdr = "    " + "".join(str((x//10)%10) for x in range(x0,x1))
print(hdr)
hdr2 = "    " + "".join(str(x%10) for x in range(x0,x1))
print(hdr2)
for y in range(44, 84):
    line = ""
    for x in range(x0, x1):
        d = dev[y, x]
        line += "#" if d > 22 else ("*" if d > 12 else ("." if d > 6 else " "))
    # bottom-most ink per column in this window
    print("%3d|%s|" % (y, line))
print()
print("ink columns (dev>12) min/max x per glyph cluster:")
mask = dev[40:80, :] > 12
cols = np.where(mask.any(axis=0))[0]
runs = []
if len(cols):
    s = cols[0]; p = cols[0]
    for c in cols[1:]:
        if c > p + 2:
            runs.append((int(s), int(p))); s = c
        p = c
    runs.append((int(s), int(p)))
print(" column runs:", runs)
for (s,e) in runs:
    sub = dev[40:80, s:e+1] > 12
    ys = np.where(sub.any(axis=1))[0]
    print("  x %3d-%3d : y %3d..%3d  (h=%d)" % (s, e, 40+ys.min(), 40+ys.max(), ys.max()-ys.min()+1))

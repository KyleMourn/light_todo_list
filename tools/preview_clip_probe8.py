# -*- coding: utf-8 -*-
import numpy as np
from PIL import Image
BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"
a = np.asarray(Image.open(BASE + "m00002-67665d12.png").convert("RGB")).astype(np.int16)
g = a.mean(axis=2)
H, W = g.shape
print("size", W, H)
def runs(mask):
    idx = np.where(mask)[0]
    out = []
    if len(idx):
        s = idx[0]; p = idx[0]
        for i in idx[1:]:
            if i > p + 1:
                out.append((int(s), int(p))); s = i
            p = i
        out.append((int(s), int(p)))
    return out
print("white runs per row (>=250) for y 140..300:")
for y in range(140, 302):
    r = runs(g[y] >= 250)
    print(" y=%3d %s" % (y, r))
print()
print("white runs per column (>=250) for x 0..476 (y 160..300):")
sub = g[160:300]
for x in range(0, 477, 1):
    m = sub[:, x] >= 250
    print(" x=%3d count=%3d" % (x, int(m.sum())), end="")
    if x % 4 == 3: print()
print()

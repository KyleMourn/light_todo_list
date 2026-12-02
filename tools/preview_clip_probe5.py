# -*- coding: utf-8 -*-
import numpy as np
from PIL import Image
BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"
a = np.asarray(Image.open(BASE + "m00004-a4934f05.png").convert("RGB")).astype(np.float64)
g = a.mean(axis=2)
print("shape", g.shape)
# local background: heavy horizontal+vertical blur of the row-median
bg = np.median(g, axis=1, keepdims=True)
# better: per-row median over a wide window, then smooth vertically
rowmed = np.median(g, axis=1)
bgv = np.convolve(rowmed, np.ones(41)/41.0, mode="same")
dev = bgv[:, None] - g
print("rowmed/dev stats: bgv min %.0f max %.0f" % (bgv.min(), bgv.max()))
def show(x0, x1, y0, y1, t1=25, t2=15, t3=8):
    for y in range(y0, y1):
        line = ""
        for x in range(x0, x1):
            d = dev[y, x]
            line += "#" if d > t1 else ("*" if d > t2 else ("." if d > t3 else " "))
        print("%3d|%s| bg=%.0f" % (y, line, bgv[y]))
print("== cols 0..110, y 30..50 (title?)")
show(0, 110, 30, 50)
print("== cols 0..110, y 50..92")
show(0, 110, 50, 92)

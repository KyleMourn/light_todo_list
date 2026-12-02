# -*- coding: utf-8 -*-
import numpy as np
from PIL import Image
BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"

def art(a, x0, x1, y0, y1, bg=None, label=""):
    g = a.mean(axis=2)
    print("--- %s  x=%d..%d y=%d..%d" % (label, x0, x1, y0, y1))
    for y in range(y0, y1):
        row = g[y, x0:x1]
        b = np.median(row) if bg is None else bg
        line = ""
        for v in row:
            d = b - v
            line += "#" if d > 70 else ("*" if d > 40 else ("+" if d > 20 else ("." if d > 8 else " ")))
        print("%3d|%s| bg=%.0f min=%.0f" % (y, line, b, row.min()))
    print()

p2 = BASE + "m00002-67665d12.png"
a2 = np.asarray(Image.open(p2).convert("RGB")).astype(np.int16)
art(a2, 8, 100, 200, 236, label="m00002 row (o 打游戏)")

p4 = BASE + "m00004-a4934f05.png"
a4 = np.asarray(Image.open(p4).convert("RGB")).astype(np.int16)
art(a4, 20, 130, 44, 82, label="m00004 row (o 打游戏)")
art(a4, 20, 130, 0, 34, label="m00004 title (卡片 #32)")

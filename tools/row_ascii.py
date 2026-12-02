# -*- coding: utf-8 -*-
import numpy as np
from PIL import Image
BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"
def show(img, x0, x1, y0, y1, label, t1=22, t2=12, t3=6):
    a = np.asarray(Image.open(BASE+img).convert("RGB")).astype(np.float64)
    g = a.mean(axis=2)
    rowmed = np.median(g, axis=1)
    bgv = np.convolve(rowmed, np.ones(31)/31.0, mode="same")
    dev = bgv[:, None] - g
    print("=== %s  x=%d..%d y=%d..%d" % (label, x0, x1, y0, y1))
    print("    " + "".join(str((x//10)%10) for x in range(x0,x1)))
    print("    " + "".join(str(x%10) for x in range(x0,x1)))
    for y in range(y0, y1):
        line = "".join("#" if dev[y,x] > t1 else ("*" if dev[y,x] > t2 else ("." if dev[y,x] > t3 else " ")) for x in range(x0,x1))
        print("%3d|%s|" % (y, line))
    print()
show("m00004-a4934f05.png", 26, 136, 48, 76, "DESKTOP row")
show("m00002-67665d12.png", 14, 124, 200, 232, "PREVIEW row")

# -*- coding: utf-8 -*-
import numpy as np
from PIL import Image

BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"

def rows_white(a, x0, x1, lo=250):
    sub = a[:, x0:x1]
    return (sub.min(axis=2) >= lo).mean(axis=1)

def cols_white(a, y0, y1, lo=250):
    sub = a[y0:y1, :]
    return (sub.min(axis=2) >= lo).mean(axis=0)

# ---- m00002: settings page, find white card rect in region y 140..280
p = BASE + "m00002-67665d12.png"
a = np.asarray(Image.open(p).convert("RGB")).astype(np.int16)
H, W, _ = a.shape
print("m00002 size", W, H)
rw = rows_white(a, 40, 240)
print(" white-row fraction y140..280:")
for y in range(140, 285):
    print("  y=%d frac=%.2f  min=%d" % (y, rw[y], a[y, 40:240].min()))
    if y == 285: break

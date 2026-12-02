# -*- coding: utf-8 -*-
import numpy as np
from PIL import Image

BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"
ITEMS = [(BASE + "m00002-67665d12.png", "m00002 settings page"),
         (BASE + "m00004-a4934f05.png", "m00004 crop")]

def load(p):
    im = Image.open(p).convert("RGB")
    a = np.asarray(im).astype(np.int16)
    return im, a

for p, label in ITEMS:
    im, a = load(p)
    g = a.mean(axis=2)
    uq = len(np.unique(a.reshape(-1, 3), axis=0))
    print("=== %s  size=%s unique_colors=%d  gray min/max/mean/std=%.1f/%.1f/%.1f/%.2f" % (
        label, im.size, uq, g.min(), g.max(), g.mean(), g.std()))
    dark = g < 140
    rows = dark.sum(axis=1)
    bands = []
    y = 0
    H = g.shape[0]
    while y < H:
        if rows[y] > 0:
            y0 = y
            while y < H and rows[y] > 0:
                y += 1
            band = dark[y0:y]
            xs = np.where(band.any(axis=0))[0]
            bands.append((y0, y - 1, y - y0, int(band.sum()), int(xs.min()), int(xs.max())))
        else:
            y += 1
    print("  dark bands (y0,y1,h,px,xmin,xmax):")
    for b in bands[:40]:
        print("   ", b)
    print()

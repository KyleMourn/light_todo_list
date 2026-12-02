# -*- coding: utf-8 -*-
import numpy as np
from PIL import Image
BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"
for name in ["m00004-a4934f05.png", "m00002-67665d12.png"]:
    a = np.asarray(Image.open(BASE + name).convert("RGB")).astype(np.int16)
    print("===", name, a.shape)
    H, W, _ = a.shape
    for y in range(0, H, max(1, H // 12)):
        row = []
        for x in range(0, W, max(1, W // 8)):
            px = a[y, x]
            row.append("%3d,%3d,%3d" % (px[0], px[1], px[2]))
        print(" y=%3d " % y, " | ".join(row))

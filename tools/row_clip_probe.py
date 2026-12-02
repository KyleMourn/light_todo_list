# -*- coding: utf-8 -*-
import numpy as np, os
from PIL import Image
BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"
OUT = "D:/code/DSH/小组件软件开发/tools/out"
os.makedirs(OUT, exist_ok=True)
a4 = Image.open(BASE + "m00004-a4934f05.png").convert("RGB")   # desktop widget crop 285x196
a2 = Image.open(BASE + "m00002-67665d12.png").convert("RGB")   # settings page 477x759

# row region guesses
for name, im, box, z in [
    ("row_desktop_8x.png", a4, (22, 44, 140, 86), 8),
    ("row_preview_8x.png", a2, (18, 195, 140, 250), 8),
]:
    c = im.crop(box).resize(((box[2]-box[0])*z, (box[3]-box[1])*z), Image.NEAREST)
    c.save(os.path.join(OUT, name)); print(name, c.size)

# ink profile: per-row dark-pixel count and horizontal extent, to spot a flat cut
def profile(im, x0, x1, y0, y1, thresh):
    g = np.asarray(im.convert("RGB")).astype(np.float64).mean(axis=2)
    print("--- %s x=%d..%d y=%d..%d" % ("img", x0, x1, y0, y1))
    for y in range(y0, y1):
        row = g[y, x0:x1]
        dark = row < thresh
        xs = np.where(dark)[0]
        if len(xs):
            print(" y=%3d n=%2d x=%3d..%3d" % (y, int(dark.sum()), x0+int(xs.min()), x0+int(xs.max())))
        else:
            print(" y=%3d n= 0" % y)
print("### desktop row (circle+label)")
profile(a4, 22, 140, 46, 84, 120)
print("### preview row (circle+label)")
profile(a2, 18, 140, 200, 250, 120)

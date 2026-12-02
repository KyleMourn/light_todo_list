# -*- coding: utf-8 -*-
import numpy as np, os
from PIL import Image
BASE = "C:/Users/Einstain/.local/state/billion-context/retrieve/img/session-f62a95ec-d4c0-45a9-a391-9a2c8645348c/"
OUT = "D:/code/DSH/小组件软件开发/tools/out"
os.makedirs(OUT, exist_ok=True)
a2 = Image.open(BASE + "m00002-67665d12.png").convert("RGB")
a4 = Image.open(BASE + "m00004-a4934f05.png").convert("RGB")
crops = [
    ("m00002_preview_zoom.png", a2, (0, 140, 300, 300), 3),
    ("m00004_zoom.png", a4, (0, 40, 160, 130), 4),
    ("m00004_full_zoom.png", a4, (0, 0, 285, 196), 3),
]
for name, im, box, z in crops:
    c = im.crop(box)
    c = c.resize((c.width * z, c.height * z), Image.NEAREST)
    c.save(os.path.join(OUT, name))
    print(name, c.size)

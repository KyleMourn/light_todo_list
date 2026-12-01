# 找出两张卡片里「有内容」的横向条带（相对卡片顶部的像素范围），用于定位版式差异。
from PIL import Image

BG = (0x23, 0x23, 0x2A)

def bands(path, box, tol=24):
    im = Image.open(path).crop(box).convert("RGB")
    w, h = im.size
    px = im.load()
    out = []
    run = None
    for y in range(h):
        ink = sum(1 for x in range(w) if abs(px[x, y][0]-BG[0]) + abs(px[x, y][1]-BG[1]) + abs(px[x, y][2]-BG[2]) > tol)
        if ink > 1:
            if run is None:
                run = y
        else:
            if run is not None:
                out.append((run, y-1, y-run))
                run = None
    if run is not None:
        out.append((run, h-1, h-run))
    return w, h, out

for label, path, box in [
    ("real  ", "artifacts/shot/classic2.png", (62, 1267, 416, 1939)),
    ("preview", "artifacts/shot/app_preview_full.png", (60, 509, 414, 1004)),
]:
    w, h, b = bands(path, box)
    print(label, "card:", w, "x", h)
    for s, e, n in b:
        print("   band y", s, "-", e, "height", n)

# 量卡片左上/右上的圆角半径：逐行找深色填充的边界，内缩量归零处即半径
import sys
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
def card(png, ymin, ymax):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35)<=14 and abs(px[x,y][1]-35)<=14 and abs(px[x,y][2]-42)<=16
    ys = [y for y in range(ymin, min(ymax, H)) if sum(1 for x in range(0, W, 2) if ok(x, y)) >= 100]
    y0, y1 = ys[0], ys[-1]
    xs = [x for x in range(W) if sum(1 for y in range(y0, y1, 3) if ok(x, y)) >= (y1-y0)/6]
    return (min(xs), y0, max(xs), y1)
def profile(png, r, side, n=60):
    im = Image.open(png).convert("RGB"); px = im.load()
    dark = lambda x, y: abs(px[x,y][0]-35)<=16 and abs(px[x,y][1]-35)<=16 and abs(px[x,y][2]-42)<=18
    out = []
    for dy in range(0, n):
        y = r[1] + dy
        rng = range(r[0], r[0]+80) if side == "L" else range(r[2], r[2]-80, -1)
        hit = None
        for x in rng:
            if dark(x, y): hit = abs(x - (r[0] if side == "L" else r[2])); break
        out.append((dy, hit))
    return out
D = card("artifacts/shot/hp1.png", 1150, 2050); P = card("artifacts/shot/prev_g.png", 400, 1200)
for nm, png, r in (("桌面", "artifacts/shot/hp1.png", D), ("预览", "artifacts/shot/prev_g.png", P)):
    for side in ("L", "R"):
        pr = profile(png, r, side)
        # 半径 = 内缩首次为 0（或 <=1）的行号
        rad = next((dy for dy, h in pr if h is not None and h <= 1), None)
        print(f"{nm} {side}: radius≈{rad} 前 12 行内缩 {[h for _, h in pr[:12]]}")

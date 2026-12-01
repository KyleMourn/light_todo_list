import sys
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
def card(png, ymin, ymax):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35) <= 14 and abs(px[x,y][1]-35) <= 14 and abs(px[x,y][2]-42) <= 16
    ys = [y for y in range(ymin, min(ymax, H)) if sum(1 for x in range(0, W, 2) if ok(x, y)) >= 100]
    if not ys: return None
    y0, y1 = ys[0], ys[-1]
    xs = [x for x in range(W) if sum(1 for y in range(y0, y1, 3) if ok(x, y)) >= (y1-y0)/6]
    return (min(xs), y0, max(xs), y1)
def ink(png, o, box, lo=110):
    box = (o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3])
    im = Image.open(png).convert("RGB").crop(box); px = im.load(); xs=[]; ys=[]
    for y in range(im.height):
        for x in range(im.width):
            if min(px[x,y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (box[0]-o[0]+min(xs), box[1]-o[1]+min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)
D = card("artifacts/shot/hp1.png", 1150, 2050)
P = card("artifacts/shot/prev_f.png", 400, 1100)
print("desktop classic rect:", D, "w", D and D[2]-D[0]+1, "h", D and D[3]-D[1]+1)
print("preview  classic rect:", P, "w", P and P[2]-P[0]+1, "h", P and P[3]-P[1]+1)
regions = [("title", (10, 4, 300, 60)), ("plus", (280, 4, 344, 60)), ("row1", (8, 62, 344, 132)), ("row2", (8, 132, 344, 200))]
print(f"{'元素':6} | {'桌面 (x,y,w,h)':22} | {'预览':22} | d(x,y,w,h)")
for n, b in regions:
    r = ink("artifacts/shot/hp1.png", D, b) if D else None
    a = ink("artifacts/shot/prev_f.png", P, b) if P else None
    d = (a[0]-r[0], a[1]-r[1], a[2]-r[2], a[3]-r[3]) if (r and a) else None
    print(f"{n:6} | {str(r):22} | {str(a):22} | {d}")

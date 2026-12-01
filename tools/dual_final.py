import sys, os
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
def card(png, ymin, ymax):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35)<=14 and abs(px[x,y][1]-35)<=14 and abs(px[x,y][2]-42)<=16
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
    return (min(xs), min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)
D = card("artifacts/shot/hp1.png", 300, 1200)
print("桌面双栏卡:", D, "w", D[2]-D[0]+1, "h", D[3]-D[1]+1)
src = sys.argv[1] if len(sys.argv) > 1 else "artifacts/shot/dual_prev3.png"
P = card(src, 300, 1400) if os.path.exists(src) else None
print("预览双栏卡:", P, ("w %d h %d" % (P[2]-P[0]+1, P[3]-P[1]+1)) if P else "(未找到)")
if D and P:
    for n, b in [("左标题", (10, 4, 200, 60)), ("左加号", (250, 20, 370, 60)), ("右加号", (D[2]-D[0]-80, 20, D[2]-D[0]-10, 60))]:
        r = ink("artifacts/shot/hp1.png", D, b); a = ink(src, P, b)
        d = (a[0]-r[0], a[1]-r[1], a[2]-r[2], a[3]-r[3]) if (r and a) else None
        print(f"{n}: 桌面 {r} 预览 {a} d={d}")

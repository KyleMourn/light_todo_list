# task-1 收尾：桌面经典卡 vs 预览卡的矩形与逐元素墨迹对比（避开圆角）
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
def ink(png, o, box, lo=110):
    box = (o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3])
    im = Image.open(png).convert("RGB").crop(box); px = im.load(); xs=[]; ys=[]
    for y in range(im.height):
        for x in range(im.width):
            if min(px[x,y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (min(xs), min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)
D = card("artifacts/shot/hp1.png", 1150, 2050)
P = card("artifacts/shot/prev_g.png", 400, 1200)
print("桌面经典卡 rect:", D, "w", D[2]-D[0]+1, "h", D[3]-D[1]+1)
print("预览卡     rect:", P, "w", P[2]-P[0]+1, "h", P[3]-P[1]+1)
W = 354
# 避开卡片右/上圆角：窗口整体内缩
regions = [("title", (10, 6, 300, 58)), ("plus", (W-76, 24, W-14, 54)),
           ("row1", (8, 62, W-10, 132)), ("row2", (8, 132, W-10, 200))]
print(f"{'元素':6} | {'桌面 (x,y,w,h)':20} | {'预览':20} | d(x,y,w,h)")
for n, b in regions:
    r = ink("artifacts/shot/hp1.png", D, b); a = ink("artifacts/shot/prev_g.png", P, b)
    d = (a[0]-r[0], a[1]-r[1], a[2]-r[2], a[3]-r[3]) if (r and a) else None
    print(f"{n:6} | {str(r):20} | {str(a):20} | {d}")
# 8 倍并排放大
a = Image.open("artifacts/shot/hp1.png").convert("RGB").crop((D[0]+W-76, D[1]+16, D[0]+W-8, D[1]+58))
b = Image.open("artifacts/shot/prev_g.png").convert("RGB").crop((P[0]+W-76, P[1]+16, P[0]+W-8, P[1]+58))
t = Image.new("RGB", (a.width, a.height*2+6), (255,255,255)); t.paste(a,(0,0)); t.paste(b,(0,a.height+6))
t.resize((t.width*8, t.height*8), Image.NEAREST).save("artifacts/shot/plus_pair2.png")
print("saved plus_pair2", t.size)

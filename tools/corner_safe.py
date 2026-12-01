import sys
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
PREV = sys.argv[1] if len(sys.argv) > 1 else "artifacts/shot/prev_f.png"
def card(png, ymin, ymax):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35) <= 14 and abs(px[x,y][1]-35) <= 14 and abs(px[x,y][2]-42) <= 16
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
D = card("artifacts/shot/hp1.png", 1150, 2050); P = card(PREV, 400, 1200)
# 只取完全落在卡片内部的窗口：加号取 y>=20（避开右上圆角外露出的浅色页面背景）
print("desktop plus(corner-safe):", ink("artifacts/shot/hp1.png", D, (285, 20, 352, 58)))
print("preview  plus(corner-safe):", ink(PREV, P, (285, 20, 352, 58)))
print("desktop title(corner-safe):", ink("artifacts/shot/hp1.png", D, (30, 4, 290, 60)))
print("preview  title(corner-safe):", ink(PREV, P, (30, 4, 290, 60)))
# 放大并排看加号笔画
a = Image.open("artifacts/shot/hp1.png").convert("RGB").crop((D[0]+285, D[1]+16, D[0]+352, D[1]+56))
b = Image.open(PREV).convert("RGB").crop((P[0]+285, P[1]+16, P[0]+352, P[1]+56))
t = Image.new("RGB", (a.width, a.height*2+6), (255,255,255)); t.paste(a,(0,0)); t.paste(b,(0,a.height+6))
t.resize((t.width*8, t.height*8), Image.NEAREST).save("artifacts/shot/plus_pair.png")
print("saved plus_pair", t.size)

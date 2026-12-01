# 干净量加号：窗口完全落在卡片内部（避开右上圆角外露的浅色页面背景）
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
D = card("artifacts/shot/hp1.png", 1150, 2050); P = card("artifacts/shot/prev_g.png", 400, 1200)
# 窗口：只落在卡内，x 距左 250..344，y 距顶 28..56（圆角半径约 28px，x 最大 344 < 354-10）
W = 250, 28, 344, 56
print("桌面 classic 加号:", ink("artifacts/shot/hp1.png", D, W))
print("预览 classic 加号:", ink("artifacts/shot/prev_g.png", P, W))
print("桌面 classic 标题:", ink("artifacts/shot/hp1.png", D, (14, 6, 240, 58)))
print("预览 classic 标题:", ink("artifacts/shot/prev_g.png", P, (14, 6, 240, 58)))
a = Image.open("artifacts/shot/hp1.png").convert("RGB").crop((D[0]+250, D[1]+24, D[0]+344, D[1]+58))
b = Image.open("artifacts/shot/prev_g.png").convert("RGB").crop((P[0]+250, P[1]+24, P[0]+344, P[1]+58))
t = Image.new("RGB", (a.width, a.height*2+6), (255,255,255)); t.paste(a,(0,0)); t.paste(b,(0,a.height+6))
t.resize((t.width*8, t.height*8), Image.NEAREST).save("artifacts/shot/plus_pair3.png")
print("saved plus_pair3")

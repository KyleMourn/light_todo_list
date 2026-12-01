# 用「腐蚀」判据量加号：只有上下左右 8px 都是深色底的字形核心才算墨迹，
# 这样卡片右上圆角外露出的浅色页面背景不会被误判成墨迹。
import sys
import numpy as np
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
def card(png, ymin, ymax):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35)<=14 and abs(px[x,y][1]-35)<=14 and abs(px[x,y][2]-42)<=16
    ys = [y for y in range(ymin, min(ymax, H)) if sum(1 for x in range(0, W, 2) if ok(x, y)) >= 100]
    y0, y1 = ys[0], ys[-1]
    xs = [x for x in range(W) if sum(1 for y in range(y0, y1, 3) if ok(x, y)) >= (y1-y0)/6]
    return (min(xs), y0, max(xs), y1)
def core(png, o, box, lo=110, pad=8):
    """box 为卡片坐标系；返回腐蚀后字形核心的包围盒（相对卡片）。"""
    im = Image.open(png).convert("RGB").crop((o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3]))
    a = np.asarray(im).min(axis=2) >= lo
    e = a.copy()
    for dy, dx in ((pad,0), (-pad,0), (0,pad), (0,-pad)):
        e &= np.roll(np.roll(a, dy, axis=0), dx, axis=1)
    ys, xs = np.nonzero(e)
    if len(xs) == 0: return None
    return (box[0]+int(xs.min()), box[1]+int(ys.min()), int(xs.max()-xs.min())+1, int(ys.max()-ys.min())+1)
D = card("artifacts/shot/hp1.png", 1150, 2050); P = card("artifacts/shot/prev_g.png", 400, 1200)
band = (0, 0, 354, 60)   # 整条标题行：先看有没有被圆角背景污染的墨迹
print("桌面标题行 core:", core("artifacts/shot/hp1.png", D, band, pad=6))
print("预览标题行 core:", core("artifacts/shot/prev_g.png", P, band, pad=6))
# 加号区：x 280..354；腐蚀把圆角外的浅色背景剔除
pband = (270, 0, 354, 60)
print("桌面 加号 core:", core("artifacts/shot/hp1.png", D, pband, pad=6))
print("预览 加号 core:", core("artifacts/shot/prev_g.png", P, pband, pad=6))
# 放大并排（标题行整条）
a = Image.open("artifacts/shot/hp1.png").convert("RGB").crop((D[0], D[1], D[0]+354, D[1]+60))
b = Image.open("artifacts/shot/prev_g.png").convert("RGB").crop((P[0], P[1], P[0]+354, P[1]+60))
t = Image.new("RGB", (a.width, a.height*2+6), (255,255,255)); t.paste(a,(0,0)); t.paste(b,(0,a.height+6))
t.resize((t.width*4, t.height*4), Image.NEAREST).save("artifacts/shot/titlerow_pair.png")
print("saved titlerow_pair")

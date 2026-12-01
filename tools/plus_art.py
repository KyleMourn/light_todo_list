# 直接把加号区域打成 ASCII 图（每像素一字符），肉眼核对形状/大小/位置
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
def art(png, o, box, lo=110):
    im = Image.open(png).convert("RGB").crop((o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3]))
    px = im.load()
    print(f"  窗口相对卡片 ({box[0]},{box[1]})-({box[2]},{box[3]})")
    for y in range(im.height):
        print("   " + "".join("#" if min(px[x,y]) >= lo else ("." if min(px[x,y]) > 60 else " ") for x in range(im.width)))
D = card("artifacts/shot/hp1.png", 1150, 2050); P = card("artifacts/shot/prev_g.png", 400, 1200)
box = (250, 8, 350, 56)
print("桌面 classic 加号区："); art("artifacts/shot/hp1.png", D, box)
print("预览 classic 加号区："); art("artifacts/shot/prev_g.png", P, box)

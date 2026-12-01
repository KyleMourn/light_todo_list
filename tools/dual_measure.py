import sys
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
def cards(png, ymin, ymax):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ys = [y for y in range(ymin, min(ymax, H)) if sum(1 for x in range(0, W, 2) if abs(px[x,y][0]-35)<=12 and abs(px[x,y][1]-35)<=12 and abs(px[x,y][2]-42)<=14) >= 150]
    if not ys: return None
    y0, y1 = ys[0], ys[-1]
    xs = [x for x in range(W) if sum(1 for y in range(y0, y1, 2) if abs(px[x,y][0]-35)<=12 and abs(px[x,y][1]-35)<=12 and abs(px[x,y][2]-42)<=14) >= (y1-y0)/5]
    return (min(xs), y0, max(xs), y1)
def ink(png, box, lo=110):
    im = Image.open(png).convert("RGB").crop(box); px = im.load(); xs=[]; ys=[]
    for y in range(im.height):
        for x in range(im.width):
            if min(px[x,y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (box[0]+min(xs), box[1]+min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)
d = cards("artifacts/shot/hp1.png", 300, 1200)
print("desktop dual card:", d, "w", d[2]-d[0]+1, "h", d[3]-d[1]+1)
print("  '+' left  ink:", ink("artifacts/shot/hp1.png", (d[0]+250, d[1], d[0]+390, d[1]+70)))
print("  '左栏' ink:", ink("artifacts/shot/hp1.png", (d[0]+10, d[1], d[0]+250, d[1]+70)))
p = cards("artifacts/shot/dual_prev.png", 480, 1000)
print("preview dual card:", p, "w", p[2]-p[0]+1, "h", p[3]-p[1]+1)
if p:
    print("  '+' left  ink:", ink("artifacts/shot/dual_prev.png", (p[0]+250, p[1], p[0]+390, p[1]+70)))
    print("  '左栏' ink:", ink("artifacts/shot/dual_prev.png", (p[0]+10, p[1], p[0]+250, p[1]+70)))

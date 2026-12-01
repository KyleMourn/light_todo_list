# 生成「桌面卡 vs 预览卡」并排 2 倍放大图，并量双栏预览卡矩形
import sys
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
def card(png, ymin, ymax, wmin=300):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35)<=14 and abs(px[x,y][1]-35)<=14 and abs(px[x,y][2]-42)<=16
    ys = [y for y in range(ymin, min(ymax, H)) if sum(1 for x in range(0, W, 2) if ok(x, y)) >= 100]
    if not ys: return None
    y0, y1 = ys[0], ys[-1]
    xs = [x for x in range(W) if sum(1 for y in range(y0, y1, 3) if ok(x, y)) >= (y1-y0)/6]
    return (min(xs), y0, max(xs), y1)
D = card("artifacts/shot/hp1.png", 1150, 2050)
P = card("artifacts/shot/prev_g.png", 400, 1200)
# 裁剪对齐：两张卡都裁成「卡片外框」，再并排
def crop(png, r): return Image.open(png).convert("RGB").crop((r[0], r[1], r[2]+1, r[3]+1))
a = crop("artifacts/shot/hp1.png", D); b = crop("artifacts/shot/prev_g.png", P)
t = Image.new("RGB", (a.width + b.width + 12, max(a.height, b.height)), (255,255,255))
t.paste(a, (0,0)); t.paste(b, (a.width+12, 0))
t.resize((int(t.width*1.6), int(t.height*1.6)), Image.LANCZOS).save("artifacts/shot/classic_pair.png")
print("classic: 桌面", a.size, "预览", b.size, "-> classic_pair.png", t.size)
# 双栏预览卡（若已截图）
import os
if os.path.exists("artifacts/shot/dual_prev2.png"):
    DP = card("artifacts/shot/dual_prev2.png", 400, 1300)
    DH = card("artifacts/shot/hp1.png", 300, 1300)
    print("双栏桌面卡 rect:", DH, "w", DH[2]-DH[0]+1, "h", DH[3]-DH[1]+1)
    if DP: print("双栏预览卡 rect:", DP, "w", DP[2]-DP[0]+1, "h", DP[3]-DP[1]+1)
    else: print("双栏预览卡未定位到（可能不在该页）")

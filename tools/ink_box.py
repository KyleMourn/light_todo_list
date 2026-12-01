import sys
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
def ink(png, box, lo=110):
    im = Image.open(png).convert("RGB").crop(box); px = im.load(); xs=[]; ys=[]
    for y in range(im.height):
        for x in range(im.width):
            if min(px[x,y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (box[0]+min(xs), box[1]+min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)
# 桌面双栏卡（hp1.png）：left_add 盒 [375,624][432,670]，right_add 盒 [750,624][807,670]
print("desktop dual left  '+' :", ink("artifacts/shot/hp1.png", (368,616,440,678)))
print("desktop dual right '+' :", ink("artifacts/shot/hp1.png", (743,616,815,678)))
print("desktop dual 标题 '左栏':", ink("artifacts/shot/hp1.png", (72,616,368,678)))
# 双栏预览（dual_prev.png）
print("preview dual left  '+' :", ink("artifacts/shot/dual_prev.png", (250,570,330,640)))
print("preview dual 标题       :", ink("artifacts/shot/dual_prev.png", (70,570,260,640)))

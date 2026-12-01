# 逐行统计「深色卡片色」像素数，精确定位预览卡片的上下边界与内部区块。
from PIL import Image
import sys

im = Image.open(r"artifacts/shot/app_preview3.png").convert("RGB")
px = im.load()
BG = (0x23, 0x23, 0x2A)
X0, X1 = 55, 420
print("y     darkpx  inkpx")
for y in range(480, 1320, 4):
    dark = sum(1 for x in range(X0, X1) if abs(px[x,y][0]-BG[0])+abs(px[x,y][1]-BG[1])+abs(px[x,y][2]-BG[2]) <= 14)
    ink  = sum(1 for x in range(X0, X1) if min(px[x,y]) >= 120)
    if dark or ink:
        print(f"{y:5} {dark:6} {ink:6}")

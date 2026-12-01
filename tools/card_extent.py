# 量「深色卡片」在截图里的实际上下边界与内部空白带（用于对比预览卡与桌面真实卡的高度）。
from PIL import Image
import sys

img_path, x0, x1, y0, y1 = sys.argv[1], *map(int, sys.argv[2:6])
im = Image.open(img_path).convert("RGB")
px = im.load()
BG = (0x23, 0x23, 0x2A)

def dark(y):
    return sum(1 for x in range(x0, x1) if abs(px[x,y][0]-BG[0])+abs(px[x,y][1]-BG[1])+abs(px[x,y][2]-BG[2]) <= 14)

rows = [y for y in range(y0, y1) if dark(y) > (x1-x0)//2]
print(img_path, "dark rows:", (min(rows), max(rows), max(rows)-min(rows)+1) if rows else None, "of", (x1-x0))
# 内部「纯背景带」（整行都是背景色，没有文字）——行与行之间的空隙
bands, start = [], None
for y in range(min(rows), max(rows)+1):
    full = dark(y) >= (x1-x0) - 6
    if full and start is None: start = y
    if not full and start is not None:
        bands.append((start, y-1, y-start)); start = None
if start is not None: bands.append((start, max(rows), max(rows)-start+1))
print("pure-background bands (y0,y1,h):", bands)

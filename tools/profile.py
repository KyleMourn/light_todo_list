# 沿竖直线/水平线看深色区域的实际范围，确认双栏桌面卡的真实高度与宽度
import sys
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
im = Image.open("artifacts/shot/hp1.png").convert("RGB"); px = im.load(); W, H = im.size
dark = lambda x, y: abs(px[x,y][0]-35)<=16 and abs(px[x,y][1]-35)<=16 and abs(px[x,y][2]-42)<=18
# 竖直剖面：x=440（双栏卡中部，经典卡 x 范围之外）
prev = None
for y in range(560, 2100):
    d = dark(440, y)
    if d != prev:
        print(f"x=440 y={y}: {'深' if d else '浅'}")
        prev = d
# 水平剖面：y=700（双栏卡上半）
prev = None
for x in range(0, W):
    d = dark(x, 700)
    if d != prev:
        print(f"y=700 x={x}: {'深' if d else '浅'}")
        prev = d
# 水平剖面：y=1200（双栏卡下半，若卡高 672 则此处仍是卡内）
prev = None
for x in range(0, W):
    d = dark(x, 1200)
    if d != prev:
        print(f"y=1200 x={x}: {'深' if d else '浅'}")
        prev = d

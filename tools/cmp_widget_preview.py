# 对比「桌面真实卡片」与「App 内预览卡片」的像素差异，输出并排图供人工核对。
import sys
from PIL import Image

real = Image.open(r"artifacts/shot/classic2.png")
app = Image.open(r"artifacts/shot/app_preview_full.png")

wc = real.crop((62, 1267, 416, 1939))   # 桌面经典卡：#5
ac = app.crop((60, 509, 414, 1004))     # 应用内预览卡

H = min(wc.height, ac.height, 330)
wc2 = wc.crop((0, 0, 354, H))
ac2 = ac.crop((0, 0, 354, H))

canvas = Image.new("RGB", (354 * 2 + 20, H), (255, 255, 255))
canvas.paste(wc2, (0, 0))
canvas.paste(ac2, (374, 0))
canvas.save("artifacts/shot/cmp_cards.png")

wpx, apx = wc2.load(), ac2.load()
diff = 0
rows = {}
for y in range(H):
    rowdiff = 0
    for x in range(354):
        r1, g1, b1 = wpx[x, y][:3]
        r2, g2, b2 = apx[x, y][:3]
        if abs(r1 - r2) + abs(g1 - g2) + abs(b1 - b2) > 30:
            diff += 1
            rowdiff += 1
    if rowdiff > 2:
        rows[y] = rowdiff
print("real card size:", wc.size, " app preview size:", ac.size)
print("compared height:", H)
print("differing pixels:", diff, "=", round(100.0 * diff / (354 * H), 2), "%")
bands = []
last = None
start = None
for y in sorted(rows):
    if last is None or y - last > 3:
        if start is not None:
            bands.append((start, last))
        start = y
    last = y
if start is not None:
    bands.append((start, last))
print("differing row bands (y ranges):", bands[:20])

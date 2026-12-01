# 把预览卡片上移若干像素后再比对，找出「预览比真实卡片整体偏下」的确切偏移量。
from PIL import Image
real = Image.open(r"artifacts/shot/classic2.png").crop((62, 1267, 416, 1939))
app = Image.open(r"artifacts/shot/app_preview_full.png").crop((60, 509, 414, 1004))
H, W = 300, 354
def diff(shift):
    n = 0
    for y in range(H):
        for x in range(W):
            a = real.load()[x, y][:3]
            yy = y + shift
            if yy >= app.height:
                continue
            b = app.load()[x, yy][:3]
            if abs(a[0]-b[0]) + abs(a[1]-b[1]) + abs(a[2]-b[2]) > 30:
                n += 1
    return n
for s in range(-10, 13, 2):
    print("shift preview by", s, "px ->", diff(s), "diff px")

# 把「桌面真实卡片」和「App 内预览卡片」的标题、首行分别放大 4 倍并排，肉眼核对字重/字号/位置。
from PIL import Image

real = Image.open(r"artifacts/shot/classic2.png").convert("RGB")
app = Image.open(r"artifacts/shot/app_preview_full.png").convert("RGB")

# (名称, 真实卡片坐标, 预览卡片坐标) —— 都已换算成整图坐标
pairs = [
    ("title", (104, 1273, 400, 1320), (102, 515, 398, 568)),
    ("row1",  (74, 1319, 410, 1400), (72, 567, 408, 652)),
]

Z = 4
tiles = []
for name, rb, ab in pairs:
    r = real.crop(rb)
    a = app.crop(ab)
    h = max(r.height, a.height)
    w = max(r.width, a.width) + 12
    tile = Image.new("RGB", (w * 2 + 24, h), (255, 255, 255))
    tile.paste(r, (0, 0))
    tile.paste(a, (w + 24, 0))
    tiles.append((name, tile.resize((tile.width * Z, tile.height * Z), Image.NEAREST)))

W = max(t.width for _, t in tiles)
H = sum(t.height for _, t in tiles) + 20 * (len(tiles) - 1)
canvas = Image.new("RGB", (W, H), (255, 255, 255))
y = 0
for _, t in tiles:
    canvas.paste(t, (0, y))
    y += t.height + 20
canvas.save("artifacts/shot/cmp_zoom.png")

# 顺便统计标题条带的墨迹像素数（字重差异会让它明显不同）
BG = (0x23, 0x23, 0x2A)
def ink(im, box):
    c = im.crop(box)
    p = c.load()
    return sum(1 for y in range(c.height) for x in range(c.width)
               if abs(p[x, y][0]-BG[0]) + abs(p[x, y][1]-BG[1]) + abs(p[x, y][2]-BG[2]) > 40)
print("title ink  real:", ink(real, (104, 1273, 400, 1320)), " app:", ink(app, (102, 515, 398, 568)))
print("row1  ink  real:", ink(real, (74, 1319, 410, 1400)), " app:", ink(app, (72, 567, 408, 652)))

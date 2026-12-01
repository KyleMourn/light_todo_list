# 8 倍放大对比「桌面真实卡片」与「App 内预览卡片」第一行的圆圈与文字。
from PIL import Image

real = Image.open(r"artifacts/shot/classic2.png").convert("RGB")
app = Image.open(r"artifacts/shot/app_preview2.png").convert("RGB")

# 卡片相对坐标下的同一区域：圆圈 + Call
box = (10, 50, 220, 130)
rb = (62 + box[0], 1267 + box[1], 62 + box[2], 1267 + box[3])
ab = (60 + box[0], 509 + box[1], 60 + box[2], 509 + box[3])
r = real.crop(rb)
a = app.crop(ab)

Z = 6
tile = Image.new("RGB", (r.width * 2 + 20, r.height), (255, 255, 255))
tile.paste(r, (0, 0))
tile.paste(a, (r.width + 20, 0))
big = tile.resize((tile.width * Z, tile.height * Z), Image.NEAREST)
big.save("artifacts/shot/cmp_circle.png")

# 用不同阈值量圆圈墨迹高度，确认不是我阈值选错
def circle_ink(im, origin, thresh):
    c = im.crop((origin[0] + 10, origin[1] + 50, origin[0] + 92, origin[1] + 135))
    p = c.load()
    ys = [y for y in range(c.height) for x in range(c.width)
          if min(p[x, y]) > thresh]
    return (max(ys) - min(ys) + 1) if ys else 0

for t in (60, 80, 100, 120):
    print("thresh", t, "circle ink height  real:", circle_ink(real, (62, 1267), t),
          " preview:", circle_ink(app, (60, 509), t))
print("sizes real", r.size, "preview", a.size)

# 只量标题里的拉丁部分「#5」，与 CJK「卡片」分开比较——用来判定两侧字体是否不同。
from PIL import Image
real = Image.open(r"artifacts/shot/classic2.png").convert("RGB")
app = Image.open(r"artifacts/shot/app_preview3.png").convert("RGB")
R, A = (62, 1267), (60, 509)

def bbox(im, o, box, lo=110):
    c = im.crop((o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3]))
    p = c.load(); xs, ys = [], []
    for y in range(c.height):
        for x in range(c.width):
            if min(p[x, y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (box[0]+min(xs), box[1]+min(ys), box[0]+max(xs), box[1]+max(ys),
            max(xs)-min(xs)+1, max(ys)-min(ys)+1)

# 逐列墨迹，找出 CJK 与拉丁之间的空隙
def col_ink(im, o, y0, y1, x0, x1):
    out = []
    for x in range(x0, x1):
        n = sum(1 for y in range(y0, y1) if min(im.getpixel((o[0]+x, o[1]+y))) >= 110)
        out.append(n)
    return out

print("REAL title col ink (x40-180):", col_ink(real, R, 0, 58, 40, 180))
print("APP  title col ink (x40-180):", col_ink(app, A, 0, 58, 40, 180))
for name, box in [("CJK 卡片", (44, 0, 116, 58)), ("latin #5", (116, 0, 180, 58))]:
    print(f"{name:10} real={bbox(real, R, box)}  app={bbox(app, A, box)}")

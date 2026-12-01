# 干净地量两张卡的元素（避开圆角外框）：标题、加号、两行圆圈/文字。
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

regions = [
    ("title(no corner)", (60, 0, 280, 60)),
    ("plus",             (280, 0, 352, 60)),
    ("row1",             (8, 55, 350, 135)),
    ("row2",             (8, 135, 350, 235)),
]
print(f"{'element':18} | {'REAL (x0,y0,x1,y1,w,h)':30} | {'PREVIEW':30} | delta_y")
for n, b in regions:
    r, a = bbox(real, R, b), bbox(app, A, b)
    d = (a[1]-r[1]) if (r and a) else None
    print(f"{n:18} | {str(r):30} | {str(a):30} | {d}")

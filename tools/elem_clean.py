# 避开卡片圆角处的白色背景，重新量两张卡的元素（重点：标题与「＋」）。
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
    ("title_text",  (40, 4, 275, 60)),
    ("plus(＋)",     (270, 4, 344, 60)),
    ("row1",        (8, 60, 344, 140)),
    ("row2",        (8, 140, 344, 230)),
]
print(f"{'element':12} | {'REAL (x0,y0,x1,y1,w,h)':30} | {'PREVIEW':30} | dy")
for n, b in regions:
    r, a = bbox(real, R, b), bbox(app, A, b)
    dy = (a[1]-r[1]) if (r and a) else None
    print(f"{n:12} | {str(r):30} | {str(a):30} | {dy}")

# 「＋」单独放大成 ASCII 看形状
def art(im, o, box, step=2, thresh=100):
    c = im.crop((o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3]))
    p = c.load(); out = []
    for y in range(0, c.height, step):
        out.append("".join("#" if min(p[x, y]) >= thresh else ("+" if min(p[x, y]) >= 55 else ".") for x in range(0, c.width, step)))
    return out
Rr, Aa = art(real, R, (270, 4, 344, 60)), art(app, A, (270, 4, 344, 60))
print("\nREAL plus region                      | PREVIEW plus region")
for i in range(max(len(Rr), len(Aa))):
    print(f"{Rr[i] if i < len(Rr) else '':38} | {Aa[i] if i < len(Aa) else ''}")

# 参数化对比：real 截图 vs 预览截图（卡片相对坐标）。
import sys
from PIL import Image
rp, ap, rx, ry, ax, ay = sys.argv[1], sys.argv[2], *map(int, sys.argv[3:8])
real = Image.open(rp).convert("RGB"); app = Image.open(ap).convert("RGB")
R, A = (rx, ry), (ax, ay)

def bbox(im, o, box, lo=110):
    c = im.crop((o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3]))
    p = c.load(); xs, ys = [], []
    for y in range(c.height):
        for x in range(c.width):
            if min(p[x, y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (box[0]+min(xs), box[1]+min(ys), box[0]+max(xs), box[1]+max(ys),
            max(xs)-min(xs)+1, max(ys)-min(ys)+1)

regions = [("title", (40, 4, 275, 60)), ("plus", (270, 4, 344, 60)),
           ("row1", (8, 60, 344, 140)), ("row2", (8, 140, 344, 230))]
print(f"{'element':8} | {'REAL (x0,y0,x1,y1,w,h)':30} | {'PREVIEW':30} | dy")
for n, b in regions:
    r, a = bbox(real, R, b), bbox(app, A, b)
    print(f"{n:8} | {str(r):30} | {str(a):30} | {(a[1]-r[1]) if (r and a) else None}")

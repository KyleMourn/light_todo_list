# 修复后：把 App 预览卡（c5_ap.png）与桌面真实卡（classic2.png）并排放大对比。
from PIL import Image
real = Image.open(r"artifacts/shot/classic2.png").convert("RGB")   # 桌面卡片，origin (62,1267)
app  = Image.open(r"artifacts/shot/c5_ap.png").convert("RGB")      # 预览卡片，origin (60,509)
R = real.crop((62, 1267, 62+354, 1267+300))
A = app.crop((60, 509, 60+354, 509+300))
Z = 2
tile = Image.new("RGB", (354*2+16, 300), (255, 255, 255))
tile.paste(R, (0, 0)); tile.paste(A, (354+16, 0))
tile.resize((tile.width*Z, tile.height*Z), Image.NEAREST).save("artifacts/shot/cmp_after.png")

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
print(f"{'element':8} | {'WIDGET (x0,y0,x1,y1,w,h)':30} | {'PREVIEW':30} | dy")
for n, b in regions:
    r, a = bbox(real, (62, 1267), b), bbox(app, (60, 509), b)
    print(f"{n:8} | {str(r):30} | {str(a):30} | {(a[1]-r[1]) if (r and a) else None}")

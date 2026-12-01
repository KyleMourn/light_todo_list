# 干净地量出两张卡里每个元素的墨迹包围盒（卡片相对坐标），避免相邻元素污染。
from PIL import Image

real = Image.open(r"artifacts/shot/classic2.png").convert("RGB")
app = Image.open(r"artifacts/shot/app_preview2.png").convert("RGB")
REAL = (62, 1267)
APP = (60, 509)

def bbox(im, origin, box, lo=120, hi=255):
    """在卡片相对 box 里找「亮」像素包围盒；返回 (x0,y0,x1,y1,w,h) 或 None。"""
    c = im.crop((origin[0]+box[0], origin[1]+box[1], origin[0]+box[2], origin[1]+box[3]))
    p = c.load()
    xs, ys = [], []
    for y in range(c.height):
        for x in range(c.width):
            r, g, b = p[x, y]
            if min(r, g, b) >= lo:
                xs.append(x); ys.append(y)
    if not xs: return None
    return (box[0]+min(xs), box[1]+min(ys), box[0]+max(xs), box[1]+max(ys),
            max(xs)-min(xs)+1, max(ys)-min(ys)+1)

regions = [
    ("title_text",  (40, 0, 270, 58)),
    ("plus",        (285, 0, 350, 58)),
    ("r1_circle",   (0, 45, 70, 140)),
    ("r1_label",    (75, 45, 300, 140)),
    ("r2_circle",   (0, 140, 70, 230)),
    ("r2_label",    (75, 140, 300, 230)),
]
print(f"{'element':11} | {'REAL (x0,y0,x1,y1,w,h)':30} | {'PREVIEW (x0,y0,x1,y1,w,h)':30}")
for name, box in regions:
    print(f"{name:11} | {str(bbox(real, REAL, box)):30} | {str(bbox(app, APP, box)):30}")

# 纵向墨迹剖面（每行墨迹像素数），看行与行之间的空隙落在哪
def profile(im, origin, x0, x1, y0, y1):
    c = im.crop((origin[0]+x0, origin[1]+y0, origin[0]+x1, origin[1]+y1))
    p = c.load()
    return [sum(1 for x in range(c.width) if min(p[x, y]) >= 120) for y in range(c.height)]

pr = profile(real, REAL, 0, 354, 0, 260)
pa = profile(app, APP, 0, 354, 0, 260)
print("\ny(rel) real preview   (墨迹像素数)")
for y in range(0, 260, 2):
    print(f"{y:4} {pr[y]:5} {pa[y]:5}")

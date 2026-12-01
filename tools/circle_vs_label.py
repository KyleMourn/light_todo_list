# 分开量「圆圈」与「文字」的墨迹上下缘，判断圆圈相对首行文字是否偏高。
from PIL import Image
real = Image.open(r"artifacts/shot/classic2.png").convert("RGB")
app = Image.open(r"artifacts/shot/app_preview3.png").convert("RGB")
R, A = (62, 1267), (60, 509)

def ink(im, o, box, lo=110):
    c = im.crop((o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3]))
    p = c.load(); xs, ys = [], []
    for y in range(c.height):
        for x in range(c.width):
            if min(p[x, y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (box[0]+min(xs), box[1]+min(ys), box[0]+max(xs), box[1]+max(ys))

for nm, box_c, box_l in [("row1", (8, 55, 68, 135), (70, 55, 200, 135)),
                         ("row2", (8, 140, 68, 230), (70, 140, 200, 230))]:
    rc, ra = ink(real, R, box_c), ink(real, R, box_l)
    ac, aa = ink(app, A, box_c), ink(app, A, box_l)
    print(f"{nm} circle real={rc} preview={ac}")
    print(f"{nm} label  real={ra} preview={aa}")
    print("   circle centre vs label centre (dy): real",
          (rc[1]+rc[3])//2 - (ra[1]+ra[3])//2, " preview", (ac[1]+ac[3])//2 - (aa[1]+aa[3])//2)
    print("   circle top vs label top  (dy): real", rc[1]-ra[1], " preview", ac[1]-aa[1])

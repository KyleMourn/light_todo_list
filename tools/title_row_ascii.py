# 把两张卡的标题行整条打成 ASCII（step=4），定位「＋」到底在哪、多大。
from PIL import Image
real = Image.open(r"artifacts/shot/classic2.png").convert("RGB")
app = Image.open(r"artifacts/shot/app_preview3.png").convert("RGB")

def ascii_row(im, origin, y0, y1, x0=0, x1=354, step=4, thresh=100):
    lines = []
    for y in range(y0, y1, step):
        s = ""
        for x in range(x0, x1, step):
            m = min(im.getpixel((origin[0]+x, origin[1]+y)))
            s += "#" if m >= thresh else ("+" if m >= 55 else ".")
        lines.append(f"y{y:03} {s}")
    return lines

R = ascii_row(real, (62, 1267), 0, 60)
A = ascii_row(app, (60, 509), 0, 60)
print("REAL title row (x0-354, step4)                    |  PREVIEW title row")
for i in range(max(len(R), len(A))):
    print(f"{R[i] if i < len(R) else '':52} | {A[i] if i < len(A) else ''}")

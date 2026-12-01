# 把「桌面真实卡片」与「App 预览卡片」里的圆圈控件区域打成 ASCII 图，直接看形状与大小。
from PIL import Image

real = Image.open(r"artifacts/shot/classic2.png").convert("RGB")
app = Image.open(r"artifacts/shot/app_preview2.png").convert("RGB")

def ascii_art(im, box, step=2, thresh=90):
    c = im.crop(box)
    p = c.load()
    lines = []
    for y in range(0, c.height, step):
        row = ""
        for x in range(0, c.width, step):
            m = max(p[x, y])
            row += "#" if m > thresh else ("+" if m > 45 else ".")
        lines.append(row)
    return lines

real_box = (74, 1325, 146, 1388)     # 真实卡片圆圈控件（屏幕坐标）
preview_box = (72, 573, 144, 645)    # 预览卡片圆圈控件（屏幕坐标）
R = ascii_art(real, real_box)
A = ascii_art(app, preview_box)
print("REAL circle view 72x63   step=2 (px)      |  PREVIEW circle view 72x72")
for i in range(max(len(R), len(A))):
    print(f"{R[i] if i < len(R) else '':36} | {A[i] if i < len(A) else ''}")

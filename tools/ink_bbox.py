# 测量「桌面真实卡片」与「App 内预览卡片」里同一段文字/圆圈的墨迹包围盒，判断字是否同样大小、位置差多少。
from PIL import Image

real = Image.open(r"artifacts/shot/classic2.png").convert("RGB")
app = Image.open(r"artifacts/shot/app_preview2.png").convert("RGB")

# 卡片左上角（整图坐标）
REAL_ORIGIN = (62, 1267)
APP_ORIGIN = (60, 509)

def bbox(im, origin, box, thresh=110):
    """在 box（卡片相对坐标）里找亮像素（文字/圆圈）的包围盒，返回卡片相对坐标。"""
    c = im.crop((origin[0] + box[0], origin[1] + box[1], origin[0] + box[2], origin[1] + box[3]))
    p = c.load()
    xs, ys = [], []
    for y in range(c.height):
        for x in range(c.width):
            r, g, b = p[x, y]
            if r > thresh and g > thresh and b > thresh:
                xs.append(x); ys.append(y)
    if not xs:
        return None
    return (box[0] + min(xs), box[1] + min(ys), box[0] + max(xs), box[1] + max(ys),
            max(xs) - min(xs) + 1, max(ys) - min(ys) + 1)

targets = {
    "title_text(卡片#5)": (30, 0, 300, 58),
    "plus(+ / ＋)":       (270, 0, 350, 58),
    "circle_row1":        (5, 50, 90, 130),
    "label_row1(Call)":   (80, 50, 340, 130),
}
print(f"{'target':22} {'real(x0,y0,x1,y1,w,h)':34} {'preview(x0,y0,x1,y1,w,h)':34}")
for name, box in targets.items():
    r = bbox(real, REAL_ORIGIN, box)
    a = bbox(app, APP_ORIGIN, box)
    print(f"{name:22} {str(r):34} {str(a):34}")

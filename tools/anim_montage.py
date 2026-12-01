# 拼图：修复前(anim6) vs FINAL8(无六项+bare push) vs AB8(加回六项+bare push)，各取 f1..f6
import os
from PIL import Image, ImageDraw
L = "artifacts/shot/"
rows = [("BEFORE anim6 (6 items + makeCustomAnimation)", "anim6_push_r0_f%d.png"),
        ("FINAL8 (no 6 items + bare push)", "FINAL8_dense_f%d.png"),
        ("AB8 (6 items + bare push)", "AB8_dense_f%d.png")]
W = 380
def load(p):
    im = Image.open(L + p).convert("RGB")
    return im.resize((W, int(im.height * W / im.width)))
cellH = None
for _, pat in rows:
    p = L + (pat % 1)
    if os.path.exists(p): cellH = load(pat % 1).height
out = Image.new("RGB", (W * 6, (cellH + 22) * len(rows)), (20, 20, 20))
d = ImageDraw.Draw(out)
for r, (label, pat) in enumerate(rows):
    y = r * (cellH + 22)
    d.text((6, y + 5), label, fill=(255, 255, 0))
    for c in range(6):
        p = L + (pat % (c + 1))
        if not os.path.exists(p): continue
        out.paste(load(pat % (c + 1)), (c * W, y + 22))
        d.text((c * W + 6, y + 24), "f%d" % (c + 1), fill=(0, 255, 255))
out.save(L + "ab_montage.png")
print("saved", L + "ab_montage.png", out.size)
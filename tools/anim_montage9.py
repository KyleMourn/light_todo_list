import os
from PIL import Image, ImageDraw
L = "artifacts/shot/"; W = 420
sets = [("A_w10t1 window=10 f1-f6", "A_w10t1_f%d.png", 6),
        ("FINAL8 fast f1-f6", "FINAL8_dense_f%d.png", 6)]
def load(p):
    im = Image.open(L + p).convert("RGB")
    return im.resize((W, int(im.height * W / im.width)))
h = load("A_w10t1_f1.png").height
out = Image.new("RGB", (W * 6, (h + 20) * 2), (15, 15, 15))
d = ImageDraw.Draw(out)
for r, (label, pat, n) in enumerate(sets):
    y = r * (h + 20); d.text((6, y + 4), label, fill=(255, 255, 0))
    for c in range(n):
        p = L + (pat % (c + 1))
        if os.path.exists(p): out.paste(load(pat % (c + 1)), (c * W, y + 20))
        d.text((c * W + 6, y + 22), "f%d" % (c + 1), fill=(0, 255, 255))
out.save(L + "probe9A_frames.png"); print("saved", out.size)
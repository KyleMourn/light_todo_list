import sys, os
from PIL import Image, ImageDraw
pref, n, out = sys.argv[1], int(sys.argv[2]), sys.argv[3]
L = "artifacts/shot/"; W = 380
ims = [Image.open("%s%s_f%02d.png" % (L, pref, i)).convert("RGB") for i in range(1, n + 1) if os.path.exists("%s%s_f%02d.png" % (L, pref, i))]
h = int(ims[0].height * W / ims[0].width)
o = Image.new("RGB", (W * len(ims), h + 22), (15, 15, 15)); d = ImageDraw.Draw(o)
for c, im in enumerate(ims):
    o.paste(im.resize((W, h)), (c * W, 22)); d.text((c * W + 6, 6), "%s f%d" % (pref, c + 1), fill=(255, 255, 0))
o.save(L + out); print("saved", L + out, o.size)
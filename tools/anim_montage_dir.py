from PIL import Image, ImageDraw
import os
L = "artifacts/shot/"; W = 400
names = ["DIRTEST_f%02d.png" % i for i in range(1, 8)]
ims = [Image.open(L + n).convert("RGB") for n in names if os.path.exists(L + n)]
h = int(ims[0].height * W / ims[0].width)
out = Image.new("RGB", (W * len(ims), h + 20), (15, 15, 15)); d = ImageDraw.Draw(out)
for c, im in enumerate(ims):
    out.paste(im.resize((W, h)), (c * W, 20)); d.text((c * W + 6, 5), names[c][8:10], fill=(255, 255, 0))
out.save(L + "dirtest_montage.png"); print("saved", out.size)
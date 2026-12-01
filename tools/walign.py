import sys
from collections import Counter
from PIL import Image, ImageChops

def card_box(path):
    im = Image.open(path).convert('RGB')
    w, h = im.size
    px = im.load()
    border = [px[x, y] for y in (0, 1, 2) for x in range(0, w, 4)]
    bg = Counter(border).most_common(1)[0][0]
    xs, ys = [], []
    for y in range(0, h, 2):
        for x in range(0, w, 2):
            r, g, b = px[x, y]
            if abs(r-bg[0]) + abs(g-bg[1]) + abs(b-bg[2]) > 40:
                xs.append(x); ys.append(y)
    box = (min(xs), min(ys), max(xs)+1, max(ys)+1)
    print(path, 'bg', bg, 'box', box, 'wh', (box[2]-box[0], box[3]-box[1]))
    return im, box

a, ba = card_box(sys.argv[1])
b, bb = card_box(sys.argv[2])
ca = a.crop(ba)
cb = b.crop(bb).resize(ca.size, Image.LANCZOS)
blend = Image.blend(ca, cb, 0.5)
diff = ImageChops.difference(ca, cb).point(lambda v: min(255, v * 4))
W, H = ca.size
out = Image.new('RGB', (W, H*4 + 30), (20, 20, 20))
out.paste(ca, (0, 0)); out.paste(cb, (0, H+10))
out.paste(blend, (0, 2*H+20)); out.paste(diff, (0, 3*H+30))
out.save(sys.argv[3])
print('saved', sys.argv[3], out.size)
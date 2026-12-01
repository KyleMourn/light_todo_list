import sys
from PIL import Image

def near(c, t, tol):
    return sum(abs(a-b) for a, b in zip(c, t)) <= tol

def find_card(path, probe_x, card, bg, tol=30):
    im = Image.open(path).convert('RGB'); px = im.load(); w, h = im.size
    top = None
    for y in range(h):
        if near(px[probe_x, y], card, tol) and all(near(px[probe_x, y+k], card, tol) for k in range(0, 24, 4)):
            top = y; break
    bot = None
    for y in range(h-1, -1, -1):
        if near(px[probe_x, y], card, tol) and all(near(px[probe_x, y-k], card, tol) for k in range(0, 24, 4)):
            bot = y; break
    return im, top, bot

def ink_rows(im, x1, x2, y1, y2, lum=185, minh=4):
    px = im.load(); out = []; start = None; prof = []
    for y in range(y1, y2):
        n = sum(1 for x in range(x1, x2) if 0.299*px[x,y][0]+0.587*px[x,y][1]+0.114*px[x,y][2] > lum)
        prof.append(n)
    for i, n in enumerate(prof + [0]):
        if n > 2 and start is None: start = i
        elif n <= 2 and start is not None:
            if i - start >= minh: out.append((start, i, i - start))
            start = None
    return out

specs = [('DESKTOP', sys.argv[1], 600, (73, 117, 130), (80, 151, 173)),
         ('APP    ', sys.argv[2], 600, (172, 172, 178), (242, 242, 247))]
for name, path, probe, card, bg in specs:
    im, top, bot = find_card(path, probe, card, bg)
    px = im.load(); w, h = im.size
    row = top + 60
    xs = [x for x in range(w) if near(px[x, row], card, 40)]
    left, right = (min(xs), max(xs)) if xs else (None, None)
    print('%s card y=%s..%s  x=%s..%s  size=%sx%s' % (name, top, bot, left, right,
          (right-left+1) if xs else 0, (bot-top+1) if top is not None and bot is not None else 0))
    b = ink_rows(im, left+40, left+300, top, bot)
    print('   ink rows from card top:', [(a - top, hh) for a, e, hh in b])
    if len(b) > 1:
        print('   gaps between row tops:', [b[i+1][0]-b[i][0] for i in range(len(b)-1)])
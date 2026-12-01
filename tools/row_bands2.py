import sys
from collections import Counter
from PIL import Image

def bands(path, x1, x2, sample, thresh=70):
    im = Image.open(path).convert('RGB')
    px = im.load()
    bg = px[sample[0], sample[1]]
    w, h = im.size
    rows = []
    for y in range(h):
        n = 0
        for x in range(x1, min(x2, w)):
            r, g, b = px[x, y]
            if abs(r-bg[0]) + abs(g-bg[1]) + abs(b-bg[2]) > thresh:
                n += 1
        rows.append(n)
    out, start = [], None
    for y, n in enumerate(rows + [0]):
        if n > 3 and start is None:
            start = y
        elif n <= 3 and start is not None:
            if y - start >= 8:
                out.append((start, y, y - start))
            start = None
    print(path, 'bodybg', bg, 'size', (w, h))
    for i, (a, b, hh) in enumerate(out):
        print('  band%d y=%d..%d h=%d c=%d' % (i, a, b, hh, (a + b) // 2))
    return out

d = bands(sys.argv[1], 150, 600, (600, 8))
a = bands(sys.argv[2], 150, 600, (600, 8))
print('desk row centers', [ (x[0]+x[1])//2 for x in d ])
print('app  row centers', [ (x[0]+x[1])//2 for x in a ])
print('desk card top/bottom', d[0][0] if d else None, d[-1][1] if d else None)
print('app  card top/bottom', a[0][0] if a else None, a[-1][1] if a else None)
print('desk last ink gap to bottom', (Image.open(sys.argv[1]).size[1]) - d[-1][1])
print('app  last ink gap to bottom', (Image.open(sys.argv[2]).size[1]) - a[-1][1])
print('desk top gap', d[0][0], 'app top gap', a[0][0])
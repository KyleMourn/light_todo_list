import sys
from collections import Counter
from PIL import Image

def bands(path, x1, x2, thresh=40):
    im = Image.open(path).convert('RGB')
    w, h = im.size
    px = im.load()
    border = [px[x, y] for y in (0, 1, 2) for x in range(0, w, 4)]
    bg = Counter(border).most_common(1)[0][0]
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
        if n > 2 and start is None:
            start = y
        elif n <= 2 and start is not None:
            if y - start >= 6:
                out.append((start, y, y - start))
            start = None
    print(path, 'bg', bg)
    for i, (a, b, hh) in enumerate(out):
        print('  band%d y=%d..%d h=%d center=%d' % (i, a, b, hh, (a + b) // 2))
    return [ (a+b)//2 for a,b,_ in out ]

dg = bands(sys.argv[1], int(sys.argv[3]), int(sys.argv[4]))
ap = bands(sys.argv[2], int(sys.argv[3]), int(sys.argv[4]))
print('desk centers', dg)
print('app  centers', ap)
print('delta (app-desk)', [b - a for a, b in zip(dg, ap)])
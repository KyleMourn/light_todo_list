import sys
from PIL import Image

def bands(path, x1, x2, sample, thresh=45, minh=8):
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
            if y - start >= minh:
                out.append((start, y, y - start, (start + y) // 2))
            start = None
    print(path, 'cardbody', bg)
    for i, (a, b, hh, c) in enumerate(out):
        print('  band%d y=%d..%d h=%d c=%d' % (i, a, b, hh, c))
    return out

print('--- left column text rows (x 150..600) ---')
d = bands(sys.argv[1], 150, 600, (1150, 430))
a = bands(sys.argv[2], 150, 600, (1150, 430))
if len(d) >= 2 and len(a) >= 2:
    print('desk first-row text h =', d[0][2], ' app =', a[0][2], ' ratio =', round(a[0][2] / d[0][2], 3))
    print('desk row-pitch (c1-c0) =', d[1][3] - d[0][3] if len(d) > 1 else None, ' app =', a[1][3] - a[0][3] if len(a) > 1 else None)
    print('desk first ink y =', d[0][0], ' app =', a[0][0])
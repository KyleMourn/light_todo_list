import sys
from collections import Counter
from PIL import Image

def profile(path, x1, x2, thresh=26, minh=6):
    im = Image.open(path).convert('RGB')
    px = im.load()
    w, h = im.size
    counts = []
    for y in range(h):
        c = Counter(px[x, y] for x in range(x1, min(x2, w)))
        bg = c.most_common(1)[0][0]
        n = sum(1 for x in range(x1, min(x2, w)) if sum(abs(a-b) for a, b in zip(px[x, y], bg)) > thresh)
        counts.append(n)
    out, start = [], None
    for y, n in enumerate(counts + [0]):
        if n > 2 and start is None:
            start = y
        elif n <= 2 and start is not None:
            if y - start >= minh:
                out.append((start, y, y - start))
            start = None
    return out, im.size

for path in sys.argv[1:]:
    bands, size = profile(path, 150, 600)
    print(path, size, 'bands(x150-600):')
    for i, (a, b, hh) in enumerate(bands):
        print('   band%d y=%d..%d h=%d' % (i, a, b, hh))
    if bands:
        print('   first ink y=%d  last ink y=%d  span=%d' % (bands[0][0], bands[-1][1], bands[-1][1] - bands[0][0]))
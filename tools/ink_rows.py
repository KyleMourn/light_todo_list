import sys
from PIL import Image

def rows(path, x1, x2, lum=190, minh=5):
    im = Image.open(path).convert('RGB')
    px = im.load()
    w, h = im.size
    prof = []
    for y in range(h):
        n = 0
        for x in range(x1, min(x2, w)):
            r, g, b = px[x, y]
            if 0.299*r + 0.587*g + 0.114*b > lum:
                n += 1
        prof.append(n)
    out, start = [], None
    for y, n in enumerate(prof + [0]):
        if n > 4 and start is None:
            start = y
        elif n <= 4 and start is not None:
            if y - start >= minh:
                out.append((start, y, y - start))
            start = None
    return out

for path in sys.argv[1:]:
    b = rows(path, 150, 600)
    print(path, 'bright rows (x150-600):')
    for i, (a, e, hh) in enumerate(b):
        print('   r%d y=%d..%d h=%d' % (i, a, e, hh))
    if b:
        print('   n=%d first=%d last=%d span=%d' % (len(b), b[0][0], b[-1][1], b[-1][1]-b[0][0]))
        if len(b) > 1:
            print('   pitches:', [b[i+1][0]-b[i][0] for i in range(len(b)-1)])
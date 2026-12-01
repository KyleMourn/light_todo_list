import sys
from PIL import Image

for path in sys.argv[1:]:
    im = Image.open(path).convert('RGB')
    px = im.load()
    print(path, im.size)
    for y in range(20, im.size[1], 60):
        line = []
        for x in (10, 60, 200, 620, 660, 900, 1100, 1180):
            line.append('%d,%d=%s' % (x, y, px[x, y]))
        print('  ', ' '.join(line))
import sys
from PIL import Image
src, out, x1, y1, x2, y2 = sys.argv[1], sys.argv[2], *map(int, sys.argv[3:7])
im = Image.open(src).convert('RGB')
c = im.crop((x1, y1, x2, y2))
c.save(out)
print(out, c.size)
import sys
from PIL import Image
src, x1, y1, x2, y2, out = sys.argv[1], *[int(v) for v in sys.argv[2:6]], sys.argv[6]
Image.open(src).convert('RGB').crop((x1, y1, x2, y2)).save(out)
print('saved', out, Image.open(out).size)
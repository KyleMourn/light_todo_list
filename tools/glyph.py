import sys
from PIL import Image

def glyphs(path, x1, x2, y1, y2, lum=190):
    im = Image.open(path).convert('RGB')
    px = im.load()
    ys = [y for y in range(y1, y2) if sum(1 for x in range(x1, x2) if 0.299*px[x,y][0]+0.587*px[x,y][1]+0.114*px[x,y][2] > lum) > 1]
    xs = [x for x in range(x1, x2) if sum(1 for y in range(y1, y2) if 0.299*px[x,y][0]+0.587*px[x,y][1]+0.114*px[x,y][2] > lum) > 0]
    print('%s ink y=%s..%s (h=%s)  x=%s..%s (w=%s)' % (path, ys[0] if ys else None, ys[-1] if ys else None, (ys[-1]-ys[0]+1) if ys else 0, xs[0] if xs else None, xs[-1] if xs else None, (xs[-1]-xs[0]+1) if xs else 0))

print('--- 微积分 (3 CJK chars) ---')
glyphs(sys.argv[1], 185, 420, 400, 470)
glyphs(sys.argv[2], 185, 420, 380, 460)
print('--- 缩小字间距 (right col, 5 chars) ---')
glyphs(sys.argv[1], 610, 1000, 440, 500)
glyphs(sys.argv[2], 610, 1000, 420, 460)
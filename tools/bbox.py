import sys
from PIL import Image

def box(path, x1, x2, y1, y2, lum=185):
    im = Image.open(path).convert('RGB')
    px = im.load()
    pts = [(x, y) for y in range(y1, y2) for x in range(x1, x2)
           if 0.299*px[x,y][0]+0.587*px[x,y][1]+0.114*px[x,y][2] > lum]
    if not pts: return None
    xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
    return (min(xs), max(xs), min(ys), max(ys))

regions = [('title 学习', 80, 200, 90, 200), ('circle ○', 80, 175, 210, 300), ('微积分', 180, 420, 380, 470), ('+', 480, 580, 90, 200)]
for name, x1, x2, y1, y2 in regions:
    d = box(sys.argv[1], x1, x2, y1, y2)
    a = box(sys.argv[2], x1, x2, y1, y2)
    fd = '%dx%d' % (d[1]-d[0]+1, d[3]-d[2]+1) if d else 'none'
    fa = '%dx%d' % (a[1]-a[0]+1, a[3]-a[2]+1) if a else 'none'
    print('%-12s desk=%-10s app=%-10s  wRatio=%s' % (name, fd, fa,
          round((d[1]-d[0]+1)/(a[1]-a[0]+1), 3) if d and a else '-'))
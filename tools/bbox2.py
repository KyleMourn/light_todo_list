import sys
from PIL import Image
def bbox(im, x1, y1, x2, y2, lum=200):
    px = im.load()
    pts = [(x, y) for y in range(y1, y2) for x in range(x1, x2)
           if 0.299*px[x,y][0]+0.587*px[x,y][1]+0.114*px[x,y][2] > lum]
    if not pts: return None
    xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
    return (min(xs), min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)
im = Image.open('artifacts/shot/ui_settings.png').convert('RGB')
regions = {
  'title 学习':   (85, 660, 215, 730),
  'circle-1 ○':   (90, 740, 150, 795),
  'row-1 这是':   (165, 740, 400, 805),
  'circle-2 ○':   (90, 975, 150, 1030),
  'row-2 微积分': (170, 975, 330, 1040),
}
for k, r in regions.items():
    print('%-14s %s' % (k, bbox(im, *r)))
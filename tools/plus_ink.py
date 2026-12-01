import sys
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
def ink(png, box, lo=110):
    im = Image.open(png).convert("RGB").crop(box); px = im.load(); xs=[]; ys=[]
    for y in range(im.height):
        for x in range(im.width):
            if min(px[x,y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (box[0]+min(xs), box[1]+min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)
# 经典卡：桌面原点(62,1267)、预览原点(60,509)；窗口收紧在卡内，避开圆角外的亮壁纸
DW = (62,1267); PW = (60,509)
for nm, W in (("desktop", DW), ("preview", PW)):
    png = "artifacts/shot/hp1.png" if nm == "desktop" else "artifacts/shot/prev_f.png"
    print(nm, "plus ink:", ink(png, (W[0]+258, W[1]+8, W[0]+336, W[1]+58)),
          "| title ink:", ink(png, (W[0]+20, W[1]+8, W[0]+200, W[1]+58)),
          "| row1 ink:", ink(png, (W[0]+10, W[1]+62, W[0]+340, W[1]+130)))

# 重新量一次「加号」：桌面卡（relaunch.png）vs 当前构建的预览页
import re, subprocess, sys, time
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/p.xml"]); return sh(["exec-out", "cat", "/sdcard/p.xml"])
def shot(p): open(p, "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
def card(png, ymin, ymax):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35)<=14 and abs(px[x,y][1]-35)<=14 and abs(px[x,y][2]-42)<=16
    ys = [y for y in range(ymin, min(ymax, H)) if sum(1 for x in range(0, W, 2) if ok(x, y)) >= 60]
    if not ys: return None
    y0, y1 = ys[0], ys[-1]
    xs = [x for x in range(W) if sum(1 for y in range(y0, y1, 3) if ok(x, y)) >= (y1-y0)/6]
    return (min(xs), y0, max(xs), y1)
def ink(png, o, box, lo=110):
    x0, y0, x1, y1 = o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3]
    im = Image.open(png).convert("RGB").crop((x0, y0, x1, y1)); px = im.load(); xs = []; ys = []
    for y in range(im.height):
        for x in range(im.width):
            if min(px[x, y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (min(xs), min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)
# 桌面卡：relaunch.png 里经典卡 #5 有内容
d = card("artifacts/shot/relaunch.png", 1150, 2100)
print("桌面经典卡:", d)
print("桌面加号 ink:", ink("artifacts/shot/relaunch.png", d, (250, 14, 340, 60)))
# 预览页
sh(["shell", "am", "force-stop", "com.lighttodo.app"]); sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(6)
ns = re.findall(r"<node[^>]*?/?>", dump())
row5 = ap = None
for n in ns:
    t = re.search(r'text="([^"]*)"', n); r = re.search(r'resource-id="([^"]*)"', n)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if not b: continue
    x0, y0, x1, y1 = [int(v) for v in b.groups()]
    if t and t.group(1) == "卡片 #5": row5 = ((x0+x1)//2, (y0+y1)//2)
print("卡片#5 行:", row5)
if row5:
    sh(["shell", "input", "tap", str(row5[0]), str(row5[1])]); time.sleep(4)
    ns = re.findall(r"<node[^>]*?/?>", dump())
    for n in ns:
        r = re.search(r'resource-id="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if r and b and r.group(1).endswith("card_settings"):
            x0, y0, x1, y1 = [int(v) for v in b.groups()]; ap = ((x0+x1)//2, (y0+y1)//2)
print("外观按钮:", ap)
if ap:
    sh(["shell", "input", "tap", str(ap[0]), str(ap[1])]); time.sleep(5)
    shot("artifacts/shot/prev_now.png")
    p = card("artifacts/shot/prev_now.png", 400, 1300)
    print("预览经典卡:", p)
    print("预览加号 ink:", ink("artifacts/shot/prev_now.png", p, (250, 14, 340, 60)))

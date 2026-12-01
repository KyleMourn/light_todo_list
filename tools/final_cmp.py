# 定点比对：用 uiautomator 给出的「卡片绝对外框」做原点，逐元素量墨迹包围盒。
import re, sys, subprocess, time, json
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
ADB = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(ADB + a, capture_output=True, text=True, errors="replace").stdout
def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/z.xml"]); return sh(["exec-out", "cat", "/sdcard/z.xml"])
def nodes(xml):
    out = []
    for n in re.findall(r"<node[^>]*>", xml):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        t = re.search(r'text="([^"]*)"', n); r = re.search(r'resource-id="([^"]*)"', n)
        if b: out.append({"t": t.group(1) if t else "", "r": (r.group(1) if r else "").split("/")[-1],
                          "b": [int(x) for x in b.groups()]})
    return out
def ink(png, ox, oy, box, lo=110):
    im = Image.open(png).convert("RGB").crop((ox+box[0], oy+box[1], ox+box[2], oy+box[3]))
    px = im.load(); xs = []; ys = []
    for y in range(im.height):
        for x in range(im.width):
            if min(px[x, y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (box[0]+min(xs), box[1]+min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)
def bands(png, ox, oy, w, h):
    im = Image.open(png).convert("RGB").crop((ox, oy, ox+w, oy+h)); px = im.load()
    res, cur = [], None
    for y in range(im.height):
        c = sum(1 for x in range(im.width) if min(px[x, y]) >= 110)
        if c and cur is None: cur = y
        elif not c and cur is not None: res.append((cur, y-1, y-cur)); cur = None
    if cur is not None: res.append((cur, im.height-1, im.height-cur))
    return res

# --- 1) 外观页：dump 出预览卡外框 ---
sh(["shell", "am", "force-stop", "com.lighttodo.app"]); sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(4)
sh(["shell", "input", "tap", "540", "840"]); time.sleep(3); sh(["shell", "input", "tap", "930", "196"]); time.sleep(4)
sh(["exec-out", "screencap", "-p"]); open("artifacts/shot/prev_f.png", "wb").write(subprocess.run(ADB + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
ap = dump()
cands = [n for n in nodes(ap) if n["b"][2]-n["b"][0] == 354 and n["b"][3]-n["b"][1] == 672]
print("预览卡外框候选:", cands)
# --- 2) 桌面：找经典卡外框 ---
sh(["shell", "input", "keyevent", "KEYCODE_HOME"]); time.sleep(3)
home = None
for i in range(6):
    xml = dump()
    ns = nodes(xml)
    roots = [n for n in ns if n["r"] == "card_root"]
    classic = [n for n in roots if n["b"][2]-n["b"][0] <= 500]
    print(f"page {i}: card_root={[n['b'] for n in roots]}")
    if classic: home = xml; break
    sh(["shell", "input", "swipe", "950", "1200", "200", "1200", "250"]); time.sleep(2)
if home is None:
    print("未找到经典卡"); sys.exit(1)
open("artifacts/shot/home_f.png", "wb").write(subprocess.run(ADB + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
ns = nodes(home)
root = [n for n in ns if n["r"] == "card_root" and n["b"][2]-n["b"][0] <= 500][0]
rows = [n for n in ns if n["r"] == "row"]
print("桌面经典卡:", root["b"], "行高:", [(r["b"][3]-r["b"][1]) for r in rows])
DO = (root["b"][0], root["b"][1])
PO = (cands[0]["b"][0], cands[0]["b"][1]) if cands else None
print("桌面原点", DO, "预览原点", PO)
regions = [("title", (8, 4, 340, 62)), ("add", (250, 4, 344, 62)),
           ("row1", (8, 62, 344, 130)), ("row2", (8, 130, 344, 200))]
print(f"{'元素':7} | {'桌面 (x,y,w,h)':26} | {'预览':26} | d")
for n, b in regions:
    r = ink("artifacts/shot/home_f.png", DO[0], DO[1], b)
    a = ink("artifacts/shot/prev_f.png", PO[0], PO[1], b) if PO else None
    d = (a[0]-r[0], a[1]-r[1], a[2]-r[2], a[3]-r[3]) if (r and a) else None
    print(f"{n:7} | {str(r):26} | {str(a):26} | {d}")
print("桌面墨迹带:", bands("artifacts/shot/home_f.png", DO[0], DO[1], 354, 400))
print("预览墨迹带:", bands("artifacts/shot/prev_f.png", PO[0], PO[1], 354, 400) if PO else None)

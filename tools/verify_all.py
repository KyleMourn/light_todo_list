# 全量核验：桌面两张卡 vs 预览两张卡（外框 + 逐元素墨迹）
import re, subprocess, sys, time
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/v.xml"]); return sh(["exec-out", "cat", "/sdcard/v.xml"])
def nodes(xml):
    out = []
    for n in re.findall(r"<node[^>]*?/?>", xml):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        r = re.search(r'resource-id="([^"]*)"', n)
        if b:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]
            out.append({"t": t.group(1) if t else "", "r": (r.group(1) if r else "").split("/")[-1], "c": ((x0+x1)//2, (y0+y1)//2), "b": (x0, y0, x1, y1)})
    return out
def shot(name):
    open(f"artifacts/shot/{name}", "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
def card(png, ymin, ymax, wmin=0, wmax=9999):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35)<=14 and abs(px[x,y][1]-35)<=14 and abs(px[x,y][2]-42)<=16
    ys = [y for y in range(ymin, min(ymax, H)) if sum(1 for x in range(0, W, 2) if ok(x, y)) >= 100]
    if not ys: return None
    y0, y1 = ys[0], ys[-1]
    xs = [x for x in range(W) if sum(1 for y in range(y0, y1, 3) if ok(x, y)) >= (y1-y0)/6]
    return (min(xs), y0, max(xs), y1)
def ink(png, o, box, lo=110):
    box = (o[0]+box[0], o[1]+box[1], o[0]+box[2], o[1]+box[3])
    im = Image.open(png).convert("RGB").crop(box); px = im.load(); xs=[]; ys=[]
    for y in range(im.height):
        for x in range(im.width):
            if min(px[x,y]) >= lo: xs.append(x); ys.append(y)
    if not xs: return None
    return (min(xs), min(ys), max(xs)-min(xs)+1, max(ys)-min(ys)+1)

# --- 桌面 ---
sh(["shell", "input", "keyevent", "KEYCODE_HOME"]); time.sleep(3)
shot("home_v.png")
hc = card("artifacts/shot/home_v.png", 300, 2200)
hc2 = card("artifacts/shot/home_v.png", 1150, 2200)
print("桌面双栏卡:", hc, "w", hc and hc[2]-hc[0]+1, "h", hc and hc[3]-hc[1]+1)
print("桌面经典卡:", hc2, "w", hc2 and hc2[2]-hc2[0]+1, "h", hc2 and hc2[3]-hc2[1]+1)
open("artifacts/shot/_lex.txt", "w").write(f"{hc}\n{hc2}")
# --- 经典 #5 外观页 ---
sh(["shell", "am", "force-stop", "com.lighttodo.app"]); sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(5)
ns = nodes(dump()); row5 = [n for n in ns if n["t"] == "卡片 #5"]
sh(["shell", "input", "tap", str(row5[0]["c"][0]), str(row5[0]["c"][1])]); time.sleep(4)
ns = nodes(dump()); ap = [n for n in ns if n["r"] == "card_settings"]
sh(["shell", "input", "tap", str(ap[0]["c"][0]), str(ap[0]["c"][1])]); time.sleep(5)
shot("prev_v5.png")
pc = card("artifacts/shot/prev_v5.png", 400, 1300)
print("预览经典卡:", pc, "w", pc and pc[2]-pc[0]+1, "h", pc and pc[3]-pc[1]+1)
if hc2 and pc:
    for n, b in [("title", (10, 6, 240, 58)), ("row1", (8, 62, 340, 132)), ("row2", (8, 132, 340, 200))]:
        r = ink("artifacts/shot/home_v.png", hc2, b); a = ink("artifacts/shot/prev_v5.png", pc, b)
        print(f"  经典 {n}: 桌面 {r} 预览 {a} d={tuple(x-y for x,y in zip(a,r)) if (a and r) else None}")
# --- 双栏 #4 外观页 ---
sh(["shell", "input", "keyevent", "KEYCODE_BACK"]); time.sleep(2); sh(["shell", "input", "keyevent", "KEYCODE_BACK"]); time.sleep(2)
ns = nodes(dump()); row4 = [n for n in ns if n["t"] == "卡片 #4"]
sh(["shell", "input", "tap", str(row4[0]["c"][0]), str(row4[0]["c"][1])]); time.sleep(4)
ns = nodes(dump()); ap = [n for n in ns if n["r"] == "card_settings"]
sh(["shell", "input", "tap", str(ap[0]["c"][0]), str(ap[0]["c"][1])]); time.sleep(5)
shot("prev_v4.png")
p4 = card("artifacts/shot/prev_v4.png", 400, 1400)
print("预览双栏卡:", p4, "w", p4 and p4[2]-p4[0]+1, "h", p4 and p4[3]-p4[1]+1)
if hc and p4:
    w = min(hc[2]-hc[0], p4[2]-p4[0])
    for n, b in [("左加号", (250, 18, w-6, 60)), ("左标题", (10, 6, 200, 60))]:
        r = ink("artifacts/shot/home_v.png", hc, b); a = ink("artifacts/shot/prev_v4.png", p4, b)
        print(f"  双栏 {n}: 桌面 {r} 预览 {a} d={tuple(x-y for x,y in zip(a,r)) if (a and r) else None}")
print("--- cellDp 日志 ---")
print(sh(["logcat", "-d", "-s", "LightTodoPreview:I"])[-900:])

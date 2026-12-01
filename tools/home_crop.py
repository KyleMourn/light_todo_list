# 找有卡片的桌面页 -> 截图 -> 裁出两张卡 -> 打印矩形与剖面
import subprocess, sys, time
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
def shot(p): open(p, "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
def darkrects(png):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35)<=14 and abs(px[x,y][1]-35)<=14 and abs(px[x,y][2]-42)<=16
    rows = [y for y in range(0, H) if sum(1 for x in range(0, W, 2) if ok(x, y)) >= 60]
    groups, cur = [], None
    for y in rows:
        if cur and y == cur[1]+1: cur[1] = y
        else:
            if cur: groups.append(cur[:])
            cur = [y, y]
    if cur: groups.append(cur)
    out = []
    for y0, y1 in groups:
        if y1-y0 < 200: continue
        xs = [x for x in range(W) if sum(1 for y in range(y0, y1, 3) if ok(x, y)) >= (y1-y0)/6]
        if xs: out.append((min(xs), y0, max(xs), y1))
    return out
sh(["shell", "input", "keyevent", "KEYCODE_HOME"]); time.sleep(3)
found = None
for i in range(4):
    shot("artifacts/shot/hp_try.png")
    rs = darkrects("artifacts/shot/hp_try.png")
    print(f"页{i}: 深色大块 {rs}")
    if rs:
        found = rs; import shutil; shutil.copy("artifacts/shot/hp_try.png", "artifacts/shot/home_now.png"); break
    sh(["shell", "input", "swipe", "900", "1200", "180", "1200", "250"]); time.sleep(2)
if found:
    for r in found:
        Image.open("artifacts/shot/home_now.png").convert("RGB").crop((r[0]-8, r[1]-8, r[2]+9, r[3]+9)).save(f"artifacts/shot/card_{r[0]}_{r[1]}.png")
        print("裁出", r, "w", r[2]-r[0]+1, "h", r[3]-r[1]+1)

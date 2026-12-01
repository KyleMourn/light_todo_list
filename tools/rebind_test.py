# 判定：卡片空态是不是 launcher 侧 RemoteViewsService 绑定失效（重启 launcher 后是否恢复）
import subprocess, sys, time
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
def shot(p): open(p, "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
def card(png, ymin, ymax):
    im = Image.open(png).convert("RGB"); px = im.load(); W, H = im.size
    ok = lambda x, y: abs(px[x,y][0]-35)<=14 and abs(px[x,y][1]-35)<=14 and abs(px[x,y][2]-42)<=16
    ys = [y for y in range(ymin, min(ymax, H)) if sum(1 for x in range(0, W, 2) if ok(x, y)) >= 60]
    if not ys: return None
    y0, y1 = ys[0], ys[-1]
    xs = [x for x in range(W) if sum(1 for y in range(y0, y1, 3) if ok(x, y)) >= (y1-y0)/6]
    return (min(xs), y0, max(xs), y1)
def bands(png, r):
    im = Image.open(png).convert("RGB"); px = im.load()
    light = lambda x, y: min(px[x,y]) >= 120
    prof = [sum(1 for x in range(r[0]+6, r[2]-6) if light(x, r[1]+dy)) for dy in range(r[3]-r[1])]
    out, cur = [], None
    for dy, v in enumerate(prof):
        if v > 3:
            cur = [dy, dy] if cur is None else [cur[0], dy]
        else:
            if cur and cur[1]-cur[0] >= 2: out.append(tuple(cur))
            cur = None
    if cur: out.append(tuple(cur))
    return out
sh(["logcat", "-c"])
sh(["shell", "am", "force-stop", "com.android.launcher"]); time.sleep(4)
sh(["shell", "input", "keyevent", "KEYCODE_HOME"]); time.sleep(10)
shot("artifacts/shot/relaunch.png")
r = card("artifacts/shot/relaunch.png", 1150, 2100)
print("重启 launcher 后 经典卡:", r)
print("墨迹带:", bands("artifacts/shot/relaunch.png", r) if r else None)
print("--- LightTodoFit ---")
print(sh(["logcat", "-d", "-s", "LightTodoFit:I"])[-800:])
print("--- LightTodo ---")
print(sh(["logcat", "-d", "-s", "LightTodo:D"])[-400:])

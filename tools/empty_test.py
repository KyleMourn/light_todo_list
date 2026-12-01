# 验证：force-stop 会让 RemoteViewsService 无法启动 -> 集合为空 -> 显示空态；启动 App 后应恢复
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
def rowinks(png, r, nrows=5):
    im = Image.open(png).convert("RGB"); px = im.load()
    light = lambda x, y: min(px[x,y]) >= 120
    h = r[3]-r[1]
    prof = []
    for dy in range(h):
        y = r[1]+dy
        prof.append(sum(1 for x in range(r[0]+6, r[2]-6) if light(x, y)))
    # 找有墨迹的连续带
    bands, cur = [], None
    for dy, v in enumerate(prof):
        if v > 3:
            if cur is None: cur = [dy, dy]
            else: cur[1] = dy
        else:
            if cur and cur[1]-cur[0] >= 2: bands.append(tuple(cur))
            cur = None
    if cur: bands.append(tuple(cur))
    return bands
# 1) force-stop 后看卡片
sh(["shell", "am", "force-stop", "com.lighttodo.app"]); time.sleep(3)
sh(["shell", "input", "keyevent", "KEYCODE_HOME"]); time.sleep(6)
shot("artifacts/shot/stopped.png")
r1 = card("artifacts/shot/stopped.png", 1150, 2100)
print("force-stop 后 经典卡 rect:", r1, "墨迹带:", rowinks("artifacts/shot/stopped.png", r1) if r1 else None)
# 2) 启动 App（清除 stopped 状态）后回到桌面
sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"]); time.sleep(6)
sh(["shell", "input", "keyevent", "KEYCODE_HOME"]); time.sleep(8)
shot("artifacts/shot/restored.png")
r2 = card("artifacts/shot/restored.png", 1150, 2100)
print("启动 App 后 经典卡 rect:", r2, "墨迹带:", rowinks("artifacts/shot/restored.png", r2) if r2 else None)
print("--- LightTodo 日志 ---")
print(sh(["logcat", "-d", "-s", "LightTodo:D", "LightTodoPreview:I"])[-1200:])

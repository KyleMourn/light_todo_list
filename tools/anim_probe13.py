# 探针 v13：判定方向实验（不动 scale，直接采 20 帧 @0.1s）
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL = sys.argv[1] if len(sys.argv) > 1 else "DIR"
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"; N = 20; TOL = 6.0
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c]).decode("utf-8", "replace")
def top():
    t = shs("dumpsys activity activities | grep -m1 topResumedActivity").strip()
    return t.split("/")[-1].split(" ")[0] if "/" in t else t
def row_center(t):
    shs("uiautomator dump /sdcard/a.xml")
    x = sh(["exec-out", "cat", "/sdcard/a.xml"]).decode("utf-8", "replace")
    for n in re.findall(r"<node[^>]*?/?>", x):
        m = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if m and b and m.group(1) == t:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]; return ((x0 + x1) // 2, (y0 + y1) // 2)
    return None
def load(p): return np.asarray(Image.open(p).convert("L"), dtype=float)
def pull(r, l): sh(["pull", r, l]); return load(l)
def colclass(f, home, det):
    """逐列判定该列属于 home 还是 detail（含 ±40px 容忍的平移对齐）"""
    H, W = f.shape; lab = np.full(W, -1, dtype=int)
    for x in range(200, 2300, 10):
        col = f[:, x]
        best = {0: 1e9, 1: 1e9}
        for k, ref in ((0, home), (1, det)):
            for off in range(-40, 41, 10):
                xx = x + off
                if 0 <= xx < W:
                    e = np.abs(col - ref[:, xx]).mean()
                    if e < best[k]: best[k] = e
        lab[x] = 0 if best[0] < best[1] else 1
    return lab
def go_main():
    for _ in range(4):
        shs("am force-stop com.lighttodo.app"); time.sleep(1)
        shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
        if "MainActivity" in top(): return True
        shs("input keyevent 4"); time.sleep(1.5)
    return False
print("[%s] scale(window,transition,animator)=%s" % (LABEL, shs("settings get global window_animation_scale").strip() + "," + shs("settings get global transition_animation_scale").strip() + "," + shs("settings get global animator_duration_scale").strip()))
assert go_main(), "无法回到 MainActivity"
c = row_center("卡片 #5")
shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home.png")
shs("input tap %d %d" % c); time.sleep(4)
print("[%s] 点击后页面=%s" % (LABEL, top()))
shs("screencap -p /sdcard/d.png"); det = pull("/sdcard/d.png", L + "ref_detail.png")
assert go_main(), "无法回到 MainActivity(2)"
c = row_center("卡片 #5")
burst = "(cat /proc/uptime > /sdcard/t0.txt); (input tap %d %d) & sleep 0.05; rm -f /sdcard/ts.txt; i=1; while [ $i -le %d ]; do cat /proc/uptime >> /sdcard/ts.txt; screencap -p /sdcard/p$i.png; i=$((i+1)); done" % (c[0], c[1], N)
shs(burst)
sh(["pull", "/sdcard/t0.txt", L + "t0_%s.txt" % LABEL]); sh(["pull", "/sdcard/ts.txt", L + "ts_%s.txt" % LABEL])
t0 = float(open(L + "t0_%s.txt" % LABEL).read().split()[0])
stamps = [float(x.split()[0]) for x in open(L + "ts_%s.txt" % LABEL).read().splitlines() if x.strip()]
prev = None
for i in range(1, len(stamps) + 1):
    f = pull("/sdcard/p%d.png" % i, "%s%s_f%02d.png" % (L, LABEL, i))
    d = None if prev is None else round(float(np.abs(f - prev).mean()), 3); prev = f
    lab = colclass(f, home, det)
    detcols = [x for x in range(200, 2300, 10) if lab[x] == 1]
    if detcols:
        run0 = min(detcols); run1 = max(detcols); span = "%d-%d(%.0f%%)" % (run0, run1, (run1 - run0) / 21.0)
    else: span = "无详情列"
    print("[%s] f%02d +%.2fs 帧间差=%s 详情列范围=%s" % (LABEL, i, stamps[i - 1] - t0, ("%.3f" % d) if d is not None else "  -  ", span))
# 转场探针 v8：高密度采样，测「动画时长/轨迹」，判断系统实际用了谁的动画
# 每 0.15s 抓一帧共 18 帧；输出新页(detail)/旧页(home)的相对位移与线性拟合 alpha
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL = sys.argv[1] if len(sys.argv) > 1 else "run"
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c])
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
def shift(f, ref, lo=-1100, hi=200, step=8):
    W = ref.shape[1]; best, berr = None, 1e18
    for s in range(lo, hi + 1, step):
        if s >= 0: a = ref[:, s:]; b = f[:, :W - s]
        else: a = ref[:, :W + s]; b = f[:, -s:]
        n = min(a.shape[1], b.shape[1])
        if n < 600: continue
        e = np.abs(a[:, :n] - b[:, :n]).mean()
        if e < berr: best, berr = s, e
    return best, round(float(berr), 1)
def slope(f, ref, s, lo, hi):
    W = ref.shape[1]
    if s >= 0: a = ref[:, s:]; b = f[:, :W - s]
    else: a = ref[:, :W + s]; b = f[:, -s:]
    n = min(a.shape[1], b.shape[1]); a = a[:, lo:min(hi, n)].ravel(); b = b[:, lo:min(hi, n)].ravel()
    k, c = np.polyfit(a, b, 1); return round(float(k), 3)
shs("settings put global transition_animation_scale 10"); shs("settings put global window_animation_scale 1")
try:
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
    c = row_center("卡片 #5")
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home.png")
    shs("input tap %d %d" % c); time.sleep(5)
    shs("screencap -p /sdcard/d.png"); det = pull("/sdcard/d.png", L + "ref_detail.png")
    print("[%s] tap=%s" % (LABEL, c))
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
    c = row_center("卡片 #5")
    cmd = "(input tap %d %d) & sleep 0.10; screencap -p /sdcard/q1.png" % c
    for i in range(2, 19): cmd += "; sleep 0.15; screencap -p /sdcard/q%d.png" % i
    shs(cmd)
    for i in range(1, 19):
        f = pull("/sdcard/q%d.png" % i, "%s%s_dense_f%d.png" % (L, LABEL, i))
        sd, ed = shift(f, det); shh, eh = shift(f, home)
        kd = slope(f, det, sd, 200, 1500); kh = slope(f, home, shh, 200, 900)
        print("[%s] f%-2d t=%.2fs 新页位移=%5d(err%6.1f,alpha %.2f) 旧页位移=%5d(err%6.1f,alpha %.2f)" %
              (LABEL, i, 0.10 + 0.15 * (i - 1), sd, ed, kd, shh, eh, kh))
finally:
    shs("settings put global transition_animation_scale 1"); shs("settings put global window_animation_scale 1")
# 探针 v9：判定「真机上的转场到底由哪套 API 驱动」
# 用法: anim_probe9.py LABEL WINDOW_SCALE TRANSITION_SCALE
# 判据: 若把 window_animation_scale 放大后动画变慢 => windowAnimationStyle(Anim.Push) 在生效；
#       若只有 transition_animation_scale 能变慢 => Activity Transitions(fade) 在生效。
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL = sys.argv[1]; WS = sys.argv[2]; TS = sys.argv[3]
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"; TOL = 6.0; N = 16; DT = 0.12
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
def shift(f, ref, lo=-1200, hi=300, step=6):
    W = ref.shape[1]; best, berr = None, 1e18
    for s in range(lo, hi + 1, step):
        if s >= 0: a = ref[:, s:]; b = f[:, :W - s]
        else: a = ref[:, :W + s]; b = f[:, -s:]
        n = min(a.shape[1], b.shape[1])
        if n < 600: continue
        e = np.abs(a[:, :n] - b[:, :n]).mean()
        if e < berr: best, berr = s, e
    return best, round(float(berr), 1)
def coldiff(f, ref, s):
    W = ref.shape[1]
    if s >= 0: a = ref[:, s:]; b = f[:, :W - s]; off = 0
    else: a = ref[:, :W + s]; b = f[:, -s:]; off = -s
    n = a.shape[1]; return np.abs(a[:, :n] - b[:, :n]).mean(axis=0), off
def boundary(d, off):
    """从右向左找连续满足 d<TOL 的后缀，返回起点比例"""
    x = len(d) - 1
    while x >= 0 and d[x] < TOL: x -= 1
    return (x + 1 + off) / 2400.0
shs("settings put global window_animation_scale %s" % WS); shs("settings put global transition_animation_scale %s" % TS)
try:
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
    c = row_center("卡片 #5")
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home.png")
    shs("input tap %d %d" % c); time.sleep(5)
    shs("screencap -p /sdcard/d.png"); det = pull("/sdcard/d.png", L + "ref_detail.png")
    print("[%s] w=%-4s t=%-4s tap=%s" % (LABEL, WS, TS, c))
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
    c = row_center("卡片 #5")
    cmd = "(input tap %d %d) & sleep 0.06; screencap -p /sdcard/r1.png" % c
    for i in range(2, N + 1): cmd += "; sleep %.2f; screencap -p /sdcard/r%d.png" % (DT, i)
    shs(cmd)
    settled = None; maxd = 0
    for i in range(1, N + 1):
        f = pull("/sdcard/r%d.png" % i, "%s%s_f%d.png" % (L, LABEL, i))
        sd, ed = shift(f, det); shh, eh = shift(f, home)
        dh, oh = coldiff(f, home, shh); dd, od = coldiff(f, det, sd)
        n = min(len(dh), len(dd))
        mix = np.minimum(dh[:n], dd[:n])
        frac = float((mix[200:2300] < TOL).mean()); bf = boundary(dd, od)
        if settled is None and abs(sd) <= 12: settled = i
        maxd = max(maxd, abs(sd))
        print("[%s] f%-2d t=%.2f 新页位移=%5d(err%5.1f) 旧页位移=%5d(err%5.1f) 双参考一致列=%.0f%% 详情页右界=%.2f" %
              (LABEL, i, 0.06 + DT * (i - 1), sd, ed, shh, eh, frac * 100, bf))
    print("[%s] SUMMARY w=%s t=%s 位移峰值=%dpx 归位帧=%s 归位耗时=%.2fs" %
          (LABEL, WS, TS, maxd, settled, (0.06 + DT * (settled - 1)) if settled else -1))
finally:
    shs("settings put global window_animation_scale 1"); shs("settings put global transition_animation_scale 1")
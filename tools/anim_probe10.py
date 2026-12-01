# 探针 v10：判定转场由哪套 API 驱动 —— 三组 scale 组合，长采集成 16 帧 @0.2s
# 若 window_animation_scale=10 让动画显著变长 => windowAnimationStyle(Anim.Push) 生效；
# 若只有 transition_animation_scale=10 变长 => Activity Transitions 生效。
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL, WS, TS = sys.argv[1], sys.argv[2], sys.argv[3]
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"; DT = 0.2; N = 16
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c]).decode("utf-8", "replace")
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
shs("settings put global window_animation_scale %s" % WS)
shs("settings put global transition_animation_scale %s" % TS)
try:
    print("[%s] 回读 scale: window=%s transition=%s" % (LABEL, shs("settings get global window_animation_scale").strip(), shs("settings get global transition_animation_scale").strip()))
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(7)
    c = row_center("卡片 #5")
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home.png")
    shs("input tap %d %d" % c); time.sleep(5)
    shs("screencap -p /sdcard/d.png"); det = pull("/sdcard/d.png", L + "ref_detail.png")
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(7)
    c = row_center("卡片 #5")
    top = shs("dumpsys activity activities | grep -m1 topResumedActivity").strip()
    print("[%s] tap=%s 起始页面=%s" % (LABEL, c, top))
    cmd = "(input tap %d %d) & sleep 0.12; screencap -p /sdcard/p1.png" % c
    for i in range(2, N + 1): cmd += "; sleep %.2f; screencap -p /sdcard/p%d.png" % (DT, i)
    shs(cmd)
    prev = None; diffs = []; traj = []
    for i in range(1, N + 1):
        f = pull("/sdcard/p%d.png" % i, "%s%s_f%02d.png" % (L, LABEL, i))
        d = 0.0 if prev is None else round(float(np.abs(f - prev).mean()), 3)
        diffs.append(d); prev = f
        sd, ed = shift(f, det); shh, eh = shift(f, home)
        traj.append((i, d, sd, ed, shh, eh))
    changed = [i for i, (_, d, *_r) in enumerate(traj) if d >= 0.30 and i > 0]
    last_change = changed[-1] if changed else 0
    for (i, d, sd, ed, shh, eh) in traj:
        print("[%s] f%02d t=%.2f 帧间差=%6.3f 新页位移=%5d(err%5.1f) 旧页位移=%5d(err%5.1f)" % (LABEL, i, 0.12 + DT * (i - 1), d, sd, ed, shh, eh))
    print("[%s] SETTLE 最后变动帧=f%02d 变动帧数=%d 动画跨时≈%.2fs (w=%s t=%s)" % (LABEL, last_change, len(changed), (0.12 + DT * last_change) if last_change else 0, WS, TS))
    print("[%s] 结束页面=%s" % (LABEL, shs("dumpsys activity activities | grep -m1 topResumedActivity").strip()))
finally:
    shs("settings put global window_animation_scale 1"); shs("settings put global transition_animation_scale 1")
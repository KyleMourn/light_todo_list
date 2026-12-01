# 探针 v12：用设备侧时间戳（/proc/uptime）做 scale 归因，跑三种组合
# A) window=10 transition=1  B) window=1 transition=10  C) window=1 transition=1
# 谁的动画：把对应 scale 放大后「可见滑动帧数 / 跨越时长」显著变长的那个机制就是真正的驱动者。
import re, subprocess, sys, time
import numpy as np
from PIL import Image
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"; N = 30; TOL = 6.0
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
def go_main():
    for _ in range(4):
        shs("am force-stop com.lighttodo.app"); time.sleep(1)
        shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
        if "MainActivity" in top(): return True
        shs("input keyevent 4"); time.sleep(1.5)
    return False
def run(label, ws, ts):
    shs("settings put global window_animation_scale %s" % ws)
    shs("settings put global transition_animation_scale %s" % ts)
    shs("settings put global animator_duration_scale 1")
    hw = shs("settings get global window_animation_scale").strip(); ht = shs("settings get global transition_animation_scale").strip()
    if not go_main(): print("[%s] !! 无法回到 MainActivity" % label); return
    c = row_center("卡片 #5")
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home.png")
    shs("input tap %d %d" % c); time.sleep(4)
    det_ok = "CardDetail" in top()
    shs("screencap -p /sdcard/d.png"); det = pull("/sdcard/d.png", L + "ref_detail.png")
    gap = round(float(np.abs(home - det).mean()), 2)
    if not go_main(): print("[%s] !! 无法回到 MainActivity(2)" % label); return
    c = row_center("卡片 #5")
    burst = "(cat /proc/uptime > /sdcard/t0.txt); (input tap %d %d) & sleep 0.10; rm -f /sdcard/ts.txt; i=1; while [ $i -le %d ]; do cat /proc/uptime >> /sdcard/ts.txt; screencap -p /sdcard/p$i.png; i=$((i+1)); done" % (c[0], c[1], N)
    shs(burst)
    sh(["pull", "/sdcard/t0.txt", L + "t0_%s.txt" % label]); sh(["pull", "/sdcard/ts.txt", L + "ts_%s.txt" % label])
    t0 = float(open(L + "t0_%s.txt" % label).read().split()[0])
    stamps = [float(x.split()[0]) for x in open(L + "ts_%s.txt" % label).read().splitlines() if x.strip()]
    print("[%s] scale 回读 w=%s t=%s | 点击前首页=%s 点击后详情=%s | 参考帧差=%.2f | 采样 %d 帧 间隔中位=%.2fs" %
          (label, hw, ht, "OK", det_ok, gap, len(stamps), float(np.median(np.diff(stamps))) if len(stamps) > 2 else -1))
    prev = None; rec = []
    for i in range(1, len(stamps) + 1):
        f = pull("/sdcard/p%d.png" % i, "%s%s_f%02d.png" % (L, label, i))
        d = None if prev is None else round(float(np.abs(f - prev).mean()), 3); prev = f
        sd, ed = shift(f, det); shh, eh = shift(f, home)
        rec.append((i, stamps[i - 1] - t0, d, sd, ed, shh, eh))
    for (i, dt_, d, sd, ed, shh, eh) in rec:
        mark = ""
        if d is not None and d >= 0.30 and ed > TOL and eh > TOL: mark = "  <== 中间帧"
        elif d is not None and d >= 0.30: mark = "  <== 变动"
        print("[%s] f%02d +%.2fs 帧间差=%s 位移新/旧=%5d/%5d err新/旧=%6.1f/%6.1f%s" %
              (label, i, dt_, ("%.3f" % d) if d is not None else "  -  ", sd, shh, ed, eh, mark))
    mids = [(i, dt_) for (i, dt_, d, sd, ed, shh, eh) in rec if d is not None and d >= 0.30 and ed > TOL and eh > TOL]
    chg = [(i, dt_) for (i, dt_, d, *_r) in rec if d is not None and d >= 0.30]
    span = (chg[-1][1] - chg[0][1]) if len(chg) > 1 else 0.0
    print("[%s] VERDICT w=%s t=%s 中间帧=%s 变动帧跨度=%.2fs" % (label, ws, ts, [i for i, _ in mids], span))
shs("settings put global animator_duration_scale 1")
try:
    run("C_base", 1, 1)
    run("A_w10", 10, 1)
    run("B_t10", 1, 10)
finally:
    shs("settings put global window_animation_scale 1"); shs("settings put global transition_animation_scale 1")
    print("restored:", shs("settings get global window_animation_scale").strip(), shs("settings get global transition_animation_scale").strip())
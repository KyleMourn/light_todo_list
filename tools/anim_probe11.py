# 探针 v11：scale 归因实验（修正参考帧可能被任务恢复污染的问题）
# 用法: anim_probe11.py LABEL WINDOW_SCALE TRANSITION_SCALE
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL, WS, TS = sys.argv[1], sys.argv[2], sys.argv[3]
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"; DT = 0.15; N = 24; TOL = 6.0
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
def alpha(f, ref, s, x0=200, x1=1500):
    W = ref.shape[1]
    if s >= 0: a = ref[:, s:]; b = f[:, :W - s]
    else: a = ref[:, :W + s]; b = f[:, -s:]
    n = min(a.shape[1], b.shape[1]); a = a[:, x0:min(x1, n)].ravel(); b = b[:, x0:min(x1, n)].ravel()
    k, c = np.polyfit(a, b, 1); return round(float(k), 2)
def go_main():
    """确保停在 MainActivity：任务恢复可能把详情页顶上来"""
    for _ in range(4):
        shs("am force-stop com.lighttodo.app"); time.sleep(1)
        shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
        t = top()
        if "MainActivity" in t: return True
        shs("input keyevent 4"); time.sleep(1.5)
    return False
shs("settings put global window_animation_scale %s" % WS)
shs("settings put global transition_animation_scale %s" % TS)
try:
    print("[%s] 回读 scale: window=%s transition=%s" % (LABEL, shs("settings get global window_animation_scale").strip(), shs("settings get global transition_animation_scale").strip()))
    assert go_main(), "无法回到 MainActivity"
    c = row_center("卡片 #5")
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home_%s.png" % LABEL)
    shs("input tap %d %d" % c); time.sleep(4)
    assert "CardDetail" in top(), "点击后未进入详情页"
    shs("screencap -p /sdcard/d.png"); det = pull("/sdcard/d.png", L + "ref_detail_%s.png" % LABEL)
    gap = round(float(np.abs(home - det).mean()), 2)
    print("[%s] 参考帧自检: meanerr(home,detail)=%.2f (>8 才可用)" % (LABEL, gap))
    assert go_main(), "无法回到 MainActivity(2)"
    c = row_center("卡片 #5")
    cmd = "(input tap %d %d) & sleep 0.10; screencap -p /sdcard/p1.png" % c
    for i in range(2, N + 1): cmd += "; sleep %.2f; screencap -p /sdcard/p%d.png" % (DT, i)
    shs(cmd)
    prev = None; rows = []
    for i in range(1, N + 1):
        f = pull("/sdcard/p%d.png" % i, "%s%s_f%02d.png" % (L, LABEL, i))
        d = 1e9 if prev is None else round(float(np.abs(f - prev).mean()), 3); prev = f
        sd, ed = shift(f, det); shh, eh = shift(f, home)
        rows.append((i, 1e9 if d > 1e8 else d, sd, ed, shh, eh, alpha(f, det, sd), alpha(f, home, shh)))
    for (i, d, sd, ed, shh, eh, ad, ah) in rows:
        tag = ""
        if i > 1 and d >= 0.30: tag = " <== 变动"
        if i > 1 and d >= 0.30 and ed > TOL and eh > TOL: tag = " <== 中间帧(双参考都不像)"
        print("[%s] f%02d t=%.2f 帧间差=%s 位移新/旧=%5d/%5d err新/旧=%6.1f/%6.1f alpha新/旧=%.2f/%.2f%s" %
              (LABEL, i, 0.10 + DT * (i - 1), ("%.3f" % d) if d < 1e8 else "  -  ", sd, shh, ed, eh, ad, ah, tag))
    mid = [i for (i, d, sd, ed, shh, eh, _a, _b) in rows if i > 1 and d >= 0.30 and ed > TOL and eh > TOL]
    chg = [i for (i, d, *_r) in rows if i > 1 and d >= 0.30]
    print("[%s] VERDICT w=%s t=%s 中间帧数=%d 变动帧=%s 跨时≈%.2fs" % (LABEL, WS, TS, len(mid), chg, (0.10 + DT * chg[-1]) if chg else 0))
finally:
    shs("settings put global window_animation_scale 1"); shs("settings put global transition_animation_scale 1")
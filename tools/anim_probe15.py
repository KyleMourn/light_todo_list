# 探针 v15：几何自适应 + 设备时间戳 + 逐列归属分类
# 用于判定 TEMP 改动（slide_in_right 改成「从左进入 900ms」）是否在真机生效。
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL = sys.argv[1] if len(sys.argv) > 1 else "DIR"; N = 20
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c]).decode("utf-8", "replace")
def top():
    t = shs("dumpsys activity activities | grep -m1 topResumedActivity").strip()
    return t.split("/")[-1].split(" ")[0] if "/" in t else t
def row_center(t, tries=4):
    for _ in range(tries):
        shs("rm -f /sdcard/a.xml; uiautomator dump /sdcard/a.xml >/dev/null 2>&1")
        x = sh(["exec-out", "cat", "/sdcard/a.xml"]).decode("utf-8", "replace")
        for n in re.findall(r"<node[^>]*?/?>", x):
            m = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
            if m and b and m.group(1) == t:
                x0, y0, x1, y1 = [int(v) for v in b.groups()]
                if 200 < y0 and y1 < 1000: return ((x0 + x1) // 2, (y0 + y1) // 2)
        time.sleep(1.0)
    return None
def load(p): return np.asarray(Image.open(p).convert("L"), dtype=float)
def pull(r, l): sh(["pull", r, l]); return load(l)
def go_home():
    for _ in range(5):
        shs("am force-stop com.lighttodo.app"); time.sleep(0.8)
        shs("am start -W -n com.lighttodo.app/.MainActivity >/dev/null 2>&1"); time.sleep(5)
        if "MainActivity" in top(): return True
        shs("input keyevent 4"); time.sleep(1)
    return False
def colclass(f, home, det):
    H, W = f.shape; lab = np.full(W, -1, dtype=int)
    for x in range(0, W, 10):
        col = f[:, x]; best = {0: 1e9, 1: 1e9}
        for k, ref in ((0, home), (1, det)):
            for off in range(-60, 61, 15):
                xx = x + off
                if 0 <= xx < W:
                    e = np.abs(col[min(H, ref.shape[0]):] - ref[min(H, ref.shape[0]):, xx]).mean()
                    if e < best[k]: best[k] = e
        lab[x] = 0 if best[0] < best[1] else 1
    return lab
print("[%s] scale(w,t,a)=%s apk_installed=%s" % (LABEL, ",".join(shs("settings get global %s_scale" % k).strip() for k in ("window_animation", "transition_animation", "animator_duration")), shs("dumpsys package com.lighttodo.app | grep -m1 lastUpdateTime").strip()))
assert go_home(), "无法回到 MainActivity"
c = row_center("卡片 #5"); assert c, "取不到卡片 #5 坐标"
shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home.png")
shs("input tap %d %d" % c); time.sleep(3.5)
print("[%s] tap=%s 点击后=%s" % (LABEL, c, top()))
shs("screencap -p /sdcard/d.png"); det = pull("/sdcard/d.png", L + "ref_detail.png")
print("[%s] 参考帧差=%.2f HxW=%s" % (LABEL, float(np.abs(home - det).mean()), home.shape))
assert go_home(), "无法回到 MainActivity(2)"
c = row_center("卡片 #5"); assert c, "二次取坐标失败"
burst = "(cat /proc/uptime > /sdcard/t0.txt); (input tap %d %d) & sleep 0.05; rm -f /sdcard/ts.txt; i=1; while [ $i -le %d ]; do cat /proc/uptime >> /sdcard/ts.txt; screencap -p /sdcard/p$i.png; i=$((i+1)); done" % (c[0], c[1], N)
shs(burst)
sh(["pull", "/sdcard/t0.txt", L + "t0_%s.txt" % LABEL]); sh(["pull", "/sdcard/ts.txt", L + "ts_%s.txt" % LABEL])
t0 = float(open(L + "t0_%s.txt" % LABEL).read().split()[0])
stamps = [float(x.split()[0]) for x in open(L + "ts_%s.txt" % LABEL).read().splitlines() if x.strip()]
prev = None; rows = []
for i in range(1, len(stamps) + 1):
    f = pull("/sdcard/p%d.png" % i, "%s%s_f%02d.png" % (L, LABEL, i))
    d = None if prev is None else round(float(np.abs(f - prev).mean()), 3); prev = f
    lab = colclass(f, home, det)
    dc = [x for x in range(0, f.shape[1], 10) if lab[x] == 1]
    rows.append((i, stamps[i - 1] - t0, d, (min(dc), max(dc)) if dc else None))
moving = [r for r in rows if r[2] is not None and r[2] >= 0.30]
for (i, ts, d, sp) in rows:
    print("[%s] f%02d +%.2fs 帧间差=%s 详情列区间=%s" % (LABEL, i, ts, ("%.3f" % d) if d is not None else "  -  ", ("%d..%d" % sp) if sp else "无"))
if moving:
    print("[%s] VERDICT 可见滑动帧=%d 首末时间=+%.2fs..+%.2fs 跨度=%.2fs 首帧详情列=%s 末帧详情列=%s" %
          (LABEL, len(moving), moving[0][1], moving[-1][1], moving[-1][1] - moving[0][1],
           ("%d..%d" % moving[0][3]) if moving[0][3] else "无", ("%d..%d" % moving[-1][3]) if moving[-1][3] else "无"))
print("[%s] DONE 结束页面=%s" % (LABEL, top()))
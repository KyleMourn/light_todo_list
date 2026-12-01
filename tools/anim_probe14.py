# 探针 v14：方向判定（TEMP 改动：新页从左进入、900ms）。若 Anim.Push 生效，必见「详情页从左侧进入且更慢」
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL = sys.argv[1] if len(sys.argv) > 1 else "DIR"
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"; N = 20
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c]).decode("utf-8", "replace")
def top():
    t = shs("dumpsys activity activities | grep -m1 topResumedActivity").strip()
    return t.split("/")[-1].split(" ")[0] if "/" in t else t
def dump_nodes():
    shs("rm -f /sdcard/a.xml; uiautomator dump /sdcard/a.xml >/dev/null 2>&1")
    return sh(["exec-out", "cat", "/sdcard/a.xml"]).decode("utf-8", "replace")
def row_center(t, tries=4):
    for _ in range(tries):
        x = dump_nodes()
        for n in re.findall(r"<node[^>]*?/?>", x):
            m = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
            if m and b and m.group(1) == t:
                x0, y0, x1, y1 = [int(v) for v in b.groups()]
                if y0 > 200 and y1 < 900: return ((x0 + x1) // 2, (y0 + y1) // 2)
        time.sleep(1.0)
    return None
def load(p): return np.asarray(Image.open(p).convert("L"), dtype=float)
def pull(r, l): sh(["pull", r, l]); return load(l)
def go_home_app():
    for _ in range(5):
        shs("am force-stop com.lighttodo.app"); time.sleep(0.8)
        shs("am start -W -n com.lighttodo.app/.MainActivity >/dev/null 2>&1"); time.sleep(5)
        if "MainActivity" in top(): return True
        shs("input keyevent 4"); time.sleep(1)
    return False
def colclass(f, home, det):
    H, W = f.shape; lab = np.full(W, -1, dtype=int)
    for x in range(200, 2300, 10):
        col = f[:, x]; best = {0: 1e9, 1: 1e9}
        for k, ref in ((0, home), (1, det)):
            for off in range(-40, 41, 10):
                xx = x + off
                if 0 <= xx < W:
                    e = np.abs(col - ref[:, xx]).mean()
                    if e < best[k]: best[k] = e
        lab[x] = 0 if best[0] < best[1] else 1
    return lab
print("[%s] scale(w,t,a)=%s" % (LABEL, ",".join(shs("settings get global %s_scale" % k).strip() for k in ("window_animation", "transition_animation", "animator_duration"))))
ok = False
for attempt in range(3):
    if not go_home_app(): print("[%s] 第%d次: 无法回到 MainActivity" % (LABEL, attempt + 1)); continue
    c = row_center("卡片 #5")
    if not c: print("[%s] 第%d次: 取不到卡片 #5 坐标" % (LABEL, attempt + 1)); continue
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home.png")
    shs("input tap %d %d" % c); time.sleep(3.5)
    tp = top()
    if "CardDetail" not in tp: print("[%s] 第%d次: 点击后页面=%s，重试" % (LABEL, attempt + 1, tp)); continue
    shs("screencap -p /sdcard/d.png"); det = pull("/sdcard/d.png", L + "ref_detail.png")
    print("[%s] tap=%s 进入详情页 OK 参考帧差=%.2f" % (LABEL, c, float(np.abs(home - det).mean())))
    if not go_home_app(): print("[%s] 无法回到 MainActivity(2)" % LABEL); continue
    c = row_center("卡片 #5")
    if not c: print("[%s] 二次取坐标失败" % LABEL); continue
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
        span = ("%d-%d" % (min(detcols), max(detcols))) if detcols else "无详情列"
        print("[%s] f%02d +%.2fs 帧间差=%s 详情列=%s" % (LABEL, i, stamps[i - 1] - t0, ("%.3f" % d) if d is not None else "  -  ", span))
    ok = True; break
print("[%s] DONE ok=%s 结束页面=%s" % (LABEL, ok, top()))
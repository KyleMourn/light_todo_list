# 探针 v16：只做采集（T1 判定：Activity Transitions API 的 @transition/slide(bottom) 900ms 是否被真机采用）
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL = sys.argv[1] if len(sys.argv) > 1 else "T1"; N = 16
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c]).decode("utf-8", "replace")
def top():
    t = shs("dumpsys activity activities | grep -m1 topResumedActivity").strip()
    return t.split("/")[-1].split(" ")[0] if "/" in t else t
def row_center(t, tries=5):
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
def go_home():
    for _ in range(5):
        shs("am force-stop com.lighttodo.app"); time.sleep(0.8)
        shs("am start -W -n com.lighttodo.app/.MainActivity >/dev/null 2>&1"); time.sleep(5)
        if "MainActivity" in top(): return True
        shs("input keyevent 4"); time.sleep(1)
    return False
def load(p): return np.asarray(Image.open(p).convert("L"), dtype=float)
assert go_home(), "无法回到 MainActivity"
c = row_center("卡片 #5"); assert c, "取不到卡片 #5"
burst = "(cat /proc/uptime > /sdcard/t0.txt); (input tap %d %d) & sleep 0.05; rm -f /sdcard/ts.txt; i=1; while [ $i -le %d ]; do cat /proc/uptime >> /sdcard/ts.txt; screencap -p /sdcard/q$i.png; i=$((i+1)); done" % (c[0], c[1], N)
shs(burst)
sh(["pull", "/sdcard/t0.txt", L + "t0_%s.txt" % LABEL]); sh(["pull", "/sdcard/ts.txt", L + "ts_%s.txt" % LABEL])
t0 = float(open(L + "t0_%s.txt" % LABEL).read().split()[0])
stamps = [float(x.split()[0]) for x in open(L + "ts_%s.txt" % LABEL).read().splitlines() if x.strip()]
prev = None
for i in range(1, len(stamps) + 1):
    sh(["pull", "/sdcard/q%d.png" % i, "%s%s_f%02d.png" % (L, LABEL, i)])
    f = load(L + "%s_f%02d.png" % (LABEL, i))
    d = None if prev is None else round(float(np.abs(f - prev).mean()), 3); prev = f
    print("[%s] f%02d +%.2fs 帧间差=%s 亮度均值=%.1f" % (LABEL, i, stamps[i - 1] - t0, ("%.3f" % d) if d is not None else "  -  ", float(f.mean())))
print("[%s] DONE tap=%s 结束页面=%s" % (LABEL, c, top()))
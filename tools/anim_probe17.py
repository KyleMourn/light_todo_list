# 探针 v17：简单可靠 —— 逐个 screencap（不用 burst），判定 3000ms 动画是否存在
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL = sys.argv[1] if len(sys.argv) > 1 else "SLOW"; N = 10; DT = 0.4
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
shs("screencap -p /sdcard/h.png"); sh(["pull", "/sdcard/h.png", L + "ref_home.png"]); home = load(L + "ref_home.png")
shs("input tap %d %d" % c)
t0 = time.time()
for i in range(1, N + 1):
    shs("screencap -p /sdcard/s%d.png" % i); sh(["pull", "/sdcard/s%d.png" % i, "%s%s_f%02d.png" % (L, LABEL, i)])
    time.sleep(DT)
t1 = time.time()
shs("screencap -p /sdcard/d.png"); sh(["pull", "/sdcard/d.png", L + "ref_detail.png"]); det = load(L + "ref_detail.png")
prev = None
for i in range(1, N + 1):
    f = load("%s%s_f%02d.png" % (L, LABEL, i))
    d = None if prev is None else round(float(np.abs(f - prev).mean()), 3); prev = f
    # 左上 1/4 区域（首页有标题、详情页是空白灰底）的均值差 -> 判断是哪一页
    left = f[200:900, 0:600].mean(); full = f.mean()
    print("[%s] f%02d t≈%.2fs 帧间差=%s 左上区均值=%.1f 全屏均值=%.1f (首页左上≈%.1f 详情左上≈%.1f)" %
          (LABEL, i, DT * (i - 1), ("%.3f" % d) if d is not None else "  -  ", left, full, home[200:900, 0:600].mean(), det[200:900, 0:600].mean()))
print("[%s] 采集完成 用时%.1fs 结束页面=%s" % (LABEL, t1 - t0, top()))
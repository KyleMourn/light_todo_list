# 探针 v19（终局验收）：真实动画 + window_animation_scale=10 慢动作连拍，逐列归属与接缝定位
# 与 v18 的区别：参考帧改为「动作前 pre / 动作后 post」，与 push/pop 方向无关，只回答「两页各占多少列、接缝在哪」。
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL = sys.argv[1]; MODE = sys.argv[2] if len(sys.argv) > 2 else "push"; N = 14
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c]).decode("utf-8", "replace")
def top():
    t = shs("dumpsys activity activities | grep -m1 topResumedActivity").strip()
    return t.split("/")[-1].split(" ")[0] if "/" in t else t
def row_center(t, tries=6):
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
    for _ in range(4):
        shs("am force-stop com.lighttodo.app"); time.sleep(0.8)
        shs("am start -W -n com.lighttodo.app/.MainActivity >/dev/null 2>&1"); time.sleep(5)
        if "MainActivity" in top(): return True
        shs("input keyevent 4"); time.sleep(1)
    return False
def load(p): return np.asarray(Image.open(p).convert("L"), dtype=float)
def shot(name):
    shs("screencap -p /sdcard/%s.png" % name); sh(["pull", "/sdcard/%s.png" % name, L + name + ".png"]); return load(L + name + ".png")
assert go_home(), "无法回到 MainActivity"
c = row_center("卡片 #5"); assert c, "取不到卡片 #5"
if MODE == "pop":
    shs("input tap %d %d" % c); time.sleep(4)
    print("[%s] 已在详情页 -> %s" % (LABEL, top()))
action = ("input tap %d %d" % c) if MODE == "push" else "input keyevent 4"
pre = shot("pre_" + LABEL)
persist = ("input tap %d %d" % c) if MODE == "push" else None
burst = "(cat /proc/uptime > /sdcard/t0.txt); (%s) & sleep 0.05; rm -f /sdcard/ts.txt; i=1; while [ $i -le %d ]; do cat /proc/uptime >> /sdcard/ts.txt; screencap -p /sdcard/q$i.png; i=$((i+1)); done" % (action, N)
shs(burst)
sh(["pull", "/sdcard/t0.txt", L + "t0_%s.txt" % LABEL]); sh(["pull", "/sdcard/ts.txt", L + "ts_%s.txt" % LABEL])
t0 = float(open(L + "t0_%s.txt" % LABEL).read().split()[0])
stamps = [float(x.split()[0]) for x in open(L + "ts_%s.txt" % LABEL).read().splitlines() if x.strip()]
post = shot("post_" + LABEL)
BAND = slice(200, 1400)
print("[%s] pre=%s post=%s 参考帧差=%.2f HxW=%s" % (LABEL, "MainActivity" if MODE == "push" else "CardDetail", top(), float(np.abs(pre[BAND] - post[BAND]).mean()), pre.shape))
prev = None
for i in range(1, len(stamps) + 1):
    sh(["pull", "/sdcard/q%d.png" % i, "%s%s_f%02d.png" % (L, LABEL, i)])
    f = load("%s%s_f%02d.png" % (L, LABEL, i))
    d = None if prev is None else round(float(np.abs(f - prev).mean()), 3); prev = f
    ep = np.abs(f[BAND] - pre[BAND]).mean(axis=0); en = np.abs(f[BAND] - post[BAND]).mean(axis=0)
    cls = np.where((ep < 8) & (ep <= en), "P", np.where((en < 8) & (en < ep), "N", "."))
    pp, pn = 100.0 * (cls == "P").mean(), 100.0 * (cls == "N").mean()
    ip = np.where(cls == "P")[0]; iN = np.where(cls == "N")[0]
    seam = "-"
    if len(ip) and len(iN):
        x = int(max(ip.min(), iN.min()))
        seam = "%d(%s|%s)" % (x, cls[max(0, x - 2)], cls[min(len(cls) - 1, x + 2)])
    elif len(ip): seam = "全 pre"
    elif len(iN): seam = "全 post"
    print("[%s] f%02d +%.2fs 帧间差=%s 均值=%.1f 占比: 前页%.0f%% 后页%.0f%% 未定%.0f%% 接缝x=%s" %
          (LABEL, i, stamps[i - 1] - t0, ("%7.3f" % d) if d is not None else "   -   ", float(f.mean()), pp, pn, 100 - pp - pn, seam))
print("[%s] DONE 结束页面=%s" % (LABEL, top()))
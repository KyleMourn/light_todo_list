# 转场探针 v6：在 lead 用的判据下（global transition_animation_scale=10，260ms→2.6s）
# 抓 push / pop 的中间帧序列，逐列分类（更接近 home 还是 detail），输出「分界位置」随时间的变化。
# 位移 ⇒ 每帧应出现「左段≈旧页、右段≈新页」的竖直分界，且分界随帧单向移动；
# 交叉淡入 ⇒ 没有分界，所有列与两页都不像（min 误差普遍偏大）。
import re, subprocess, sys, time
import numpy as np
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c])
def row_center(text):
    shs("uiautomator dump /sdcard/a.xml")
    x = sh(["exec-out", "cat", "/sdcard/a.xml"]).decode("utf-8", "replace")
    for n in re.findall(r"<node[^>]*?/?>", x):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if t and b and t.group(1) == text:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]; return ((x0+x1)//2, (y0+y1)//2)
    return None
def load(p): return np.asarray(Image.open(p).convert("L"), dtype=np.int32)
def pull(r, l): sh(["pull", r, l]); return load(l)

def classify(m, home, detail, th=6):
    H, W = m.shape; xs = list(range(0, W, 8))
    dh = np.array([np.abs(home[:, x] - m[:, x]).mean() for x in xs])
    dd = np.array([np.abs(detail[:, x] - m[:, x]).mean() for x in xs])
    kind = "".join("H" if a < b else "D" for a, b in zip(dh, dd))
    mins = np.minimum(dh, dd)
    # 分界位置：分类串中 H->D 的切换点占比（首个 D 之后不再回 H 才算清晰分界）
    bnd = None
    first_d = kind.find("D")
    if first_d >= 0 and "H" not in kind[first_d:]: bnd = xs[first_d] / W
    return kind, float((mins < th).mean()), bnd, float(mins.mean())

shs("settings put global transition_animation_scale 10")
shs("settings put global window_animation_scale 1")
try:
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
    c = row_center("卡片 #5"); print("卡片#5 行中心:", c, " transition_scale:", shs("settings get global transition_animation_scale").decode().strip())
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home.png")
    shs("input tap %d %d" % c); time.sleep(5)
    shs("screencap -p /sdcard/d.png"); detail = pull("/sdcard/d.png", L + "ref_detail.png")
    print("参考帧: home vs detail meanerr=%.1f" % np.abs(home - detail).mean())

    for direction in ("PUSH", "POP"):
        for run in range(1):
            shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
            c = row_center("卡片 #5")
            if direction == "PUSH":
                trig = "input tap %d %d" % c
            else:
                shs("input tap %d %d" % c); time.sleep(5); trig = "input keyevent KEYCODE_BACK"
            cmd = "(%s) & sleep 0.12; screencap -p /sdcard/s1.png" % trig
            for i in range(2, 11):
                cmd += "; sleep 0.22; screencap -p /sdcard/s%d.png" % i
            shs(cmd)
            for i in range(1, 11):
                m = pull("/sdcard/s%d.png" % i, "%sanim6_%s_r%d_f%d.png" % (L, direction.lower(), run, i))
                kind, pct, bnd, meanmin = classify(m, home, detail)
                print("%s r%df%-2d 分类=%s 一致列占比=%3.0f%% 分界=%s min均差=%.1f" %
                      (direction, run, i, kind, pct * 100, ("%.0f%%" % (bnd * 100)) if bnd is not None else "无", meanmin))
            time.sleep(3)
finally:
    shs("settings put global transition_animation_scale 1"); shs("settings put global window_animation_scale 1")
    print("恢复 transition_animation_scale =", shs("settings get global transition_animation_scale").decode().strip())

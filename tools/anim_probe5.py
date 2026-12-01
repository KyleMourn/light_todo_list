# 转场探针 v5：只回答一个问题——push 中间帧到底是「横向位移」还是「淡入淡出」
# windowAnimationStyle 的窗口动画受 global window_animation_scale 控制，故把它设 10（260ms→2.6s）。
import re, subprocess, sys, time
import numpy as np
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c])
def resumed():
    o = shs("dumpsys activity activities | grep -m2 -E 'topResumedActivity|mResumedActivity'").decode("utf-8", "replace")
    m = re.search(r"(MainActivity|CardDetailActivity|WidgetSettingsActivity|EditTodoActivity)", o)
    return m.group(1) if m else "?"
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

def band_shift(m, ref, y0, y1, smax=700, step=8):
    """在水平带 y0:y1 上，ref 相对 m 的最佳水平平移量（>0 表示 m = ref 左移了该像素数）"""
    best, berr = None, 1e9
    for s in range(0, smax + 1, step):
        if s >= ref.shape[1]: break
        e = np.abs(ref[y0:y1, s:] - m[y0:y1, 0:ref.shape[1] - s]).mean()
        if e < berr: best, berr = s, e
    return best, round(float(berr), 1)

shs("settings put global window_animation_scale 10")
shs("settings put global transition_animation_scale 1")
try:
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
    c = row_center("卡片 #5"); print("卡片#5 行中心:", c, " resumed:", resumed())
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L + "ref_home.png")
    shs("input tap %d %d" % c); time.sleep(4)
    detail = pull("/sdcard/d.png", None) if False else None
    shs("screencap -p /sdcard/d.png"); detail = pull("/sdcard/d.png", L + "ref_detail.png")
    print("详情页 resumed:", resumed(), " ref meanerr(home,detail)=%.1f" % np.abs(home - detail).mean())

    for run in range(1):
        shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
        c = row_center("卡片 #5")
        cmd = "(input tap %d %d) & sleep 0.30; screencap -p /sdcard/m1.png" % c
        for i in range(2, 9):
            cmd += "; sleep 0.30; screencap -p /sdcard/m%d.png" % i
        shs(cmd)
        print("连拍后 resumed:", resumed())
        for i in range(1, 9):
            m = pull("/sdcard/m%d.png" % i, "%spush_v5_r%d_f%d.png" % (L, run, i))
            mid0, mid1 = m.shape[0] // 3, (m.shape[0] * 2) // 3
            sh_top = band_shift(m, home, 100, 400); sh_mid = band_shift(m, home, mid0, mid1); sh_bot = band_shift(m, home, 1700, 2100)
            sd_top = band_shift(m, detail, 100, 400); sd_mid = band_shift(m, detail, mid0, mid1); sd_bot = band_shift(m, detail, 1700, 2100)
            print("f%d  vs HOME 位移: top=%s mid=%s bot=%s | vs DETAIL 位移: top=%s mid=%s bot=%s" %
                  (i, sh_top, sh_mid, sh_bot, sd_top, sd_mid, sd_bot))
        time.sleep(2)
finally:
    shs("settings put global window_animation_scale 1"); shs("settings put global transition_animation_scale 1")
    print("恢复:", shs("settings get global window_animation_scale").decode().strip(), shs("settings get global transition_animation_scale").decode().strip())

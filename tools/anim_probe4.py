# 转场探针 v4（修复后专用判据）
# 关键：windowAnimationStyle 提供的 Activity 窗口动画由 global window_animation_scale 缩放，
# 而不是 transition_animation_scale（后者只管 Activity Transitions API 的 fade）。
# 因此这里把 window_animation_scale 设为 10（260ms→2.6s），抓中间帧看「竖直分界」是否随时间单向移动。
import re, subprocess, sys, time
import numpy as np
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
LOCAL = "artifacts/shot/"
TH = 6

def sh(args): return subprocess.run(A + args, capture_output=True).stdout
def shs(cmd): return sh(["shell", cmd])
def dump():
    shs("uiautomator dump /sdcard/a.xml"); return sh(["exec-out", "cat", "/sdcard/a.xml"]).decode("utf-8", "replace")
def row_center(text):
    for n in re.findall(r"<node[^>]*?/?>", dump()):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if t and b and t.group(1) == text:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]; return ((x0+x1)//2, (y0+y1)//2)
    return None
def load(p): return np.asarray(Image.open(p).convert("L"), dtype=np.int32)
def pull(remote, local): sh(["pull", remote, local]); return load(local)

def analyze(m, home, detail):
    """返回: (与两参考帧之一一致的列占比, 与 detail 一致的列占比, 右侧连续 detail 区起点比例, 左侧 20% 区域 home 最佳左移量)"""
    H, W = m.shape
    xs = list(range(0, W, 8))
    dd = np.array([np.abs(detail[:, x] - m[:, x]).mean() for x in xs])
    dh = np.array([np.abs(home[:, x] - m[:, x]).mean() for x in xs])
    mins = np.minimum(dh, dd)
    pct_any = float((mins < TH).mean())
    pct_d = float((dd < TH).mean())
    # 右侧连续「等于 detail」区块的起点（从最右往左扫）
    start = None
    for i in range(len(xs) - 1, -1, -1):
        if dd[i] < TH: start = i
        else: break
    frac = None if start is None else xs[start] / W
    # 左侧 20% 列：home 水平左移多少最贴合（旧页 slide_out_left 会整体左移）
    x_hi = int(W * 0.2)
    best, berr = None, 1e9
    for s in range(0, int(W * 0.35) + 1, 8):
        if x_hi + s + 1 > W: break
        e = np.abs(home[:, s:x_hi + s] - m[:, 0:x_hi]).mean()
        if e < berr: best, berr = s, e
    return pct_any, pct_d, frac, (best, round(float(berr), 1))

def burst(tag, count, first_sleep, gap):
    cmd = "(input tap %d %d) & sleep %.2f; screencap -p /sdcard/m1.png" % (C[0], C[1], first_sleep)
    for i in range(2, count + 1):
        cmd += "; sleep %.2f; screencap -p /sdcard/m%d.png" % (gap, i)
    shs(cmd)
    out = []
    for i in range(1, count + 1):
        local = "%sanim_fixed_%s_f%d.png" % (LOCAL, tag, i)
        out.append((i, pull("/sdcard/m%d.png" % i, local), local))
    return out

print("scales before:", shs("settings get global window_animation_scale").decode().strip(),
      shs("settings get global transition_animation_scale").decode().strip())
shs("settings put global window_animation_scale 10")
shs("settings put global transition_animation_scale 1")
try:
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
    C = row_center("卡片 #5")
    print("卡片#5 行中心:", C, "window_scale =", shs("settings get global window_animation_scale").decode().strip())
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", LOCAL + "ref_home.png")
    shs("input tap %d %d" % C); time.sleep(4)
    shs("screencap -p /sdcard/d.png"); detail = pull("/sdcard/d.png", LOCAL + "ref_detail.png")
    print("参考帧就绪", home.shape, detail.shape)

    for run in range(2):  # push：首页 -> 详情
        shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
        for i, m, local in burst("push_r%d" % run, 5, 0.35, 0.45):
            pct_any, pct_d, frac, (s, se) = analyze(m, home, detail)
            print("PUSH r%df%d: 与之一致列占比=%.0f%%  等于详情列占比=%.0f%%  右侧连续详情区起点=%s  左15%%区home最佳左移=%dpx(err=%.1f)" %
                  (run, i, pct_any * 100, pct_d * 100, ("%.0f%%" % (frac * 100)) if frac is not None else "无", s, se))
        time.sleep(3)

    for run in range(2):  # pop：详情 -> 首页（系统返回键）
        shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
        shs("input tap %d %d" % C); time.sleep(4)
        shs("(input keyevent KEYCODE_BACK) & sleep %.2f; screencap -p /sdcard/b1.png" % 0.35)
        for i in range(2, 6):
            shs("sleep 0.45; screencap -p /sdcard/b%d.png" % i)
        for i in range(1, 6):
            local = LOCAL + "anim_fixed_back_r%d_f%d.png" % (run, i)
            m = pull("/sdcard/b%d.png" % i, local)
            pct_any, pct_d, frac, (s, se) = analyze(m, home, detail)
            print("POP  r%df%d: 与之一致列占比=%.0f%%  等于详情列占比=%.0f%%  右侧连续详情区起点=%s  左15%%区home最佳左移=%dpx(err=%.1f)" %
                  (run, i, pct_any * 100, pct_d * 100, ("%.0f%%" % (frac * 100)) if frac is not None else "无", s, se))
        time.sleep(3)
finally:
    shs("settings put global window_animation_scale 1")
    shs("settings put global transition_animation_scale 1")
    print("已恢复 window_animation_scale =", shs("settings get global window_animation_scale").decode().strip(),
          " transition_animation_scale =", shs("settings get global transition_animation_scale").decode().strip())

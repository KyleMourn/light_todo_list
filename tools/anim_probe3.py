# 转场探针 v3：把系统 transition 动画放慢 10 倍（260ms→2.6s），抓中间帧判断「横向推入」还是「淡入淡出」，最后恢复设置
import re, subprocess, sys, time
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
LOCAL = "artifacts/shot/"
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
def grey(p):
    im = Image.open(p).convert("L"); return im.load(), im.size
shs("settings put global transition_animation_scale 10")
try:
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
    c = row_center("卡片 #5")
    print("卡片#5 行中心:", c, " transition_scale =", shs("settings get global transition_animation_scale").decode().strip())
    shs("screencap -p /sdcard/h.png"); sh(["pull", "/sdcard/h.png", LOCAL + "ref_home.png"])
    shs(f"input tap {c[0]} {c[1]}"); time.sleep(4)
    shs("screencap -p /sdcard/d.png"); sh(["pull", "/sdcard/d.png", LOCAL + "ref_detail.png"])
    print("参考帧就绪")
    # 回首页后开始慢动作连拍
    for run in range(2):
        shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
        shs(f"(input tap {c[0]} {c[1]}) & sleep 0.5; screencap -p /sdcard/m1.png; sleep 0.4; screencap -p /sdcard/m2.png; sleep 0.4; screencap -p /sdcard/m3.png; sleep 0.5; screencap -p /sdcard/m4.png")
        time.sleep(4)
        for i in (1, 2, 3, 4):
            local = LOCAL + f"slow_r{run}_{i}.png"
            sh(["pull", f"/sdcard/m{i}.png", local])
            pa, (W, H) = grey(LOCAL + "ref_home.png"); pb, _ = grey(LOCAL + "ref_detail.png"); pm, _ = grey(local)
            cols = []
            for x in range(0, W, 12):
                dh = sum(abs(pa[x, y] - pm[x, y]) for y in range(0, H, 24)) / (H // 24)
                dd = sum(abs(pb[x, y] - pm[x, y]) for y in range(0, H, 24)) / (H // 24)
                cols.append((x, dh, dd, "H" if dh < dd else "D"))
            # 判定：若为位移，多数列会「几乎等于其中之一」(min 很小)；若为叠加，min 普遍偏大
            mins = [min(c[1], c[2]) for c in cols]
            small = sum(1 for v in mins if v < 6) / len(mins)
            s = "".join(c[3] for c in cols)
            print(f"r{run}f{i}: 分类={s}  与之一致(min<6)列占比={small:.0%}")
finally:
    shs("settings put global transition_animation_scale 1")
    print("已恢复 transition_animation_scale =", shs("settings get global transition_animation_scale").decode().strip())

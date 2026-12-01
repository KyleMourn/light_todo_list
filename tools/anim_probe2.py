# 转场探针 v2：把 tap 与 screencap 放进同一条设备 shell，避免 adb 往返吃掉 260ms 动画
# 判据：若为横向推入，中间帧会出现「左半像首页 / 右半像详情页」的竖直分界；若为淡入淡出则整屏混合。
import re, subprocess, sys, time
from PIL import Image
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
LOCAL = "artifacts/shot/"
def sh(args):
    return subprocess.run(A + args, capture_output=True).stdout
def shs(cmd):
    return sh(["shell", cmd])
def dump():
    shs("uiautomator dump /sdcard/a.xml"); return sh(["exec-out", "cat", "/sdcard/a.xml"]).decode("utf-8", "replace")
def row_center(text):
    for n in re.findall(r"<node[^>]*?/?>", dump()):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if t and b and t.group(1) == text:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]; return ((x0+x1)//2, (y0+y1)//2)
    return None
def grab(remote, local):
    sh(["shell", "screencap", "-p", remote]); sh(["pull", remote, LOCAL + local])
    return LOCAL + local
def grey(p):
    im = Image.open(p).convert("L"); return im, im.load(), im.size
def coldist(a, b, step=12):
    ia, pa, (W, H) = grey(a); ib, pb, _ = grey(b)
    out = []
    for x in range(0, W, step):
        s = 0; n = 0
        for y in range(0, H, 24):
            s += abs(pa[x, y] - pb[x, y]); n += 1
        out.append((x, s / n))
    return out, W
# 1) 首页参考帧
shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
c = row_center("卡片 #5")
print("卡片#5 行中心:", c)
home = grab("/sdcard/h.png", "ref_home.png")
# 2) 详情页参考帧
shs(f"input tap {c[0]} {c[1]}"); time.sleep(3)
det = grab("/sdcard/d.png", "ref_detail.png")
# 3) 回到首页，逐个延迟抓中间帧
for delay in (0.08, 0.14, 0.20, 0.26):
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(5)
    shs(f"input tap {c[0]} {c[1]} & sleep {delay}; screencap -p /sdcard/m.png")
    time.sleep(3)
    local = LOCAL + f"mid_{int(delay*100):03d}.png"
    sh(["pull", "/sdcard/m.png", local])
    # 判定：逐列比较与 home / detail 的差异，找分类翻转点
    dh, W = coldist(home, local)
    dd, _ = coldist(det, local)
    cls = ["H" if dh[i][1] < dd[i][1] else "D" for i in range(len(dh))]
    # 混合程度：两边的平均差异
    mh = sum(v for _, v in dh) / len(dh); md = sum(v for _, v in dd) / len(dd)
    s = "".join(cls)
    # 找最左的 D 段起点
    firstD = s.find("D"); lastH = s.rfind("H")
    print(f"delay={delay}s  与首页平均差={mh:.1f} 与详情平均差={md:.1f}  分类串={s[:18]}...{s[-6:]}")
    print(f"          最左 D 列 x={dh[firstD][0] if firstD>=0 else -1}   最右 H 列 x={dh[lastH][0] if lastH>=0 else -1}")

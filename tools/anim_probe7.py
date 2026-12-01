# 转场探针 v7：位移感知判据 + 标签
# 判据说明：横向推入时，某一列 x 上看到的「旧页内容」来自旧页的 x+s（旧页被整体左移 s），
# 「新页内容」来自新页的 x+d（新页自右滑入）。交叉淡入则不存在这样的 (s,d)，
# 而且分界位置应随帧单向移动。参数：python anim_probe7.py <label>
import re, subprocess, sys, time
import numpy as np
from PIL import Image
LABEL = sys.argv[1] if len(sys.argv) > 1 else "run"
A = ["adb", "-s", "2eeb17a9"]; L = "artifacts/shot/"
def sh(a): return subprocess.run(A + a, capture_output=True).stdout
def shs(c): return sh(["shell", c])
def row_center(t):
    shs("uiautomator dump /sdcard/a.xml")
    x = sh(["exec-out", "cat", "/sdcard/a.xml"]).decode("utf-8", "replace")
    for n in re.findall(r"<node[^>]*?/?>", x):
        m = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if m and b and m.group(1) == t:
            x0,y0,x1,y1 = [int(v) for v in b.groups()]; return ((x0+x1)//2, (y0+y1)//2)
    return None
def load(p): return np.asarray(Image.open(p).convert("L"), dtype=np.int32)
def pull(r,l): sh(["pull", r, l]); return load(l)

def best_shift(f, ref, band=(100,400), lo=-1000, hi=400, step=4):
    y0,y1 = band; W = ref.shape[1]; best,berr = None,1e18
    for s in range(lo,hi+1,step):
        if s>=0: a=ref[y0:y1, s:]; b=f[y0:y1, 0:W-s]
        else:    a=ref[y0:y1, 0:W+s]; b=f[y0:y1, -s:]
        n=min(a.shape[1], b.shape[1])
        if n < 200: continue
        e = np.abs(a[:,:n]-b[:,:n]).mean()
        if e < berr: best,berr = s,e
    return best, round(float(berr),1)

def measure(f, home, det, th=10):
    H,W = f.shape
    sh_, eh = best_shift(f, home); sd_, ed = best_shift(f, det)
    cnt=tot=0; bnd=None
    for x in range(0, W, 8):
        xh, xd = x+sh_, x+sd_
        eh_ = np.abs(home[:,xh]-f[:,x]).mean() if 0<=xh<W else 1e9
        ed_ = np.abs(det[:,xd]-f[:,x]).mean()  if 0<=xd<W else 1e9
        tot += 1
        if min(eh_,ed_) < th:
            cnt += 1
            if bnd is None and ed_ < eh_: bnd = x
    return sh_, eh, sd_, ed, cnt/max(tot,1), bnd

shs("settings put global transition_animation_scale 10"); shs("settings put global window_animation_scale 1")
try:
    shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
    c = row_center("卡片 #5")
    shs("screencap -p /sdcard/h.png"); home = pull("/sdcard/h.png", L+"ref_home.png")
    shs("input tap %d %d" % c); time.sleep(5)
    shs("screencap -p /sdcard/d.png"); det = pull("/sdcard/d.png", L+"ref_detail.png")
    print("[%s] 参考帧 meanerr(home,detail)=%.1f" % (LABEL, np.abs(home-det).mean()))
    for direction in ("PUSH","POP"):
        shs("am force-stop com.lighttodo.app"); shs("am start -n com.lighttodo.app/.MainActivity"); time.sleep(6)
        c = row_center("卡片 #5")
        if direction == "PUSH": trig = "input tap %d %d" % c
        else:
            shs("input tap %d %d" % c); time.sleep(5); trig = "input keyevent KEYCODE_BACK"
        cmd = "(%s) & sleep 0.12; screencap -p /sdcard/p1.png" % trig
        for i in range(2, 9): cmd += "; sleep 0.22; screencap -p /sdcard/p%d.png" % i
        shs(cmd)
        for i in range(1,9):
            f = pull("/sdcard/p%d.png" % i, "%s%s_%s_f%d.png" % (L, LABEL, direction.lower(), i))
            sh_,eh,sd_,ed,pct,bnd = measure(f, home, det)
            print("[%s] %s f%d 旧页位移=%5d(err%6.1f) 新页位移=%5d(err%6.1f) 列一致率=%3.0f%% 分界x=%s"
                  % (LABEL, direction, i, sh_,eh, sd_,ed, pct*100, bnd))
        time.sleep(3)
finally:
    shs("settings put global transition_animation_scale 1"); shs("settings put global window_animation_scale 1")
    print("[%s] 恢复 transition_animation_scale =" % LABEL, shs("settings get global transition_animation_scale").decode().strip())

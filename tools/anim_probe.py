# 转场探针：在 push（首页→卡片详情）瞬间连拍，判断到底是「横向推入」还是「淡入淡出」
import re, subprocess, sys, time
from PIL import Image
import io
sys.stdout.reconfigure(encoding="utf-8", errors="replace")
A = ["adb", "-s", "2eeb17a9"]
def sh(a): return subprocess.run(A + a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout
def shot_bytes():
    return subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout
def dump():
    sh(["shell", "uiautomator", "dump", "/sdcard/a.xml"]); return sh(["exec-out", "cat", "/sdcard/a.xml"])
def row_center(text):
    for n in re.findall(r"<node[^>]*?/?>", dump()):
        t = re.search(r'text="([^"]*)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if t and b and t.group(1) == text:
            x0, y0, x1, y1 = [int(v) for v in b.groups()]; return ((x0+x1)//2, (y0+y1)//2)
    return None
def analyse(buf):
    im = Image.open(io.BytesIO(buf)).convert("L"); px = im.load(); W, H = im.size
    band = range(0, H, 24)
    cols = [sum(px[x, y] for y in band) / len(list(band)) for x in range(W)]
    # 找竖直方向上最强烈的边界（相邻列亮度差最大的位置）
    diffs = [(abs(cols[x + 1] - cols[x]), x) for x in range(0, W - 1, 2)]
    d, x = max(diffs)
    # 「新页」特征：右上角出现蓝色「外观」按钮 —— 用蓝色像素计数近似
    rgb = Image.open(io.BytesIO(buf)).convert("RGB"); rp = rgb.load()
    blue = sum(1 for x2 in range(600, 1080, 4) for y2 in range(120, 260, 4)
               if rp[x2, y2][2] > 180 and rp[x2, y2][0] < 120)
    return d, x, blue
sh(["shell", "am", "force-stop", "com.lighttodo.app"]); sh(["shell", "am", "start", "-n", "com.lighttodo.app/.MainActivity"])
time.sleep(6)
c = row_center("卡片 #5")
print("卡片#5 行中心:", c)
frames = []
sh(["shell", "input", "tap", str(c[0]), str(c[1])])
for i in range(8):
    frames.append(shot_bytes())
t0 = time.time()
for i, f in enumerate(frames):
    try:
        d, x, blue = analyse(f)
        print(f"frame{i}: 最强竖直边界 x={x} 强度={d:.1f} 蓝色像素={blue}")
    except Exception as e:
        print(f"frame{i}: 解析失败 {e}")
print("连拍耗时 %.2fs" % (time.time() - t0))
time.sleep(2)
open("artifacts/shot/anim_end.png", "wb").write(shot_bytes())
print("终点帧已存 artifacts/shot/anim_end.png")

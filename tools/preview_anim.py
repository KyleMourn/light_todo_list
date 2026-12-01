# -*- coding: utf-8 -*-
"""量「切开关后预览卡的跳动」：从点按到稳定逐帧抓图，报告卡片内容何时到位。

为什么要抓这一段：真机日志显示首帧的视口高度是 437px，重新测量后变成 503px，
说明 header 与行块是后来才补上的。肉眼上就是「先一个小卡，再长大」。
这里连续截屏，用「卡内亮像素的行数」当内容高度代理，看它有没有中途跳变。
"""
import subprocess, sys, time
import numpy as np
from PIL import Image
import io

ADB = ".android-sdk/platform-tools/adb.exe"
SER = "2eeb17a9"


def sh(args, binary=False):
    r = subprocess.run([ADB, "-s", SER] + args, capture_output=True)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def shot():
    data = sh(["exec-out", "screencap", "-p"], binary=True)
    return np.asarray(Image.open(io.BytesIO(data)).convert("RGB")).astype(np.int16)


def content_rows(a, x0=60, x1=400, y0=530, y1=1210):
    """把非卡片底色的行数当作「卡里已经画出东西」的高度代理。"""
    sub = a[y0:y1, x0:x1]
    fill = np.array([35, 35, 42])
    notfill = (np.abs(sub - fill).max(axis=2) > 30)
    return int(notfill.sum(axis=1).sum())


def card_bottom(a, x=230, y0=500, y1=1400):
    """沿一列找卡片底边：最后一个接近底色的像素。"""
    col = a[y0:y1, x]
    fill = np.array([35, 35, 42])
    m = np.abs(col - fill).max(axis=1) <= 26
    ys = np.where(m)[0]
    return int(y0 + ys.max()) if len(ys) else -1


def main():
    tag = sys.argv[1] if len(sys.argv) > 1 else "anim"
    # 点「显示已完成的待办」开关（外观页）会触发 updatePreview
    subprocess.run(["python", "tools/ui_tap.py", "shot", "artifacts/shot/%s_pre.png" % tag])
    start = time.time()
    samples = []
    for i in range(14):
        a = shot()
        samples.append((round(time.time() - start, 2), card_bottom(a), content_rows(a)))
        Image.fromarray(a.astype("uint8")).save("artifacts/shot/%s_f%02d.png" % (tag, i))
    for t, b, c in samples:
        print("t=%.2fs bottom=%d content=%d" % (t, b, c))
    print("bottom 跳动范围:", max(s[1] for s in samples) - min(s[1] for s in samples))
    print("content 跳动范围:", max(s[2] for s in samples) - min(s[2] for s in samples))


main()

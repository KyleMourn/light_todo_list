#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把桌面翻到有「轻待办」小组件的那一页，并拍下来。

为什么需要：启动器有 4-5 页，HOME 后停在哪页不固定；am start 起不了桌面页。
这里按「卡片是深色矩形」这一特征自动找页：卡片在屏幕左上方，统计该区域的暗像素，
超过阈值就认为找到了；没找到就继续左滑。

用法: python tools/goto_widget_page.py <tag>
"""
import sys, time
import numpy as np
from PIL import Image
sys.path.insert(0, "tools")
from ui_tap import sh, shot

TAG = sys.argv[1] if len(sys.argv) > 1 else "w"


def dark_ratio(path, box=(40, 460, 440, 1080), thresh=90):
    a = np.asarray(Image.open(path).convert("RGB")).astype(np.int16)
    x0, y0, x1, y1 = box
    win = a[y0:y1, x0:x1]
    dark = (win[:, :, 0] < thresh) & (win[:, :, 1] < thresh) & (win[:, :, 2] < thresh)
    return float(dark.mean())


sh(["shell", "input", "keyevent", "KEYCODE_HOME"])
time.sleep(2)
best, best_path = -1.0, None
for i in range(6):
    p = shot("artifacts/shot/%s_home%d.png" % (TAG, i))
    r = dark_ratio(p)
    print("home page %d dark_ratio=%.3f" % (i, r))
    if r > best:
        best, best_path = r, p
    if r > 0.35:            # 卡片占该区域三成以上就算命中
        print("HIT ->", p)
        break
    sh(["shell", "input", "swipe", "900", "1200", "150", "1200", "250"])
    time.sleep(2)
else:
    print("NOT FOUND, best=%.3f %s" % (best, best_path))
print("done")

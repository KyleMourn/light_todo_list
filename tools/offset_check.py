# -*- coding: utf-8 -*-
"""量两张卡片截图之间是否存在整体平移（亚像素/1px 位移会把像素差指标放大）。

为什么要单独量：归一化像素差把「内容一样但整体挪了 1px」也算成几万像素的差异，
必须先排除平移，才能判断两条渲染链是不是真的画得不一样。
"""
import sys
import numpy as np
from PIL import Image


def crop(path, box):
    a = np.asarray(Image.open(path).convert("RGB")).astype(np.float32)
    x0, y0, x1, y1 = box
    return a[y0:y1, x0:x1]


def main():
    real = crop(sys.argv[1], [int(v) for v in sys.argv[3].split(",")])
    prev = crop(sys.argv[2], [int(v) for v in sys.argv[4].split(",")])
    h = min(real.shape[0], prev.shape[0]); w = min(real.shape[1], prev.shape[1])
    real, prev = real[:h, :w], prev[:h, :w]
    best = None
    for dy in range(-4, 5):
        for dx in range(-4, 5):
            a = real[max(0, dy):h + min(0, dy), max(0, dx):w + min(0, dx)]
            b = prev[max(0, -dy):h + min(0, -dy), max(0, -dx):w + min(0, -dx)]
            d = float(np.abs(a - b).mean())
            if best is None or d < best[0]:
                best = (d, dx, dy)
    print("最优平移 dx=%d dy=%d -> 平均通道差 %.2f/255" % (best[1], best[2], best[0]))
    print("未平移时 平均通道差 %.2f/255" % float(np.abs(real - prev).mean()))


main()

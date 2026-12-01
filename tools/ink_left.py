# -*- coding: utf-8 -*-
"""量「墨迹左边缘」：uiautomator 的 bounds 含 padding，看不出文字缩进，只能逐列扫像素。

用法: python tools/ink_left.py <png> <y1> <y2> [<x1>] [<x2>]
  在 y1..y2 这条横带里找最左/最右有墨迹的列，打印像素 x 与 dp（设备 560dpi → 1dp=3.5px）。
"""
import sys
import numpy as np
from PIL import Image

DENSITY = 560.0  # CPH2747 实测 wm density


def main():
    png, y1, y2 = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
    im = Image.open(png).convert("RGB")
    a = np.asarray(im).astype(int)
    x1 = int(sys.argv[4]) if len(sys.argv) > 4 else 0
    x2 = int(sys.argv[5]) if len(sys.argv) > 5 else a.shape[1]
    band = a[y1:y2, x1:x2]
    # 背景 = 该横带里出现最多的颜色；偏离背景超过 18 灰度算墨迹。
    flat = band.reshape(-1, 3)
    colors, counts = np.unique(flat, axis=0, return_counts=True)
    bg = colors[counts.argmax()]
    dev = np.abs(band - bg).sum(axis=2)
    colhas = (dev > 40).any(axis=0)
    idx = np.where(colhas)[0]
    if len(idx) == 0:
        print("该横带没有墨迹")
        return
    lo, hi = x1 + int(idx[0]), x1 + int(idx[-1])
    dp = lambda px: px / (DENSITY / 160.0)
    print("背景色 rgb%s  y=%d..%d" % (tuple(bg), y1, y2))
    print("墨迹左边缘 x=%dpx (%.1fdp)   右边缘 x=%dpx (%.1fdp)   宽 %dpx" % (lo, dp(lo), hi, dp(hi), hi - lo + 1))


if __name__ == "__main__":
    main()

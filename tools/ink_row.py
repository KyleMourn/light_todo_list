# -*- coding: utf-8 -*-
"""逐行报告「墨迹」与「白卡」的水平范围，用来核对左边缘对齐。

页面底色 #F2F2F7、卡片 #FFFFFF、文字是深色。给定若干 y，打印：
  ink  = 该行最左/最右的深色像素（文字）
  card = 该行最长的纯白连续段（卡片底）
"""
import sys
import numpy as np
from PIL import Image


def longest_run(mask):
    xs = np.where(mask)[0]
    if len(xs) == 0:
        return None
    best = cur = [xs[0], xs[0]]
    for x in xs[1:]:
        if x == cur[1] + 1:
            cur[1] = x
        else:
            if cur[1] - cur[0] > best[1] - best[0]:
                best = list(cur)
            cur = [x, x]
    if cur[1] - cur[0] > best[1] - best[0]:
        best = list(cur)
    return best


def main():
    path = sys.argv[1]
    ys = [int(v) for v in sys.argv[2].split(",")]
    a = np.asarray(Image.open(path).convert("RGB"))
    print(path, a.shape)
    for y in ys:
        row = a[y]
        ink = np.where(row.max(axis=1) < 190)[0]
        white = longest_run((row >= 250).all(axis=1))
        print("  y=%4d ink=%-14s card=%s" % (
            y,
            ("%d..%d" % (ink.min(), ink.max())) if len(ink) else "-",
            ("%d..%d (%d)" % (white[0], white[1], white[1] - white[0] + 1)) if white else "-",
        ))


main()

# -*- coding: utf-8 -*-
"""量首页/详情页「分组标题左边缘」与「卡片左边缘」是否对齐。

spec §1 要求标题左边缘 = 卡内文字左边缘。uiautomator 给的是文字节点框，
卡片底是纯白(#FFFFFF)、页面底色是 #F2F2F7，用像素行扫描找卡片的真实左右边。
"""
import sys
import numpy as np
from PIL import Image


def row_white_span(a, y, thresh=250):
    row = a[y]
    m = (row >= thresh).all(axis=1)
    xs = np.where(m)[0]
    if len(xs) == 0:
        return None
    # 取最长连续段
    best = cur = (xs[0], xs[0])
    for x in xs[1:]:
        if x == cur[1] + 1:
            cur = (cur[0], x)
        else:
            if cur[1] - cur[0] > best[1] - best[0]:
                best = cur
            cur = (x, x)
    if cur[1] - cur[0] > best[1] - best[0]:
        best = cur
    return best


def main():
    for path, ys in [(sys.argv[1], [int(v) for v in sys.argv[2].split(",")])]:
        a = np.asarray(Image.open(path).convert("RGB"))
        print(path, a.shape)
        for y in ys:
            span = row_white_span(a, y)
            px = a[y, 48]
            print("  y=%d white span=%s  pixel@x=48=%s" % (y, span, tuple(px)))


main()

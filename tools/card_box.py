# -*- coding: utf-8 -*-
"""按「卡片底色」而不是「暗色」找卡片外框。

前两版都栽在判据上：整图找暗色会把深色壁纸并进来，搜索窗又正好切在卡片底边上。
这一版从卡片内部一个确定在卡内的种子点取底色，沿水平方向扩张得到左右边；
再在左右边之间取同底色像素的最小/最大 y 作为上下边（逐行扫描，跳过文字行）。
"""
import sys
import numpy as np
from PIL import Image


def load(p):
    return np.asarray(Image.open(p).convert("RGB")).astype(np.int16)


def expand_row(a, seed, tol=30, gap=12):
    sx, sy = seed
    fill = a[sy, sx]
    W = a.shape[1]
    ok = lambda x: np.abs(a[sy, x] - fill).max() <= tol
    left, x, miss = sx, sx, 0
    while x >= 0:
        if ok(x):
            left, miss = x, 0
        else:
            miss += 1
            if miss > gap:
                break
        x -= 1
    right, x, miss = sx, sx, 0
    while x < W:
        if ok(x):
            right, miss = x, 0
        else:
            miss += 1
            if miss > gap:
                break
        x += 1
    return left, right, fill


def vertical_bounds(a, l, r, fill, tol=30):
    """逐行判断：整行里同底色像素足够多就算「这一行在卡片内」。"""
    H = a.shape[0]
    x0, x1 = l + 12, r - 12
    m = (np.abs(a[:, x0:x1] - fill).max(axis=2) <= tol).sum(axis=1)
    need = (x1 - x0) // 3
    rows = np.where(m >= need)[0]
    if len(rows) == 0:
        return None
    return int(rows.min()), int(rows.max())


def main():
    real_p, prev_p = sys.argv[1], sys.argv[2]
    for name, path, seed in (("real", real_p, (70, 900)), ("prev", prev_p, (56, 900))):
        a = load(path)
        l, r, fill = expand_row(a, seed)
        vb = vertical_bounds(a, l, r, fill)
        print("%s fill=%s left=%d right=%d W=%d" % (name, tuple(int(v) for v in fill), l, r, r - l + 1))
        if vb:
            print("      top=%d bottom=%d H=%d  (底边下方 %d 行)" % (vb[0], vb[1], vb[1] - vb[0] + 1, a.shape[0] - vb[1] - 1))
        else:
            print("      no vertical bounds")


main()

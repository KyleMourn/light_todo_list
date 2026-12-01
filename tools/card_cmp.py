# -*- coding: utf-8 -*-
"""把「桌面真实卡片」和「App 内预览卡片」按同一尺度对齐比较。

为什么要写这个：预览与桌面是否一致，唯一可靠的判据是同一台设备同一时刻两张图的
像素几何。这里两张图都由调用方给出搜索窗口（整图找暗色会把壁纸/深色背景也算进来，
第一次就栽在这），先各自找出卡片外框，再归一化到同尺寸做逐像素差。

用法:
  python tools/card_cmp.py <真机截图> <预览截图> <输出图> [--real x0,y0,x1,y1] [--prev x0,y0,x1,y1]
"""
import sys
import numpy as np
from PIL import Image


def find_box(path, win, thresh=100):
    """在窗口里找「接近卡片底色」的连通外框：左上方最先出现的暗色矩形。"""
    a = np.asarray(Image.open(path).convert("RGB")).astype(np.int16)
    x0, y0, x1, y1 = win
    sub = a[y0:y1, x0:x1]
    dark = (sub.max(axis=2) < thresh)
    ys, xs = np.where(dark)
    if len(xs) == 0:
        return None
    bx0, bx1 = xs.min() + x0, xs.max() + x0
    by0, by1 = ys.min() + y0, ys.max() + y0
    return (int(bx0), int(by0), int(bx1), int(by1))


def main():
    real_p, prev_p, out_p = sys.argv[1], sys.argv[2], sys.argv[3]
    win_real, win_prev = (40, 440, 460, 1120), (40, 420, 460, 1250)
    args = sys.argv[4:]
    for i, a in enumerate(args):
        if a == "--real":
            win_real = tuple(int(v) for v in args[i + 1].split(","))
        if a == "--prev":
            win_prev = tuple(int(v) for v in args[i + 1].split(","))

    rb = find_box(real_p, win_real)
    pb = find_box(prev_p, win_prev)
    print("real box ", rb, "size", (rb[2] - rb[0], rb[3] - rb[1]) if rb else None)
    print("prev box ", pb, "size", (pb[2] - pb[0], pb[3] - pb[1]) if pb else None)
    if not rb or not pb:
        print("FAILED: 没找到卡片外框，请用 --real/--prev 传显式窗口")
        return

    def crop(p, b):
        return Image.open(p).convert("RGB").crop((b[0], b[1], b[2] + 1, b[3] + 1))

    rc, pc = crop(real_p, rb), crop(prev_p, pb)
    W, H = 360, 640                      # 归一化到同一个画布比尺寸
    r2 = rc.resize((W, H), Image.LANCZOS)
    p2 = pc.resize((W, H), Image.LANCZOS)
    ra, pa = np.asarray(r2).astype(np.int16), np.asarray(p2).astype(np.int16)
    diff = np.abs(ra - pa).mean(axis=2)
    print("归一化后平均通道差 %.1f/255，>24 的像素占比 %.1f%%" % (diff.mean(), (diff > 24).mean() * 100))
    print("宽高比 real=%.3f prev=%.3f 偏差=%.1f%%" % (
        rc.width / rc.height, pc.width / pc.height,
        abs(rc.width / rc.height - pc.width / pc.height) / (rc.width / rc.height) * 100))

    heat = np.zeros((H, W, 3), np.uint8)
    heat[:, :, 0] = np.clip(diff * 4, 0, 255)
    heat[:, :, 1] = np.clip(255 - diff * 4, 0, 255)
    canvas = Image.new("RGB", (W * 3 + 40, H + 40), (250, 250, 250))
    canvas.paste(r2, (10, 30))
    canvas.paste(p2, (W + 20, 30))
    canvas.paste(Image.fromarray(heat), (W * 2 + 30, 30))
    canvas.save(out_p)
    print("saved ->", out_p)


main()

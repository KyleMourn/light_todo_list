#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""对比「桌面真实卡片」与「App 内预览卡片」的版式是否一致。

为什么不直接整图相减：两张截图的背景完全不同（桌面壁纸 vs App 白底/黑底），
整图相减只会得到一堆无意义的差值。正确做法是先各自抠出「卡片本体」，
再缩放到同一尺寸比较内容排布。

卡片包围盒**优先由调用方显式给出**（真机坐标最可靠，来自 uiautomator dump）；
没给才退化成自动找暗色矩形，此时必须用 --search 限定搜索窗口，否则会把整个暗色背景当成卡片。

用法:
  # 显式坐标（推荐）
  python tools/preview_cmp.py real.png prev.png --real-box 38,1243,440,1963 --prev-box 60,509,414,1181
  # 自动（需给搜索窗口）
  python tools/preview_cmp.py real.png prev.png --real-search 20,1150,520,2000 --prev-search 40,460,440,1230
"""
import argparse, os
import numpy as np
from PIL import Image

DARK = 200


def parse_box(s):
    x0, y0, x1, y1 = (int(v) for v in s.replace(" ", "").split(","))
    return (x0, y0, x1, y1)


def auto_box(im, search, thresh):
    """在 search 窗口内找暗色像素的包围盒。返回窗口内坐标（绝对坐标）。"""
    a = np.asarray(im.convert("RGB")).astype(np.int16)
    x0, y0, x1, y1 = search
    win = a[y0:y1, x0:x1]
    dark = (win[:, :, 0] < thresh) & (win[:, :, 1] < thresh) & (win[:, :, 2] < thresh)
    ys, xs = np.where(dark)
    if len(xs) == 0:
        raise SystemExit("搜索窗口 %s 内没有暗色像素（阈值 %d）" % (search, thresh))
    return (x0 + int(xs.min()), y0 + int(ys.min()), x0 + int(xs.max()) + 1, y0 + int(ys.max()) + 1)


def resolve(im, box, search, thresh):
    if box:
        return box
    if search:
        return auto_box(im, search, thresh)
    raise SystemExit("必须给 --*-box 或 --*-search，自动找暗色在整图上不可靠（会框住整个背景）")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("real")
    ap.add_argument("preview")
    ap.add_argument("--real-box"); ap.add_argument("--prev-box")
    ap.add_argument("--real-search"); ap.add_argument("--prev-search")
    ap.add_argument("--thresh", type=int, default=DARK)
    ap.add_argument("--out")
    ap.add_argument("--size", default="402,720", help="归一化尺寸 W,H；默认用经典卡片真实像素")
    args = ap.parse_args()

    im_r = Image.open(args.real).convert("RGB")
    im_p = Image.open(args.preview).convert("RGB")
    br = resolve(im_r, parse_box(args.real_box) if args.real_box else None,
                 parse_box(args.real_search) if args.real_search else None, args.thresh)
    bp = resolve(im_p, parse_box(args.prev_box) if args.prev_box else None,
                 parse_box(args.prev_search) if args.prev_search else None, args.thresh)
    wr, hr = br[2] - br[0], br[3] - br[1]
    wp, hp = bp[2] - bp[0], bp[3] - bp[1]
    print("真实卡片 bbox=%s  %dx%d  ratio=%.4f" % (br, wr, hr, wr / hr))
    print("预览卡片 bbox=%s  %dx%d  ratio=%.4f" % (bp, wp, hp, wp / hp))
    print("预览/真实: 宽 %.1f%%  高 %.1f%%  宽高比偏差 %.2f%%"
          % (100.0 * wp / wr, 100.0 * hp / hr, 100.0 * abs((wp / hp) - (wr / hr)) / (wr / hr)))

    W, H = (int(v) for v in args.size.split(","))
    nr = np.asarray(im_r.crop(br).resize((W, H), Image.LANCZOS)).astype(np.int16)
    npx = np.asarray(im_p.crop(bp).resize((W, H), Image.LANCZOS)).astype(np.int16)
    diff = np.abs(nr - npx).mean(axis=2)
    print("归一化后平均通道差 = %.1f（缩放/抗锯齿底噪约 10-20）" % diff.mean())
    print("差异 >40 像素占比 = %.1f%%" % (100.0 * (diff > 40).mean()))

    if args.out:
        os.makedirs(os.path.dirname(args.out) or ".", exist_ok=True)
        heat = np.zeros((H, W, 3), dtype=np.uint8)
        heat[:, :, 0] = np.clip(diff * 3, 0, 255)
        heat[:, :, 1] = np.clip(diff * 1.2, 0, 255)
        canvas = Image.new("RGB", (W * 3 + 24, H), (255, 255, 255))
        canvas.paste(Image.fromarray(nr.astype(np.uint8)), (0, 0))
        canvas.paste(Image.fromarray(npx.astype(np.uint8)), (W + 12, 0))
        canvas.paste(Image.fromarray(heat), (W * 2 + 24, 0))
        canvas.save(args.out)
        print("对比图 -> %s（左=真实 中=预览 右=差异热力）" % args.out)


if __name__ == "__main__":
    main()

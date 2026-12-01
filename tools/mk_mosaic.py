# -*- coding: utf-8 -*-
"""把若干张 *_bar.png 竖着拼成一张对照图，方便一眼看出胶囊出现/消失。

用法: python tools/mk_mosaic.py 输出名 bar1 [bar2 ...]
"""
import sys
from PIL import Image, ImageDraw


def main():
    out_name = sys.argv[1]
    paths = sys.argv[2:]
    rows = []
    for p in paths:
        try:
            im = Image.open(p)
        except Exception as e:
            print("跳过", p, e); continue
        rows.append((p, im))
    if not rows:
        print("没有可用的图"); return
    W = max(im.width for _, im in rows)
    H = sum(im.height + 14 for _, im in rows)
    out = Image.new("RGB", (W, H), (15, 15, 15))
    d = ImageDraw.Draw(out)
    y = 0
    for p, im in rows:
        out.paste(im, (0, y))
        d.text((6, y + im.height - 4), p.split("/")[-1], fill=(255, 80, 80))
        y += im.height + 14
    out.save(out_name)
    print("saved", out_name, out.size)


if __name__ == "__main__":
    main()

# -*- coding: utf-8 -*-
"""把一份 uiautomator dump 里的 text/bounds 全部打印出来（按屏幕 y 排序）。

为什么不用 grep：dump 是一行 XML，grep 出来没法读；中文输出还要 PYTHONIOENCODING=utf-8，
否则 python 在 Windows 上按 GBK 打印会抛 UnicodeEncodeError。
"""
import re, sys, io

xml = io.open(sys.argv[1], encoding="utf-8", errors="replace").read()
rows = []
for m in re.finditer(r"<node[^>]*>", xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not t or not b or not t.group(1):
        continue
    x0, y0, x1, y1 = (int(v) for v in b.groups())
    rows.append((y0, x0, t.group(1), x0, y0, x1, y1, x1 - x0, y1 - y0))
for r in sorted(rows):
    print("%-26s (%d,%d,%d,%d) %dx%d" % (r[2][:26], r[3], r[4], r[5], r[6], r[7], r[8]))

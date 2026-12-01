# -*- coding: utf-8 -*-
"""把当前屏幕的 UI 层级 dump 成「可点控件清单」+ 截图 + 顶部裁图，用于苹果化/命中区核对。

用法: python tools/ui_dump.py <标签>            # 只 dump 当前屏幕
      python tools/ui_dump.py <标签> <x> <y>    # 先点 (x,y) 再 dump

输出：
  artifacts/shot/ui_<标签>.txt   —— 每个可点控件的 class/text/content-desc/bounds/尺寸
  artifacts/shot/ui_<标签>.png   —— 整屏截图
  artifacts/shot/ui_<标签>_top.png —— 顶部 20% 放大裁图（看标题层级）
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

# Windows 控制台默认 GBK，遇到「›」这类字符会抛 UnicodeEncodeError，先强制 UTF-8。
sys.stdout.reconfigure(encoding="utf-8", errors="replace")

ADB = ".android-sdk/platform-tools/adb.exe"
SER = "3B166100MZC00000"
SHOT = "artifacts/shot"


def adb(*args, binary=False, timeout=180):
    r = subprocess.run([ADB, "-s", SER] + list(args), capture_output=True, timeout=timeout)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def parse_bounds(b):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b or "")
    if not m:
        return None
    x1, y1, x2, y2 = (int(v) for v in m.groups())
    return x1, y1, x2, y2


def walk(node, depth, out, clickable_parent=False):
    a = node.attrib
    cls = a.get("class", "")
    txt = (a.get("text") or "").strip()
    desc = (a.get("content-desc") or "").strip()
    clk = a.get("clickable") == "true"
    lclk = a.get("long-clickable") == "true"
    r = parse_bounds(a.get("bounds"))
    if r:
        w, h = r[2] - r[0], r[3] - r[1]
        flag = []
        if clk:
            flag.append("可点")
        if lclk:
            flag.append("可长按")
        if clk or lclk or txt or desc:
            out.append("%s%s %s%s%s [%d,%d %dx%d] %s" % (
                "  " * depth, cls.split(".")[-1],
                ("「%s」" % txt) if txt else "",
                ("desc=%s" % desc) if desc else "",
                (" [%s]" % "/".join(flag)) if flag else "",
                r[0], r[1], w, h, a.get("resource-id", "")))
    for c in list(node):
        walk(c, depth + 1, out, clickable_parent or clk)


def main():
    tag = sys.argv[1] if len(sys.argv) > 1 else "x"
    if len(sys.argv) >= 4:
        x, y = sys.argv[2], sys.argv[3]
        adb("shell", "input tap %s %s" % (x, y))
        print("[*] tap %s,%s" % (x, y))
        time.sleep(2.5)
    png = "%s/ui_%s.png" % (SHOT, tag)
    open(png, "wb").write(adb("exec-out", "screencap", "-p", binary=True))
    adb("shell", "uiautomator dump /sdcard/ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/ui.xml")
    out = []
    try:
        walk(ET.fromstring(xml), 0, out)
    except Exception as e:
        out.append("解析失败: %s" % e)
    txt = "\n".join(out)
    open("%s/ui_%s.txt" % (SHOT, tag), "w", encoding="utf-8").write(txt)
    print(txt[:4000])
    from PIL import Image
    im = Image.open(png)
    im.crop((0, 0, im.width, int(im.height * 0.35))).save("%s/ui_%s_top.png" % (SHOT, tag))
    print("[*] 截图 %s" % png)


if __name__ == "__main__":
    main()

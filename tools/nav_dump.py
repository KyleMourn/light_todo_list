# -*- coding: utf-8 -*-
"""按一串坐标依次点击，最后 dump 一次 UI —— 用来把「首页→详情→编辑」整条路径抓下来对像素。

用法: python tools/nav_dump.py <标签> [x1,y1;x2,y2;...]
  例如: python tools/nav_dump.py detail 600,780
        python tools/nav_dump.py edit  600,780;112,760
  每步点击后等 1.8s，最后再等 1.2s 让转场结束。

输出 artifacts/shot/ui_<标签>.txt / .png / _top.png。
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from PIL import Image

ADB = ".android-sdk/platform-tools/adb.exe"
SER = "3B166100MZC00000"
SHOT = "artifacts/shot"
sys.stdout.reconfigure(encoding="utf-8", errors="replace")


def adb(*args, binary=False, timeout=180):
    r = subprocess.run([ADB, "-s", SER] + list(args), capture_output=True, timeout=timeout)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def parse_bounds(b):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b or "")
    return tuple(int(v) for v in m.groups()) if m else None


def walk(node, depth, out):
    a = node.attrib
    r = parse_bounds(a.get("bounds"))
    txt = (a.get("text") or "").strip()
    desc = (a.get("content-desc") or "").strip()
    clk = a.get("clickable") == "true"
    lclk = a.get("long-clickable") == "true"
    if r and (clk or lclk or txt or desc):
        w, h = r[2] - r[0], r[3] - r[1]
        flag = "/".join([f for f, on in (("可点", clk), ("可长按", lclk)) if on])
        out.append("%s%s %s%s%s [%d,%d %dx%d] %s" % (
            "  " * depth, a.get("class", "").split(".")[-1],
            ("「%s」" % txt) if txt else "",
            ("desc=%s" % desc) if desc else "",
            (" [%s]" % flag) if flag else "",
            r[0], r[1], w, h, a.get("resource-id", "")))
    for c in list(node):
        walk(c, depth + 1, out)


def main():
    tag = sys.argv[1] if len(sys.argv) > 1 else "x"
    taps = sys.argv[2] if len(sys.argv) > 2 else ""
    for step in [s for s in taps.split(";") if s.strip()]:
        x, y = step.split(",")
        adb("shell", "input tap %s %s" % (x.strip(), y.strip()))
        print("[*] tap %s,%s" % (x.strip(), y.strip()))
        time.sleep(1.8)
    time.sleep(1.2)
    png = "%s/ui_%s.png" % (SHOT, tag)
    open(png, "wb").write(adb("exec-out", "screencap", "-p", binary=True))
    adb("shell", "uiautomator dump /sdcard/ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/ui.xml")
    out = []
    try:
        walk(ET.fromstring(xml), 0, out)
    except Exception as e:
        out.append("解析失败: %s" % e)
    open("%s/ui_%s.txt" % (SHOT, tag), "w", encoding="utf-8").write("\n".join(out))
    print("\n".join(out)[:3500])
    im = Image.open(png)
    im.crop((0, 0, im.width, int(im.height * 0.35))).save("%s/ui_%s_top.png" % (SHOT, tag))
    print("[*] 截图 %s" % png)


if __name__ == "__main__":
    main()

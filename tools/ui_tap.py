#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""uiautomator 驱动的点按小工具：dump 一次，按 text 找控件，点它的中心。

为什么单独写：adbd shell 的参数在 Windows 上会被 MSYS 反复改写（路径 /sdcard/... 会被转成 C:/...），
中文参数更容易在命令行里被按 GBK 读坏。把 text 放在 python 源码里传，绕开这一整类问题。
"""
import re, subprocess

ADB = ".android-sdk/platform-tools/adb.exe"
SER = "2eeb17a9"


def sh(args, **kw):
    return subprocess.run([ADB, "-s", SER] + args, capture_output=True, **kw)


def dump(name="uidump"):
    sh(["shell", "uiautomator", "dump", "/sdcard/%s.xml" % name])
    return sh(["exec-out", "cat", "/sdcard/%s.xml" % name]).stdout.decode("utf-8", "replace")


def find(xml, text, exact=False):
    """返回第一个 text 匹配节点的中心坐标；找不到返回 None。"""
    for m in re.finditer(r"<node[^>]*>", xml):
        tag = m.group(0)
        t = re.search(r'text="([^"]*)"', tag)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if t and b:
            if (t.group(1) == text) if exact else (text in t.group(1)):
                x0, y0, x1, y1 = (int(v) for v in b.groups())
                return ((x0 + x1) // 2, (y0 + y1) // 2)
    return None


def tap(xy):
    sh(["shell", "input", "tap", str(xy[0]), str(xy[1])])


def texts(xml):
    return sorted(set(re.findall(r'text="([^"]+)"', xml)))


def shot(path):
    with open(path, "wb") as f:
        subprocess.run([ADB, "-s", SER, "exec-out", "screencap", "-p"], stdout=f)
    return path

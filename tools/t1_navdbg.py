#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""定位「MainActivity → 卡片#29 → 右栏 → 测试wcx」每一步的节点，用于排查导航失败。"""
import re, subprocess, sys, time

SER = "3B166100MZC00000"
ADB = "./.android-sdk/platform-tools/adb.exe"


def adb(*a, t=90):
    return subprocess.run([ADB, "-s", SER] + list(a), capture_output=True, timeout=t)


def text(*a, t=90):
    return adb(*a, t=t).stdout.decode("utf-8", "replace")


def sh(c, t=90):
    return subprocess.run([ADB, "-s", SER, "shell", c], capture_output=True, timeout=t)


def focus():
    o = text("shell", "dumpsys window | grep -a mCurrentFocus | tail -1").strip()
    return o.split()[-1].rstrip("}") if o else "?"


def dump():
    for _ in range(4):
        sh("rm -f /sdcard/d.xml; uiautomator dump /sdcard/d.xml >/dev/null 2>&1")
        x = text("exec-out", "cat", "/sdcard/d.xml")
        if x.lstrip().startswith("<") and len(x) > 2500:
            return x
        time.sleep(1.0)
    return ""


def nodes(x):
    out = []
    for t in re.findall(r"<node[^>]*>", x):
        i = re.search(r'resource-id="([^"]*)"', t)
        tx = re.search(r'text="([^"]*)"', t)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
        if b:
            out.append((i.group(1).split("/")[-1] if i else "",
                        tx.group(1) if tx else "", tuple(map(int, b.groups()))))
    return out


def show(tag, x):
    print("---- %s  focus=%s" % (tag, focus()), flush=True)
    for i, tx, b in nodes(x):
        if tx or (i and not i.startswith("nav")):
            print("   id=%-22s text=%-28s bounds=%s" % (i, tx[:28], b), flush=True)


def tap(b, w=1.8):
    sh("input tap %d %d" % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    time.sleep(w)


def main():
    for t in range(4):
        sh("input keyevent 3"); time.sleep(1.5)
        sh("am start -n com.lighttodo.app/.MainActivity"); time.sleep(2.5)
        if focus().endswith("MainActivity"):
            break
    x = dump()
    show("MainActivity", x)
    card = None
    for i, tx, b in nodes(x):
        if tx == "卡片 #29":
            card = b
    if not card:
        print("!! 找不到 卡片 #29", flush=True)
        return 1
    tap(card)
    x = dump()
    show("after tap card", x)
    for cid in ("col_right", "col_left", "col_right"):
        tb = None
        for i, tx, b in nodes(x):
            if i == cid:
                tb = b
        if not tb:
            print("!! 没有 %s" % cid, flush=True)
            return 1
        tap(tb)
        x = dump()
        show("after tap " + cid, x)
        hit = [tx for i, tx, b in nodes(x) if tx == "测试wcx"]
        if hit:
            print(">>> %s 下有 测试wcx" % cid, flush=True)
            return 0
    print("!! 两栏都没看到 测试wcx", flush=True)
    return 1


if __name__ == "__main__":
    sys.exit(main())

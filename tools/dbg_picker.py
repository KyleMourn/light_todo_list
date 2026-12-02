#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""一步步走：MainActivity -> 卡片#29 -> col_right -> 测试wcx -> reminder_row -> rem_time -> 滚轮拖动 -> 完成，每步打印焦点与关键节点。"""
import re, subprocess, time

SER = "3B166100MZC00000"; ADB = "./.android-sdk/platform-tools/adb.exe"
ROW = 112; HX = 376; MY = 878; BANDY = 1519; DONE = (1066, 1064)


def sh(c, t=90):
    return subprocess.run([ADB, "-s", SER, "shell", c], capture_output=True, timeout=t)


def focus():
    return subprocess.run([ADB, "-s", SER, "shell", "dumpsys window | grep -a mCurrentFocus | tail -1"],
                          capture_output=True).stdout.decode("utf-8", "replace").strip().split(" ")[-1]


def dump():
    for _ in range(5):
        sh("uiautomator dump /sdcard/d.xml")
        x = subprocess.run([ADB, "-s", SER, "exec-out", "cat", "/sdcard/d.xml"],
                           capture_output=True).stdout.decode("utf-8", "replace")
        if x.lstrip().startswith("<") and len(x) > 3000:
            return x
        time.sleep(1.2)
    return x


def nodes(x):
    out = []
    for t in re.findall(r"<node[^>]*>", x):
        i = re.search(r'resource-id="([^"]*)"', t)
        tx = re.search(r'text="([^"]*)"', t)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
        if b:
            out.append((i.group(1).split("/")[-1] if i else "", tx.group(1) if tx else "",
                        tuple(map(int, b.groups()))))
    return out


def ctr(b):
    return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)


def byid(x, k):
    for i, t, b in nodes(x):
        if i == k:
            return b
    return None


def bytext(x, s):
    for i, t, b in nodes(x):
        if t == s:
            return b
    return None


def tapb(b):
    sh("input tap %d %d" % ctr(b)); time.sleep(1.8)


def show(tag, x=None):
    x = x or dump()
    ks = [(i, t) for i, t, b in nodes(x) if i in ("rem_time", "rem_preview", "rem_switch", "picker_done", "picker_row", "picker_band", "col_left", "col_right", "reminder_row", "reminder_text")]
    print("[%s] len=%d focus=%s" % (tag, len(x), focus()))
    for i, t in ks:
        print("     %-14s text=%r bounds=%s" % (i, t, byid(x, i)))
    return x


show("start")
# 回主界面
for _ in range(4):
    f = focus()
    if f.endswith("MainActivity"):
        break
    sh("input keyevent 4"); time.sleep(1.5)
x = show("main")
b = bytext(x, "卡片 #29")
if b:
    tapb(b)
x = show("card")
for tab in ("col_right", "col_left"):
    tb = byid(x, tab)
    if tb:
        tapb(tb)
    x = dump()
    r = bytext(x, "测试wcx")
    if r:
        print("  found row in", tab)
        tapb(r)
        break
x = show("edit")
rb = byid(x, "reminder_row")
if rb:
    tapb(rb)
x = show("reminder page")
rt = byid(x, "rem_time")
if rt:
    tapb(rt)
    show("picker open")
    sh("input swipe %d %d %d %d 900" % (HX, BANDY, HX, BANDY - ROW)); time.sleep(1.6)
    show("after drag")
    sh("input tap %d %d" % DONE); time.sleep(2.2)
    show("after done")

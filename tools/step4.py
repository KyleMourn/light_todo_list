#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 MainActivity 一路走到指定待办的提醒页并打开提醒开关，最后打印 rem_time。
用法：python tools/step4.py <待办标题>
"""
import os, re, subprocess, sys, time

SER = os.environ.get("LT_SERIAL", "3B166100MZC00000")
ADB = "./.android-sdk/platform-tools/adb.exe"


def sh(c, t=90):
    return subprocess.run([ADB, "-s", SER, "shell", c], capture_output=True, timeout=t)


def focus():
    o = subprocess.run([ADB, "-s", SER, "shell", "dumpsys window | grep -a mCurrentFocus | tail -1"],
                       capture_output=True).stdout.decode("utf-8", "replace").strip()
    return o.split()[-1] if o else "?"


def dump():
    last = ""
    for _ in range(5):
        sh("uiautomator dump /sdcard/d.xml")
        last = subprocess.run([ADB, "-s", SER, "exec-out", "cat", "/sdcard/d.xml"],
                              capture_output=True).stdout.decode("utf-8", "replace")
        if last.lstrip().startswith("<") and len(last) > 2500:
            return last
        time.sleep(1.2)
    return last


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


def g(x, k, text=False):
    for i, tx, b in nodes(x):
        if i == k:
            return tx if text else b
    return None


def bytext(x, s):
    for i, tx, b in nodes(x):
        if tx == s:
            return b
    return None


def tap(b, w=1.9):
    sh("input tap %d %d" % ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    time.sleep(w)


def shot(n):
    os.makedirs("tools/screen", exist_ok=True)
    subprocess.run([ADB, "-s", SER, "exec-out", "screencap", "-p"],
                   stdout=open("tools/screen/" + n, "wb"))


def main():
    title = sys.argv[1]
    for _ in range(9):
        if focus().endswith("MainActivity"):
            break
        sh("input keyevent 4"); time.sleep(1.5)
    if not focus().endswith("MainActivity"):
        sh("am start -n com.lighttodo.app/.MainActivity"); time.sleep(2.5)
    x = dump()
    card = bytext(x, "卡片 #29")
    if not card:
        print("fail: no card row; focus=", focus()); shot("s4_nocard.png"); return 1
    tap(card)
    x = dump()
    print("after card tap focus=%s keys=%s" % (focus(), [i for i, _, _ in nodes(x) if i][:12]))
    tb = g(x, "col_right")
    if tb:
        tap(tb); x = dump()
    print("after col_right keys=%s" % [i for i, _, _ in nodes(x) if i][:12])
    for i, tx, b in nodes(x):
        if tx:
            print("   row %r %s" % (tx[:30], b))
    row = bytext(x, title)
    if not row:
        shot("s4_norow.png"); print("fail: row not found"); return 1
    tap(row)
    x = dump()
    print("after row tap focus=%s" % focus())
    rb = g(x, "reminder_row")
    if not rb:
        shot("s4_noedit.png"); print("fail: no reminder_row; keys=%s" % [i for i, _, _ in nodes(x) if i][:12]); return 1
    tap(rb)
    x = dump()
    print("after reminder_row focus=%s" % focus())
    if not g(x, "rem_time"):
        sw = g(x, "rem_switch")
        print("  switch =", sw, "-> turn on")
        if sw:
            tap(sw, 2.0); x = dump()
    print("RESULT rem_time=%s preview=%s repeat_weekly_check=%s keys=%s" % (
        g(x, "rem_time", True), g(x, "rem_preview", True), g(x, "rem_repeat_weekly_check", True),
        [i for i, _, _ in nodes(x) if i][:20]))
    shot("s4_final.png")
    return 0


if __name__ == "__main__":
    sys.exit(main())
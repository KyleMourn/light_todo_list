# -*- coding: utf-8 -*-
"""走查编辑页与提醒设置页（task-16 改过这两页的留白/字号），每页截图 + dump 文字节点。

首页小节标题与卡内文字是否同左、提醒页分组标题是否 12sp+字距，只能看真机。
"""
import subprocess, sys, time

ADB = ".android-sdk/platform-tools/adb.exe"
SER = "2eeb17a9"
PKG = "com.lighttodo.app"
TAG = sys.argv[1] if len(sys.argv) > 1 else "p"


def sh(args):
    return subprocess.run([ADB, "-s", SER] + args, capture_output=True).stdout.decode("utf-8", "replace")


def dump(tag):
    sh(["shell", "uiautomator", "dump", "/sdcard/w.xml"])
    xml = sh(["exec-out", "cat", "/sdcard/w.xml"])
    open("artifacts/ui_%s.xml" % tag, "w", encoding="utf-8").write(xml)
    subprocess.run(["python", "tools/dump_nodes.py", "artifacts/ui_%s.xml" % tag])
    return xml


def shot(tag):
    data = subprocess.run([ADB, "-s", SER, "exec-out", "screencap", "-p"], capture_output=True).stdout
    open("artifacts/shot/%s.png" % tag, "wb").write(data)
    print("shot -> artifacts/shot/%s.png" % tag)


def tap(xml, text, exact=False):
    import re
    best = None
    for m in re.finditer(r'<node[^>]*>', xml):
        node = m.group(0)
        tm = re.search(r'text="([^"]*)"', node)
        bm = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        if not tm or not bm:
            continue
        v = tm.group(1)
        if (v == text) if exact else (text in v):
            x0, y0, x1, y1 = map(int, bm.groups())
            best = ((x0 + x1) // 2, (y0 + y1) // 2, v)
            break
    if not best:
        print("MISS", text)
        return False
    print("tap %r -> %s" % (best[2], best[:2]))
    sh(["shell", "input", "tap", str(best[0]), str(best[1])])
    time.sleep(1.5)
    return True


sh(["shell", "am", "force-stop", PKG])
sh(["shell", "am", "start", "-n", PKG + "/.MainActivity"])
time.sleep(4)
x = dump(TAG + "_home"); shot(TAG + "_home")
tap(x, "卡片 #")
x = dump(TAG + "_detail"); shot(TAG + "_detail")
tap(x, "给妈妈打电话")
x = dump(TAG + "_edit"); shot(TAG + "_edit")
tap(x, "提醒")
x = dump(TAG + "_reminder"); shot(TAG + "_reminder")
sh(["shell", "input", "keyevent", "KEYCODE_BACK"])

#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""轻待办真机复验助手：uiautomator dump + 按控件查找/点按/拖动。

为什么不用固定坐标：设备是无线调试、页面会变、时间滚轮是自绘 View（点按不改变选中值），
只有「dump 后按 resource-id 找控件中心」才稳。拖动行数按 WheelView 的行高 36dp * density 换算。

用法：
  python tools/lt.py focus
  python tools/lt.py dump
  python tools/lt.py find id=rem_time
  python tools/lt.py tap id=rem_time
  python tools/lt.py tap text=完成
  python tools/lt.py tapxy 640 1400
  python tools/lt.py keys 4
  python tools/lt.py rows id=picker_row -2      # 在控件内竖直拖动 2 行（负=往上拖）
  python tools/lt.py shot tools/x.png
"""
import re, subprocess, sys, time

ADB = "./.android-sdk/platform-tools/adb.exe"
SER = "192.168.137.58:43791"
ROW_PX = 126  # 36dp * density 3.5 (560dpi)


def sh(args, timeout=60, binary=None):
    return subprocess.run([ADB, "-s", SER] + args, capture_output=True, timeout=timeout)


def shell(cmd, timeout=60):
    sh(["shell", cmd], timeout=timeout)


def dump(name="uidump"):
    sh(["shell", "uiautomator", "dump", "/sdcard/%s.xml" % name])
    out = sh(["exec-out", "cat", "/sdcard/%s.xml" % name]).stdout.decode("utf-8", "replace")
    if not out.strip().startswith("<"):
        raise SystemExit("dump failed: %r" % out[:300])
    return out


def nodes(xml):
    res = []
    for tag in re.findall(r"<node[^>]*>", xml):
        def g(k):
            m = re.search(k + r'="([^"]*)"', tag)
            return m.group(1) if m else ""
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if not b:
            continue
        x1, y1, x2, y2 = map(int, b.groups())
        res.append({
            "id": g("resource-id"), "text": g("text"), "desc": g("content-desc"),
            "cls": g("class"), "ck": g("clickable") == "true",
            "bounds": (x1, y1, x2, y2), "cx": (x1 + x2) // 2, "cy": (y1 + y2) // 2,
        })
    return res


KEYMAP = {"id": "id", "text": "text", "desc": "desc", "cls": "cls"}


def find(xml, *conds):
    """conds: ['id=rem_time', 'text=完成']，全部为子串匹配，返回第一个命中节点。"""
    for n in nodes(xml):
        ok = True
        for c in conds:
            k, v = c.split("=", 1)
            if v not in n[KEYMAP[k]]:
                ok = False
                break
        if ok:
            return n
    return None


def findall(xml, *conds):
    out = []
    for n in nodes(xml):
        ok = True
        for c in conds:
            k, v = c.split("=", 1)
            if v not in n[KEYMAP[k]]:
                ok = False
                break
        if ok:
            out.append(n)
    return out


def fmt(n):
    return "%-42s text=%-34s desc=%-24s %s" % (n["id"], n["text"][:34], n["desc"][:24], n["bounds"])


def focus():
    return sh(["shell", "dumpsys window | grep -a mCurrentFocus | tail -1"]).stdout.decode("utf-8", "replace").strip()


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return
    cmd = sys.argv[1]
    args = sys.argv[2:]
    if cmd == "focus":
        print(focus())
    elif cmd == "dump":
        xml = dump()
        for n in nodes(xml):
            if n["text"] or n["id"] or n["desc"]:
                print(fmt(n))
    elif cmd == "raw":
        print(dump()[:4000])
    elif cmd == "find":
        xml = dump()
        for n in findall(xml, *args):
            print(fmt(n))
    elif cmd == "tap":
        xml = dump()
        n = find(xml, *args)
        if not n:
            raise SystemExit("not found: %s" % args)
        print("tap %s at %d,%d" % (n["id"] or n["text"] or n["desc"], n["cx"], n["cy"]))
        shell("input tap %d %d" % (n["cx"], n["cy"]))
    elif cmd == "tapxy":
        shell("input tap %s %s" % (args[0], args[1]))
        print("tap", args[0], args[1])
    elif cmd == "keys":
        shell("input keyevent %s" % args[0])
        print("keyevent", args[0])
    elif cmd == "rows":
        xml = dump()
        n = find(xml, args[0])
        if not n:
            raise SystemExit("not found: %s" % args[0])
        rows = int(args[1])
        x1, y1, x2, y2 = n["bounds"]
        x = (x1 + x2) // 2
        y = (y1 + y2) // 2
        shell("input swipe %d %d %d %d 1400" % (x, y, x, y - rows * ROW_PX))
        print("swipe in %s: %d,%d -> %d,%d" % (args[0], x, y, x, y - rows * ROW_PX))
    elif cmd == "drag":
        # drag <cond> <dy>  在控件内竖直拖动 dy 像素（负=往上）
        xml = dump()
        n = find(xml, args[0])
        if not n:
            raise SystemExit("not found: %s" % args[0])
        dy = int(args[1])
        x1, y1, x2, y2 = n["bounds"]
        x = (x1 + x2) // 2
        y = (y1 + y2) // 2
        shell("input swipe %d %d %d %d 1400" % (x, y, x, y + dy))
        print("drag in %s dy=%d" % (args[0], dy))
    elif cmd == "shot":
        with open(args[0], "wb") as f:
            subprocess.run([ADB, "-s", SER, "exec-out", "screencap", "-p"], stdout=f)
        print("saved", args[0])
    else:
        print(__doc__)


if __name__ == "__main__":
    main()

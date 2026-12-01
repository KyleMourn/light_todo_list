#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""真机走查：首页 → 卡片详情 → 外观页 → 回桌面拍小组件，每步落一张截图并打印页面文字。

为什么走 UI 而不是 am start：WidgetSettingsActivity 没有 exported，adb shell 起不来，
只能从首页点进去 —— 这也顺手验证了真实点击链路是通的。
"""
import sys, time
sys.path.insert(0, "tools")
from ui_tap import dump, find, tap, texts, shot, sh

PKG = "com.lighttodo.app"
tag = sys.argv[1] if len(sys.argv) > 1 else "v6"

sh(["shell", "am", "force-stop", PKG])
sh(["shell", "am", "start", "-n", PKG + "/.MainActivity"])
time.sleep(3)
xml = dump("main_%s" % tag)
print("[首页] " + " | ".join(texts(xml))[:400])

pos = find(xml, "卡片 #")
print("卡片 ->", pos)
if pos:
    tap(pos); time.sleep(2.5)
    xml = dump("detail_%s" % tag)
    print("[详情] " + " | ".join(texts(xml))[:400])
    pos2 = find(xml, "外观")
    print("外观 ->", pos2)
    if pos2:
        tap(pos2); time.sleep(2.5)
        xml = dump("appear_%s" % tag)
        print("[外观] " + " | ".join(texts(xml))[:600])
        shot("artifacts/shot/%s_appearance.png" % tag)

sh(["shell", "input", "keyevent", "KEYCODE_BACK"])
time.sleep(1)
sh(["shell", "input", "keyevent", "KEYCODE_BACK"])
time.sleep(1)
sh(["shell", "input", "keyevent", "KEYCODE_HOME"])
time.sleep(3)
# 桌面可能停在别的页，向右滑回有小组件的那一页
sh(["shell", "input", "swipe", "120", "1200", "900", "1200", "200"])
time.sleep(2)
print("shot ->", shot("artifacts/shot/%s_launcher.png" % tag))
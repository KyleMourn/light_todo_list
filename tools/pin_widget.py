# -*- coding: utf-8 -*-
"""装好新包后自动把「经典」小组件钉回桌面。

为什么不用 adb shell am start 直接进设置页：WidgetSettingsActivity 没有 exported。
这里复刻用户的真实路径：首页 →「添加卡片」→ 系统钉卡片弹窗 →「添加」。
钉完打印页面文字，appWidgetId 由调用方从 logcat 的 LightTodoFit 行里读。
"""
import sys, time
sys.path.insert(0, "tools")
from ui_tap import dump, find, tap, texts, shot, sh

PKG = "com.lighttodo.app"
sh(["shell", "am", "start", "-n", PKG + "/.MainActivity"])
time.sleep(4)
xml = dump("pin_main")
print("[首页]", " | ".join(texts(xml))[:300])

p = find(xml, "添加卡片")
print("添加卡片 ->", p)
if p:
    tap(p)
    time.sleep(4)
    xml = dump("pin_dialog")
    print("[钉卡片]", " | ".join(texts(xml))[:300])
    # 精确匹配「添加」：弹窗里还有「添加至桌面」和提示语里的「添加到桌面」
    p2 = find(xml, "添加", exact=True)
    print("添加 ->", p2)
    if p2:
        tap(p2)
        time.sleep(5)
        shot("artifacts/shot/pin_confirm.png")

sh(["shell", "input", "keyevent", "KEYCODE_BACK"])
time.sleep(1)
sh(["shell", "input", "keyevent", "KEYCODE_HOME"])
time.sleep(4)
print("shot ->", shot("artifacts/shot/pin_launcher.png"))
print("done")

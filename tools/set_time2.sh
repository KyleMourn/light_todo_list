#!/usr/bin/env bash
set -u
ADB=./.android-sdk/platform-tools/adb.exe
dump() { $ADB shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; $ADB exec-out cat /sdcard/d.xml > "$1"; }
dump tools/ui_p0.xml
BOUNDS=$(PYTHONIOENCODING=utf-8 python tools/tap_desc.py tools/ui_p0.xml "切换到文字输入模式来输入时间。")
echo "toggle at: $BOUNDS"
[ -z "$BOUNDS" ] && exit 1
$ADB shell input tap $BOUNDS; sleep 2
dump tools/ui_p1.xml
PYTHONIOENCODING=utf-8 python tools/parse_ui.py tools/ui_p1.xml > tools/ui_p1.txt 2>&1
sed -n "1,30p" tools/ui_p1.txt

#!/usr/bin/env bash
# 用 dump 出的 content-desc 中心点点击 TimePicker 环形选择器，再点“确定”
set -u
ADB=./.android-sdk/platform-tools/adb.exe
dump() { $ADB shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; $ADB exec-out cat /sdcard/d.xml > "$1"; }
tap_desc() {
  dump tools/ui_tmp.xml
  local xy
  xy=$(PYTHONIOENCODING=utf-8 python tools/tap_desc.py tools/ui_tmp.xml "$1")
  if [ -z "$xy" ]; then echo "NOTFOUND $1"; return 1; fi
  echo "tap '$1' -> $xy"
  $ADB shell input tap $xy
  sleep 1
}
tap_desc "$1" || exit 1
tap_desc "$2" || exit 1
$ADB shell input tap 986 2051   # 确定
sleep 2
dump tools/ui_after_time.xml
PYTHONIOENCODING=utf-8 python tools/parse_ui.py tools/ui_after_time.xml > tools/ui_after_time.txt 2>&1
grep -a -E "rem_time|rem_preview|hours|minutes" tools/ui_after_time.txt

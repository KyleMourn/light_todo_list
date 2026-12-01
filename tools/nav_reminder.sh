#!/usr/bin/env bash
# 导航到某个待办的提醒设置页：首页 -> 详情页 -> 铃铛
set -u
ADB=./.android-sdk/platform-tools/adb.exe
dump() { $ADB shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; $ADB exec-out cat /sdcard/d.xml > "$1"; }
tap_by() {
  dump tools/ui_tmp.xml
  local xy
  xy=$(PYTHONIOENCODING=utf-8 python tools/tap_id.py tools/ui_tmp.xml "$1" "$2")
  [ -z "$xy" ] && { echo "NOTFOUND $1=$2"; return 1; }
  echo "tap $1=$2 -> $xy"
  $ADB shell input tap $xy; sleep 2
}
$ADB shell am start -n com.lighttodo.app/.MainActivity >/dev/null 2>&1; sleep 3
dump tools/ui_home0.xml
echo "--- home"
PYTHONIOENCODING=utf-8 python tools/parse_ui.py tools/ui_home0.xml > tools/ui_home0.txt 2>&1
grep -a -E "微积分|card_row|list_|todo" tools/ui_home0.txt | head -20

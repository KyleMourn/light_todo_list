#!/usr/bin/env bash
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
tap_by text "微积分" || exit 1
tap_by content-desc "设置提醒" || exit 1
exec bash tools/set_time5.sh ${1:-2}

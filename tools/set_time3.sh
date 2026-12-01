#!/usr/bin/env bash
# 用文字输入模式设置 TimePicker 的小时/分钟，再点确定
set -u
ADB=./.android-sdk/platform-tools/adb.exe
dump() { $ADB shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; $ADB exec-out cat /sdcard/d.xml > "$1"; }
tap_id() {
  dump tools/ui_tmp.xml
  local xy
  xy=$(PYTHONIOENCODING=utf-8 python tools/tap_id.py tools/ui_tmp.xml resource-id "$1")
  [ -z "$xy" ] && { echo "NOTFOUND $1"; return 1; }
  echo "tap $1 -> $xy"
  $ADB shell input tap $xy
}
set_field() { # $1=id $2=value
  tap_id "$1" || exit 1
  sleep 1
  $ADB shell input keyevent KEYCODE_MOVE_END
  $ADB shell input keyevent KEYCODE_DEL; $ADB shell input keyevent KEYCODE_DEL
  $ADB shell input text "$2"
  sleep 1
}
set_field android:id/input_hour "$1"
set_field android:id/input_minute "$2"
$ADB shell input keyevent KEYCODE_BACK   # 收起键盘
sleep 1
tap_id android:id/button1 || exit 1
sleep 2
dump tools/ui_after_time.xml
PYTHONIOENCODING=utf-8 python tools/parse_ui.py tools/ui_after_time.xml > tools/ui_after_time.txt 2>&1
grep -a -E "rem_time|rem_preview" tools/ui_after_time.txt

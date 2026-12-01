#!/usr/bin/env bash
# 完整流程：打开提醒设置页的时间对话框 -> 文字输入模式 -> 设为 now+$1 分钟 -> 确定
set -u
ADB=./.android-sdk/platform-tools/adb.exe
dump() { $ADB shell uiautomator dump /sdcard/d.xml >/dev/null 2>&1; $ADB exec-out cat /sdcard/d.xml > "$1"; }
tap_by() { # $1=attr $2=value
  dump tools/ui_tmp.xml
  local xy
  xy=$(PYTHONIOENCODING=utf-8 python tools/tap_id.py tools/ui_tmp.xml "$1" "$2")
  [ -z "$xy" ] && { echo "NOTFOUND $1=$2"; return 1; }
  $ADB shell input tap $xy; sleep 1
}
set_field() {
  tap_by resource-id "$1" || return 1
  sleep 1
  $ADB shell input keyevent KEYCODE_MOVE_END
  $ADB shell input keyevent KEYCODE_DEL; $ADB shell input keyevent KEYCODE_DEL
  $ADB shell input text "$2"; sleep 1
}
DELTA=${1:-2}
NOW=$($ADB shell date | tr -d '\r' | awk '{print $4}')
NH=${NOW%%:*}; NM=${NOW##*:}
T=$(( 10#$NH * 60 + 10#$NM + DELTA ))
H=$(( T / 60 % 24 )); M=$(( T % 60 ))
printf 'device now=%s target=%02d:%02d\n' "$NOW" "$H" "$M"
tap_by resource-id com.lighttodo.app:id/rem_time || exit 1
tap_by content-desc "切换到文字输入模式来输入时间。" || exit 1
set_field android:id/input_hour "$H" || exit 1
set_field android:id/input_minute "$M" || exit 1
$ADB shell input keyevent KEYCODE_BACK; sleep 1
tap_by resource-id android:id/button1 || exit 1
sleep 2
dump tools/ui_after_time.xml
PYTHONIOENCODING=utf-8 python tools/parse_ui.py tools/ui_after_time.xml > tools/ui_after_time.txt 2>&1
grep -a -E "rem_time|rem_preview" tools/ui_after_time.txt
echo "--- alarms"
$ADB shell dumpsys alarm | grep -a -m2 -A2 "action com.lighttodo.app.action.REMINDER"
